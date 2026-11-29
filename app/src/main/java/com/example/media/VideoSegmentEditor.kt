package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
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
import kotlin.math.abs

@Immutable
data class VideoSegmentClip(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val isSelected: Boolean = true
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * Pure deterministic math for splitting, trimming, and selecting scattered video segments.
 */
object VideoSegmentMath {

    const val MIN_SEGMENT_DURATION_MS = 500L
    private const val TOLERANCE_MS = 150L

    fun initialSegment(durationMs: Long): List<VideoSegmentClip> {
        if (durationMs <= 0L) return emptyList()
        return listOf(
            VideoSegmentClip(
                id = "seg_0",
                startMs = 0L,
                endMs = durationMs,
                isSelected = true
            )
        )
    }

    fun splitEqually(durationMs: Long, partsCount: Int): List<VideoSegmentClip> {
        if (durationMs <= 0L) return emptyList()
        val maxParts = (durationMs / MIN_SEGMENT_DURATION_MS).toInt().coerceAtLeast(1)
        val count = partsCount.coerceIn(1, maxParts)
        if (count == 1) return initialSegment(durationMs)
        val partDur = durationMs / count
        return (0 until count).map { idx ->
            val start = idx * partDur
            val end = if (idx == count - 1) durationMs else (idx + 1) * partDur
            VideoSegmentClip(
                id = "seg_$idx",
                startMs = start,
                endMs = end,
                isSelected = true
            )
        }
    }

    fun splitSegmentAt(
        segments: List<VideoSegmentClip>,
        splitAtMs: Long,
        maxDurationMs: Long
    ): List<VideoSegmentClip> {
        val base = if (segments.isEmpty()) initialSegment(maxDurationMs) else segments
        if (base.isEmpty()) return emptyList()
        val targetIndex = base.indexOfFirst { seg ->
            splitAtMs >= seg.startMs + MIN_SEGMENT_DURATION_MS &&
                splitAtMs <= seg.endMs - MIN_SEGMENT_DURATION_MS
        }
        if (targetIndex < 0) return base

        val target = base[targetIndex]
        val secondId = nextSegmentId(base)
        val firstPart = target.copy(endMs = splitAtMs)
        val secondPart = VideoSegmentClip(
            id = secondId,
            startMs = splitAtMs,
            endMs = target.endMs,
            isSelected = target.isSelected
        )
        return buildList(base.size + 1) {
            base.forEachIndexed { idx, seg ->
                if (idx == targetIndex) {
                    add(firstPart)
                    add(secondPart)
                } else {
                    add(seg)
                }
            }
        }
    }

    fun updateTrim(
        segments: List<VideoSegmentClip>,
        segmentId: String,
        newStartMs: Long,
        newEndMs: Long,
        maxDurationMs: Long
    ): List<VideoSegmentClip> {
        if (segments.isEmpty() || maxDurationMs <= 0L) return segments
        val minDur = minOf(MIN_SEGMENT_DURATION_MS, maxDurationMs)
        return segments.map { seg ->
            if (seg.id != segmentId) {
                seg
            } else {
                var s = newStartMs.coerceIn(0L, (maxDurationMs - minDur).coerceAtLeast(0L))
                var e = newEndMs.coerceIn((s + minDur).coerceAtMost(maxDurationMs), maxDurationMs)
                if (e - s < minDur) {
                    s = (e - minDur).coerceAtLeast(0L)
                    e = (s + minDur).coerceAtMost(maxDurationMs)
                }
                seg.copy(startMs = s, endMs = e)
            }
        }
    }

    fun toggleSelection(
        segments: List<VideoSegmentClip>,
        segmentId: String
    ): List<VideoSegmentClip> {
        val target = segments.firstOrNull { it.id == segmentId } ?: return segments
        val selectedCount = segments.count { it.isSelected }
        if (target.isSelected && selectedCount <= 1) {
            return segments
        }
        return segments.map { seg ->
            if (seg.id == segmentId) seg.copy(isSelected = !seg.isSelected) else seg
        }
    }

    fun selectedSegmentsInOrder(segments: List<VideoSegmentClip>): List<VideoSegmentClip> {
        return segments
            .filter { it.isSelected && it.durationMs >= MIN_SEGMENT_DURATION_MS }
            .sortedBy { it.startMs }
    }

    fun totalSelectedDurationMs(segments: List<VideoSegmentClip>): Long {
        return selectedSegmentsInOrder(segments).sumOf { it.durationMs }
    }

    fun needsSegmentExport(segments: List<VideoSegmentClip>, totalDurationMs: Long): Boolean {
        if (segments.isEmpty() || totalDurationMs <= 0L) return false
        val selected = selectedSegmentsInOrder(segments)
        if (selected.isEmpty()) return false
        if (selected.first().startMs > TOLERANCE_MS) return true
        if ((totalDurationMs - selected.last().endMs) > TOLERANCE_MS) return true
        if (selected.size == 1) return false
        for (i in 0 until selected.size - 1) {
            if (abs(selected[i + 1].startMs - selected[i].endMs) > TOLERANCE_MS) {
                return true
            }
        }
        return false
    }

    fun formatTimestampMs(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalTenths = safeMs / 100L
        val tenths = (totalTenths % 10L).toInt()
        val totalSec = totalTenths / 10L
        val secs = (totalSec % 60L).toInt()
        val mins = (totalSec / 60L).toInt()
        return String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths)
    }

    private fun nextSegmentId(existing: List<VideoSegmentClip>): String {
        val used = existing.map { it.id }.toSet()
        var idx = existing.size
        while ("seg_$idx" in used) {
            idx++
        }
        return "seg_$idx"
    }
}

