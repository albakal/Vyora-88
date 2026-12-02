package com.example.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AdaptiveEncodingProfile(
    val targetShortSide: Int,
    val targetBitrateBps: Int,
    val targetFps: Int,
    val shouldSkip: Boolean
)

data class VideoCompressionReport(
    val outputUri: Uri,
    val tempFile: File?,
    val originalBytes: Long,
    val compressedBytes: Long,
    val wasCompressed: Boolean,
    val width: Int = 720,
    val height: Int = 1280,
    val fps: Int = 30
) {
    fun savedPercent(): Int {
        if (originalBytes <= 0L || compressedBytes >= originalBytes) return 0
        return (((originalBytes - compressedBytes) * 100.0) / originalBytes.toDouble())
            .toInt()
            .coerceIn(0, 99)
    }

    fun savedBytes(): Long = (originalBytes - compressedBytes).coerceAtLeast(0L)

    companion object {
        fun formatBytesCompact(bytes: Long): String {
            val safe = bytes.coerceAtLeast(0L)
            return when {
                safe >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", safe / 1_073_741_824.0)
                safe >= 1_048_576L -> String.format(Locale.US, "%.1f MB", safe / 1_048_576.0)
                safe >= 1024L -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
                else -> "$safe B"
            }
        }
    }
}

/**
 * Adaptive on-device video compression engine powered by Jetpack Media3 Transformer.
 * Scales resolution, bitrate, and high frame rates proportionally to video dimensions and FPS
 * so storage consumption is minimized while preserving clear video & crisp audio.
 */
object VyoraVideoCompressor {

    const val DEFAULT_SHORT_SIDE_PX = 720
    const val DEFAULT_TARGET_BITRATE_BPS = 2_000_000
    const val CHAT_SHORT_SIDE_PX = 540
    const val CHAT_TARGET_BITRATE_BPS = 1_150_000
    const val CHANNEL_SHORT_SIDE_PX = 720
    const val CHANNEL_TARGET_BITRATE_BPS = 1_850_000
    private const val SMALL_ALREADY_BYTES = 1_800_000L
    private const val MIN_BITRATE_BPS = 650_000

    internal fun shouldSkipCompression(
        originalBytes: Long,
        shortSidePx: Int,
        sourceBitrateBps: Int,
        targetShortSide: Int,
        targetBitrateBps: Int
    ): Boolean {
        if (originalBytes <= 0L) return false
        val resolutionFits = shortSidePx in 1..targetShortSide
        val bitrateFits = sourceBitrateBps in 1..(targetBitrateBps + 180_000)
        return originalBytes <= SMALL_ALREADY_BYTES && resolutionFits && bitrateFits
    }

    internal fun computeTargetBitrate(
        sourceBitrateBps: Int,
        requestedMaxBitrateBps: Int
    ): Int {
        return if (sourceBitrateBps > 0) {
            minOf(sourceBitrateBps, requestedMaxBitrateBps).coerceAtLeast(MIN_BITRATE_BPS)
        } else {
            requestedMaxBitrateBps.coerceAtLeast(MIN_BITRATE_BPS)
        }
    }

