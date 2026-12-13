// VYORA Backblaze B2 Private Storage + Edge CDN Worker (Single-File Edition for Cloudflare Dashboard Mobile Copy-Paste)
// Paste this entire file into Cloudflare Dashboard -> Workers -> Edit code -> Deploy.

// ==========================================
// 1. Firebase Auth ID Token Verification
// ==========================================
const GOOGLE_JWK_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

let cachedJwks = null;
let cachedJwksExpiresAt = 0;

function base64UrlToUint8Array(input) {
  const padded = input.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (input.length % 4)) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function decodeJwtPart(segment) {
  const bytes = base64UrlToUint8Array(segment);
  return JSON.parse(new TextDecoder().decode(bytes));
}

async function getGoogleJwks(fetcher = fetch) {
  const now = Date.now();
  if (cachedJwks && now < cachedJwksExpiresAt) {
    return cachedJwks;
  }
  const resp = await fetcher(GOOGLE_JWK_URL, { cf: { cacheTtl: 3600, cacheEverything: true } });
  if (!resp.ok) {
    throw new Error(`Failed to fetch Firebase JWK certs (${resp.status})`);
  }
  const cacheControl = resp.headers.get("cache-control") || "";
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const ttlMs = maxAgeMatch ? Math.max(60, parseInt(maxAgeMatch[1], 10)) * 1000 : 3600 * 1000;
  const body = await resp.json();
  cachedJwks = body.keys || [];
  cachedJwksExpiresAt = now + ttlMs;
  return cachedJwks;
}

class HttpAuthError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

async function verifyRs256Signature(jwk, signingInput, signatureB64Url) {
  const key = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );
  const sigBytes = base64UrlToUint8Array(signatureB64Url);
  const dataBytes = new TextEncoder().encode(signingInput);
  const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, sigBytes, dataBytes);
  if (!ok) {
    throw new HttpAuthError(401, "Invalid Firebase token signature");
  }
}

async function verifyFirebaseIdToken(authHeader, firebaseProjectId, options = {}) {
  if (!authHeader || typeof authHeader !== "string" || !authHeader.startsWith("Bearer ")) {
    throw new HttpAuthError(401, "Missing Bearer Firebase ID token");
  }
  if (!firebaseProjectId) {
    throw new HttpAuthError(500, "FIREBASE_PROJECT_ID is not configured");
  }

  const token = authHeader.slice(7).trim();
  const parts = token.split(".");
  if (parts.length !== 3) {
    throw new HttpAuthError(401, "Malformed Firebase ID token");
  }

  let header;
  let payload;
  try {
    header = decodeJwtPart(parts[0]);
    payload = decodeJwtPart(parts[1]);
  } catch {
    throw new HttpAuthError(401, "Unreadable Firebase ID token");
  }

  if (header.alg !== "RS256" || !header.kid) {
    throw new HttpAuthError(401, "Unsupported token algorithm or missing key id");
  }

  const nowSec = Math.floor((options.nowMs ?? Date.now()) / 1000);
  const expectedIssuer = `https://securetoken.google.com/${firebaseProjectId}`;
  if (payload.aud !== firebaseProjectId) {
    throw new HttpAuthError(401, "Token audience mismatch");
  }
  if (payload.iss !== expectedIssuer) {
    throw new HttpAuthError(401, "Token issuer mismatch");
  }
  if (typeof payload.sub !== "string" || payload.sub.length === 0 || payload.sub.length > 128) {
    throw new HttpAuthError(401, "Invalid token subject");
  }
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
    throw new HttpAuthError(401, "Firebase ID token expired");
  }
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 300) {
    throw new HttpAuthError(401, "Firebase ID token issued in the future");
  }

  if (typeof options.verifySignatureOverride === "function") {
    const valid = await options.verifySignatureOverride(header, payload, token);
    if (!valid) {
      throw new HttpAuthError(401, "Invalid Firebase token signature");
    }
  } else {
    const jwks = await getGoogleJwks(options.fetcher || fetch);
    const jwk = jwks.find((k) => k.kid === header.kid);
    if (!jwk) {
      cachedJwks = null;
      cachedJwksExpiresAt = 0;
      const refreshed = await getGoogleJwks(options.fetcher || fetch);
      const retryJwk = refreshed.find((k) => k.kid === header.kid);
      if (!retryJwk) {
        throw new HttpAuthError(401, "Signing key not found for Firebase token");
      }
      await verifyRs256Signature(retryJwk, `${parts[0]}.${parts[1]}`, parts[2]);
    } else {
      await verifyRs256Signature(jwk, `${parts[0]}.${parts[1]}`, parts[2]);
    }
  }

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : "",
    emailVerified: Boolean(payload.email_verified),
  };
}

