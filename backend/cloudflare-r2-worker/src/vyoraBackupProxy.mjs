const DEFAULT_VYORA_BACKUP_BASE_URL =
  "https://ais-pre-e57y3akun5kyelfrtgr2zw-934617219517.europe-west2.run.app";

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
  };
}

function buildBackupCdnUrl(requestUrl, fileId, filename) {
  const origin = `${requestUrl.protocol}//${requestUrl.host}`;
  const safeId = encodeURIComponent(String(fileId || "").trim());
  const safeName = encodeURIComponent(String(filename || "media.bin").trim());
  return `${origin}/v1/backup-storage/cdn/${safeId}/${safeName}`;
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

async function readUpstreamPayload(resp) {
  const ct = String(resp.headers.get("content-type") || "").toLowerCase();
  const text = await resp.text();
  if (ct.includes("application/json")) {
    try {
      return { json: JSON.parse(text), text };
    } catch {
      return { json: null, text };
    }
  }
  try {
    return { json: JSON.parse(text), text };
  } catch {
    return { json: null, text };
  }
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
  const cfg = resolveBackupConfig(env);
  const path = url.pathname;

  if ((request.method === "GET" || request.method === "HEAD") && path.startsWith("/v1/backup-storage/cdn/")) {
    if (!cfg.apiKey) {
      return jsonResponse(503, {
        code: "BACKUP_API_KEY_MISSING",
        error: "VYORA_BACKUP_API_KEY secret is not configured on Worker.",
      });
    }
    const tail = path.slice("/v1/backup-storage/cdn/".length);
    const segments = tail.split("/").filter(Boolean);
    if (segments.length < 1 || tail.includes("..")) {
      return jsonResponse(400, { code: "INVALID_CDN_PATH", error: "Invalid backup CDN object path" });
    }
    const upstreamUrl = `${cfg.baseUrl}/cdn/${segments.join("/")}${url.search || ""}`;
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
      });
    } catch (err) {
      return jsonResponse(502, {
        code: "BACKUP_UPSTREAM_UNREACHABLE",
        error: err?.message || "Backup CDN server unreachable",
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

  if (!cfg.apiKey) {
    return jsonResponse(503, {
      code: "BACKUP_API_KEY_MISSING",
      error: "VYORA_BACKUP_API_KEY secret is not configured in Cloudflare Worker secrets.",
    });
  }

  // Health & real remote capacity inspection
  if (request.method === "GET" && path === "/v1/backup-storage/health") {
    const startMs = Date.now();
    try {
      const resp = await fetcher(`${cfg.baseUrl}/api/files`, {
        method: "GET",
        headers: {
          "X-VYORA-API-Key": cfg.apiKey,
          Accept: "application/json",
        },
      });
      const latencyMs = Math.max(1, Date.now() - startMs);
      const { json, text } = await readUpstreamPayload(resp);
      if (!resp.ok || !json) {
        return jsonResponse(200, {
          ok: false,
          reachable: false,
          httpStatus: resp.status,
          latencyMs,
          baseUrl: cfg.baseUrl,
          capacityBytes: null,
          usedBytes: null,
          remainingBytes: null,
          filesCount: null,
          error:
            (json && (json.error || json.message)) ||
            `Upstream HTTP ${resp.status}${text ? `: ${text.replace(/<[^>]+>/g, " ").trim().slice(0, 140)}` : ""}`,
        });
      }
      const normalized = normalizeFilesResponse(json, env);
      return jsonResponse(200, {
        ok: true,
        reachable: true,
        httpStatus: resp.status,
        latencyMs,
        baseUrl: cfg.baseUrl,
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
        httpStatus: 0,
        latencyMs: Math.max(1, Date.now() - startMs),
        baseUrl: cfg.baseUrl,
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
    const targetUrl = `${cfg.baseUrl}/api/files${url.search || ""}`;
    try {
      const resp = await fetcher(targetUrl, {
        method: "GET",
        headers: {
          "X-VYORA-API-Key": cfg.apiKey,
          Accept: "application/json",
        },
      });
      const { json, text } = await readUpstreamPayload(resp);
      if (!resp.ok || !json) {
        return jsonResponse(resp.status >= 400 ? resp.status : 502, {
          code: "BACKUP_FILES_ERROR",
          httpStatus: resp.status,
          error: (json && (json.error || json.message)) || `Backup server returned HTTP ${resp.status}: ${text.slice(0, 160)}`,
        });
      }
      const normalized = normalizeFilesResponse(json, env);
      const visibleFiles = isAdmin
        ? normalized.files
        : normalized.files.filter((f) => f.ownerId === authUser.uid);

      const filesWithCdn = visibleFiles.map((f) => ({
        ...f,
        cdnUrl: f.fileId ? buildBackupCdnUrl(url, f.fileId, f.filename) : f.rawCdnUrl,
      }));

      return jsonResponse(200, {
        ok: true,
        files: filesWithCdn,
        filesCount: isAdmin ? normalized.filesCount : filesWithCdn.length,
        usedBytes: isAdmin ? normalized.usedBytes : filesWithCdn.reduce((acc, f) => acc + f.size, 0),
        capacityBytes: normalized.capacityBytes,
        remainingBytes: normalized.remainingBytes,
      });
    } catch (err) {
      return jsonResponse(502, {
        code: "BACKUP_UPSTREAM_UNREACHABLE",
        error: err?.message || "Backup storage server unreachable",
      });
    }
  }

  // File deletion (admin or verified owner)
  if (request.method === "DELETE" && path.startsWith("/v1/backup-storage/files/")) {
    const fileId = decodeURIComponent(path.slice("/v1/backup-storage/files/".length)).trim();
    if (!fileId || fileId.includes("/") || fileId.includes("..")) {
      return jsonResponse(400, { code: "INVALID_FILE_ID", error: "Invalid fileId" });
    }
    if (!isAdmin) {
      try {
        const listResp = await fetcher(`${cfg.baseUrl}/api/files`, {
          method: "GET",
          headers: { "X-VYORA-API-Key": cfg.apiKey, Accept: "application/json" },
        });
        const { json } = await readUpstreamPayload(listResp);
        if (!listResp.ok || !json) {
          return jsonResponse(502, { code: "OWNERSHIP_CHECK_FAILED", error: "Unable to verify file ownership" });
        }
        const normalized = normalizeFilesResponse(json, env);
        const match = normalized.files.find((f) => f.fileId === fileId);
        if (match && match.ownerId && match.ownerId !== authUser.uid) {
          return jsonResponse(403, { code: "FORBIDDEN", error: "Cannot delete another user's backup file" });
        }
        if (!match) {
          return jsonResponse(404, { code: "OBJECT_NOT_FOUND", error: "File not found" });
        }
      } catch (err) {
        return jsonResponse(502, { code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Upstream unreachable" });
      }
    }

    try {
      const delResp = await fetcher(`${cfg.baseUrl}/api/files/${encodeURIComponent(fileId)}`, {
        method: "DELETE",
        headers: { "X-VYORA-API-Key": cfg.apiKey },
      });
      const { json, text } = await readUpstreamPayload(delResp);
      if (delResp.status === 404 || delResp.status === 410) {
        return jsonResponse(404, { code: "OBJECT_NOT_FOUND", error: "File already removed" });
      }
      if (!delResp.ok) {
        return jsonResponse(delResp.status, {
          code: "BACKUP_DELETE_FAILED",
          error: (json && (json.error || json.message)) || text.slice(0, 160) || `HTTP ${delResp.status}`,
        });
      }
      return jsonResponse(200, { ok: true, fileId, deleted: true, upstream: json || null });
    } catch (err) {
      return jsonResponse(502, { code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Delete failed" });
    }
  }

  // Direct multipart upload proxy for images and small files
  if (request.method === "POST" && path === "/v1/backup-storage/worker/upload") {
    const contentType = request.headers.get("content-type") || "";
    if (!contentType.toLowerCase().includes("multipart/form-data")) {
      return jsonResponse(400, {
        code: "INVALID_CONTENT_TYPE",
        error: "Expected multipart/form-data",
      });
    }
    try {
      const upstreamResp = await fetcher(`${cfg.baseUrl}/api/worker/upload`, {
        method: "POST",
        headers: {
          "X-VYORA-API-Key": cfg.apiKey,
          "Content-Type": contentType,
          ...(request.headers.get("content-length")
            ? { "Content-Length": request.headers.get("content-length") }
            : {}),
        },
        body: request.body,
      });
      const { json, text } = await readUpstreamPayload(upstreamResp);
      if (!upstreamResp.ok) {
        return jsonResponse(upstreamResp.status, {
          code: "BACKUP_UPLOAD_FAILED",
          httpStatus: upstreamResp.status,
          error: (json && (json.error || json.message)) || `HTTP ${upstreamResp.status}: ${text.slice(0, 160)}`,
        });
      }
      const data = json && typeof json === "object" ? json : {};
      const fileObj = data.file && typeof data.file === "object" ? data.file : data;
      const fileId = String(fileObj.fileId || fileObj.id || data.fileId || "").trim();
      const filename = String(fileObj.filename || fileObj.name || data.filename || "media.bin").trim();
      const rawCdnUrl = String(fileObj.cdnUrl || data.cdnUrl || data.url || "").trim();
      const proxyCdnUrl = fileId ? buildBackupCdnUrl(url, fileId, filename) : rawCdnUrl;
      return jsonResponse(upstreamResp.status, {
        ...data,
        ok: true,
        provider: "vyora_backup",
        fileId,
        filename,
        cdnUrl: proxyCdnUrl || rawCdnUrl,
        rawCdnUrl,
      });
    } catch (err) {
      return jsonResponse(502, {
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
      return jsonResponse(400, { code: "INVALID_JSON", error: "Invalid JSON body" });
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
        headers: {
          "X-VYORA-API-Key": cfg.apiKey,
          "Content-Type": "application/json",
        },
        body: JSON.stringify(initPayload),
      });
      const { json, text } = await readUpstreamPayload(resp);
      if (!resp.ok) {
        return jsonResponse(resp.status, {
          code: "BACKUP_INIT_FAILED",
          httpStatus: resp.status,
          error: (json && (json.error || json.message)) || `HTTP ${resp.status}: ${text.slice(0, 160)}`,
        });
      }
      return jsonResponse(resp.status, json || { ok: true });
    } catch (err) {
      return jsonResponse(502, {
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
      return jsonResponse(400, { code: "INVALID_SESSION_ID", error: "Invalid upload sessionId" });
    }

    if (request.method === "GET" && !isComplete) {
      try {
        const resp = await fetcher(`${cfg.baseUrl}/api/uploads/${encodeURIComponent(sessionId)}`, {
          method: "GET",
          headers: { "X-VYORA-API-Key": cfg.apiKey, Accept: "application/json" },
        });
        const { json, text } = await readUpstreamPayload(resp);
        if (!resp.ok) {
          return jsonResponse(resp.status, {
            code: "BACKUP_SESSION_STATUS_FAILED",
            error: (json && (json.error || json.message)) || `HTTP ${resp.status}: ${text.slice(0, 160)}`,
          });
        }
        return jsonResponse(resp.status, json || { ok: true });
      } catch (err) {
        return jsonResponse(502, { code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Session check failed" });
      }
    }

    if (request.method === "PATCH" && !isComplete) {
      const chunkIndex = request.headers.get("x-chunk-index") ?? "";
      const chunkOffset = request.headers.get("x-chunk-offset") ?? "";
      if (chunkIndex === "" || chunkOffset === "") {
        return jsonResponse(400, {
          code: "MISSING_CHUNK_HEADERS",
          error: "x-chunk-index and x-chunk-offset headers are required",
        });
      }
      try {
        const resp = await fetcher(`${cfg.baseUrl}/api/uploads/${encodeURIComponent(sessionId)}`, {
          method: "PATCH",
          headers: {
            "X-VYORA-API-Key": cfg.apiKey,
            "x-chunk-index": chunkIndex,
            "x-chunk-offset": chunkOffset,
            "Content-Type": request.headers.get("content-type") || "application/octet-stream",
            ...(request.headers.get("content-length")
              ? { "Content-Length": request.headers.get("content-length") }
              : {}),
          },
          body: request.body,
        });
        const { json, text } = await readUpstreamPayload(resp);
        if (!resp.ok) {
          return jsonResponse(resp.status, {
            code: "BACKUP_CHUNK_FAILED",
            httpStatus: resp.status,
            error: (json && (json.error || json.message)) || `HTTP ${resp.status}: ${text.slice(0, 160)}`,
          });
        }
        return jsonResponse(resp.status, json || { ok: true });
      } catch (err) {
        return jsonResponse(502, { code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Chunk upload failed" });
      }
    }

    if (isComplete) {
      try {
        const rawBody = await request.text();
        const resp = await fetcher(`${cfg.baseUrl}/api/uploads/${encodeURIComponent(sessionId)}/complete`, {
          method: "POST",
          headers: {
            "X-VYORA-API-Key": cfg.apiKey,
            "Content-Type": "application/json",
          },
          body: rawBody && rawBody.trim() ? rawBody : "{}",
        });
        const { json, text } = await readUpstreamPayload(resp);
        if (!resp.ok) {
          return jsonResponse(resp.status, {
            code: "BACKUP_COMPLETE_FAILED",
            httpStatus: resp.status,
            error: (json && (json.error || json.message)) || `HTTP ${resp.status}: ${text.slice(0, 160)}`,
          });
        }
        const data = json && typeof json === "object" ? json : {};
        const fileObj = data.file && typeof data.file === "object" ? data.file : data;
        const fileId = String(fileObj.fileId || fileObj.id || data.fileId || "").trim();
        const filename = String(fileObj.filename || fileObj.name || data.filename || "video.mp4").trim();
        const rawCdnUrl = String(fileObj.cdnUrl || data.cdnUrl || data.url || "").trim();
        const proxyCdnUrl = fileId ? buildBackupCdnUrl(url, fileId, filename) : rawCdnUrl;
        return jsonResponse(resp.status, {
          ...data,
          ok: true,
          provider: "vyora_backup",
          fileId,
          filename,
          cdnUrl: proxyCdnUrl || rawCdnUrl,
          rawCdnUrl,
        });
      } catch (err) {
        return jsonResponse(502, { code: "BACKUP_UPSTREAM_UNREACHABLE", error: err?.message || "Upload complete failed" });
      }
    }
  }

  return jsonResponse(404, { code: "NOT_FOUND", error: "Backup storage route not found" });
}
