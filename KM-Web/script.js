// Import SDK Firebase Realtime Database & Auth
import { initializeApp } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-app.js";
import { getAuth, signInAnonymously } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-auth.js";
import { getDatabase, ref, push, onValue, update, get } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-database.js";

// ========================================================
// KONFIGURASI FIREBASE
// ========================================================
const firebaseConfig = {
  apiKey: "AIzaSyDnAat9eADWe6NgGCWRnm9rBtT9hyF1mF0",
  authDomain: "kusuma-motors.firebaseapp.com",
  databaseURL: "https://kusuma-motors-default-rtdb.asia-southeast1.firebasedatabase.app",
  projectId: "kusuma-motors",
  storageBucket: "kusuma-motors.firebasestorage.app",
  messagingSenderId: "948628013371",
  appId: "1:948628013371:web:9b1c8b5e373e48ae8f371e",
  measurementId: "G-L4VVED6ZR5"
};

// Inisialisasi Firebase App, Database & Auth Anonim
const app = initializeApp(firebaseConfig);
const db = getDatabase(app);
const auth = getAuth(app);
signInAnonymously(auth).catch((err) => console.error("Gagal Login Anonim:", err));

// Variabel Penampung Global
let latitude = null;
let longitude = null;
let masterJamList = [];
let bookedSlotsData = {}; // Menampung data jam terisi dari node publik 'slot_terisi'
let isBengkelOpen = true;

// Element Handles Utama
const btnLokasi = document.getElementById("btnLokasi");
const statusLokasi = document.getElementById("statusLokasi");
const formReservasi = document.getElementById("formReservasi");
const layananSelect = document.getElementById("layanan");
const sectionLokasi = document.getElementById("sectionLokasi");
const inputTanggal = document.getElementById("tanggalReservasi");
const selectJam = document.getElementById("jamServis");
const inputKeluhan = document.getElementById("keluhan");
const charCounter = document.getElementById("charCounter");

// Element Handles Success Screen
const successScreen = document.getElementById("successScreen");
const btnReservasiLagi = document.getElementById("btnReservasiLagi");
const succPlat = document.getElementById("succPlat");
const succLayanan = document.getElementById("succLayanan");
const succJadwal = document.getElementById("succJadwal");

// Element Handles Closed Screen
const closedScreen = document.getElementById("closedScreen");
const btnLanjutkanReservasi = document.getElementById("btnLanjutkanReservasi");

// ========================================================
// BATASAN 250 KARAKTER KELUHAN
// ========================================================
if (inputKeluhan) {
    inputKeluhan.setAttribute("maxlength", "250");
    inputKeluhan.addEventListener("input", () => {
        const currentLength = inputKeluhan.value.length;
        if (charCounter) {
            charCounter.textContent = `${currentLength}/250`;
            charCounter.style.color = currentLength >= 240 ? "#ef4444" : "#6b7280";
        }
    });
}

