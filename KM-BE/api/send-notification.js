const admin = require("firebase-admin");

// Inisialisasi Firebase Admin SDK secara Serverless
if (!admin.apps.length) {
  const serviceAccount = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
  admin.initializeApp({
    credential: admin.credential.cert(serviceAccount),
    databaseURL: "https://kusuma-motors-default-rtdb.asia-southeast1.firebasedatabase.app"
  });
}

module.exports = async (req, res) => {
  // Atur CORS agar hanya bisa dipanggil dari web kamu
  res.setHeader("Access-Control-Allow-Origin", "https://kusuma-motors.web.app");
  res.setHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Content-Type");

  if (req.method === "OPTIONS") {
    return res.status(200).end();
  }

  if (req.method !== "POST") {
    return res.status(405).json({ error: "Method Not Allowed" });
  }

  try {
    const { idReservasi, dataReservasi } = req.body;

    // Read admin_token secara internal (Admin SDK menerobos Security Rules)
    const snapshot = await admin.database().ref("admin_token").once("value");
    const tokenAdmin = snapshot.val();

    if (!tokenAdmin) {
      return res.status(404).json({ error: "Token Admin tidak ditemukan" });
    }

    // Payload Notifikasi FCM HTTP v1 (Standar Terbaru Google)
    const message = {
      notification: {
        title: `🔔 RESERVASI BARU! (${dataReservasi.platNomor})`,
        body: `${dataReservasi.nama} - ${dataReservasi.layanan} (${dataReservasi.tanggalReservasi} | ${dataReservasi.jamServis})`,
      },
      data: {
        id_reservasi: String(idReservasi || ""),
        plat: String(dataReservasi.platNomor || ""),
      },
      token: tokenAdmin,
    };

    // Kirim via Admin SDK Server-to-Server
    const response = await admin.messaging().send(message);
    return res.status(200).json({ success: true, messageId: response });
  } catch (error) {
    console.error("Gagal kirim FCM:", error);
    return res.status(500).json({ error: error.message });
  }
};