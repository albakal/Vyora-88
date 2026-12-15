import { HttpAuthError, verifyFirebaseIdToken } from "./firebaseAuth.mjs";
import { createS3PresignedUrl, resolveS3Config } from "./sigv4.mjs";
import {
  assertQuotaBeforeUpload,
  computeUsageSummary,
  getMonthlyUsage,
  recordClassBRead,
  recordUploadConfirmed,
  resolveQuotaConfig,
} from "./quota.mjs";
import {
  handleAdminPaymentConfigGet,
  handleAdminPaymentConfigSave,
  handleAdminWhatsappSave,
  handleCreatePaymentCheckout,
  handlePaymentOrderStatus,
  handlePaymentReturnPage,
  handlePaymentWebhook,
  handleSupportWhatsappRedirect,
  resolvePaymentConfig,
  resolveWhatsappTarget,
} from "./payments.mjs";
import {
  getFirestoreAccessToken,
  getFirestoreDoc,
  resolveDatabaseId,
  resolveServiceAccount,
} from "./firestoreRest.mjs";
import {
  handleAdminDeleteBackupPool,
  handleAdminSaveBackupPool,
  handleVyoraBackupRequest,
  resolveBackupConfig,
} from "./vyoraBackupProxy.mjs";

const ALLOWED_FOLDERS = {
  videos: { maxBytes: 80 * 1024 * 1024, exts: new Set(["mp4", "mov", "webm"]), defaultMime: "video/mp4" },
  thumbnails: { maxBytes: 5 * 1024 * 1024, exts: new Set(["jpg", "jpeg", "png", "webp"]), defaultMime: "image/jpeg" },
  avatars: { maxBytes: 5 * 1024 * 1024, exts: new Set(["jpg", "jpeg", "png", "webp"]), defaultMime: "image/jpeg" },
  chat_media: { maxBytes: 50 * 1024 * 1024, exts: new Set(["jpg", "jpeg", "png", "webp", "mp4", "m4a", "mp3"]), defaultMime: "application/octet-stream" },
  sounds: { maxBytes: 15 * 1024 * 1024, exts: new Set(["m4a", "mp3", "aac", "ogg"]), defaultMime: "audio/mp4" },
};

const DEFAULT_APK_DOWNLOAD_URL =
  "https://github.com/albakal/Vyora-88/releases/download/Vyora_APK/VYORA.apk";
const DEFAULT_APP_ADS_TXT =
  "google.com, pub-3888834309797169, DIRECT, f08c47fec0942fa0\n";
const APK_DOWNLOAD_URL_KV_KEY = "config:apk_download_url";
const APP_LATEST_VERSION_KV_KEY = "config:app_latest_version";
const APP_MIN_VERSION_KV_KEY = "config:app_min_supported_version";
const APP_FORCE_MANDATORY_KV_KEY = "config:app_force_mandatory";
const APP_UPDATE_MESSAGE_KV_KEY = "config:app_update_message";
const APP_PROMPT_ENABLED_KV_KEY = "config:app_prompt_enabled";

const ADMIN_EMAILS = new Set([
  "mahmoudomran324@gmail.com",
  "omranyehya210@gmail.com",
]);
const ANDROID_PACKAGE_NAME = "com.aistudio.vyora.m9x7kp";
const DEFAULT_ANDROID_SHA256_FINGERPRINTS = [
  "7D:E0:D7:92:D4:81:17:E1:43:65:F2:C5:37:5A:56:C3:F7:89:7B:CB:8C:CC:65:CC:5F:09:79:A8:B1:E7:1F:AC",
  "F2:C2:F7:BF:A8:D2:7D:5D:A7:A9:D8:EF:5B:69:C7:44:E4:CC:6B:83:73:F0:45:94:56:B7:3B:BE:E5:6C:51:42",
];

function resolveAndroidSha256Fingerprints(env = {}) {
  const seen = new Set(DEFAULT_ANDROID_SHA256_FINGERPRINTS);
  const extraRaw = String(env?.ANDROID_SHA256_CERT_FINGERPRINTS || "").trim();
  if (extraRaw) {
    for (const part of extraRaw.split(",")) {
      const normalized = part.trim().toUpperCase();
      if (/^([0-9A-F]{2}:){31}[0-9A-F]{2}$/.test(normalized)) {
        seen.add(normalized);
      }
    }
  }
  return Array.from(seen);
}

function buildFallbackUrlWithAttempted(url) {
  const fallbackObj = new URL(url.toString());
  fallbackObj.searchParams.set("attempted", "1");
  return fallbackObj.toString();
}

function buildAndroidChromeIntentUrl({ hostPath, queryString = "", fallbackUrl = "" }) {
  const cleanHostPath = String(hostPath || "channels").replace(/^\/+/, "");
  const queryPart = queryString ? `?${queryString}` : "";
  const fallbackPart = fallbackUrl
    ? `;S.browser_fallback_url=${encodeURIComponent(fallbackUrl)}`
    : "";
  return `intent://${cleanHostPath}${queryPart}#Intent;scheme=vyora;package=${ANDROID_PACKAGE_NAME}${fallbackPart};end`;
}

function normalizeVersion(raw) {
  return String(raw || "").trim().replace(/[^0-9.]/g, "").slice(0, 32);
}

function parseVersionSegments(raw) {
  const norm = normalizeVersion(raw);
  if (!norm) return [];
  return norm.split(".").map((part) => {
    const num = parseInt(part, 10);
    return Number.isFinite(num) ? num : 0;
  });
}

function compareVersions(v1, v2) {
  const p1 = parseVersionSegments(v1);
  const p2 = parseVersionSegments(v2);
  const maxLen = Math.max(p1.length, p2.length);
  for (let i = 0; i < maxLen; i++) {
    const a = p1[i] ?? 0;
    const b = p2[i] ?? 0;
    if (a !== b) return a < b ? -1 : 1;
  }
  return 0;
}

function isVerifiedAdminUser(authUser, env = {}) {
  if (!authUser || !authUser.emailVerified || typeof authUser.email !== "string") {
    return false;
  }
  const email = authUser.email.trim().toLowerCase();
  if (ADMIN_EMAILS.has(email)) return true;
  const extraRaw = String(env?.ADMIN_EMAILS || "").trim();
  if (!extraRaw) return false;
  const extraSet = extraRaw
    .split(",")
    .map((e) => e.trim().toLowerCase())
    .filter(Boolean);
  return extraSet.includes(email);
}

async function resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps = {}, fetcher = fetch) {
  if (!authUser) return false;
  if (isVerifiedAdminUser(authUser, env)) return true;
  if (!authUser.uid) return false;

  const sa = await resolveServiceAccount(env);
  if (!sa) return false;
  try {
    const accessToken = await getFirestoreAccessToken(env, {
      fetcher,
      accessTokenOverride: deps.firestoreAccessTokenOverride,
      nowMs: deps.nowMs,
    });
    const doc = await getFirestoreDoc({
      projectId: firebaseProjectId,
      databaseId: resolveDatabaseId(env),
      accessToken,
      path: `admins/${authUser.uid}`,
      fetcher,
    });
    if (!doc || !doc.data) return false;
    if (doc.data.role === "super_admin") return true;
    const perms = doc.data.permissions;
    if (!Array.isArray(perms)) return true;
    return perms.includes("settings");
  } catch {
    return false;
  }
}

function normalizeHttpsUrl(rawUrl, maxLen = 2000) {
  const trimmed = String(rawUrl || "").trim().slice(0, maxLen);
  if (!trimmed) return "";
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== "https:") return "";
    return parsed.toString();
  } catch {
    return "";
  }
}

function normalizeCompareDownloadUrl(rawUrl) {
  const trimmed = String(rawUrl || "").trim().split("#")[0].trim().slice(0, 500);
  if (!trimmed) return "";
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== "https:") return "";
    let serialized = `${parsed.protocol}//${parsed.host.toLowerCase()}${parsed.pathname}${parsed.search}`;
    if (!parsed.search && serialized.endsWith("/")) {
      serialized = serialized.slice(0, -1);
    }
    return serialized;
  } catch {
    return "";
  }
}

async function resolveApkDownloadUrl(env) {
  if (env?.USAGE_KV && typeof env.USAGE_KV.get === "function") {
    try {
      const fromKv = normalizeHttpsUrl(await env.USAGE_KV.get(APK_DOWNLOAD_URL_KV_KEY));
      if (fromKv) return fromKv;
    } catch {
      // fall back to env / default
    }
  }
  const fromEnv = normalizeHttpsUrl(env?.APK_DOWNLOAD_URL);
  return fromEnv || DEFAULT_APK_DOWNLOAD_URL;
}

