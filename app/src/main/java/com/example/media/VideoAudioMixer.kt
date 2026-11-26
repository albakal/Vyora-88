package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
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
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/**
 * Media3 Transformer AudioProcessor that adjusts 16-bit PCM gain cleanly per track,
 * allowing independent mixing between Original Video Audio and Added Cloud/Local Audio.
 */
@UnstableApi
class GainAudioProcessor(private val gain: Float) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val outputBuffer = replaceOutputBuffer(remaining)
        val clampedGain = gain.coerceIn(0f, 2f)
        while (inputBuffer.remaining() >= 2) {
            val sample = inputBuffer.short.toInt()
            val scaled = (sample * clampedGain).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            outputBuffer.putShort(scaled)
        }
        if (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer)
        }
        outputBuffer.flip()
    }
}

/**
 * Composes Studio or uploaded videos with:
 * - Selected Beauty / Funny FaceFilterPreset rendered cleanly onto frames via Media3 OverlayEffect
 * - Selected Cloud/Local Audio track mixed and looped cleanly via Media3 Composition
 * - Independent Original Audio Volume and Music Volume levels
 */
object VideoAudioMixer {

    @OptIn(UnstableApi::class)
    suspend fun composeVideoIfNeeded(
        context: Context,
        inputVideoUri: Uri,
        filterPreset: FaceFilterPreset,
        audioUrl: String,
        originalVolume: Float,
        musicVolume: Float,
        beautyIntensity: Float = 0.72f,
        onProgress: (Int) -> Unit = {}
    ): Result<Uri> = runCatching {
        val appCtx = context.applicationContext
        val cleanAudioUrl = audioUrl.trim()
        val hasMusic = cleanAudioUrl.isNotBlank() && musicVolume > 0.01f
        val hasFilter = filterPreset != FaceFilterPreset.NONE
        val needsVolumeChange = originalVolume < 0.99f

        if (!hasMusic && !hasFilter && !needsVolumeChange) {
            return@runCatching inputVideoUri
        }

        // Download HTTPS cloud track to cache if needed before Media3 export
        val resolvedAudioUri: Uri? = if (hasMusic) {
            when {
                cleanAudioUrl.startsWith("http://") || cleanAudioUrl.startsWith("https://") -> {
                    val file = CloudAudioRepository.downloadAudioToCache(appCtx, cleanAudioUrl).getOrThrow()
                    Uri.fromFile(file)
                }
                else -> Uri.parse(cleanAudioUrl)
            }
        } else {
            null
        }

        // Probe video frame dimensions & whether original clip has audio
        val probe = withContext(Dispatchers.IO) {
            probeVideoAndDetectFace(appCtx, inputVideoUri, hasFilter)
        }

        val outDir = File(appCtx.cacheDir, "vyora_composed").apply { mkdirs() }
        val outputFile = File(outDir, "vyora_mix_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val filterBitmap: Bitmap? = if (hasFilter) {
            createFilterOverlayBitmap(
                width = probe.width.coerceIn(360, 1080),
                height = probe.height.coerceIn(640, 1920),
                preset = filterPreset,
                faces = probe.faces,
                beautyIntensity = beautyIntensity
            )
        } else {
            null
        }

        val needsDownscale = minOf(probe.width, probe.height) > VyoraVideoCompressor.DEFAULT_SHORT_SIDE_PX

        try {
            exportCompositionOnMain(
                context = appCtx,
                inputVideoUri = inputVideoUri,
                hasOriginalAudio = probe.hasAudio,
                originalVolume = originalVolume,
                musicUri = resolvedAudioUri,
                musicVolume = musicVolume,
                filterOverlayBitmap = filterBitmap,
                downscaleTo720p = needsDownscale,
                outputFile = outputFile,
                onProgress = onProgress
            )
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            if (outputFile.exists()) outputFile.delete()
            throw e
        } finally {
            filterBitmap?.recycle()
        }
    }

