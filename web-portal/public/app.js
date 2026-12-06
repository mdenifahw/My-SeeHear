const qrBox = document.getElementById("universal-qr-box");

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
