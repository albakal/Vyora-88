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
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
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
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Downloads videos from CDN/Cloud storage, renders a TikTok-style VYORA logo + app name
 * watermark directly onto video frames via Media3 Transformer, and saves cleanly to
 * Movies/VYORA using scoped MediaStore (zero storage permissions required).
 */
object VideoWatermarkDownloader {

    private val downloadClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun createVyoraWatermarkBitmap(context: Context, creatorUsername: String): Bitmap {
        val width = 460
        val height = 148
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val pillRect = RectF(6f, 6f, (width - 6).toFloat(), (height - 6).toFloat())
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(148, 12, 13, 24)
        }
        canvas.drawRoundRect(pillRect, 34f, 34f, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.rgb(124, 58, 237), Color.rgb(34, 211, 238), Color.rgb(236, 72, 153)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(pillRect, 34f, 34f, borderPaint)

        // App icon / logo inside rounded badge
        val iconSize = 96
        val iconLeft = 22f
        val iconTop = ((height - iconSize) / 2f)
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

        val textStartX = iconLeft + iconSize + 20f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        canvas.drawText("VYORA", textStartX, 70f, titlePaint)

        val handle = "@${creatorUsername.ifBlank { "vyora" }.take(20)}"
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
    ): Result<Uri> = runCatching {
        val appCtx = context.applicationContext
        require(video.videoUrl.startsWith("http")) { "Invalid video URL" }

        val cacheDir = File(appCtx.cacheDir, "vyora_downloads").apply { mkdirs() }
        val safeId = video.id.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "${System.currentTimeMillis()}" }
        val inputFile = File(cacheDir, "raw_$safeId.mp4")
        val outputFile = File(cacheDir, "wm_$safeId.mp4")
        if (outputFile.exists()) outputFile.delete()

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
                                val pct = ((copied.toDouble() / totalLen.toDouble()) * 40.0).toInt().coerceIn(5, 45)
                                onProgress(pct)
                            }
                        }
                        out.flush()
                    }
                }
            }
        }

        onProgress(48)
        val watermarkBmp = createVyoraWatermarkBitmap(appCtx, video.creatorUsername)
        try {
            transcodeWithWatermarkOnMain(
                context = appCtx,
                inputFile = inputFile,
                outputFile = outputFile,
                watermarkBitmap = watermarkBmp,
                onProgress = { txPct ->
                    onProgress(48 + (txPct * 0.45).toInt().coerceIn(0, 45))
                }
            )
        } finally {
            if (inputFile.exists()) inputFile.delete()
        }

        onProgress(95)
        val savedUri = withContext(Dispatchers.IO) {
            saveVideoFileToGallery(
                context = appCtx,
                sourceFile = outputFile,
                displayName = "VYORA_${safeId}_${System.currentTimeMillis()}.mp4"
            )
        }
        if (outputFile.exists()) outputFile.delete()
        onProgress(100)
        savedUri
    }

    @OptIn(UnstableApi::class)
    private suspend fun transcodeWithWatermarkOnMain(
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
            }

            transformer.start(editedItem, outputFile.absolutePath)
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
