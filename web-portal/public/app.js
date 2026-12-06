const greetingEl = document.getElementById("greeting-text");
const dateEl = document.getElementById("today-date");
const qrBox = document.getElementById("universal-qr-box");

const now = new Date();
const hour = now.getHours();
const greeting =
  hour < 11 ? "SELAMAT PAGI" : hour < 15 ? "SELAMAT SIANG" : hour < 18 ? "SELAMAT SORE" : "SELAMAT MALAM";

if (greetingEl) greetingEl.textContent = `${greeting} • MY SEEHEAR`;
if (dateEl) {
  dateEl.textContent = new Intl.DateTimeFormat("id-ID", {
    day: "2-digit",
    month: "long",
    year: "numeric",
  }).format(now);
}

async function loadUniversalQr() {
  if (!qrBox) return;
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
