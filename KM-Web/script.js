// Import SDK Firebase Realtime Database & Auth
import { initializeApp } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-app.js";
import { getAuth, signInAnonymously } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-auth.js";
import { getDatabase, ref, push, onValue, update } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-database.js";

// Konfigurasi firebase web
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

// Inisialisasi Firebase app, db, dan auth
const app = initializeApp(firebaseConfig);
const db = getDatabase(app);
const auth = getAuth(app);

// Sesi guest anonim agar aman & memenuhi Security Rules
signInAnonymously(auth).catch((err) => console.error("Gagal Login Anonim:", err));

// Variabel data
let latitude = null;
let longitude = null;
let masterJamList = [];
let bookedSlotsData = {};
let bookedPlatesData = {};
let isBengkelOpen = true;

// Elemen tampilan web
const btnLokasi = document.getElementById("btnLokasi");
const statusLokasi = document.getElementById("statusLokasi");
const formReservasi = document.getElementById("formReservasi");
const layananSelect = document.getElementById("layanan");
const sectionLokasi = document.getElementById("sectionLokasi");
const inputTanggal = document.getElementById("tanggalReservasi");
const selectJam = document.getElementById("jamServis");
const inputKeluhan = document.getElementById("keluhan");
const charCounter = document.getElementById("charCounter");

// Elemen sukses dan tutup 
const successScreen = document.getElementById("successScreen");
const btnReservasiLagi = document.getElementById("btnReservasiLagi");
const succPlat = document.getElementById("succPlat");
const succLayanan = document.getElementById("succLayanan");
const succJadwal = document.getElementById("succJadwal");
const closedScreen = document.getElementById("closedScreen");
const btnLanjutkanReservasi = document.getElementById("btnLanjutkanReservasi");

// ==========================================
// SANITASI & VALIDASI INPUT (REAL-TIME)
// ==========================================

