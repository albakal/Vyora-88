package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.model.CloudStoragePool
import com.example.data.preferences.DataStoreUploadSessionStore
import com.example.earn.EarnLogic
import com.example.util.StorageCredentialCipher
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

sealed interface UploadStatus {
    data class Progress(val percent: Int) : UploadStatus
    data class Completed(
        val downloadUrl: String,
        val thumbnailUrl: String = "",
        val contentHash: String = "",
        val fileSizeBytes: Long = 0L,
        val objectKey: String = "",
        val thumbnailObjectKey: String = "",
        val poolId: String = "",
        val provider: String = "",
        val wasDeduplicated: Boolean = false,
        val deleteToken: String = "",
        val thumbnailDeleteToken: String = ""
    ) : UploadStatus
    data class Failed(val message: String) : UploadStatus
}

data class StorageOperationEvent(
    val eventType: String,
    val severity: String = "info",
    val poolId: String = "",
    val poolLabel: String = "",
    val provider: String = "",
    val targetPoolId: String = "",
    val targetProvider: String = "",
    val category: String = "",
    val visibility: String = "public",
    val fileId: String = "",
    val sessionId: String = "",
    val objectKey: String = "",
    val mediaUrl: String = "",
    val fileSizeBytes: Long = 0L,
    val httpCode: Int = 0,
    val message: String = ""
)

data class ReusableCloudAsset(
    val assetId: String,
    val mediaUrl: String,
    val thumbnailUrl: String = "",
    val objectKey: String = "",
    val thumbnailObjectKey: String = "",
    val poolId: String = "",
    val provider: String = "",
    val fileSizeBytes: Long = 0L
)

data class CloudDeleteResult(
    val deleted: Boolean,
    val alreadyGone: Boolean = false,
    val httpCode: Int = 0,
    val errorMessage: String = ""
)

data class R2SignedUploadTicket(
    val uploadUrl: String,
    val cdnUrl: String,
    val objectKey: String,
    val expiresInSec: Int = 300,
    val contentType: String = "application/octet-stream"
)

data class R2QuotaSummary(
    val monthKey: String = "",
    val storageBytes: Long = 0L,
    val storageLimitBytes: Long = 9_500_000_000L,
    val freeTierStorageBytes: Long = 10_000_000_000L,
    val classAOps: Long = 0L,
    val classALimit: Long = 950_000L,
    val freeTierClassAOps: Long = 1_000_000L,
    val classBOps: Long = 0L,
    val classBLimit: Long = 9_500_000L,
    val freeTierClassBOps: Long = 10_000_000L,
    val uploadsCount: Long = 0L,
    val usagePercent: Double = 0.0,
    val alertLevel: String = "ok",
    val uploadsBlocked: Boolean = false
)

data class CloudinaryUploadResult(
    val secureUrl: String,
    val publicId: String,
    val derivedPosterUrl: String = "",
    val resourceType: String = "",
    val deleteToken: String = ""
)

data class CloudinaryAssetRef(
    val cloudName: String,
    val resourceType: String,
    val publicId: String,
    val isDerivedTransformation: Boolean = false
)

sealed interface ActiveMediaBackend {
    data class Cloudinary(val cloudName: String, val uploadPreset: String) : ActiveMediaBackend
    data class WorkerS3(val baseUrl: String) : ActiveMediaBackend
    data class Supabase(val endpointUrl: String, val anonKey: String, val bucketName: String) : ActiveMediaBackend
    data class VyoraBackup(val endpointUrl: String) : ActiveMediaBackend
}

class StorageHttpException(
    val httpCode: Int,
    val rawBody: String,
    message: String
) : IllegalStateException(message)

