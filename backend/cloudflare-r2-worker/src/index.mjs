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
import { resolveServiceAccount } from "./firestoreRest.mjs";
import { handleVyoraBackupRequest, resolveBackupConfig } from "./vyoraBackupProxy.mjs";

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
const ADMIN_EMAILS = new Set([
  "mahmoudomran324@gmail.com",
  "omranyehya210@gmail.com",
]);

function isVerifiedAdminUser(authUser) {
  return Boolean(
    authUser &&
    authUser.emailVerified &&
    typeof authUser.email === "string" &&
    ADMIN_EMAILS.has(authUser.email.trim().toLowerCase())
  );
}

function normalizeHttpsUrl(rawUrl) {
  const trimmed = String(rawUrl || "").trim().slice(0, 500);
  if (!trimmed) return "";
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== "https:") return "";
    return parsed.toString();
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
      const clockNow = deps.nowMs ? new Date(deps.nowMs) : new Date();
      const s3 = resolveS3Config(env);
      const firebaseProjectId = (env.FIREBASE_PROJECT_ID || "tikto-514706-13d4b").trim();

      if (request.method === "OPTIONS") {
        return new Response(null, {
          status: 204,
          headers: {
            "Access-Control-Allow-Origin": "*",
            "Access-Control-Allow-Methods": "GET, POST, PATCH, DELETE, HEAD, OPTIONS",
            "Access-Control-Allow-Headers": "Authorization, Content-Type, Range, x-chunk-index, x-chunk-offset",
          },
        });
      }

      if (request.method === "GET" && url.pathname === "/health") {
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

      if ((request.method === "GET" || request.method === "HEAD") && url.pathname === "/app-ads.txt") {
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

      if (request.method === "GET" && url.pathname === "/v1/config/apk-url") {
        return jsonResponse(200, {
          ok: true,
          apkDownloadUrl: await resolveApkDownloadUrl(env),
        });
      }

      if ((request.method === "GET" || request.method === "HEAD") && (url.pathname === "/download" || url.pathname === "/apk")) {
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

      if (request.method === "GET" && (url.pathname === "/invite" || url.pathname.startsWith("/invite/"))) {
        const pathTail = url.pathname.length > 8 ? url.pathname.slice(8).split("/")[0] : "";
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
        return new Response(html, {
          status: 200,
          headers: {
            "Content-Type": "text/html; charset=utf-8",
            "Cache-Control": "no-store",
          },
        });
      }

      if (request.method === "GET" && (url.pathname === "/watch" || url.pathname.startsWith("/watch/"))) {
        const pathTail = url.pathname.length > 7 ? url.pathname.slice(7).split("/")[0] : "";
        const rawVid = String(url.searchParams.get("vid") || url.searchParams.get("id") || pathTail || "")
          .trim()
          .slice(0, 128);
        const safeVideoUrl = normalizeHttpsUrl(url.searchParams.get("v") || url.searchParams.get("video") || "");
        const safePosterUrl = normalizeHttpsUrl(url.searchParams.get("p") || url.searchParams.get("poster") || "");
        const rawTitle = String(url.searchParams.get("t") || url.searchParams.get("title") || "")
          .trim()
          .slice(0, 140) || "شاهد هذا الفيديو على VYORA";
        const rawAuthor = String(url.searchParams.get("u") || url.searchParams.get("author") || "")
          .trim()
          .slice(0, 64);

        const downloadUrl = await resolveApkDownloadUrl(env);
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

        const playerMarkup = safeVideoUrl
          ? `<video id="vyoraPlayer" controls playsinline preload="metadata"${escapedPoster ? ` poster="${escapedPoster}"` : ""} src="${escapedVideoSrc}"></video>`
          : `<div class="empty-video">لم يتم إرفاق رابط تشغيل مباشر لهذا الفيديو — يمكنك مشاهدته من داخل تطبيق VYORA.</div>`;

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
</body>
</html>`;
        return new Response(html, {
          status: 200,
          headers: {
            "Content-Type": "text/html; charset=utf-8",
            "Cache-Control": "no-store",
            "X-Content-Type-Options": "nosniff",
          },
        });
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

      // All upload/usage routes require a valid Firebase Auth ID token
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

      if (url.pathname.startsWith("/v1/backup-storage/")) {
        return handleVyoraBackupRequest({
          request,
          url,
          env,
          authUser,
          isAdmin: isVerifiedAdminUser(authUser),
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
        if (!isVerifiedAdminUser(authUser)) {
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
        }
        return jsonResponse(200, { ok: true, apkDownloadUrl: normalized });
      }

      if (request.method === "GET" && url.pathname === "/v1/admin/payment-config") {
        if (!isVerifiedAdminUser(authUser)) {
          return jsonResponse(403, { code: "FORBIDDEN", error: "Admin privileges required" });
        }
        return handleAdminPaymentConfigGet(env, jsonResponse);
      }

      if (request.method === "POST" && url.pathname === "/v1/admin/payment-config") {
        if (!isVerifiedAdminUser(authUser)) {
          return jsonResponse(403, { code: "FORBIDDEN", error: "Admin privileges required" });
        }
        return handleAdminPaymentConfigSave(request, env, jsonResponse);
      }

      if (request.method === "POST" && url.pathname === "/v1/admin/support-whatsapp") {
        if (!isVerifiedAdminUser(authUser)) {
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
        return handlePaymentOrderStatus({
          url,
          env,
          authUser,
          firebaseProjectId,
          isAdmin: isVerifiedAdminUser(authUser),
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
