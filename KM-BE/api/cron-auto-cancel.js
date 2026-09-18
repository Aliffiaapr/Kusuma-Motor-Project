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
    // Ambil tanggal hari ini (Format: YYYY-MM-DD)
    const now = new Date();
    const todayStr = now.toISOString().split("T")[0];

    const db = admin.database();

    // 1. Baca Token Admin
    const tokenSnap = await db.ref("admin_token").once("value");
    const tokenAdmin = tokenSnap.val();

    if (!tokenAdmin) {
      return res.status(400).json({ error: "Token admin tidak ditemukan." });
    }

    // 2. Baca Data Reservasi Hari Ini
    const reservasiSnap = await db.ref("reservasi").once("value");
    const allReservasi = reservasiSnap.val() || {};

    let totalPending = 0;
    const updates = {};

    Object.keys(allReservasi).forEach((key) => {
      const item = allReservasi[key];
      if (item.tanggalReservasi === todayStr && item.status === "Pending") {
        totalPending++;
        // Ubah status otomatis menjadi Kadaluwarsa
        updates[`/reservasi/${key}/status`] = "Kadaluwarsa";
        updates[`/reservasi/${key}/catatanAdmin`] = "Dibatalkan otomatis oleh sistem (Pending hingga tutup bengkel)";
      }
    });

    // 3. Jika ada reservasi pending yang terbengkalai
    if (totalPending > 0) {
      // Eksekusi update status masal di database
      await db.ref().update(updates);

      // Kirim Notifikasi Rekap FCM ke Admin
      const message = {
        notification: {
          title: "⚠️ REKAP RESERVASI HARI INI",
          body: `Ada ${totalPending} reservasi "Pending" hari ini yang belum diproses dan telah diubah ke Kadaluwarsa.`
        },
        data: {
          action: "OPEN_DASHBOARD_EXPIRED",
          total: String(totalPending)
        },
        token: tokenAdmin
      };

      await admin.messaging().send(message);
    }

    return res.status(200).json({
      success: true,
      message: `Berhasil memproses ${totalPending} reservasi gantung hari ini.`
    });
  } catch (error) {
    console.error("Gagal jalankan cron auto-cancel:", error);
    return res.status(500).json({ error: error.message });
  }
};