    private data class VideoProbeResult(
        val width: Int,
        val height: Int,
        val hasAudio: Boolean,
        val faces: List<NormalizedFaceLandmarks>
    )

    private suspend fun probeVideoAndDetectFace(
        context: Context,
        uri: Uri,
        detectFace: Boolean
    ): VideoProbeResult {
        var width = 720
        var height = 1280
        var hasAudio = true
        var faces: List<NormalizedFaceLandmarks> = emptyList()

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
            val audioMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            hasAudio = audioMeta == null || audioMeta.equals("yes", ignoreCase = true)

            if (detectFace) {
                val frame = retriever.getFrameAtTime(450_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    faces = FaceFilterProcessor.detectFacesInBitmap(frame, mirrorX = false)
                    frame.recycle()
                }
            }
        } catch (_: Exception) {
            // Fall back to portrait defaults
        } finally {
            runCatching { retriever.release() }
        }
        return VideoProbeResult(width = width, height = height, hasAudio = hasAudio, faces = faces)
    }

    private fun createFilterOverlayBitmap(
        width: Int,
        height: Int,
        preset: FaceFilterPreset,
        faces: List<NormalizedFaceLandmarks>,
        beautyIntensity: Float = 0.72f
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        FaceFilterProcessor.drawFilterOnCanvas(
            canvas = canvas,
            width = width.toFloat(),
            height = height.toFloat(),
            preset = preset,
            faces = faces,
            scaleMode = ViewportScaleMode.EXACT_FRAME,
            beautyIntensity = beautyIntensity,
            animTimeSec = 0.65f
        )
        return bmp
    }

    @OptIn(UnstableApi::class)
    private suspend fun exportCompositionOnMain(
        context: Context,
        inputVideoUri: Uri,
        hasOriginalAudio: Boolean,
        originalVolume: Float,
        musicUri: Uri?,
        musicVolume: Float,
        filterOverlayBitmap: Bitmap?,
        downscaleTo720p: Boolean,
        outputFile: File,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
        val videoEffects = buildList {
            if (downscaleTo720p) {
                add(Presentation.createForShortSide(VyoraVideoCompressor.DEFAULT_SHORT_SIDE_PX))
            }
            if (filterOverlayBitmap != null) {
                val settings = StaticOverlaySettings.Builder()
                    .setOverlayFrameAnchor(0f, 0f)
                    .setBackgroundFrameAnchor(0f, 0f)
                    .build()
                add(OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(filterOverlayBitmap, settings))))
            }
        }

        val removeOriginalAudio = !hasOriginalAudio || originalVolume <= 0.01f
        val videoAudioProcessors = if (!removeOriginalAudio && originalVolume < 0.99f) {
            listOf(GainAudioProcessor(originalVolume))
        } else {
            emptyList()
        }

        val videoItemBuilder = EditedMediaItem.Builder(MediaItem.fromUri(inputVideoUri))
            .setEffects(Effects(videoAudioProcessors, videoEffects))
        if (removeOriginalAudio) {
            videoItemBuilder.setRemoveAudio(true)
        }
        val editedVideoItem = videoItemBuilder.build()

        val videoSequence = if (removeOriginalAudio) {
            EditedMediaItemSequence.withVideoFrom(listOf(editedVideoItem))
        } else {
            EditedMediaItemSequence.withAudioAndVideoFrom(listOf(editedVideoItem))
        }

        val sequences = mutableListOf(videoSequence)
        if (musicUri != null && musicVolume > 0.01f) {
            val musicProcessors = if (musicVolume < 0.99f) {
                listOf(GainAudioProcessor(musicVolume))
            } else {
                emptyList()
            }
            val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(musicUri))
                .setRemoveVideo(true)
                .setEffects(Effects(musicProcessors, emptyList()))
                .build()
            val musicSeq = EditedMediaItemSequence.withAudioFrom(listOf(musicItem))
                .buildUpon()
                .setIsLooping(true)
                .build()
            sequences.add(musicSeq)
        }

        val composition = Composition.Builder(sequences).build()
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
