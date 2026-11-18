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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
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

class StorageMediaRepository(
    private val appContext: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    @Volatile
    private var dynamicBaseUrl: String = ""

    fun updateSignerBaseUrl(rawUrl: String) {
        dynamicBaseUrl = normalizeSignerBaseUrl(rawUrl)
    }

    fun resolveSignerBaseUrl(): String {
        val fromAdmin = normalizeSignerBaseUrl(dynamicBaseUrl)
        if (fromAdmin.isNotEmpty()) return fromAdmin
        val fromResources = normalizeSignerBaseUrl(appContext.getString(R.string.r2_signer_base_url))
        if (fromResources.isNotEmpty()) return fromResources
        throw IllegalStateException(appContext.getString(R.string.r2_worker_not_configured))
    }

    fun uploadVideoWithThumbnail(
        context: Context,
        userId: String,
        videoUri: Uri,
        customCoverUri: Uri? = null
    ): Flow<UploadStatus> = flow {
        resolveOwnerUid(userId)
        emit(UploadStatus.Progress(5))

        val (contentHash, measuredSize) = runCatching {
            context.contentResolver.openInputStream(videoUri)?.use { stream ->
                EarnLogic.computeStreamSha256AndSize(stream)
            }
        }.getOrNull() ?: ("" to -1L)

        if (measuredSize <= 0L) {
            emit(UploadStatus.Failed("تعذر قراءة ملف الفيديو المختار"))
            return@flow
        }

        val baseUrl = resolveSignerBaseUrl()
        val idToken = requireFirebaseIdToken()
        val contentType = context.contentResolver.getType(videoUri) ?: "video/mp4"
        val ext = guessVideoExtension(contentType)

        emit(UploadStatus.Progress(10))
        val videoTicket = requestSignedUpload(
            baseUrl = baseUrl,
            idToken = idToken,
            folder = "videos",
            extension = ext,
            contentType = contentType,
            fileSizeBytes = measuredSize
        )

        var lastPercent = 12
        emit(UploadStatus.Progress(lastPercent))
        putUriStreamToPresignedUrl(
            context = context,
            uri = videoUri,
            uploadUrl = videoTicket.uploadUrl,
            contentType = videoTicket.contentType,
            totalBytes = measuredSize,
            onProgress = { written, total ->
                val pct = (12 + ((written * 68L) / total.coerceAtLeast(1L))).toInt().coerceIn(12, 80)
                if (pct >= lastPercent + 4) {
                    lastPercent = pct
                }
            }
        )
        emit(UploadStatus.Progress(82))

        confirmUpload(
            baseUrl = baseUrl,
            idToken = idToken,
            objectKey = videoTicket.objectKey,
            fileSizeBytes = measuredSize
        )
        emit(UploadStatus.Progress(86))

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

        emit(UploadStatus.Progress(100))
        emit(
            UploadStatus.Completed(
                downloadUrl = videoTicket.cdnUrl,
                thumbnailUrl = thumbCdnUrl,
                contentHash = contentHash,
                fileSizeBytes = measuredSize.coerceAtLeast(0L)
            )
        )
    }.flowOn(Dispatchers.IO).let { upstream ->
        flow {
            try {
                upstream.collect { emit(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video upload via Cloudflare R2 failed", e)
                emit(UploadStatus.Failed(friendlyR2Error(e)))
            }
        }
    }

    suspend fun uploadImage(userId: String, folder: String, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            resolveOwnerUid(userId)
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

            val baseUrl = resolveSignerBaseUrl()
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
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.e(TAG, "R2 image upload failed in $folder", err)
        }
    }

    suspend fun uploadMediaFile(
        userId: String,
        folder: String,
        uri: Uri,
        extension: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            resolveOwnerUid(userId)
            val cleanFolder = folder.trim().trim('/')
            require(cleanFolder.isNotEmpty()) { "Invalid upload folder" }

            val bytes = readUriBytes(appContext, uri)
                ?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("Unable to read media file")
            val cleanExt = extension.lowercase().trimStart('.')
            val mimeType = when (cleanExt) {
                "mp4" -> "video/mp4"
                "m4a" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }

            val baseUrl = resolveSignerBaseUrl()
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
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.e(TAG, "R2 media upload failed in $folder", err)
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
                throw IllegalStateException("R2 direct PUT failed (${resp.code}): ${errBody.take(180)}")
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
                throw IllegalStateException("R2 direct video PUT failed (${resp.code}): ${errBody.take(180)}")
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
                Log.w(TAG, "R2 confirm warning (${resp.code}): $raw")
            }
        }
    }

    private fun friendlyR2Error(err: Exception): String {
        val raw = err.localizedMessage.orEmpty()
        return when {
            raw.contains("QUOTA_GUARDRAIL_REACHED") || raw.contains("429") ->
                "تم إيقاف الرفع مؤقتاً لحماية الباقة المجانية من تجاوز الحد المسموح"
            raw.contains("401") || raw.contains("UNAUTHORIZED") ->
                "يرجى تسجيل الدخول مجدداً لتجديد تصريح الرفع الآمن"
            raw.isNotBlank() -> raw
            else -> "تعذر رفع الملف عبر Cloudflare R2"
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
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()

        fun normalizeSignerBaseUrl(rawUrl: String): String {
            val clean = rawUrl.trim().trimEnd('/')
            if (clean.isEmpty()) return ""
            require(clean.startsWith("https://")) {
                "R2 Signed URL backend must use https://"
            }
            return clean
        }

        fun parseSignedUploadResponse(rawJson: String, fallbackMime: String): R2SignedUploadTicket {
            val json = JSONObject(rawJson)
            val uploadUrl = json.optString("uploadUrl", "")
            val cdnUrl = json.optString("cdnUrl", "")
            val objectKey = json.optString("objectKey", "")
            require(uploadUrl.startsWith("https://") && cdnUrl.startsWith("https://") && objectKey.isNotBlank()) {
                "Malformed R2 signed upload ticket"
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
            } else {
                error.ifBlank { "R2 backend error ($httpCode)" }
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
