const API_BASE_URL = "https://km-be-orpin.vercel.app/api";

export async function fetchStatusBengkel(token) {
  const response = await fetch(`${API_BASE_URL}/status?token=${encodeURIComponent(token || "")}`);
  const data = await response.json();
  if (!response.ok) {
    throw new Error(data.message || "QR Code tidak berlaku");
  }
  return data;
}

export async function submitReservasi(token, payload) {
  const response = await fetch(`${API_BASE_URL}/reservasi`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ token, ...payload }),
  });
  const data = await response.json();
  if (!response.ok) {
    throw new Error(data.message || "Gagal mengirim reservasi");
  }
  return data;
}