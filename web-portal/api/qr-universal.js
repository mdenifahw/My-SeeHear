import QRCode from "qrcode";
import { getOrigin } from "./_lib/token.js";

/**
 * Menghasilkan 1 Universal QR Code (SVG) yang dapat dipindai oleh seluruh perangkat
 * untuk langsung mengunduh dan memasang aplikasi My SeeHear tanpa perlu memasukkan kode sesi rapat.
 */
export default async function handler(req, res) {
  if (req.method !== "GET") {
    return res.status(405).json({ error: "Gunakan metode GET." });
  }

  const origin = getOrigin(req);
  const targetUrl = `${origin}/api/download?src=qr`;

  const qrSvg = await QRCode.toString(targetUrl, {
    type: "svg",
    width: 260,
    margin: 2,
    color: { dark: "#0B162C", light: "#FFFFFF" },
  });

  res.setHeader("Cache-Control", "public, max-age=300");
  return res.status(200).json({
    qrSvg,
    appName: "My SeeHear",
    platform: "Android",
  });
}
