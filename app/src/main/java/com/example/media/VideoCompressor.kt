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

data class VideoCompressionReport(
    val outputUri: Uri,
    val tempFile: File?,
    val originalBytes: Long,
    val compressedBytes: Long,
    val wasCompressed: Boolean,
    val width: Int = 720,
    val height: Int = 1280
) {
    fun savedPercent(): Int {
        if (originalBytes <= 0L || compressedBytes >= originalBytes) return 0
        return (((originalBytes - compressedBytes) * 100.0) / originalBytes.toDouble())
            .toInt()
            .coerceIn(0, 99)
    }

    companion object {
        fun formatBytesCompact(bytes: Long): String {
            val safe = bytes.coerceAtLeast(0L)
            return when {
                safe >= 1_048_576L -> String.format(Locale.US, "%.1f MB", safe / 1_048_576.0)
                safe >= 1024L -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
                else -> "$safe B"
            }
        }
    }
}

/**
 * Built-in on-device video compression engine powered by Jetpack Media3 Transformer.
 * Automatically scales high-resolution clips (e.g. 4K / 1080p -> 720p) and applies
 * controlled H.264/AVC bitrate encoding so videos upload quickly and fit cloud limits.
 */
object VyoraVideoCompressor {

    const val DEFAULT_SHORT_SIDE_PX = 720
    const val DEFAULT_TARGET_BITRATE_BPS = 2_200_000
    const val CHAT_SHORT_SIDE_PX = 540
    const val CHAT_TARGET_BITRATE_BPS = 1_400_000
    private const val SMALL_ALREADY_BYTES = 2_500_000L

    internal fun shouldSkipCompression(
        originalBytes: Long,
        shortSidePx: Int,
        sourceBitrateBps: Int,
        targetShortSide: Int,
        targetBitrateBps: Int
    ): Boolean {
        if (originalBytes <= 0L) return false
        val resolutionFits = shortSidePx in 1..targetShortSide
        val bitrateFits = sourceBitrateBps in 1..(targetBitrateBps + 300_000)
        return originalBytes <= SMALL_ALREADY_BYTES && resolutionFits && bitrateFits
    }

    internal fun computeTargetBitrate(
        sourceBitrateBps: Int,
        requestedMaxBitrateBps: Int
    ): Int {
        return if (sourceBitrateBps > 0) {
            minOf(sourceBitrateBps, requestedMaxBitrateBps).coerceAtLeast(900_000)
        } else {
            requestedMaxBitrateBps
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun compressForUpload(
        context: Context,
        inputUri: Uri,
        targetShortSide: Int = DEFAULT_SHORT_SIDE_PX,
        targetBitrateBps: Int = DEFAULT_TARGET_BITRATE_BPS,
        onProgress: (Int) -> Unit = {}
    ): Result<VideoCompressionReport> = runCatching {
        val appCtx = context.applicationContext
        val probe = withContext(Dispatchers.IO) { probeVideoMetadata(appCtx, inputUri) }
        val shortSide = minOf(probe.width, probe.height).coerceAtLeast(1)

        if (
            shouldSkipCompression(
                originalBytes = probe.bytes,
                shortSidePx = shortSide,
                sourceBitrateBps = probe.bitrateBps,
                targetShortSide = targetShortSide,
                targetBitrateBps = targetBitrateBps
            )
        ) {
            onProgress(100)
            return@runCatching VideoCompressionReport(
                outputUri = inputUri,
                tempFile = null,
                originalBytes = probe.bytes,
                compressedBytes = probe.bytes,
                wasCompressed = false,
                width = probe.width,
                height = probe.height
            )
        }

        val outDir = File(appCtx.cacheDir, "vyora_compressed").apply { mkdirs() }
        val outputFile = File(outDir, "vyora_cmp_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val effectiveBitrate = computeTargetBitrate(probe.bitrateBps, targetBitrateBps)
        val videoEffects = if (shortSide > targetShortSide) {
            listOf(Presentation.createForShortSide(targetShortSide))
        } else {
            emptyList()
        }

        try {
            onProgress(5)
            transcodeCompressedOnMain(
                context = appCtx,
                inputUri = inputUri,
                outputFile = outputFile,
                videoEffects = videoEffects,
                targetBitrateBps = effectiveBitrate,
                onProgress = onProgress
            )
            val compressedSize = outputFile.length()
            if (compressedSize <= 0L || (probe.bytes in 1L..90_000_000L && compressedSize >= probe.bytes)) {
                outputFile.delete()
                onProgress(100)
                VideoCompressionReport(
                    outputUri = inputUri,
                    tempFile = null,
                    originalBytes = probe.bytes,
                    compressedBytes = probe.bytes,
                    wasCompressed = false,
                    width = probe.width,
                    height = probe.height
                )
            } else {
                onProgress(100)
                VideoCompressionReport(
                    outputUri = Uri.fromFile(outputFile),
                    tempFile = outputFile,
                    originalBytes = if (probe.bytes > 0L) probe.bytes else compressedSize,
                    compressedBytes = compressedSize,
                    wasCompressed = true,
                    width = probe.width,
                    height = probe.height
                )
            }
        } catch (e: Exception) {
            if (outputFile.exists()) outputFile.delete()
            // Fall back safely only if raw video is readable and within normal limits; otherwise rethrow
            if (probe.bytes in 1L..85_000_000L) {
                onProgress(100)
                VideoCompressionReport(
                    outputUri = inputUri,
                    tempFile = null,
                    originalBytes = probe.bytes,
                    compressedBytes = probe.bytes,
                    wasCompressed = false,
                    width = probe.width,
                    height = probe.height
                )
            } else {
                throw e
            }
        }
    }

    private data class VideoProbeMeta(
        val bytes: Long,
        val width: Int,
        val height: Int,
        val bitrateBps: Int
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
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        return VideoProbeMeta(bytes = bytes, width = width, height = height, bitrateBps = bitrate)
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