class StorageMediaRepository(
    private val appContext: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val cloudinaryApiKeyOverride: String? = null,
    private val cloudinaryApiSecretOverride: String? = null,
    vyoraClientOverride: VyoraStorageClient? = null
) {
    private val vyoraStorageClient: VyoraStorageClient = vyoraClientOverride ?: VyoraStorageClient(
        httpClient = httpClient,
        sessionStore = DataStoreUploadSessionStore(appContext),
        authHeadersProvider = { endpoint ->
            if (endpoint.startsWith("http://127.0.0.1") || endpoint.startsWith("http://localhost")) {
                emptyMap()
            } else {
                val token = requireFirebaseIdToken()
                mapOf("Authorization" to "Bearer $token")
            }
        }
    )

    private val recentCloudinaryDeleteTokens = ConcurrentHashMap<String, String>()
    private val recentCloudinaryRefs = ConcurrentHashMap<String, CloudinaryAssetRef>()
    @Volatile
    private var dynamicBaseUrl: String = ""

    @Volatile
    private var dynamicBackendMode: String = ""

    @Volatile
    private var dynamicCloudName: String = ""

    @Volatile
    private var dynamicUploadPreset: String = ""

    @Volatile
    private var dynamicStoragePools: List<CloudStoragePool> = emptyList()

    @Volatile
    private var autoFailoverEnabled: Boolean = true

    @Volatile
    private var lastFailoverActive: Boolean = false

    @Volatile
    private var poolTelemetryCallback: ((poolId: String, bytesAdded: Long, markFull: Boolean) -> Unit)? = null

    @Volatile
    private var operationLogCallback: ((StorageOperationEvent) -> Unit)? = null

    @Volatile
    private var assetLookupHandler: (suspend (contentHash: String, fileSizeBytes: Long, ownerUid: String) -> ReusableCloudAsset?)? = null

    @Volatile
    private var assetDedupHitCallback: (suspend (assetId: String) -> Unit)? = null

    fun setPoolTelemetryCallback(callback: (poolId: String, bytesAdded: Long, markFull: Boolean) -> Unit) {
        poolTelemetryCallback = callback
    }

    fun setOperationLogCallback(callback: (StorageOperationEvent) -> Unit) {
        operationLogCallback = callback
    }

    fun setAssetDeduplicationHooks(
        lookup: suspend (contentHash: String, fileSizeBytes: Long, ownerUid: String) -> ReusableCloudAsset?,
        onDedupHit: suspend (assetId: String) -> Unit
    ) {
        assetLookupHandler = lookup
        assetDedupHitCallback = onDedupHit
    }

    fun updateStoragePools(pools: List<CloudStoragePool>, autoFailover: Boolean = true) {
        dynamicStoragePools = pools.sortedWith(compareBy<CloudStoragePool> { it.priority }.thenBy { it.label })
        autoFailoverEnabled = autoFailover
    }

    fun updateSignerBaseUrl(rawUrl: String) {
        dynamicBaseUrl = normalizeSignerBaseUrl(rawUrl)
    }

    fun updateStorageConfig(
        backend: String,
        workerUrl: String,
        cloudName: String,
        uploadPreset: String
    ) {
        dynamicBackendMode = backend.trim().lowercase()
        dynamicBaseUrl = normalizeSignerBaseUrl(workerUrl)
        dynamicCloudName = cloudName.trim()
        dynamicUploadPreset = uploadPreset.trim()
    }

    fun resolveSignerBaseUrl(): String {
        val poolWorker = dynamicStoragePools
            .firstOrNull { it.provider == "worker_s3" && it.status == "active" && it.endpointUrl.startsWith("https://") }
            ?.endpointUrl
            .orEmpty()
        if (poolWorker.isNotEmpty()) return normalizeSignerBaseUrl(poolWorker)
        val fromAdmin = normalizeSignerBaseUrl(dynamicBaseUrl)
        if (fromAdmin.isNotEmpty()) return fromAdmin
        val fromResources = normalizeSignerBaseUrl(appContext.getString(R.string.r2_signer_base_url))
        if (fromResources.isNotEmpty()) return fromResources
        throw IllegalStateException(appContext.getString(R.string.r2_worker_not_configured))
    }

    private fun resolveFallbackCloudConfig(): Pair<String, String> {
        val cloudName = dynamicCloudName.ifBlank {
            runCatching { appContext.getString(R.string.cloudinary_cloud_name_default).trim() }.getOrDefault("")
        }
        val uploadPreset = dynamicUploadPreset.ifBlank {
            runCatching { appContext.getString(R.string.cloudinary_upload_preset_default).trim() }.getOrDefault("")
        }
        return cloudName to uploadPreset
    }

    private fun resolveFallbackWorkerUrl(): String =
        dynamicBaseUrl.ifBlank {
            normalizeSignerBaseUrl(runCatching { appContext.getString(R.string.r2_signer_base_url) }.getOrDefault(""))
        }

    fun resolveActiveBackend(): ActiveMediaBackend {
        val candidates = resolveCandidatePools(incomingBytes = 0L)
        val first = candidates.firstOrNull()
        if (first != null) {
            return when (first.provider) {
                "supabase" -> ActiveMediaBackend.Supabase(first.endpointUrl, first.anonKey, first.bucketName)
                "worker_s3" -> ActiveMediaBackend.WorkerS3(first.endpointUrl)
                "vyora_backup" -> {
                    val spec = resolveVyoraConnectionSpec(first)
                    ActiveMediaBackend.VyoraBackup(spec.directServiceUrl.ifBlank { spec.endpointUrl })
                }
                else -> ActiveMediaBackend.Cloudinary(first.cloudName, first.uploadPreset)
            }
        }
        throw IllegalStateException(appContext.getString(R.string.r2_worker_not_configured))
    }

    fun resolveCandidatePools(incomingBytes: Long): List<CloudStoragePool> {
        val (cloudName, uploadPreset) = resolveFallbackCloudConfig()
        val workerUrl = resolveFallbackWorkerUrl()
        return orderCandidatePools(
            pools = dynamicStoragePools,
            incomingBytes = incomingBytes,
            autoFailover = autoFailoverEnabled,
            preferredBackendMode = dynamicBackendMode,
            fallbackCloudName = cloudName,
            fallbackUploadPreset = uploadPreset,
            fallbackWorkerUrl = workerUrl
        )
    }

    fun resolveVyoraConnectionSpec(pool: CloudStoragePool): VyoraStorageClient.VyoraConnectionSpec =
        Companion.resolveVyoraConnectionSpec(pool, appContext)

    fun uploadVideoWithThumbnail(
        context: Context,
        userId: String,
        videoUri: Uri,
        customCoverUri: Uri? = null,
        categoryHint: String = "video",
        visibility: String = "public"
    ): Flow<UploadStatus> = channelFlow {
        val resolvedCategory = VyoraStorageClient.normalizeCategory(categoryHint.ifBlank { "video" })
        val resolvedVisibility = VyoraStorageClient.normalizeVisibility(visibility)
        try {
            val ownerUid = resolveOwnerUid(userId)
            send(UploadStatus.Progress(5))

            val (contentHash, measuredSize) = runCatching {
                context.contentResolver.openInputStream(videoUri)?.use { stream ->
                    EarnLogic.computeStreamSha256AndSize(stream)
                }
            }.getOrNull() ?: ("" to -1L)

            if (measuredSize <= 0L) {
                send(UploadStatus.Failed("تعذر قراءة ملف الفيديو المختار"))
                return@channelFlow
            }

            // Smart deduplication: avoid re-uploading identical video content hash + size
            if (contentHash.isNotBlank()) {
                val matchedExisting = runCatching {
                    assetLookupHandler?.invoke(contentHash, measuredSize, ownerUid)
                }.getOrNull()
                val isSupportedUrl = matchedExisting != null && (
                    matchedExisting.mediaUrl.startsWith("https://") ||
                        matchedExisting.mediaUrl.startsWith("http://127.0.0.1") ||
                        matchedExisting.mediaUrl.startsWith("http://localhost")
                    )
                if (matchedExisting != null && isSupportedUrl) {
                    val reachable = runCatching { verifyRemoteUrlExists(matchedExisting.mediaUrl) }.getOrDefault(false)
                    if (reachable) {
                        runCatching { assetDedupHitCallback?.invoke(matchedExisting.assetId) }
                        emitLog(
                            StorageOperationEvent(
                                eventType = "dedup_hit",
                                severity = "info",
                                poolId = matchedExisting.poolId,
                                provider = matchedExisting.provider,
                                category = resolvedCategory,
                                visibility = resolvedVisibility,
                                objectKey = matchedExisting.objectKey,
                                mediaUrl = matchedExisting.mediaUrl,
                                fileSizeBytes = measuredSize,
                                message = "Reused existing asset via SHA-256 deduplication"
                            )
                        )
                        send(UploadStatus.Progress(100))
                        send(
                            UploadStatus.Completed(
                                downloadUrl = matchedExisting.mediaUrl,
                                thumbnailUrl = matchedExisting.thumbnailUrl,
                                contentHash = contentHash,
                                fileSizeBytes = measuredSize,
                                objectKey = matchedExisting.objectKey,
                                thumbnailObjectKey = matchedExisting.thumbnailObjectKey,
                                poolId = matchedExisting.poolId,
                                provider = matchedExisting.provider,
                                wasDeduplicated = true
                            )
                        )
                        return@channelFlow
                    }
                }
            }

            val contentType = context.contentResolver.getType(videoUri) ?: "video/mp4"
            val ext = guessVideoExtension(contentType)
            val configuredPrimary = dynamicStoragePools
                .filter { it.isConfigured() && it.status != "disabled" }
                .minByOrNull { it.priority }
            val candidates = resolveCandidatePools(measuredSize)
            if (candidates.isEmpty()) {
                send(UploadStatus.Failed(appContext.getString(R.string.r2_worker_not_configured)))
                return@channelFlow
            }

            val selectedFirst = candidates.first()
            if (configuredPrimary != null && selectedFirst.id != configuredPrimary.id && configuredPrimary.isThresholdReached(measuredSize)) {
                lastFailoverActive = true
                emitLog(
                    StorageOperationEvent(
                        eventType = "threshold_alert",
                        severity = "warning",
                        poolId = configuredPrimary.id,
                        poolLabel = configuredPrimary.label,
                        provider = configuredPrimary.provider,
                        targetPoolId = selectedFirst.id,
                        targetProvider = selectedFirst.provider,
                        category = resolvedCategory,
                        visibility = resolvedVisibility,
                        fileSizeBytes = measuredSize,
                        message = "Primary pool reached ${configuredPrimary.normalizedAlertThresholdPercent()}% threshold; routing to ${selectedFirst.label}"
                    )
                )
            }

            var lastError: Exception? = null
            var uploadedResult: UploadStatus.Completed? = null

            for ((poolIndex, pool) in candidates.withIndex()) {
                if (pool.provider == "cloudinary" && measuredSize > CLOUDINARY_MAX_VIDEO_BYTES) {
                    lastError = IllegalStateException(
                        "حجم الفيديو يتجاوز حد الباقة المجانية في Cloudinary (100 ميجابايت)."
                    )
                    if (autoFailoverEnabled && poolIndex < candidates.lastIndex) {
                        val nextPool = candidates[poolIndex + 1]
                        lastFailoverActive = true
                        emitFailoverLog(pool, nextPool, resolvedCategory, resolvedVisibility, measuredSize, 413, lastError.localizedMessage.orEmpty())
                        continue
                    } else break
                }

                try {
                    val result = uploadVideoToSinglePool(
                        pool = pool,
                        context = context,
                        ownerUid = ownerUid,
                        videoUri = videoUri,
                        customCoverUri = customCoverUri,
                        contentType = contentType,
                        ext = ext,
                        measuredSize = measuredSize,
                        contentHash = contentHash,
                        category = resolvedCategory,
                        visibility = resolvedVisibility,
                        onProgress = { pct -> trySend(UploadStatus.Progress(pct)) }
                    )
                    poolTelemetryCallback?.invoke(pool.id, measuredSize, false)
                    handleSuccessfulPoolOutcome(
                        pool = pool,
                        configuredPrimary = configuredPrimary,
                        category = resolvedCategory,
                        visibility = resolvedVisibility,
                        fileId = result.objectKey,
                        mediaUrl = result.downloadUrl,
                        sizeBytes = measuredSize
                    )
                    uploadedResult = result
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    val httpCode = (e as? StorageHttpException)?.httpCode ?: 0
                    val isQuota = isQuotaOrCapacityError(httpCode.takeIf { it > 0 }, e.localizedMessage)
                    if (isQuota) {
                        poolTelemetryCallback?.invoke(pool.id, 0L, true)
                    }
                    Log.w(TAG, "Pool ${pool.label} (${pool.provider}) upload error; failover=${autoFailoverEnabled}", e)
                    if (autoFailoverEnabled && poolIndex < candidates.lastIndex) {
                        val nextPool = candidates[poolIndex + 1]
                        lastFailoverActive = true
                        emitFailoverLog(
                            failedPool = pool,
                            nextPool = nextPool,
                            category = resolvedCategory,
                            visibility = resolvedVisibility,
                            sizeBytes = measuredSize,
                            httpCode = httpCode,
                            reason = e.localizedMessage ?: "Pool upload error"
                        )
                    } else {
                        emitFailureLog(pool, resolvedCategory, resolvedVisibility, measuredSize, httpCode, e.localizedMessage ?: "Upload failed")
                        break
                    }
                }
            }

            if (uploadedResult != null) {
                send(UploadStatus.Progress(100))
                send(uploadedResult)
            } else {
                send(UploadStatus.Failed(friendlyMediaError(lastError ?: IllegalStateException("Upload failed"))))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Video upload failed", e)
            send(UploadStatus.Failed(friendlyMediaError(e)))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun uploadVideoToSinglePool(
        pool: CloudStoragePool,
        context: Context,
        ownerUid: String,
        videoUri: Uri,
        customCoverUri: Uri?,
        contentType: String,
        ext: String,
        measuredSize: Long,
        contentHash: String,
        category: String = "video",
        visibility: String = "public",
        onProgress: (Int) -> Unit
    ): UploadStatus.Completed {
        val thumbBytes = if (customCoverUri != null) {
            readUriBytes(context, customCoverUri)?.let {
                encodeCompressedImageBytes(it, maxEdgePx = 720) ?: it
            }
        } else {
            extractVideoFrameBytes(context, videoUri)
        }

        return when (pool.provider) {
            "vyora_backup" -> {
                onProgress(10)
                var lastSentPct = 10
                val spec = resolveVyoraConnectionSpec(pool)
                val videoName = "video_${System.currentTimeMillis()}.$ext"
                val videoResult = vyoraStorageClient.upload(
                    endpointUrl = spec.endpointUrl,
                    source = VyoraStorageClient.UriSource(context, videoUri, measuredSize),
                    filename = videoName,
                    mimeType = contentType,
                    category = category,
                    visibility = visibility,
                    ownerId = ownerUid,
                    contentHash = contentHash,
                    forceChunked = true,
                    onSessionResumed = { sid, resumedBytes ->
                        emitLog(
                            StorageOperationEvent(
                                eventType = "session_resumed",
                                severity = "info",
                                poolId = pool.id,
                                poolLabel = pool.label,
                                provider = pool.provider,
                                category = category,
                                visibility = visibility,
                                sessionId = sid,
                                fileSizeBytes = measuredSize,
                                message = "Resumed chunked upload from byte $resumedBytes"
                            )
                        )
                    },
                    onProgress = { written, total ->
                        val pct = (12 + ((written * 68L) / total.coerceAtLeast(1L))).toInt().coerceIn(12, 80)
                        if (pct >= lastSentPct + 4) {
                            lastSentPct = pct
                            onProgress(pct)
                        }
                    },
                    connectionSpec = spec
                )
                onProgress(85)
                var thumbKey = ""
                val thumbCdnUrl = if (thumbBytes != null && thumbBytes.isNotEmpty()) {
                    runCatching {
                        val thumbRes = vyoraStorageClient.upload(
                            endpointUrl = spec.endpointUrl,
                            source = VyoraStorageClient.ByteArraySource(thumbBytes),
                            filename = "thumb_${System.currentTimeMillis()}.jpg",
                            mimeType = "image/jpeg",
                            category = "image",
                            visibility = visibility,
                            ownerId = ownerUid,
                            connectionSpec = spec
                        )
                        thumbKey = thumbRes.fileId
                        thumbRes.cdnUrl
                    }.getOrDefault("")
                } else ""
                UploadStatus.Completed(
                    downloadUrl = videoResult.cdnUrl,
                    thumbnailUrl = thumbCdnUrl,
                    contentHash = contentHash,
                    fileSizeBytes = measuredSize.coerceAtLeast(0L),
                    objectKey = videoResult.fileId,
                    thumbnailObjectKey = thumbKey,
                    poolId = pool.id,
                    provider = pool.provider
                )
            }
            "cloudinary" -> {
                onProgress(10)
                var lastSentPct = 10
                val videoRes = uploadUriToCloudinary(
                    context = context,
                    uri = videoUri,
                    cloudName = pool.cloudName,
                    uploadPreset = pool.uploadPreset,
                    resourceType = "video",
                    folder = "vyora/videos/$ownerUid",
                    fileName = "video_${System.currentTimeMillis()}.$ext",
                    contentType = contentType,
                    totalBytes = measuredSize,
                    onProgress = { written, total ->
                        val pct = (12 + ((written * 68L) / total.coerceAtLeast(1L))).toInt().coerceIn(12, 80)
                        if (pct >= lastSentPct + 4) {
                            lastSentPct = pct
                            onProgress(pct)
                        }
                    }
                )
                onProgress(84)
                val thumbRes = if (thumbBytes != null && thumbBytes.isNotEmpty()) {
                    runCatching {
                        uploadBytesToCloudinary(
                            bytes = thumbBytes,
                            cloudName = pool.cloudName,
                            uploadPreset = pool.uploadPreset,
                            resourceType = "image",
                            folder = "vyora/thumbnails/$ownerUid",
                            fileName = "thumb_${System.currentTimeMillis()}.jpg",
                            contentType = "image/jpeg"
                        )
                    }.getOrNull()
                } else {
                    null
                }
                val thumbUrl = thumbRes?.secureUrl ?: videoRes.derivedPosterUrl
                UploadStatus.Completed(
                    downloadUrl = videoRes.secureUrl,
                    thumbnailUrl = thumbUrl,
                    contentHash = contentHash,
                    fileSizeBytes = measuredSize.coerceAtLeast(0L),
                    objectKey = videoRes.publicId,
                    thumbnailObjectKey = thumbRes?.publicId.orEmpty(),
                    poolId = pool.id,
                    provider = pool.provider,
                    deleteToken = videoRes.deleteToken,
                    thumbnailDeleteToken = thumbRes?.deleteToken.orEmpty()
                )
            }

            "supabase" -> {
                onProgress(10)
                var lastSentPct = 10
                val stamp = System.currentTimeMillis()
                val videoPath = "videos/$ownerUid/video_$stamp.$ext"
                val thumbPath = "thumbnails/$ownerUid/thumb_$stamp.jpg"
                val videoUrl = uploadUriToSupabase(
                    context = context,
                    uri = videoUri,
                    endpointUrl = pool.endpointUrl,
                    anonKey = pool.anonKey,
                    bucketName = pool.bucketName,
                    objectPath = videoPath,
                    contentType = contentType,
                    totalBytes = measuredSize,
                    onProgress = { written, total ->
                        val pct = (12 + ((written * 68L) / total.coerceAtLeast(1L))).toInt().coerceIn(12, 80)
                        if (pct >= lastSentPct + 4) {
                            lastSentPct = pct
                            onProgress(pct)
                        }
                    }
                )
                onProgress(85)
                var uploadedThumbKey = ""
                val thumbUrl = if (thumbBytes != null && thumbBytes.isNotEmpty()) {
                    runCatching {
                        val url = uploadBytesToSupabase(
                            bytes = thumbBytes,
                            endpointUrl = pool.endpointUrl,
                            anonKey = pool.anonKey,
                            bucketName = pool.bucketName,
                            objectPath = thumbPath,
                            contentType = "image/jpeg"
                        )
                        uploadedThumbKey = thumbPath
                        url
                    }.getOrDefault("")
                } else ""
                UploadStatus.Completed(
                    downloadUrl = videoUrl,
                    thumbnailUrl = thumbUrl,
                    contentHash = contentHash,
                    fileSizeBytes = measuredSize.coerceAtLeast(0L),
                    objectKey = videoPath,
                    thumbnailObjectKey = uploadedThumbKey,
                    poolId = pool.id,
                    provider = pool.provider
                )
            }

            else -> { // worker_s3
                val baseUrl = pool.endpointUrl
                val idToken = requireFirebaseIdToken()
                onProgress(10)
                val videoTicket = requestSignedUpload(
                    baseUrl = baseUrl,
                    idToken = idToken,
                    folder = "videos",
                    extension = ext,
                    contentType = contentType,
                    fileSizeBytes = measuredSize
                )
                var lastSentPct = 12
                onProgress(lastSentPct)
                putUriStreamToPresignedUrl(
                    context = context,
                    uri = videoUri,
                    uploadUrl = videoTicket.uploadUrl,
                    contentType = videoTicket.contentType,
                    totalBytes = measuredSize,
                    onProgress = { written, total ->
                        val pct = (12 + ((written * 68L) / total.coerceAtLeast(1L))).toInt().coerceIn(12, 80)
                        if (pct >= lastSentPct + 4) {
                            lastSentPct = pct
                            onProgress(pct)
                        }
                    }
                )
                onProgress(82)
                confirmUpload(baseUrl, idToken, videoTicket.objectKey, measuredSize)
                onProgress(86)
                var thumbKey = ""
                val thumbCdnUrl = if (thumbBytes != null && thumbBytes.isNotEmpty()) {
                    runCatching {
                        val thumbTicket = requestSignedUpload(
                            baseUrl = baseUrl,
                            idToken = idToken,
                            folder = "thumbnails",
                            extension = "jpg",
                            contentType = "image/jpeg",
                            fileSizeBytes = thumbBytes.size.toLong()
                        )
                        putBytesToPresignedUrl(thumbBytes, thumbTicket.uploadUrl, "image/jpeg")
                        confirmUpload(baseUrl, idToken, thumbTicket.objectKey, thumbBytes.size.toLong())
                        thumbKey = thumbTicket.objectKey
                        thumbTicket.cdnUrl
                    }.getOrDefault("")
                } else ""
                UploadStatus.Completed(
                    downloadUrl = videoTicket.cdnUrl,
                    thumbnailUrl = thumbCdnUrl,
                    contentHash = contentHash,
                    fileSizeBytes = measuredSize.coerceAtLeast(0L),
                    objectKey = videoTicket.objectKey,
                    thumbnailObjectKey = thumbKey,
                    poolId = pool.id,
                    provider = pool.provider
                )
            }
        }
    }

    suspend fun uploadImage(
        userId: String,
        folder: String,
        uri: Uri,
        categoryHint: String = "",
        visibility: String = "public"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ownerUid = resolveOwnerUid(userId)
            val cleanFolder = folder.trim().trim('/')
            require(cleanFolder.isNotEmpty()) { "Invalid upload folder" }
            val resolvedCategory = VyoraStorageClient.normalizeCategory(categoryHint.ifBlank { cleanFolder })
            val resolvedVisibility = VyoraStorageClient.normalizeVisibility(visibility)

            val rawBytes = readUriBytes(appContext, uri)
                ?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("تعذر قراءة ملف الصورة المختار")
            val compressedBytes = encodeCompressedImageBytes(rawBytes)
            val payload = compressedBytes?.takeIf { it.isNotEmpty() } ?: rawBytes
            val isJpeg = compressedBytes != null && compressedBytes.isNotEmpty()
            val ext = if (isJpeg) "jpg" else guessExtensionFromUri(appContext, uri)
            val mime = if (isJpeg) "image/jpeg" else (appContext.contentResolver.getType(uri) ?: "image/jpeg")

            val configuredPrimary = dynamicStoragePools
                .filter { it.isConfigured() && it.status != "disabled" }
                .minByOrNull { it.priority }
            val candidates = resolveCandidatePools(payload.size.toLong())
            if (candidates.isEmpty()) throw IllegalStateException(appContext.getString(R.string.r2_worker_not_configured))

            val selectedFirst = candidates.first()
            if (configuredPrimary != null && selectedFirst.id != configuredPrimary.id && configuredPrimary.isThresholdReached(payload.size.toLong())) {
                lastFailoverActive = true
                emitLog(
                    StorageOperationEvent(
                        eventType = "threshold_alert",
                        severity = "warning",
                        poolId = configuredPrimary.id,
                        poolLabel = configuredPrimary.label,
                        provider = configuredPrimary.provider,
                        targetPoolId = selectedFirst.id,
                        targetProvider = selectedFirst.provider,
                        category = resolvedCategory,
                        visibility = resolvedVisibility,
                        fileSizeBytes = payload.size.toLong(),
                        message = "Primary pool reached ${configuredPrimary.normalizedAlertThresholdPercent()}% threshold; routing image to ${selectedFirst.label}"
                    )
                )
            }

            var lastErr: Exception? = null
            for ((idx, pool) in candidates.withIndex()) {
                try {
                    var uploadedFileId = ""
                    val uploadedUrl = when (pool.provider) {
                        "vyora_backup" -> {
                            val spec = resolveVyoraConnectionSpec(pool)
                            val res = vyoraStorageClient.upload(
                                endpointUrl = spec.endpointUrl,
                                source = VyoraStorageClient.ByteArraySource(payload),
                                filename = "img_${System.currentTimeMillis()}.$ext",
                                mimeType = mime,
                                category = resolvedCategory,
                                visibility = resolvedVisibility,
                                ownerId = ownerUid,
                                connectionSpec = spec
                            )
                            uploadedFileId = res.fileId
                            res.cdnUrl
                        }
                        "cloudinary" -> uploadBytesToCloudinary(
                            bytes = payload,
                            cloudName = pool.cloudName,
                            uploadPreset = pool.uploadPreset,
                            resourceType = "image",
                            folder = "vyora/$cleanFolder/$ownerUid",
                            fileName = "img_${System.currentTimeMillis()}.$ext",
                            contentType = mime
                        ).secureUrl
                        "supabase" -> uploadBytesToSupabase(
                            bytes = payload,
                            endpointUrl = pool.endpointUrl,
                            anonKey = pool.anonKey,
                            bucketName = pool.bucketName,
                            objectPath = "$cleanFolder/$ownerUid/img_${System.currentTimeMillis()}.$ext",
                            contentType = mime
                        )
                        else -> {
                            val baseUrl = pool.endpointUrl
                            val idToken = requireFirebaseIdToken()
                            val ticket = requestSignedUpload(
                                baseUrl = baseUrl,
                                idToken = idToken,
                                folder = cleanFolder,
                                extension = ext,
                                contentType = mime,
                                fileSizeBytes = payload.size.toLong()
                            )
                            putBytesToPresignedUrl(payload, ticket.uploadUrl, ticket.contentType)
                            confirmUpload(baseUrl, idToken, ticket.objectKey, payload.size.toLong())
                            ticket.cdnUrl
                        }
                    }
                    poolTelemetryCallback?.invoke(pool.id, payload.size.toLong(), false)
                    handleSuccessfulPoolOutcome(
                        pool = pool,
                        configuredPrimary = configuredPrimary,
                        category = resolvedCategory,
                        visibility = resolvedVisibility,
                        fileId = uploadedFileId,
                        mediaUrl = uploadedUrl,
                        sizeBytes = payload.size.toLong()
                    )
                    return@runCatching uploadedUrl
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastErr = e
                    val httpCode = (e as? StorageHttpException)?.httpCode ?: 0
                    val isQuota = isQuotaOrCapacityError(httpCode.takeIf { it > 0 }, e.localizedMessage)
                    if (isQuota) poolTelemetryCallback?.invoke(pool.id, 0L, true)
                    if (autoFailoverEnabled && idx < candidates.lastIndex) {
                        val nextPool = candidates[idx + 1]
                        lastFailoverActive = true
                        emitFailoverLog(pool, nextPool, resolvedCategory, resolvedVisibility, payload.size.toLong(), httpCode, e.localizedMessage ?: "Pool upload error")
                    } else {
                        emitFailureLog(pool, resolvedCategory, resolvedVisibility, payload.size.toLong(), httpCode, e.localizedMessage ?: "Image upload failed")
                        break
                    }
                }
            }
            throw (lastErr ?: IllegalStateException("Image upload failed"))
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.e(TAG, "Image upload failed in $folder", err)
        }
    }

    suspend fun uploadMediaFile(
        userId: String,
        folder: String,
        uri: Uri,
        extension: String,
        categoryHint: String = "",
        visibility: String = "public"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ownerUid = resolveOwnerUid(userId)
            val cleanFolder = folder.trim().trim('/')
            require(cleanFolder.isNotEmpty()) { "Invalid upload folder" }

            val bytes = readUriBytes(appContext, uri)
                ?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("Unable to read media file")
            val cleanExt = extension.lowercase().trimStart('.')
            val mimeType = when (cleanExt) {
                "mp4" -> "video/mp4"
                "mov" -> "video/quicktime"
                "webm" -> "video/webm"
                "m4a" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "aac" -> "audio/aac"
                "ogg" -> "audio/ogg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val inferredCategory = categoryHint.ifBlank {
                when {
                    cleanExt in setOf("mp4", "mov", "webm") -> "video"
                    cleanExt in setOf("m4a", "mp3", "aac", "ogg") -> "audio"
                    else -> cleanFolder
                }
            }.let { VyoraStorageClient.normalizeCategory(it) }
            val resolvedVisibility = VyoraStorageClient.normalizeVisibility(visibility)

            val configuredPrimary = dynamicStoragePools
                .filter { it.isConfigured() && it.status != "disabled" }
                .minByOrNull { it.priority }
            val candidates = resolveCandidatePools(bytes.size.toLong())
            if (candidates.isEmpty()) throw IllegalStateException(appContext.getString(R.string.r2_worker_not_configured))

            val selectedFirst = candidates.first()
            if (configuredPrimary != null && selectedFirst.id != configuredPrimary.id && configuredPrimary.isThresholdReached(bytes.size.toLong())) {
                lastFailoverActive = true
                emitLog(
                    StorageOperationEvent(
                        eventType = "threshold_alert",
                        severity = "warning",
                        poolId = configuredPrimary.id,
                        poolLabel = configuredPrimary.label,
                        provider = configuredPrimary.provider,
                        targetPoolId = selectedFirst.id,
                        targetProvider = selectedFirst.provider,
                        category = inferredCategory,
                        visibility = resolvedVisibility,
                        fileSizeBytes = bytes.size.toLong(),
                        message = "Primary pool reached ${configuredPrimary.normalizedAlertThresholdPercent()}% threshold; routing media to ${selectedFirst.label}"
                    )
                )
            }

            var lastErr: Exception? = null
            for ((idx, pool) in candidates.withIndex()) {
                try {
                    var uploadedFileId = ""
                    val uploadedUrl = when (pool.provider) {
                        "vyora_backup" -> {
                            val spec = resolveVyoraConnectionSpec(pool)
                            val res = vyoraStorageClient.upload(
                                endpointUrl = spec.endpointUrl,
                                source = VyoraStorageClient.ByteArraySource(bytes),
                                filename = "media_${System.currentTimeMillis()}.$cleanExt",
                                mimeType = mimeType,
                                category = inferredCategory,
                                visibility = resolvedVisibility,
                                ownerId = ownerUid,
                                connectionSpec = spec
                            )
                            uploadedFileId = res.fileId
                            res.cdnUrl
                        }
                        "cloudinary" -> {
                            val resourceType = if (cleanExt in setOf("mp4", "mov", "webm", "m4a", "mp3", "aac", "ogg")) {
                                "video"
                            } else {
                                "image"
                            }
                            uploadBytesToCloudinary(
                                bytes = bytes,
                                cloudName = pool.cloudName,
                                uploadPreset = pool.uploadPreset,
                                resourceType = resourceType,
                                folder = "vyora/$cleanFolder/$ownerUid",
                                fileName = "media_${System.currentTimeMillis()}.$cleanExt",
                                contentType = mimeType
                            ).secureUrl
                        }
                        "supabase" -> uploadBytesToSupabase(
                            bytes = bytes,
                            endpointUrl = pool.endpointUrl,
                            anonKey = pool.anonKey,
                            bucketName = pool.bucketName,
                            objectPath = "$cleanFolder/$ownerUid/media_${System.currentTimeMillis()}.$cleanExt",
                            contentType = mimeType
                        )
                        else -> {
                            val baseUrl = pool.endpointUrl
                            val idToken = requireFirebaseIdToken()
                            val ticket = requestSignedUpload(
                                baseUrl = baseUrl,
                                idToken = idToken,
                                folder = cleanFolder,
                                extension = cleanExt,
                                contentType = mimeType,
                                fileSizeBytes = bytes.size.toLong()
                            )
                            putBytesToPresignedUrl(bytes, ticket.uploadUrl, ticket.contentType)
                            confirmUpload(baseUrl, idToken, ticket.objectKey, bytes.size.toLong())
                            ticket.cdnUrl
                        }
                    }
                    poolTelemetryCallback?.invoke(pool.id, bytes.size.toLong(), false)
                    handleSuccessfulPoolOutcome(
                        pool = pool,
                        configuredPrimary = configuredPrimary,
                        category = inferredCategory,
                        visibility = resolvedVisibility,
                        fileId = uploadedFileId,
                        mediaUrl = uploadedUrl,
                        sizeBytes = bytes.size.toLong()
                    )
                    return@runCatching uploadedUrl
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastErr = e
                    val httpCode = (e as? StorageHttpException)?.httpCode ?: 0
                    val isQuota = isQuotaOrCapacityError(httpCode.takeIf { it > 0 }, e.localizedMessage)
                    if (isQuota) poolTelemetryCallback?.invoke(pool.id, 0L, true)
                    if (autoFailoverEnabled && idx < candidates.lastIndex) {
                        val nextPool = candidates[idx + 1]
                        lastFailoverActive = true
                        emitFailoverLog(pool, nextPool, inferredCategory, resolvedVisibility, bytes.size.toLong(), httpCode, e.localizedMessage ?: "Pool upload error")
                    } else {
                        emitFailureLog(pool, inferredCategory, resolvedVisibility, bytes.size.toLong(), httpCode, e.localizedMessage ?: "Media upload failed")
                        break
                    }
                }
            }
            throw (lastErr ?: IllegalStateException("Media upload failed"))
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.e(TAG, "Media upload failed in $folder", err)
        }
    }

    suspend fun fetchR2UsageSummary(): Result<R2QuotaSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = resolveSignerBaseUrl()
            val idToken = requireFirebaseIdToken()
            val req = Request.Builder()
                .url("$baseUrl/v1/usage")
                .addHeader("Authorization", "Bearer $idToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseWorkerErrorMessage(resp.code, raw))
                }
                parseQuotaSummaryResponse(raw)
            }
        }
    }

    suspend fun fetchBackupPoolHealth(pool: CloudStoragePool): com.example.data.model.BackupStorageHealthSnapshot {
        val spec = resolveVyoraConnectionSpec(pool)
        return vyoraStorageClient.fetchHealth(spec.endpointUrl, pool.id, connectionSpec = spec)
    }

    suspend fun listBackupPoolFiles(
        pool: CloudStoragePool
    ): Result<Pair<List<com.example.data.model.BackupRemoteFileItem>, com.example.data.model.BackupStorageHealthSnapshot>> {
        val spec = resolveVyoraConnectionSpec(pool)
        return vyoraStorageClient.listFiles(spec.endpointUrl, pool.id, connectionSpec = spec)
    }

    suspend fun deleteBackupPoolFile(pool: CloudStoragePool, fileId: String): CloudDeleteResult {
        val spec = resolveVyoraConnectionSpec(pool)
        return vyoraStorageClient.deleteFile(spec.endpointUrl, fileId, connectionSpec = spec)
    }

    suspend fun verifyBackupCdnRange(cdnUrl: String): Result<Int> =
        vyoraStorageClient.verifyCdnRangePlayback(cdnUrl)

    suspend fun syncBackupPoolCredentialsToWorker(
        workerBaseUrl: String,
        poolId: String,
        serviceUrl: String,
        securityKey: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeSignerBaseUrl(workerBaseUrl)
            if (baseUrl.isEmpty() || poolId.isBlank()) return@runCatching false
            val idToken = requireFirebaseIdToken()
            val payload = JSONObject().apply {
                put("poolId", poolId.trim())
                if (serviceUrl.isNotBlank()) put("serviceUrl", serviceUrl.trim())
                if (securityKey.isNotBlank()) put("apiKey", securityKey.trim())
            }
            val req = Request.Builder()
                .url("$baseUrl/v1/admin/backup-pools")
                .addHeader("Authorization", "Bearer $idToken")
                .addHeader("Accept", "application/json")
                .addHeader("X-Requested-With", "XMLHttpRequest")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val ct = resp.header("Content-Type")
                if (VyoraStorageClient.isHtmlResponse(ct, raw)) {
                    throw StorageHttpException(
                        resp.code,
                        raw,
                        VyoraStorageClient.diagnoseResponseError(
                            resp.code,
                            ct,
                            raw,
                            resp.priorResponse != null,
                            resp.request.url.toString(),
                            "sync backup pool"
                        )
                    )
                }
                if (resp.isSuccessful) {
                    val parsed = runCatching { JSONObject(raw) }.getOrNull()
                        ?: throw StorageHttpException(resp.code, raw, "Invalid JSON response from Worker (/v1/admin/backup-pools)")
                    if (parsed.has("ok") && !parsed.optBoolean("ok", true)) {
                        throw StorageHttpException(resp.code, raw, parseWorkerErrorMessage(resp.code, raw))
                    }
                    true
                } else if (resp.code == 404 || resp.code == 405 || resp.code == 501) {
                    // Older Worker deployment does not yet expose /v1/admin/backup-pools; use direct encrypted mode seamlessly
                    false
                } else {
                    throw StorageHttpException(resp.code, raw, parseWorkerErrorMessage(resp.code, raw))
                }
            }
        }
    }

    suspend fun deleteBackupPoolCredentialsFromWorker(
        workerBaseUrl: String,
        poolId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeSignerBaseUrl(workerBaseUrl)
            if (baseUrl.isEmpty() || poolId.isBlank()) return@runCatching
            val idToken = requireFirebaseIdToken()
            val req = Request.Builder()
                .url("$baseUrl/v1/admin/backup-pools/${java.net.URLEncoder.encode(poolId.trim(), "UTF-8")}")
                .addHeader("Authorization", "Bearer $idToken")
                .delete()
                .build()
            httpClient.newCall(req).execute().use { _ -> }
            Unit
        }
    }

    private fun emitLog(event: StorageOperationEvent) {
        runCatching { operationLogCallback?.invoke(event) }
    }

    private fun handleSuccessfulPoolOutcome(
        pool: CloudStoragePool,
        configuredPrimary: CloudStoragePool?,
        category: String,
        visibility: String,
        fileId: String,
        mediaUrl: String,
        sizeBytes: Long
    ) {
        if (configuredPrimary != null && pool.id == configuredPrimary.id && lastFailoverActive) {
            lastFailoverActive = false
            emitLog(
                StorageOperationEvent(
                    eventType = "primary_restored",
                    severity = "info",
                    poolId = pool.id,
                    poolLabel = pool.label,
                    provider = pool.provider,
                    category = category,
                    visibility = visibility,
                    fileSizeBytes = sizeBytes,
                    message = "Primary storage pool ${pool.label} is healthy and under threshold; auto-restored uploads"
                )
            )
        }
        emitLog(
            StorageOperationEvent(
                eventType = "upload_success",
                severity = "info",
                poolId = pool.id,
                poolLabel = pool.label,
                provider = pool.provider,
                category = category,
                visibility = visibility,
                fileId = fileId,
                objectKey = fileId,
                mediaUrl = mediaUrl,
                fileSizeBytes = sizeBytes,
                message = "Upload completed on ${pool.label} (${pool.provider})"
            )
        )
    }

    private fun emitFailoverLog(
        failedPool: CloudStoragePool,
        nextPool: CloudStoragePool,
        category: String,
        visibility: String,
        sizeBytes: Long,
        httpCode: Int,
        reason: String
    ) {
        emitLog(
            StorageOperationEvent(
                eventType = "failover_switch",
                severity = "warning",
                poolId = failedPool.id,
                poolLabel = failedPool.label,
                provider = failedPool.provider,
                targetPoolId = nextPool.id,
                targetProvider = nextPool.provider,
                category = category,
                visibility = visibility,
                fileSizeBytes = sizeBytes,
                httpCode = httpCode,
                message = "Failed over from ${failedPool.label} to ${nextPool.label}: ${reason.take(180)}"
            )
        )
    }

    private fun emitFailureLog(
        pool: CloudStoragePool,
        category: String,
        visibility: String,
        sizeBytes: Long,
        httpCode: Int,
        reason: String
    ) {
        emitLog(
            StorageOperationEvent(
                eventType = "upload_failed",
                severity = "error",
                poolId = pool.id,
                poolLabel = pool.label,
                provider = pool.provider,
                category = category,
                visibility = visibility,
                fileSizeBytes = sizeBytes,
                httpCode = httpCode,
                message = reason.take(300)
            )
        )
    }

    suspend fun syncWorkerApkDownloadUrl(workerBaseUrl: String, apkUrl: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeSignerBaseUrl(workerBaseUrl)
            if (baseUrl.isEmpty()) return@runCatching
            val idToken = requireFirebaseIdToken()
            val payload = JSONObject().apply {
                put("apkDownloadUrl", apkUrl.trim())
            }
            val req = Request.Builder()
                .url("$baseUrl/v1/admin/apk-url")
                .addHeader("Authorization", "Bearer $idToken")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    throw IllegalStateException(parseWorkerErrorMessage(resp.code, raw))
                }
            }
            Unit
        }
    }

    suspend fun verifyRemoteUrlExists(url: String): Boolean = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://") &&
            !cleanUrl.startsWith("http://127.0.0.1") &&
            !cleanUrl.startsWith("http://localhost")
        ) return@withContext false
        runCatching {
            val headReq = Request.Builder().url(cleanUrl).head().build()
            httpClient.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) return@runCatching true
                if (resp.code == 405 || resp.code == 501) {
                    val rangeReq = Request.Builder()
                        .url(cleanUrl)
                        .addHeader("Range", "bytes=0-0")
                        .get()
                        .build()
                    httpClient.newCall(rangeReq).execute().use { rangeResp ->
                        rangeResp.isSuccessful || rangeResp.code == 206
                    }
                } else {
                    false
                }
            }
        }.getOrDefault(false)
    }

    /**
     * Executes physical remote deletion against the backing storage provider
     * (Cloudinary signed destroy API / delete_by_token, Worker S3, or Supabase).
     * Never returns synthetic success when deletion could not be verified.
     */
    suspend fun deleteCloudObject(
        url: String,
        objectKey: String = "",
        providerHint: String = "",
        poolId: String = "",
        deleteToken: String = ""
    ): CloudDeleteResult = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        val cleanKey = objectKey.trim()
        val inferredPoolId = poolId.ifBlank { VyoraStorageClient.extractPoolIdFromCdnUrl(cleanUrl) }
        val matchedPool = dynamicStoragePools.firstOrNull { inferredPoolId.isNotBlank() && it.id == inferredPoolId }
            ?: dynamicStoragePools.firstOrNull { pool ->
                pool.endpointUrl.isNotBlank() && cleanUrl.startsWith(pool.endpointUrl.trimEnd('/'))
            }
            ?: dynamicStoragePools.firstOrNull { pool ->
                pool.provider == "vyora_backup" &&
                    pool.hasCustomEncryptedCredentials() &&
                    cleanUrl.contains("/cdn/") &&
                    resolveVyoraConnectionSpec(pool).directServiceUrl.let { direct ->
                        direct.isNotBlank() && cleanUrl.startsWith(direct.trimEnd('/'))
                    }
            }
            ?: dynamicStoragePools.firstOrNull { pool ->
                pool.provider == "cloudinary" &&
                    pool.cloudName.isNotBlank() &&
                    cleanUrl.contains("/${pool.cloudName}/")
            }

        val resolvedProvider = when {
            cleanUrl.contains("res.cloudinary.com") -> "cloudinary"
            cleanUrl.contains("/storage/v1/object/") -> "supabase"
            cleanUrl.contains("/v1/backup-storage/cdn/") -> "vyora_backup"
            matchedPool != null -> matchedPool.provider
            providerHint.isNotBlank() -> providerHint.trim().lowercase()
            else -> "worker_s3"
        }

        when (resolvedProvider) {
            "vyora_backup" -> {
                val targetPool = matchedPool
                    ?: dynamicStoragePools.firstOrNull { it.provider == "vyora_backup" && it.isConfigured() }
                val fileId = objectKey.trim().ifBlank {
                    VyoraStorageClient.extractFileIdAndNameFromUrl(cleanUrl)?.first.orEmpty()
                }
                if (targetPool == null || fileId.isBlank()) {
                    CloudDeleteResult(deleted = false, errorMessage = "Missing backup storage endpoint or fileId")
                } else {
                    val spec = resolveVyoraConnectionSpec(targetPool)
                    vyoraStorageClient.deleteFile(spec.endpointUrl, fileId, connectionSpec = spec)
                }
            }
            "supabase" -> {
                val baseEndpoint = matchedPool?.endpointUrl?.trimEnd('/').orEmpty().ifBlank {
                    extractSupabaseBaseEndpoint(cleanUrl)
                }
                val anonKey = matchedPool?.anonKey.orEmpty()
                val extracted = extractSupabaseBucketAndPath(
                    url = cleanUrl,
                    fallbackBucket = matchedPool?.bucketName.orEmpty(),
                    fallbackPath = objectKey
                )
                if (baseEndpoint.startsWith("https://") && anonKey.isNotBlank() && extracted != null) {
                    val (bucket, path) = extracted
                    val delUrl = "$baseEndpoint/storage/v1/object/$bucket/${path.trimStart('/')}"
                    val req = Request.Builder()
                        .url(delUrl)
                        .addHeader("apikey", anonKey)
                        .addHeader("Authorization", "Bearer $anonKey")
                        .delete()
                        .build()
                    runCatching {
                        httpClient.newCall(req).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (resp.isSuccessful) {
                                CloudDeleteResult(deleted = true, httpCode = resp.code)
                            } else if (resp.code == 404 || resp.code == 410 || raw.contains("not_found", ignoreCase = true)) {
                                CloudDeleteResult(deleted = true, alreadyGone = true, httpCode = resp.code)
                            } else {
                                CloudDeleteResult(
                                    deleted = false,
                                    httpCode = resp.code,
                                    errorMessage = parseSupabaseErrorMessage(resp.code, raw)
                                )
                            }
                        }
                    }.getOrElse { err ->
                        CloudDeleteResult(deleted = false, errorMessage = err.localizedMessage ?: "Supabase delete failed")
                    }
                } else {
                    CloudDeleteResult(deleted = false, errorMessage = "Missing Supabase pool credentials for object deletion")
                }
            }

            "worker_s3" -> {
                val baseEndpoint = matchedPool?.endpointUrl?.trimEnd('/').orEmpty().ifBlank {
                    runCatching { resolveSignerBaseUrl() }.getOrDefault("")
                }
                val resolvedKey = objectKey.trim().ifBlank { extractObjectKeyFromUrl(cleanUrl) }
                if (!baseEndpoint.startsWith("https://") || resolvedKey.isBlank()) {
                    return@withContext CloudDeleteResult(
                        deleted = false,
                        errorMessage = "Worker S3 endpoint or objectKey unavailable"
                    )
                }
                val tokenResult = runCatching { requireFirebaseIdToken() }
                val idToken = tokenResult.getOrNull()
                    ?: return@withContext CloudDeleteResult(
                        deleted = false,
                        errorMessage = "Authentication required to delete S3 object"
                    )
                val payload = JSONObject().apply {
                    put("objectKey", resolvedKey)
                    if (cleanUrl.isNotBlank()) put("mediaUrl", cleanUrl)
                }
                val postReq = Request.Builder()
                    .url("$baseEndpoint/v1/objects/delete")
                    .addHeader("Authorization", "Bearer $idToken")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                runCatching {
                    httpClient.newCall(postReq).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) {
                            CloudDeleteResult(deleted = true, httpCode = resp.code)
                        } else if (resp.code == 404 || resp.code == 410) {
                            // Try legacy query endpoint if /v1/objects/delete isn't mapped, else verify HEAD
                            val delReq = Request.Builder()
                                .url("$baseEndpoint/v1/objects?objectKey=${java.net.URLEncoder.encode(resolvedKey, "UTF-8")}")
                                .addHeader("Authorization", "Bearer $idToken")
                                .delete()
                                .build()
                            httpClient.newCall(delReq).execute().use { delResp ->
                                if (delResp.isSuccessful) {
                                    CloudDeleteResult(deleted = true, httpCode = delResp.code)
                                } else if ((delResp.code == 404 || delResp.code == 410) && !verifyRemoteUrlExists(cleanUrl)) {
                                    CloudDeleteResult(deleted = true, alreadyGone = true, httpCode = delResp.code)
                                } else {
                                    CloudDeleteResult(
                                        deleted = false,
                                        httpCode = delResp.code,
                                        errorMessage = parseWorkerErrorMessage(delResp.code, delResp.body?.string().orEmpty())
                                    )
                                }
                            }
                        } else {
                            CloudDeleteResult(
                                deleted = false,
                                httpCode = resp.code,
                                errorMessage = parseWorkerErrorMessage(resp.code, raw)
                            )
                        }
                    }
                }.getOrElse { err ->
                    CloudDeleteResult(deleted = false, errorMessage = err.localizedMessage ?: "Worker delete failed")
                }
            }

            else -> {
                destroyCloudinaryObject(
                    cleanUrl = cleanUrl,
                    objectKey = cleanKey,
                    matchedPool = matchedPool,
                    deleteTokenHint = deleteToken.trim()
                )
            }
        }
    }

    private fun resolveCloudinaryCredentials(): Pair<String, String> {
        val rawKey = (cloudinaryApiKeyOverride ?: BuildConfig.CLOUDINARY_API_KEY).trim()
        val rawSecret = (cloudinaryApiSecretOverride ?: BuildConfig.CLOUDINARY_API_SECRET).trim()
        val validKey = rawKey.takeIf { it.isNotBlank() && !it.startsWith("YOUR_", ignoreCase = true) }.orEmpty()
        val validSecret = rawSecret.takeIf { it.isNotBlank() && !it.startsWith("YOUR_", ignoreCase = true) }.orEmpty()
        return validKey to validSecret
    }

    private fun resolveCloudinaryAssetRef(
        cleanUrl: String,
        objectKey: String,
        matchedPool: CloudStoragePool?
    ): CloudinaryAssetRef? {
        val parsedFromUrl = if (cleanUrl.startsWith("https://")) parseCloudinaryUrl(cleanUrl) else null
        val cached = recentCloudinaryRefs[cleanUrl] ?: parsedFromUrl?.let { recentCloudinaryRefs[it.publicId] }
        if (parsedFromUrl != null) {
            val resolvedPublicId = if (objectKey.isNotBlank() && !parsedFromUrl.isDerivedTransformation) {
                objectKey
            } else {
                parsedFromUrl.publicId
            }
            return parsedFromUrl.copy(publicId = resolvedPublicId)
        }
        if (cached != null) {
            return if (objectKey.isNotBlank()) cached.copy(publicId = objectKey) else cached
        }
        val fallbackCloud = matchedPool?.cloudName?.trim().orEmpty()
            .ifBlank { resolveFallbackCloudConfig().first }
        if (fallbackCloud.isNotBlank() && objectKey.isNotBlank()) {
            val guessedType = inferCloudinaryResourceType(cleanUrl, objectKey)
            return CloudinaryAssetRef(
                cloudName = fallbackCloud,
                resourceType = guessedType,
                publicId = objectKey
            )
        }
        return null
    }

    private suspend fun destroyCloudinaryObject(
        cleanUrl: String,
        objectKey: String,
        matchedPool: CloudStoragePool?,
        deleteTokenHint: String
    ): CloudDeleteResult {
        val ref = resolveCloudinaryAssetRef(cleanUrl, objectKey, matchedPool)
        val effectiveCloud = ref?.cloudName
            ?: matchedPool?.cloudName?.trim().orEmpty()
            .ifBlank { resolveFallbackCloudConfig().first }
        val effectiveToken = deleteTokenHint
            .ifBlank { recentCloudinaryDeleteTokens[cleanUrl].orEmpty() }
            .ifBlank { ref?.publicId?.let { recentCloudinaryDeleteTokens[it].orEmpty() }.orEmpty() }

        val (apiKey, apiSecret) = resolveCloudinaryCredentials()

        if (ref != null && apiKey.isNotBlank() && apiSecret.isNotBlank()) {
            val primaryAttempt = executeCloudinarySignedDestroy(
                cloudName = ref.cloudName,
                resourceType = ref.resourceType,
                publicId = ref.publicId,
                apiKey = apiKey,
                apiSecret = apiSecret
            )
            if (primaryAttempt.deleted) {
                recentCloudinaryDeleteTokens.remove(cleanUrl)
                recentCloudinaryDeleteTokens.remove(ref.publicId)
                return primaryAttempt
            }
            // If URL wasn't explicit about resourceType and primary returned not found or 404, try alternate resource types
            if (cleanUrl.isBlank() && primaryAttempt.httpCode in setOf(200, 404)) {
                val altTypes = listOf("video", "image", "raw").filter { it != ref.resourceType }
                for (alt in altTypes) {
                    val altRes = executeCloudinarySignedDestroy(
                        cloudName = ref.cloudName,
                        resourceType = alt,
                        publicId = ref.publicId,
                        apiKey = apiKey,
                        apiSecret = apiSecret
                    )
                    if (altRes.deleted) {
                        recentCloudinaryDeleteTokens.remove(ref.publicId)
                        return altRes
                    }
                }
            }
            // Fallback to delete_by_token if signed attempt had an unexpected error and a token is present
            if (effectiveToken.isNotBlank() && effectiveCloud.isNotBlank()) {
                val tokenRes = executeCloudinaryDeleteByToken(effectiveCloud, effectiveToken)
                if (tokenRes.deleted) {
                    recentCloudinaryDeleteTokens.remove(cleanUrl)
                    recentCloudinaryDeleteTokens.remove(ref.publicId)
                    return tokenRes
                }
            }
            return primaryAttempt
        }

        if (effectiveToken.isNotBlank() && effectiveCloud.isNotBlank()) {
            val tokenAttempt = executeCloudinaryDeleteByToken(effectiveCloud, effectiveToken)
            if (tokenAttempt.deleted) {
                recentCloudinaryDeleteTokens.remove(cleanUrl)
                ref?.publicId?.let { recentCloudinaryDeleteTokens.remove(it) }
                return tokenAttempt
            }
        }

        val stillExists = if (cleanUrl.startsWith("https://")) verifyRemoteUrlExists(cleanUrl) else false
        return if (!stillExists) {
            CloudDeleteResult(deleted = true, alreadyGone = true, httpCode = 404)
        } else {
            val idLabel = ref?.publicId ?: objectKey.ifBlank { cleanUrl.takeLast(32) }
            CloudDeleteResult(
                deleted = false,
                errorMessage = "Cloudinary API Key / Secret not configured for permanent destroy ($idLabel)"
            )
        }
    }

    private fun executeCloudinarySignedDestroy(
        cloudName: String,
        resourceType: String,
        publicId: String,
        apiKey: String,
        apiSecret: String
    ): CloudDeleteResult {
        val timestampSec = System.currentTimeMillis() / 1000L
        val signature = computeCloudinaryDestroySignature(
            publicId = publicId,
            timestampSec = timestampSec,
            apiSecret = apiSecret,
            invalidate = true
        )
        val body = FormBody.Builder()
            .add("public_id", publicId)
            .add("timestamp", timestampSec.toString())
            .add("invalidate", "true")
            .add("api_key", apiKey)
            .add("signature", signature)
            .build()
        val req = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/$cloudName/$resourceType/destroy")
            .post(body)
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val resultFlag = runCatching { JSONObject(raw).optString("result", "") }.getOrDefault("")
                if (resp.isSuccessful) {
                    when (resultFlag.lowercase()) {
                        "ok" -> CloudDeleteResult(deleted = true, httpCode = resp.code)
                        "not found" -> CloudDeleteResult(deleted = true, alreadyGone = true, httpCode = resp.code)
                        else -> CloudDeleteResult(
                            deleted = false,
                            httpCode = resp.code,
                            errorMessage = parseCloudinaryErrorMessage(resp.code, raw)
                        )
                    }
                } else {
                    CloudDeleteResult(
                        deleted = false,
                        httpCode = resp.code,
                        errorMessage = parseCloudinaryErrorMessage(resp.code, raw)
                    )
                }
            }
        }.getOrElse { err ->
            CloudDeleteResult(deleted = false, errorMessage = err.localizedMessage ?: "Cloudinary destroy error")
        }
    }

    private fun executeCloudinaryDeleteByToken(
        cloudName: String,
        deleteToken: String
    ): CloudDeleteResult {
        val body = FormBody.Builder()
            .add("token", deleteToken)
            .build()
        val req = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/$cloudName/delete_by_token")
            .post(body)
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val resultFlag = runCatching { JSONObject(raw).optString("result", "") }.getOrDefault("")
                if (resp.isSuccessful && (resultFlag.equals("ok", ignoreCase = true) || resultFlag.equals("deleted", ignoreCase = true) || resultFlag.isBlank())) {
                    CloudDeleteResult(deleted = true, httpCode = resp.code)
                } else {
                    CloudDeleteResult(
                        deleted = false,
                        httpCode = resp.code,
                        errorMessage = parseCloudinaryErrorMessage(resp.code, raw)
                    )
                }
            }
        }.getOrElse { err ->
            CloudDeleteResult(deleted = false, errorMessage = err.localizedMessage ?: "Cloudinary delete_by_token error")
        }
    }

    private fun cacheCloudinaryUploadResult(res: CloudinaryUploadResult, cloudName: String) {
        val resType = res.resourceType.ifBlank { inferCloudinaryResourceType(res.secureUrl, res.publicId) }
        val ref = CloudinaryAssetRef(
            cloudName = cloudName,
            resourceType = resType,
            publicId = res.publicId
        )
        recentCloudinaryRefs[res.secureUrl] = ref
        recentCloudinaryRefs[res.publicId] = ref
        if (res.deleteToken.isNotBlank()) {
            recentCloudinaryDeleteTokens[res.secureUrl] = res.deleteToken
            recentCloudinaryDeleteTokens[res.publicId] = res.deleteToken
        }
    }

    private fun uploadUriToCloudinary(
        context: Context,
        uri: Uri,
        cloudName: String,
        uploadPreset: String,
        resourceType: String,
        folder: String,
        fileName: String,
        contentType: String,
        totalBytes: Long,
        onProgress: (Long, Long) -> Unit
    ): CloudinaryUploadResult {
        val streamBody = object : RequestBody() {
            override fun contentType() = contentType.toMediaTypeOrNull()
            override fun contentLength(): Long = totalBytes
            override fun writeTo(sink: BufferedSink) {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("تعذر فتح ملف الفيديو للرفع")
                input.use { stream ->
                    val buffer = ByteArray(32 * 1024)
                    var written = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        sink.write(buffer, 0, read)
                        written += read
                        onProgress(written, totalBytes)
                    }
                }
            }
        }

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("upload_preset", uploadPreset)
            .addFormDataPart("folder", folder)
            .addFormDataPart("file", fileName, streamBody)
            .build()

        val req = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/$cloudName/$resourceType/upload")
            .post(multipart)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw StorageHttpException(resp.code, raw, parseCloudinaryErrorMessage(resp.code, raw))
            }
            return parseCloudinaryUploadResponse(raw, cloudName).also {
                cacheCloudinaryUploadResult(it, cloudName)
            }
        }
    }

    private fun uploadBytesToCloudinary(
        bytes: ByteArray,
        cloudName: String,
        uploadPreset: String,
        resourceType: String,
        folder: String,
        fileName: String,
        contentType: String
    ): CloudinaryUploadResult {
        val body = bytes.toRequestBody(contentType.toMediaTypeOrNull())
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("upload_preset", uploadPreset)
            .addFormDataPart("folder", folder)
            .addFormDataPart("file", fileName, body)
            .build()

        val req = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/$cloudName/$resourceType/upload")
            .post(multipart)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw StorageHttpException(resp.code, raw, parseCloudinaryErrorMessage(resp.code, raw))
            }
            return parseCloudinaryUploadResponse(raw, cloudName).also {
                cacheCloudinaryUploadResult(it, cloudName)
            }
        }
    }

    private fun uploadUriToSupabase(
        context: Context,
        uri: Uri,
        endpointUrl: String,
        anonKey: String,
        bucketName: String,
        objectPath: String,
        contentType: String,
        totalBytes: Long,
        onProgress: (Long, Long) -> Unit
    ): String {
        val cleanBase = endpointUrl.trim().trimEnd('/')
        val cleanPath = objectPath.trimStart('/')
        val streamBody = object : RequestBody() {
            override fun contentType() = contentType.toMediaTypeOrNull()
            override fun contentLength(): Long = totalBytes
            override fun writeTo(sink: BufferedSink) {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("تعذر فتح ملف الفيديو للرفع")
                input.use { stream ->
                    val buffer = ByteArray(32 * 1024)
                    var written = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        sink.write(buffer, 0, read)
                        written += read
                        onProgress(written, totalBytes)
                    }
                }
            }
        }
        val req = Request.Builder()
            .url("$cleanBase/storage/v1/object/$bucketName/$cleanPath")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $anonKey")
            .addHeader("x-upsert", "true")
            .post(streamBody)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw StorageHttpException(resp.code, raw, parseSupabaseErrorMessage(resp.code, raw))
            }
        }
        return "$cleanBase/storage/v1/object/public/$bucketName/$cleanPath"
    }

    private fun uploadBytesToSupabase(
        bytes: ByteArray,
        endpointUrl: String,
        anonKey: String,
        bucketName: String,
        objectPath: String,
        contentType: String
    ): String {
        val cleanBase = endpointUrl.trim().trimEnd('/')
        val cleanPath = objectPath.trimStart('/')
        val body = bytes.toRequestBody(contentType.toMediaTypeOrNull())
        val req = Request.Builder()
            .url("$cleanBase/storage/v1/object/$bucketName/$cleanPath")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $anonKey")
            .addHeader("x-upsert", "true")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw StorageHttpException(resp.code, raw, parseSupabaseErrorMessage(resp.code, raw))
            }
        }
        return "$cleanBase/storage/v1/object/public/$bucketName/$cleanPath"
    }

    private suspend fun requireFirebaseIdToken(): String {
        val user = auth.currentUser ?: throw IllegalStateException("User must be signed in.")
        val result = user.getIdToken(false).await()
        return result.token?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Unable to acquire Firebase ID token.")
    }

    private fun requestSignedUpload(
        baseUrl: String,
        idToken: String,
        folder: String,
        extension: String,
        contentType: String,
        fileSizeBytes: Long
    ): R2SignedUploadTicket {
        val payload = JSONObject().apply {
            put("folder", folder)
            put("extension", extension)
            put("contentType", contentType)
            put("fileSizeBytes", fileSizeBytes)
        }
        val req = Request.Builder()
            .url("$baseUrl/v1/uploads/sign")
            .addHeader("Authorization", "Bearer $idToken")
            .addHeader("Accept", "application/json")
            .addHeader("X-Requested-With", "XMLHttpRequest")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val ct = resp.header("Content-Type")
            if (!resp.isSuccessful || VyoraStorageClient.isHtmlResponse(ct, raw)) {
                throw StorageHttpException(resp.code, raw, parseWorkerErrorMessage(resp.code, raw))
            }
            return parseSignedUploadResponse(raw, contentType)
        }
    }

    private fun putBytesToPresignedUrl(
        bytes: ByteArray,
        uploadUrl: String,
        contentType: String
    ) {
        val body = bytes.toRequestBody(contentType.toMediaTypeOrNull())
        val req = Request.Builder()
            .url(uploadUrl)
            .addHeader("Content-Type", contentType)
            .put(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw IllegalStateException("فشل رفع الملف لوحدة التخزين (${resp.code}): ${errBody.take(160)}")
            }
        }
    }

    private fun putUriStreamToPresignedUrl(
        context: Context,
        uri: Uri,
        uploadUrl: String,
        contentType: String,
        totalBytes: Long,
        onProgress: (Long, Long) -> Unit
    ) {
        val streamBody = object : RequestBody() {
            override fun contentType() = contentType.toMediaTypeOrNull()
            override fun contentLength(): Long = totalBytes
            override fun writeTo(sink: BufferedSink) {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("تعذر فتح ملف الفيديو للرفع")
                input.use { stream ->
                    val buffer = ByteArray(32 * 1024)
                    var written = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        sink.write(buffer, 0, read)
                        written += read
                        onProgress(written, totalBytes)
                    }
                }
            }
        }
        val req = Request.Builder()
            .url(uploadUrl)
            .addHeader("Content-Type", contentType)
            .put(streamBody)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw IllegalStateException("فشل رفع الفيديو لوحدة التخزين (${resp.code}): ${errBody.take(160)}")
            }
        }
    }

    private fun confirmUpload(
        baseUrl: String,
        idToken: String,
        objectKey: String,
        fileSizeBytes: Long
    ) {
        val payload = JSONObject().apply {
            put("objectKey", objectKey)
            put("fileSizeBytes", fileSizeBytes)
        }
        val req = Request.Builder()
            .url("$baseUrl/v1/uploads/confirm")
            .addHeader("Authorization", "Bearer $idToken")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val raw = resp.body?.string().orEmpty()
                Log.w(TAG, "Upload confirm warning (${resp.code}): $raw")
            }
        }
    }

    private fun friendlyMediaError(err: Exception): String {
        val raw = err.localizedMessage.orEmpty()
        return when {
            raw.contains("QUOTA_GUARDRAIL_REACHED") || raw.contains("429") ->
                "تم إيقاف الرفع مؤقتاً لحماية الباقة المجانية من تجاوز الحد المسموح"
            raw.contains("401") || raw.contains("UNAUTHORIZED") ->
                "يرجى تسجيل الدخول مجدداً لتجديد تصريح الرفع الآمن"
            raw.isNotBlank() -> raw
            else -> "تعذر رفع الفيديو، تحقق من إعدادات التخزين المجاني في لوحة المدير"
        }
    }

    private fun resolveOwnerUid(fallbackUserId: String): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: fallbackUserId.trim().takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in.")

    private fun readUriBytes(context: Context, uri: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (_: Exception) {
        null
    }

    private fun guessVideoExtension(mime: String): String = when {
        mime.contains("webm", ignoreCase = true) -> "webm"
        mime.contains("quicktime", ignoreCase = true) -> "mov"
        else -> "mp4"
    }

    private fun guessExtensionFromUri(context: Context, uri: Uri): String {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        return when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            else -> "jpg"
        }
    }

    private fun extractVideoFrameBytes(context: Context, videoUri: Uri): ByteArray? {
        return try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, videoUri)
            val bitmap = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            retriever.release()
            if (bitmap != null) {
                val targetHeight = (480 * bitmap.height / bitmap.width.coerceAtLeast(1)).coerceAtLeast(480)
                val scaled = Bitmap.createScaledBitmap(bitmap, 480, targetHeight, true)
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, baos)
                if (scaled !== bitmap) scaled.recycle()
                bitmap.recycle()
                baos.toByteArray()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val TAG = "StorageMediaRepo"
        private const val CLOUDINARY_MAX_VIDEO_BYTES = 100L * 1024L * 1024L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .build()

        fun normalizeSignerBaseUrl(rawUrl: String): String {
            var clean = rawUrl.trim().substringBefore('?').substringBefore('#').trimEnd('/')
            if (clean.isEmpty()) return ""
            require(clean.startsWith("https://")) {
                "Media storage Worker URL must use https://"
            }
            val lower = clean.lowercase()
            for (suffix in listOf("/v1/uploads/sign", "/v1/backup-storage/worker/upload", "/v1/backup-storage/health", "/v1/backup-storage", "/health")) {
                if (lower.endsWith(suffix)) {
                    clean = clean.dropLast(suffix.length).trimEnd('/')
                    break
                }
            }
            return clean
        }

        fun parseSignedUploadResponse(rawJson: String, fallbackMime: String): R2SignedUploadTicket {
            val json = JSONObject(rawJson)
            val uploadUrl = json.optString("uploadUrl", "")
            val cdnUrl = json.optString("cdnUrl", "")
            val objectKey = json.optString("objectKey", "")
            require(uploadUrl.startsWith("https://") && cdnUrl.startsWith("https://") && objectKey.isNotBlank()) {
                "Malformed S3 signed upload ticket"
            }
            val headersObj = json.optJSONObject("requiredHeaders")
            val contentType = headersObj?.optString("Content-Type", fallbackMime).orEmpty().ifBlank { fallbackMime }
            return R2SignedUploadTicket(
                uploadUrl = uploadUrl,
                cdnUrl = cdnUrl,
                objectKey = objectKey,
                expiresInSec = json.optInt("expiresInSec", 300),
                contentType = contentType
            )
        }

        fun parseCloudinaryUploadResponse(rawJson: String, cloudName: String): CloudinaryUploadResult {
            val json = JSONObject(rawJson)
            val secureUrl = json.optString("secure_url", "")
            val publicId = json.optString("public_id", "")
            val resourceType = json.optString("resource_type", "")
            val deleteToken = json.optString("delete_token", "")
            require(secureUrl.startsWith("https://") && publicId.isNotBlank()) {
                "Malformed Cloudinary upload response"
            }
            val derivedPosterUrl = if (resourceType == "video" && cloudName.isNotBlank()) {
                "https://res.cloudinary.com/$cloudName/video/upload/so_0/$publicId.jpg"
            } else {
                ""
            }
            return CloudinaryUploadResult(
                secureUrl = secureUrl,
                publicId = publicId,
                derivedPosterUrl = derivedPosterUrl,
                resourceType = resourceType,
                deleteToken = deleteToken
            )
        }

        fun computeCloudinaryDestroySignature(
            publicId: String,
            timestampSec: Long,
            apiSecret: String,
            invalidate: Boolean = true
        ): String {
            val params = sortedMapOf<String, String>(
                "public_id" to publicId,
                "timestamp" to timestampSec.toString()
            )
            if (invalidate) {
                params["invalidate"] = "true"
            }
            val toSign = params.entries.joinToString("&") { (k, v) -> "$k=$v" } + apiSecret
            val digest = MessageDigest.getInstance("SHA-1").digest(toSign.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        private val VERSION_SEGMENT_REGEX = Regex("^v\\d{1,}$")
        private val TRANSFORM_SEGMENT_REGEX = Regex("^(?:[a-z]{1,3}_[^/,]+)(?:,[a-z]{1,3}_[^/,]+)*$")

        fun inferCloudinaryResourceType(url: String, publicId: String = ""): String {
            val lowerUrl = url.lowercase()
            if (lowerUrl.contains("/video/upload/") || lowerUrl.contains("/video/authenticated/") || lowerUrl.contains("/video/private/")) {
                return "video"
            }
            if (lowerUrl.contains("/raw/upload/") || lowerUrl.contains("/raw/authenticated/") || lowerUrl.contains("/raw/private/")) {
                return "raw"
            }
            if (lowerUrl.contains("/image/upload/") || lowerUrl.contains("/image/authenticated/") || lowerUrl.contains("/image/private/")) {
                return "image"
            }
            val ext = (url.substringBefore('?').substringAfterLast('.', "")
                .ifBlank { publicId.substringAfterLast('.', "") })
                .lowercase()
            return when (ext) {
                "mp4", "mov", "webm", "m3u8", "mp3", "m4a", "aac", "ogg", "wav" -> "video"
                "pdf", "json", "txt", "zip" -> "raw"
                else -> "image"
            }
        }

        fun parseCloudinaryUrl(url: String): CloudinaryAssetRef? {
            val clean = url.trim().substringBefore('?').substringBefore('#')
            if (!clean.startsWith("https://")) return null
            val hostPrefix = "https://res.cloudinary.com/"
            if (!clean.startsWith(hostPrefix, ignoreCase = true)) return null
            val pathParts = clean.substring(hostPrefix.length).split('/').filter { it.isNotEmpty() }
            if (pathParts.size < 4) return null

            val cloudName = pathParts[0]
            val resourceType = pathParts[1].lowercase()
            val deliveryType = pathParts[2].lowercase()
            if (resourceType !in setOf("image", "video", "raw")) return null
            if (deliveryType !in setOf("upload", "authenticated", "private")) return null

            var tail = pathParts.drop(3)
            var hasTransformSegment = false

            // If a version segment v123456 exists, everything after it is guaranteed to be public_id(.ext)
            val versionIdx = tail.indexOfFirst { VERSION_SEGMENT_REGEX.matches(it) }
            if (versionIdx >= 0 && versionIdx < tail.lastIndex) {
                if (versionIdx > 0) hasTransformSegment = true
                tail = tail.drop(versionIdx + 1)
            } else {
                while (tail.size > 1 && (tail.first().contains(',') || TRANSFORM_SEGMENT_REGEX.matches(tail.first()))) {
                    hasTransformSegment = true
                    tail = tail.drop(1)
                }
                if (tail.size > 1 && VERSION_SEGMENT_REGEX.matches(tail.first())) {
                    tail = tail.drop(1)
                }
            }

            if (tail.isEmpty()) return null
            val joined = tail.joinToString("/")
            val lastSeg = tail.last()
            val dotIdx = lastSeg.lastIndexOf('.')
            val ext = if (dotIdx > 0) lastSeg.substring(dotIdx + 1).lowercase() else ""
            val publicId = if (resourceType != "raw" && dotIdx > 0) {
                joined.substring(0, joined.length - (lastSeg.length - dotIdx))
            } else {
                joined
            }
            if (publicId.isBlank()) return null

            val isDerivedThumb = hasTransformSegment &&
                resourceType == "video" &&
                ext in setOf("jpg", "jpeg", "png", "webp")

            return CloudinaryAssetRef(
                cloudName = cloudName,
                resourceType = resourceType,
                publicId = publicId,
                isDerivedTransformation = isDerivedThumb
            )
        }

        fun parseCloudinaryErrorMessage(httpCode: Int, rawBody: String): String {
            val root = runCatching { JSONObject(rawBody) }.getOrNull()
            val nestedMsg = root?.optJSONObject("error")?.optString("message", "").orEmpty()
            val flatMsg = root?.optString("message", "").orEmpty()
            val detail = nestedMsg.ifBlank { flatMsg }
            return if (detail.isNotBlank()) {
                "خطأ Cloudinary ($httpCode): $detail"
            } else {
                "تعذر الرفع إلى Cloudinary (رمز $httpCode). تأكد من صحة Cloud Name وأن Upload Preset مضبوط على Unsigned."
            }
        }

        fun parseQuotaSummaryResponse(rawJson: String): R2QuotaSummary {
            val root = JSONObject(rawJson)
            val u = root.optJSONObject("usage") ?: root
            return R2QuotaSummary(
                monthKey = u.optString("monthKey", ""),
                storageBytes = u.optLong("storageBytes", 0L),
                storageLimitBytes = u.optLong("storageLimitBytes", 9_500_000_000L),
                freeTierStorageBytes = u.optLong("freeTierStorageBytes", 10_000_000_000L),
                classAOps = u.optLong("classAOps", 0L),
                classALimit = u.optLong("classALimit", 950_000L),
                freeTierClassAOps = u.optLong("freeTierClassAOps", 1_000_000L),
                classBOps = u.optLong("classBOps", 0L),
                classBLimit = u.optLong("classBLimit", 9_500_000L),
                freeTierClassBOps = u.optLong("freeTierClassBOps", 10_000_000L),
                uploadsCount = u.optLong("uploadsCount", 0L),
                usagePercent = u.optDouble("usagePercent", 0.0),
                alertLevel = u.optString("alertLevel", "ok"),
                uploadsBlocked = u.optBoolean("uploadsBlocked", false)
            )
        }

        fun parseSupabaseErrorMessage(httpCode: Int, rawBody: String): String {
            val root = runCatching { JSONObject(rawBody) }.getOrNull()
            val msg = root?.optString("message", "").orEmpty()
                .ifBlank { root?.optString("error", "").orEmpty() }
            return if (msg.isNotBlank()) {
                "خطأ Supabase ($httpCode): $msg"
            } else {
                "تعذر الرفع إلى Supabase Storage (رمز $httpCode)."
            }
        }

        fun isQuotaOrCapacityError(httpCode: Int?, detail: String?): Boolean {
            if (httpCode != null && httpCode in setOf(402, 413, 429, 507)) return true
            val msg = detail.orEmpty().lowercase()
            return msg.contains("quota_guardrail_reached") ||
                msg.contains("quota") ||
                msg.contains("exceeded") ||
                msg.contains("storage limit") ||
                msg.contains("insufficient storage") ||
                msg.contains("payload too large") ||
                msg.contains("429") ||
                msg.contains("507")
        }

        fun orderCandidatePools(
            pools: List<CloudStoragePool>,
            incomingBytes: Long,
            autoFailover: Boolean,
            preferredBackendMode: String = "",
            fallbackCloudName: String = "",
            fallbackUploadPreset: String = "",
            fallbackWorkerUrl: String = ""
        ): List<CloudStoragePool> {
            val configured = pools.filter { it.isConfigured() }.sortedWith(compareBy<CloudStoragePool> { it.priority }.thenBy { it.label })
            val primaryPoolList = if (configured.isNotEmpty()) {
                if (autoFailover) {
                    val available = configured.filter { it.isAvailableForUpload(incomingBytes) }
                    val underThreshold = available.filterNot { it.isThresholdReached(incomingBytes) }
                    val atOrAboveThreshold = available.filter { it.isThresholdReached(incomingBytes) }
                    underThreshold + atOrAboveThreshold
                } else {
                    configured.filter { it.status == "active" }.take(1)
                }
            } else {
                emptyList()
            }

            if (primaryPoolList.isNotEmpty()) {
                return primaryPoolList
            }

            val virtualPools = buildList {
                val hasCloud = fallbackCloudName.isNotBlank() && fallbackUploadPreset.isNotBlank()
                val hasWorker = fallbackWorkerUrl.startsWith("https://")
                val cloudVirtual = if (hasCloud) {
                    CloudStoragePool(
                        id = "virtual_cloudinary",
                        label = "Cloudinary Free",
                        provider = "cloudinary",
                        cloudName = fallbackCloudName,
                        uploadPreset = fallbackUploadPreset,
                        capacityBytes = 25_000_000_000L,
                        status = "active",
                        priority = 1
                    )
                } else null
                val workerVirtual = if (hasWorker) {
                    CloudStoragePool(
                        id = "virtual_worker_s3",
                        label = "Worker S3 Free",
                        provider = "worker_s3",
                        endpointUrl = fallbackWorkerUrl,
                        capacityBytes = 10_000_000_000L,
                        status = "active",
                        priority = 2
                    )
                } else null

                if (preferredBackendMode == "worker_s3") {
                    if (workerVirtual != null) add(workerVirtual)
                    if (autoFailover && cloudVirtual != null) add(cloudVirtual)
                } else {
                    if (cloudVirtual != null) add(cloudVirtual)
                    if ((autoFailover || cloudVirtual == null) && workerVirtual != null) add(workerVirtual)
                }
            }
            return virtualPools
        }

        fun parseWorkerErrorMessage(httpCode: Int, rawBody: String): String {
            if (VyoraStorageClient.isHtmlResponse(null, rawBody)) {
                return "نقطة النهاية أعادت صفحة HTML بدلاً من JSON (HTTP $httpCode). تحقق من رابط الخادم وصلاحيات المصادقة."
            }
            val parsed = runCatching { JSONObject(rawBody) }.getOrNull()
            val code = parsed?.optString("code", "").orEmpty()
            val error = parsed?.optString("error", "").orEmpty()
            return if (httpCode == 429 || code == "QUOTA_GUARDRAIL_REACHED") {
                "QUOTA_GUARDRAIL_REACHED: ${error.ifBlank { "Free-tier quota reached (429)" }}"
            } else if (error.isNotBlank()) {
                error
            } else {
                "خادم التوقيع أعاد خطأ ($httpCode). تأكد من تحديث كود الـ Worker وإضافة مفاتيح التخزين في Secrets، أو استخدم Cloudinary/Supabase المجاني بدون بطاقة من لوحة المدير ← الإعدادات."
            }
        }

        fun encodeCompressedImageBytes(rawBytes: ByteArray, maxEdgePx: Int = 720): ByteArray? {
            if (rawBytes.isEmpty()) return null
            return try {
                val exifOrientation = runCatching {
                    ExifInterface(ByteArrayInputStream(rawBytes)).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

                var sampleSize = 1
                while ((bounds.outWidth / sampleSize) > maxEdgePx * 2 || (bounds.outHeight / sampleSize) > maxEdgePx * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                    ?: return null

                val oriented = applyExifOrientation(decoded, exifOrientation)
                if (oriented !== decoded) decoded.recycle()

                val maxDim = maxOf(oriented.width, oriented.height)
                val scaled = if (maxDim > maxEdgePx) {
                    val ratio = maxEdgePx.toFloat() / maxDim.toFloat()
                    Bitmap.createScaledBitmap(
                        oriented,
                        (oriented.width * ratio).toInt().coerceAtLeast(1),
                        (oriented.height * ratio).toInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    oriented
                }
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, baos)
                if (scaled !== oriented) scaled.recycle()
                oriented.recycle()
                baos.toByteArray().takeIf { it.isNotEmpty() }
            } catch (_: Exception) {
                null
            }
        }

        fun extractSupabaseBaseEndpoint(url: String): String {
            val idx = url.indexOf("/storage/v1/object/")
            return if (idx > 0) url.substring(0, idx).trimEnd('/') else ""
        }

        fun extractSupabaseBucketAndPath(
            url: String,
            fallbackBucket: String = "",
            fallbackPath: String = ""
        ): Pair<String, String>? {
            val marker = "/storage/v1/object/public/"
            val idx = url.indexOf(marker)
            if (idx >= 0) {
                val tail = url.substring(idx + marker.length).trimStart('/')
                val slash = tail.indexOf('/')
                if (slash > 0 && slash < tail.length - 1) {
                    return tail.substring(0, slash) to tail.substring(slash + 1)
                }
            }
            if (fallbackBucket.isNotBlank() && fallbackPath.isNotBlank()) {
                return fallbackBucket.trim() to fallbackPath.trimStart('/')
            }
            return null
        }

        fun extractObjectKeyFromUrl(url: String): String {
            val clean = url.trim().substringBefore('?').substringBefore('#')
            if (!clean.startsWith("https://")) return ""
            val afterScheme = clean.removePrefix("https://")
            val slashIdx = afterScheme.indexOf('/')
            return if (slashIdx in 1 until afterScheme.length - 1) {
                afterScheme.substring(slashIdx + 1)
            } else ""
        }

        fun resolveVyoraConnectionSpec(
            pool: CloudStoragePool,
            context: Context? = null
        ): VyoraStorageClient.VyoraConnectionSpec {
            val cleanEndpoint = pool.endpointUrl.trim().trimEnd('/')
            if (pool.hasCustomEncryptedCredentials()) {
                val wantWorkerProxy = pool.credentialMode == "worker_proxy" &&
                    (cleanEndpoint.startsWith("https://") || cleanEndpoint.startsWith("http://127.0.0.1") || cleanEndpoint.startsWith("http://localhost"))
                if (wantWorkerProxy) {
                    return VyoraStorageClient.VyoraConnectionSpec(
                        endpointUrl = cleanEndpoint,
                        poolId = pool.id,
                        isCustomWorkerPool = true
                    )
                }
                val decryptedServiceUrl = runCatching {
                    StorageCredentialCipher.decrypt(pool.encryptedServiceUrl, pool.id, context = context)
                }.getOrDefault("").trim().trimEnd('/')
                val decryptedApiKey = runCatching {
                    StorageCredentialCipher.decrypt(pool.encryptedApiKey, pool.id, context = context)
                }.getOrDefault("").trim()
                if (decryptedServiceUrl.isNotEmpty() && decryptedApiKey.isNotEmpty()) {
                    return VyoraStorageClient.VyoraConnectionSpec(
                        endpointUrl = decryptedServiceUrl,
                        directServiceUrl = decryptedServiceUrl,
                        apiKey = decryptedApiKey,
                        poolId = pool.id,
                        isCustomWorkerPool = false
                    )
                }
                if (cleanEndpoint.isNotEmpty()) {
                    return VyoraStorageClient.VyoraConnectionSpec(
                        endpointUrl = cleanEndpoint,
                        poolId = pool.id,
                        isCustomWorkerPool = true
                    )
                }
            }
            return VyoraStorageClient.VyoraConnectionSpec(
                endpointUrl = cleanEndpoint,
                poolId = pool.id,
                isCustomWorkerPool = false
            )
        }

        private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
                else -> return bitmap
            }
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
    }
}
