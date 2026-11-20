package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.earn.EarnLogic
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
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
import java.util.concurrent.TimeUnit

sealed interface UploadStatus {
    data class Progress(val percent: Int) : UploadStatus
    data class Completed(
        val downloadUrl: String,
        val thumbnailUrl: String = "",
        val contentHash: String = "",
        val fileSizeBytes: Long = 0L
    ) : UploadStatus
    data class Failed(val message: String) : UploadStatus
}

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
    val derivedPosterUrl: String = ""
)

sealed interface ActiveMediaBackend {
    data class Cloudinary(val cloudName: String, val uploadPreset: String) : ActiveMediaBackend
    data class WorkerS3(val baseUrl: String) : ActiveMediaBackend
}

class StorageMediaRepository(
    private val appContext: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    @Volatile
    private var dynamicBaseUrl: String = ""

    @Volatile
    private var dynamicBackendMode: String = ""

    @Volatile
    private var dynamicCloudName: String = ""

    @Volatile
    private var dynamicUploadPreset: String = ""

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
        val fromAdmin = normalizeSignerBaseUrl(dynamicBaseUrl)
        if (fromAdmin.isNotEmpty()) return fromAdmin
        val fromResources = normalizeSignerBaseUrl(appContext.getString(R.string.r2_signer_base_url))
        if (fromResources.isNotEmpty()) return fromResources
        throw IllegalStateException(appContext.getString(R.string.r2_worker_not_configured))
    }

    fun resolveActiveBackend(): ActiveMediaBackend {
        val cloudName = dynamicCloudName.ifBlank {
            runCatching { appContext.getString(R.string.cloudinary_cloud_name_default).trim() }.getOrDefault("")
        }
        val uploadPreset = dynamicUploadPreset.ifBlank {
            runCatching { appContext.getString(R.string.cloudinary_upload_preset_default).trim() }.getOrDefault("")
        }
        val workerUrl = dynamicBaseUrl.ifBlank {
            normalizeSignerBaseUrl(runCatching { appContext.getString(R.string.r2_signer_base_url) }.getOrDefault(""))
        }

        val hasCloudinary = cloudName.isNotEmpty() && uploadPreset.isNotEmpty()
        val hasWorker = workerUrl.isNotEmpty()

        return when (dynamicBackendMode) {
            "cloudinary" -> {
                if (hasCloudinary) ActiveMediaBackend.Cloudinary(cloudName, uploadPreset)
                else if (hasWorker) ActiveMediaBackend.WorkerS3(workerUrl)
                else throw IllegalStateException(appContext.getString(R.string.r2_worker_not_configured))
            }
            "worker_s3" -> {
                if (hasWorker) ActiveMediaBackend.WorkerS3(workerUrl)
                else if (hasCloudinary) ActiveMediaBackend.Cloudinary(cloudName, uploadPreset)
                else throw IllegalStateException(appContext.getString(R.string.r2_worker_not_configured))
            }
            else -> {
                when {
                    hasCloudinary -> ActiveMediaBackend.Cloudinary(cloudName, uploadPreset)
                    hasWorker -> ActiveMediaBackend.WorkerS3(workerUrl)
                    else -> throw IllegalStateException(appContext.getString(R.string.r2_worker_not_configured))
                }
            }
        }
    }

    fun uploadVideoWithThumbnail(
        context: Context,
        userId: String,
        videoUri: Uri,
        customCoverUri: Uri? = null
    ): Flow<UploadStatus> = channelFlow {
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

            val contentType = context.contentResolver.getType(videoUri) ?: "video/mp4"
            val ext = guessVideoExtension(contentType)
            val backend = resolveActiveBackend()

            when (backend) {
                is ActiveMediaBackend.Cloudinary -> {
                    if (measuredSize > CLOUDINARY_MAX_VIDEO_BYTES) {
                        send(
                            UploadStatus.Failed(
                                "حجم الفيديو يتجاوز حد الباقة المجانية في Cloudinary (100 ميجابايت). يرجى قص أو ضغط الفيديو والمحاولة مجدداً."
                            )
                        )
                        return@channelFlow
                    }

                    send(UploadStatus.Progress(10))
                    var lastSentPct = 10
                    val videoRes = uploadUriToCloudinary(
                        context = context,
                        uri = videoUri,
                        cloudName = backend.cloudName,
                        uploadPreset = backend.uploadPreset,
                        resourceType = "video",
                        folder = "vyora/videos/$ownerUid",
                        fileName = "video_${System.currentTimeMillis()}.$ext",
                        contentType = contentType,
                        totalBytes = measuredSize,
                        onProgress = { written, total ->
                            val pct = (12 + ((written * 68L) / total.coerceAtLeast(1L))).toInt().coerceIn(12, 80)
                            if (pct >= lastSentPct + 4) {
                                lastSentPct = pct
                                trySend(UploadStatus.Progress(pct))
                            }
                        }
                    )

                    send(UploadStatus.Progress(84))
                    val thumbBytes = if (customCoverUri != null) {
                        readUriBytes(context, customCoverUri)?.let {
                            encodeCompressedImageBytes(it, maxEdgePx = 720) ?: it
                        }
                    } else {
                        extractVideoFrameBytes(context, videoUri)
                    }

                    val thumbUrl = if (thumbBytes != null && thumbBytes.isNotEmpty()) {
                        runCatching {
                            uploadBytesToCloudinary(
                                bytes = thumbBytes,
                                cloudName = backend.cloudName,
                                uploadPreset = backend.uploadPreset,
                                resourceType = "image",
                                folder = "vyora/thumbnails/$ownerUid",
                                fileName = "thumb_${System.currentTimeMillis()}.jpg",
                                contentType = "image/jpeg"
                            ).secureUrl
                        }.getOrDefault(videoRes.derivedPosterUrl)
                    } else {
                        videoRes.derivedPosterUrl
                    }

                    send(UploadStatus.Progress(100))
                    send(
                        UploadStatus.Completed(
                            downloadUrl = videoRes.secureUrl,
                            thumbnailUrl = thumbUrl,
                            contentHash = contentHash,
                            fileSizeBytes = measuredSize.coerceAtLeast(0L)
                        )
                    )
                }

                is ActiveMediaBackend.WorkerS3 -> {
                    val baseUrl = backend.baseUrl
                    val idToken = requireFirebaseIdToken()

                    send(UploadStatus.Progress(10))
                    val videoTicket = requestSignedUpload(
                        baseUrl = baseUrl,
                        idToken = idToken,
                        folder = "videos",
                        extension = ext,
                        contentType = contentType,
                        fileSizeBytes = measuredSize
                    )

                    var lastSentPct = 12
                    send(UploadStatus.Progress(lastSentPct))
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
                                trySend(UploadStatus.Progress(pct))
                            }
                        }
                    )
                    send(UploadStatus.Progress(82))

                    confirmUpload(
                        baseUrl = baseUrl,
                        idToken = idToken,
                        objectKey = videoTicket.objectKey,
                        fileSizeBytes = measuredSize
                    )
                    send(UploadStatus.Progress(86))

                    val thumbBytes = if (customCoverUri != null) {
                        readUriBytes(context, customCoverUri)?.let {
                            encodeCompressedImageBytes(it, maxEdgePx = 720) ?: it
                        }
                    } else {
                        extractVideoFrameBytes(context, videoUri)
                    }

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
                            putBytesToPresignedUrl(
                                bytes = thumbBytes,
                                uploadUrl = thumbTicket.uploadUrl,
                                contentType = "image/jpeg"
                            )
                            confirmUpload(
                                baseUrl = baseUrl,
                                idToken = idToken,
                                objectKey = thumbTicket.objectKey,
                                fileSizeBytes = thumbBytes.size.toLong()
                            )
                            thumbTicket.cdnUrl
                        }.getOrDefault("")
                    } else {
                        ""
                    }

                    send(UploadStatus.Progress(100))
                    send(
                        UploadStatus.Completed(
                            downloadUrl = videoTicket.cdnUrl,
                            thumbnailUrl = thumbCdnUrl,
                            contentHash = contentHash,
                            fileSizeBytes = measuredSize.coerceAtLeast(0L)
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Video upload failed", e)
            send(UploadStatus.Failed(friendlyMediaError(e)))
        }
    }.flowOn(Dispatchers.IO)

    suspend fun uploadImage(userId: String, folder: String, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ownerUid = resolveOwnerUid(userId)
            val cleanFolder = folder.trim().trim('/')
            require(cleanFolder.isNotEmpty()) { "Invalid upload folder" }

            val rawBytes = readUriBytes(appContext, uri)
                ?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("تعذر قراءة ملف الصورة المختار")
            val compressedBytes = encodeCompressedImageBytes(rawBytes)
            val payload = compressedBytes?.takeIf { it.isNotEmpty() } ?: rawBytes
            val isJpeg = compressedBytes != null && compressedBytes.isNotEmpty()
            val ext = if (isJpeg) "jpg" else guessExtensionFromUri(appContext, uri)
            val mime = if (isJpeg) "image/jpeg" else (appContext.contentResolver.getType(uri) ?: "image/jpeg")

            when (val backend = resolveActiveBackend()) {
                is ActiveMediaBackend.Cloudinary -> {
                    uploadBytesToCloudinary(
                        bytes = payload,
                        cloudName = backend.cloudName,
                        uploadPreset = backend.uploadPreset,
                        resourceType = "image",
                        folder = "vyora/$cleanFolder/$ownerUid",
                        fileName = "img_${System.currentTimeMillis()}.$ext",
                        contentType = mime
                    ).secureUrl
                }
                is ActiveMediaBackend.WorkerS3 -> {
                    val baseUrl = backend.baseUrl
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
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.e(TAG, "Image upload failed in $folder", err)
        }
    }

    suspend fun uploadMediaFile(
        userId: String,
        folder: String,
        uri: Uri,
        extension: String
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

            when (val backend = resolveActiveBackend()) {
                is ActiveMediaBackend.Cloudinary -> {
                    // Cloudinary handles both video and audio under the "video" resource endpoint
                    val resourceType = if (cleanExt in setOf("mp4", "mov", "webm", "m4a", "mp3", "aac", "ogg")) {
                        "video"
                    } else {
                        "image"
                    }
                    uploadBytesToCloudinary(
                        bytes = bytes,
                        cloudName = backend.cloudName,
                        uploadPreset = backend.uploadPreset,
                        resourceType = resourceType,
                        folder = "vyora/$cleanFolder/$ownerUid",
                        fileName = "media_${System.currentTimeMillis()}.$cleanExt",
                        contentType = mimeType
                    ).secureUrl
                }
                is ActiveMediaBackend.WorkerS3 -> {
                    val baseUrl = backend.baseUrl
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
                throw IllegalStateException(parseCloudinaryErrorMessage(resp.code, raw))
            }
            return parseCloudinaryUploadResponse(raw, cloudName)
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
                throw IllegalStateException(parseCloudinaryErrorMessage(resp.code, raw))
            }
            return parseCloudinaryUploadResponse(raw, cloudName)
        }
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
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseWorkerErrorMessage(resp.code, raw))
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
            val clean = rawUrl.trim().trimEnd('/')
            if (clean.isEmpty()) return ""
            require(clean.startsWith("https://")) {
                "Media storage Worker URL must use https://"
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
                derivedPosterUrl = derivedPosterUrl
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

        fun parseWorkerErrorMessage(httpCode: Int, rawBody: String): String {
            val parsed = runCatching { JSONObject(rawBody) }.getOrNull()
            val code = parsed?.optString("code", "").orEmpty()
            val error = parsed?.optString("error", "").orEmpty()
            return if (httpCode == 429 || code == "QUOTA_GUARDRAIL_REACHED") {
                "QUOTA_GUARDRAIL_REACHED: ${error.ifBlank { "Free-tier quota reached (429)" }}"
            } else if (error.isNotBlank()) {
                error
            } else {
                "خادم التوقيع أعاد خطأ ($httpCode). تأكد من تحديث كود الـ Worker وإضافة مفاتيح التخزين في Secrets، أو استخدم Cloudinary المجاني بدون بطاقة من لوحة المدير ← الإعدادات."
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
