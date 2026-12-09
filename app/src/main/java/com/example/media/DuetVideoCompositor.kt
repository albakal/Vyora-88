package com.example.media

import android.content.Context
import android.media.MediaMetadataRetriever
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

enum class DuetLayoutMode(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    SIDE_BY_SIDE(
        key = "side_by_side",
        labelAr = "جنباً إلى جنب",
        labelEn = "Side by Side"
    ),
    TOP_BOTTOM(
        key = "top_bottom",
        labelAr = "أعلى وأسفل",
        labelEn = "Top & Bottom"
    );

    fun localizedLabel(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(key: String?): DuetLayoutMode =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: SIDE_BY_SIDE
    }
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

/**
 * Combines the user's newly recorded video clip with an existing creator video into a single
 * synchronized split-screen MP4 using Media3 Composition + VideoCompositorSettings.
 */
object DuetVideoCompositor {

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
        onProgress: (Int) -> Unit = {}
    ): Result<Uri> = runCatching {
        val appCtx = context.applicationContext
        val cleanSourceUrl = sourceVideoUrl.trim()
        require(cleanSourceUrl.isNotBlank()) { "Source duet video URL is missing" }

        val workDir = File(appCtx.cacheDir, "vyora_duets").apply { mkdirs() }
        val localSourceFile = File(workDir, "duet_src_${System.currentTimeMillis()}.mp4")
        val outputFile = File(workDir, "vyora_duet_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val sourceUri: Uri = if (cleanSourceUrl.startsWith("http://") || cleanSourceUrl.startsWith("https://")) {
            onProgress(4)
            downloadSourceVideo(cleanSourceUrl, localSourceFile) { dlPct ->
                onProgress((4 + dlPct * 0.24).toInt().coerceIn(4, 28))
            }
            Uri.fromFile(localSourceFile)
        } else {
            Uri.parse(cleanSourceUrl)
        }

        val recMeta = withContext(Dispatchers.IO) { probeClip(appCtx, recordedVideoUri) }
        val srcMeta = withContext(Dispatchers.IO) { probeClip(appCtx, sourceUri) }

        try {
            exportDuetComposition(
                context = appCtx,
                recordedUri = recordedVideoUri,
                recordedMeta = recMeta,
                sourceUri = sourceUri,
                sourceMeta = srcMeta,
                layoutMode = layoutMode,
                recordedVolume = recordedVolume,
                sourceVolume = sourceVolume,
                outputFile = outputFile,
                onProgress = { pct ->
                    onProgress((28 + pct * 0.72).toInt().coerceIn(28, 100))
                }
            )
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            if (outputFile.exists()) outputFile.delete()
            throw e
        } finally {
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
        recordedUri: Uri,
        recordedMeta: ClipMetadata,
        sourceUri: Uri,
        sourceMeta: ClipMetadata,
        layoutMode: DuetLayoutMode,
        recordedVolume: Float,
        sourceVolume: Float,
        outputFile: File,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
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
        val srcMediaItemBuilder = MediaItem.Builder().setUri(sourceUri)
        if (recordedMeta.durationMs > 500L && sourceMeta.durationMs > recordedMeta.durationMs + 250L) {
            srcMediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(0L)
                    .setEndPositionMs(recordedMeta.durationMs)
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

        val composition = Composition.Builder(listOf(recSequence, srcSequence))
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
