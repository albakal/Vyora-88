package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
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

data class ExtractedAudioResult(
    val audioUri: Uri,
    val audioFile: File,
    val durationSec: Long,
    val fileSizeBytes: Long
)

/**
 * Extracts the audio track from any published VYORA video cleanly into an AAC (.m4a) file
 * using Jetpack Media3 Transformer (removeVideo = true) with MediaExtractor/MediaMuxer fallback,
 * enabling creators to reuse the sound and start a new trend.
 */
object VyoraAudioExtractor {

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    @OptIn(UnstableApi::class)
    suspend fun extractAudioFromVideoUrl(
        context: Context,
        videoId: String,
        videoUrl: String,
        onProgress: (Int) -> Unit = {}
    ): Result<ExtractedAudioResult> = runCatching {
        val cleanUrl = videoUrl.trim()
        require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("content://") || cleanUrl.startsWith("file://")) {
            "رابط الفيديو غير صالح لاستخراج الصوت"
        }

        val appCtx = context.applicationContext
        val cacheDir = File(appCtx.cacheDir, "vyora_extracted_audio").apply { mkdirs() }
        val safeId = videoId.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "${System.currentTimeMillis()}" }
        val sourceVideoFile = File(cacheDir, "src_$safeId.mp4")
        val outputAudioFile = File(cacheDir, "sound_${safeId}_${System.currentTimeMillis()}.m4a")
        if (outputAudioFile.exists()) outputAudioFile.delete()

        onProgress(5)
        val inputUri = if (cleanUrl.startsWith("https://")) {
            downloadVideoToTempFile(cleanUrl, sourceVideoFile) { dlPct ->
                onProgress((5 + (dlPct * 0.40)).toInt().coerceIn(5, 45))
            }
            Uri.fromFile(sourceVideoFile)
        } else {
            Uri.parse(cleanUrl)
        }

        try {
            val probe = withContext(Dispatchers.IO) { probeAudioStream(appCtx, inputUri) }
            check(probe.hasAudio) { "هذا الفيديو لا يحتوي على مسار صوتي لاستخراجه" }

            onProgress(50)
            try {
                extractWithTransformerOnMain(
                    context = appCtx,
                    inputUri = inputUri,
                    outputFile = outputAudioFile,
                    onProgress = { txPct ->
                        onProgress((50 + (txPct * 0.46)).toInt().coerceIn(50, 96))
                    }
                )
            } catch (transformerErr: Exception) {
                if (outputAudioFile.exists()) outputAudioFile.delete()
                val remuxOk = withContext(Dispatchers.IO) {
                    remuxAudioTrackFallback(appCtx, inputUri, outputAudioFile)
                }
                if (!remuxOk || !outputAudioFile.exists() || outputAudioFile.length() <= 0L) {
                    throw transformerErr
                }
            }

            check(outputAudioFile.exists() && outputAudioFile.length() > 0L) {
                "تعذر حفظ ملف الصوت المستخرج"
            }

            val finalDuration = withContext(Dispatchers.IO) {
                probeExtractedDurationSec(outputAudioFile).coerceAtLeast(probe.durationSec)
            }.coerceIn(1L, 300L)

            onProgress(100)
            ExtractedAudioResult(
                audioUri = Uri.fromFile(outputAudioFile),
                audioFile = outputAudioFile,
                durationSec = finalDuration,
                fileSizeBytes = outputAudioFile.length()
            )
        } finally {
            if (cleanUrl.startsWith("https://") && sourceVideoFile.exists()) {
                sourceVideoFile.delete()
            }
        }
    }

    private suspend fun downloadVideoToTempFile(
        url: String,
        targetFile: File,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (targetFile.exists()) targetFile.delete()
        val request = Request.Builder().url(url).get().build()
        downloadClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("Empty video response")
            val totalLen = body.contentLength().coerceAtLeast(1L)
            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { out ->
                    val buf = ByteArray(32 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        copied += read
                        if (totalLen > 1L) {
                            onProgress(((copied * 100L) / totalLen).toInt().coerceIn(0, 100))
                        }
                    }
                    out.flush()
                }
            }
        }
    }

    private data class AudioProbeInfo(val hasAudio: Boolean, val durationSec: Long)

    private fun probeAudioStream(context: Context, uri: Uri): AudioProbeInfo {
        var hasAudio = true
        var durSec = 10L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val audioMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            hasAudio = audioMeta == null || audioMeta.equals("yes", ignoreCase = true)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 10_000L
            durSec = (ms / 1000L).coerceIn(1L, 300L)
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        return AudioProbeInfo(hasAudio = hasAudio, durationSec = durSec)
    }

    private fun probeExtractedDurationSec(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000L).coerceIn(1L, 300L)
        } catch (_: Exception) {
            1L
        } finally {
            runCatching { retriever.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun extractWithTransformerOnMain(
        context: Context,
        inputUri: Uri,
        outputFile: File,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
        val editedAudioItem = EditedMediaItem.Builder(MediaItem.fromUri(inputUri))
            .setRemoveVideo(true)
            .build()

        val mainHandler = Handler(Looper.getMainLooper())
        val progressHolder = ProgressHolder()

        suspendCancellableCoroutine<Unit> { cont ->
            var finished = false
            val transformer = Transformer.Builder(context)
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

            transformer.start(editedAudioItem, outputFile.absolutePath)
            mainHandler.postDelayed(poller, 180L)
        }
    }

    private fun remuxAudioTrackFallback(
        context: Context,
        inputUri: Uri,
        outputFile: File
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(context, inputUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return false

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val maxSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(64 * 1024)
            } else {
                256 * 1024
            }
            val buffer = ByteBuffer.allocate(maxSize)
            val bufferInfo = MediaCodec.BufferInfo()
            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) break
                bufferInfo.presentationTimeUs = extractor.sampleTime
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                extractor.advance()
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }
}
