package com.example.live

import android.graphics.ImageFormat
import android.media.AudioFormat
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import livekit.org.webrtc.VideoFrame
import livekit.org.webrtc.audio.JavaAudioDeviceModule
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hardware-backed MP4 recorder (H.264 + AAC via MediaCodec + MediaMuxer) for VYORA Live Streams.
 * Captures the exact outgoing WebRTC VideoFrames (including any active Beautify/Funny face filter)
 * and live microphone PCM packets so the ended stream can be saved and published onto the host's profile.
 */
class LiveBroadcastRecorder(private val outputFile: File) {

    private val executor = Executors.newSingleThreadExecutor()
    private val stopped = AtomicBoolean(false)

    private var muxer: MediaMuxer? = null
    private var muxerStarted = false

    private var videoEncoder: MediaCodec? = null
    private var videoTrackIndex = -1
    private var videoWidth = 0
    private var videoHeight = 0
    private var firstVideoPtsNs = -1L

    private var audioEncoder: MediaCodec? = null
    private var audioTrackIndex = -1
    private var audioStartNs = -1L
    private var recordedVideoFrames = 0L

    fun onVideoFrame(frame: VideoFrame) {
        if (stopped.get()) return
        val retained = runCatching {
            frame.retain()
            true
        }.getOrDefault(false)
        if (!retained) return

        val rotatedW = (frame.rotatedWidth and 0xFFFE).coerceAtLeast(16)
        val rotatedH = (frame.rotatedHeight and 0xFFFE).coerceAtLeast(16)
        val tsNs = frame.timestampNs
        val rot = frame.rotation

        executor.execute {
            var i420: VideoFrame.I420Buffer? = null
            try {
                if (stopped.get()) return@execute
                i420 = runCatching { frame.buffer.toI420() }.getOrNull() ?: return@execute
                if (videoEncoder == null) {
                    initVideoEncoder(rotatedW, rotatedH)
                }
                val codec = videoEncoder ?: return@execute
                drainEncoder(codec, isVideo = true, endOfStream = false)

                val inputIndex = codec.dequeueInputBuffer(5_000L)
                if (inputIndex >= 0) {
                    if (firstVideoPtsNs < 0L) firstVideoPtsNs = tsNs
                    val ptsUs = ((tsNs - firstVideoPtsNs).coerceAtLeast(0L)) / 1000L
                    val inputImage = runCatching { codec.getInputImage(inputIndex) }.getOrNull()
                    if (inputImage != null) {
                        writeI420ToImage(i420, inputImage, rot)
                        val bytesWritten = (videoWidth * videoHeight * 3) / 2
                        codec.queueInputBuffer(inputIndex, 0, bytesWritten, ptsUs, 0)
                        recordedVideoFrames += 1L
                    } else {
                        val buf = codec.getInputBuffer(inputIndex)
                        if (buf != null) {
                            val written = copyI420Linear(i420, buf, videoWidth, videoHeight)
                            codec.queueInputBuffer(inputIndex, 0, written, ptsUs, 0)
                            recordedVideoFrames += 1L
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, 0, ptsUs, 0)
                        }
                    }
                }
                drainEncoder(codec, isVideo = true, endOfStream = false)
            } catch (e: Exception) {
                Log.w(TAG, "Live video encode frame skipped: ${e.message}")
            } finally {
                runCatching { i420?.release() }
                runCatching { frame.release() }
            }
        }
    }

    fun onAudioSamples(samples: JavaAudioDeviceModule.AudioSamples) {
        onAudioPcm(samples.data.copyOf(), samples.sampleRate, samples.channelCount)
    }

    fun onAudioPcm(pcmCopy: ByteArray, sampleRate: Int, channels: Int) {
        if (stopped.get() || pcmCopy.isEmpty()) return

        executor.execute {
            try {
                if (stopped.get()) return@execute
                // Wait until video encoder has initialized so MediaMuxer doesn't lock out video track
                if (videoEncoder == null) return@execute

                if (audioEncoder == null) {
                    initAudioEncoder(sampleRate, channels)
                }
                val codec = audioEncoder ?: return@execute
                drainEncoder(codec, isVideo = false, endOfStream = false)

                var offset = 0
                while (offset < pcmCopy.size) {
                    val idx = codec.dequeueInputBuffer(4_000L)
                    if (idx < 0) break
                    val buf = codec.getInputBuffer(idx) ?: break
                    buf.clear()
                    val chunk = minOf(pcmCopy.size - offset, buf.remaining())
                    buf.put(pcmCopy, offset, chunk)
                    val nowNs = System.nanoTime()
                    if (audioStartNs < 0L) audioStartNs = nowNs
                    val ptsUs = ((nowNs - audioStartNs).coerceAtLeast(0L)) / 1000L
                    codec.queueInputBuffer(idx, 0, chunk, ptsUs, 0)
                    offset += chunk
                    drainEncoder(codec, isVideo = false, endOfStream = false)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Live audio encode skipped: ${e.message}")
            }
        }
    }

    fun stopAndFinalize(): File? {
        if (!stopped.compareAndSet(false, true)) {
            return outputFile.takeIf { it.exists() && it.length() > 16_384L }
        }
        val latch = java.util.concurrent.CountDownLatch(1)
        executor.execute {
            try {
                videoEncoder?.let { codec ->
                    runCatching {
                        val idx = codec.dequeueInputBuffer(10_000L)
                        if (idx >= 0) {
                            codec.queueInputBuffer(idx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        }
                        drainEncoder(codec, isVideo = true, endOfStream = true)
                    }
                    runCatching { codec.stop() }
                    runCatching { codec.release() }
                }
                audioEncoder?.let { codec ->
                    runCatching {
                        val idx = codec.dequeueInputBuffer(10_000L)
                        if (idx >= 0) {
                            codec.queueInputBuffer(idx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        }
                        drainEncoder(codec, isVideo = false, endOfStream = true)
                    }
                    runCatching { codec.stop() }
                    runCatching { codec.release() }
                }
                if (muxerStarted) {
                    runCatching { muxer?.stop() }
                }
                runCatching { muxer?.release() }
            } finally {
                videoEncoder = null
                audioEncoder = null
                muxer = null
                latch.countDown()
            }
        }
        runCatching { latch.await(4, TimeUnit.SECONDS) }
        executor.shutdown()

        return if (recordedVideoFrames >= 5L && outputFile.exists() && outputFile.length() > 16_384L) {
            outputFile
        } else {
            runCatching { outputFile.delete() }
            null
        }
    }

    private fun initVideoEncoder(width: Int, height: Int) {
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()
        videoWidth = (width / 16).coerceAtLeast(16) * 16
        videoHeight = (height / 16).coerceAtLeast(16) * 16

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, videoWidth, videoHeight).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 1_800_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 24)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
            configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            start()
        }
    }

    private fun initAudioEncoder(sampleRate: Int, channels: Int) {
        val cleanRate = if (sampleRate > 0) sampleRate else 48_000
        val cleanCh = channels.coerceIn(1, 2)
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, cleanRate, cleanCh).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
            if (cleanCh == 1) {
                setInteger(MediaFormat.KEY_CHANNEL_MASK, AudioFormat.CHANNEL_IN_MONO)
            }
        }
        audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
            configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            start()
        }
    }

    private fun drainEncoder(codec: MediaCodec, isVideo: Boolean, endOfStream: Boolean) {
        val info = MediaCodec.BufferInfo()
        val m = muxer ?: return
        var spins = 0
        while (spins < 64) {
            spins++
            val status = codec.dequeueOutputBuffer(info, if (endOfStream) 8_000L else 0L)
            when {
                status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        val outFmt = codec.outputFormat
                        if (isVideo && videoTrackIndex < 0) {
                            videoTrackIndex = m.addTrack(outFmt)
                        } else if (!isVideo && audioTrackIndex < 0) {
                            audioTrackIndex = m.addTrack(outFmt)
                        }
                        if (videoTrackIndex >= 0 && (audioEncoder == null || audioTrackIndex >= 0)) {
                            m.start()
                            muxerStarted = true
                        }
                    }
                }
                status >= 0 -> {
                    val outBuf = codec.getOutputBuffer(status)
                    if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                        if (!muxerStarted && videoTrackIndex >= 0) {
                            m.start()
                            muxerStarted = true
                        }
                        if (muxerStarted) {
                            val trackIdx = if (isVideo) videoTrackIndex else audioTrackIndex
                            if (trackIdx >= 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                m.writeSampleData(trackIdx, outBuf, info)
                            }
                        }
                    }
                    codec.releaseOutputBuffer(status, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun writeI420ToImage(i420: VideoFrame.I420Buffer, image: Image, rotation: Int) {
        if (image.format != ImageFormat.YUV_420_888 || image.planes.size < 3) return
        val dstW = minOf(image.width, videoWidth)
        val dstH = minOf(image.height, videoHeight)
        val srcW = i420.width
        val srcH = i420.height

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yOut = yPlane.buffer
        val uOut = uPlane.buffer
        val vOut = vPlane.buffer

        val srcY = i420.dataY
        val srcU = i420.dataU
        val srcV = i420.dataV

        for (dy in 0 until dstH) {
            val yOutRow = dy * yPlane.rowStride
            val uvDy = dy ushr 1
            val uOutRow = uvDy * uPlane.rowStride
            val vOutRow = uvDy * vPlane.rowStride
            for (dx in 0 until dstW) {
                val (sx, sy) = mapRotatedCoord(dx, dy, dstW, dstH, srcW, srcH, rotation)
                val yVal = srcY.get(sy * i420.strideY + sx)
                yOut.put(yOutRow + dx * yPlane.pixelStride, yVal)
                if ((dy and 1) == 0 && (dx and 1) == 0) {
                    val uvx = sx ushr 1
                    val uvy = sy ushr 1
                    val uVal = srcU.get(uvy * i420.strideU + uvx)
                    val vVal = srcV.get(uvy * i420.strideV + uvx)
                    uOut.put(uOutRow + (dx ushr 1) * uPlane.pixelStride, uVal)
                    vOut.put(vOutRow + (dx ushr 1) * vPlane.pixelStride, vVal)
                }
            }
        }
    }

    private fun copyI420Linear(i420: VideoFrame.I420Buffer, dst: ByteBuffer, dstW: Int, dstH: Int): Int {
        dst.clear()
        val copyW = minOf(i420.width, dstW)
        val copyH = minOf(i420.height, dstH)
        for (r in 0 until copyH) {
            val pos = r * i420.strideY
            for (c in 0 until copyW) {
                dst.put(i420.dataY.get(pos + c))
            }
        }
        val uvH = copyH ushr 1
        val uvW = copyW ushr 1
        for (r in 0 until uvH) {
            val pos = r * i420.strideU
            for (c in 0 until uvW) {
                dst.put(i420.dataU.get(pos + c))
            }
        }
        for (r in 0 until uvH) {
            val pos = r * i420.strideV
            for (c in 0 until uvW) {
                dst.put(i420.dataV.get(pos + c))
            }
        }
        return (copyW * copyH * 3) / 2
    }

    private fun mapRotatedCoord(
        dx: Int,
        dy: Int,
        dstW: Int,
        dstH: Int,
        srcW: Int,
        srcH: Int,
        rotation: Int
    ): Pair<Int, Int> {
        val rx = (dx * srcW / dstW.coerceAtLeast(1)).coerceIn(0, srcW - 1)
        val ry = (dy * srcH / dstH.coerceAtLeast(1)).coerceIn(0, srcH - 1)
        return when (((rotation % 360) + 360) % 360) {
            90 -> {
                val sx = (dy * srcW / dstH.coerceAtLeast(1)).coerceIn(0, srcW - 1)
                val sy = (srcH - 1 - (dx * srcH / dstW.coerceAtLeast(1))).coerceIn(0, srcH - 1)
                sx to sy
            }
            180 -> (srcW - 1 - rx) to (srcH - 1 - ry)
            270 -> {
                val sx = (srcW - 1 - (dy * srcW / dstH.coerceAtLeast(1))).coerceIn(0, srcW - 1)
                val sy = (dx * srcH / dstW.coerceAtLeast(1)).coerceIn(0, srcH - 1)
                sx to sy
            }
            else -> rx to ry
        }
    }

    companion object {
        private const val TAG = "LiveBroadcastRecorder"
    }
}