// 1. Live Sanitasi Nama (Hanya Huruf, Angka, Spasi, Titik, Petik)
const elemNama = document.getElementById("nama");
if (elemNama) {
    elemNama.addEventListener("input", (e) => {
        e.target.value = e.target.value.replace(/[^a-zA-Z0-9. ']/g, "");
    });
}

// 2. Live Sanitasi WhatsApp (Hanya Angka)
const elemWa = document.getElementById("whatsapp");
if (elemWa) {
    elemWa.addEventListener("input", (e) => {
        e.target.value = e.target.value.replace(/[^0-9]/g, "");
    });
}

// 3. Live Sanitasi Plat Nomor (Otomatis KAPITAL & Tanpa Simbol)
const elemPlat = document.getElementById("platNomor");
if (elemPlat) {
    elemPlat.addEventListener("input", (e) => {
        e.target.value = e.target.value.toUpperCase().replace(/[^A-Z0-9 ]/g, "");
    });
}

// Batas keluhan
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

// Fungsi Panggil Backend Vercel untuk Kirim Notifikasi FCM
function kirimNotifikasiKeAdmin(dataReservasi, idReservasi) {
    fetch("https://km-be-orpin.vercel.app/api/send-notification", {
        method: "POST",
        headers: {
            "Content-Type": "application/json"
        },
        body: JSON.stringify({
            idReservasi: idReservasi,
            dataReservasi: dataReservasi
        })
    })
    .then(res => res.json())
    .then(data => console.log("Status FCM Backend:", data))
    .catch(err => console.error("Gagal kirim via Backend:", err));
}

// Atur format tanggal yyyy-mm-dd
function getLocalDateString(d = new Date()) {
    const yyyy = d.getFullYear();
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const dd = String(d.getDate()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd}`;
}

// Menghapus karakter lain untuk jam di fb
function sanitizeJamKey(jamStr) {
    return jamStr.replace(/[\.\:\#\$\[\]\s]/g, "_");
}

// Setting tanggal berdasarkan jenis layanan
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

// Render opsi jam dropdown
function renderJamOptions() {
    selectJam.innerHTML = '<option value="">-- Pilih Jam Servis --</option>';

    const tglDipilihStr = inputTanggal.value;
    if (!tglDipilihStr) return;

    const now = new Date();
    const strHariIni = getLocalDateString(now);
    const currentHour = now.getHours();

    const isToday = (tglDipilihStr === strHariIni);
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

// Realtime listener untuk setting dan token QR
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

// Listener slot terisi
const slotTerisiRef = ref(db, 'slot_terisi');
onValue(slotTerisiRef, (snapshot) => {
    bookedSlotsData = snapshot.exists() ? snapshot.val() : {};
    renderJamOptions();
});

// Listener plat terisi
const platTerisiRef = ref(db, 'plat_terisi');
onValue(platTerisiRef, (snapshot) => {
    bookedPlatesData = snapshot.exists() ? snapshot.val() : {};
});

// Listener formulir awalan
updateTanggalBerdasarkanLayanan(layananSelect.value);

layananSelect.addEventListener("change", (e) => {
    updateTanggalBerdasarkanLayanan(e.target.value);
});

inputTanggal.addEventListener("change", () => {
    renderJamOptions();
});

// Btn untuk reservasi ulang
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

// Btn lanjut reservasi klo libur
if (btnLanjutkanReservasi) {
    btnLanjutkanReservasi.addEventListener("click", () => {
        if (closedScreen) closedScreen.style.display = "none";
        if (formReservasi) formReservasi.style.display = "block";
        updateTanggalBerdasarkanLayanan(layananSelect.value);
    });
}

// Fitur LBS untuk GPS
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

// Submit reservasi dan warning ifempty / invalid format
formReservasi.addEventListener("submit", (e) => {
    e.preventDefault();

    const inputNama = document.getElementById("nama").value.trim();
    const inputWa = document.getElementById("whatsapp").value.trim();
    const inputPlat = document.getElementById("platNomor").value.toUpperCase().trim();

    // 1. Validasi Nama
    if (!inputNama) {
        alert("Silakan isi Nama Pemilik kendaraan!");
        return;
    }
    const regexNama = /^[a-zA-Z0-9. ']+$/;
    if (!regexNama.test(inputNama)) {
        alert("⚠️ NAMA TIDAK VALID!\n\nNama hanya boleh berisi huruf, angka, titik, dan petik (tanpa simbol aneh).");
        return;
    }

    // 2. Validasi WhatsApp
    if (!inputWa) {
        alert("Silakan isi Nomor WhatsApp!");
        return;
    }
    const regexWa = /^[0-9]+$/;
    if (!regexWa.test(inputWa)) {
        alert("⚠️ NOMOR WHATSAPP TIDAK VALID!\n\nNomor WhatsApp hanya boleh berupa angka murni.");
        return;
    }
    if (inputWa.length < 8 || inputWa.length > 16) {
        alert("⚠️ NOMOR WHATSAPP TIDAK VALID!\n\nNomor WhatsApp harus terdiri dari 8 hingga 16 digit angka.");
        return;
    }

    // 3. Validasi Plat Nomor
    if (!inputPlat) {
        alert("Silakan isi Plat Nomor kendaraan!");
        return;
    }
    const regexPlat = /^[a-zA-Z0-9 ]+$/;
    if (!regexPlat.test(inputPlat)) {
        alert("⚠️ PLAT NOMOR TIDAK VALID!\n\nPlat nomor hanya boleh berisi huruf, angka, dan spasi (tanpa simbol aneh).");
        return;
    }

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

    const inputTgl = inputTanggal.value;
    const jamSelected = selectJam.value;
    const jamKey = sanitizeJamKey(jamSelected);
    const platKey = sanitizeJamKey(inputPlat);

    if (bookedSlotsData[inputTgl] && bookedSlotsData[inputTgl][jamKey] === true) {
        alert("⚠️ MAAF, JAM SERVIS TERSEBUT BARU SAJA DI-BOOKING!\n\nSilakan pilih jam servis lainnya.");
        renderJamOptions();
        return;
    }

    if (bookedPlatesData[inputTgl] && bookedPlatesData[inputTgl][platKey] === true) {
        alert(`⚠️ RESERVASI GAGAL!\n\nKendaraan dengan plat nomor [${inputPlat}] sudah terdaftar melakukan reservasi pada tanggal ${inputTgl}.\n\nSilakan reservasi di hari yang berbeda.`);
        return;
    }

    const dataReservasi = {
        nama: inputNama,
        whatsapp: inputWa,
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

    const newReservasiRef = push(ref(db, 'reservasi'));
    const newKey = newReservasiRef.key;

    const updates = {};
    updates[`/reservasi/${newKey}`] = dataReservasi;
    updates[`/slot_terisi/${inputTgl}/${jamKey}`] = true;
    updates[`/plat_terisi/${inputTgl}/${platKey}`] = true;

    update(ref(db), updates)
        .then(() => {
            // Panggil backend Vercel untuk kirim FCM
            kirimNotifikasiKeAdmin(dataReservasi, newKey);

            if (formReservasi) formReservasi.style.display = "none";
            if (successScreen) successScreen.style.display = "block";

            if (succPlat) succPlat.innerText = dataReservasi.platNomor;
            if (succLayanan) succLayanan.innerText = dataReservasi.layanan;
            if (succJadwal) succJadwal.innerText = `${dataReservasi.tanggalReservasi} | Jam ${dataReservasi.jamServis}`;

            window.scrollTo({ top: 0, behavior: 'smooth' });
        })
        .catch((error) => {
            alert("Gagal mengirim reservasi: " + error.message);
        });
});