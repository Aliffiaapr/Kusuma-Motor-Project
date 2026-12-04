const {
  admin,
  applyCors,
  getTodayWibString,
  sanitizeJamKey,
  sanitizePlatKey,
} = require("../lib/firebase");

module.exports = async (req, res) => {
  applyCors(req, res, "POST, OPTIONS");

  if (req.method === "OPTIONS") return res.status(200).end();
  if (req.method !== "POST") return res.status(405).json({ error: "Method Not Allowed" });

  try {
    const {
      token,
      nama,
      whatsapp,
      platNomor,
      jenisMobil,
      layanan,
      tanggalReservasi,
      jamServis,
      latitude,
      longitude,
      keluhan,
    } = req.body || {};

    const db = admin.database();

    const settingsSnap = await db.ref("settings").once("value");
    const dataSettings = settingsSnap.val() || {};
    const isBengkelOpen = dataSettings.isOpen ?? true;

    const activeQrLink = dataSettings.qrCode?.link || "";
    const activeToken = activeQrLink.includes("token=")
      ? activeQrLink.split("token=")[1].split("&")[0]
      : null;

    if (activeToken && String(token || "").trim() !== activeToken) {
      return res.status(403).json({
        message: "Sesi QR Code tidak valid. Silakan scan ulang QR Code di bengkel.",
      });
    }

    const cleanNama = String(nama || "").trim();
    const cleanWa = String(whatsapp || "").trim();
    const cleanPlat = String(platNomor || "").toUpperCase().trim();
    const cleanUnit = String(jenisMobil || "").trim();
    const cleanKeluhan = String(keluhan || "").trim().slice(0, 250);

    if (!cleanNama || !/^[a-zA-Z0-9. ']+$/.test(cleanNama)) {
      return res.status(400).json({ message: "Nama pelanggan tidak valid." });
    }
    if (!/^[0-9]{8,16}$/.test(cleanWa) || (!cleanWa.startsWith("0") && !cleanWa.startsWith("62"))) {
      return res.status(400).json({ message: "Nomor WhatsApp harus 8-16 digit dan diawali 0 atau 62." });
    }
    if (!cleanPlat || !/^[A-Z0-9 ]+$/.test(cleanPlat)) {
      return res.status(400).json({ message: "Format plat nomor tidak valid." });
    }
    if (!cleanUnit) {
      return res.status(400).json({ message: "Jenis mobil wajib diisi." });
    }
    if (!["On-Site", "Home Service"].includes(layanan)) {
      return res.status(400).json({ message: "Jenis layanan tidak valid." });
    }
    if (!/^\d{4}-\d{2}-\d{2}$/.test(String(tanggalReservasi || "")) || !jamServis) {
      return res.status(400).json({ message: "Tanggal dan jam servis wajib dipilih." });
    }

    // 3. Validasi Aturan Tanggal Libur & Home Service (H+1)
    const todayWib = getTodayWibString();
    if (!isBengkelOpen && tanggalReservasi <= todayWib) {
      return res.status(400).json({
        message: "Bengkel sedang libur hari ini. Silakan pilih jadwal mulai besok.",
      });
    }
    if (layanan === "Home Service") {
      if (tanggalReservasi <= todayWib) {
        return res.status(400).json({
          message: "Layanan Home Service hanya dapat dipesan minimal H+1 (besok).",
        });
      }
      if (typeof latitude !== "number" || typeof longitude !== "number") {
        return res.status(400).json({
          message: "Titik lokasi GPS wajib diambil untuk layanan Home Service.",
        });
      }
    }

    const jamKey = sanitizeJamKey(jamServis);
    const platKey = sanitizePlatKey(cleanPlat);

    const [slotCheckSnap, platCheckSnap] = await Promise.all([
      db.ref(`slot_terisi/${tanggalReservasi}/${jamKey}`).once("value"),
      db.ref(`plat_terisi/${tanggalReservasi}/${platKey}`).once("value"),
    ]);

    if (slotCheckSnap.val() === true) {
      return res.status(409).json({
        message: "Maaf, jam servis tersebut baru saja di-booking pelanggan lain. Silakan pilih jam lain.",
      });
    }
    if (platCheckSnap.val() === true) {
      return res.status(409).json({
        message: `Kendaraan dengan plat nomor [${cleanPlat}] sudah terdaftar pada tanggal ${tanggalReservasi}.`,
      });
    }

    const newReservasiRef = db.ref("reservasi").push();
    const newKey = newReservasiRef.key;

    const dataReservasi = {
      nama: cleanNama,
      whatsapp: cleanWa,
      platNomor: cleanPlat,
      jenisMobil: cleanUnit,
      layanan,
      tanggalReservasi,
      jamServis,
      waktuServis: jamServis,
      latitude: layanan === "Home Service" ? latitude : null,
      longitude: layanan === "Home Service" ? longitude : null,
      keluhan: cleanKeluhan,
      waktuDibuat: new Date().toLocaleString("id-ID", { timeZone: "Asia/Jakarta" }),
      status: "Pending",
    };

    const updates = {
      [`/reservasi/${newKey}`]: dataReservasi,
      [`/slot_terisi/${tanggalReservasi}/${jamKey}`]: true,
      [`/plat_terisi/${tanggalReservasi}/${platKey}`]: true,
    };

    await db.ref().update(updates);

    try {
      const tokenSnap = await db.ref("admin_token").once("value");
      const tokenAdmin = tokenSnap.val();
      if (tokenAdmin) {
        await admin.messaging().send({
          notification: {
            title: `🔔 RESERVASI BARU! (${cleanPlat})`,
            body: `${cleanNama} - ${layanan} (${tanggalReservasi} | ${jamServis})`,
          },
          data: {
            id_reservasi: String(newKey),
            plat: cleanPlat,
          },
          token: tokenAdmin,
        });
      }
    } catch (fcmErr) {
      console.error("Peringatan FCM gagal terkirim:", fcmErr.message);
    }

    return res.status(201).json({
      success: true,
      idReservasi: newKey,
      dataReservasi,
    });
  } catch (error) {
    console.error("Error /api/reservasi:", error);
    return res.status(500).json({ message: "Terjadi kesalahan pada server saat menyimpan reservasi." });
  }
};