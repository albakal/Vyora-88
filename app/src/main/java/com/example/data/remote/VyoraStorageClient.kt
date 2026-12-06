package com.example.data.remote

import android.content.Context
import android.net.Uri
import com.example.data.model.BackupRemoteFileItem
import com.example.data.model.BackupStorageHealthSnapshot
import com.example.data.preferences.DataStoreUploadSessionStore
import com.example.data.preferences.InMemoryUploadSessionStore
import com.example.data.preferences.PersistedChunkUploadSession
import com.example.data.preferences.UploadSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InputStream
import java.net.URLEncoder

data class VyoraUploadResult(
    val fileId: String,
    val filename: String,
    val cdnUrl: String,
    val sizeBytes: Long,
    val category: String,
    val visibility: String,
    val sessionId: String = "",
    val resumedFromBytes: Long = 0L,
    val rawCdnUrl: String = ""
)

class VyoraStorageClient(
    private val httpClient: OkHttpClient,
    private val sessionStore: UploadSessionStore = InMemoryUploadSessionStore(),
    private val authHeadersProvider: suspend (endpointBaseUrl: String) -> Map<String, String> = { emptyMap() },
    private val smallFileThresholdBytes: Long = DEFAULT_SMALL_FILE_THRESHOLD_BYTES,
    private val defaultChunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
    private val maxChunkRetries: Int = DEFAULT_CHUNK_RETRIES
) {
    sealed interface ByteSource {
        val totalBytes: Long
        fun openStream(): InputStream?
    }

    class ByteArraySource(private val bytes: ByteArray) : ByteSource {
        override val totalBytes: Long = bytes.size.toLong()
        override fun openStream(): InputStream = bytes.inputStream()
    }

    class UriSource(
        private val context: Context,
        private val uri: Uri,
        override val totalBytes: Long
    ) : ByteSource {
        override fun openStream(): InputStream? = context.contentResolver.openInputStream(uri)
    }

    data class VyoraConnectionSpec(
        val endpointUrl: String,
        val directServiceUrl: String = "",
        val apiKey: String = "",
        val poolId: String = "",
        val isCustomWorkerPool: Boolean = false
    )

    internal data class EndpointRoutes(
        val logicalBase: String,
        val directUploadUrl: String,
        val initUrl: String,
        val sessionUrl: (String) -> String,
        val completeUrl: (String) -> String,
        val filesUrl: String,
        val healthUrl: String?,
        val deleteFileUrl: (String) -> String,
        val cdnFileUrl: (String, String) -> String,
        val isDirectMode: Boolean
    )

    internal fun resolveRoutes(rawEndpointUrl: String): EndpointRoutes =
        resolveRoutes(VyoraConnectionSpec(endpointUrl = rawEndpointUrl))

    internal fun resolveRoutes(spec: VyoraConnectionSpec): EndpointRoutes {
        val clean = spec.endpointUrl.trim().substringBefore('?').substringBefore('#').trimEnd('/')
        val cleanDirect = spec.directServiceUrl.trim().substringBefore('?').substringBefore('#').trimEnd('/')
        val cleanLower = clean.lowercase()
        val hasDirectApiSuffix = DIRECT_API_SUFFIXES.any { cleanLower.endsWith(it) }
        val directApiMode = cleanDirect.isNotEmpty() ||
            hasDirectApiSuffix ||
            spec.apiKey.isNotBlank() ||
            cleanLower.startsWith("http://127.0.0.1") ||
            cleanLower.startsWith("http://localhost")
        return if (directApiMode) {
            val rootSource = cleanDirect.ifEmpty { clean }
            require(rootSource.isNotEmpty()) { "Backup storage service URL is empty" }
            val root = stripSuffixes(rootSource, DIRECT_API_SUFFIXES + WORKER_PROXY_SUFFIXES)
            EndpointRoutes(
                logicalBase = root,
                directUploadUrl = "$root/api/worker/upload",
                initUrl = "$root/api/uploads/init",
                sessionUrl = { sid -> "$root/api/uploads/${urlEncode(sid)}" },
                completeUrl = { sid -> "$root/api/uploads/${urlEncode(sid)}/complete" },
                filesUrl = "$root/api/files",
                healthUrl = "$root/api/health",
                deleteFileUrl = { fid -> "$root/api/files/${urlEncode(fid)}" },
                cdnFileUrl = { fid, fname -> "$root/cdn/${urlEncode(fid)}/${urlEncode(fname)}" },
                isDirectMode = true
            )
        } else {
            require(clean.isNotEmpty()) { "Backup storage endpoint URL is empty" }
            val workerRoot = stripSuffixes(clean, WORKER_PROXY_SUFFIXES)
            val proxyBase = "$workerRoot/v1/backup-storage"
            val customPoolId = spec.poolId.trim()
            val useCustomPool = spec.isCustomWorkerPool && customPoolId.isNotEmpty()
            val poolQuery = if (useCustomPool) {
                "?poolId=${urlEncode(customPoolId)}&customPool=1"
            } else {
                ""
            }
            EndpointRoutes(
                logicalBase = if (useCustomPool) "$proxyBase#$customPoolId" else proxyBase,
                directUploadUrl = "$proxyBase/worker/upload$poolQuery",
                initUrl = "$proxyBase/uploads/init$poolQuery",
                sessionUrl = { sid -> "$proxyBase/uploads/${urlEncode(sid)}$poolQuery" },
                completeUrl = { sid -> "$proxyBase/uploads/${urlEncode(sid)}/complete$poolQuery" },
                filesUrl = "$proxyBase/files$poolQuery",
                healthUrl = "$proxyBase/health$poolQuery",
                deleteFileUrl = { fid -> "$proxyBase/files/${urlEncode(fid)}$poolQuery" },
                cdnFileUrl = { fid, fname ->
                    if (useCustomPool) {
                        "$proxyBase/cdn/p/${urlEncode(customPoolId)}/${urlEncode(fid)}/${urlEncode(fname)}"
                    } else {
                        "$proxyBase/cdn/${urlEncode(fid)}/${urlEncode(fname)}"
                    }
                },
                isDirectMode = false
            )
        }
    }

    internal suspend fun buildRequestHeaders(spec: VyoraConnectionSpec, isDirectMode: Boolean): Map<String, String> {
        val headers = linkedMapOf(
            "Accept" to "application/json",
            "X-Requested-With" to "XMLHttpRequest"
        )
        if (isDirectMode) {
            if (spec.apiKey.isNotBlank()) {
                headers["X-VYORA-API-Key"] = spec.apiKey.trim()
            }
        } else {
            val cleanBase = stripSuffixes(
                spec.endpointUrl.trim().substringBefore('?').substringBefore('#').trimEnd('/'),
                WORKER_PROXY_SUFFIXES
            )
            headers.putAll(authHeadersProvider(cleanBase))
            val cleanPoolId = spec.poolId.trim()
            if (spec.isCustomWorkerPool && cleanPoolId.isNotEmpty()) {
                headers["X-VYORA-Pool-Id"] = cleanPoolId
                headers["X-VYORA-Custom-Pool"] = "1"
            }
        }
        return headers
    }

    suspend fun upload(
        endpointUrl: String,
        source: ByteSource,
        filename: String,
        mimeType: String,
        category: String,
        visibility: String = "public",
        ownerId: String = "",
        contentHash: String = "",
        forceChunked: Boolean = false,
        chunkSizeBytes: Long = defaultChunkSizeBytes,
        onSessionResumed: ((sessionId: String, resumedBytes: Long) -> Unit)? = null,
        onProgress: (written: Long, total: Long) -> Unit = { _, _ -> },
        connectionSpec: VyoraConnectionSpec? = null
    ): VyoraUploadResult = withContext(Dispatchers.IO) {
        val resolvedSpec = connectionSpec ?: VyoraConnectionSpec(endpointUrl = endpointUrl)
        val total = source.totalBytes
        require(total > 0L) { "Cannot upload empty file to VYORA Cloud Storage" }
        val normalizedCategory = normalizeCategory(category)
        val normalizedVisibility = normalizeVisibility(visibility)
        val safeName = filename.trim().ifBlank { "media_${System.currentTimeMillis()}.bin" }
        val safeMime = mimeType.trim().ifBlank { "application/octet-stream" }

        if (!forceChunked && total <= smallFileThresholdBytes) {
            uploadSmallMultipart(
                endpointUrl = resolvedSpec.endpointUrl,
                source = source,
                filename = safeName,
                mimeType = safeMime,
                category = normalizedCategory,
                visibility = normalizedVisibility,
                ownerId = ownerId,
                onProgress = onProgress,
                connectionSpec = resolvedSpec
            )
        } else {
            uploadChunkedResumable(
                endpointUrl = resolvedSpec.endpointUrl,
                source = source,
                filename = safeName,
                mimeType = safeMime,
                category = normalizedCategory,
                visibility = normalizedVisibility,
                ownerId = ownerId,
                contentHash = contentHash,
                chunkSizeBytes = chunkSizeBytes.coerceAtLeast(16_384L),
                onSessionResumed = onSessionResumed,
                onProgress = onProgress,
                connectionSpec = resolvedSpec
            )
        }
    }

    suspend fun uploadSmallMultipart(
        endpointUrl: String,
        source: ByteSource,
        filename: String,
        mimeType: String,
        category: String,
        visibility: String,
        ownerId: String,
        onProgress: (written: Long, total: Long) -> Unit = { _, _ -> },
        connectionSpec: VyoraConnectionSpec? = null
    ): VyoraUploadResult = withContext(Dispatchers.IO) {
        val spec = connectionSpec ?: VyoraConnectionSpec(endpointUrl = endpointUrl)
        val routes = resolveRoutes(spec)
        val bytes = source.openStream()?.use { it.readBytes() }
            ?: throw IOException("Unable to read source stream for small multipart upload")
        val headers = buildRequestHeaders(spec, routes.isDirectMode)
        onProgress(0L, bytes.size.toLong())

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("category", normalizeCategory(category))
            .addFormDataPart("visibility", normalizeVisibility(visibility))
            .apply {
                if (ownerId.isNotBlank()) addFormDataPart("ownerId", ownerId.trim())
            }
            .addFormDataPart(
                "file",
                filename,
                bytes.toRequestBody(mimeType.toMediaType())
            )
            .build()

        val reqBuilder = Request.Builder()
            .url(routes.directUploadUrl)
            .post(multipart)
        headers.forEach { (k, v) -> reqBuilder.addHeader(k, v) }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val contentType = resp.header("Content-Type")
            val hadRedirect = resp.priorResponse != null
            if (!resp.isSuccessful || isHtmlResponse(contentType, raw)) {
                throw StorageHttpException(
                    httpCode = resp.code,
                    rawBody = raw,
                    message = diagnoseResponseError(
                        httpCode = resp.code,
                        contentType = contentType,
                        rawBody = raw,
                        hadRedirect = hadRedirect,
                        finalUrl = resp.request.url.toString(),
                        operationName = "upload"
                    )
                )
            }
            onProgress(bytes.size.toLong(), bytes.size.toLong())
            parseCompletedUploadJson(raw, resp.code, contentType, hadRedirect, resp.request.url.toString(), routes, filename, bytes.size.toLong(), category, visibility)
        }
    }

    suspend fun uploadChunkedResumable(
        endpointUrl: String,
        source: ByteSource,
        filename: String,
        mimeType: String,
        category: String,
        visibility: String,
        ownerId: String,
        contentHash: String,
        chunkSizeBytes: Long = defaultChunkSizeBytes,
        onSessionResumed: ((sessionId: String, resumedBytes: Long) -> Unit)? = null,
        onProgress: (written: Long, total: Long) -> Unit = { _, _ -> },
        connectionSpec: VyoraConnectionSpec? = null
    ): VyoraUploadResult = withContext(Dispatchers.IO) {
        val spec = connectionSpec ?: VyoraConnectionSpec(endpointUrl = endpointUrl)
        val routes = resolveRoutes(spec)
        val totalBytes = source.totalBytes
        val safeChunkSize = chunkSizeBytes.coerceAtLeast(16_384L).coerceAtMost(50L * 1024L * 1024L)
        val fingerprint = DataStoreUploadSessionStore.buildFingerprint(
            endpointBaseUrl = routes.logicalBase,
            ownerId = ownerId,
            contentHash = contentHash.ifBlank { "$filename:$totalBytes" },
            totalBytes = totalBytes,
            category = category,
            visibility = visibility
        )

        val headers = buildRequestHeaders(spec, routes.isDirectMode)
        var sessionId = ""
        var resumeOffset = 0L
        var activeChunkSize = safeChunkSize

        val existing = sessionStore.getSession(fingerprint)
        if (existing != null && existing.totalBytes == totalBytes) {
            val statusCheck = fetchRemoteSessionOffset(routes.sessionUrl(existing.sessionId), headers)
            if (statusCheck != null && statusCheck in 0L until totalBytes) {
                sessionId = existing.sessionId
                resumeOffset = statusCheck
                activeChunkSize = existing.chunkSize.coerceAtLeast(16_384L)
                if (resumeOffset > 0L) {
                    onSessionResumed?.invoke(sessionId, resumeOffset)
                    onProgress(resumeOffset, totalBytes)
                }
            } else {
                sessionStore.removeSession(fingerprint)
            }
        }

        if (sessionId.isEmpty()) {
            val initPayloadMap = linkedMapOf<String, Any?>(
                "filename" to filename,
                "mimeType" to mimeType,
                "size" to totalBytes,
                "category" to category,
                "visibility" to visibility,
                "chunkSize" to activeChunkSize
            ).apply {
                if (ownerId.isNotBlank()) put("ownerId", ownerId)
            }
            val initReq = Request.Builder()
                .url(routes.initUrl)
                .post(VyoraJson.encodeObject(initPayloadMap).toRequestBody(JSON_MEDIA_TYPE))
                .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                .build()

            val initJson = httpClient.newCall(initReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val ct = resp.header("Content-Type")
                val hadRedirect = resp.priorResponse != null
                if (!resp.isSuccessful || isHtmlResponse(ct, raw)) {
                    throw StorageHttpException(
                        resp.code,
                        raw,
                        diagnoseResponseError(resp.code, ct, raw, hadRedirect, resp.request.url.toString(), "upload init")
                    )
                }
                val parsed = VyoraJson.parseObject(raw)
                    ?: throw StorageHttpException(
                        resp.code,
                        raw,
                        diagnoseResponseError(resp.code, ct, raw, hadRedirect, resp.request.url.toString(), "upload init")
                    )
                if (parsed.has("ok") && !parsed.optBoolean("ok", true)) {
                    throw StorageHttpException(resp.code, raw, parseServerError(resp.code, raw))
                }
                parsed to raw
            }
            val parsedInit = initJson.first
            val rawInit = initJson.second
            sessionId = parsedInit.optString("sessionId", "")
                .ifBlank { parsedInit.optString("id", "") }
                .trim()
            if (sessionId.isEmpty()) {
                throw StorageHttpException(200, rawInit, "Upload server did not return sessionId")
            }
            val serverChunk = parsedInit.optLong("chunkSize", 0L)
            if (serverChunk >= 16_384L) {
                activeChunkSize = serverChunk
            }
            resumeOffset = parsedInit.optLong("uploadedBytes", 0L).coerceIn(0L, totalBytes)
            sessionStore.saveSession(
                PersistedChunkUploadSession(
                    fingerprint = fingerprint,
                    sessionId = sessionId,
                    endpointBaseUrl = routes.logicalBase,
                    filename = filename,
                    mimeType = mimeType,
                    totalBytes = totalBytes,
                    chunkSize = activeChunkSize,
                    uploadedBytes = resumeOffset,
                    nextChunkIndex = (resumeOffset / activeChunkSize).toInt(),
                    category = category,
                    visibility = visibility,
                    ownerId = ownerId,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }

        val stream = source.openStream()
            ?: throw IOException("Unable to open upload stream")
        stream.use { input ->
            skipExact(input, resumeOffset)
            var currentOffset = resumeOffset
            var chunkIndex = (currentOffset / activeChunkSize).toInt()
            val buffer = ByteArray(activeChunkSize.toInt())

            while (currentOffset < totalBytes) {
                val maxToRead = minOf(activeChunkSize, totalBytes - currentOffset).toInt()
                val readCount = readFullyUpTo(input, buffer, maxToRead)
                if (readCount <= 0) break

                val chunkBytes = if (readCount == buffer.size) buffer else buffer.copyOf(readCount)
                sendChunkWithRetry(
                    url = routes.sessionUrl(sessionId),
                    headers = headers,
                    chunkIndex = chunkIndex,
                    chunkOffset = currentOffset,
                    chunkBytes = chunkBytes
                )

                currentOffset += readCount
                chunkIndex += 1
                onProgress(currentOffset, totalBytes)

                sessionStore.saveSession(
                    PersistedChunkUploadSession(
                        fingerprint = fingerprint,
                        sessionId = sessionId,
                        endpointBaseUrl = routes.logicalBase,
                        filename = filename,
                        mimeType = mimeType,
                        totalBytes = totalBytes,
                        chunkSize = activeChunkSize,
                        uploadedBytes = currentOffset,
                        nextChunkIndex = chunkIndex,
                        category = category,
                        visibility = visibility,
                        ownerId = ownerId,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }

        val completeReq = Request.Builder()
            .url(routes.completeUrl(sessionId))
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
            .build()

        val completed = httpClient.newCall(completeReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val ct = resp.header("Content-Type")
            val hadRedirect = resp.priorResponse != null
            if (!resp.isSuccessful || isHtmlResponse(ct, raw)) {
                throw StorageHttpException(
                    resp.code,
                    raw,
                    diagnoseResponseError(resp.code, ct, raw, hadRedirect, resp.request.url.toString(), "upload complete")
                )
            }
            parseCompletedUploadJson(raw, resp.code, ct, hadRedirect, resp.request.url.toString(), routes, filename, totalBytes, category, visibility)
        }

        sessionStore.removeSession(fingerprint)
        completed.copy(sessionId = sessionId, resumedFromBytes = resumeOffset)
    }

    private suspend fun sendChunkWithRetry(
        url: String,
        headers: Map<String, String>,
        chunkIndex: Int,
        chunkOffset: Long,
        chunkBytes: ByteArray
    ) {
        var attempt = 0
        var lastErr: Exception? = null
        while (attempt < maxChunkRetries) {
            attempt += 1
            try {
                val req = Request.Builder()
                    .url(url)
                    .patch(chunkBytes.toRequestBody(OCTET_STREAM))
                    .addHeader("x-chunk-index", chunkIndex.toString())
                    .addHeader("x-chunk-offset", chunkOffset.toString())
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val ct = resp.header("Content-Type")
                    val hadRedirect = resp.priorResponse != null
                    if (resp.isSuccessful && !isHtmlResponse(ct, raw)) {
                        if (raw.isNotBlank()) {
                            val json = VyoraJson.parseObject(raw)
                            if (json != null && json.has("ok") && !json.optBoolean("ok", true)) {
                                throw StorageHttpException(resp.code, raw, parseServerError(resp.code, raw))
                            }
                        }
                        return
                    }
                    val ex = StorageHttpException(
                        resp.code,
                        raw,
                        diagnoseResponseError(resp.code, ct, raw, hadRedirect, resp.request.url.toString(), "chunk upload")
                    )
                    if (resp.code in setOf(400, 401, 402, 403, 404, 413, 429, 507) || isHtmlResponse(ct, raw)) {
                        throw ex
                    }
                    lastErr = ex
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: StorageHttpException) {
                if (e.httpCode in setOf(400, 401, 402, 403, 404, 413, 429, 507) || isHtmlResponse(null, e.rawBody)) throw e
                lastErr = e
            } catch (e: Exception) {
                lastErr = e
            }
            if (attempt < maxChunkRetries) {
                delay(250L * attempt)
            }
        }
        throw (lastErr ?: IOException("Chunk $chunkIndex upload failed"))
    }

    private fun fetchRemoteSessionOffset(url: String, headers: Map<String, String>): Long? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .get()
                .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                if (isHtmlResponse(resp.header("Content-Type"), raw)) return@use null
                val json = VyoraJson.parseObject(raw) ?: return@use null
                val offset = json.optLong("uploadedBytes", -1L)
                if (offset >= 0L) offset else {
                    json.optLong("receivedBytes", -1L).takeIf { it >= 0L }
                }
            }
        }.getOrNull()
    }

    suspend fun fetchHealth(
        endpointUrl: String,
        poolId: String = "",
        connectionSpec: VyoraConnectionSpec? = null
    ): BackupStorageHealthSnapshot =
        withContext(Dispatchers.IO) {
            val spec = connectionSpec ?: VyoraConnectionSpec(endpointUrl = endpointUrl, poolId = poolId)
            val routes = resolveRoutes(spec)
            val primaryUrl = if (routes.isDirectMode) routes.filesUrl else (routes.healthUrl ?: routes.filesUrl)
            val startMs = System.currentTimeMillis()
            try {
                val headers = buildRequestHeaders(spec, routes.isDirectMode)
                val req = Request.Builder()
                    .url(primaryUrl)
                    .get()
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    var finalCode = resp.code
                    var finalRaw = resp.body?.string().orEmpty()
                    var finalCt = resp.header("Content-Type")
                    var finalHadRedirect = resp.priorResponse != null
                    var finalReqUrl = resp.request.url.toString()
                    var usedDirectHealthFallback = false

                    // In direct mode, if /api/files returned 404 or HTML, probe /api/health once (never hide 401/403 auth errors)
                    if (routes.isDirectMode &&
                        routes.healthUrl != null &&
                        finalCode != 401 &&
                        finalCode != 403 &&
                        (!resp.isSuccessful && finalCode == 404 || isHtmlResponse(finalCt, finalRaw))
                    ) {
                        val healthReq = Request.Builder()
                            .url(routes.healthUrl)
                            .get()
                            .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                            .build()
                        httpClient.newCall(healthReq).execute().use { hResp ->
                            val hRaw = hResp.body?.string().orEmpty()
                            val hCt = hResp.header("Content-Type")
                            if (hResp.isSuccessful && !isHtmlResponse(hCt, hRaw) && VyoraJson.parseObject(hRaw) != null) {
                                finalCode = hResp.code
                                finalRaw = hRaw
                                finalCt = hCt
                                finalHadRedirect = hResp.priorResponse != null
                                finalReqUrl = hResp.request.url.toString()
                                usedDirectHealthFallback = true
                            }
                        }
                    }

                    val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    if (finalCode !in 200..299 || isHtmlResponse(finalCt, finalRaw)) {
                        return@withContext BackupStorageHealthSnapshot(
                            poolId = poolId,
                            baseUrl = routes.logicalBase,
                            reachable = false,
                            httpStatus = finalCode,
                            latencyMs = latency,
                            error = diagnoseResponseError(finalCode, finalCt, finalRaw, finalHadRedirect, finalReqUrl, "health check"),
                            checkedAtMs = System.currentTimeMillis()
                        )
                    }
                    val root = VyoraJson.parseObject(finalRaw)
                    if (root == null && VyoraJson.parseArray(finalRaw) == null) {
                        return@withContext BackupStorageHealthSnapshot(
                            poolId = poolId,
                            baseUrl = routes.logicalBase,
                            reachable = false,
                            httpStatus = finalCode,
                            latencyMs = latency,
                            error = diagnoseResponseError(finalCode, finalCt, finalRaw, finalHadRedirect, finalReqUrl, "health check"),
                            checkedAtMs = System.currentTimeMillis()
                        )
                    }
                    if ((!routes.isDirectMode || usedDirectHealthFallback) && root != null && (root.has("reachable") || usedDirectHealthFallback)) {
                        val reachable = if (root.has("reachable")) root.optBoolean("reachable", false) else root.optBoolean("ok", true)
                        val cap = root.optLongOrNull("capacityBytes")
                        val used = root.optLongOrNull("usedBytes")
                        val rem = root.optLongOrNull("remainingBytes")
                            ?: if (cap != null && used != null) (cap - used).coerceAtLeast(0L) else null
                        val filesCount = root.optIntOrNull("filesCount")
                        return@withContext BackupStorageHealthSnapshot(
                            poolId = poolId,
                            baseUrl = root.optString("baseUrl", routes.logicalBase),
                            reachable = reachable,
                            httpStatus = root.optInt("httpStatus", finalCode),
                            latencyMs = root.optLong("latencyMs", latency),
                            capacityBytes = cap,
                            usedBytes = used,
                            remainingBytes = rem,
                            filesCount = filesCount,
                            error = root.optString("error", ""),
                            checkedAtMs = System.currentTimeMillis()
                        )
                    }
                    val parsedFiles = parseFilesJson(finalRaw, routes, poolId, finalCode, latency)
                    BackupStorageHealthSnapshot(
                        poolId = poolId,
                        baseUrl = routes.logicalBase,
                        reachable = true,
                        httpStatus = finalCode,
                        latencyMs = latency,
                        capacityBytes = parsedFiles.second.capacityBytes,
                        usedBytes = parsedFiles.second.usedBytes,
                        remainingBytes = parsedFiles.second.remainingBytes,
                        filesCount = parsedFiles.second.filesCount,
                        error = "",
                        checkedAtMs = System.currentTimeMillis()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BackupStorageHealthSnapshot(
                    poolId = poolId,
                    baseUrl = routes.logicalBase,
                    reachable = false,
                    httpStatus = (e as? StorageHttpException)?.httpCode ?: 0,
                    latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                    error = e.localizedMessage ?: "Connection failed",
                    checkedAtMs = System.currentTimeMillis()
                )
            }
        }

    suspend fun listFiles(
        endpointUrl: String,
        poolId: String = "",
        connectionSpec: VyoraConnectionSpec? = null
    ): Result<Pair<List<BackupRemoteFileItem>, BackupStorageHealthSnapshot>> = withContext(Dispatchers.IO) {
        runCatching {
            val spec = connectionSpec ?: VyoraConnectionSpec(endpointUrl = endpointUrl, poolId = poolId)
            val routes = resolveRoutes(spec)
            val headers = buildRequestHeaders(spec, routes.isDirectMode)
            val startMs = System.currentTimeMillis()
            val req = Request.Builder()
                .url(routes.filesUrl)
                .get()
                .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val ct = resp.header("Content-Type")
                val hadRedirect = resp.priorResponse != null
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                if (!resp.isSuccessful || isHtmlResponse(ct, raw)) {
                    throw StorageHttpException(
                        resp.code,
                        raw,
                        diagnoseResponseError(resp.code, ct, raw, hadRedirect, resp.request.url.toString(), "list files")
                    )
                }
                val (items, snap) = parseFilesJson(raw, routes, poolId, resp.code, latency)
                items to snap
            }
        }
    }

    suspend fun deleteFile(
        endpointUrl: String,
        fileId: String,
        connectionSpec: VyoraConnectionSpec? = null
    ): CloudDeleteResult = withContext(Dispatchers.IO) {
        val cleanId = fileId.trim()
        if (cleanId.isEmpty()) {
            return@withContext CloudDeleteResult(deleted = false, errorMessage = "Missing fileId")
        }
        val spec = connectionSpec ?: VyoraConnectionSpec(endpointUrl = endpointUrl)
        val routes = resolveRoutes(spec)
        runCatching {
            val headers = buildRequestHeaders(spec, routes.isDirectMode)
            val req = Request.Builder()
                .url(routes.deleteFileUrl(cleanId))
                .delete()
                .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val ct = resp.header("Content-Type")
                val hadRedirect = resp.priorResponse != null
                when {
                    resp.code == 404 || resp.code == 410 ->
                        CloudDeleteResult(deleted = true, alreadyGone = true, httpCode = resp.code)
                    resp.isSuccessful && !isHtmlResponse(ct, raw) -> {
                        if (raw.isNotBlank()) {
                            val json = VyoraJson.parseObject(raw)
                            if (json != null && json.has("ok") && !json.optBoolean("ok", true)) {
                                return@use CloudDeleteResult(
                                    deleted = false,
                                    httpCode = resp.code,
                                    errorMessage = parseServerError(resp.code, raw)
                                )
                            }
                        }
                        CloudDeleteResult(deleted = true, httpCode = resp.code)
                    }
                    else -> CloudDeleteResult(
                        deleted = false,
                        httpCode = resp.code,
                        errorMessage = diagnoseResponseError(resp.code, ct, raw, hadRedirect, resp.request.url.toString(), "delete file")
                    )
                }
            }
        }.getOrElse { err ->
            CloudDeleteResult(
                deleted = false,
                httpCode = (err as? StorageHttpException)?.httpCode ?: 0,
                errorMessage = err.localizedMessage ?: "Delete failed"
            )
        }
    }

    suspend fun verifyCdnRangePlayback(cdnUrl: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(cdnUrl.trim())
                .addHeader("Range", "bytes=0-15")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val ct = resp.header("Content-Type")
                if ((resp.code == 206 || resp.isSuccessful) && !isHtmlResponse(ct, "")) {
                    resp.code
                } else {
                    val raw = resp.body?.string().orEmpty()
                    throw StorageHttpException(
                        resp.code,
                        raw,
                        diagnoseResponseError(resp.code, ct, raw, resp.priorResponse != null, resp.request.url.toString(), "CDN playback")
                    )
                }
            }
        }
    }

    private fun parseCompletedUploadJson(
        rawBody: String,
        httpCode: Int,
        contentType: String?,
        hadRedirect: Boolean,
        finalUrl: String,
        routes: EndpointRoutes,
        fallbackFilename: String,
        fallbackSize: Long,
        category: String,
        visibility: String
    ): VyoraUploadResult {
        if (isHtmlResponse(contentType, rawBody)) {
            throw StorageHttpException(
                httpCode = httpCode,
                rawBody = rawBody,
                message = diagnoseResponseError(httpCode, contentType, rawBody, hadRedirect, finalUrl, "upload")
            )
        }
        val root = VyoraJson.parseObject(rawBody)
            ?: throw StorageHttpException(
                httpCode = httpCode,
                rawBody = rawBody,
                message = diagnoseResponseError(httpCode, contentType, rawBody, hadRedirect, finalUrl, "upload")
            )
        if (root.has("ok") && !root.optBoolean("ok", true)) {
            throw StorageHttpException(httpCode, rawBody, parseServerError(httpCode, rawBody))
        }
        val fileObj = root.optJSONObject("file") ?: root
        val fileId = fileObj.optString("fileId", "").ifBlank {
            fileObj.optString("id", "").ifBlank { root.optString("fileId", "") }
        }.trim()
        val filename = fileObj.optString("filename", "").ifBlank {
            fileObj.optString("name", "").ifBlank { fallbackFilename }
        }.trim()
        val rawCdn = fileObj.optString("rawCdnUrl", "").ifBlank {
            fileObj.optString("cdnUrl", "").ifBlank { root.optString("cdnUrl", root.optString("url", "")) }
        }.trim()
        val effectiveCdn = fileObj.optString("cdnUrl", "").trim().takeIf {
            it.startsWith("https://") || it.startsWith("http://127.0.0.1") || it.startsWith("http://localhost")
        } ?: if (fileId.isNotBlank()) {
            routes.cdnFileUrl(fileId, filename)
        } else {
            rawCdn
        }
        if (effectiveCdn.isBlank()) {
            throw StorageHttpException(
                httpCode = httpCode,
                rawBody = rawBody,
                message = "Backup storage returned JSON without a valid fileId or CDN URL"
            )
        }
        val size = fileObj.optLong("size", 0L).takeIf { it > 0L } ?: fallbackSize
        return VyoraUploadResult(
            fileId = fileId,
            filename = filename,
            cdnUrl = effectiveCdn,
            sizeBytes = size,
            category = category,
            visibility = visibility,
            rawCdnUrl = rawCdn
        )
    }

    private fun parseFilesJson(
        rawBody: String,
        routes: EndpointRoutes,
        poolId: String = "",
        httpCode: Int = 200,
        latencyMs: Long = 0L
    ): Pair<List<BackupRemoteFileItem>, BackupStorageHealthSnapshot> {
        val root = VyoraJson.parseObject(rawBody)
        val topLevelArray = if (root == null) VyoraJson.parseArray(rawBody) else null
        if (root == null && topLevelArray == null) {
            throw StorageHttpException(
                httpCode = httpCode,
                rawBody = rawBody,
                message = diagnoseResponseError(httpCode, null, rawBody, false, routes.filesUrl, "list files")
            )
        }
        if (root != null && root.has("ok") && !root.optBoolean("ok", true)) {
            throw StorageHttpException(httpCode, rawBody, parseServerError(httpCode, rawBody))
        }
        val array: VyoraJsonArray? = when {
            root != null && root.has("files") -> root.optJSONArray("files")
            root != null && root.has("items") -> root.optJSONArray("items")
            root != null && root.has("data") -> root.optJSONArray("data")
            else -> topLevelArray
        }
        val items = mutableListOf<BackupRemoteFileItem>()
        if (array != null) {
            for (i in 0 until array.length()) {
                val f = array.optJSONObject(i) ?: continue
                val fileId = f.optString("fileId", "").ifBlank { f.optString("id", "") }.trim()
                val filename = f.optString("filename", "").ifBlank { f.optString("name", "file") }.trim()
                val cdn = f.optString("cdnUrl", "").ifBlank {
                    if (fileId.isNotBlank()) routes.cdnFileUrl(fileId, filename) else ""
                }
                items.add(
                    BackupRemoteFileItem(
                        fileId = fileId,
                        filename = filename,
                        mimeType = f.optString("mimeType", "application/octet-stream"),
                        sizeBytes = f.optLong("size", f.optLong("fileSize", 0L)).coerceAtLeast(0L),
                        category = f.optString("category", ""),
                        visibility = f.optString("visibility", "public"),
                        ownerId = f.optString("ownerId", f.optString("userId", "")),
                        cdnUrl = cdn,
                        createdAtRaw = f.optString("createdAt", "")
                    )
                )
            }
        }
        val statsObj = root?.optJSONObject("stats") ?: root?.optJSONObject("storage")
        val used = root?.optLongOrNull("usedBytes")
            ?: statsObj?.optLongOrNull("usedBytes")
            ?: items.sumOf { it.sizeBytes }
        val cap = root?.optLongOrNull("capacityBytes")
            ?: root?.optLongOrNull("totalBytes")
            ?: statsObj?.optLongOrNull("capacityBytes")
            ?: statsObj?.optLongOrNull("totalBytes")
        val rem = root?.optLongOrNull("remainingBytes")
            ?: statsObj?.optLongOrNull("remainingBytes")
            ?: if (cap != null) (cap - used).coerceAtLeast(0L) else null
        val count = root?.optIntOrNull("filesCount")
            ?: root?.optIntOrNull("count")
            ?: items.size

        val snap = BackupStorageHealthSnapshot(
            poolId = poolId,
            baseUrl = routes.logicalBase,
            reachable = true,
            httpStatus = httpCode,
            latencyMs = latencyMs,
            capacityBytes = cap,
            usedBytes = used,
            remainingBytes = rem,
            filesCount = count,
            error = "",
            checkedAtMs = System.currentTimeMillis()
        )
        return items to snap
    }

    companion object {
        const val DEFAULT_SMALL_FILE_THRESHOLD_BYTES: Long = 5L * 1024L * 1024L
        const val DEFAULT_CHUNK_SIZE_BYTES: Long = 2L * 1024L * 1024L
        const val DEFAULT_CHUNK_RETRIES: Int = 3
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val OCTET_STREAM = "application/octet-stream".toMediaType()

        fun normalizeCategory(raw: String): String {
            return when (raw.trim().lowercase()) {
                "video", "videos", "channel_movie", "live_replay" -> "video"
                "image", "images", "thumbnails", "channel_logo", "channel_program_posters", "channel_ads", "posters" -> "image"
                "audio", "sounds", "sound" -> "audio"
                "avatar", "avatars" -> "avatar"
                "post", "posts", "chat_media" -> "post"
                "document", "documents", "doc", "docs" -> "document"
                else -> "document"
            }
        }

        fun normalizeVisibility(raw: String): String =
            if (raw.trim().equals("private", ignoreCase = true)) "private" else "public"

        fun extractPoolIdFromCdnUrl(url: String): String {
            val clean = url.trim().substringBefore('?').substringBefore('#')
            val marker = "/cdn/"
            val idx = clean.indexOf(marker)
            if (idx < 0) return ""
            val parts = clean.substring(idx + marker.length).trimStart('/').split('/')
            return if (parts.size >= 3 && parts[0] == "p") parts[1] else ""
        }

        fun extractFileIdAndNameFromUrl(url: String): Pair<String, String>? {
            val clean = url.trim().substringBefore('?').substringBefore('#')
            val marker = "/cdn/"
            val idx = clean.indexOf(marker)
            if (idx < 0) return null
            val tail = clean.substring(idx + marker.length).trimStart('/')
            val parts = tail.split('/')
            if (parts.isEmpty() || parts[0].isBlank()) return null
            return if (parts[0] == "p" && parts.size >= 3) {
                val fid = parts[2]
                val fname = parts.getOrNull(3).orEmpty()
                if (fid.isBlank()) null else (fid to fname)
            } else {
                val fid = parts[0]
                val fname = parts.getOrNull(1).orEmpty()
                fid to fname
            }
        }

        private val DIRECT_API_SUFFIXES = listOf(
            "/api/worker/upload",
            "/api/uploads/init",
            "/api/uploads",
            "/api/files",
            "/api/health",
            "/api"
        )

        private val WORKER_PROXY_SUFFIXES = listOf(
            "/v1/backup-storage/worker/upload",
            "/v1/backup-storage/uploads/init",
            "/v1/backup-storage/uploads",
            "/v1/backup-storage/files",
            "/v1/backup-storage/health",
            "/v1/backup-storage",
            "/worker/upload",
            "/uploads/init"
        )

        private fun stripSuffixes(raw: String, suffixes: List<String>): String {
            var current = raw.trim().trimEnd('/')
            val lower = current.lowercase()
            for (suffix in suffixes) {
                if (lower.endsWith(suffix)) {
                    current = current.dropLast(suffix.length).trimEnd('/')
                    break
                }
            }
            return current
        }

        fun isHtmlResponse(contentType: String?, rawBody: String): Boolean {
            val ct = contentType.orEmpty().lowercase()
            if (ct.contains("text/html") || ct.contains("application/xhtml+xml")) return true
            val snippet = rawBody.trimStart().take(256).lowercase()
            return snippet.startsWith("<!doctype") ||
                snippet.startsWith("<html") ||
                snippet.startsWith("<head") ||
                snippet.startsWith("<body") ||
                snippet.startsWith("<script")
        }

        fun diagnoseResponseError(
            httpCode: Int,
            contentType: String?,
            rawBody: String,
            hadRedirect: Boolean,
            finalUrl: String,
            operationName: String = "request"
        ): String {
            val isHtml = isHtmlResponse(contentType, rawBody)
            if (hadRedirect && (finalUrl.contains("accounts.google.com", ignoreCase = true) ||
                    finalUrl.contains("/login", ignoreCase = true) ||
                    finalUrl.contains("auth", ignoreCase = true) ||
                    isHtml)
            ) {
                return "HTTP $httpCode: Endpoint redirected to a login/HTML page ($finalUrl) instead of returning JSON during $operationName. Verify Service URL & auth permissions."
            }
            if (isHtml) {
                val stripped = rawBody.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim().take(100)
                return "Server returned HTML page instead of JSON (HTTP $httpCode, $operationName). Check Service URL / Worker endpoint${if (stripped.isNotBlank()) ": $stripped" else ""}"
            }
            return parseServerError(httpCode, rawBody)
        }

        private fun parseServerError(httpCode: Int, rawBody: String): String {
            val json = VyoraJson.parseObject(rawBody)
            val msg = json?.optString("error", "").orEmpty()
                .ifBlank { json?.optString("message", "").orEmpty() }
            if (msg.isNotBlank()) return "HTTP $httpCode: $msg"
            val stripped = rawBody.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim().take(120)
            return if (stripped.isNotBlank()) "HTTP $httpCode: $stripped" else "HTTP $httpCode"
        }

        private fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        private fun skipExact(input: InputStream, bytesToSkip: Long) {
            var remaining = bytesToSkip
            while (remaining > 0L) {
                val skipped = input.skip(remaining)
                if (skipped > 0L) {
                    remaining -= skipped
                } else {
                    if (input.read() < 0) break
                    remaining -= 1L
                }
            }
        }

        private fun readFullyUpTo(input: InputStream, buffer: ByteArray, maxLen: Int): Int {
            var total = 0
            while (total < maxLen) {
                val read = input.read(buffer, total, maxLen - total)
                if (read <= 0) break
                total += read
            }
            return total
        }
    }
}
