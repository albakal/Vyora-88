package com.example.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.R
import com.example.data.model.VideoPost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.sin

data class DownloadedVideoResult(
    val galleryUri: Uri,
    val shareContentUri: Uri,
    val localFilePath: String,
    val sourceVideo: VideoPost
)

/**
 * Downloads videos from CDN/Cloud storage, renders a TikTok-style "VIORA – فيورا" perimeter
 * watermark onto video frames, appends a branded "VIORA – فيورا" outro sequence via Media3
 * Transformer, saves cleanly to Movies/VYORA via scoped MediaStore, and exposes a FileProvider
 * share URI for WhatsApp, Facebook Stories, system share sheets, and VYORA Stories.
 */
object VideoWatermarkDownloader {

    private const val TAG = "VideoWatermarkDownloader"
    private const val OUTRO_WIDTH = 720
    private const val OUTRO_HEIGHT = 1280
    private const val OUTRO_LANDSCAPE_WIDTH = 1280
    private const val OUTRO_LANDSCAPE_HEIGHT = 720
    private const val OUTRO_FPS = 24
    private const val OUTRO_FRAMES = 48 // 2.0s branded outro with signature VYORA music

    private data class VideoProbeInfo(
        val width: Int,
        val height: Int,
        val hasAudio: Boolean
    )

    private val downloadClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun isValidExportedVideoFile(file: File): Boolean =
        file.exists() && file.isFile && file.length() > 1024L

    fun createVyoraWatermarkBitmap(context: Context, creatorUsername: String): Bitmap {
        val width = 520
        val height = 152
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val pillRect = RectF(6f, 6f, (width - 6).toFloat(), (height - 6).toFloat())
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(158, 10, 14, 30)
        }
        canvas.drawRoundRect(pillRect, 36f, 36f, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.rgb(34, 211, 238), Color.rgb(124, 58, 237), Color.rgb(236, 72, 153)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(pillRect, 36f, 36f, borderPaint)

        val iconSize = 96
        val iconLeft = 22f
        val iconTop = (height - iconSize) / 2f
        runCatching {
            val rawLogo = BitmapFactory.decodeResource(context.resources, R.drawable.vyora_launcher_icon_1794514715665)
            if (rawLogo != null) {
                val scaled = Bitmap.createScaledBitmap(rawLogo, iconSize, iconSize, true)
                canvas.save()
                val clipPath = android.graphics.Path().apply {
                    addRoundRect(
                        RectF(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize),
                        24f,
                        24f,
                        android.graphics.Path.Direction.CW
                    )
                }
                canvas.clipPath(clipPath)
                canvas.drawBitmap(scaled, iconLeft, iconTop, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.restore()
                if (scaled !== rawLogo) scaled.recycle()
                rawLogo.recycle()
            }
        }

        val textStartX = iconLeft + iconSize + 18f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            letterSpacing = 0.04f
        }
        canvas.drawText("VIORA – فيورا", textStartX, 66f, titlePaint)

        val handle = "@${creatorUsername.ifBlank { "vyora" }.take(22)}"
        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(103, 232, 249)
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(handle, textStartX, 110f, handlePaint)

        return bmp
    }

