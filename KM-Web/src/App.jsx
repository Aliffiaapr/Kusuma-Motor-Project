import { useEffect, useState } from "react";
import {
  getLocalDateString,
  INPUT_SANITIZERS,
  sanitizeJamKey,
  validateReservasiForm,
} from "./utils/formRules";
import { fetchStatusBengkel, submitReservasi } from "./services/reservasiAPI";

const INITIAL_FORM = {
  nama: "",
  whatsapp: "",
  platNomor: "",
  jenisMobil: "",
  layanan: "",
  tanggalReservasi: "",
  jamServis: "",
  keluhan: "",
};

const TEXT_FIELDS = [
  { label: "Nama Lengkap", name: "nama", type: "text", placeholder: "Masukkan nama Anda" },
  { label: "Nomor WhatsApp", name: "whatsapp", type: "tel", placeholder: "Contoh: 08123456789" },
];

const VEHICLE_FIELDS = [
  { label: "Plat Nomor", name: "platNomor", placeholder: "H 1234 AB", className: "uppercase" },
  { label: "Jenis Mobil", name: "jenisMobil", placeholder: "Avanza / Brio", className: "" },
];

export default function App() {
  const token = new URLSearchParams(window.location.search).get("token")?.trim() || "";

  const [screen, setScreen] = useState("loading");
  const [allowClosedBooking, setAllowClosedBooking] = useState(false);
  const [statusData, setStatusData] = useState({ isOpen: true, jamOperasional: [], bookedSlots: {} });
  const [form, setForm] = useState(INITIAL_FORM);
  const [coords, setCoords] = useState({ latitude: null, longitude: null });
  const [lokasiInfo, setLokasiInfo] = useState({ text: "Lokasi belum diambil", success: false });
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submittedInfo, setSubmittedInfo] = useState(null);

  const loadBengkelStatus = () => {
    fetchStatusBengkel(token)
      .then((data) => {
        setStatusData(data);
        if (data.isOpen) {
          setAllowClosedBooking(false);
          setScreen((prev) => (prev === "loading" || prev === "closed" ? "form" : prev));
        } else {
          setScreen((prev) => {
            if (prev === "success") return "success";
            if (prev === "form" && allowClosedBooking) return "form";
            return "closed";
          });
        }
      })
      .catch(() => setScreen("invalid_qr"));
  };

  useEffect(() => {
    loadBengkelStatus();
  }, [token]);

  useEffect(() => {
    if (screen !== "closed" && screen !== "form") return;
    const interval = setInterval(() => {
      loadBengkelStatus();
    }, 3000);
    return () => clearInterval(interval);
  }, [screen, token, allowClosedBooking]);

  const todayStr = getLocalDateString();
  const tomorrow = new Date();
  tomorrow.setDate(tomorrow.getDate() + 1);
  const tomorrowStr = getLocalDateString(tomorrow);
  const minDate = form.layanan === "Home Service" || !statusData.isOpen ? tomorrowStr : todayStr;

  const handleInputChange = (e) => {
    const { name, value } = e.target;
    const sanitized = INPUT_SANITIZERS[name] ? INPUT_SANITIZERS[name](value) : value;

    setForm((prev) => {
      const next = { ...prev, [name]: sanitized };
      if (name === "layanan") {
        const nextMin = value === "Home Service" || !statusData.isOpen ? tomorrowStr : todayStr;
        if (next.tanggalReservasi && next.tanggalReservasi < nextMin) {
          next.tanggalReservasi = "";
        }
        next.jamServis = "";
      }
      if (name === "tanggalReservasi") {
        next.jamServis = "";
      }
      return next;
    });
  };

  const handleAmbilLokasi = () => {
    if (!navigator.geolocation) {
      setLokasiInfo({ text: "Browser tidak mendukung fitur GPS.", success: false });
      return;
    }
    setLokasiInfo({ text: "Mendeteksi titik lokasi...", success: false });
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const { latitude, longitude } = pos.coords;
        setCoords({ latitude, longitude });
        setLokasiInfo({
          text: `✓ Lokasi berhasil diambil! (${latitude.toFixed(5)}, ${longitude.toFixed(5)})`,
          success: true,
        });
      },
      () => {
        setLokasiInfo({
          text: "❌ Gagal mengambil lokasi. Izinkan akses GPS browser Anda.",
          success: false,
        });
      },
      { enableHighAccuracy: true }
    );
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    const errorMsg = validateReservasiForm(form, {
      isBengkelOpen: statusData.isOpen,
      latitude: coords.latitude,
      longitude: coords.longitude,
    });
    if (errorMsg) {
      alert(`⚠️ ${errorMsg}`);
      return;
    }

    setIsSubmitting(true);
    try {
      const result = await submitReservasi(token, {
        ...form,
        latitude: coords.latitude,
        longitude: coords.longitude,
      });
      setSubmittedInfo(result.dataReservasi);
      setScreen("success");
      loadBengkelStatus();
      window.scrollTo({ top: 0, behavior: "smooth" });
    } catch (err) {
      alert(`⚠️ RESERVASI GAGAL!\n\n${err.message}`);
      loadBengkelStatus();
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleResetForm = () => {
    setForm(INITIAL_FORM);
    setCoords({ latitude: null, longitude: null });
    setLokasiInfo({ text: "Lokasi belum diambil", success: false });
    setScreen("form");
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  if (screen === "invalid_qr") {
    return (
      <div className="card-container" style={{ textAlign: "center", padding: "30px" }}>
        <div style={{ fontSize: "48px", marginBottom: "10px" }}>⚠️</div>
        <h2 style={{ color: "#dc2626", fontSize: "20px", fontWeight: "bold", marginBottom: "10px" }}>
          QR Code Tidak Berlaku
        </h2>
        <p style={{ color: "#4b5563", fontSize: "14px", lineHeight: "1.5" }}>
          QR Code ini sudah kedaluwarsa atau diperbarui oleh Admin.
          <br />
          <br />
          Silakan scan <b>QR Code terbaru</b> di lokasi bengkel Kusuma Motors.
        </p>
      </div>
    );
  }

  const jamList =
    statusData.jamOperasional?.length > 0
      ? statusData.jamOperasional
      : ["07:00 WIB", "09:00 WIB", "11:00 WIB", "13:00 WIB", "15:00 WIB"];

  const bookedForSelectedDate = statusData.bookedSlots?.[form.tanggalReservasi] || {};
  const currentHour = new Date().getHours();

  return (
    <div className="card-container">
      <header className="header">
        <h1>Kusuma Motors</h1>
        <p>Reservasi Service Mobil</p>
      </header>

      {screen === "loading" && (
        <p style={{ textAlign: "center", color: "#6b7280", fontSize: "14px", padding: "20px 0" }}>
          Memuat jadwal bengkel...
        </p>
      )}

      {screen === "closed" && (
        <div style={{ textAlign: "center", padding: "0 20px 16px 16px" }}>
          <div style={{ fontSize: "56px", lineHeight: 1, marginBottom: "12px", display: "inline-block" }}>
            🙏
          </div>
          <h2 style={{ color: "#dc2626", fontWeight: "bold", fontSize: "20px", marginBottom: "8px" }}>
            YAHH, BENGKEL SEDANG LIBUR
          </h2>
          <p style={{ color: "#4b5563", fontSize: "13px", marginBottom: "20px", lineHeight: "1.5" }}>
            Mohon maaf, saat ini <strong>Kusuma Motors</strong> sedang tidak beroperasional.
            <br />
            Anda tetap dapat melakukan reservasi untuk jadwal hari berikutnya.
          </p>
          <button
            type="button"
            className="btn-primary"
            style={{ backgroundColor: "#0284c7" }}
            onClick={() => {
              setAllowClosedBooking(true);
              setScreen("form");
            }}
          >
            + Lanjutkan Reservasi
          </button>
        </div>
      )}

      {screen === "success" && submittedInfo && (
        <div style={{ textAlign: "center", padding: "0 20px 16px 10px" }}>
          <div style={{ fontSize: "56px", lineHeight: 1, marginBottom: "12px", display: "inline-block" }}>
            🎉
          </div>
          <h2 style={{ color: "#16a34a", fontWeight: "bold", fontSize: "20px", marginBottom: "8px" }}>
            YEYY, RESERVASI BERHASIL TERKIRIM!
          </h2>
          <p style={{ color: "#4b5563", fontSize: "13px", marginBottom: "20px", lineHeight: "1.5" }}>
            Terima kasih, data reservasi Anda telah kami terima.
            <br />
            Pihak <strong>Kusuma Motors</strong> akan segera mengkonfirmasi via WhatsApp.
          </p>

          <div
            style={{
              backgroundColor: "#f0fdf4",
              border: "1px solid #bbf7d0",
              borderRadius: "12px",
              padding: "16px",
              marginBottom: "20px",
              textAlign: "left",
            }}
          >
            <p style={{ margin: "4px 0", fontSize: "13px", color: "#333" }}>
              <strong>Plat Nomor:</strong> {submittedInfo.platNomor}
            </p>
            <p style={{ margin: "4px 0", fontSize: "13px", color: "#333" }}>
              <strong>Layanan:</strong> {submittedInfo.layanan}
            </p>
            <p style={{ margin: "4px 0", fontSize: "13px", color: "#333" }}>
              <strong>Jadwal:</strong> {submittedInfo.tanggalReservasi} | Jam {submittedInfo.jamServis}
            </p>
          </div>

          <button
            type="button"
            className="btn-primary"
            style={{ backgroundColor: "#0284c7" }}
            onClick={handleResetForm}
          >
            + Reservasi Kembali
          </button>
        </div>
      )}

      {screen === "form" && (
        <form onSubmit={handleSubmit}>
          {TEXT_FIELDS.map((field) => (
            <div key={field.name} className="form-group">
              <label htmlFor={field.name}>{field.label}</label>
              <input
                type={field.type}
                id={field.name}
                name={field.name}
                placeholder={field.placeholder}
                value={form[field.name]}
                onChange={handleInputChange}
                required
              />
            </div>
          ))}

          <div className="form-row">
            {VEHICLE_FIELDS.map((field) => (
              <div key={field.name} className="form-group">
                <label htmlFor={field.name}>{field.label}</label>
                <input
                  type="text"
                  id={field.name}
                  name={field.name}
                  placeholder={field.placeholder}
                  className={field.className}
                  value={form[field.name]}
                  onChange={handleInputChange}
                  required
                />
              </div>
            ))}
          </div>

          <div className="form-group">
            <label htmlFor="layanan">Pilih Layanan</label>
            <select
              id="layanan"
              name="layanan"
              value={form.layanan}
              onChange={handleInputChange}
              required
            >
              <option value="" disabled>
                -- Pilih Jenis Layanan --
              </option>
              <option value="On-Site">On-Site (Datang ke Bengkel)</option>
              <option value="Home Service">Home Service</option>
            </select>
          </div>

          {form.layanan === "Home Service" && (
            <div className="lokasi-box">
              <label>Lokasi Home Service (GPS):</label>
              <button type="button" className="btn-secondary" onClick={handleAmbilLokasi}>
                📍 Ambil Titik Lokasi Saya
              </button>
              <p
                className="status-lokasi"
                style={lokasiInfo.success ? { color: "#16a34a", fontWeight: "bold" } : undefined}
              >
                {lokasiInfo.text}
              </p>
            </div>
          )}

          <div className="form-row">
            <div className="form-group">
              <label htmlFor="tanggalReservasi">Tanggal Servis</label>
              <input
                type="date"
                id="tanggalReservasi"
                name="tanggalReservasi"
                min={minDate}
                value={form.tanggalReservasi}
                onChange={handleInputChange}
                required
              />
            </div>
            <div className="form-group">
              <label htmlFor="jamServis">Jam Servis</label>
              <select
                id="jamServis"
                name="jamServis"
                value={form.jamServis}
                onChange={handleInputChange}
                required
              >
                <option value="">-- Pilih Jam --</option>
                {form.tanggalReservasi &&
                  jamList.map((jam) => {
                    const jamAngka = parseInt(jam.split(":")[0], 10);
                    const isPastHour =
                      form.tanggalReservasi === todayStr && jamAngka <= currentHour;
                    const isBooked = bookedForSelectedDate[sanitizeJamKey(jam)] === true;

                    return (
                      <option
                        key={jam}
                        value={jam}
                        disabled={isPastHour || isBooked}
                        style={
                          isPastHour || isBooked
                            ? { color: "#9ca3af", backgroundColor: "#f3f4f6" }
                            : undefined
                        }
                      >
                        {jam}
                        {isPastHour
                          ? " (Sudah Lewat)"
                          : isBooked
                          ? " (Penuh / Sudah Di-booking)"
                          : ""}
                      </option>
                    );
                  })}
              </select>
            </div>
          </div>

          <div className="form-group">
            <div
              style={{
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                marginBottom: "4px",
              }}
            >
              <label htmlFor="keluhan" style={{ marginBottom: 0 }}>
                Keluhan
              </label>
              <small
                style={{
                  color: form.keluhan.length >= 240 ? "#ef4444" : "#6b7280",
                  fontSize: "12px",
                  fontWeight: "bold",
                }}
              >
                {form.keluhan.length}/250
              </small>
            </div>
            <textarea
              id="keluhan"
              name="keluhan"
              rows="3"
              maxLength={250}
              placeholder="Jelaskan keluhan mobil Anda..."
              style={{ resize: "none" }}
              value={form.keluhan}
              onChange={handleInputChange}
            />
          </div>

          <button type="submit" className="btn-primary" disabled={isSubmitting}>
            {isSubmitting ? "Mengirim Reservasi..." : "Kirim Reservasi Sekarang"}
          </button>
        </form>
      )}
    </div>
  );
}