async function resolveAppVersionConfig(env) {
  let downloadUrl = await resolveApkDownloadUrl(env);
  let latestVersion = "";
  let minSupportedVersion = "";
  let forceMandatory = false;
  let updateMessage = "";
  let promptEnabled = true;

  if (env?.USAGE_KV && typeof env.USAGE_KV.get === "function") {
    try {
      const kvLatest = await env.USAGE_KV.get(APP_LATEST_VERSION_KV_KEY);
      if (kvLatest) latestVersion = normalizeVersion(kvLatest);
      const kvMin = await env.USAGE_KV.get(APP_MIN_VERSION_KV_KEY);
      if (kvMin) minSupportedVersion = normalizeVersion(kvMin);
      const kvForce = await env.USAGE_KV.get(APP_FORCE_MANDATORY_KV_KEY);
      if (kvForce !== null && kvForce !== undefined) {
        forceMandatory = kvForce === "true" || kvForce === true;
      }
      const kvMsg = await env.USAGE_KV.get(APP_UPDATE_MESSAGE_KV_KEY);
      if (typeof kvMsg === "string") updateMessage = kvMsg.trim();
      const kvPrompt = await env.USAGE_KV.get(APP_PROMPT_ENABLED_KV_KEY);
      if (kvPrompt !== null && kvPrompt !== undefined) {
        promptEnabled = kvPrompt !== "false" && kvPrompt !== false;
      }
    } catch {
      // fallback
    }
  }

  if (!latestVersion && env?.APP_LATEST_VERSION) {
    latestVersion = normalizeVersion(env.APP_LATEST_VERSION);
  }
  if (!minSupportedVersion && env?.APP_MIN_VERSION) {
    minSupportedVersion = normalizeVersion(env.APP_MIN_VERSION);
  }
  if (!forceMandatory && (env?.APP_FORCE_MANDATORY === "true" || env?.APP_FORCE_MANDATORY === true)) {
    forceMandatory = true;
  }
  if (!updateMessage && env?.APP_UPDATE_MESSAGE) {
    updateMessage = String(env.APP_UPDATE_MESSAGE).trim();
  }
  if (env?.APP_PROMPT_ENABLED === "false" || env?.APP_PROMPT_ENABLED === false) {
    if (!(env?.USAGE_KV && typeof env.USAGE_KV.get === "function")) {
      promptEnabled = false;
    }
  }

  return {
    downloadUrl,
    latestVersion,
    minSupportedVersion,
    forceMandatory,
    updateMessage,
    promptEnabled,
  };
}

function escapeHtml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function jsonResponse(status, data, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "Access-Control-Allow-Origin": "*",
      ...extraHeaders,
    },
  });
}

