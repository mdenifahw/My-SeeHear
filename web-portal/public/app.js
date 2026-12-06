// Sapaan waktu & tanggal lokal Indonesia
const greetingEl = document.getElementById("greeting-text");
const dateEl = document.getElementById("today-date");
const qrBox = document.getElementById("universal-qr-box");

const now = new Date();
const hour = now.getHours();
const greeting =
  hour < 11 ? "Selamat pagi" : hour < 15 ? "Selamat siang" : hour < 18 ? "Selamat sore" : "Selamat malam";

if (greetingEl) greetingEl.textContent = greeting;
if (dateEl) {
  dateEl.textContent = new Intl.DateTimeFormat("id-ID", {
    day: "2-digit",
    month: "long",
    year: "numeric",
  }).format(now);
}

// Muat 1 Universal QR Code secara otomatis saat halaman dibuka
async function loadUniversalQr() {
  try {
    const res = await fetch("/api/qr-universal");
    if (!res.ok) throw new Error("Gagal memuat QR");
    const data = await res.json();
    qrBox.innerHTML = data.qrSvg;
  } catch {
    qrBox.innerHTML = `<div class="qr-loading">QR Code gagal dimuat. Muat ulang halaman.</div>`;
  }
}

loadUniversalQr();
