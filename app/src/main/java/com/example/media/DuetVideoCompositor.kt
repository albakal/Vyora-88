package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class DuetLayoutMode(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    SIDE_BY_SIDE(
        key = "side_by_side",
        labelAr = "بالعرض (جنباً إلى جنب)",
        labelEn = "Side by Side"
    ),
    TOP_BOTTOM(
        key = "top_bottom",
        labelAr = "بالطول (أعلى وأسفل)",
        labelEn = "Top & Bottom"
    );

    fun localizedLabel(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(key: String?): DuetLayoutMode =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: SIDE_BY_SIDE
    }
}

sealed interface DuetGuestTimelineEvent {
    val durationMs: Long

    data class Play(val startMs: Long, val endMs: Long) : DuetGuestTimelineEvent {
        override val durationMs: Long
            get() = (endMs - startMs).coerceAtLeast(0L)
    }

    data class Freeze(val frameMs: Long, override val durationMs: Long) : DuetGuestTimelineEvent
}

data class DuetCellSpec(
    val canvasWidth: Int,
    val canvasHeight: Int,
    val cellWidth: Int,
    val cellHeight: Int,
    val primaryAnchorX: Float,
    val primaryAnchorY: Float,
    val secondaryAnchorX: Float,
    val secondaryAnchorY: Float
)

object DuetLayoutMath {
    const val OUTPUT_WIDTH = 720
    const val OUTPUT_HEIGHT = 1280

    fun computeCellSpec(mode: DuetLayoutMode): DuetCellSpec {
        return when (mode) {
            DuetLayoutMode.SIDE_BY_SIDE -> DuetCellSpec(
                canvasWidth = OUTPUT_WIDTH,
                canvasHeight = OUTPUT_HEIGHT,
                cellWidth = OUTPUT_WIDTH / 2,
                cellHeight = OUTPUT_HEIGHT,
                primaryAnchorX = -0.5f,
                primaryAnchorY = 0f,
                secondaryAnchorX = 0.5f,
                secondaryAnchorY = 0f
            )
            DuetLayoutMode.TOP_BOTTOM -> DuetCellSpec(
                canvasWidth = OUTPUT_WIDTH,
                canvasHeight = OUTPUT_HEIGHT,
                cellWidth = OUTPUT_WIDTH,
                cellHeight = OUTPUT_HEIGHT / 2,
                primaryAnchorX = 0f,
                primaryAnchorY = 0.5f,
                secondaryAnchorX = 0f,
                secondaryAnchorY = -0.5f
            )
        }
    }
}

object DuetTimelinePlanner {
    private const val MIN_SEGMENT_MS = 120L