// ==========================================
// 2. Backblaze B2 S3-Compatible SigV4 Signer
// ==========================================
const encoder = new TextEncoder();

function toHex(buffer) {
  return Array.from(new Uint8Array(buffer))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

async function sha256Hex(message) {
  const bytes = typeof message === "string" ? encoder.encode(message) : message;
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return toHex(digest);
}

async function hmacSha256Raw(keyBytes, message) {
  const cryptoKey = await crypto.subtle.importKey(
    "raw",
    typeof keyBytes === "string" ? encoder.encode(keyBytes) : keyBytes,
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  return new Uint8Array(await crypto.subtle.sign("HMAC", cryptoKey, encoder.encode(message)));
}

function encodeRfc3986(str) {
  return encodeURIComponent(str).replace(
    /[!'()*]/g,
    (c) => `%${c.charCodeAt(0).toString(16).toUpperCase()}`
  );
}

function encodePathSegments(path) {
  return path
    .split("/")
    .filter((seg) => seg.length > 0)
    .map((seg) => encodeRfc3986(seg))
    .join("/");
}

function resolveS3Config(env = {}) {
  const bucketName = (env.B2_BUCKET || env.S3_BUCKET || env.R2_BUCKET || "vyora-media").trim();

  const rawEndpoint = (env.B2_S3_ENDPOINT || env.S3_ENDPOINT || "").trim();
  let endpointHost = "";
  let endpointBasePath = "";
  if (rawEndpoint) {
    const normalized = /^https?:\/\//i.test(rawEndpoint) ? rawEndpoint : `https://${rawEndpoint}`;
    try {
      const parsedUrl = new URL(normalized);
      endpointHost = parsedUrl.host;
      endpointBasePath = parsedUrl.pathname.replace(/\/+$/, "");
    } catch {
      endpointHost = rawEndpoint.replace(/^https?:\/\//i, "").replace(/\/+$/, "");
    }
  }

  let region = (env.B2_REGION || env.S3_REGION || "").trim();

  if (!endpointHost && region) {
    endpointHost = `s3.${region}.backblazeb2.com`;
  }
  if (!endpointHost && env.R2_ACCOUNT_ID) {
    endpointHost = `${env.R2_ACCOUNT_ID.trim()}.r2.cloudflarestorage.com`;
    region = region || "auto";
  }
  if (!endpointHost && !env.MEDIA_BUCKET) {
    region = region || "eu-central-003";
    endpointHost = `s3.${region}.backblazeb2.com`;
  }

  if (!region && endpointHost) {
    const b2Match = endpointHost.match(/^s3\.([a-z0-9-]+)\.backblazeb2\.com$/i);
    if (b2Match) {
      region = b2Match[1];
    } else if (endpointHost.includes("r2.cloudflarestorage.com")) {
      region = "auto";
    } else {
      region = "us-east-1";
    }
  }

  const accessKeyId = (env.B2_KEY_ID || env.S3_ACCESS_KEY_ID || env.R2_ACCESS_KEY_ID || "").trim();
  const secretAccessKey = (
    env.B2_APPLICATION_KEY ||
    env.S3_SECRET_ACCESS_KEY ||
    env.R2_SECRET_ACCESS_KEY ||
    ""
  ).trim();

  const provider = endpointHost.includes("backblazeb2.com")
    ? "backblaze-b2-s3"
    : endpointHost.includes("r2.cloudflarestorage.com")
      ? "cloudflare-r2"
      : "s3-compatible";

  return {
    provider,
    bucketName,
    endpointHost,
    endpointBasePath,
    region: region || "eu-central-003",
    accessKeyId,
    secretAccessKey,
  };
}

async function createS3PresignedUrl({
  method = "PUT",
  endpointHost,
  endpointBasePath = "",
  region = "eu-central-003",
  accessKeyId,
  secretAccessKey,
  bucketName,
  objectKey,
  expiresInSec = 300,
  now = new Date(),
}) {
  if (!endpointHost || !accessKeyId || !secretAccessKey || !bucketName || !objectKey) {
    throw new Error("Missing required S3 SigV4 parameters (check Worker Secrets and B2_S3_ENDPOINT)");
  }

  const upperMethod = method.toUpperCase();
  const clampedTtl = Math.max(30, Math.min(3600, Math.floor(expiresInSec)));
  const iso = now.toISOString().replace(/[:-]|\.\d{3}/g, "");
  const amzDate = iso;
  const dateStamp = iso.slice(0, 8);
  const service = "s3";

  const cleanBasePath = endpointBasePath ? `/${endpointBasePath.replace(/^\/+|\/+$/g, "")}` : "";
  const canonicalUri = `${cleanBasePath}/${encodeRfc3986(bucketName)}/${encodePathSegments(objectKey)}`;
  const credentialScope = `${dateStamp}/${region}/${service}/aws4_request`;

  const queryParams = [
    ["X-Amz-Algorithm", "AWS4-HMAC-SHA256"],
    ["X-Amz-Credential", `${accessKeyId}/${credentialScope}`],
    ["X-Amz-Date", amzDate],
    ["X-Amz-Expires", String(clampedTtl)],
    ["X-Amz-SignedHeaders", "host"],
  ].sort(([a], [b]) => (a < b ? -1 : a > b ? 1 : 0));

  const canonicalQuery = queryParams
    .map(([k, v]) => `${encodeRfc3986(k)}=${encodeRfc3986(v)}`)
    .join("&");

  const canonicalHeaders = `host:${endpointHost}\n`;
  const canonicalRequest = [
    upperMethod,
    canonicalUri,
    canonicalQuery,
    canonicalHeaders,
    "host",
    "UNSIGNED-PAYLOAD",
  ].join("\n");

  const canonicalRequestHash = await sha256Hex(canonicalRequest);
  const stringToSign = [
    "AWS4-HMAC-SHA256",
    amzDate,
    credentialScope,
    canonicalRequestHash,
  ].join("\n");

  const kDate = await hmacSha256Raw(`AWS4${secretAccessKey}`, dateStamp);
  const kRegion = await hmacSha256Raw(kDate, region);
  const kService = await hmacSha256Raw(kRegion, service);
  const kSigning = await hmacSha256Raw(kService, "aws4_request");
  const signatureBytes = await hmacSha256Raw(kSigning, stringToSign);
  const signatureHex = toHex(signatureBytes);

  return `https://${endpointHost}${canonicalUri}?${canonicalQuery}&X-Amz-Signature=${signatureHex}`;
}

// ==========================================
// 3. Free-Tier Quota Guardrails & Alerts
// ==========================================
const DEFAULT_CONFIG = {
  maxStorageBytes: 10_000_000_000,
  maxClassAOpsMonthly: 1_000_000,
  maxClassBOpsMonthly: 10_000_000,
  softWarnRatio: 0.70,
  criticalWarnRatio: 0.85,
  hardCapRatio: 0.95,
  userDailyMaxBytes: 262_144_000,
  userDailyMaxUploads: 30,
};

let pendingReadIncrements = 0;

function readNum(raw, fallback) {
  const n = Number(raw);
  return Number.isFinite(n) && n > 0 ? n : fallback;
}

function resolveQuotaConfig(env = {}) {
  return {
    maxStorageBytes: readNum(env.MAX_STORAGE_BYTES, DEFAULT_CONFIG.maxStorageBytes),
    maxClassAOpsMonthly: readNum(env.MAX_CLASS_A_OPS_MONTHLY, DEFAULT_CONFIG.maxClassAOpsMonthly),
    maxClassBOpsMonthly: readNum(env.MAX_CLASS_B_OPS_MONTHLY, DEFAULT_CONFIG.maxClassBOpsMonthly),
    softWarnRatio: readNum(env.SOFT_WARN_RATIO, DEFAULT_CONFIG.softWarnRatio),
    criticalWarnRatio: readNum(env.CRITICAL_WARN_RATIO, DEFAULT_CONFIG.criticalWarnRatio),
    hardCapRatio: readNum(env.HARD_CAP_RATIO, DEFAULT_CONFIG.hardCapRatio),
    userDailyMaxBytes: readNum(env.USER_DAILY_MAX_BYTES, DEFAULT_CONFIG.userDailyMaxBytes),
    userDailyMaxUploads: readNum(env.USER_DAILY_MAX_UPLOADS, DEFAULT_CONFIG.userDailyMaxUploads),
  };
}

function currentMonthKey(now = new Date()) {
  return now.toISOString().slice(0, 7);
}

function currentDayKey(now = new Date()) {
  return now.toISOString().slice(0, 10);
}

function emptyMonthlyUsage(monthKey) {
  return {
    monthKey,
    storageBytes: 0,
    classAOps: 0,
    classBOps: 0,
    uploadsCount: 0,
    alertLevelSent: "none",
    updatedAt: new Date().toISOString(),
  };
}

async function getMonthlyUsage(kv, now = new Date()) {
  const mKey = currentMonthKey(now);
  if (!kv) return emptyMonthlyUsage(mKey);
  const raw = await kv.get(`month:${mKey}`, { type: "json" });
  return raw ? { ...emptyMonthlyUsage(mKey), ...raw } : emptyMonthlyUsage(mKey);
}

async function getUserDailyUsage(kv, uid, now = new Date()) {
  const dKey = currentDayKey(now);
  if (!kv) return { dateKey: dKey, bytes: 0, uploads: 0 };
  const raw = await kv.get(`user:${uid}:${dKey}`, { type: "json" });
  return raw ? { dateKey: dKey, bytes: raw.bytes || 0, uploads: raw.uploads || 0 } : { dateKey: dKey, bytes: 0, uploads: 0 };
}

function computeUsageSummary(usage, cfg) {
  const storageRatio = usage.storageBytes / cfg.maxStorageBytes;
  const classARatio = usage.classAOps / cfg.maxClassAOpsMonthly;
  const classBRatio = usage.classBOps / cfg.maxClassBOpsMonthly;
  const maxRatio = Math.max(storageRatio, classARatio, classBRatio);

  let alertLevel = "ok";
  if (maxRatio >= cfg.hardCapRatio) {
    alertLevel = "hard_cap";
  } else if (maxRatio >= cfg.criticalWarnRatio) {
    alertLevel = "critical";
  } else if (maxRatio >= cfg.softWarnRatio) {
    alertLevel = "warning";
  }

  return {
    monthKey: usage.monthKey,
    storageBytes: usage.storageBytes,
    storageLimitBytes: Math.floor(cfg.maxStorageBytes * cfg.hardCapRatio),
    freeTierStorageBytes: cfg.maxStorageBytes,
    classAOps: usage.classAOps,
    classALimit: Math.floor(cfg.maxClassAOpsMonthly * cfg.hardCapRatio),
    freeTierClassAOps: cfg.maxClassAOpsMonthly,
    classBOps: usage.classBOps,
    classBLimit: Math.floor(cfg.maxClassBOpsMonthly * cfg.hardCapRatio),
    freeTierClassBOps: cfg.maxClassBOpsMonthly,
    uploadsCount: usage.uploadsCount,
    usagePercent: Number((maxRatio * 100).toFixed(2)),
    alertLevel,
    uploadsBlocked: maxRatio >= cfg.hardCapRatio,
  };
}

const ALERT_RANK = { none: 0, ok: 0, warning: 1, critical: 2, hard_cap: 3 };

async function maybeSendWebhookAlert({ kv, monthly, summary, webhookUrl, ctx, fetcher }) {
  const nextLevel = summary.alertLevel;
  const prevRank = ALERT_RANK[monthly.alertLevelSent || "none"] || 0;
  const nextRank = ALERT_RANK[nextLevel] || 0;
  if (nextRank <= prevRank || nextRank === 0) return;

  monthly.alertLevelSent = nextLevel;
  if (kv) {
    await kv.put(`month:${monthly.monthKey}`, JSON.stringify(monthly), {
      expirationTtl: 60 * 60 * 24 * 45,
    });
  }

  if (!webhookUrl) return;
  const payload = {
    text: `[VYORA Storage Alert: ${nextLevel.toUpperCase()}] Usage reached ${summary.usagePercent}% (${(
      summary.storageBytes /
      (1024 * 1024)
    ).toFixed(1)} MB / ${(summary.freeTierStorageBytes / (1024 * 1024 * 1024)).toFixed(1)} GB, Uploads: ${
      summary.uploadsCount
    })`,
    ...summary,
  };

  const sendPromise = fetcher(webhookUrl, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  }).catch(() => {});

  if (ctx && typeof ctx.waitUntil === "function") {
    ctx.waitUntil(sendPromise);
  } else {
    await sendPromise;
  }
}

async function assertQuotaBeforeUpload({ kv, uid, incomingBytes, env, ctx, fetcher = fetch, now = new Date() }) {
  const cfg = resolveQuotaConfig(env);
  const monthly = await getMonthlyUsage(kv, now);
  const daily = await getUserDailyUsage(kv, uid, now);

  const projectedStorage = monthly.storageBytes + incomingBytes;
  const projectedClassA = monthly.classAOps + 2;

  const storageHardLimit = Math.floor(cfg.maxStorageBytes * cfg.hardCapRatio);
  const classAHardLimit = Math.floor(cfg.maxClassAOpsMonthly * cfg.hardCapRatio);

  if (projectedStorage > storageHardLimit || projectedClassA > classAHardLimit) {
    const summary = computeUsageSummary(
      { ...monthly, storageBytes: projectedStorage, classAOps: projectedClassA },
      cfg
    );
    await maybeSendWebhookAlert({ kv, monthly, summary, webhookUrl: env.ALERT_WEBHOOK_URL, ctx, fetcher });
    return { allowed: false, reason: "FREE_TIER_GUARDRAIL_REACHED", summary };
  }

  if (daily.bytes + incomingBytes > cfg.userDailyMaxBytes || daily.uploads + 1 > cfg.userDailyMaxUploads) {
    return {
      allowed: false,
      reason: "USER_DAILY_LIMIT_REACHED",
      summary: computeUsageSummary(monthly, cfg),
    };
  }

  monthly.classAOps += 1;
  monthly.updatedAt = now.toISOString();
  if (kv) {
    await kv.put(`month:${monthly.monthKey}`, JSON.stringify(monthly), {
      expirationTtl: 60 * 60 * 24 * 45,
    });
  }

  const summary = computeUsageSummary(monthly, cfg);
  await maybeSendWebhookAlert({ kv, monthly, summary, webhookUrl: env.ALERT_WEBHOOK_URL, ctx, fetcher });

  return { allowed: true, summary, monthly };
}

async function recordUploadConfirmed({ kv, uid, objectKey, confirmedBytes, env, ctx, fetcher = fetch, now = new Date() }) {
  const cfg = resolveQuotaConfig(env);
  const monthly = await getMonthlyUsage(kv, now);
  const daily = await getUserDailyUsage(kv, uid, now);

  const dedupKey = `confirmed:${objectKey}`;
  if (kv && (await kv.get(dedupKey))) {
    return computeUsageSummary(monthly, cfg);
  }
  if (kv) {
    await kv.put(dedupKey, "1", { expirationTtl: 60 * 60 * 24 * 7 });
  }

  monthly.storageBytes += Math.max(0, confirmedBytes);
  monthly.classAOps += 1;
  monthly.uploadsCount += 1;
  monthly.updatedAt = now.toISOString();

  daily.bytes += Math.max(0, confirmedBytes);
  daily.uploads += 1;

  if (kv) {
    await kv.put(`month:${monthly.monthKey}`, JSON.stringify(monthly), {
      expirationTtl: 60 * 60 * 24 * 45,
    });
    await kv.put(`user:${uid}:${daily.dateKey}`, JSON.stringify(daily), {
      expirationTtl: 60 * 60 * 24 * 2,
    });
  }

  const summary = computeUsageSummary(monthly, cfg);
  await maybeSendWebhookAlert({ kv, monthly, summary, webhookUrl: env.ALERT_WEBHOOK_URL, ctx, fetcher });
  return summary;
}

async function recordClassBRead({ kv, now = new Date(), batchSize = 20 }) {
  if (!kv) return;
  pendingReadIncrements += 1;
  if (pendingReadIncrements < Math.max(1, batchSize)) return;
  const delta = pendingReadIncrements;
  pendingReadIncrements = 0;

  const monthly = await getMonthlyUsage(kv, now);
  monthly.classBOps += delta;
  monthly.updatedAt = now.toISOString();
  await kv.put(`month:${monthly.monthKey}`, JSON.stringify(monthly), {
    expirationTtl: 60 * 60 * 24 * 45,
  });
}

// ==========================================
// 4. Worker HTTP Router & Private B2 CDN
// ==========================================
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
            "Access-Control-Allow-Methods": "GET, POST, HEAD, OPTIONS",
            "Access-Control-Allow-Headers": "Authorization, Content-Type, Range",
          },
        });
      }

      if (request.method === "GET" && url.pathname === "/health") {
        return jsonResponse(200, {
          ok: true,
          service: "vyora-b2-signer",
          provider: s3.provider,
          freeTierOnly: true,
          privateBucket: true,
          firebaseProjectId,
          b2Configured: Boolean(s3.endpointHost && s3.accessKeyId && s3.secretAccessKey),
          kvBound: Boolean(env.USAGE_KV),
          apkDownloadUrl: await resolveApkDownloadUrl(env),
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

      if ((request.method === "GET" || request.method === "HEAD") && url.pathname.startsWith("/cdn/")) {
        const objectKey = decodeURIComponent(url.pathname.slice(5));
        if (!objectKey || objectKey.includes("..")) {
          return jsonResponse(400, { error: "Invalid object key" });
        }

        const rangeHeader = request.headers.get("range");
        const cache = typeof caches !== "undefined" && caches.default ? caches.default : null;

        if (cache && request.method === "GET" && !rangeHeader) {
          const cached = await cache.match(request);
          if (cached) {
            return cached;
          }
        }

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
        return new Response(request.method === "HEAD" ? null : html, {
          status: 200,
          headers: {
            "Content-Type": "text/html; charset=utf-8",
            "Cache-Control": "no-store",
          },
        });
      }

      if ((request.method === "GET" || request.method === "HEAD") && (url.pathname === "/watch" || url.pathname.startsWith("/watch/"))) {
        const pathTail = url.pathname.length > 7 ? url.pathname.slice(7).split("/")[0] : "";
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

      if ((request.method === "GET" || request.method === "HEAD") && (url.pathname === "/channel" || url.pathname.startsWith("/channel/"))) {
        const pathTail = url.pathname.length > 9 ? decodeURIComponent(url.pathname.slice(9).split("/")[0]) : "";
        const rawSlug = String(url.searchParams.get("slug") || pathTail || "")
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
        const rawName = String(url.searchParams.get("n") || url.searchParams.get("name") || "")
          .trim()
          .slice(0, 100) || "قناة VYORA TV";
        const rawCategory = String(url.searchParams.get("c") || url.searchParams.get("category") || "")
          .trim()
          .slice(0, 48);

        const paramDownloadUrl = normalizeHttpsUrl(url.searchParams.get("dl") || "", 500);
        const downloadUrl = paramDownloadUrl || await resolveApkDownloadUrl(env);
        const deepParams = new URLSearchParams();
        if (rawCid) deepParams.set("cid", rawCid);
        if (rawSlug) deepParams.set("slug", rawSlug);
        const deepLink = deepParams.toString() ? `vyora://channel?${deepParams.toString()}` : "vyora://channel";
        const clipboardToken = rawCid ? `vyora-channel:${rawCid}` : "";

        const safeName = escapeHtml(rawName);
        const safeCategory = escapeHtml(rawCategory || "VYORA TV");
        const safeSlug = escapeHtml(rawSlug || rawCid || "vyora-tv");
        const safeDownloadUrl = escapeHtml(downloadUrl);
        const safeDeepLink = escapeHtml(deepLink);

        const html = `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>${safeName} — VYORA TV</title>
  <meta property="og:type" content="website" />
  <meta property="og:title" content="${safeName} — VYORA TV" />
  <meta property="og:description" content="شاهد قناة ${safeName} مباشرة داخل تطبيق VYORA TV" />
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
    .hint{font-size:13px;color:#b8c0d9;line-height:1.6;margin-top:14px}
  </style>
</head>
<body>
  <main class="card">
    <div class="logo">VYORA TV</div>
    <div class="badge">${safeCategory}</div>
    <h1>${safeName}</h1>
    <div class="slug">/channel/${safeSlug}</div>
    <a class="btn primary" id="openChannelBtn" href="${safeDeepLink}">فتح القناة داخل تطبيق VYORA</a>
    <a class="btn secondary" id="dlChannelApkBtn" href="${safeDownloadUrl}">تنزيل تطبيق VYORA الآن (APK)</a>
    <p class="hint">إذا كان تطبيق VYORA مثبتاً لديك ستُفتح القناة مباشرة، أو قم بتنزيل التطبيق للانضمام والمشاهدة المباشرة.</p>
  </main>
  <script>
    (function(){
      var token = ${JSON.stringify(clipboardToken)};
      var dlBtn = document.getElementById("dlChannelApkBtn");
      function copyChannelToken(){
        if (token && navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(token).catch(function(){});
        }
      }
      if (dlBtn) {
        dlBtn.addEventListener("click", copyChannelToken);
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