async function renderInvitePageResponse(request, url, env) {
  const lowerPath = url.pathname.toLowerCase();
  const pathTail = lowerPath.startsWith("/invite/") ? url.pathname.slice(8).split("/")[0] : "";
  const rawRef = String(
    url.searchParams.get("vyora_ref") ||
      url.searchParams.get("ref") ||
      url.searchParams.get("code") ||
      pathTail ||
      ""
  )
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9_-]/g, "")
    .slice(0, 16);
  const downloadUrl = await resolveApkDownloadUrl(env);
  const deepLink = rawRef
    ? `vyora://invite?ref=${encodeURIComponent(rawRef)}`
    : "vyora://invite";
  const clipboardToken = rawRef ? `vyora-invite:${rawRef}` : "";
  const safeHtmlRef = escapeHtml(rawRef || "VYORA");
  const safeDownloadUrl = escapeHtml(downloadUrl);
  const safeDeepLink = escapeHtml(deepLink);
  const html = `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>دعوة للانضمام إلى VYORA</title>
  <style>
    body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:linear-gradient(160deg,#090912,#1c1038);color:#fff;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:20px}
    .card{max-width:420px;width:100%;background:rgba(20,22,38,.92);border:1px solid rgba(34,211,238,.35);border-radius:22px;padding:28px;text-align:center;box-shadow:0 20px 60px rgba(0,0,0,.5)}
    .logo{font-size:34px;font-weight:900;letter-spacing:4px;background:linear-gradient(90deg,#7c3aed,#22d3ee,#ec4899);-webkit-background-clip:text;-webkit-text-fill-color:transparent;margin-bottom:8px}
    .ref{display:inline-block;padding:6px 14px;border-radius:10px;background:rgba(34,211,238,.14);color:#22d3ee;font-weight:700;margin:10px 0}
    .btn{display:block;width:100%;box-sizing:border-box;padding:15px 18px;border-radius:14px;text-decoration:none;font-weight:700;font-size:16px;margin-top:12px;cursor:pointer;border:0}
    .primary{background:linear-gradient(90deg,#7c3aed,#ec4899);color:#fff}
    .secondary{background:rgba(255,255,255,.08);color:#22d3ee;border:1px solid rgba(34,211,238,.4)}
    .hint{font-size:13px;color:#b8c0d9;line-height:1.6;margin-top:16px}
  </style>
</head>
<body>
  <div class="card">
    <div class="logo">VYORA</div>
    <h2>دعاك صديقك للانضمام إلى VYORA</h2>
    <div class="ref">كود الدعوة: ${safeHtmlRef}</div>
    <p class="hint">قم بتحميل تطبيق VYORA وتثبيته ثم سجّل الدخول بحساب جوجل ليتم ربط الدعوة تلقائياً في حساب صديقك.</p>
    <a class="btn primary" id="dlBtn" href="${safeDownloadUrl}">تنزيل تطبيق VYORA الآن (APK)</a>
    <a class="btn secondary" href="${safeDeepLink}">فتح تطبيق VYORA مباشرة</a>
    <p class="hint">Download VYORA &amp; sign in with Google to auto-link your invite automatically.</p>
  </div>
  <script>
    (function(){
      var token = ${JSON.stringify(clipboardToken)};
      var dlBtn = document.getElementById("dlBtn");
      function copyInviteToken(){
        if (token && navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(token).catch(function(){});
        }
      }
      if (dlBtn) {
        dlBtn.addEventListener("click", copyInviteToken);
      }
    })();
  </script>
</body>
</html>`;
  return new Response(request.method === "HEAD" ? null : html, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

async function renderWatchPageResponse(request, url, env) {
  const lowerPath = url.pathname.toLowerCase();
  const pathTail = lowerPath.startsWith("/watch/") ? url.pathname.slice(7).split("/")[0] : "";
  const rawVid = String(url.searchParams.get("vid") || url.searchParams.get("id") || pathTail || "")
    .trim()
    .slice(0, 128);
  const safeVideoUrl = normalizeHttpsUrl(url.searchParams.get("v") || url.searchParams.get("video") || "", 2000);
  const safePosterUrl = normalizeHttpsUrl(url.searchParams.get("p") || url.searchParams.get("poster") || "", 2000);
  const rawTitle = String(url.searchParams.get("t") || url.searchParams.get("title") || "")
    .trim()
    .slice(0, 140) || "شاهد هذا الفيديو على VYORA";
  const rawAuthor = String(url.searchParams.get("u") || url.searchParams.get("author") || "")
    .trim()
    .slice(0, 64);

  const paramDownloadUrl = normalizeHttpsUrl(url.searchParams.get("dl") || "", 500);
  const downloadUrl = paramDownloadUrl || await resolveApkDownloadUrl(env);
  const deepParams = new URLSearchParams();
  if (rawVid) deepParams.set("vid", rawVid);
  if (safeVideoUrl) deepParams.set("v", safeVideoUrl);
  const deepLink = deepParams.toString() ? `vyora://watch?${deepParams.toString()}` : "vyora://watch";

  const safeTitle = escapeHtml(rawTitle);
  const safeAuthor = escapeHtml(rawAuthor ? `@${rawAuthor.replace(/^@+/, "")}` : "VYORA Creator");
  const safeDownloadUrl = escapeHtml(downloadUrl);
  const safeDeepLink = escapeHtml(deepLink);
  const escapedVideoSrc = escapeHtml(safeVideoUrl);
  const escapedPoster = escapeHtml(safePosterUrl);

  const fallbackBoxMarkup = `<div id="vyoraFallback" class="empty-video"${safeVideoUrl ? ' style="display:none"' : ""}>يمكنك مشاهدة الفيديو مباشرة من داخل تطبيق VYORA أو تنزيل أحدث نسخة أدناه.</div>`;
  const playerMarkup = safeVideoUrl
    ? `<video id="vyoraPlayer" controls playsinline preload="metadata"${escapedPoster ? ` poster="${escapedPoster}"` : ""} src="${escapedVideoSrc}"></video>${fallbackBoxMarkup}`
    : fallbackBoxMarkup;

  const ogVideoTag = safeVideoUrl ? `\n  <meta property="og:video" content="${escapedVideoSrc}" />` : "";
  const ogImageTag = safePosterUrl ? `\n  <meta property="og:image" content="${escapedPoster}" />` : "";

  const html = `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>${safeTitle} — VYORA</title>
  <meta property="og:type" content="video.other" />
  <meta property="og:title" content="${safeTitle}" />
  <meta property="og:description" content="شاهد الفيديو من ${safeAuthor} وقم بتنزيل تطبيق VYORA" />${ogVideoTag}${ogImageTag}
  <style>
    body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:linear-gradient(160deg,#090912,#1c1038);color:#fff;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:18px}
    .card{max-width:460px;width:100%;background:rgba(20,22,38,.94);border:1px solid rgba(34,211,238,.35);border-radius:22px;padding:22px;box-shadow:0 22px 64px rgba(0,0,0,.55)}
    .brand{display:flex;align-items:center;justify-content:center;gap:10px;margin-bottom:12px}
    .logo{font-size:28px;font-weight:900;letter-spacing:4px;background:linear-gradient(90deg,#7c3aed,#22d3ee,#ec4899);-webkit-background-clip:text;-webkit-text-fill-color:transparent}
    .author{display:inline-block;padding:5px 12px;border-radius:999px;background:rgba(124,58,237,.2);color:#22d3ee;font-size:13px;font-weight:700;margin-bottom:10px}
    h1{font-size:18px;line-height:1.5;margin:0 0 14px;color:#f8fafc}
    video{width:100%;max-height:62vh;border-radius:16px;background:#000;display:block;outline:none}
    .empty-video{padding:28px 16px;border-radius:16px;background:rgba(255,255,255,.05);color:#cbd5e1;text-align:center;font-size:14px;line-height:1.6}
    .btn{display:block;width:100%;box-sizing:border-box;padding:15px 18px;border-radius:14px;text-decoration:none;text-align:center;font-weight:800;font-size:15px;margin-top:12px;cursor:pointer;border:0}
    .primary{background:linear-gradient(90deg,#7c3aed,#ec4899);color:#fff}
    .secondary{background:rgba(255,255,255,.08);color:#22d3ee;border:1px solid rgba(34,211,238,.4)}
    .hint{font-size:12px;color:#b8c0d9;line-height:1.6;margin-top:14px;text-align:center}
  </style>
</head>
<body>
  <main class="card">
    <div class="brand">
      <svg width="30" height="30" viewBox="0 0 32 32" fill="none" aria-hidden="true">
        <rect width="32" height="32" rx="9" fill="#7c3aed"/>
        <path d="M12 9.5L23 16L12 22.5V9.5Z" fill="#22d3ee"/>
      </svg>
      <div class="logo">VYORA</div>
    </div>
    <div class="author">${safeAuthor}</div>
    <h1>${safeTitle}</h1>
    ${playerMarkup}
    <a class="btn primary" id="dlApkBtn" href="${safeDownloadUrl}">تنزيل تطبيق VYORA الآن (APK)</a>
    <a class="btn secondary" id="openAppBtn" href="${safeDeepLink}">فتح في تطبيق VYORA</a>
    <p class="hint">Watch on the web or download VYORA to enjoy live streams, channels, and short videos.</p>
  </main>
  <script>
    (function(){
      var p = document.getElementById("vyoraPlayer");
      var f = document.getElementById("vyoraFallback");
      if (p && f) {
        p.addEventListener("error", function(){
          p.style.display = "none";
          f.style.display = "block";
        });
      }
    })();
  </script>
</body>
</html>`;
  return new Response(request.method === "HEAD" ? null : html, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

function extractChannelPathTail(pathname) {
  const lower = pathname.toLowerCase();
  const prefixes = [
    "/channel/",
    "/channels/",
    "/tv/",
    "/live/",
    "/c/",
    "/ch/",
    "/stream/",
    "/v1/channel/",
    "/v1/channels/",
    "/v1/tv/",
    "/v1/live/",
    "/api/channel/",
    "/api/channels/",
  ];
  for (const prefix of prefixes) {
    if (lower.startsWith(prefix)) {
      const seg = pathname.slice(prefix.length).split("/")[0];
      try {
        return decodeURIComponent(seg);
      } catch {
        return seg;
      }
    }
  }
  return "";
}

async function renderChannelPageResponse(request, url, env, { status = 200, forceDirectory = false } = {}) {
  const pathTail = forceDirectory ? "" : extractChannelPathTail(url.pathname);
  const rawSlug = String(url.searchParams.get("slug") || url.searchParams.get("vyora_slug") || pathTail || "")
    .trim()
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 64);
  const rawCid = String(
    url.searchParams.get("cid") ||
      url.searchParams.get("channelId") ||
      url.searchParams.get("id") ||
      url.searchParams.get("vyora_ch") ||
      ""
  )
    .trim()
    .slice(0, 128);
  const hasChannelTarget = Boolean(rawCid || rawSlug) && !forceDirectory;
  const rawName = String(url.searchParams.get("n") || url.searchParams.get("name") || "")
    .trim()
    .slice(0, 100) || (hasChannelTarget ? "قناة VYORA TV" : "قنوات VYORA TV المباشرة");
  const rawCategory = String(url.searchParams.get("c") || url.searchParams.get("category") || "")
    .trim()
    .slice(0, 48);

  const paramDownloadUrl = normalizeHttpsUrl(url.searchParams.get("dl") || "", 500);
  const downloadUrl = paramDownloadUrl || await resolveApkDownloadUrl(env);
  const deepParams = new URLSearchParams();
  if (rawCid) deepParams.set("cid", rawCid);
  if (rawSlug) deepParams.set("slug", rawSlug);
  const queryString = deepParams.toString();
  const hostPath = hasChannelTarget ? "channel" : "channels";
  const deepLink = queryString ? `vyora://${hostPath}?${queryString}` : `vyora://${hostPath}`;
  const fallbackUrl = buildFallbackUrlWithAttempted(url);
  const intentUrl = buildAndroidChromeIntentUrl({
    hostPath,
    queryString,
    fallbackUrl,
  });
  const clipboardToken = rawCid ? `vyora-channel:${rawCid}` : "";

  const safeName = escapeHtml(rawName);
  const safeCategory = escapeHtml(rawCategory || "VYORA TV");
  const safePathLabel = escapeHtml(hasChannelTarget ? `/channel/${rawSlug || rawCid}` : "/channels");
  const safeDownloadUrl = escapeHtml(downloadUrl);
  const safeDeepLink = escapeHtml(deepLink);
  const safeIntentUrl = escapeHtml(intentUrl);
  const buttonLabel = hasChannelTarget ? "فتح القناة داخل تطبيق VYORA" : "فتح قنوات VYORA TV في التطبيق";

  const html = `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>${safeName} — VYORA TV</title>
  <meta property="og:type" content="website" />
  <meta property="og:title" content="${safeName} — VYORA TV" />
  <meta property="og:description" content="شاهد ${safeName} مباشرة داخل تطبيق VYORA TV" />
  <style>
    body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:linear-gradient(160deg,#090912,#1c1038);color:#fff;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:20px}
    .card{max-width:440px;width:100%;background:rgba(20,22,38,.94);border:1px solid rgba(34,211,238,.38);border-radius:22px;padding:26px;text-align:center;box-shadow:0 22px 64px rgba(0,0,0,.55)}
    .logo{font-size:30px;font-weight:900;letter-spacing:3px;background:linear-gradient(90deg,#7c3aed,#22d3ee,#ec4899);-webkit-background-clip:text;-webkit-text-fill-color:transparent;margin-bottom:8px}
    .badge{display:inline-block;padding:5px 14px;border-radius:999px;background:rgba(34,211,238,.15);color:#22d3ee;font-size:13px;font-weight:700;margin:8px 0}
    h1{font-size:21px;line-height:1.4;margin:8px 0 6px;color:#f8fafc}
    .slug{font-size:12px;color:#94a3b8;margin-bottom:14px;direction:ltr}
    .btn{display:block;width:100%;box-sizing:border-box;padding:15px 18px;border-radius:14px;text-decoration:none;font-weight:800;font-size:15px;margin-top:12px;cursor:pointer;border:0}
    .primary{background:linear-gradient(90deg,#7c3aed,#ec4899);color:#fff}
    .secondary{background:rgba(255,255,255,.08);color:#22d3ee;border:1px solid rgba(34,211,238,.4)}
    .direct{display:inline-block;margin-top:12px;font-size:13px;color:#93c5fd;text-decoration:underline}
    .hint{font-size:13px;color:#b8c0d9;line-height:1.6;margin-top:14px}
  </style>
</head>
<body>
  <main class="card">
    <div class="logo">VYORA TV</div>
    <div class="badge">${safeCategory}</div>
    <h1>${safeName}</h1>
    <div class="slug">${safePathLabel}</div>
    <a class="btn primary" id="openChannelBtn" href="${safeIntentUrl}">${buttonLabel}</a>
    <a class="btn secondary" id="dlChannelApkBtn" href="${safeDownloadUrl}">تنزيل تطبيق VYORA الآن (APK)</a>
    <a class="direct" id="openChannelDirectBtn" href="${safeDeepLink}">الفتح المباشر عبر رابط التطبيق</a>
    <p class="hint">يتم توجيهك الآن تلقائياً إلى قنوات VYORA TV داخل التطبيق، أو قم بتنزيل التطبيق للانضمام والمشاهدة المباشرة.</p>
  </main>
  <script>
    (function(){
      var token = ${JSON.stringify(clipboardToken)};
      var dlBtn = document.getElementById("dlChannelApkBtn");
      var openBtn = document.getElementById("openChannelBtn");
      function copyChannelToken(){
        if (token && navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(token).catch(function(){});
        }
      }
      if (dlBtn) {
        dlBtn.addEventListener("click", copyChannelToken);
      }
      if (openBtn) {
        openBtn.addEventListener("click", copyChannelToken);
      }
      var intentUrl = ${JSON.stringify(intentUrl)};
      var alreadyAttempted = /[?&]attempted=1(?:&|$)/.test(window.location.search || "");
      if (!alreadyAttempted && /Android/i.test(navigator.userAgent || "")) {
        copyChannelToken();
        setTimeout(function(){
          window.location.replace(intentUrl);
        }, 80);
      }
    })();
  </script>
</body>
</html>`;
  return new Response(request.method === "HEAD" ? null : html, {
    status,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

function extractChatRoomPathTail(pathname) {
  const lower = pathname.toLowerCase();
  const prefixes = [
    "/chat/room/",
    "/chat/rooms/",
    "/chatroom/room/",
    "/chatrooms/room/",
    "/v1/chat/room/",
    "/api/chat/room/",
    "/chat/",
    "/chatroom/",
    "/chatrooms/",
    "/v1/chat/",
    "/api/chat/",
  ];
  for (const prefix of prefixes) {
    if (lower.startsWith(prefix)) {
      const seg = pathname.slice(prefix.length).split("/")[0].split("?")[0];
      try {
        return decodeURIComponent(seg);
      } catch {
        return seg;
      }
    }
  }
  return "";
}

async function renderChatRoomPageResponse(request, url, env, { status = 200 } = {}) {
  const pathTail = extractChatRoomPathTail(url.pathname);
  const rawRoomId = String(
    url.searchParams.get("roomId") ||
      url.searchParams.get("room") ||
      url.searchParams.get("id") ||
      url.searchParams.get("vyora_room") ||
      pathTail ||
      "room_global"
  )
    .trim()
    .slice(0, 128) || "room_global";

  const rawName = String(
    url.searchParams.get("name") ||
      url.searchParams.get("n") ||
      url.searchParams.get("roomName") ||
      ""
  )
    .trim()
    .slice(0, 100) || "غرفة شات فيورا";

  const paramDownloadUrl = normalizeHttpsUrl(url.searchParams.get("dl") || "", 500);
  const downloadUrl = paramDownloadUrl || await resolveApkDownloadUrl(env);
  const deepParams = new URLSearchParams();
  deepParams.set("roomId", rawRoomId);
  if (rawName && rawName !== "غرفة شات فيورا") {
    deepParams.set("name", rawName);
  }
  const queryString = deepParams.toString();
  const hostPath = "chat/room/" + encodeURIComponent(rawRoomId);
  const deepLink = `vyora://chat/room/${encodeURIComponent(rawRoomId)}`;
  const fallbackUrl = buildFallbackUrlWithAttempted(url);
  const intentUrl = buildAndroidChromeIntentUrl({
    hostPath,
    queryString,
    fallbackUrl,
  });
  const clipboardToken = `vyora-chatroom:${rawRoomId}`;

  const safeName = escapeHtml(rawName);
  const safeRoomId = escapeHtml(rawRoomId);
  const safeDownloadUrl = escapeHtml(downloadUrl);
  const safeDeepLink = escapeHtml(deepLink);
  const safeIntentUrl = escapeHtml(intentUrl);

  const html = `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>${safeName} — شات VYORA</title>
  <meta property="og:type" content="website" />
  <meta property="og:title" content="${safeName} — شات VYORA" />
  <meta property="og:description" content="انضم إلى غرفة ${safeName} الآن مباشرة في تطبيق VYORA" />
  <style>
    body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:linear-gradient(160deg,#120912,#2d1028);color:#fff;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:20px}
    .card{max-width:440px;width:100%;background:rgba(28,18,32,.95);border:1px solid rgba(244,114,182,.38);border-radius:24px;padding:28px 24px;text-align:center;box-shadow:0 24px 64px rgba(0,0,0,.6)}
    .logo{font-size:28px;font-weight:900;letter-spacing:3px;background:linear-gradient(90deg,#f472b6,#ec4899,#a855f7);-webkit-background-clip:text;-webkit-text-fill-color:transparent;margin-bottom:8px}
    .badge{display:inline-flex;align-items:center;gap:6px;padding:6px 14px;border-radius:999px;background:rgba(244,114,182,.18);color:#f472b6;font-size:13px;font-weight:700;margin:10px 0}
    .pulse{width:8px;height:8px;border-radius:50%;background:#10b981;box-shadow:0 0 8px #10b981}
    h1{font-size:22px;line-height:1.4;margin:12px 0 6px;color:#fdf2f8}
    .room-id{font-size:12px;color:#cbd5e1;margin-bottom:18px;direction:ltr;background:rgba(255,255,255,.06);padding:4px 10px;border-radius:8px;display:inline-block}
    .btn{display:block;width:100%;box-sizing:border-box;padding:15px 18px;border-radius:14px;text-decoration:none;font-weight:800;font-size:15px;margin-top:12px;cursor:pointer;border:0}
    .primary{background:linear-gradient(90deg,#ec4899,#a855f7);color:#fff;box-shadow:0 6px 20px rgba(236,72,153,.35)}
    .secondary{background:rgba(255,255,255,.08);color:#f472b6;border:1px solid rgba(244,114,182,.4)}
    .direct{display:inline-block;margin-top:14px;font-size:13px;color:#fbcfe8;text-decoration:underline}
    .hint{font-size:13px;color:#e2e8f0;line-height:1.6;margin-top:16px}
  </style>
</head>
<body>
  <main class="card">
    <div class="logo">VYORA CHAT 🌸</div>
    <div class="badge"><span class="pulse"></span> غرفة شات مباشرة</div>
    <h1>${safeName}</h1>
    <div class="room-id">ID: ${safeRoomId}</div>
    <a class="btn primary" id="openRoomBtn" href="${safeIntentUrl}">دخول الغرفة في تطبيق VYORA</a>
    <a class="btn secondary" id="dlRoomApkBtn" href="${safeDownloadUrl}">تنزيل تطبيق VYORA الآن (APK)</a>
    <a class="direct" id="openRoomDirectBtn" href="${safeDeepLink}">الفتح المباشر عبر رابط التطبيق</a>
    <p class="hint">يتم توجيهك الآن تلقائياً إلى الغرفة داخل تطبيق فيورا، أو حمّل التطبيق للانضمام والتواصل مع الأعضاء فوراً.</p>
  </main>
  <script>
    (function(){
      var token = ${JSON.stringify(clipboardToken)};
      var dlBtn = document.getElementById("dlRoomApkBtn");
      var openBtn = document.getElementById("openRoomBtn");
      function copyRoomToken(){
        if (token && navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(token).catch(function(){});
        }
      }
      if (dlBtn) dlBtn.addEventListener("click", copyRoomToken);
      if (openBtn) openBtn.addEventListener("click", copyRoomToken);
      var intentUrl = ${JSON.stringify(intentUrl)};
      var alreadyAttempted = /[?&]attempted=1(?:&|$)/.test(window.location.search || "");
      if (!alreadyAttempted && /Android/i.test(navigator.userAgent || "")) {
        copyRoomToken();
        setTimeout(function(){
          window.location.replace(intentUrl);
        }, 80);
      }
    })();
  </script>
</body>
</html>`;
  return new Response(request.method === "HEAD" ? null : html, {
    status,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

function buildPublicCdnUrl(env, requestUrl, objectKey) {
  const configured = (env.CDN_BASE_URL || "").trim().replace(/\/+$/, "");
  if (configured) {
    return `${configured}/${objectKey}`;
  }
  const origin = `${requestUrl.protocol}//${requestUrl.host}`;
  return `${origin}/cdn/${objectKey}`;
}

function validateSignRequest(body) {
  if (!body || typeof body !== "object") {
    return { error: "Invalid JSON payload" };
  }
  const folder = String(body.folder || "").trim();
  const ext = String(body.extension || "").trim().toLowerCase().replace(/^\./, "");
  const fileSizeBytes = Number(body.fileSizeBytes);

  const rule = ALLOWED_FOLDERS[folder];
  if (!rule) {
    return { error: `Unsupported upload folder: ${folder}` };
  }
  if (!rule.exts.has(ext)) {
    return { error: `Unsupported file extension .${ext} for ${folder}` };
  }
  if (!Number.isFinite(fileSizeBytes) || fileSizeBytes <= 0 || fileSizeBytes > rule.maxBytes) {
    return {
      error: `File size out of bounds for ${folder} (max ${Math.round(rule.maxBytes / (1024 * 1024))} MB)`,
    };
  }

  const contentType = String(body.contentType || rule.defaultMime).trim().slice(0, 120) || rule.defaultMime;
  return { folder, ext, fileSizeBytes: Math.floor(fileSizeBytes), contentType };
}

function parseByteRange(rangeHeader, totalSize) {
  if (!rangeHeader || !rangeHeader.startsWith("bytes=")) return null;
  const spec = rangeHeader.slice(6).split(",")[0].trim();
  const [startStr, endStr] = spec.split("-");
  let start = startStr === "" ? NaN : Number(startStr);
  let end = endStr === "" ? NaN : Number(endStr);

  if (Number.isNaN(start) && !Number.isNaN(end)) {
    const suffixLen = end;
    if (suffixLen <= 0) return null;
    start = Math.max(0, totalSize - suffixLen);
    end = totalSize - 1;
  } else {
    if (Number.isNaN(start) || start < 0 || start >= totalSize) return null;
    if (Number.isNaN(end) || end >= totalSize) end = totalSize - 1;
    if (end < start) return null;
  }
  return { offset: start, length: end - start + 1, end };
}

function buildCdnHeadersFromUpstream(upstreamHeaders, fallbackMime = "application/octet-stream") {
  const headers = new Headers();
  const copyKeys = ["content-type", "content-length", "content-range", "etag", "last-modified"];
  for (const key of copyKeys) {
    const val = upstreamHeaders.get(key);
    if (val) headers.set(key, val);
  }
  if (!headers.has("Content-Type")) {
    headers.set("Content-Type", fallbackMime);
  }
  headers.set("Accept-Ranges", "bytes");
  headers.set("Cache-Control", "public, max-age=31536000, immutable");
  headers.set("Access-Control-Allow-Origin", "*");
  headers.set("Access-Control-Expose-Headers", "Content-Length, Content-Range, Accept-Ranges, ETag");
  return headers;
}

export function createWorkerHandler(deps = {}) {
  const fetcher = deps.fetcher || fetch;

  return {
    async fetch(request, env, ctx) {
      try {
      const url = new URL(request.url);
      const lowerPath = url.pathname.toLowerCase();
      const clockNow = deps.nowMs ? new Date(deps.nowMs) : new Date();
      const s3 = resolveS3Config(env);
      const firebaseProjectId = (env.FIREBASE_PROJECT_ID || "tikto-514706-13d4b").trim();

      if (request.method === "OPTIONS") {
        return new Response(null, {
          status: 204,
          headers: {
            "Access-Control-Allow-Origin": "*",
            "Access-Control-Allow-Methods": "GET, POST, PATCH, DELETE, HEAD, OPTIONS",
            "Access-Control-Allow-Headers":
              "Authorization, Content-Type, Accept, Range, X-Requested-With, X-VYORA-API-Key, X-VYORA-Pool-Id, X-VYORA-Custom-Pool, x-chunk-index, x-chunk-offset",
          },
        });
      }

      if (request.method === "GET" && lowerPath === "/health") {
        const payCfg = await resolvePaymentConfig(env);
        const sa = await resolveServiceAccount(env);
        const waTarget = await resolveWhatsappTarget(env);
        const backupCfg = resolveBackupConfig(env);
        return jsonResponse(200, {
          ok: true,
          service: "vyora-b2-signer",
          provider: s3.provider,
          freeTierOnly: true,
          privateBucket: true,
          firebaseProjectId,
          b2Configured: Boolean(s3.endpointHost && s3.accessKeyId && s3.secretAccessKey),
          backupStorageConfigured: backupCfg.configured,
          backupStorageBaseUrl: backupCfg.baseUrl,
          kvBound: Boolean(env.USAGE_KV),
          paymentGatewayConfigured: Boolean(sa && payCfg.hmacSecret && payCfg.secretKey),
          paymentProvider: payCfg.provider,
          whatsappProxyConfigured: Boolean(waTarget && waTarget.value),
          apkDownloadUrl: await resolveApkDownloadUrl(env),
          versionConfig: await resolveAppVersionConfig(env),
        });
      }

      if (request.method === "GET" && url.pathname === "/v1/support/whatsapp") {
        return handleSupportWhatsappRedirect(url, env);
      }

      if (request.method === "GET" && url.pathname === "/v1/payments/return") {
        return handlePaymentReturnPage(url);
      }

      if (request.method === "POST" && url.pathname.startsWith("/v1/payments/webhook/")) {
        const provider = url.pathname.slice("/v1/payments/webhook/".length).split("/")[0];
        return handlePaymentWebhook({
          provider,
          request,
          url,
          env,
          firebaseProjectId,
          jsonResponse,
          deps,
        });
      }

      if ((request.method === "GET" || request.method === "HEAD") && lowerPath === "/app-ads.txt") {
        const adsTxt = String(env?.APP_ADS_TXT || DEFAULT_APP_ADS_TXT);
        return new Response(request.method === "HEAD" ? null : adsTxt, {
          status: 200,
          headers: {
            "Content-Type": "text/plain; charset=utf-8",
            "Cache-Control": "public, max-age=3600",
            "Access-Control-Allow-Origin": "*",
          },
        });
      }

      if ((request.method === "GET" || request.method === "HEAD") && lowerPath === "/.well-known/assetlinks.json") {
        const payload = JSON.stringify([
          {
            relation: ["delegate_permission/common.handle_all_urls"],
            target: {
              namespace: "android_app",
              package_name: ANDROID_PACKAGE_NAME,
              sha256_cert_fingerprints: resolveAndroidSha256Fingerprints(env),
            },
          },
        ]);
        return new Response(request.method === "HEAD" ? null : payload, {
          status: 200,
          headers: {
            "Content-Type": "application/json; charset=utf-8",
            "Cache-Control": "public, max-age=3600",
            "Access-Control-Allow-Origin": "*",
          },
        });
      }

      if (request.method === "GET" && lowerPath === "/v1/config/apk-url") {
        return jsonResponse(200, {
          ok: true,
          apkDownloadUrl: await resolveApkDownloadUrl(env),
        });
      }

      if (
        (request.method === "GET" || request.method === "POST") &&
        (url.pathname === "/v1/app/version-check" ||
          url.pathname === "/api/app/version-check" ||
          url.pathname === "/v1/version-check")
      ) {
        let reqVersion =
          url.searchParams.get("current_version") ||
          url.searchParams.get("version") ||
          "";
        let reqDownloadUrl =
          url.searchParams.get("current_download_url") ||
          url.searchParams.get("current_url") ||
          url.searchParams.get("currentDownloadUrl") ||
          url.searchParams.get("device_download_url") ||
          "";
        if (request.method === "POST" && (!reqVersion || !reqDownloadUrl)) {
          try {
            const body = await request.json();
            if (!reqVersion) {
              reqVersion = body?.current_version || body?.version || "";
            }
            if (!reqDownloadUrl) {
              reqDownloadUrl =
                body?.current_download_url ||
                body?.current_url ||
                body?.currentDownloadUrl ||
                body?.device_download_url ||
                "";
            }
          } catch {
            // ignore
          }
        }
        const clientVersion = normalizeVersion(reqVersion);
        const config = await resolveAppVersionConfig(env);

        const normalizedClientUrl =
          normalizeCompareDownloadUrl(reqDownloadUrl) ||
          normalizeCompareDownloadUrl(DEFAULT_APK_DOWNLOAD_URL);
        const normalizedTargetUrl = normalizeCompareDownloadUrl(config.downloadUrl);
        const urlChanged = Boolean(normalizedTargetUrl) && normalizedClientUrl !== normalizedTargetUrl;
        const latestVer = normalizeVersion(config.latestVersion || "");
        const minSupported = normalizeVersion(config.minSupportedVersion || "");
        const hasLatestVersion = Boolean(latestVer);
        const hasMinSupported = Boolean(minSupported);
        const hasClientVersion = Boolean(clientVersion);

        let versionOutdated = false;
        if (hasClientVersion && hasLatestVersion) {
          const belowLatest = compareVersions(clientVersion, latestVer) < 0;
          const belowMin = hasMinSupported && compareVersions(clientVersion, minSupported) < 0;
          versionOutdated = belowLatest || belowMin;
        } else if (hasClientVersion && hasMinSupported) {
          versionOutdated = compareVersions(clientVersion, minSupported) < 0 || urlChanged;
        } else {
          versionOutdated = urlChanged;
        }

        const updateRequired = Boolean(config.promptEnabled) && versionOutdated;

        let isMandatory = false;
        if (updateRequired) {
          if (hasMinSupported && hasClientVersion) {
            isMandatory = compareVersions(clientVersion, minSupported) < 0;
          } else if (hasMinSupported && !hasClientVersion) {
            isMandatory = true;
          } else {
            isMandatory = Boolean(config.forceMandatory);
          }
        }
        const kvConfigured = Boolean(env?.USAGE_KV && typeof env.USAGE_KV.get === "function");

        return jsonResponse(200, {
          ok: true,
          kv_configured: kvConfigured,
          update_required: updateRequired,
          is_mandatory: isMandatory,
          url_changed: urlChanged,
          current_download_url: normalizedClientUrl,
          latest_version: config.latestVersion,
          min_supported_version: config.minSupportedVersion,
          current_version: clientVersion,
          download_url: config.downloadUrl,
          message: config.updateMessage,
          prompt_enabled: config.promptEnabled,
          policy: isMandatory ? "mandatory" : (updateRequired ? "optional" : "up_to_date"),
        });
      }

      if ((request.method === "GET" || request.method === "HEAD") && (lowerPath === "/download" || lowerPath === "/apk")) {
        const downloadUrl = await resolveApkDownloadUrl(env);
        return new Response(null, {
          status: 302,
          headers: {
            Location: downloadUrl,
            "Cache-Control": "no-store",
            "Access-Control-Allow-Origin": "*",
          },
        });
      }

      if (
        (request.method === "GET" || request.method === "HEAD") &&
        (lowerPath === "/invite" ||
          lowerPath.startsWith("/invite/") ||
          lowerPath === "/v1/invite" ||
          lowerPath.startsWith("/v1/invite/") ||
          lowerPath === "/api/invite" ||
          lowerPath.startsWith("/api/invite/"))
      ) {
        return renderInvitePageResponse(request, url, env);
      }

      if (
        (request.method === "GET" || request.method === "HEAD") &&
        (lowerPath === "/watch" ||
          lowerPath.startsWith("/watch/") ||
          lowerPath === "/v1/watch" ||
          lowerPath.startsWith("/v1/watch/") ||
          lowerPath === "/api/watch" ||
          lowerPath.startsWith("/api/watch/"))
      ) {
        return renderWatchPageResponse(request, url, env);
      }

      if (
        (request.method === "GET" || request.method === "HEAD") &&
        (lowerPath === "/channel" ||
          lowerPath.startsWith("/channel/") ||
          lowerPath === "/channels" ||
          lowerPath.startsWith("/channels/") ||
          lowerPath === "/tv" ||
          lowerPath.startsWith("/tv/") ||
          lowerPath === "/live" ||
          lowerPath.startsWith("/live/") ||
          lowerPath === "/c" ||
          lowerPath.startsWith("/c/") ||
          lowerPath === "/ch" ||
          lowerPath.startsWith("/ch/") ||
          lowerPath === "/stream" ||
          lowerPath.startsWith("/stream/") ||
          lowerPath === "/v1/channel" ||
          lowerPath.startsWith("/v1/channel/") ||
          lowerPath === "/v1/channels" ||
          lowerPath.startsWith("/v1/channels/") ||
          lowerPath === "/v1/tv" ||
          lowerPath.startsWith("/v1/tv/") ||
          lowerPath === "/v1/live" ||
          lowerPath.startsWith("/v1/live/") ||
          lowerPath === "/api/channel" ||
          lowerPath.startsWith("/api/channel/") ||
          lowerPath === "/api/channels" ||
          lowerPath.startsWith("/api/channels/"))
      ) {
        return renderChannelPageResponse(request, url, env, { status: 200 });
      }

      if (
        (request.method === "GET" || request.method === "HEAD") &&
        (lowerPath === "/chat" ||
          lowerPath.startsWith("/chat/") ||
          lowerPath === "/chatroom" ||
          lowerPath.startsWith("/chatroom/") ||
          lowerPath === "/chatrooms" ||
          lowerPath.startsWith("/chatrooms/") ||
          lowerPath === "/v1/chat" ||
          lowerPath.startsWith("/v1/chat/") ||
          lowerPath === "/api/chat" ||
          lowerPath.startsWith("/api/chat/"))
      ) {
        return renderChatRoomPageResponse(request, url, env, { status: 200 });
      }

      if ((request.method === "GET" || request.method === "HEAD") && (lowerPath === "" || lowerPath === "/")) {
        if (url.searchParams.has("roomId") || url.searchParams.has("vyora_room") || url.searchParams.has("room")) {
          return renderChatRoomPageResponse(request, url, env, { status: 200 });
        }
        if (url.searchParams.has("cid") || url.searchParams.has("channelId") || url.searchParams.has("vyora_ch")) {
          return renderChannelPageResponse(request, url, env, { status: 200 });
        }
        if (url.searchParams.has("vyora_ref") || url.searchParams.has("ref") || url.searchParams.has("code")) {
          return renderInvitePageResponse(request, url, env);
        }
        if (url.searchParams.has("vid") || url.searchParams.has("v") || url.searchParams.has("video")) {
          return renderWatchPageResponse(request, url, env);
        }
        return renderChannelPageResponse(request, url, env, { status: 200, forceDirectory: true });
      }

      // Edge-cached CDN proxy for Private Backblaze B2 (or S3/R2) with full HTTP 206 Range support
      if ((request.method === "GET" || request.method === "HEAD") && url.pathname.startsWith("/cdn/")) {
        const objectKey = decodeURIComponent(url.pathname.slice(5));
        if (!objectKey || objectKey.includes("..")) {
          return jsonResponse(400, { error: "Invalid object key" });
        }

        const rangeHeader = request.headers.get("range");
        const cache = typeof caches !== "undefined" && caches.default ? caches.default : null;

        // 1) Serve directly from Cloudflare Edge Cache when available (0 B2 transactions / 0 egress)
        if (cache && request.method === "GET" && !rangeHeader) {
          const cached = await cache.match(request);
          if (cached) {
            return cached;
          }
        }

        // 2) Optional R2 binding fallback if ever configured
        if (env.MEDIA_BUCKET && !s3.endpointHost) {
          const headObj = await env.MEDIA_BUCKET.head(objectKey);
          if (!headObj) {
            return jsonResponse(404, { error: "Media object not found" });
          }
          const headers = new Headers();
          if (typeof headObj.writeHttpMetadata === "function") headObj.writeHttpMetadata(headers);
          if (!headers.get("Content-Type") && headObj.httpMetadata?.contentType) {
            headers.set("Content-Type", headObj.httpMetadata.contentType);
          }
          headers.set("Accept-Ranges", "bytes");
          headers.set("Cache-Control", "public, max-age=31536000, immutable");
          headers.set("Access-Control-Allow-Origin", "*");
          if (headObj.httpEtag) headers.set("ETag", headObj.httpEtag);
          if (request.method === "HEAD") {
            headers.set("Content-Length", String(headObj.size));
            return new Response(null, { status: 200, headers });
          }
          const parsedRange = parseByteRange(rangeHeader, headObj.size);
          if (rangeHeader && !parsedRange) {
            headers.set("Content-Range", `bytes */${headObj.size}`);
            return new Response(null, { status: 416, headers });
          }
          const r2Obj = parsedRange
            ? await env.MEDIA_BUCKET.get(objectKey, { range: { offset: parsedRange.offset, length: parsedRange.length } })
            : await env.MEDIA_BUCKET.get(objectKey);
          if (!r2Obj) return jsonResponse(404, { error: "Media object not found" });
          if (parsedRange) {
            headers.set("Content-Range", `bytes ${parsedRange.offset}-${parsedRange.end}/${headObj.size}`);
            headers.set("Content-Length", String(parsedRange.length));
            return new Response(r2Obj.body, { status: 206, headers });
          }
          headers.set("Content-Length", String(headObj.size));
          return new Response(r2Obj.body, { status: 200, headers });
        }

        // 3) Stream securely from Private Backblaze B2 S3 using short-lived SigV4 Presigned URL
        if (!s3.endpointHost || !s3.accessKeyId || !s3.secretAccessKey) {
          return jsonResponse(503, { error: "Backblaze B2 credentials are not configured on Worker." });
        }

        const cdnSignTtl = Number(env.CDN_SIGN_TTL_SECONDS || 120);
        const signedReadUrl = await createS3PresignedUrl({
          method: request.method,
          endpointHost: s3.endpointHost,
          endpointBasePath: s3.endpointBasePath,
          region: s3.region,
          accessKeyId: s3.accessKeyId,
          secretAccessKey: s3.secretAccessKey,
          bucketName: s3.bucketName,
          objectKey,
          expiresInSec: cdnSignTtl,
          now: clockNow,
        });

        const upstreamHeaders = {};
        if (rangeHeader && request.method === "GET") {
          upstreamHeaders.Range = rangeHeader;
        }

        const upstreamResp = await fetcher(signedReadUrl, {
          method: request.method,
          headers: upstreamHeaders,
        });

        if (upstreamResp.status === 404 || upstreamResp.status === 403) {
          return jsonResponse(404, { error: "Media object not found" });
        }
        if (upstreamResp.status === 416) {
          const headers = new Headers({
            "Content-Range": upstreamResp.headers.get("content-range") || "bytes */*",
            "Access-Control-Allow-Origin": "*",
          });
          return new Response(null, { status: 416, headers });
        }

        if (ctx && typeof ctx.waitUntil === "function") {
          ctx.waitUntil(recordClassBRead({ kv: env.USAGE_KV, now: clockNow }));
        } else {
          await recordClassBRead({ kv: env.USAGE_KV, now: clockNow, batchSize: 1 });
        }

        const responseHeaders = buildCdnHeadersFromUpstream(upstreamResp.headers);
        const outResp = new Response(request.method === "HEAD" ? null : upstreamResp.body, {
          status: upstreamResp.status,
          headers: responseHeaders,
        });

        if (cache && request.method === "GET" && upstreamResp.status === 200 && !rangeHeader) {
          const cacheCopy = outResp.clone();
          if (ctx && typeof ctx.waitUntil === "function") {
            ctx.waitUntil(cache.put(request, cacheCopy));
          } else {
            await cache.put(request, cacheCopy);
          }
        }

        return outResp;
      }

      // Public backup CDN playback route with HTTP 206 Range streaming (injects X-VYORA-API-Key server-side)
      if ((request.method === "GET" || request.method === "HEAD") && url.pathname.startsWith("/v1/backup-storage/cdn/")) {
        return handleVyoraBackupRequest({
          request,
          url,
          env,
          authUser: null,
          isAdmin: false,
          fetcher,
          jsonResponse,
        });
      }

      // Strictly scope Firebase Bearer authentication to protected API routes (/v1/* and /api/*)
      const isProtectedApiRoute = lowerPath.startsWith("/v1/") || lowerPath.startsWith("/api/");
      if (!isProtectedApiRoute) {
        if (request.method === "GET" || request.method === "HEAD") {
          const acceptHeader = (request.headers.get("Accept") || "").toLowerCase();
          if (acceptHeader.includes("application/json") && !acceptHeader.includes("text/html")) {
            return jsonResponse(404, { code: "NOT_FOUND", error: "Route not found" });
          }
          if (lowerPath.includes("chat") || lowerPath.includes("room")) {
            return renderChatRoomPageResponse(request, url, env, { status: 200 });
          }
          return renderChannelPageResponse(request, url, env, { status: 404, forceDirectory: true });
        }
        return jsonResponse(404, { code: "NOT_FOUND", error: "Route not found" });
      }

      // All protected /v1/* and /api/* routes require a valid Firebase Auth ID token
      let authUser;
      try {
        authUser = await verifyFirebaseIdToken(
          request.headers.get("Authorization"),
          firebaseProjectId,
          {
            fetcher,
            verifySignatureOverride: deps.verifySignatureOverride,
            nowMs: deps.nowMs,
          }
        );
      } catch (err) {
        const status = err instanceof HttpAuthError ? err.status : 401;
        return jsonResponse(status, { code: "UNAUTHORIZED", error: err.message });
      }

      if (url.pathname === "/v1/backup-storage/pools" && request.method === "POST") {
        const isAdmin = await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher);
        return handleAdminSaveBackupPool({
          request,
          env,
          isAdmin,
          jsonResponse,
        });
      }

      if (url.pathname.startsWith("/v1/backup-storage/pools/") && request.method === "DELETE") {
        const isAdmin = await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher);
        const poolId = decodeURIComponent(url.pathname.slice("/v1/backup-storage/pools/".length));
        return handleAdminDeleteBackupPool({
          poolId,
          env,
          isAdmin,
          jsonResponse,
        });
      }

      if (url.pathname.startsWith("/v1/backup-storage/")) {
        const isAdmin = await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher);
        return handleVyoraBackupRequest({
          request,
          url,
          env,
          authUser,
          isAdmin,
          fetcher,
          jsonResponse,
        });
      }

      if (request.method === "GET" && url.pathname === "/v1/usage") {
        const cfg = resolveQuotaConfig(env);
        const monthly = await getMonthlyUsage(env.USAGE_KV, clockNow);
        return jsonResponse(200, { ok: true, usage: computeUsageSummary(monthly, cfg) });
      }

      if (request.method === "POST" && url.pathname === "/v1/admin/apk-url") {
        if (!(await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher))) {
          return jsonResponse(403, { code: "FORBIDDEN", error: "Admin privileges required" });
        }
        let body;
        try {
          body = await request.json();
        } catch {
          return jsonResponse(400, { code: "INVALID_JSON", error: "Invalid JSON body" });
        }
        const rawUrl = String(body?.apkDownloadUrl ?? body?.url ?? "").trim();
        if (!rawUrl) {
          if (env.USAGE_KV) {
            if (typeof env.USAGE_KV.delete === "function") {
              await env.USAGE_KV.delete(APK_DOWNLOAD_URL_KV_KEY);
            } else {
              await env.USAGE_KV.put(APK_DOWNLOAD_URL_KV_KEY, "");
            }
          }
          return jsonResponse(200, {
            ok: true,
            apkDownloadUrl: await resolveApkDownloadUrl(env),
            reset: true,
          });
        }
        const normalized = normalizeHttpsUrl(rawUrl);
        if (!normalized) {
          return jsonResponse(400, {
            code: "INVALID_URL",
            error: "APK download URL must be a valid https:// URL",
          });
        }
        if (env.USAGE_KV) {
          await env.USAGE_KV.put(APK_DOWNLOAD_URL_KV_KEY, normalized);
          if (body?.latestVersion || body?.latest_version) {
            await env.USAGE_KV.put(APP_LATEST_VERSION_KV_KEY, normalizeVersion(body?.latestVersion || body?.latest_version));
          }
          if (body?.minSupportedVersion || body?.min_supported_version) {
            await env.USAGE_KV.put(APP_MIN_VERSION_KV_KEY, normalizeVersion(body?.minSupportedVersion || body?.min_supported_version));
          }
          if (body?.forceMandatory !== undefined || body?.force_mandatory !== undefined) {
            const isForced = Boolean(body?.forceMandatory ?? body?.force_mandatory);
            await env.USAGE_KV.put(APP_FORCE_MANDATORY_KV_KEY, isForced ? "true" : "false");
          }
          if (body?.updateMessage !== undefined || body?.update_message !== undefined) {
            await env.USAGE_KV.put(APP_UPDATE_MESSAGE_KV_KEY, String(body?.updateMessage ?? body?.update_message ?? "").trim().slice(0, 500));
          }
          if (body?.promptEnabled !== undefined || body?.prompt_enabled !== undefined) {
            const isPrompt = body?.promptEnabled !== false && body?.prompt_enabled !== false;
            await env.USAGE_KV.put(APP_PROMPT_ENABLED_KV_KEY, isPrompt ? "true" : "false");
          }
        }
        const fullConfig = await resolveAppVersionConfig(env);
        return jsonResponse(200, { ok: true, apkDownloadUrl: normalized, ...fullConfig });
      }

      if (
        request.method === "POST" &&
        (url.pathname === "/v1/admin/app-version" || url.pathname === "/v1/admin/version-config")
      ) {
        if (!(await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher))) {
          return jsonResponse(403, { code: "FORBIDDEN", error: "Admin privileges required" });
        }
        let body;
        try {
          body = await request.json();
        } catch {
          return jsonResponse(400, { code: "INVALID_JSON", error: "Invalid JSON body" });
        }

        const hasExplicitUrl =
          body?.apkDownloadUrl !== undefined ||
          body?.apk_download_url !== undefined ||
          body?.download_url !== undefined ||
          body?.downloadUrl !== undefined ||
          body?.url !== undefined;
        const rawUrl = String(
          body?.apkDownloadUrl ??
            body?.apk_download_url ??
            body?.download_url ??
            body?.downloadUrl ??
            body?.url ??
            ""
        ).trim();
        const latestVer = normalizeVersion(body?.latestVersion ?? body?.latest_version ?? "");
        const minVer = normalizeVersion(body?.minSupportedVersion ?? body?.min_supported_version ?? body?.minVersion ?? "");
        const forceMandatory = Boolean(body?.forceMandatory ?? body?.force_mandatory ?? body?.isMandatory ?? false);
        const updateMsg = String(body?.updateMessage ?? body?.update_message ?? body?.message ?? "").trim().slice(0, 500);
        const promptEnabled = body?.promptEnabled !== false && body?.prompt_enabled !== false;

        if (hasExplicitUrl && rawUrl) {
          const normalizedUrl = normalizeHttpsUrl(rawUrl);
          if (!normalizedUrl) {
            return jsonResponse(400, {
              code: "INVALID_URL",
              error: "APK download URL must be a valid https:// URL",
            });
          }
          if (env.USAGE_KV) {
            await env.USAGE_KV.put(APK_DOWNLOAD_URL_KV_KEY, normalizedUrl);
          }
        } else if (hasExplicitUrl && !rawUrl && env.USAGE_KV) {
          if (typeof env.USAGE_KV.delete === "function") {
            await env.USAGE_KV.delete(APK_DOWNLOAD_URL_KV_KEY);
          } else {
            await env.USAGE_KV.put(APK_DOWNLOAD_URL_KV_KEY, "");
          }
        }

        if (env.USAGE_KV) {
          await env.USAGE_KV.put(APP_LATEST_VERSION_KV_KEY, latestVer);
          await env.USAGE_KV.put(APP_MIN_VERSION_KV_KEY, minVer);
          await env.USAGE_KV.put(APP_FORCE_MANDATORY_KV_KEY, forceMandatory ? "true" : "false");
          await env.USAGE_KV.put(APP_UPDATE_MESSAGE_KV_KEY, updateMsg);
          await env.USAGE_KV.put(APP_PROMPT_ENABLED_KV_KEY, promptEnabled ? "true" : "false");
        }

        const updatedConfig = await resolveAppVersionConfig(env);
        return jsonResponse(200, {
          ok: true,
          kv_configured: Boolean(env?.USAGE_KV && typeof env.USAGE_KV.put === "function"),
          ...updatedConfig,
        });
      }

      if (request.method === "GET" && url.pathname === "/v1/admin/payment-config") {
        if (!(await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher))) {
          return jsonResponse(403, { code: "FORBIDDEN", error: "Admin privileges required" });
        }
        return handleAdminPaymentConfigGet(env, jsonResponse);
      }

      if (request.method === "POST" && url.pathname === "/v1/admin/payment-config") {
        if (!(await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher))) {
          return jsonResponse(403, { code: "FORBIDDEN", error: "Admin privileges required" });
        }
        return handleAdminPaymentConfigSave(request, env, jsonResponse);
      }

      if (request.method === "POST" && url.pathname === "/v1/admin/backup-pools") {
        const isAdmin = await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher);
        return handleAdminSaveBackupPool({
          request,
          env,
          isAdmin,
          jsonResponse,
        });
      }

      if (request.method === "DELETE" && url.pathname.startsWith("/v1/admin/backup-pools/")) {
        const isAdmin = await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher);
        const poolId = decodeURIComponent(url.pathname.slice("/v1/admin/backup-pools/".length));
        return handleAdminDeleteBackupPool({
          poolId,
          env,
          isAdmin,
          jsonResponse,
        });
      }

      if (request.method === "POST" && url.pathname === "/v1/admin/support-whatsapp") {
        if (!(await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher))) {
          return jsonResponse(403, { code: "FORBIDDEN", error: "Admin privileges required" });
        }
        return handleAdminWhatsappSave(request, env, jsonResponse);
      }

      if (request.method === "POST" && url.pathname === "/v1/payments/create-checkout") {
        return handleCreatePaymentCheckout({
          request,
          url,
          env,
          authUser,
          firebaseProjectId,
          jsonResponse,
          deps,
        });
      }

      if (request.method === "GET" && url.pathname === "/v1/payments/order-status") {
        const isAdmin = await resolveIsVerifiedAdmin(authUser, env, firebaseProjectId, deps, fetcher);
        return handlePaymentOrderStatus({
          url,
          env,
          authUser,
          firebaseProjectId,
          isAdmin,
          jsonResponse,
          deps,
        });
      }

      if (request.method === "POST" && url.pathname === "/v1/uploads/sign") {
        let body;
        try {
          body = await request.json();
        } catch {
          return jsonResponse(400, { code: "INVALID_JSON", error: "Invalid JSON body" });
        }

        const validated = validateSignRequest(body);
        if (validated.error) {
          return jsonResponse(400, { code: "VALIDATION_ERROR", error: validated.error });
        }

        const quotaCheck = await assertQuotaBeforeUpload({
          kv: env.USAGE_KV,
          uid: authUser.uid,
          incomingBytes: validated.fileSizeBytes,
          env,
          ctx,
          fetcher,
          now: clockNow,
        });

        if (!quotaCheck.allowed) {
          return jsonResponse(429, {
            code: "QUOTA_GUARDRAIL_REACHED",
            error:
              quotaCheck.reason === "USER_DAILY_LIMIT_REACHED"
                ? "Daily upload limit reached for this account"
                : "Monthly free-tier storage guardrail (95%) reached; uploads temporarily paused to prevent charges.",
            usage: quotaCheck.summary,
          });
        }

        if (!s3.endpointHost || !s3.accessKeyId || !s3.secretAccessKey) {
          return jsonResponse(503, {
            code: "B2_SECRETS_MISSING",
            error: "Missing Backblaze B2 Secrets (B2_KEY_ID / B2_APPLICATION_KEY) in Cloudflare Worker Settings.",
          });
        }

        const fileId = crypto.randomUUID();
        const objectKey = `${validated.folder}/${authUser.uid}/${fileId}.${validated.ext}`;
        const expiresInSec = Number(env.PRESIGN_TTL_SECONDS || 300);

        const uploadUrl = await createS3PresignedUrl({
          method: "PUT",
          endpointHost: s3.endpointHost,
          endpointBasePath: s3.endpointBasePath,
          region: s3.region,
          accessKeyId: s3.accessKeyId,
          secretAccessKey: s3.secretAccessKey,
          bucketName: s3.bucketName,
          objectKey,
          expiresInSec,
          now: clockNow,
        });

        const cdnUrl = buildPublicCdnUrl(env, url, objectKey);

        return jsonResponse(200, {
          ok: true,
          provider: s3.provider,
          objectKey,
          uploadUrl,
          cdnUrl,
          expiresInSec,
          requiredHeaders: {
            "Content-Type": validated.contentType,
          },
          usage: quotaCheck.summary,
        });
      }

      if (request.method === "POST" && url.pathname === "/v1/uploads/confirm") {
        let body;
        try {
          body = await request.json();
        } catch {
          return jsonResponse(400, { code: "INVALID_JSON", error: "Invalid JSON body" });
        }

        const objectKey = String(body.objectKey || "").trim();
        const folder = objectKey.split("/")[0];
        const keyOwner = objectKey.split("/")[1];
        if (!ALLOWED_FOLDERS[folder] || keyOwner !== authUser.uid || objectKey.includes("..")) {
          return jsonResponse(403, { code: "FORBIDDEN_KEY", error: "Object key does not belong to caller" });
        }

        let confirmedBytes = Math.max(0, Math.floor(Number(body.fileSizeBytes) || 0));

        if (env.MEDIA_BUCKET && !s3.endpointHost) {
          const headObj = await env.MEDIA_BUCKET.head(objectKey);
          if (!headObj) {
            return jsonResponse(404, { code: "OBJECT_MISSING", error: "Uploaded object not found in storage" });
          }
          confirmedBytes = headObj.size;
        } else if (env.VERIFY_UPLOAD_VIA_HEAD === "true" && s3.endpointHost && s3.accessKeyId && s3.secretAccessKey) {
          const signedHeadUrl = await createS3PresignedUrl({
            method: "HEAD",
            endpointHost: s3.endpointHost,
            endpointBasePath: s3.endpointBasePath,
            region: s3.region,
            accessKeyId: s3.accessKeyId,
            secretAccessKey: s3.secretAccessKey,
            bucketName: s3.bucketName,
            objectKey,
            expiresInSec: 60,
            now: clockNow,
          });
          const headResp = await fetcher(signedHeadUrl, { method: "HEAD" });
          if (!headResp.ok) {
            return jsonResponse(404, { code: "OBJECT_MISSING", error: "Uploaded object not found in Backblaze B2" });
          }
          const lenHeader = Number(headResp.headers.get("content-length"));
          if (Number.isFinite(lenHeader) && lenHeader > 0) {
            confirmedBytes = lenHeader;
          }
        }

        const usage = await recordUploadConfirmed({
          kv: env.USAGE_KV,
          uid: authUser.uid,
          objectKey,
          confirmedBytes,
          env,
          ctx,
          fetcher,
          now: clockNow,
        });

        return jsonResponse(200, {
          ok: true,
          objectKey,
          cdnUrl: buildPublicCdnUrl(env, url, objectKey),
          usage,
        });
      }

      return jsonResponse(404, { code: "NOT_FOUND", error: "Route not found" });
      } catch (err) {
        return jsonResponse(500, {
          code: "WORKER_INTERNAL_ERROR",
          error: err?.message || "Unexpected Worker error",
        });
      }
    },
  };
}

export default createWorkerHandler();
