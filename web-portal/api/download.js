import { verifyDownloadToken } from "./_lib/token.js";

const DEFAULT_GITHUB_REPO = "mdenifahw/My-SeeHear";

/**
 * Menentukan repositori GitHub secara otomatis:
 * 1. Env `GITHUB_REPO` (jika diatur manual di Vercel)
 * 2. Env bawaan Vercel `VERCEL_GIT_REPO_OWNER` + `VERCEL_GIT_REPO_SLUG`
 * 3. Fallback default `mdenifahw/My-SeeHear`
 */
function resolveGithubRepo() {
  if (process.env.GITHUB_REPO) return process.env.GITHUB_REPO.trim();
  if (process.env.VERCEL_GIT_REPO_OWNER && process.env.VERCEL_GIT_REPO_SLUG) {
    return `${process.env.VERCEL_GIT_REPO_OWNER}/${process.env.VERCEL_GIT_REPO_SLUG}`;
  }
  return DEFAULT_GITHUB_REPO;
}

/**
 * Mendapatkan URL unduhan langsung (temporary signed CDN URL) dari GitHub Releases.
 * Menggunakan redirect 302 agar tidak terkena batas payload 4.5 MB pada Vercel Serverless Function
 * (APK My SeeHear berukuran ~15 MB).
 */
async function resolveDownloadUrl(platform) {
  const directEnv = platform === "desktop" ? process.env.DESKTOP_DOWNLOAD_URL : process.env.APK_DOWNLOAD_URL;
  if (directEnv) {
    return { url: directEnv.trim() };
  }

  const repo = resolveGithubRepo();
  const ghHeaders = {
    Accept: "application/vnd.github+json",
    "User-Agent": "MySeeHear-QR-Portal",
  };
  if (process.env.GITHUB_TOKEN) {
    ghHeaders.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
  }

  const relRes = await fetch(`https://api.github.com/repos/${repo}/releases/latest`, { headers: ghHeaders });
  if (relRes.status === 404) {
    return {
      errorStatus: 503,
      errorTitle: "File APK Belum Dirilis di GitHub Releases",
      errorBody: `Repositori <code>${repo}</code> belum memiliki GitHub Release publik (atau repo bersifat Private dan belum diberi <code>GITHUB_TOKEN</code>).<br><br>Jalankan <code>git tag v1.0.2 &amp;&amp; git push origin v1.0.2</code> (atau unggah <strong>MySeeHear-Android.apk</strong> secara manual di menu Releases GitHub).`,
    };
  }
  if (!relRes.ok) {
    return {
      errorStatus: 502,
      errorTitle: "Gagal Menghubungi GitHub Releases",
      errorBody: `GitHub API mengembalikan HTTP ${relRes.status} untuk repositori <code>${repo}</code>.`,
    };
  }

  const release = await relRes.json();
  const extMatch = platform === "desktop" ? /\.(msi|exe|dmg|deb|appimage|zip)$/i : /\.apk$/i;
  const asset = (release.assets || []).find((a) => extMatch.test(a.name));
  if (!asset) {
    return {
      errorStatus: 503,
      errorTitle: platform === "desktop" ? "Installer Desktop Belum Tersedia di Release" : "File APK Tidak Ditemukan di Release",
      errorBody: `Release <code>${release.tag_name}</code> pada <code>${repo}</code> belum memiliki lampiran installer untuk <strong>${platform === "desktop" ? "Desktop (.msi / .zip)" : "Android (.apk)"}</strong>.`,
    };
  }

  // Untuk repo Private (dengan GITHUB_TOKEN): tukar asset API URL -> temporary signed S3 URL (tanpa membocorkan token)
  if (process.env.GITHUB_TOKEN) {
    const assetRes = await fetch(asset.url, {
      headers: {
        Accept: "application/octet-stream",
        Authorization: `Bearer ${process.env.GITHUB_TOKEN}`,
        "User-Agent": "MySeeHear-QR-Portal",
      },
      redirect: "manual",
    });
    const signedLocation = assetRes.headers.get("location");
    if (signedLocation) {
      return { url: signedLocation };
    }
  }

  // Untuk repo Public: langsung arahkan ke browser_download_url GitHub CDN
  return { url: asset.browser_download_url };
}

function renderHtml(title, heading, body) {
  return `<!doctype html>
<html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="robots" content="noindex,nofollow"><title>${title} — My SeeHear</title>
<style>body{font-family:system-ui,sans-serif;background:#F4F7FC;color:#141C2F;display:grid;place-items:center;min-height:100vh;margin:0;padding:20px}
.card{background:#fff;border:1px solid #DCE6F7;border-radius:20px;padding:24px;max-width:460px;line-height:1.55}
h1{font-size:1.18rem;margin:0 0 10px;color:#0B162C}p{font-size:.92rem;color:#64748B;margin:0}
code{background:#EAF1FE;color:#4A7CE0;padding:2px 6px;border-radius:6px;font-size:.86rem}</style></head>
<body><div class="card"><h1>${heading}</h1><p>${body}</p></div></body></html>`;
}

export default async function handler(req, res) {
  if (req.method !== "GET") {
    return res.status(405).send("Method Not Allowed");
  }

  const src = req.query?.src;
  const token = req.query?.token;
  let platform = "android";

  if (src === "qr") {
    platform = req.query?.platform === "desktop" ? "desktop" : "android";
  } else if (src === "desktop" || (src === "web" && req.query?.platform === "desktop")) {
    platform = "desktop";
  } else if (token) {
    const check = verifyDownloadToken(token);
    if (!check.ok || check.payload.k !== "download") {
      res.setHeader("Content-Type", "text/html; charset=utf-8");
      return res.status(403).send(
        renderHtml("Akses Ditolak", "Unduhan Ditolak (403)", `${check.reason || "Token tidak valid."} Pindai QR Code resmi di halaman utama My SeeHear.`),
      );
    }
    platform = check.payload.p;
  } else {
    res.setHeader("Content-Type", "text/html; charset=utf-8");
    return res.status(403).send(
      renderHtml("Gunakan QR Code", "Pindai QR Code untuk Mengunduh", "Buka halaman utama Portal <strong>My SeeHear</strong> lalu pindai QR Code menggunakan kamera HP Anda."),
    );
  }

  try {
    const result = await resolveDownloadUrl(platform);
    if (result.errorStatus) {
      res.setHeader("Content-Type", "text/html; charset=utf-8");
      return res.status(result.errorStatus).send(renderHtml(result.errorTitle, result.errorTitle, result.errorBody));
    }

    res.setHeader("Cache-Control", "no-store, max-age=0");
    res.setHeader("Location", result.url);
    return res.status(302).end();
  } catch (err) {
    res.setHeader("Content-Type", "text/html; charset=utf-8");
    return res.status(502).send(renderHtml("Gagal Mengunduh", "Gagal Menyiapkan Unduhan", err.message));
  }
}