    /**
     * Pure adaptive encoder ladder based on source width, height, frame rate, bitrate, and duration.
     * Preserves aspect ratio and avoids bloating already-compact clips.
     */
    fun computeAdaptiveProfile(
        width: Int,
        height: Int,
        sourceBitrateBps: Int,
        sourceFps: Float,
        originalBytes: Long,
        durationMs: Long = 0L,
        isChat: Boolean = false,
        requestedMaxShortSide: Int? = null,
        requestedMaxBitrateBps: Int? = null
    ): AdaptiveEncodingProfile {
        val safeW = width.coerceAtLeast(240)
        val safeH = height.coerceAtLeast(240)
        val shortSide = minOf(safeW, safeH)
        val effectiveFps = if (sourceFps in 10f..240f) sourceFps else 30f
        val highFps = effectiveFps >= 45f

        val baseShortSide = when {
            isChat -> CHAT_SHORT_SIDE_PX
            shortSide >= 1000 -> 720
            shortSide >= 680 -> 720
            else -> shortSide.coerceAtLeast(360)
        }
        val targetShortSide = requestedMaxShortSide?.let { minOf(baseShortSide, it) } ?: baseShortSide

        val baseBitrate = when {
            isChat -> if (highFps) 1_250_000 else CHAT_TARGET_BITRATE_BPS
            shortSide >= 1400 -> if (highFps) 2_400_000 else 2_100_000
            shortSide >= 1000 -> if (highFps) 2_100_000 else 1_850_000
            shortSide >= 680 -> if (highFps) 1_800_000 else 1_600_000
            else -> 1_100_000
        }
        val cappedRequested = requestedMaxBitrateBps?.let { minOf(baseBitrate, it) } ?: baseBitrate

        // Derive actual bitrate from file size & duration if container metadata omits bitrate
        val inferredBitrate = if (sourceBitrateBps > 0) {
            sourceBitrateBps
        } else if (originalBytes > 0L && durationMs >= 1000L) {
            ((originalBytes * 8L * 1000L) / durationMs).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val targetBitrate = computeTargetBitrate(inferredBitrate, cappedRequested)
        val targetFps = when {
            isChat -> 24
            effectiveFps >= 45f -> 30
            effectiveFps < 24f -> 24
            else -> effectiveFps.toInt().coerceIn(24, 30)
        }

        val fpsNeedsReduction = effectiveFps >= 45f
        val shouldSkip = !fpsNeedsReduction &&
            shouldSkipCompression(
                originalBytes = originalBytes,
                shortSidePx = shortSide,
                sourceBitrateBps = inferredBitrate,
                targetShortSide = targetShortSide,
                targetBitrateBps = targetBitrate
            )

        return AdaptiveEncodingProfile(
            targetShortSide = targetShortSide,
            targetBitrateBps = targetBitrate,
            targetFps = targetFps,
            shouldSkip = shouldSkip
        )
    }

    @OptIn(UnstableApi::class)
    suspend fun compressForUpload(
        context: Context,
        inputUri: Uri,
        targetShortSide: Int = DEFAULT_SHORT_SIDE_PX,
        targetBitrateBps: Int = DEFAULT_TARGET_BITRATE_BPS,
        isChat: Boolean = false,
        onProgress: (Int) -> Unit = {}
    ): Result<VideoCompressionReport> = runCatching {
        val appCtx = context.applicationContext
        val probe = withContext(Dispatchers.IO) { probeVideoMetadata(appCtx, inputUri) }
        val shortSide = minOf(probe.width, probe.height).coerceAtLeast(1)

        val profile = computeAdaptiveProfile(
            width = probe.width,
            height = probe.height,
            sourceBitrateBps = probe.bitrateBps,
            sourceFps = probe.fps,
            originalBytes = probe.bytes,
            durationMs = probe.durationMs,
            isChat = isChat,
            requestedMaxShortSide = targetShortSide,
            requestedMaxBitrateBps = targetBitrateBps
        )

        if (profile.shouldSkip) {
            onProgress(100)
            return@runCatching VideoCompressionReport(
                outputUri = inputUri,
                tempFile = null,
                originalBytes = probe.bytes,
                compressedBytes = probe.bytes,
                wasCompressed = false,
                width = probe.width,
                height = probe.height,
                fps = profile.targetFps
            )
        }

        val outDir = File(appCtx.cacheDir, "vyora_compressed").apply { mkdirs() }
        val outputFile = File(outDir, "vyora_cmp_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val videoEffects = buildList<androidx.media3.common.Effect> {
            if (shortSide > profile.targetShortSide) {
                add(Presentation.createForShortSide(profile.targetShortSide))
            }
            if (probe.fps >= 45f) {
                add(FrameDropEffect.createDefaultFrameDropEffect(profile.targetFps.toFloat()))
            }
        }

        try {
            onProgress(5)
            transcodeCompressedOnMain(
                context = appCtx,
                inputUri = inputUri,
                outputFile = outputFile,
                videoEffects = videoEffects,
                targetBitrateBps = profile.targetBitrateBps,
                onProgress = onProgress
            )
            val compressedSize = outputFile.length()
            if (compressedSize <= 0L || (probe.bytes in 1L..95_000_000L && compressedSize >= probe.bytes)) {
                outputFile.delete()
                onProgress(100)
                VideoCompressionReport(
                    outputUri = inputUri,
                    tempFile = null,
                    originalBytes = probe.bytes,
                    compressedBytes = probe.bytes,
                    wasCompressed = false,
                    width = probe.width,
                    height = probe.height,
                    fps = profile.targetFps
                )
            } else {
                onProgress(100)
                VideoCompressionReport(
                    outputUri = Uri.fromFile(outputFile),
                    tempFile = outputFile,
                    originalBytes = if (probe.bytes > 0L) probe.bytes else compressedSize,
                    compressedBytes = compressedSize,
                    wasCompressed = true,
                    width = minOf(probe.width, if (shortSide > profile.targetShortSide) profile.targetShortSide else probe.width),
                    height = probe.height,
                    fps = profile.targetFps
                )
            }
        } catch (e: Exception) {
            if (outputFile.exists()) outputFile.delete()
            if (probe.bytes in 1L..85_000_000L) {
                onProgress(100)
                VideoCompressionReport(
                    outputUri = inputUri,
                    tempFile = null,
                    originalBytes = probe.bytes,
                    compressedBytes = probe.bytes,
                    wasCompressed = false,
                    width = probe.width,
                    height = probe.height,
                    fps = profile.targetFps
                )
            } else {
                throw e
            }
        }
    }

    /**
     * Removes stale local compressed cache files and orphaned live replay temp files
     * so device storage remains clean after failed/interrupted uploads.
     */
    fun purgeStaleLocalTempFiles(
        context: Context,
        maxAgeMs: Long = 3L * 60L * 60L * 1000L,
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        var freed = 0L
        val appCtx = context.applicationContext
        val cutoff = nowMs - maxAgeMs.coerceAtLeast(60_000L)

        val compressedDir = File(appCtx.cacheDir, "vyora_compressed")
        if (compressedDir.exists() && compressedDir.isDirectory) {
            compressedDir.listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() in 1L..cutoff) {
                    val sz = f.length().coerceAtLeast(0L)
                    if (runCatching { f.delete() }.getOrDefault(false)) {
                        freed += sz
                    }
                }
            }
        }

