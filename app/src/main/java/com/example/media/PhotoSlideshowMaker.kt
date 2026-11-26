package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class SlideshowTransition(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val emoji: String
) {
    CROSSFADE("crossfade", "تلاشي ناعم", "Crossfade", "✨"),
    ZOOM_IN("zoom_in", "تكبير سينمائي", "Zoom In", "🔍"),
    SLIDE_LEFT("slide_left", "انزلاق جانبي", "Slide", "➡️"),
    KEN_BURNS_PAN("ken_burns", "حركة بانوراما", "Ken Burns", "🎞️"),
    FLASH_CUT("flash_cut", "انتقال وميض", "Flash Cut", "⚡");

    fun localizedLabel(isArabic: Boolean): String = if (isArabic) labelAr else labelEn
}

data class SlideFrameState(
    val currentIndex: Int,
    val nextIndex: Int,
    val slideLocalProgress: Float,
    val transitionProgress: Float
)

object PhotoSlideshowMaker {

    const val VIDEO_WIDTH = 720
    const val VIDEO_HEIGHT = 1280
    const val FPS = 24
    private const val TRANSITION_FRACTION = 0.28f

    fun computeTotalDurationMs(photoCount: Int, secondsPerPhoto: Float): Long {
        if (photoCount <= 0) return 0L
        val clampedSec = secondsPerPhoto.coerceIn(1.0f, 8.0f)
        return (photoCount * clampedSec * 1000f).roundToLong()
    }

    fun computeSlideFrameState(
        elapsedMs: Long,
        photoCount: Int,
        secondsPerPhoto: Float,
        transitionFraction: Float = TRANSITION_FRACTION
    ): SlideFrameState {
        if (photoCount <= 1) {
            return SlideFrameState(
                currentIndex = 0,
                nextIndex = 0,
                slideLocalProgress = 0f,
                transitionProgress = 0f
            )
        }
        val slideDurationMs = (secondsPerPhoto.coerceIn(1.0f, 8.0f) * 1000f).coerceAtLeast(500f)
        val totalMs = photoCount * slideDurationMs
        val clampedElapsed = elapsedMs.coerceAtLeast(0L).toFloat().coerceAtMost(totalMs - 1f)
        val idx = (clampedElapsed / slideDurationMs).toInt().coerceIn(0, photoCount - 1)
        val localProgress = ((clampedElapsed - idx * slideDurationMs) / slideDurationMs).coerceIn(0f, 1f)
        val nextIdx = if (idx < photoCount - 1) idx + 1 else idx

        val window = transitionFraction.coerceIn(0.05f, 0.45f)
        val startThreshold = 1f - window
        val transProgress = if (idx >= photoCount - 1 || localProgress <= startThreshold) {
            0f
        } else {
            ((localProgress - startThreshold) / window).coerceIn(0f, 1f)
        }

        return SlideFrameState(
            currentIndex = idx,
            nextIndex = nextIdx,
            slideLocalProgress = localProgress,
            transitionProgress = smoothStep(transProgress)
        )
    }

    fun smoothStep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    suspend fun generateSlideshowVideo(
        context: Context,
        photoUris: List<Uri>,
        secondsPerPhoto: Float,
        transition: SlideshowTransition,
        audioUrl: String,
        musicVolume: Float = 0.9f,
        onProgress: (Int) -> Unit = {}
    ): Result<Uri> = runCatching {
        require(photoUris.size >= 2) { "Select at least 2 photos" }
        val appCtx = context.applicationContext
        val slides = mutableListOf<Bitmap>()

        try {
            onProgress(4)
            // 1. Decode & fit all selected photos into 720x1280 portrait frames cleanly
            withContext(Dispatchers.IO) {
                photoUris.forEachIndexed { index, uri ->
                    coroutineContext.ensureActive()
                    val fitted = decodeAndFormatSlideBitmap(appCtx, uri, VIDEO_WIDTH, VIDEO_HEIGHT)
                        ?: error("Unable to load photo #${index + 1}")
                    slides.add(fitted)
                    val decodePct = 4 + (((index + 1).toFloat() / photoUris.size) * 14f).roundToInt()
                    onProgress(decodePct.coerceIn(4, 18))
                }
            }

            // 2. Encode smooth animated slideshow H.264 MP4 via MediaCodec + MediaMuxer
            val outDir = File(appCtx.cacheDir, "vyora_slideshows").apply { mkdirs() }
            val silentVideoFile = File(outDir, "slideshow_raw_${System.currentTimeMillis()}.mp4")
            if (silentVideoFile.exists()) silentVideoFile.delete()

            val hasAudio = audioUrl.trim().isNotBlank() && musicVolume > 0.01f
            val encodeProgressEnd = if (hasAudio) 72 else 98

            withContext(Dispatchers.Default) {
                encodeSlideshowToMp4(
                    slides = slides,
                    secondsPerPhoto = secondsPerPhoto.coerceIn(1.0f, 8.0f),
                    transition = transition,
                    outputFile = silentVideoFile
                ) { encodeFrac ->
                    val pct = 18 + (encodeFrac * (encodeProgressEnd - 18)).roundToInt()
                    onProgress(pct.coerceIn(18, encodeProgressEnd))
                }
            }

            // Free decoded slide bitmaps immediately before optional audio mixing
            slides.forEach { it.recycle() }
            slides.clear()

            // 3. Merge selected audio track if provided
            if (hasAudio) {
                val mixedResult = VideoAudioMixer.composeVideoIfNeeded(
                    context = appCtx,
                    inputVideoUri = Uri.fromFile(silentVideoFile),
                    filterPreset = FaceFilterPreset.NONE,
                    audioUrl = audioUrl.trim(),
                    originalVolume = 0f,
                    musicVolume = musicVolume,
                    onProgress = { mixPct ->
                        val mapped = encodeProgressEnd + ((mixPct / 100f) * (99 - encodeProgressEnd)).roundToInt()
                        onProgress(mapped.coerceIn(encodeProgressEnd, 99))
                    }
                )
                val finalUri = mixedResult.getOrThrow()
                if (finalUri != Uri.fromFile(silentVideoFile)) {
                    runCatching { silentVideoFile.delete() }
                }
                onProgress(100)
                finalUri
            } else {
                onProgress(100)
                Uri.fromFile(silentVideoFile)
            }
        } finally {
            slides.forEach { if (!it.isRecycled) it.recycle() }
            slides.clear()
        }
    }

