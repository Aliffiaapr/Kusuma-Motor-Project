const admin = require("firebase-admin");

if (!admin.apps.length) {
  const serviceAccount = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
  admin.initializeApp({
    credential: admin.credential.cert(serviceAccount),
    databaseURL: "https://kusuma-motors-default-rtdb.asia-southeast1.firebasedatabase.app"
  });
}

module.exports = async (req, res) => {
  try {
    // Hitung tanggal besok (H-1)
    const besok = new Date();
    besok.setDate(besok.getDate() + 1);
    const besokStr = besok.toISOString().split("T")[0];

    const db = admin.database();

    // 1. Baca Token Admin
    const tokenSnap = await db.ref("admin_token").once("value");
    const tokenAdmin = tokenSnap.val();

    if (!tokenAdmin) {
      return res.status(400).json({ error: "Token admin tidak ditemukan." });
    }

    // 2. Baca Seluruh Data Reservasi
    const reservasiSnap = await db.ref("reservasi").once("value");
    const allReservasi = reservasiSnap.val() || {};

    const listPelangganReminder = [];

    Object.keys(allReservasi).forEach((key) => {
      const item = allReservasi[key];
      // Filter yang tanggalRemindernya == Besok
      if (item.tanggalReminder === besokStr) {
        listPelangganReminder.push({
          id: key,
          plat: item.platNomor || "-",
          nama: item.namaPelanggan || item.nama || "Pelanggan",
          wa: item.nomorWhatsapp || item.whatsapp || "",
          unit: item.jenisUnit || item.jenisMobil || "Mobil"
        });
      }
    });

    // 3. Kirim FCM untuk setiap pelanggan yang masuk jadwal H-1
    for (const cust of listPelangganReminder) {
      const message = {
        notification: {
          title: `⏰ SERVIS RUTIN H-1: ${cust.plat}`,
          body: `Pelanggan ${cust.nama} (${cust.unit}) waktunya servis besok. Klik untuk hubungi via WA!`
        },
        data: {
          action: "OPEN_CUSTOMER_DIALOG",
          idReservasi: cust.id,
          plat: cust.plat,
          nama: cust.nama,
          wa: cust.wa,
          unit: cust.unit
        },
        token: tokenAdmin
      };

      await admin.messaging().send(message);
    }

    return res.status(200).json({
      success: true,
      message: `Berhasil mengirim ${listPelangganReminder.length} notifikasi pengingat H-1.`
    });
  } catch (error) {
    console.error("Gagal jalankan cron reminder:", error);
    return res.status(500).json({ error: error.message });
  }
};