    @OptIn(UnstableApi::class)
    suspend fun downloadWithWatermark(
        context: Context,
        video: VideoPost,
        onProgress: (Int) -> Unit = {}
    ): Result<DownloadedVideoResult> = runCatching {
        val appCtx = context.applicationContext
        require(video.videoUrl.startsWith("http")) { "Invalid video URL" }

        val cacheDir = File(appCtx.cacheDir, "vyora_downloads").apply { mkdirs() }
        val shareDir = File(appCtx.cacheDir, "vyora_shared_videos").apply { mkdirs() }
        pruneOldFiles(shareDir, maxAgeMs = 30L * 60L * 1000L)

        val safeId = video.id.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "${System.currentTimeMillis()}" }
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "raw_$safeId.mp4")
        val outroFile = File(cacheDir, "outro_${safeId}_$stamp.mp4")
        val shareFile = File(shareDir, "VIORA_${safeId}_$stamp.mp4")
        if (shareFile.exists()) shareFile.delete()

        onProgress(5)
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(video.videoUrl).get().build()
            downloadClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                val body = resp.body ?: throw IllegalStateException("Empty video response")
                val totalLen = body.contentLength().coerceAtLeast(1L)
                body.byteStream().use { input ->
                    FileOutputStream(inputFile).use { out ->
                        val buffer = ByteArray(32 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            copied += read
                            if (totalLen > 1L) {
                                val pct = ((copied.toDouble() / totalLen.toDouble()) * 36.0).toInt().coerceIn(5, 41)
                                onProgress(pct)
                            }
                        }
                        out.flush()
                    }
                }
            }
        }

        onProgress(44)
        val result = exportPreparedInputWithWatermarkAndOutro(
            appCtx = appCtx,
            inputFile = inputFile,
            creatorUsername = video.creatorUsername,
            displayNamePrefix = "VIORA_${safeId}_$stamp",
            sourceVideo = video,
            progressStart = 44,
            onProgress = onProgress,
            deleteInputOnFinish = true
        )
        onProgress(100)
        result
    }

    /**
     * Exports an already-rendered local MP4 (such as a Montage video) to Movies/VYORA
     * with the "VIORA – فيورا" perimeter watermark and the branded VYORA logo outro with music.
     */
    @OptIn(UnstableApi::class)
    suspend fun exportLocalFileWithWatermarkAndOutro(
        context: Context,
        sourceFile: File,
        creatorUsername: String,
        displayTitle: String,
        onProgress: (Int) -> Unit = {}
    ): Result<Uri> = runCatching {
        val appCtx = context.applicationContext
        require(isValidExportedVideoFile(sourceFile)) { "ملف الفيديو غير موجود" }
        val safeTitle = displayTitle.trim()
            .replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_-]"), "_")
            .take(40)
            .ifBlank { "VYORA_Montage" }
        val stamp = System.currentTimeMillis()
        onProgress(10)
        val exported = exportPreparedInputWithWatermarkAndOutro(
            appCtx = appCtx,
            inputFile = sourceFile,
            creatorUsername = creatorUsername,
            displayNamePrefix = "${safeTitle}_$stamp",
            sourceVideo = VideoPost(id = safeTitle, creatorUsername = creatorUsername),
            progressStart = 12,
            onProgress = onProgress,
            deleteInputOnFinish = false
        )
        onProgress(100)
        exported.galleryUri
    }

    @OptIn(UnstableApi::class)
    private suspend fun exportPreparedInputWithWatermarkAndOutro(
        appCtx: Context,
        inputFile: File,
        creatorUsername: String,
        displayNamePrefix: String,
        sourceVideo: VideoPost,
        progressStart: Int,
        onProgress: (Int) -> Unit,
        deleteInputOnFinish: Boolean
    ): DownloadedVideoResult {
        val cacheDir = File(appCtx.cacheDir, "vyora_downloads").apply { mkdirs() }
        val shareDir = File(appCtx.cacheDir, "vyora_shared_videos").apply { mkdirs() }
        pruneOldFiles(shareDir, maxAgeMs = 30L * 60L * 1000L)

        val stamp = System.currentTimeMillis()
        val outroFile = File(cacheDir, "outro_$stamp.mp4")
        val shareFile = File(shareDir, "$displayNamePrefix.mp4")
        if (shareFile.exists()) shareFile.delete()

        val probe = withContext(Dispatchers.IO) { probeVideoInfo(inputFile) }
        val isLandscape = probe.width > probe.height
        val outroW = if (isLandscape) OUTRO_LANDSCAPE_WIDTH else OUTRO_WIDTH
        val outroH = if (isLandscape) OUTRO_LANDSCAPE_HEIGHT else OUTRO_HEIGHT

        val watermarkBmp = createVyoraWatermarkBitmap(appCtx, creatorUsername)
        try {
            val outroReady = withContext(Dispatchers.Default) {
                runCatching {
                    generateBrandedOutroMp4(
                        context = appCtx,
                        outputFile = outroFile,
                        creatorUsername = creatorUsername,
                        width = outroW,
                        height = outroH
                    )
                    isValidExportedVideoFile(outroFile)
                }.getOrDefault(false)
            }

            onProgress((progressStart + 8).coerceAtMost(90))
            val transcodeStart = (progressStart + 8).coerceAtMost(88)
            val transcodeSpan = (93 - transcodeStart).coerceAtLeast(10).toDouble()
            var exportedWithOutro = false
            if (outroReady) {
                exportedWithOutro = runCatching {
                    transcodeWithWatermarkAndOutroOnMain(
                        context = appCtx,
                        inputFile = inputFile,
                        outroFile = outroFile,
                        outputFile = shareFile,
                        watermarkBitmap = watermarkBmp,
                        targetWidth = outroW,
                        targetHeight = outroH,
                        hasMainAudio = probe.hasAudio,
                        onProgress = { txPct ->
                            onProgress(transcodeStart + (txPct * transcodeSpan / 100.0).toInt().coerceIn(0, transcodeSpan.toInt()))
                        }
                    )
                }.isSuccess && verifyPlayableVideoFile(shareFile)
            }

            if (!exportedWithOutro) {
                if (shareFile.exists()) shareFile.delete()
                transcodeWithWatermarkOnlyOnMain(
                    context = appCtx,
                    inputFile = inputFile,
                    outputFile = shareFile,
                    watermarkBitmap = watermarkBmp,
                    onProgress = { txPct ->
                        onProgress(transcodeStart + (txPct * transcodeSpan / 100.0).toInt().coerceIn(0, transcodeSpan.toInt()))
                    }
                )
            }
        } finally {
            if (!watermarkBmp.isRecycled) watermarkBmp.recycle()
            if (deleteInputOnFinish && inputFile.exists()) inputFile.delete()
            if (outroFile.exists()) outroFile.delete()
        }

        require(verifyPlayableVideoFile(shareFile)) { "Exported video validation failed" }

        onProgress(95)
        val savedUri = withContext(Dispatchers.IO) {
            saveVideoFileToGallery(
                context = appCtx,
                sourceFile = shareFile,
                displayName = "$displayNamePrefix.mp4"
            )
        }
        val shareContentUri = FileProvider.getUriForFile(
            appCtx,
            "${appCtx.packageName}.fileprovider",
            shareFile
        )
        return DownloadedVideoResult(
            galleryUri = savedUri,
            shareContentUri = shareContentUri,
            localFilePath = shareFile.absolutePath,
            sourceVideo = sourceVideo
        )
    }

    private fun probeVideoInfo(file: File): VideoProbeInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: OUTRO_WIDTH
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: OUTRO_HEIGHT
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)?.equals("yes", ignoreCase = true) ?: false
            if (rot == 90 || rot == 270) {
                VideoProbeInfo(width = rawH, height = rawW, hasAudio = hasAudio)
            } else {
                VideoProbeInfo(width = rawW, height = rawH, hasAudio = hasAudio)
            }
        } catch (_: Exception) {
            VideoProbeInfo(width = OUTRO_WIDTH, height = OUTRO_HEIGHT, hasAudio = true)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun verifyPlayableVideoFile(file: File): Boolean {
        if (!isValidExportedVideoFile(file)) return false
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            hasVideo == "yes" || durationMs > 0L
        } catch (_: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun pruneOldFiles(dir: File, maxAgeMs: Long) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < cutoff) {
                runCatching { f.delete() }
            }
        }
    }

    /**
     * Generates a sleek ~2.0s H.264 + signature VYORA musical chime AAC outro clip branded with
     * "VIORA – فيورا" and the creator's handle so every downloaded video closes with clear platform branding and audio.
     */
    private fun generateBrandedOutroMp4(
        context: Context,
        outputFile: File,
        creatorUsername: String,
        width: Int = OUTRO_WIDTH,
        height: Int = OUTRO_HEIGHT
    ) {
        if (outputFile.exists()) outputFile.delete()
        val isLandscape = width > height
        val logoSize = if (isLandscape) 168 else 210
        val rawLogo = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.vyora_launcher_icon_1794514715665)
        }.getOrNull()
        val logoScaled = rawLogo?.let {
            Bitmap.createScaledBitmap(it, logoSize, logoSize, true).also { scaled ->
                if (scaled !== rawLogo) rawLogo.recycle()
            }
        }

        val frameDurationUs = 1_000_000L / OUTRO_FPS.toLong()
        val totalDurationUs = OUTRO_FRAMES * frameDurationUs

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, OUTRO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 44_100, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 8192)
        }

        val videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val audioEncoder = runCatching { MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC) }.getOrNull()
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        var inputSurface: android.view.Surface? = null
        var videoTrack = -1
        var audioTrack = -1
        var muxerStarted = false
        var videoFormatReady = false
        var audioFormatReady = audioEncoder == null

        val pendingVideoSamples = mutableListOf<Pair<ByteBuffer, MediaCodec.BufferInfo>>()
        val pendingAudioSamples = mutableListOf<Pair<ByteBuffer, MediaCodec.BufferInfo>>()

        fun maybeStartMuxer() {
            if (!muxerStarted && videoFormatReady && audioFormatReady) {
                muxer.start()
                muxerStarted = true
                pendingVideoSamples.forEach { (buf, info) -> muxer.writeSampleData(videoTrack, buf, info) }
                pendingVideoSamples.clear()
                if (audioTrack >= 0) {
                    pendingAudioSamples.forEach { (buf, info) -> muxer.writeSampleData(audioTrack, buf, info) }
                }
                pendingAudioSamples.clear()
            }
        }

        try {
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            audioEncoder?.let { ae ->
                runCatching {
                    ae.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    ae.start()
                }.onFailure {
                    Log.w(TAG, "Silent AAC outro track skipped", it)
                    audioFormatReady = true
                }
            }

            val vInfo = MediaCodec.BufferInfo()
            val aInfo = MediaCodec.BufferInfo()
            var emittedVideoFrames = 0L
            var lastVideoPts = -1L

            fun drainVideo(eos: Boolean) {
                if (eos) videoEncoder.signalEndOfInputStream()
                while (true) {
                    val idx = videoEncoder.dequeueOutputBuffer(vInfo, 10_000L)
                    if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!eos) break
                    } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        videoTrack = muxer.addTrack(videoEncoder.outputFormat)
                        videoFormatReady = true
                        maybeStartMuxer()
                    } else if (idx >= 0) {
                        val buf = videoEncoder.getOutputBuffer(idx)
                        if (buf != null && vInfo.size > 0 && (vInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val safePts = max(lastVideoPts + 1L, emittedVideoFrames * frameDurationUs)
                            lastVideoPts = safePts
                            emittedVideoFrames++
                            val copyInfo = MediaCodec.BufferInfo().apply {
                                set(0, vInfo.size, safePts, vInfo.flags)
                            }
                            buf.position(vInfo.offset)
                            buf.limit(vInfo.offset + vInfo.size)
                            if (muxerStarted) {
                                muxer.writeSampleData(videoTrack, buf, copyInfo)
                            } else {
                                val clone = ByteBuffer.allocate(vInfo.size).apply {
                                    put(buf)
                                    flip()
                                }
                                pendingVideoSamples.add(clone to copyInfo)
                            }
                        }
                        videoEncoder.releaseOutputBuffer(idx, false)
                        if ((vInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val cleanHandle = "@${creatorUsername.ifBlank { "vyora" }.take(24)}"
            val bgShader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.rgb(9, 14, 34), Color.rgb(24, 16, 62), Color.rgb(7, 11, 24)),
                null,
                Shader.TileMode.CLAMP
            )

            for (i in 0 until OUTRO_FRAMES) {
                val progress = i.toFloat() / (OUTRO_FRAMES - 1).coerceAtLeast(1).toFloat()
                val fadeIn = (progress / 0.28f).coerceIn(0f, 1f)
                val pulse = 1f + 0.035f * sin(progress * Math.PI * 2.0).toFloat()
                val canvas = inputSurface.lockCanvas(null)
                try {
                    paint.shader = bgShader
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
                    paint.shader = null

                    val cx = width / 2f
                    val cy = if (isLandscape) height * 0.38f else height * 0.44f
                    val auraRadius = if (isLandscape) 108f else 134f

                    // Glowing brand aura ring
                    val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = if (isLandscape) 6.5f else 8f
                        alpha = (fadeIn * 210).toInt().coerceIn(0, 255)
                        shader = LinearGradient(
                            cx - 140f, cy - 140f, cx + 140f, cy + 140f,
                            intArrayOf(Color.rgb(34, 211, 238), Color.rgb(124, 58, 237), Color.rgb(236, 72, 153)),
                            null,
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(cx, cy, auraRadius * pulse, auraPaint)

                    logoScaled?.let { logo ->
                        val half = (logo.width * pulse) / 2f
                        val rect = RectF(cx - half, cy - half, cx + half, cy + half)
                        canvas.save()
                        val path = android.graphics.Path().apply {
                            addRoundRect(rect, 38f, 38f, android.graphics.Path.Direction.CW)
                        }
                        canvas.clipPath(path)
                        paint.alpha = (fadeIn * 255).toInt().coerceIn(0, 255)
                        canvas.drawBitmap(logo, null, rect, paint)
                        canvas.restore()
                        paint.alpha = 255
                    }

                    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        alpha = (fadeIn * 255).toInt().coerceIn(0, 255)
                        textSize = if (isLandscape) 52f else 62f
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD)
                    }
                    canvas.drawText("VIORA – فيورا", cx, cy + if (isLandscape) 178f else 225f, brandPaint)

                    val creatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.rgb(103, 232, 249)
                        alpha = (fadeIn * 240).toInt().coerceIn(0, 255)
                        textSize = if (isLandscape) 30f else 36f
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    canvas.drawText(cleanHandle, cx, cy + if (isLandscape) 230f else 288f, creatorPaint)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainVideo(eos = false)
            }
            drainVideo(eos = true)

            if (audioEncoder != null && !audioFormatReady) {
                val sampleRate = 44_100
                val samplesPerFrame = 1024
                val totalSamples = (totalDurationUs * sampleRate) / 1_000_000L
                val frameBytes = ByteArray(samplesPerFrame * 2) // 16-bit mono PCM
                val audioStepUs = (samplesPerFrame * 1_000_000L) / sampleRate
                var audioPtsUs = 0L
                var sampleCursor = 0L
                var sentEos = false

                while (true) {
                    if (!sentEos) {
                        val inIdx = audioEncoder.dequeueInputBuffer(5_000L)
                        if (inIdx >= 0) {
                            val inBuf = audioEncoder.getInputBuffer(inIdx)
                            if (audioPtsUs >= totalDurationUs) {
                                audioEncoder.queueInputBuffer(inIdx, 0, 0, audioPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sentEos = true
                            } else if (inBuf != null) {
                                fillVyoraOutroAudioChunk(
                                    buffer = frameBytes,
                                    samplesPerFrame = samplesPerFrame,
                                    startSampleIndex = sampleCursor,
                                    totalSamples = totalSamples,
                                    sampleRate = sampleRate
                                )
                                inBuf.clear()
                                inBuf.put(frameBytes)
                                audioEncoder.queueInputBuffer(inIdx, 0, frameBytes.size, audioPtsUs, 0)
                                audioPtsUs += audioStepUs
                                sampleCursor += samplesPerFrame
                            }
                        }
                    }

                    val outIdx = audioEncoder.dequeueOutputBuffer(aInfo, 5_000L)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (sentEos) continue else break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        audioTrack = muxer.addTrack(audioEncoder.outputFormat)
                        audioFormatReady = true
                        maybeStartMuxer()
                    } else if (outIdx >= 0) {
                        val outBuf = audioEncoder.getOutputBuffer(outIdx)
                        if (outBuf != null && aInfo.size > 0 && (aInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && audioTrack >= 0) {
                            val copyInfo = MediaCodec.BufferInfo().apply {
                                set(0, aInfo.size, aInfo.presentationTimeUs, aInfo.flags)
                            }
                            outBuf.position(aInfo.offset)
                            outBuf.limit(aInfo.offset + aInfo.size)
                            if (muxerStarted) {
                                muxer.writeSampleData(audioTrack, outBuf, copyInfo)
                            } else {
                                val clone = ByteBuffer.allocate(aInfo.size).apply {
                                    put(outBuf)
                                    flip()
                                }
                                pendingAudioSamples.add(clone to copyInfo)
                            }
                        }
                        audioEncoder.releaseOutputBuffer(outIdx, false)
                        if ((aInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            } else {
                audioFormatReady = true
                maybeStartMuxer()
            }
        } finally {
            logoScaled?.let { if (!it.isRecycled) it.recycle() }
            runCatching { inputSurface?.release() }
            runCatching { videoEncoder.stop() }
            runCatching { videoEncoder.release() }
            audioEncoder?.let {
                runCatching { it.stop() }
                runCatching { it.release() }
            }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }

    /**
     * Synthesizes VYORA's signature warm Cmaj9 outro chime melody into a 16-bit little-endian PCM chunk.
     */
    internal fun fillVyoraOutroAudioChunk(
        buffer: ByteArray,
        samplesPerFrame: Int,
        startSampleIndex: Long,
        totalSamples: Long,
        sampleRate: Int = 44_100
    ) {
        val totalDurSec = (totalSamples.toDouble() / sampleRate.toDouble()).coerceAtLeast(0.5)
        for (s in 0 until samplesPerFrame) {
            val sampleIdx = startSampleIndex + s
            val t = sampleIdx.toDouble() / sampleRate.toDouble()
            val fadeIn = (t / 0.035).coerceIn(0.0, 1.0)
            val fadeOut = ((totalDurSec - t) / 0.24).coerceIn(0.0, 1.0)

            var wave = 0.0
            // Warm bass root pad C4 (261.63 Hz)
            val padEnv = kotlin.math.exp(-t * 1.1)
            wave += 0.22 * padEnv * sin(2.0 * Math.PI * 261.63 * t)
            // Ascending signature arpeggio: C5 -> E5 -> G5 -> B5 -> C6
            if (t >= 0.0) {
                val dt = t
                val env = (dt / 0.015).coerceIn(0.0, 1.0) * kotlin.math.exp(-dt * 3.4)
                wave += 0.26 * env * (sin(2.0 * Math.PI * 523.25 * dt) + 0.28 * sin(2.0 * Math.PI * 1046.50 * dt))
            }
            if (t >= 0.22) {
                val dt = t - 0.22
                val env = (dt / 0.015).coerceIn(0.0, 1.0) * kotlin.math.exp(-dt * 3.2)
                wave += 0.25 * env * (sin(2.0 * Math.PI * 659.25 * dt) + 0.24 * sin(2.0 * Math.PI * 1318.51 * dt))
            }
            if (t >= 0.44) {
                val dt = t - 0.44
                val env = (dt / 0.015).coerceIn(0.0, 1.0) * kotlin.math.exp(-dt * 2.9)
                wave += 0.26 * env * (sin(2.0 * Math.PI * 783.99 * dt) + 0.22 * sin(2.0 * Math.PI * 1567.98 * dt))
            }
            if (t >= 0.68) {
                val dt = t - 0.68
                val env = (dt / 0.018).coerceIn(0.0, 1.0) * kotlin.math.exp(-dt * 2.1)
                wave += 0.22 * env * sin(2.0 * Math.PI * 987.77 * dt)
            }
            if (t >= 0.88) {
                val dt = t - 0.88
                val env = (dt / 0.020).coerceIn(0.0, 1.0) * kotlin.math.exp(-dt * 1.7)
                wave += 0.30 * env * (sin(2.0 * Math.PI * 1046.50 * dt) + 0.20 * sin(2.0 * Math.PI * 2093.00 * dt))
            }

            val pcmFloat = (wave * fadeIn * fadeOut * 21000.0).coerceIn(-32767.0, 32767.0)
            val pcmShort = pcmFloat.toInt().toShort()
            val offset = s * 2
            buffer[offset] = (pcmShort.toInt() and 0xFF).toByte()
            buffer[offset + 1] = ((pcmShort.toInt() shr 8) and 0xFF).toByte()
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun transcodeWithWatermarkAndOutroOnMain(
        context: Context,
        inputFile: File,
        outroFile: File,
        outputFile: File,
        watermarkBitmap: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        hasMainAudio: Boolean,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
        val overlaySettings = StaticOverlaySettings.Builder()
            .setOverlayFrameAnchor(1f, -1f)
            .setBackgroundFrameAnchor(0.94f, -0.90f)
            .setScale(0.42f, 0.42f)
            .build()
        val bitmapOverlay = BitmapOverlay.createStaticBitmapOverlay(watermarkBitmap, overlaySettings)
        val overlayEffect = OverlayEffect(listOf(bitmapOverlay))
        val presentationEffect = Presentation.createForWidthAndHeight(
            targetWidth,
            targetHeight,
            Presentation.LAYOUT_SCALE_TO_FIT
        )
        val mainItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(inputFile)))
            .setEffects(Effects(emptyList(), listOf(presentationEffect, overlayEffect)))
            .build()
        val outroItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(outroFile)))
            .build()

        val seqBuilder = EditedMediaItemSequence.Builder(listOf(mainItem, outroItem))
        if (!hasMainAudio) {
            seqBuilder.experimentalSetForceAudioTrack(true)
        }
        val sequence = seqBuilder.build()
        val composition = Composition.Builder(listOf(sequence)).build()

        runTransformerExport(
            context = context,
            outputFile = outputFile,
            onProgress = onProgress
        ) { transformer ->
            transformer.start(composition, outputFile.absolutePath)
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun transcodeWithWatermarkOnlyOnMain(
        context: Context,
        inputFile: File,
        outputFile: File,
        watermarkBitmap: Bitmap,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
        val overlaySettings = StaticOverlaySettings.Builder()
            .setOverlayFrameAnchor(1f, -1f)
            .setBackgroundFrameAnchor(0.94f, -0.90f)
            .setScale(0.42f, 0.42f)
            .build()
        val bitmapOverlay = BitmapOverlay.createStaticBitmapOverlay(watermarkBitmap, overlaySettings)
        val overlayEffect = OverlayEffect(listOf(bitmapOverlay))
        val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(inputFile)))
            .setEffects(Effects(emptyList(), listOf(overlayEffect)))
            .build()

        runTransformerExport(
            context = context,
            outputFile = outputFile,
            onProgress = onProgress
        ) { transformer ->
            transformer.start(editedItem, outputFile.absolutePath)
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformerExport(
        context: Context,
        outputFile: File,
        onProgress: (Int) -> Unit,
        startBlock: (Transformer) -> Unit
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        val progressHolder = ProgressHolder()

        suspendCancellableCoroutine<Unit> { cont ->
            var finished = false
            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        finished = true
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        finished = true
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
                    mainHandler.postDelayed(this, 200L)
                }
            }

            cont.invokeOnCancellation {
                finished = true
                mainHandler.removeCallbacks(poller)
                runCatching { transformer.cancel() }
                runCatching { if (outputFile.exists()) outputFile.delete() }
            }

            startBlock(transformer)
            mainHandler.postDelayed(poller, 200L)
        }
    }

    private fun saveVideoFileToGallery(context: Context, sourceFile: File, displayName: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VYORA")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Failed to create MediaStore video entry")

        try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
                out.flush()
            } ?: throw IllegalStateException("Unable to open gallery output stream")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            }
            return uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }
}