    private fun decodeAndFormatSlideBitmap(
        context: Context,
        uri: Uri,
        targetW: Int,
        targetH: Int
    ): Bitmap? {
        val raw = decodeSampledExifBitmap(context, uri, targetW, targetH) ?: return null
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(12, 12, 20))

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val srcW = raw.width.toFloat().coerceAtLeast(1f)
        val srcH = raw.height.toFloat().coerceAtLeast(1f)
        val srcAspect = srcW / srcH
        val targetAspect = targetW.toFloat() / targetH.toFloat()

        if (abs(srcAspect - targetAspect) > 0.35f) {
            // Wide landscape photo: draw atmospheric darkened backdrop + sharp full-width centered foreground
            val bgScale = max(targetW / srcW, targetH / srcH) * 1.08f
            val bgW = srcW * bgScale
            val bgH = srcH * bgScale
            val bgLeft = (targetW - bgW) * 0.5f
            val bgTop = (targetH - bgH) * 0.5f
            paint.alpha = 110
            canvas.drawBitmap(raw, Rect(0, 0, raw.width, raw.height), RectF(bgLeft, bgTop, bgLeft + bgW, bgTop + bgH), paint)
            canvas.drawColor(Color.argb(120, 8, 8, 16))

            val fgScale = min(targetW / srcW, targetH / srcH)
            val fgW = srcW * fgScale
            val fgH = srcH * fgScale
            val fgLeft = (targetW - fgW) * 0.5f
            val fgTop = (targetH - fgH) * 0.5f
            paint.alpha = 255
            canvas.drawBitmap(raw, Rect(0, 0, raw.width, raw.height), RectF(fgLeft, fgTop, fgLeft + fgW, fgTop + fgH), paint)
        } else {
            // Portrait or near-portrait photo: sleek center-crop bleed
            val scale = max(targetW / srcW, targetH / srcH)
            val scaledW = srcW * scale
            val scaledH = srcH * scale
            val left = (targetW - scaledW) * 0.5f
            val top = (targetH - scaledH) * 0.5f
            paint.alpha = 255
            canvas.drawBitmap(raw, Rect(0, 0, raw.width, raw.height), RectF(left, top, left + scaledW, top + scaledH), paint)
        }
        raw.recycle()
        return out
    }

    private fun decodeSampledExifBitmap(
        context: Context,
        uri: Uri,
        reqW: Int,
        reqH: Int
    ): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var inSample = 1
        while ((boundsOpts.outHeight / inSample) > reqH * 2 || (boundsOpts.outWidth / inSample) > reqW * 2) {
            inSample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = inSample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val orientation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } else {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        }
        if (matrix.isIdentity) return decoded
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
            if (it !== decoded) decoded.recycle()
        }
    }

    private suspend fun encodeSlideshowToMp4(
        slides: List<Bitmap>,
        secondsPerPhoto: Float,
        transition: SlideshowTransition,
        outputFile: File,
        onFraction: (Float) -> Unit
    ) {
        val totalDurationMs = computeTotalDurationMs(slides.size, secondsPerPhoto)
        val totalFrames = max(FPS, ((totalDurationMs / 1000.0) * FPS).roundToInt())
        val frameDurationUs = 1_000_000L / FPS.toLong()

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, VIDEO_WIDTH, VIDEO_HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_400_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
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

            for (frameIdx in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val elapsedMs = ((frameIdx * 1000L) / FPS.toLong())
                val state = computeSlideFrameState(
                    elapsedMs = elapsedMs,
                    photoCount = slides.size,
                    secondsPerPhoto = secondsPerPhoto
                )
                val canvas = inputSurface.lockCanvas(null)
                try {
                    drawTransitionFrame(
                        canvas = canvas,
                        width = VIDEO_WIDTH.toFloat(),
                        height = VIDEO_HEIGHT.toFloat(),
                        current = slides[state.currentIndex],
                        next = slides[state.nextIndex],
                        state = state,
                        transition = transition,
                        paint = paint
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(endOfStream = false)
                if (frameIdx % 6 == 0 || frameIdx == totalFrames - 1) {
                    onFraction((frameIdx + 1).toFloat() / totalFrames.toFloat())
                }
            }

            drainEncoder(endOfStream = true)
        } finally {
            runCatching { inputSurface?.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }

    private fun drawTransitionFrame(
        canvas: Canvas,
        width: Float,
        height: Float,
        current: Bitmap,
        next: Bitmap,
        state: SlideFrameState,
        transition: SlideshowTransition,
        paint: Paint
    ) {
        canvas.drawColor(Color.BLACK)
        val t = state.transitionProgress
        val hasNext = state.nextIndex != state.currentIndex && t > 0.001f

        when (transition) {
            SlideshowTransition.CROSSFADE -> {
                paint.alpha = 255
                canvas.drawBitmap(current, 0f, 0f, paint)
                if (hasNext) {
                    paint.alpha = (t * 255f).roundToInt().coerceIn(0, 255)
                    canvas.drawBitmap(next, 0f, 0f, paint)
                }
            }
            SlideshowTransition.ZOOM_IN -> {
                val currScale = 1f + state.slideLocalProgress * 0.14f + t * 0.12f
                drawScaledBitmap(canvas, current, width, height, currScale, 0f, 255, paint)
                if (hasNext) {
                    val nextScale = 1.18f - t * 0.18f
                    drawScaledBitmap(canvas, next, width, height, nextScale, 0f, (t * 255f).roundToInt(), paint)
                }
            }
            SlideshowTransition.SLIDE_LEFT -> {
                if (!hasNext) {
                    paint.alpha = 255
                    canvas.drawBitmap(current, 0f, 0f, paint)
                } else {
                    val currOffsetX = -t * width
                    val nextOffsetX = (1f - t) * width
                    drawScaledBitmap(canvas, current, width, height, 1f, currOffsetX, 255, paint)
                    drawScaledBitmap(canvas, next, width, height, 1f, nextOffsetX, 255, paint)
                }
            }
            SlideshowTransition.KEN_BURNS_PAN -> {
                val dir = if (state.currentIndex % 2 == 0) 1f else -1f
                val panX = dir * (state.slideLocalProgress - 0.5f) * width * 0.08f
                drawScaledBitmap(canvas, current, width, height, 1.12f + state.slideLocalProgress * 0.06f, panX, 255, paint)
                if (hasNext) {
                    val nextDir = if (state.nextIndex % 2 == 0) 1f else -1f
                    val nextPanX = nextDir * (-0.5f) * width * 0.08f
                    drawScaledBitmap(canvas, next, width, height, 1.12f, nextPanX, (t * 255f).roundToInt(), paint)
                }
            }
            SlideshowTransition.FLASH_CUT -> {
                if (!hasNext) {
                    paint.alpha = 255
                    canvas.drawBitmap(current, 0f, 0f, paint)
                } else {
                    if (t < 0.5f) {
                        paint.alpha = 255
                        canvas.drawBitmap(current, 0f, 0f, paint)
                        val flashAlpha = ((t / 0.5f) * 235f).roundToInt().coerceIn(0, 235)
                        canvas.drawColor(Color.argb(flashAlpha, 255, 255, 255))
                    } else {
                        paint.alpha = 255
                        canvas.drawBitmap(next, 0f, 0f, paint)
                        val flashAlpha = (((1f - t) / 0.5f) * 235f).roundToInt().coerceIn(0, 235)
                        canvas.drawColor(Color.argb(flashAlpha, 255, 255, 255))
                    }
                }
            }
        }
        paint.alpha = 255
    }

    private fun drawScaledBitmap(
        canvas: Canvas,
        bmp: Bitmap,
        width: Float,
        height: Float,
        scale: Float,
        offsetX: Float,
        alpha: Int,
        paint: Paint
    ) {
        paint.alpha = alpha.coerceIn(0, 255)
        canvas.save()
        canvas.translate(offsetX, 0f)
        canvas.scale(scale, scale, width * 0.5f, height * 0.5f)
        canvas.drawBitmap(bmp, 0f, 0f, paint)
        canvas.restore()
    }
}