    /**
     * Normalizes recorded guest play/freeze events so total timeline matches [targetDurationMs]
     * cleanly, adjacent continuous play or close freeze ranges are coalesced, and play bounds stay
     * inside [0, sourceDurationMs].
     */
    fun normalize(
        rawEvents: List<DuetGuestTimelineEvent>,
        targetDurationMs: Long,
        sourceDurationMs: Long
    ): List<DuetGuestTimelineEvent> {
        if (rawEvents.isEmpty()) return emptyList()
        val maxSrc = sourceDurationMs.coerceAtLeast(MIN_SEGMENT_MS)

        val cleaned = mutableListOf<DuetGuestTimelineEvent>()
        rawEvents.forEach { raw ->
            when (raw) {
                is DuetGuestTimelineEvent.Play -> {
                    val start = raw.startMs.coerceIn(0L, (maxSrc - MIN_SEGMENT_MS).coerceAtLeast(0L))
                    val end = raw.endMs.coerceIn(start, maxSrc)
                    val seg = DuetGuestTimelineEvent.Play(start, end)
                    if (seg.durationMs >= MIN_SEGMENT_MS) {
                        val last = cleaned.lastOrNull()
                        if (last is DuetGuestTimelineEvent.Play && abs(last.endMs - seg.startMs) <= 80L) {
                            cleaned[cleaned.lastIndex] = DuetGuestTimelineEvent.Play(last.startMs, seg.endMs)
                        } else {
                            cleaned.add(seg)
                        }
                    }
                }
                is DuetGuestTimelineEvent.Freeze -> {
                    if (raw.durationMs >= MIN_SEGMENT_MS) {
                        val clampedFrame = raw.frameMs.coerceIn(0L, (maxSrc - 1L).coerceAtLeast(0L))
                        val last = cleaned.lastOrNull()
                        if (last is DuetGuestTimelineEvent.Freeze && abs(last.frameMs - clampedFrame) <= 200L) {
                            cleaned[cleaned.lastIndex] = last.copy(durationMs = last.durationMs + raw.durationMs)
                        } else {
                            cleaned.add(DuetGuestTimelineEvent.Freeze(clampedFrame, raw.durationMs))
                        }
                    }
                }
            }
        }
        if (cleaned.isEmpty()) return emptyList()

        val target = targetDurationMs.coerceAtLeast(MIN_SEGMENT_MS)
        val total = cleaned.sumOf { it.durationMs }
        if (total < target - 150L) {
            val missing = target - total
            when (val last = cleaned.last()) {
                is DuetGuestTimelineEvent.Freeze -> {
                    cleaned[cleaned.lastIndex] = last.copy(durationMs = last.durationMs + missing)
                }
                is DuetGuestTimelineEvent.Play -> {
                    cleaned.add(DuetGuestTimelineEvent.Freeze(frameMs = last.endMs, durationMs = missing))
                }
            }
        } else if (total > target + 200L) {
            val trimmed = mutableListOf<DuetGuestTimelineEvent>()
            var remaining = target
            for (seg in cleaned) {
                if (remaining < MIN_SEGMENT_MS) break
                val dur = seg.durationMs
                if (dur <= remaining) {
                    trimmed.add(seg)
                    remaining -= dur
                } else {
                    when (seg) {
                        is DuetGuestTimelineEvent.Play -> {
                            trimmed.add(DuetGuestTimelineEvent.Play(seg.startMs, seg.startMs + remaining))
                        }
                        is DuetGuestTimelineEvent.Freeze -> {
                            trimmed.add(DuetGuestTimelineEvent.Freeze(seg.frameMs, remaining))
                        }
                    }
                    remaining = 0L
                    break
                }
            }
            if (trimmed.isNotEmpty()) return trimmed
        }
        return cleaned
    }

    fun hasFreezeOrCustomSeek(events: List<DuetGuestTimelineEvent>): Boolean {
        if (events.isEmpty()) return false
        if (events.any { it is DuetGuestTimelineEvent.Freeze }) return true
        val first = events.first()
        return first is DuetGuestTimelineEvent.Play && first.startMs > 250L || events.size > 1
    }
}

/**
 * Combines the user's newly recorded video clip with an existing creator video into a single
 * synchronized 50/50 split-screen MP4 using Media3 Composition + VideoCompositorSettings,
 * preserving independent guest Play/Pause freeze timeline intervals.
 */
object DuetVideoCompositor {

