export function getLocalDateString(d = new Date()) {
  const yyyy = d.getFullYear();
  const mm = String(d.getMonth() + 1).padStart(2, "0");
  const dd = String(d.getDate()).padStart(2, "0");
  return `${yyyy}-${mm}-${dd}`;
}

export function sanitizeJamKey(jamStr) {
  return String(jamStr || "").replace(/[\.\:\#\$\[\]\s]/g, "_");
}

export const INPUT_SANITIZERS = {
  nama: (val) => val.replace(/[^a-zA-Z0-9. ']/g, ""),
  whatsapp: (val) => val.replace(/[^0-9]/g, ""),
  platNomor: (val) => val.toUpperCase().replace(/[^A-Z0-9 ]/g, ""),
  keluhan: (val) => val.slice(0, 250),
};

export function validateReservasiForm(form, { isBengkelOpen, latitude, longitude }) {
  const rules = [
    {
      invalid: !form.nama.trim() || !/^[a-zA-Z0-9. ']+$/.test(form.nama.trim()),
      message: "NAMA TIDAK VALID!\n\nMasukkan nama dengan benar!",
    },
    {
      invalid: !/^[0-9]+$/.test(form.whatsapp) || form.whatsapp.length < 8 || form.whatsapp.length > 16,
      message: "NOMOR WHATSAPP TIDAK VALID!\n\nNomor WhatsApp harus terdiri dari 8 hingga 16 digit angka.",
    },
    {
      invalid: !form.whatsapp.startsWith("0") && !form.whatsapp.startsWith("62"),
      message: "NOMOR WHATSAPP TIDAK VALID!\n\nNomor WhatsApp harus diawali dengan angka '0' atau '62'.",
    },
    {
      invalid: !form.platNomor.trim() || !/^[a-zA-Z0-9 ]+$/.test(form.platNomor.trim()),
      message: "PLAT NOMOR TIDAK VALID!\n\nMasukkan plat dengan benar dan sesuai!",
    },
    {
      invalid: !form.jenisMobil.trim(),
      message: "Silakan masukkan Jenis Mobil terlebih dahulu!",
    },
    {
      invalid: !form.layanan,
      message: "Silakan pilih Jenis Layanan terlebih dahulu!",
    },
    {
      invalid: !form.tanggalReservasi,
      message: "Silakan pilih Tanggal Servis terlebih dahulu!",
    },
  ];

  if (form.tanggalReservasi) {
    const todayStr = getLocalDateString();
    const isTodayOrPast = form.tanggalReservasi <= todayStr;

    rules.push(
      {
        invalid: !isBengkelOpen && isTodayOrPast,
        message: "RESERVASI GAGAL!\n\nBengkel kami sedang libur hari ini. Silakan pilih jadwal reservasi mulai besok.",
      },
      {
        invalid: form.layanan === "Home Service" && isTodayOrPast,
        message: "RESERVASI GAGAL!\n\nLayanan Home Service hanya dapat dipesan minimal H+1 (besok). Silakan ubah tanggal servis Anda.",
      }
    );
  }

  rules.push(
    {
      invalid: form.layanan === "Home Service" && (!latitude || !longitude),
      message: "Silahkan klik tombol 'Ambil Titik Lokasi Saya' terlebih dahulu untuk layanan Home Service!",
    },
    {
      invalid: !form.jamServis,
      message: "Silahkan pilih Jam Servis yang masih tersedia!",
    }
  );

  const failed = rules.find((r) => r.invalid);
  return failed ? failed.message : null;
}