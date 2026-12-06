const DEFAULT_VYORA_BACKUP_BASE_URL =
  "https://ais-pre-e57y3akun5kyelfrtgr2zw-934617219517.europe-west2.run.app";

const BACKUP_POOL_KV_PREFIX = "backup_pool:";
const BACKUP_CIPHER_KEY_KV = "system:vyora_backup_cipher_key_v1";
const ENC_PREFIX = "enc_v1:";

const textEncoder = new TextEncoder();
const textDecoder = new TextDecoder();

function bytesToBase64Url(bytes) {
  let binary = "";
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < arr.length; i++) {
    binary += String.fromCharCode(arr[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlToBytes(b64u) {
  const clean = String(b64u || "").replace(/-/g, "+").replace(/_/g, "/");
  const padLen = (4 - (clean.length % 4)) % 4;
  const padded = clean + "=".repeat(padLen);
  const binary = atob(padded);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    out[i] = binary.charCodeAt(i);
  }
  return out;
}

async function resolvePoolCipherKey(env = {}) {
  const rawSecret = String(env.VYORA_BACKUP_ENCRYPTION_KEY || env.STORAGE_ENCRYPTION_KEY || "").trim();
  let rawKeyBytes = null;
  if (rawSecret) {
    const digest = await crypto.subtle.digest("SHA-256", textEncoder.encode(`vyora-backup-master-v1:${rawSecret}`));
    rawKeyBytes = new Uint8Array(digest);
  } else if (env?.USAGE_KV && typeof env.USAGE_KV.get === "function") {
    const existing = await env.USAGE_KV.get(BACKUP_CIPHER_KEY_KV);
    if (existing && typeof existing === "string" && existing.trim()) {
      try {
        const parsed = base64UrlToBytes(existing.trim());
        if (parsed.length === 32) {
          rawKeyBytes = parsed;
        }
      } catch {
        rawKeyBytes = null;
      }
    }
    if (!rawKeyBytes && typeof env.USAGE_KV.put === "function") {
      rawKeyBytes = crypto.getRandomValues(new Uint8Array(32));
      await env.USAGE_KV.put(BACKUP_CIPHER_KEY_KV, bytesToBase64Url(rawKeyBytes));
    }
  }
  if (!rawKeyBytes) {
    throw new Error("Encryption key material unavailable (configure VYORA_BACKUP_ENCRYPTION_KEY or bind USAGE_KV)");
  }
  return crypto.subtle.importKey(
    "raw",
    rawKeyBytes,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"]
  );
}

export async function encryptPoolSecret(env, poolId, plaintext) {
  const clean = String(plaintext || "").trim();
  if (!clean) return "";
  const key = await resolvePoolCipherKey(env);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const encrypted = await crypto.subtle.encrypt(
    {
      name: "AES-GCM",
      iv,
      additionalData: textEncoder.encode(String(poolId || "")),
      tagLength: 128,
    },
    key,
    textEncoder.encode(clean)
  );
  return `${ENC_PREFIX}${bytesToBase64Url(iv)}:${bytesToBase64Url(new Uint8Array(encrypted))}`;
}

export async function decryptPoolSecret(env, poolId, token) {
  const raw = String(token || "").trim();
  if (!raw) return "";
  if (!raw.startsWith(ENC_PREFIX)) {
    throw new Error("Unsupported encrypted credential format");
  }
  const rest = raw.slice(ENC_PREFIX.length);
  const sepIdx = rest.indexOf(":");
  if (sepIdx <= 0 || sepIdx >= rest.length - 1) {
    throw new Error("Malformed encrypted credential payload");
  }
  const iv = base64UrlToBytes(rest.slice(0, sepIdx));
  const ciphertext = base64UrlToBytes(rest.slice(sepIdx + 1));
  const key = await resolvePoolCipherKey(env);
  const decrypted = await crypto.subtle.decrypt(
    {
      name: "AES-GCM",
      iv,
      additionalData: textEncoder.encode(String(poolId || "")),
      tagLength: 128,
    },
    key,
    ciphertext
  );
  return textDecoder.decode(decrypted);
}

function isDisallowedPrivateHost(hostname, allowLocalTest) {
  const h = String(hostname || "").trim().toLowerCase().replace(/^\[|\]$/g, "");
  if (!h) return true;
  if (allowLocalTest && (h === "localhost" || h === "127.0.0.1")) {
    return false;
  }
  if (
    h === "localhost" ||
    h === "0.0.0.0" ||
    h === "::1" ||
    h.endsWith(".local") ||
    h.endsWith(".internal") ||
    h.startsWith("fc") ||
    h.startsWith("fd") ||
    h.startsWith("fe80:")
  ) {
    return true;
  }
  const ipv4Match = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.exec(h);
  if (ipv4Match) {
    const a = Number(ipv4Match[1]);
    const b = Number(ipv4Match[2]);
    if (a === 10 || a === 127 || a === 0) return true;
    if (a === 169 && b === 254) return true;
    if (a === 192 && b === 168) return true;
    if (a === 172 && b >= 16 && b <= 31) return true;
  }
  return false;
}

const KNOWN_ENDPOINT_SUFFIXES = [
  "/v1/backup-storage/worker/upload",
  "/v1/backup-storage/uploads/init",
  "/v1/backup-storage/uploads",
  "/v1/backup-storage/files",
  "/v1/backup-storage/health",
  "/v1/backup-storage",
  "/api/worker/upload",
  "/api/uploads/init",
  "/api/uploads",
  "/api/files",
  "/api/health",
  "/api",
];

function stripKnownEndpointSuffix(pathname) {
  let path = String(pathname || "").replace(/\/+$/, "");
  const lower = path.toLowerCase();
  for (const suffix of KNOWN_ENDPOINT_SUFFIXES) {
    if (lower.endsWith(suffix)) {
      path = path.slice(0, path.length - suffix.length).replace(/\/+$/, "");
      break;
    }
  }
  return path;
}

export function normalizeBackupServiceUrl(rawUrl, env = {}) {
  const trimmed = String(rawUrl || "").trim().slice(0, 500);
  if (!trimmed) return "";
  const allowLocalTest = env?.ALLOW_LOCALHOST_BACKUP_URL === "true" || env?.ALLOW_LOCALHOST_BACKUP_URL === true;
  try {
    const parsed = new URL(trimmed);
    const isHttps = parsed.protocol === "https:";
    const isLocalHttp = allowLocalTest && parsed.protocol === "http:";
    if (!isHttps && !isLocalHttp) return "";
    if (parsed.username || parsed.password) return "";
    if (isDisallowedPrivateHost(parsed.hostname, allowLocalTest)) return "";
    const cleanPath = stripKnownEndpointSuffix(parsed.pathname);
    return `${parsed.protocol}//${parsed.host}${cleanPath}`.replace(/\/+$/, "");
  } catch {
    return "";
  }
}

export function maskServiceUrl(rawUrl) {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed) return "";
  try {
    const parsed = new URL(trimmed);
    const host = parsed.host;
    if (host.length <= 16) {
      return `${parsed.protocol}//${host}`;
    }
    return `${parsed.protocol}//${host.slice(0, 8)}•••${host.slice(-10)}`;
  } catch {
    return "https://•••";
  }
}

export function maskApiKey(rawKey) {
  const clean = String(rawKey || "").trim();
  if (!clean) return "";
  if (clean.length <= 8) return "••••••••";
  return `${clean.slice(0, 6)}••••${clean.slice(-4)}`;
}

export function sanitizePoolId(rawId) {
  const clean = String(rawId || "").trim();
  if (!/^[a-zA-Z0-9_-]{3,80}$/.test(clean)) return "";
  return clean;
}

export function resolveBackupConfig(env = {}) {
  const rawBase = String(env.VYORA_BACKUP_BASE_URL || DEFAULT_VYORA_BACKUP_BASE_URL).trim();
  let baseUrl = "";
  try {
    const parsed = new URL(rawBase);
    if (parsed.protocol === "https:" || parsed.protocol === "http:") {
      baseUrl = `${parsed.protocol}//${parsed.host}${parsed.pathname}`.replace(/\/+$/, "");
    }
  } catch {
    baseUrl = "";
  }
  const apiKey = String(env.VYORA_BACKUP_API_KEY || "").trim();
  return {
    baseUrl: baseUrl || DEFAULT_VYORA_BACKUP_BASE_URL,
    apiKey,
    configured: Boolean((baseUrl || DEFAULT_VYORA_BACKUP_BASE_URL) && apiKey),
    poolId: "",
    isCustomPool: false,
  };
}

async function resolvePoolBackupConfig(env = {}, poolId = "", requireCustom = false) {
  const cleanPoolId = sanitizePoolId(poolId);
  if (cleanPoolId && env?.USAGE_KV && typeof env.USAGE_KV.get === "function") {
    const stored = await env.USAGE_KV.get(`${BACKUP_POOL_KV_PREFIX}${cleanPoolId}`, { type: "json" });
    if (stored && typeof stored === "object" && stored.encryptedServiceUrl && stored.encryptedApiKey) {
      const baseUrl = await decryptPoolSecret(env, cleanPoolId, stored.encryptedServiceUrl);
      const apiKey = await decryptPoolSecret(env, cleanPoolId, stored.encryptedApiKey);
      return {
        baseUrl: baseUrl.replace(/\/+$/, ""),
        apiKey,
        configured: Boolean(baseUrl && apiKey),
        poolId: cleanPoolId,
        isCustomPool: true,
      };
    }
    if (requireCustom) {
      return {
        errorStatus: 404,
        errorCode: "BACKUP_POOL_NOT_FOUND",
        errorMessage: "Backup storage pool credentials were not found on Worker.",
      };
    }
  } else if (requireCustom && cleanPoolId) {
    return {
      errorStatus: 503,
      errorCode: "KV_NOT_CONFIGURED",
      errorMessage: "Worker USAGE_KV binding is required for dynamic backup pools.",
    };
  }
  return resolveBackupConfig(env);
}

function buildBackupCdnUrl(requestUrl, fileId, filename, poolId = "", isCustomPool = false) {
  const origin = `${requestUrl.protocol}//${requestUrl.host}`;
  const safeId = encodeURIComponent(String(fileId || "").trim());
  const safeName = encodeURIComponent(String(filename || "media.bin").trim());
  const cleanPoolId = sanitizePoolId(poolId);
  if (isCustomPool && cleanPoolId) {
    return `${origin}/v1/backup-storage/cdn/p/${encodeURIComponent(cleanPoolId)}/${safeId}/${safeName}`;
  }
  return `${origin}/v1/backup-storage/cdn/${safeId}/${safeName}`;
}

function stripInternalPoolQueryParams(searchParams) {
  const copy = new URLSearchParams(searchParams);
  copy.delete("poolId");
  copy.delete("customPool");
  const str = copy.toString();
  return str ? `?${str}` : "";
}

function parseNumber(value) {
  if (value === null || value === undefined || value === "") return null;
  const n = Number(value);
  return Number.isFinite(n) && n >= 0 ? n : null;
}

export function normalizeFilesResponse(payload, env = {}) {
  const obj = payload && typeof payload === "object" ? payload : {};
  const list = Array.isArray(obj.files)
    ? obj.files
    : Array.isArray(obj.items)
      ? obj.items
      : Array.isArray(obj.data)
        ? obj.data
        : Array.isArray(payload)
          ? payload
          : [];

  const normalizedFiles = list.map((item) => {
    const f = item && typeof item === "object" ? item : {};
    const fileId = String(f.fileId || f.id || "").trim();
    const filename = String(f.filename || f.name || f.originalName || "file").trim();
    const size = parseNumber(f.size ?? f.fileSize ?? f.bytes) ?? 0;
    return {
      fileId,
      filename,
      mimeType: String(f.mimeType || f.contentType || "application/octet-stream").trim(),
      size,
      category: String(f.category || "").trim(),
      visibility: String(f.visibility || "public").trim(),
      ownerId: String(f.ownerId || f.userId || "").trim(),
      createdAt: f.createdAt || f.uploadedAt || null,
      rawCdnUrl: String(f.cdnUrl || f.url || "").trim(),
    };
  });

  const stats = obj.stats && typeof obj.stats === "object" ? obj.stats : obj.storage && typeof obj.storage === "object" ? obj.storage : {};
  const sumFilesBytes = normalizedFiles.reduce((acc, f) => acc + (f.size || 0), 0);

  const usedBytes =
    parseNumber(obj.usedBytes ?? obj.used_bytes ?? stats.usedBytes ?? stats.used ?? obj.totalUsedBytes) ??
    sumFilesBytes;
  const configuredCap = parseNumber(env.VYORA_BACKUP_CAPACITY_BYTES);
  const capacityBytes =
    parseNumber(obj.capacityBytes ?? obj.capacity_bytes ?? obj.totalBytes ?? stats.capacityBytes ?? stats.totalBytes ?? obj.limitBytes) ??
    configuredCap;
  const remainingBytes =
    parseNumber(obj.remainingBytes ?? obj.remaining_bytes ?? stats.remainingBytes ?? stats.freeBytes) ??
    (capacityBytes !== null && usedBytes !== null ? Math.max(0, capacityBytes - usedBytes) : null);
  const filesCount =
    parseNumber(obj.filesCount ?? obj.count ?? obj.totalFiles ?? stats.filesCount) ??
    normalizedFiles.length;

  return {
    files: normalizedFiles,
    usedBytes,
    capacityBytes,
    remainingBytes,
    filesCount,
  };
}

function buildCdnHeaders(upstreamHeaders, fallbackMime = "application/octet-stream") {
  const headers = new Headers();
  for (const key of ["content-type", "content-length", "content-range", "etag", "last-modified"]) {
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

function isHtmlLikeResponse(resp, text = "") {
  const ct = String(resp?.headers?.get("content-type") || "").toLowerCase();
  if (ct.includes("text/html") || ct.includes("application/xhtml+xml")) {
    return true;
  }
  const snippet = String(text || "").trimStart().slice(0, 256).toLowerCase();
  return (
    snippet.startsWith("<!doctype") ||
    snippet.startsWith("<html") ||
    snippet.startsWith("<head") ||
    snippet.startsWith("<body") ||
    snippet.startsWith("<script")
  );
}

function summarizeUpstreamText(text = "") {
  return String(text || "")
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, 140);
}

async function readUpstreamPayload(resp) {
  const ct = String(resp.headers.get("content-type") || "").toLowerCase();
  const text = await resp.text();
  const isHtml = isHtmlLikeResponse(resp, text);
  if (isHtml) {
    return { json: null, text, isHtml: true, contentType: ct };
  }
  try {
    const parsed = JSON.parse(text);
    return { json: parsed, text, isHtml: false, contentType: ct };
  } catch {
    return { json: null, text, isHtml: false, contentType: ct };
  }
}

function buildUpstreamError({ resp, json, text, isHtml, fallbackCode = "BACKUP_UPSTREAM_ERROR", requireJson = true }) {
  if (resp.status >= 300 && resp.status < 400) {
    const location = resp.headers.get("location") || "";
    const looksLikeAuthRedirect = /accounts\.google\.com|login|signin|sso|auth/i.test(location);
    return {
      status: 502,
      code: "UPSTREAM_AUTH_REDIRECT",
      upstreamStatus: resp.status,
      error: looksLikeAuthRedirect
        ? `Storage server redirected to login/auth page (${location}). Disable interactive auth protection on the storage backend or verify Service URL.`
        : `Storage server responded with redirect HTTP ${resp.status}${location ? ` -> ${location}` : ""} instead of JSON.`,
    };
  }
  if (isHtml) {
    const summary = summarizeUpstreamText(text);
    return {
      status: 502,
      code: "UPSTREAM_RETURNED_HTML",
      upstreamStatus: resp.status,
      error: `Storage server returned an HTML page instead of JSON (HTTP ${resp.status})${summary ? `: ${summary}` : ""}. Verify Service URL points to the storage API and API key is valid.`,
    };
  }
  if (!resp.ok) {
    const statusOut = resp.status >= 400 ? resp.status : 502;
    const summary = summarizeUpstreamText(text);
    const msg =
      (json && typeof json === "object" && (json.error || json.message)) ||
      (summary ? `HTTP ${resp.status}: ${summary}` : `HTTP ${resp.status}`);
    return {
      status: statusOut,
      code: (json && typeof json === "object" && json.code) || fallbackCode,
      upstreamStatus: resp.status,
      error: String(msg),
    };
  }
  if (requireJson && (!json || typeof json !== "object")) {
    const summary = summarizeUpstreamText(text);
    return {
      status: 502,
      code: "UPSTREAM_INVALID_JSON",
      upstreamStatus: resp.status,
      error: `Storage server returned non-JSON response (HTTP ${resp.status})${summary ? `: ${summary}` : ""}`,
    };
  }
  if (json && typeof json === "object" && !Array.isArray(json) && json.ok === false) {
    return {
      status: 502,
      code: json.code || fallbackCode,
      upstreamStatus: resp.status,
      error: String(json.error || json.message || "Storage server reported failure"),
    };
  }
  return null;
}

function upstreamApiHeaders(apiKey, extra = {}) {
  return {
    "X-VYORA-API-Key": apiKey,
    Accept: "application/json",
    "X-Requested-With": "XMLHttpRequest",
    ...extra,
  };
}

export async function handleAdminSaveBackupPool({ request, env, isAdmin, jsonResponse }) {
  if (!isAdmin) {
    return jsonResponse(403, { code: "FORBIDDEN", error: "Admin privileges required" });
  }
  if (!env?.USAGE_KV || typeof env.USAGE_KV.put !== "function" || typeof env.USAGE_KV.get !== "function") {
    return jsonResponse(503, {
      code: "KV_NOT_CONFIGURED",
      error: "USAGE_KV binding is required to store encrypted storage pool credentials.",
    });
  }
  let body;
  try {
    body = await request.json();
  } catch {
    return jsonResponse(400, { code: "INVALID_JSON", error: "Invalid JSON body" });
  }

  const poolId = sanitizePoolId(body?.poolId ?? body?.id);
  if (!poolId) {
    return jsonResponse(400, { code: "INVALID_POOL_ID", error: "Valid poolId is required" });
  }

  const existing = await env.USAGE_KV.get(`${BACKUP_POOL_KV_PREFIX}${poolId}`, { type: "json" });
  const rawServiceUrl = String(body?.serviceUrl ?? "").trim();
  const rawApiKey = String(body?.apiKey ?? body?.securityKey ?? "").trim();

  let encryptedServiceUrl = existing?.encryptedServiceUrl || "";
  let maskedServiceUrl = existing?.maskedServiceUrl || "";
  if (rawServiceUrl) {
    const normalizedUrl = normalizeBackupServiceUrl(rawServiceUrl, env);
    if (!normalizedUrl) {
      return jsonResponse(400, {
        code: "INVALID_SERVICE_URL",
        error: "Service URL must be a valid public https:// URL",
      });
    }
    encryptedServiceUrl = await encryptPoolSecret(env, poolId, normalizedUrl);
    maskedServiceUrl = maskServiceUrl(normalizedUrl);
  }

  let encryptedApiKey = existing?.encryptedApiKey || "";
  let maskedApiKey = existing?.maskedApiKey || "";
  if (rawApiKey) {
    if (rawApiKey.length < 4 || rawApiKey.length > 512) {
      return jsonResponse(400, {
        code: "INVALID_API_KEY",
        error: "Security key length must be between 4 and 512 characters",
      });
    }
    encryptedApiKey = await encryptPoolSecret(env, poolId, rawApiKey);
    maskedApiKey = maskApiKey(rawApiKey);
  }

  if (!encryptedServiceUrl || !encryptedApiKey) {
    return jsonResponse(400, {
      code: "MISSING_CREDENTIALS",
      error: "Both serviceUrl and security key are required for a new VYORA backup pool",
    });
  }

  const record = {
    poolId,
    encryptedServiceUrl,
    encryptedApiKey,
    maskedServiceUrl,
    maskedApiKey,
    credentialsEncrypted: true,
    updatedAt: Date.now(),
  };
  await env.USAGE_KV.put(`${BACKUP_POOL_KV_PREFIX}${poolId}`, JSON.stringify(record));

  return jsonResponse(200, {
    ok: true,
    poolId,
    encryptedServiceUrl,
    encryptedApiKey,
    maskedServiceUrl,
    maskedApiKey,
    credentialsEncrypted: true,
  });
}

export async function handleAdminDeleteBackupPool({ poolId, env, isAdmin, jsonResponse }) {
  if (!isAdmin) {
    return jsonResponse(403, { code: "FORBIDDEN", error: "Admin privileges required" });
  }
  const cleanPoolId = sanitizePoolId(poolId);
  if (!cleanPoolId) {
    return jsonResponse(400, { code: "INVALID_POOL_ID", error: "Invalid poolId" });
  }
  if (env?.USAGE_KV && typeof env.USAGE_KV.delete === "function") {
    await env.USAGE_KV.delete(`${BACKUP_POOL_KV_PREFIX}${cleanPoolId}`);
  } else if (env?.USAGE_KV && typeof env.USAGE_KV.put === "function") {
    await env.USAGE_KV.put(`${BACKUP_POOL_KV_PREFIX}${cleanPoolId}`, "");
  }
  return jsonResponse(200, { ok: true, poolId: cleanPoolId, deleted: true });
}

export async function handleVyoraBackupRequest({
  request,
  url,
  env,
  authUser,
  isAdmin,
  fetcher,
  jsonResponse,
}) {
  const path = url.pathname;

  if ((request.method === "GET" || request.method === "HEAD") && path.startsWith("/v1/backup-storage/cdn/")) {
    const tail = path.slice("/v1/backup-storage/cdn/".length);
    const rawSegments = tail.split("/").filter(Boolean);
    if (rawSegments.length < 1 || tail.includes("..")) {
      return jsonResponse(400, { code: "INVALID_CDN_PATH", error: "Invalid backup CDN object path" });
    }

    let targetPoolId = url.searchParams.get("poolId") || "";
    let requireCustom = Boolean(targetPoolId);
    let upstreamSegments = rawSegments;
    if (rawSegments[0] === "p" && rawSegments.length >= 3) {
      targetPoolId = decodeURIComponent(rawSegments[1]);
      requireCustom = true;
      upstreamSegments = rawSegments.slice(2);
    }

    const cfg = await resolvePoolBackupConfig(env, targetPoolId, requireCustom);
    if (cfg.errorStatus) {
      return jsonResponse(cfg.errorStatus, { code: cfg.errorCode, error: cfg.errorMessage });
    }
    if (!cfg.apiKey) {
      return jsonResponse(503, {
        code: "BACKUP_API_KEY_MISSING",
        error: "VYORA_BACKUP_API_KEY secret is not configured on Worker.",
      });
    }

    const cleanSearch = stripInternalPoolQueryParams(url.searchParams);
    const upstreamUrl = `${cfg.baseUrl}/cdn/${upstreamSegments.join("/")}${cleanSearch}`;
    const upstreamHeaders = new Headers({
      "X-VYORA-API-Key": cfg.apiKey,
    });
    const rangeHeader = request.headers.get("range");
    if (rangeHeader && request.method === "GET") {
      upstreamHeaders.set("Range", rangeHeader);
    }

    let upstreamResp;
    try {
      upstreamResp = await fetcher(upstreamUrl, {
        method: request.method,
        headers: upstreamHeaders,
        redirect: "manual",
      });
    } catch (err) {
      return jsonResponse(502, {
        code: "BACKUP_UPSTREAM_UNREACHABLE",
        error: err?.message || "Backup CDN server unreachable",
      });
    }

    if (upstreamResp.status >= 300 && upstreamResp.status < 400) {
      return jsonResponse(502, {
        code: "UPSTREAM_AUTH_REDIRECT",
        error: "Backup CDN redirected instead of streaming media object",
      });
    }
    if (upstreamResp.status === 404 || upstreamResp.status === 410) {
      return jsonResponse(404, { code: "OBJECT_NOT_FOUND", error: "Backup media object not found" });
    }
    if (upstreamResp.status === 416) {
      return new Response(null, {
        status: 416,
        headers: {
          "Content-Range": upstreamResp.headers.get("content-range") || "bytes */*",
          "Access-Control-Allow-Origin": "*",
        },
      });
    }
    const upstreamCt = String(upstreamResp.headers.get("content-type") || "").toLowerCase();
    if (upstreamCt.includes("text/html") || upstreamCt.includes("application/xhtml+xml")) {
      return jsonResponse(502, {
        code: "UPSTREAM_RETURNED_HTML",
        error: "Backup CDN returned an HTML page instead of media bytes",
      });
    }
    if (!upstreamResp.ok && upstreamResp.status !== 206) {
      return jsonResponse(upstreamResp.status >= 400 ? upstreamResp.status : 502, {
        code: "BACKUP_CDN_ERROR",
        error: `Backup CDN returned HTTP ${upstreamResp.status}`,
      });
    }

    return new Response(request.method === "HEAD" ? null : upstreamResp.body, {
      status: upstreamResp.status,
      headers: buildCdnHeaders(upstreamResp.headers),
    });
  }

  if (!authUser) {
    return jsonResponse(401, { code: "UNAUTHORIZED", error: "Authentication required" });
  }

  const requestedPoolId = url.searchParams.get("poolId") || request.headers.get("x-vyora-pool-id") || "";
  const requireCustomPool =
    request.headers.get("x-vyora-custom-pool") === "1" || url.searchParams.get("customPool") === "1";
  const cfg = await resolvePoolBackupConfig(env, requestedPoolId, requireCustomPool);
  if (cfg.errorStatus) {
    return jsonResponse(cfg.errorStatus, { code: cfg.errorCode, error: cfg.errorMessage });
  }

  if (!cfg.apiKey) {
    return jsonResponse(503, {
      code: "BACKUP_API_KEY_MISSING",
      error: "VYORA_BACKUP_API_KEY secret is not configured in Cloudflare Worker secrets.",
    });
  }

  // Health & real remote capacity inspection
  if (request.method === "GET" && path === "/v1/backup-storage/health") {
    const startMs = Date.now();
    const publicBaseLabel = cfg.isCustomPool ? maskServiceUrl(cfg.baseUrl) : cfg.baseUrl;
    try {
      let resp = await fetcher(`${cfg.baseUrl}/api/files`, {
        method: "GET",
        headers: upstreamApiHeaders(cfg.apiKey),
        redirect: "manual",
      });
      let payload = await readUpstreamPayload(resp);
      let isHealthOnlyFallback = false;

      // If /api/files returned 404 or HTML, probe /api/health once (never mask 401/403 auth errors)
      if ((resp.status === 404 || payload.isHtml) && resp.status !== 401 && resp.status !== 403) {
        const healthProbeResp = await fetcher(`${cfg.baseUrl}/api/health`, {
          method: "GET",
          headers: upstreamApiHeaders(cfg.apiKey),
          redirect: "manual",
        });
        const healthProbePayload = await readUpstreamPayload(healthProbeResp);
        if (
          healthProbeResp.ok &&
          !healthProbePayload.isHtml &&
          healthProbePayload.json &&
          typeof healthProbePayload.json === "object"
        ) {
          resp = healthProbeResp;
          payload = healthProbePayload;
          isHealthOnlyFallback = true;
        }
      }

      const latencyMs = Math.max(1, Date.now() - startMs);
      const errInfo = buildUpstreamError({
        resp,
        json: payload.json,
        text: payload.text,
        isHtml: payload.isHtml,
        fallbackCode: "BACKUP_HEALTH_ERROR",
        requireJson: true,
      });

      if (errInfo) {
        return jsonResponse(200, {
          ok: false,
          reachable: false,
          code: errInfo.code,
          httpStatus: errInfo.upstreamStatus,
          latencyMs,
          poolId: cfg.poolId,
          baseUrl: publicBaseLabel,
          capacityBytes: null,
          usedBytes: null,
          remainingBytes: null,
          filesCount: null,
          error: errInfo.error,
        });
      }

      if (isHealthOnlyFallback) {
        const stats = normalizeFilesResponse(payload.json, env);
        return jsonResponse(200, {
          ok: true,
          reachable: true,
          httpStatus: resp.status,
          latencyMs,
          poolId: cfg.poolId,
          baseUrl: publicBaseLabel,
          capacityBytes: stats.capacityBytes,
          usedBytes: parseNumber(payload.json.usedBytes ?? payload.json.used_bytes),
          remainingBytes: stats.remainingBytes,
          filesCount: parseNumber(payload.json.filesCount ?? payload.json.count),
          error: "",
        });
      }

      const normalized = normalizeFilesResponse(payload.json, env);
      return jsonResponse(200, {
        ok: true,
        reachable: true,
        httpStatus: resp.status,
        latencyMs,
        poolId: cfg.poolId,
        baseUrl: publicBaseLabel,
        capacityBytes: normalized.capacityBytes,
        usedBytes: normalized.usedBytes,
        remainingBytes: normalized.remainingBytes,
        filesCount: normalized.filesCount,
        error: "",
      });
    } catch (err) {
      return jsonResponse(200, {
        ok: false,
        reachable: false,
        code: "BACKUP_UPSTREAM_UNREACHABLE",
        httpStatus: 0,
        latencyMs: Math.max(1, Date.now() - startMs),
        poolId: cfg.poolId,
        baseUrl: publicBaseLabel,
        capacityBytes: null,
        usedBytes: null,
        remainingBytes: null,
        filesCount: null,
        error: err?.message || "Failed to connect to backup storage server",
      });
    }
  }

  // File listing
  if (request.method === "GET" && path === "/v1/backup-storage/files") {
    const cleanSearch = stripInternalPoolQueryParams(url.searchParams);
    const targetUrl = `${cfg.baseUrl}/api/files${cleanSearch}`;
    try {
      const resp = await fetcher(targetUrl, {
        method: "GET",
        headers: upstreamApiHeaders(cfg.apiKey),
        redirect: "manual",
      });
      const payload = await readUpstreamPayload(resp);
      const errInfo = buildUpstreamError({
        resp,
        json: payload.json,
        text: payload.text,
        isHtml: payload.isHtml,
        fallbackCode: "BACKUP_FILES_ERROR",
        requireJson: true,
      });
      if (errInfo) {
        return jsonResponse(errInfo.status, {
          ok: false,
          code: errInfo.code,
          httpStatus: errInfo.upstreamStatus,
          error: errInfo.error,
        });
      }
      const normalized = normalizeFilesResponse(payload.json, env);
      const visibleFiles = isAdmin
        ? normalized.files
        : normalized.files.filter((f) => f.ownerId === authUser.uid);

      const filesWithCdn = visibleFiles.map((f) => ({
        ...f,
        cdnUrl: f.fileId ? buildBackupCdnUrl(url, f.fileId, f.filename, cfg.poolId, cfg.isCustomPool) : f.rawCdnUrl,
      }));

      return jsonResponse(200, {
        ok: true,
        poolId: cfg.poolId,
        files: filesWithCdn,
        filesCount: isAdmin ? normalized.filesCount : filesWithCdn.length,
        usedBytes: isAdmin ? normalized.usedBytes : filesWithCdn.reduce((acc, f) => acc + f.size, 0),
        capacityBytes: normalized.capacityBytes,
        remainingBytes: normalized.remainingBytes,
      });
    } catch (err) {
      return jsonResponse(502, {
        ok: false,
        code: "BACKUP_UPSTREAM_UNREACHABLE",
        error: err?.message || "Backup storage server unreachable",
      });
    }
  }

  // File deletion (admin or verified owner)
  if (request.method === "DELETE" && path.startsWith("/v1/backup-storage/files/")) {
    const fileId = decodeURIComponent(path.slice("/v1/backup-storage/files/".length)).trim();
    if (!fileId || fileId.includes("/") || fileId.includes("..")) {
      return jsonResponse(400, { ok: false, code: "INVALID_FILE_ID", error: "Invalid fileId" });
    }
    if (!isAdmin) {
      try {
        const listResp = await fetcher(`${cfg.baseUrl}/api/files`, {
          method: "GET",
          headers: upstreamApiHeaders(cfg.apiKey),
          redirect: "manual",
        });
        const listPayload = await readUpstreamPayload(listResp);
        const listErr = buildUpstreamError({
          resp: listResp,
          json: listPayload.json,
          text: listPayload.text,
          isHtml: listPayload.isHtml,
          fallbackCode: "OWNERSHIP_CHECK_FAILED",
          requireJson: true,
        });
        if (listErr) {
          return jsonResponse(listErr.status === 401 || listErr.status === 403 ? listErr.status : 502, {
            ok: false,
            code: listErr.code === "BACKUP_UPSTREAM_ERROR" ? "OWNERSHIP_CHECK_FAILED" : listErr.code,
            error: listErr.error || "Unable to verify file ownership",
          });
        }
        const normalized = normalizeFilesResponse(listPayload.json, env);
        const match = normalized.files.find((f) => f.fileId === fileId);
        if (match && match.ownerId && match.ownerId !== authUser.uid) {
          return jsonResponse(403, { ok: false, code: "FORBIDDEN", error: "Cannot delete another user's backup file" });
        }
        if (!match) {
          return jsonResponse(404, { ok: false, code: "OBJECT_NOT_FOUND", error: "File not found" });
        }
      } catch (err) {
        return jsonResponse(502, { ok: false, code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Upstream unreachable" });
      }
    }

    try {
      const delResp = await fetcher(`${cfg.baseUrl}/api/files/${encodeURIComponent(fileId)}`, {
        method: "DELETE",
        headers: upstreamApiHeaders(cfg.apiKey),
        redirect: "manual",
      });
      const delPayload = await readUpstreamPayload(delResp);
      if (delResp.status === 404 || delResp.status === 410) {
        return jsonResponse(404, { ok: false, code: "OBJECT_NOT_FOUND", error: "File already removed" });
      }
      const delErr = buildUpstreamError({
        resp: delResp,
        json: delPayload.json,
        text: delPayload.text,
        isHtml: delPayload.isHtml,
        fallbackCode: "BACKUP_DELETE_FAILED",
        requireJson: Boolean(delPayload.text.trim()),
      });
      if (delErr) {
        return jsonResponse(delErr.status, {
          ok: false,
          code: delErr.code,
          httpStatus: delErr.upstreamStatus,
          error: delErr.error,
        });
      }
      return jsonResponse(200, { ok: true, poolId: cfg.poolId, fileId, deleted: true, upstream: delPayload.json || null });
    } catch (err) {
      return jsonResponse(502, { ok: false, code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Delete failed" });
    }
  }

  // Direct multipart upload proxy for images and small files
  if (request.method === "POST" && path === "/v1/backup-storage/worker/upload") {
    const contentType = request.headers.get("content-type") || "";
    if (!contentType.toLowerCase().includes("multipart/form-data")) {
      return jsonResponse(400, {
        ok: false,
        code: "INVALID_CONTENT_TYPE",
        error: "Expected multipart/form-data",
      });
    }
    try {
      const upstreamResp = await fetcher(`${cfg.baseUrl}/api/worker/upload`, {
        method: "POST",
        headers: upstreamApiHeaders(cfg.apiKey, {
          "Content-Type": contentType,
          ...(request.headers.get("content-length")
            ? { "Content-Length": request.headers.get("content-length") }
            : {}),
        }),
        redirect: "manual",
        body: request.body,
      });
      const payload = await readUpstreamPayload(upstreamResp);
      const errInfo = buildUpstreamError({
        resp: upstreamResp,
        json: payload.json,
        text: payload.text,
        isHtml: payload.isHtml,
        fallbackCode: "BACKUP_UPLOAD_FAILED",
        requireJson: true,
      });
      if (errInfo) {
        return jsonResponse(errInfo.status, {
          ok: false,
          code: errInfo.code,
          httpStatus: errInfo.upstreamStatus,
          error: errInfo.error,
        });
      }
      const data = payload.json;
      const fileObj = data.file && typeof data.file === "object" ? data.file : data;
      const fileId = String(fileObj.fileId || fileObj.id || data.fileId || "").trim();
      const filename = String(fileObj.filename || fileObj.name || data.filename || "media.bin").trim();
      const rawCdnUrl = String(fileObj.cdnUrl || data.cdnUrl || data.url || "").trim();
      if (!fileId && !rawCdnUrl) {
        return jsonResponse(502, {
          ok: false,
          code: "BACKUP_INVALID_UPLOAD_RESPONSE",
          httpStatus: upstreamResp.status,
          error: "Upstream upload endpoint returned JSON without fileId or cdnUrl",
        });
      }
      const proxyCdnUrl = fileId ? buildBackupCdnUrl(url, fileId, filename, cfg.poolId, cfg.isCustomPool) : rawCdnUrl;
      return jsonResponse(upstreamResp.status, {
        ...data,
        ok: true,
        provider: "vyora_backup",
        poolId: cfg.poolId,
        fileId,
        filename,
        cdnUrl: proxyCdnUrl || rawCdnUrl,
        rawCdnUrl,
      });
    } catch (err) {
      return jsonResponse(502, {
        ok: false,
        code: "BACKUP_UPSTREAM_UNREACHABLE",
        error: err?.message || "Failed to proxy multipart upload",
      });
    }
  }

  // Resumable chunked upload: init
  if (request.method === "POST" && path === "/v1/backup-storage/uploads/init") {
    let body;
    try {
      body = await request.json();
    } catch {
      return jsonResponse(400, { ok: false, code: "INVALID_JSON", error: "Invalid JSON body" });
    }
    const initPayload = {
      filename: String(body?.filename || "upload.mp4").trim().slice(0, 180),
      mimeType: String(body?.mimeType || "application/octet-stream").trim().slice(0, 120),
      size: Math.max(1, Math.floor(Number(body?.size) || 0)),
      category: String(body?.category || "video").trim().slice(0, 40),
      visibility: String(body?.visibility || "public").trim().slice(0, 20),
      ownerId: authUser.uid,
      chunkSize: Math.max(65_536, Math.floor(Number(body?.chunkSize) || 5 * 1024 * 1024)),
    };
    try {
      const resp = await fetcher(`${cfg.baseUrl}/api/uploads/init`, {
        method: "POST",
        headers: upstreamApiHeaders(cfg.apiKey, {
          "Content-Type": "application/json",
        }),
        redirect: "manual",
        body: JSON.stringify(initPayload),
      });
      const payload = await readUpstreamPayload(resp);
      const errInfo = buildUpstreamError({
        resp,
        json: payload.json,
        text: payload.text,
        isHtml: payload.isHtml,
        fallbackCode: "BACKUP_INIT_FAILED",
        requireJson: true,
      });
      if (errInfo) {
        return jsonResponse(errInfo.status, {
          ok: false,
          code: errInfo.code,
          httpStatus: errInfo.upstreamStatus,
          error: errInfo.error,
        });
      }
      const sid = String(payload.json.sessionId || payload.json.id || "").trim();
      if (!sid) {
        return jsonResponse(502, {
          ok: false,
          code: "BACKUP_INVALID_INIT_RESPONSE",
          httpStatus: resp.status,
          error: "Upstream upload init response did not include sessionId",
        });
      }
      return jsonResponse(resp.status, {
        ...payload.json,
        ok: true,
        sessionId: sid,
      });
    } catch (err) {
      return jsonResponse(502, {
        ok: false,
        code: "BACKUP_UPSTREAM_UNREACHABLE",
        error: err?.message || "Failed to initialize chunked upload",
      });
    }
  }

  // Resumable chunked upload: session status, chunk patch, complete
  if (path.startsWith("/v1/backup-storage/uploads/")) {
    const rest = path.slice("/v1/backup-storage/uploads/".length);
    const isComplete = rest.endsWith("/complete") && request.method === "POST";
    const sessionId = isComplete
      ? decodeURIComponent(rest.slice(0, -"/complete".length)).trim()
      : decodeURIComponent(rest).trim();

    if (!sessionId || sessionId.includes("/") || sessionId.includes("..")) {
      return jsonResponse(400, { ok: false, code: "INVALID_SESSION_ID", error: "Invalid upload sessionId" });
    }

    if (request.method === "GET" && !isComplete) {
      try {
        const resp = await fetcher(`${cfg.baseUrl}/api/uploads/${encodeURIComponent(sessionId)}`, {
          method: "GET",
          headers: upstreamApiHeaders(cfg.apiKey),
          redirect: "manual",
        });
        const payload = await readUpstreamPayload(resp);
        const errInfo = buildUpstreamError({
          resp,
          json: payload.json,
          text: payload.text,
          isHtml: payload.isHtml,
          fallbackCode: "BACKUP_SESSION_STATUS_FAILED",
          requireJson: true,
        });
        if (errInfo) {
          return jsonResponse(errInfo.status, {
            ok: false,
            code: errInfo.code,
            httpStatus: errInfo.upstreamStatus,
            error: errInfo.error,
          });
        }
        return jsonResponse(resp.status, { ...payload.json, ok: true });
      } catch (err) {
        return jsonResponse(502, { ok: false, code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Session check failed" });
      }
    }

    if (request.method === "PATCH" && !isComplete) {
      const chunkIndex = request.headers.get("x-chunk-index") ?? "";
      const chunkOffset = request.headers.get("x-chunk-offset") ?? "";
      if (chunkIndex === "" || chunkOffset === "") {
        return jsonResponse(400, {
          ok: false,
          code: "MISSING_CHUNK_HEADERS",
          error: "x-chunk-index and x-chunk-offset headers are required",
        });
      }
      try {
        const resp = await fetcher(`${cfg.baseUrl}/api/uploads/${encodeURIComponent(sessionId)}`, {
          method: "PATCH",
          headers: upstreamApiHeaders(cfg.apiKey, {
            "x-chunk-index": chunkIndex,
            "x-chunk-offset": chunkOffset,
            "Content-Type": request.headers.get("content-type") || "application/octet-stream",
            ...(request.headers.get("content-length")
              ? { "Content-Length": request.headers.get("content-length") }
              : {}),
          }),
          redirect: "manual",
          body: request.body,
        });
        const payload = await readUpstreamPayload(resp);
        const errInfo = buildUpstreamError({
          resp,
          json: payload.json,
          text: payload.text,
          isHtml: payload.isHtml,
          fallbackCode: "BACKUP_CHUNK_FAILED",
          requireJson: Boolean(payload.text.trim()),
        });
        if (errInfo) {
          return jsonResponse(errInfo.status, {
            ok: false,
            code: errInfo.code,
            httpStatus: errInfo.upstreamStatus,
            error: errInfo.error,
          });
        }
        return jsonResponse(resp.status === 204 ? 200 : resp.status, payload.json || { ok: true });
      } catch (err) {
        return jsonResponse(502, { ok: false, code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Chunk upload failed" });
      }
    }

    if (isComplete) {
      try {
        const rawBody = await request.text();
        const resp = await fetcher(`${cfg.baseUrl}/api/uploads/${encodeURIComponent(sessionId)}/complete`, {
          method: "POST",
          headers: upstreamApiHeaders(cfg.apiKey, {
            "Content-Type": "application/json",
          }),
          redirect: "manual",
          body: rawBody && rawBody.trim() ? rawBody : "{}",
        });
        const payload = await readUpstreamPayload(resp);
        const errInfo = buildUpstreamError({
          resp,
          json: payload.json,
          text: payload.text,
          isHtml: payload.isHtml,
          fallbackCode: "BACKUP_COMPLETE_FAILED",
          requireJson: true,
        });
        if (errInfo) {
          return jsonResponse(errInfo.status, {
            ok: false,
            code: errInfo.code,
            httpStatus: errInfo.upstreamStatus,
            error: errInfo.error,
          });
        }
        const data = payload.json;
        const fileObj = data.file && typeof data.file === "object" ? data.file : data;
        const fileId = String(fileObj.fileId || fileObj.id || data.fileId || "").trim();
        const filename = String(fileObj.filename || fileObj.name || data.filename || "video.mp4").trim();
        const rawCdnUrl = String(fileObj.cdnUrl || data.cdnUrl || data.url || "").trim();
        if (!fileId && !rawCdnUrl) {
          return jsonResponse(502, {
            ok: false,
            code: "BACKUP_INVALID_COMPLETE_RESPONSE",
            httpStatus: resp.status,
            error: "Upstream upload complete response did not include fileId or cdnUrl",
          });
        }
        const proxyCdnUrl = fileId ? buildBackupCdnUrl(url, fileId, filename, cfg.poolId, cfg.isCustomPool) : rawCdnUrl;
        return jsonResponse(resp.status, {
          ...data,
          ok: true,
          provider: "vyora_backup",
          poolId: cfg.poolId,
          fileId,
          filename,
          cdnUrl: proxyCdnUrl || rawCdnUrl,
          rawCdnUrl,
        });
      } catch (err) {
        return jsonResponse(502, { ok: false, code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Upload complete failed" });
      }
    }
  }

  return jsonResponse(404, { code: "NOT_FOUND", error: "Backup storage route not found" });
}