// FUNGSI PENGIRIM PUSH NOTIFICATION KE HP ADMIN VIA FCM API
function kirimNotifikasiKeAdmin(dataReservasi, idReservasi) {
    const adminTokenRef = ref(db, 'admin_token');
    
    get(adminTokenRef).then((snapshot) => {
        if (snapshot.exists()) {
            const tokenAdmin = snapshot.val();
            
            // Payload Notifikasi FCM
            const fcmPayload = {
                to: tokenAdmin,
                notification: {
                    title: `🔔 RESERVASI BARU! (${dataReservasi.platNomor})`,
                    body: `${dataReservasi.nama} - ${dataReservasi.layanan} (${dataReservasi.tanggalReservasi} | ${dataReservasi.jamServis})`,
                    sound: "default"
                },
                data: {
                    id_reservasi: idReservasi,
                    plat: dataReservasi.platNomor
                }
            };

            // Kirim HTTP POST Request ke FCM Endpoint
            fetch("https://fcm.googleapis.com/fcm/send", {
                method: "POST",
                headers: {
                    "Content-Type": "application/json",
                    // Catatan: Kunci Server FCM Legacy bisa didapatkan di Firebase Console > Project Settings > Cloud Messaging
                    "Authorization": "AIzaSyCZxD5rRGrH1SiVTFEO-H7K7Os4r-ax3dQ" 
                },
                body: JSON.stringify(fcmPayload)
            }).then(res => console.log("Status FCM Sent:", res.status))
              .catch(err => console.error("Gagal kirim FCM:", err));
        }
    }).catch(err => console.error("Gagal ambil token admin:", err));
}
// HELPER TANGGAL LOKAL (YYYY-MM-DD)
function getLocalDateString(d = new Date()) {
    const yyyy = d.getFullYear();
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const dd = String(d.getDate()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd}`;
}

// HELPER SANITASI KEY JAM SERVIS UNTUK FIREBASE (misal "07:00 WIB" -> "07_00_WIB")
function sanitizeJamKey(jamStr) {
    return jamStr.replace(/[\.\:\#\$\[\]\s]/g, "_");
}

// 1. SETTING DEFAULT TANGGAL & MIN DATE
function updateTanggalBerdasarkanLayanan(layanan) {
    inputTanggal.type = "date";

    const hariIni = new Date();
    const besok = new Date();
    besok.setDate(hariIni.getDate() + 1);

    const strHariIni = getLocalDateString(hariIni);
    const strBesok = getLocalDateString(besok);

    if (layanan === "Home Service" || !isBengkelOpen) {
        inputTanggal.min = strBesok;
        if (inputTanggal.value && inputTanggal.value <= strHariIni) {
            inputTanggal.value = "";
        }
    } else {
        inputTanggal.min = strHariIni;
    }

    if (layanan === "Home Service") {
        sectionLokasi.style.display = "block";
    } else {
        sectionLokasi.style.display = "none";
    }
    
    renderJamOptions();
}

// 2. RENDERING DROPDOWN JAM (MEMBACA DARI NODE PUBLIK slot_terisi)
function renderJamOptions() {
    selectJam.innerHTML = '<option value="">-- Pilih Jam Servis --</option>';

    const tglDipilihStr = inputTanggal.value;
    if (!tglDipilihStr) return;

    const now = new Date();
    const strHariIni = getLocalDateString(now);
    const currentHour = now.getHours();

    const isToday = (tglDipilihStr === strHariIni);

    // Ambil daftar slot jam yang terisi pada tanggal terpilih dari slot_terisi
    const bookedHoursForDate = bookedSlotsData[tglDipilihStr] || {};

    const jamSource = masterJamList.length > 0 
        ? masterJamList 
        : ["07:00 WIB", "09:00 WIB", "11:00 WIB", "13:00 WIB", "15:00 WIB"];

    jamSource.forEach((jam) => {
        const option = document.createElement("option");
        option.value = jam;

        const jamAngka = parseInt(jam.split(":")[0], 10);
        const isPastHour = isToday && (jamAngka <= currentHour);

        const jamKey = sanitizeJamKey(jam);
        const isBooked = bookedHoursForDate[jamKey] === true;

        if (isPastHour) {
            option.textContent = `${jam} (Sudah Lewat)`;
            option.disabled = true;
            option.style.color = "#9ca3af";
            option.style.backgroundColor = "#f3f4f6";
        } else if (isBooked) {
            option.textContent = `${jam} (Penuh / Sudah Di-booking)`;
            option.disabled = true;
            option.style.color = "#9ca3af";
            option.style.backgroundColor = "#f3f4f6";
        } else {
            option.textContent = jam;
        }

        selectJam.appendChild(option);
    });
}

// 3. LISTEN FIREBASE SETTINGS (STATUS BENGKEL, OPERASIONAL & QR TOKEN)
const settingsRef = ref(db, 'settings');
onValue(settingsRef, (snapshot) => {
    if (snapshot.exists()) {
        const dataSettings = snapshot.val();

        isBengkelOpen = dataSettings.isOpen ?? true;

        const urlParams = new URLSearchParams(window.location.search);
        const urlToken = urlParams.get('token');
        const activeQrLink = dataSettings.qrCode?.link || "";

        let activeToken = null;
        if (activeQrLink.includes("token=")) {
            activeToken = activeQrLink.split("token=")[1];
        }

        if (activeToken && urlToken !== activeToken) {
            document.body.innerHTML = `
                <div style="display:flex; justify-content:center; align-items:center; min-height:100vh; background-color:#f9fafb; font-family:sans-serif; padding:20px;">
                    <div style="background:#ffffff; border-radius:12px; padding:30px; max-width:400px; text-align:center; box-shadow:0 10px 15px -3px rgba(0,0,0,0.1);">
                        <div style="font-size:48px; margin-bottom:10px;">⚠️</div>
                        <h2 style="color:#dc2626; font-size:20px; font-weight:bold; margin-bottom:10px;">QR Code Tidak Berlaku</h2>
                        <p style="color:#4b5563; font-size:14px; line-height:1.5;">QR Code ini sudah kedaluwarsa atau diperbarui oleh Admin.<br><br>Silakan melakukan scan pada <b>QR Code terbaru</b> di lokasi bengkel Kusuma Motors.</p>
                    </div>
                </div>
            `;
            return;
        }

        if (!isBengkelOpen) {
            if (formReservasi) formReservasi.style.display = "none";
            if (closedScreen) closedScreen.style.display = "block";
        } else {
            if (closedScreen) closedScreen.style.display = "none";
            const succEl = document.getElementById("successScreen");
            if (succEl && succEl.style.display !== "block") {
                if (formReservasi) formReservasi.style.display = "block";
            }
        }

        const rawJam = dataSettings.jamOperasional;
        if (Array.isArray(rawJam)) {
            masterJamList = rawJam;
        } else if (typeof rawJam === 'object' && rawJam !== null) {
            masterJamList = Object.values(rawJam);
        } else {
            masterJamList = [];
        }

        updateTanggalBerdasarkanLayanan(layananSelect.value);
    }
});

// 4. LISTEN NODE PUBLIK slot_terisi (AMAN DARI KEBOCORAN DATA PRIVAT)
const slotTerisiRef = ref(db, 'slot_terisi');
onValue(slotTerisiRef, (snapshot) => {
    bookedSlotsData = snapshot.exists() ? snapshot.val() : {};
    renderJamOptions();
});

// EVENT LISTENERS AWAL
updateTanggalBerdasarkanLayanan(layananSelect.value);

layananSelect.addEventListener("change", (e) => {
    updateTanggalBerdasarkanLayanan(e.target.value);
});

inputTanggal.addEventListener("change", () => {
    renderJamOptions();
});

// RESET LAYAR DAN KEMBALI KE FORM
if (btnReservasiLagi) {
    btnReservasiLagi.addEventListener("click", () => {
        if (successScreen) successScreen.style.display = "none";
        if (formReservasi) formReservasi.style.display = "block";
        formReservasi.reset();
        
        layananSelect.value = "";
        inputTanggal.value = "";
        updateTanggalBerdasarkanLayanan("");
        
        if (charCounter) charCounter.textContent = "0/250";
        statusLokasi.innerText = "Lokasi belum diambil";
        latitude = null;
        longitude = null;
        window.scrollTo({ top: 0, behavior: 'smooth' });
    });
}

// TOMBOL LANJUTKAN RESERVASI (SAAT BENGKEL LIBUR)
if (btnLanjutkanReservasi) {
    btnLanjutkanReservasi.addEventListener("click", () => {
        if (closedScreen) closedScreen.style.display = "none";
        if (formReservasi) formReservasi.style.display = "block";
        updateTanggalBerdasarkanLayanan(layananSelect.value);
    });
}

// FITUR LBS (GPS)
btnLokasi.addEventListener("click", () => {
    if (navigator.geolocation) {
        statusLokasi.innerText = "Mendeteksi titik lokasi...";
        navigator.geolocation.getCurrentPosition(
            (position) => {
                latitude = position.coords.latitude;
                longitude = position.coords.longitude;
                statusLokasi.innerHTML = `<span style="color: #16a34a; font-weight: bold;">✓ Lokasi berhasil diambil!</span><br>(${latitude.toFixed(5)}, ${longitude.toFixed(5)})`;
            },
            () => {
                statusLokasi.innerText = "❌ Gagal mengambil lokasi. Izinkan akses GPS browser Anda.";
            },
            { enableHighAccuracy: true }
        );
    } else {
        statusLokasi.innerText = "Browser tidak mendukung fitur GPS.";
    }
});

// SUBMIT FORM RESERVASI (MULTI-LOCATION UPDATE)
formReservasi.addEventListener("submit", (e) => {
    e.preventDefault();

    if (!layananSelect.value) {
        alert("Silakan pilih Jenis Layanan terlebih dahulu!");
        return;
    }

    if (!inputTanggal.value) {
        alert("Silakan pilih Tanggal Servis terlebih dahulu!");
        return;
    }

    const selectedParts = inputTanggal.value.split("-");
    const selectedDateObj = new Date(selectedParts[0], selectedParts[1] - 1, selectedParts[2]);
    const now = new Date();
    const todayObj = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    const isSelectedTodayOrPast = selectedDateObj.getTime() <= todayObj.getTime();

    if (!isBengkelOpen && isSelectedTodayOrPast) {
        alert("⚠️ RESERVASI GAGAL!\n\nBengkel kami sedang libur hari ini. Silakan pilih jadwal reservasi mulai besok.");
        inputTanggal.value = "";
        return;
    }

    if (layananSelect.value === "Home Service" && isSelectedTodayOrPast) {
        alert("⚠️ RESERVASI GAGAL!\n\nLayanan Home Service hanya dapat dipesan minimal H+1 (besok). Silakan ubah tanggal servis Anda.");
        inputTanggal.value = "";
        return;
    }

    if (layananSelect.value === "Home Service" && (!latitude || !longitude)) {
        alert("Silakan klik tombol 'Ambil Titik Lokasi Saya' terlebih dahulu untuk layanan Home Service!");
        return;
    }

    if (!selectJam.value) {
        alert("Silakan pilih Jam Servis yang masih tersedia!");
        return;
    }

    const inputPlat = document.getElementById("platNomor").value.toUpperCase().trim();
    const inputTgl = inputTanggal.value;
    const jamSelected = selectJam.value;
    const jamKey = sanitizeJamKey(jamSelected);

    // Cek apakah jam sudah di-booking di node publik 'slot_terisi'
    if (bookedSlotsData[inputTgl] && bookedSlotsData[inputTgl][jamKey] === true) {
        alert("⚠️ MAAF, JAM SERVIS TERSEBUT BARU SAJA DI-BOOKING!\n\nSilakan pilih jam servis lainnya.");
        renderJamOptions();
        return;
    }

    const dataReservasi = {
        nama: document.getElementById("nama").value,
        whatsapp: document.getElementById("whatsapp").value,
        platNomor: inputPlat,
        jenisMobil: document.getElementById("jenisMobil").value,
        layanan: layananSelect.value,
        tanggalReservasi: inputTgl,
        jamServis: jamSelected,
        waktuServis: jamSelected,
        latitude: latitude,
        longitude: longitude,
        keluhan: inputKeluhan ? inputKeluhan.value.slice(0, 250) : "",
        waktuDibuat: new Date().toLocaleString("id-ID"),
        status: "Pending"
    };

    // Buat Key ID unik baru untuk reservasi
    const newReservasiRef = push(ref(db, 'reservasi'));
    const newKey = newReservasiRef.key;

    // Multi-Location Update: Tulis data lengkap ke '/reservasi' dan status slot ke '/slot_terisi'
    const updates = {};
    updates[`/reservasi/${newKey}`] = dataReservasi;
    updates[`/slot_terisi/${inputTgl}/${jamKey}`] = true;

    update(ref(db), updates)
        .then(() => {
            kirimNotifikasiKeAdmin(dataReservasi, newKey);

            if (formReservasi) formReservasi.style.display = "none";
            if (successScreen) successScreen.style.display = "block";

            // Menggunakan variabel global yang sudah dideklarasikan di atas
            if (succPlat) succPlat.innerText = dataReservasi.platNomor;
            if (succLayanan) succLayanan.innerText = dataReservasi.layanan;
            if (succJadwal) succJadwal.innerText = `${dataReservasi.tanggalReservasi} | Jam ${dataReservasi.jamServis}`;

            window.scrollTo({ top: 0, behavior: 'smooth' });
        })
        .catch((error) => {
            alert("Gagal mengirim reservasi: " + error.message);
        });
});