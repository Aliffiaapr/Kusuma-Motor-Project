// Import SDK Firebase Realtime Database
import { initializeApp } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-app.js";
import { getDatabase, ref, push, onValue } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-database.js";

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

// Inisialisasi Firebase App & Database
const app = initializeApp(firebaseConfig);
const db = getDatabase(app);

// Variabel Penampung Global
let latitude = null;
let longitude = null;
let masterJamList = [];
let allReservasiData = [];

// Element Handles Utama
const btnLokasi = document.getElementById("btnLokasi");
const statusLokasi = document.getElementById("statusLokasi");
const formReservasi = document.getElementById("formReservasi");
const layananSelect = document.getElementById("layanan");
const sectionLokasi = document.getElementById("sectionLokasi");
const inputTanggal = document.getElementById("tanggalReservasi");
const selectJam = document.getElementById("jamServis");
const btnSubmit = document.getElementById("btnSubmit");

// Element Handles Success Screen
const successScreen = document.getElementById("successScreen");
const btnReservasiLagi = document.getElementById("btnReservasiLagi");
const succPlat = document.getElementById("succPlat");
const succLayanan = document.getElementById("succLayanan");
const succJadwal = document.getElementById("succJadwal");

// Element Handles Closed Screen
const closedScreen = document.getElementById("closedScreen");
const btnLanjutkanReservasi = document.getElementById("btnLanjutkanReservasi");

// 1. SETTING DEFAULT TANGGAL & MIN DATE
function updateTanggalBerdasarkanLayanan(layanan) {
    const hariIni = new Date();
    const besok = new Date();
    besok.setDate(hariIni.getDate() + 1);

    const strHariIni = hariIni.toISOString().split('T')[0];
    const strBesok = besok.toISOString().split('T')[0];

    if (layanan === "Home Service") {
        inputTanggal.min = strBesok;
        sectionLokasi.style.display = "block";
        // Reset jika tanggal terisi H-0 padahal memilih Home Service
        if (inputTanggal.value && inputTanggal.value < strBesok) {
            inputTanggal.value = "";
        }
    } else if (layanan === "On-Site") {
        inputTanggal.min = strHariIni;
        sectionLokasi.style.display = "none";
    } else {
        inputTanggal.min = strHariIni;
        sectionLokasi.style.display = "none";
    }
    
    renderJamOptions();
}