    private const val FREEZE_FPS = 24

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(75, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private data class ClipMetadata(
        val durationMs: Long,
        val hasAudio: Boolean
    )

    @OptIn(UnstableApi::class)
    suspend fun composeSplitScreen(
        context: Context,
        recordedVideoUri: Uri,
        sourceVideoUrl: String,
        layoutMode: DuetLayoutMode = DuetLayoutMode.SIDE_BY_SIDE,
        recordedVolume: Float = 1.0f,
        sourceVolume: Float = 0.85f,
        guestTimeline: List<DuetGuestTimelineEvent> = emptyList(),
        onProgress: (Int) -> Unit = {}
    ): Result<Uri> = runCatching {
        val appCtx = context.applicationContext
        val cleanSourceUrl = sourceVideoUrl.trim()
        require(cleanSourceUrl.isNotBlank()) { "Source duet video URL is missing" }

        val workDir = File(appCtx.cacheDir, "vyora_duets").apply { mkdirs() }
        val localSourceFile = File(workDir, "duet_src_${System.currentTimeMillis()}.mp4")
        val outputFile = File(workDir, "vyora_duet_${System.currentTimeMillis()}.mp4")
        val tempFreezeFiles = mutableListOf<File>()
        if (outputFile.exists()) outputFile.delete()

        val sourceUri: Uri = if (cleanSourceUrl.startsWith("http://") || cleanSourceUrl.startsWith("https://")) {
            onProgress(4)
            downloadSourceVideo(cleanSourceUrl, localSourceFile) { dlPct ->
                onProgress((4 + dlPct * 0.22).toInt().coerceIn(4, 26))
            }
            Uri.fromFile(localSourceFile)
        } else {
            Uri.parse(cleanSourceUrl)
        }

        val recMeta = withContext(Dispatchers.IO) { probeClip(appCtx, recordedVideoUri) }
        val srcMeta = withContext(Dispatchers.IO) { probeClip(appCtx, sourceUri) }

        val targetRecMs = recMeta.durationMs.takeIf { it > 0L } ?: 0L
        val normalizedTimeline = if (guestTimeline.isNotEmpty() && targetRecMs > 0L) {
            DuetTimelinePlanner.normalize(
                rawEvents = guestTimeline,
                targetDurationMs = targetRecMs,
                sourceDurationMs = srcMeta.durationMs
            )
        } else {
            emptyList()
        }

        try {
            exportDuetComposition(
                context = appCtx,
                workDir = workDir,
                tempFiles = tempFreezeFiles,
                recordedUri = recordedVideoUri,
                recordedMeta = recMeta,
                sourceUri = sourceUri,
                sourceMeta = srcMeta,
                layoutMode = layoutMode,
                recordedVolume = recordedVolume,
                sourceVolume = sourceVolume,
                timeline = normalizedTimeline,
                outputFile = outputFile,
                onProgress = { pct ->
                    onProgress((26 + pct * 0.74).toInt().coerceIn(26, 100))
                }
            )
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            if (outputFile.exists()) outputFile.delete()
            throw e
        } finally {
            tempFreezeFiles.forEach { file ->
                if (file.exists()) runCatching { file.delete() }
            }
            if (localSourceFile.exists()) {
                runCatching { localSourceFile.delete() }
            }
        }
    }

    private suspend fun downloadSourceVideo(
        url: String,
        destFile: File,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Failed to fetch duet video (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IllegalStateException("Empty duet video response")
            val total = body.contentLength().coerceAtLeast(1L)
            body.byteStream().use { input ->
                FileOutputStream(destFile).use { out ->
                    val buf = ByteArray(32 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        copied += read
                        if (total > 1L) {
                            onProgress(((copied.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100))
                        }
                    }
                    out.flush()
                }
            }
        }
    }

    private fun probeClip(context: Context, uri: Uri): ClipMetadata {
        var durationMs = 0L
        var hasAudio = true
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val audioMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            hasAudio = audioMeta == null || audioMeta.equals("yes", ignoreCase = true)
        } catch (_: Exception) {
            // Best-effort defaults
        } finally {
            runCatching { retriever.release() }
        }
        return ClipMetadata(durationMs = durationMs, hasAudio = hasAudio)
    }

    @OptIn(UnstableApi::class)
    private suspend fun exportDuetComposition(
        context: Context,
        workDir: File,
        tempFiles: MutableList<File>,
        recordedUri: Uri,
        recordedMeta: ClipMetadata,
        sourceUri: Uri,
        sourceMeta: ClipMetadata,
        layoutMode: DuetLayoutMode,
        recordedVolume: Float,
        sourceVolume: Float,
        timeline: List<DuetGuestTimelineEvent>,
        outputFile: File,
        onProgress: (Int) -> Unit
    ) {
        val spec = DuetLayoutMath.computeCellSpec(layoutMode)
        val cellEffect = Presentation.createForWidthAndHeight(
            spec.cellWidth,
            spec.cellHeight,
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        )

        val removeRecAudio = !recordedMeta.hasAudio || recordedVolume <= 0.01f
        val recAudioProcessors = if (!removeRecAudio && recordedVolume < 0.99f) {
            listOf(GainAudioProcessor(recordedVolume))
        } else {
            emptyList()
        }
        val recBuilder = EditedMediaItem.Builder(MediaItem.fromUri(recordedUri))
            .setEffects(Effects(recAudioProcessors, listOf(cellEffect)))
        if (removeRecAudio) {
            recBuilder.setRemoveAudio(true)
        }
        val recEdited = recBuilder.build()
        val recSequence = if (removeRecAudio) {
            EditedMediaItemSequence.withVideoFrom(listOf(recEdited))
        } else {
            EditedMediaItemSequence.withAudioAndVideoFrom(listOf(recEdited))
        }

        val removeSrcAudio = !sourceMeta.hasAudio || sourceVolume <= 0.01f
        val srcAudioProcessors = if (!removeSrcAudio && sourceVolume < 0.99f) {
            listOf(GainAudioProcessor(sourceVolume))
        } else {
            emptyList()
        }

        val sequences = mutableListOf(recSequence)

        if (DuetTimelinePlanner.hasFreezeOrCustomSeek(timeline)) {
            val videoItems = mutableListOf<EditedMediaItem>()
            val audioItems = mutableListOf<EditedMediaItem>()

            withContext(Dispatchers.Default) {
                timeline.forEachIndexed { idx, segment ->
                    when (segment) {
                        is DuetGuestTimelineEvent.Play -> {
                            val clipped = MediaItem.Builder()
                                .setUri(sourceUri)
                                .setClippingConfiguration(
                                    MediaItem.ClippingConfiguration.Builder()
                                        .setStartPositionMs(segment.startMs)
                                        .setEndPositionMs(segment.endMs)
                                        .build()
                                )
                                .build()
                            videoItems.add(
                                EditedMediaItem.Builder(clipped)
                                    .setRemoveAudio(true)
                                    .setEffects(Effects(emptyList(), listOf(cellEffect)))
                                    .build()
                            )
                            if (!removeSrcAudio) {
                                audioItems.add(
                                    EditedMediaItem.Builder(clipped)
                                        .setRemoveVideo(true)
                                        .setEffects(Effects(srcAudioProcessors, emptyList()))
                                        .build()
                                )
                            }
                        }
                        is DuetGuestTimelineEvent.Freeze -> {
                            val freezeMp4 = File(workDir, "duet_freeze_${System.currentTimeMillis()}_$idx.mp4")
                            tempFiles.add(freezeMp4)
                            encodeFreezeFrameMp4(
                                context = context,
                                sourceUri = sourceUri,
                                frameMs = segment.frameMs,
                                durationMs = segment.durationMs,
                                width = spec.cellWidth,
                                height = spec.cellHeight,
                                outputFile = freezeMp4
                            )
                            videoItems.add(
                                EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(freezeMp4)))
                                    .setRemoveAudio(true)
                                    .setEffects(Effects(emptyList(), listOf(cellEffect)))
                                    .build()
                            )
                            if (!removeSrcAudio) {
                                val silentWav = File(workDir, "duet_silence_${System.currentTimeMillis()}_$idx.wav")
                                tempFiles.add(silentWav)
                                writeSilentWav(silentWav, segment.durationMs)
                                audioItems.add(
                                    EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(silentWav)))
                                        .setRemoveVideo(true)
                                        .build()
                                )
                            }
                        }
                    }
                }
            }

            if (videoItems.isNotEmpty()) {
                sequences.add(EditedMediaItemSequence.withVideoFrom(videoItems))
                if (!removeSrcAudio && audioItems.isNotEmpty()) {
                    sequences.add(EditedMediaItemSequence.withAudioFrom(audioItems))
                }
            }
        }

        if (sequences.size == 1) {
            val srcMediaItemBuilder = MediaItem.Builder().setUri(sourceUri)
            val clipEndMs = when {
                recordedMeta.durationMs > 500L && sourceMeta.durationMs > recordedMeta.durationMs + 250L -> recordedMeta.durationMs
                else -> -1L
            }
            if (clipEndMs > 0L) {
                srcMediaItemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(0L)
                        .setEndPositionMs(clipEndMs)
                        .build()
                )
            }
            val srcBuilder = EditedMediaItem.Builder(srcMediaItemBuilder.build())
                .setEffects(Effects(srcAudioProcessors, listOf(cellEffect)))
            if (removeSrcAudio) {
                srcBuilder.setRemoveAudio(true)
            }
            val srcEdited = srcBuilder.build()
            val shouldLoopSource = recordedMeta.durationMs > 0L &&
                sourceMeta.durationMs in 500L until recordedMeta.durationMs
            val srcSequence = if (removeSrcAudio) {
                EditedMediaItemSequence.withVideoFrom(listOf(srcEdited))
            } else {
                EditedMediaItemSequence.withAudioAndVideoFrom(listOf(srcEdited))
            }.let { seq ->
                if (shouldLoopSource) seq.buildUpon().setIsLooping(true).build() else seq
            }
            sequences.add(srcSequence)
        }

        withContext(Dispatchers.Main) {
            val compositorSettings = object : VideoCompositorSettings {
                override fun getOutputSize(inputSizes: MutableList<Size>): Size {
                    return Size(spec.canvasWidth, spec.canvasHeight)
                }

                override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
                    val anchorX = if (inputId == 0) spec.primaryAnchorX else spec.secondaryAnchorX
                    val anchorY = if (inputId == 0) spec.primaryAnchorY else spec.secondaryAnchorY
                    return StaticOverlaySettings.Builder()
                        .setScale(1f, 1f)
                        .setOverlayFrameAnchor(0f, 0f)
                        .setBackgroundFrameAnchor(anchorX, anchorY)
                        .build()
                }
            }

            val composition = Composition.Builder(sequences)
                .setVideoCompositorSettings(compositorSettings)
                .build()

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

    private fun encodeFreezeFrameMp4(
        context: Context,
        sourceUri: Uri,
        frameMs: Long,
        durationMs: Long,
        width: Int,
        height: Int,
        outputFile: File
    ) {
        val rawBmp = extractScaledFrameBitmap(context, sourceUri, frameMs, width, height)
        val totalFrames = max(3, ((durationMs / 1000.0) * FREEZE_FPS).roundToInt())
        val frameDurationUs = 1_000_000L / FREEZE_FPS.toLong()

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 1_800_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FREEZE_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var trackIndex = -1
        var inputSurface: android.view.Surface? = null

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            var emittedCount = 0L
            var lastWrittenPtsUs = -1L

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                while (true) {
                    val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (muxerStarted) error("MediaMuxer format changed twice")
                        trackIndex = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    } else if (outputIndex >= 0) {
                        val encodedBuffer = encoder.getOutputBuffer(outputIndex)
                        if (encodedBuffer != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted
                        ) {
                            val expectedPtsUs = emittedCount * frameDurationUs
                            val safePtsUs = max(lastWrittenPtsUs + 1L, expectedPtsUs)
                            bufferInfo.presentationTimeUs = safePtsUs
                            lastWrittenPtsUs = safePtsUs
                            emittedCount += 1L
                            encodedBuffer.position(bufferInfo.offset)
                            encodedBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedBuffer, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            for (i in 0 until totalFrames) {
                val canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawColor(Color.BLACK)
                    canvas.drawBitmap(rawBmp, 0f, 0f, paint)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(endOfStream = false)
            }
            drainEncoder(endOfStream = true)
        } finally {
            runCatching { rawBmp.recycle() }
            runCatching { inputSurface?.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun extractScaledFrameBitmap(
        context: Context,
        sourceUri: Uri,
        frameMs: Long,
        targetW: Int,
        targetH: Int
    ): Bitmap {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)
        val retriever = MediaMetadataRetriever()
        var decoded: Bitmap? = null
        try {
            retriever.setDataSource(context, sourceUri)
            val us = frameMs.coerceAtLeast(0L) * 1000L
            decoded = retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (decoded != null) {
                val srcW = decoded.width.toFloat().coerceAtLeast(1f)
                val srcH = decoded.height.toFloat().coerceAtLeast(1f)
                val scale = max(targetW / srcW, targetH / srcH)
                val drawW = srcW * scale
                val drawH = srcH * scale
                val left = (targetW - drawW) * 0.5f
                val top = (targetH - drawH) * 0.5f
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(
                    decoded,
                    Rect(0, 0, decoded.width, decoded.height),
                    RectF(left, top, left + drawW, top + drawH),
                    paint
                )
            }
        } catch (_: Exception) {
            // Fall back to black freeze frame cleanly if frame decode fails
        } finally {
            runCatching { decoded?.recycle() }
            runCatching { retriever.release() }
        }
        return out
    }

    private fun writeSilentWav(destFile: File, durationMs: Long) {
        val sampleRate = 44_100
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val totalSamples = max(4410, ((durationMs.coerceAtLeast(100L) * sampleRate) / 1000L).toInt())
        val dataSize = totalSamples * channels * (bitsPerSample / 8)
        val chunkSize = 36 + dataSize

        FileOutputStream(destFile).use { out ->
            val header = ByteArray(44)
            // "RIFF"
            header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
            putIntLE(header, 4, chunkSize)
            // "WAVEfmt "
            header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
            header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
            putIntLE(header, 16, 16) // PCM chunk size
            putShortLE(header, 20, 1) // PCM format
            putShortLE(header, 22, channels.toShort())
            putIntLE(header, 24, sampleRate)
            putIntLE(header, 28, byteRate)
            putShortLE(header, 32, (channels * bitsPerSample / 8).toShort())
            putShortLE(header, 34, bitsPerSample.toShort())
            // "data"
            header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
            putIntLE(header, 40, dataSize)
            out.write(header)

            val zeros = ByteArray(8192)
            var remaining = dataSize
            while (remaining > 0) {
                val writeLen = minOf(remaining, zeros.size)
                out.write(zeros, 0, writeLen)
                remaining -= writeLen
            }
            out.flush()
        }
    }

    private fun putIntLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun putShortLE(buf: ByteArray, offset: Int, value: Short) {
        val v = value.toInt()
        buf[offset] = (v and 0xFF).toByte()
        buf[offset + 1] = ((v ushr 8) and 0xFF).toByte()
    }
}
