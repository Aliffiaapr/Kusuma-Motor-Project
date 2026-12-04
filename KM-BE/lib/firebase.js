const admin = require("firebase-admin");

if (!admin.apps.length) {
  const serviceAccount = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
  admin.initializeApp({
    credential: admin.credential.cert(serviceAccount),
    databaseURL: "https://kusuma-motors-default-rtdb.asia-southeast1.firebasedatabase.app",
  });
}

const ALLOWED_ORIGINS = [
  "https://kusuma-motors.web.app",
  "http://localhost:5173",
];

function applyCors(req, res, methods = "GET, POST, OPTIONS") {
  const origin = req.headers.origin;
  if (ALLOWED_ORIGINS.includes(origin)) {
    res.setHeader("Access-Control-Allow-Origin", origin);
  } else {
    res.setHeader("Access-Control-Allow-Origin", "https://kusuma-motors.web.app");
  }
  res.setHeader("Access-Control-Allow-Methods", methods);
  res.setHeader("Access-Control-Allow-Headers", "Content-Type");
}

function getTodayWibString() {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Jakarta",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date());
}

function sanitizeJamKey(jamStr) {
  return String(jamStr || "").replace(/[\.\:\#\$\[\]\s]/g, "_");
}

function sanitizePlatKey(platStr) {
  return String(platStr || "")
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9\s]/g, "")
    .replace(/\s+/g, "_");
}

module.exports = {
  admin,
  applyCors,
  getTodayWibString,
  sanitizeJamKey,
  sanitizePlatKey,
};