/**
 * Handles thumbnail filmstrip extraction and Media3 Transformer multi-segment trim/merge export.
 */
object VideoSegmentEditor {

    suspend fun extractDurationMs(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context.applicationContext, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractThumbnails(
        context: Context,
        uri: Uri,
        durationMs: Long,
        count: Int = 8
    ): List<ImageBitmap> = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || count <= 0) return@withContext emptyList()
        val retriever = MediaMetadataRetriever()
        val out = ArrayList<ImageBitmap>(count)
        try {
            retriever.setDataSource(context.applicationContext, uri)
            val stepUs = (durationMs * 1000L) / count.coerceAtLeast(1)
            for (i in 0 until count) {
                val timeUs = (i * stepUs + stepUs / 2L).coerceAtMost((durationMs - 50L).coerceAtLeast(0L) * 1000L)
                val rawBmp: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    runCatching {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            96,
                            144
                        )
                    }.getOrNull()
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (rawBmp != null) {
                    val thumb = if (rawBmp.width > 120 || rawBmp.height > 180) {
                        Bitmap.createScaledBitmap(rawBmp, 96, 144, true).also {
                            if (it !== rawBmp) rawBmp.recycle()
                        }
                    } else {
                        rawBmp
                    }
                    out.add(thumb.asImageBitmap())
                }
            }
        } catch (_: Exception) {
            // Return whatever frames were extracted
        } finally {
            runCatching { retriever.release() }
        }
        out
    }

    @OptIn(UnstableApi::class)
    suspend fun exportSelectedSegments(
        context: Context,
        sourceUri: Uri,
        segments: List<VideoSegmentClip>,
        onProgress: (Int) -> Unit = {}
    ): Result<File> = runCatching {
        val appCtx = context.applicationContext
        val selected = VideoSegmentMath.selectedSegmentsInOrder(segments)
        require(selected.isNotEmpty()) { "No video segments selected" }

        val hasAudio = withContext(Dispatchers.IO) {
            probeHasAudio(appCtx, sourceUri)
        }

        val outDir = File(appCtx.cacheDir, "vyora_segments").apply { mkdirs() }
        val outputFile = File(outDir, "vyora_seg_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val editedItems = selected.map { seg ->
            val clippedItem = MediaItem.Builder()
                .setUri(sourceUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(seg.startMs.coerceAtLeast(0L))
                        .setEndPositionMs(
                            seg.endMs.coerceAtLeast(seg.startMs + VideoSegmentMath.MIN_SEGMENT_DURATION_MS)
                        )
                        .build()
                )
                .build()
            EditedMediaItem.Builder(clippedItem).apply {
                if (!hasAudio) setRemoveAudio(true)
            }.build()
        }

        val sequence = if (!hasAudio) {
            EditedMediaItemSequence.withVideoFrom(editedItems)
        } else {
            EditedMediaItemSequence.withAudioAndVideoFrom(editedItems)
        }
        val composition = Composition.Builder(listOf(sequence)).build()

        try {
            runTransformerOnMain(appCtx, composition, outputFile, onProgress)
            if (!outputFile.exists() || outputFile.length() < 1024L) {
                error("Merged segment output is empty")
            }
            outputFile
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            throw t
        }
    }

    private fun probeHasAudio(context: Context, uri: Uri): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val meta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            meta == null || meta.equals("yes", ignoreCase = true)
        } catch (_: Exception) {
            true
        } finally {
            runCatching { retriever.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformerOnMain(
        context: Context,
        composition: Composition,
        outputFile: File,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
        val mainHandler = Handler(Looper.getMainLooper())
        val progressHolder = ProgressHolder()

        suspendCancellableCoroutine<Unit> { cont ->
            var finished = false
            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder()
                        .setBitrate(VyoraVideoCompressor.DEFAULT_TARGET_BITRATE_BPS)
                        .build()
                )
                .setEnableFallback(true)
                .build()
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(comp: Composition, exportResult: ExportResult) {
                        finished = true
                        mainHandler.removeCallbacksAndMessages(null)
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        comp: Composition,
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
                        onProgress(progressHolder.progress.coerceIn(0, 100))
                    }
                    mainHandler.postDelayed(this, 180L)
                }
            }

            cont.invokeOnCancellation {
                finished = true
                mainHandler.removeCallbacks(poller)
                runCatching { transformer.cancel() }
            }

            transformer.start(composition, outputFile.absolutePath)
            mainHandler.postDelayed(poller, 180L)
        }
    }
}