        val orphanDirs = listOfNotNull(appCtx.cacheDir, appCtx.filesDir)
        orphanDirs.forEach { dir ->
            dir.listFiles()?.forEach { f ->
                if (
                    f.isFile &&
                    (f.name.startsWith("live_replay_") || f.name.startsWith("vyora_cmp_")) &&
                    f.name.endsWith(".mp4") &&
                    f.lastModified() in 1L..cutoff
                ) {
                    val sz = f.length().coerceAtLeast(0L)
                    if (runCatching { f.delete() }.getOrDefault(false)) {
                        freed += sz
                    }
                }
            }
        }
        return freed
    }

    private data class VideoProbeMeta(
        val bytes: Long,
        val width: Int,
        val height: Int,
        val bitrateBps: Int,
        val fps: Float,
        val durationMs: Long
    )

    private fun probeVideoMetadata(context: Context, uri: Uri): VideoProbeMeta {
        var bytes = runCatching {
            if (uri.scheme == "file") {
                uri.path?.let { File(it).length() } ?: -1L
            } else {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }
        }.getOrDefault(-1L)
        if (bytes <= 0L) {
            bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                    }
                    total
                } ?: -1L
            }.getOrDefault(-1L)
        }

        var width = 720
        var height = 1280
        var bitrate = 0
        var fps = 30f
        var durationMs = 0L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) {
                width = h
                height = w
            } else {
                width = w
                height = h
            }
            bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
                ?.takeIf { it in 5f..240f }
                ?: 30f
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        return VideoProbeMeta(
            bytes = bytes,
            width = width,
            height = height,
            bitrateBps = bitrate,
            fps = fps,
            durationMs = durationMs
        )
    }

    @OptIn(UnstableApi::class)
    private suspend fun transcodeCompressedOnMain(
        context: Context,
        inputUri: Uri,
        outputFile: File,
        videoEffects: List<androidx.media3.common.Effect>,
        targetBitrateBps: Int,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(targetBitrateBps)
                    .build()
            )
            .setEnableFallback(true)
            .build()

        val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(inputUri))
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val mainHandler = Handler(Looper.getMainLooper())
        val progressHolder = ProgressHolder()

        suspendCancellableCoroutine<Unit> { cont ->
            var finished = false
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        finished = true
                        mainHandler.removeCallbacksAndMessages(null)
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        finished = true
                        mainHandler.removeCallbacksAndMessages(null)
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                .build()

            val poller = object : Runnable {
                override fun run() {
                    if (finished || !cont.isActive) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(progressHolder.progress.coerceIn(5, 98))
                    }
                    mainHandler.postDelayed(this, 180L)
                }
            }

            cont.invokeOnCancellation {
                finished = true
                mainHandler.removeCallbacks(poller)
                runCatching { transformer.cancel() }
            }

            transformer.start(editedItem, outputFile.absolutePath)
            mainHandler.postDelayed(poller, 180L)
        }
    }
}
