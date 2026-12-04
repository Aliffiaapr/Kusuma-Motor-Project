const { admin, applyCors } = require("../lib/firebase");

module.exports = async (req, res) => {
  applyCors(req, res, "GET, OPTIONS");

  if (req.method === "OPTIONS") return res.status(200).end();
  if (req.method !== "GET") return res.status(405).json({ error: "Method Not Allowed" });

  try {
    const db = admin.database();
    const [settingsSnap, slotSnap] = await Promise.all([
      db.ref("settings").once("value"),
      db.ref("slot_terisi").once("value"),
    ]);

    const dataSettings = settingsSnap.val() || {};
    const urlToken = String(req.query.token || "").trim();
    const activeQrLink = dataSettings.qrCode?.link || "";
    const activeToken = activeQrLink.includes("token=")
      ? activeQrLink.split("token=")[1].split("&")[0]
      : null;

    if (activeToken && urlToken !== activeToken) {
      return res.status(403).json({
        valid: false,
        message: "QR Code tidak berlaku atau sudah diperbarui oleh Admin.",
      });
    }

    const rawJam = dataSettings.jamOperasional;
    const jamOperasional = Array.isArray(rawJam)
      ? rawJam
      : rawJam && typeof rawJam === "object"
      ? Object.values(rawJam)
      : ["07:00 WIB", "09:00 WIB", "11:00 WIB", "13:00 WIB", "15:00 WIB"];

    return res.status(200).json({
      valid: true,
      isOpen: dataSettings.isOpen ?? true,
      jamOperasional,
      bookedSlots: slotSnap.exists() ? slotSnap.val() : {},
    });
  } catch (error) {
    console.error("Error /api/status:", error);
    return res.status(500).json({ error: "Gagal memuat status bengkel." });
  }
};