// 2. RENDERING DROPDOWN JAM (HANYA AKTIF JIKA TANGGAL SUDAH DIPILIH)
function renderJamOptions() {
    selectJam.innerHTML = '<option value="">-- Pilih Jam Servis --</option>';

    const tglDipilih = inputTanggal.value;

    // Jika tanggal belum dipilih, hentikan proses rendering jam
    if (!tglDipilih) {
        return;
    }

    // Filter jam yang SUDAH DIBOOKING pada tanggal terpilih (dan status bukan "Batal")
    const bookedHours = new Set();
    allReservasiData.forEach((res) => {
        if (res.tanggalReservasi === tglDipilih && res.status !== "Batal") {
            const jam = res.jamServis || res.waktuServis;
            if (jam) bookedHours.add(jam);
        }
    });

    const jamSource = masterJamList.length > 0 
        ? masterJamList 
        : ["07:00 WIB", "09:00 WIB", "11:00 WIB", "13:00 WIB", "15:00 WIB"];

    jamSource.forEach((jam) => {
        const option = document.createElement("option");
        option.value = jam;

        if (bookedHours.has(jam)) {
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

// 3. LISTEN FIREBASE SETTINGS (JAM OPERASIONAL & TOKO OPEN/CLOSE)
const settingsRef = ref(db, 'settings');
onValue(settingsRef, (snapshot) => {
    if (snapshot.exists()) {
        const dataSettings = snapshot.val();
        const isOpen = dataSettings.isOpen ?? true;

        if (!isOpen) {
            // Jika Libur: Sembunyikan Form & Tampilkan Layar Tutup
            if (formReservasi) formReservasi.style.display = "none";
            if (closedScreen) closedScreen.style.display = "block";
        } else {
            // Jika Buka: Tampilkan Form (selama tidak di layar sukses)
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
        }
    }
    renderJamOptions();
});

// 4. LISTEN FIREBASE RESERVASI (CEK JAM PENUH & DUPLIKASI)
const reservasiRef = ref(db, 'reservasi');
onValue(reservasiRef, (snapshot) => {
    allReservasiData = [];
    if (snapshot.exists()) {
        snapshot.forEach((child) => {
            allReservasiData.push(child.val());
        });
    }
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
        inputTanggal.type = "text";
        updateTanggalBerdasarkanLayanan("");
        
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
            (error) => {
                statusLokasi.innerText = "❌ Gagal mengambil lokasi. Izinkan akses GPS browser Anda.";
            },
            { enableHighAccuracy: true }
        );
    } else {
        statusLokasi.innerText = "Browser tidak mendukung fitur GPS.";
    }
});

// SUBMIT FORM RESERVASI
formReservasi.addEventListener("submit", (e) => {
    e.preventDefault();

    // 1. Validasi Pilihan Layanan
    if (!layananSelect.value) {
        alert("Silakan pilih Jenis Layanan terlebih dahulu!");
        return;
    }

    // 2. Validasi Pilihan Tanggal
    if (!inputTanggal.value) {
        alert("Silakan pilih Tanggal Servis terlebih dahulu!");
        return;
    }

    // 3. Validasi Home Service & GPS
    if (layananSelect.value === "Home Service" && (!latitude || !longitude)) {
        alert("Silakan klik tombol 'Ambil Titik Lokasi Saya' terlebih dahulu untuk layanan Home Service!");
        return;
    }

    // 4. Validasi Pilihan Jam
    if (!selectJam.value) {
        alert("Silakan pilih Jam Servis yang masih tersedia!");
        return;
    }

    // 5. VALIDASI DUPLIKASI: Cek Plat Nomor (Toleran Spasi) & Tanggal yang Sama
    const inputPlat = document.getElementById("platNomor").value.toUpperCase().trim();
    const cleanInputPlat = inputPlat.replace(/\s+/g, '');
    const inputTgl = inputTanggal.value;

    const isAlreadyBooked = allReservasiData.some(res => {
        const cleanResPlat = (res.platNomor || '').toUpperCase().replace(/\s+/g, '');
        const isSamePlat = cleanResPlat === cleanInputPlat;
        const isSameDate = res.tanggalReservasi === inputTgl;
        const isActiveStatus = (res.status === "Pending" || res.status === "Diproses" || res.status === "ACC");
        
        return isSamePlat && isSameDate && isActiveStatus;
    });

    if (isAlreadyBooked) {
        alert(`⚠️ MAAF, RESERVASI GAGAL!\n\nPlat nomor ${inputPlat} sudah memiliki jadwal reservasi aktif pada tanggal ${inputTgl}.\n\nSilakan pilih tanggal lain atau hubungi bengkel jika ada keperluan khusus.`);
        return;
    }

    // 6. BUAT OBJEK DATA RESERVASI
    const dataReservasi = {
        nama: document.getElementById("nama").value,
        whatsapp: document.getElementById("whatsapp").value,
        platNomor: inputPlat,
        jenisMobil: document.getElementById("jenisMobil").value,
        layanan: layananSelect.value,
        tanggalReservasi: inputTgl,
        jamServis: selectJam.value,
        waktuServis: selectJam.value,
        latitude: latitude,
        longitude: longitude,
        keluhan: document.getElementById("keluhan").value,
        waktuDibuat: new Date().toLocaleString("id-ID"),
        status: "Pending"
    };

    // 7. KIRIM KE FIREBASE & TAMPILKAN LAYAR SUKSES
    push(reservasiRef, dataReservasi)
        .then(() => {
            const formEl = document.getElementById("formReservasi");
            const succEl = document.getElementById("successScreen");

            if (formEl) formEl.style.display = "none";
            if (succEl) succEl.style.display = "block";

            const elPlat = document.getElementById("succPlat");
            const elLayanan = document.getElementById("succLayanan");
            const elJadwal = document.getElementById("succJadwal");

            if (elPlat) elPlat.innerText = dataReservasi.platNomor;
            if (elLayanan) elLayanan.innerText = dataReservasi.layanan;
            if (elJadwal) elJadwal.innerText = `${dataReservasi.tanggalReservasi} | Jam ${dataReservasi.jamServis}`;

            window.scrollTo({ top: 0, behavior: 'smooth' });
        })
        .catch((error) => {
            alert("Gagal mengirim reservasi: " + error.message);
        });
});