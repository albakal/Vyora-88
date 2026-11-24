package com.example.live

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.media.FaceFilterPreset
import com.example.media.FaceFilterProcessor
import com.example.media.NormalizedFaceLandmarks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.CapturerObserver
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoFrame
import org.webrtc.VideoProcessor
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

data class IceCandidatePayload(
    val sdpMid: String,
    val sdpMLineIndex: Int,
    val candidate: String
)

enum class WebRtcConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    FAILED
}

/**
 * Free, cardless WebRTC live video + audio manager backed by Google public STUN servers
 * and Firestore realtime signaling (/live_streams/{streamId}/peers/{viewerId}).
 */
class WebRtcLiveManager(
    context: Context,
    private val isHost: Boolean,
    private val onLocalOfferReady: (peerId: String, sdp: String) -> Unit = { _, _ -> },
    private val onLocalAnswerReady: (peerId: String, sdp: String) -> Unit = { _, _ -> },
    private val onLocalIceCandidate: (peerId: String, candidate: IceCandidatePayload) -> Unit = { _, _ -> }
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val eglBase: EglBase = EglBase.create()
    private val audioDeviceModule: JavaAudioDeviceModule
    private val peerConnectionFactory: PeerConnectionFactory
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var localAudioTrack: AudioTrack? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null
    private var remoteVideoTrack: VideoTrack? = null

    private val peerConnections = LinkedHashMap<String, PeerConnection>()
    private val appliedRemoteCandidates = LinkedHashMap<String, MutableSet<String>>()
    private val remoteOfferApplied = HashSet<String>()
    private val remoteAnswerApplied = HashSet<String>()

    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerState: Boolean = false
    private var isReleased = false
    private var currentFrontCamera = true

    @Volatile
    private var activeFilter: FaceFilterPreset = FaceFilterPreset.NONE
    @Volatile
    private var beautyIntensity: Float = 0.72f
    @Volatile
    private var faceTrackingEnabled: Boolean = false
    @Volatile
    private var cachedFaces: List<NormalizedFaceLandmarks> = emptyList()
    @Volatile
    private var lastFaceDetectMs: Long = 0L
    private val faceDetectInFlight = AtomicBoolean(false)
    @Volatile
    private var liveRecorder: LiveBroadcastRecorder? = null

    private val _detectedFaces = MutableStateFlow<List<NormalizedFaceLandmarks>>(emptyList())
    val detectedFaces: StateFlow<List<NormalizedFaceLandmarks>> = _detectedFaces.asStateFlow()

    private val _filterPreset = MutableStateFlow(FaceFilterPreset.NONE)
    val filterPreset: StateFlow<FaceFilterPreset> = _filterPreset.asStateFlow()

    private val _beautyIntensityState = MutableStateFlow(0.72f)
    val beautyIntensityState: StateFlow<Float> = _beautyIntensityState.asStateFlow()

    private val _isRecordingReplay = MutableStateFlow(false)
    val isRecordingReplay: StateFlow<Boolean> = _isRecordingReplay.asStateFlow()

    private val _connectionState = MutableStateFlow(WebRtcConnectionState.IDLE)
    val connectionState: StateFlow<WebRtcConnectionState> = _connectionState.asStateFlow()

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer()
    )

    init {
        ensureFactoryInitialized(appContext)
        audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
            .setSamplesReadyCallback { audioSamples ->
                liveRecorder?.onAudioSamples(audioSamples)
            }
            .createAudioDeviceModule()
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        peerConnectionFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()

        configureAudioForLive()
        if (isHost) {
            _connectionState.value = WebRtcConnectionState.CONNECTED
        } else {
            _connectionState.value = WebRtcConnectionState.CONNECTING
        }
    }

    private fun configureAudioForLive() {
        runCatching {
            audioManager?.let { am ->
                previousAudioMode = am.mode
                @Suppress("DEPRECATION")
                previousSpeakerState = am.isSpeakerphoneOn
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = true
            }
        }
    }

    private fun restoreAudioMode() {
        runCatching {
            audioManager?.let { am ->
                am.mode = previousAudioMode
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = previousSpeakerState
            }
        }
    }

    fun setFilterPreset(preset: FaceFilterPreset) {
        activeFilter = preset
        _filterPreset.value = preset
        if (preset == FaceFilterPreset.NONE && !faceTrackingEnabled) {
            cachedFaces = emptyList()
            _detectedFaces.value = emptyList()
            FaceFilterProcessor.resetSmoothing()
        }
    }

    fun setBeautyIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0.1f, 1f)
        beautyIntensity = clamped
        _beautyIntensityState.value = clamped
    }

    fun setFaceTrackingEnabled(enabled: Boolean) {
        faceTrackingEnabled = enabled
        if (!enabled && activeFilter == FaceFilterPreset.NONE) {
            cachedFaces = emptyList()
            _detectedFaces.value = emptyList()
        }
    }

    fun startRecordingReplay(outputFile: File) {
        if (!isHost || isReleased || liveRecorder != null) return
        liveRecorder = LiveBroadcastRecorder(outputFile)
        _isRecordingReplay.value = true
    }

    fun stopAndFinalizeReplay(): File? {
        _isRecordingReplay.value = false
        val rec = liveRecorder ?: return null
        liveRecorder = null
        return rec.stopAndFinalize()
    }

    fun startLocalMedia(recordingOutputFile: File? = null) {
        if (!isHost || isReleased || localVideoTrack != null) return
        if (recordingOutputFile != null) {
            startRecordingReplay(recordingOutputFile)
        }
        try {
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            }
            audioSource = peerConnectionFactory.createAudioSource(audioConstraints)
            localAudioTrack = peerConnectionFactory.createAudioTrack("vyora_audio_0", audioSource).apply {
                setEnabled(true)
            }

            val capturer = createCameraCapturer(preferFront = currentFrontCamera)
            if (capturer != null) {
                videoCapturer = capturer
                surfaceTextureHelper = SurfaceTextureHelper.create("VyoraCaptureThread", eglBase.eglBaseContext)
                videoSource = peerConnectionFactory.createVideoSource(capturer.isScreencast).apply {
                    setVideoProcessor(object : VideoProcessor {
                        @Volatile
                        private var videoSink: VideoSink? = null

                        override fun setSink(sink: VideoSink?) {
                            videoSink = sink
                        }

                        override fun onCapturerStarted(success: Boolean) = Unit
                        override fun onCapturerStopped() = Unit

                        override fun onFrameCaptured(frame: VideoFrame) {
                            val preset = activeFilter
                            val outFrame = if (preset != FaceFilterPreset.NONE) {
                                FaceFilterProcessor.applyPresetToWebRtcFrame(
                                    frame = frame,
                                    preset = preset,
                                    cachedFaces = cachedFaces,
                                    beautyIntensity = beautyIntensity,
                                    requestFaceDetect = { rotatedBmp ->
                                        val now = System.currentTimeMillis()
                                        if (now - lastFaceDetectMs >= 95L && faceDetectInFlight.compareAndSet(false, true)) {
                                            lastFaceDetectMs = now
                                            FaceFilterProcessor.detectFacesAsyncFromBitmap(rotatedBmp, mirrorX = false) { faces ->
                                                cachedFaces = faces
                                                _detectedFaces.value = faces
                                                faceDetectInFlight.set(false)
                                            }
                                        }
                                    }
                                )
                            } else {
                                if (faceTrackingEnabled) {
                                    val now = System.currentTimeMillis()
                                    if (now - lastFaceDetectMs >= 160L && faceDetectInFlight.compareAndSet(false, true)) {
                                        lastFaceDetectMs = now
                                        FaceFilterProcessor.detectFacesFromWebRtcFrame(frame, mirrorX = true) { faces ->
                                            cachedFaces = faces
                                            _detectedFaces.value = faces
                                            faceDetectInFlight.set(false)
                                        }
                                    }
                                }
                                frame
                            }

                            liveRecorder?.onVideoFrame(outFrame)
                            videoSink?.onFrame(outFrame)
                            if (outFrame !== frame) {
                                outFrame.release()
                            }
                        }
                    })
                }
                capturer.initialize(surfaceTextureHelper, appContext, videoSource?.capturerObserver)
                capturer.startCapture(720, 1280, 30)
                localVideoTrack = peerConnectionFactory.createVideoTrack("vyora_video_0", videoSource).apply {
                    setEnabled(true)
                }
                localRenderer?.let { renderer ->
                    mainHandler.post {
                        runCatching { localVideoTrack?.addSink(renderer) }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize local WebRTC camera/audio", e)
            _connectionState.value = WebRtcConnectionState.FAILED
        }
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        if (isReleased) return
        if (localRenderer !== renderer) {
            localRenderer = renderer
            runCatching {
                renderer.init(eglBase.eglBaseContext, null)
                renderer.setMirror(currentFrontCamera)
                renderer.setEnableHardwareScaler(true)
                localVideoTrack?.addSink(renderer)
            }
        }
    }

    fun detachLocalRenderer(renderer: SurfaceViewRenderer) {
        runCatching { localVideoTrack?.removeSink(renderer) }
        if (localRenderer === renderer) {
            localRenderer = null
        }
        runCatching { renderer.release() }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        if (isReleased) return
        if (remoteRenderer !== renderer) {
            remoteRenderer = renderer
            runCatching {
                renderer.init(eglBase.eglBaseContext, null)
                renderer.setMirror(false)
                renderer.setEnableHardwareScaler(true)
                remoteVideoTrack?.addSink(renderer)
            }
        }
    }

    fun detachRemoteRenderer(renderer: SurfaceViewRenderer) {
        runCatching { remoteVideoTrack?.removeSink(renderer) }
        if (remoteRenderer === renderer) {
            remoteRenderer = null
        }
        runCatching { renderer.release() }
    }

    fun setMicMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun switchCamera() {
        val capturer = videoCapturer ?: return
        capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                currentFrontCamera = isFront
                FaceFilterProcessor.resetSmoothing()
                mainHandler.post {
                    runCatching { localRenderer?.setMirror(isFront) }
                }
            }

            override fun onCameraSwitchError(errorDescription: String?) {
                Log.w(TAG, "Camera switch error: $errorDescription")
            }
        })
    }

    /** Host side: creates an offer for a newly arrived viewer peerId. */
    fun createOfferForViewer(viewerPeerId: String) {
        if (!isHost || isReleased || viewerPeerId.isBlank()) return
        if (peerConnections.containsKey(viewerPeerId)) return
        val pc = createOrGetPeerConnection(viewerPeerId) ?: return
        localAudioTrack?.let { pc.addTrack(it, listOf("vyora_live_stream")) }
        localVideoTrack?.let { pc.addTrack(it, listOf("vyora_live_stream")) }

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(object : SimpleSdpObserver("hostCreateOffer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                val sdp = desc ?: return
                pc.setLocalDescription(object : SimpleSdpObserver("hostSetLocalOffer") {
                    override fun onSetSuccess() {
                        onLocalOfferReady(viewerPeerId, sdp.description)
                    }
                }, sdp)
            }
        }, constraints)
    }

    /** Host side: applies incoming viewer SDP Answer. */
    fun applyViewerAnswer(viewerPeerId: String, answerSdp: String) {
        if (!isHost || isReleased || answerSdp.isBlank()) return
        if (!remoteAnswerApplied.add(viewerPeerId)) return
        val pc = peerConnections[viewerPeerId] ?: return
        val desc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(SimpleSdpObserver("hostSetRemoteAnswer"), desc)
    }

    /** Viewer side: applies host SDP Offer and creates SDP Answer. */
    fun applyHostOfferAndCreateAnswer(viewerPeerId: String, offerSdp: String) {
        if (isHost || isReleased || offerSdp.isBlank()) return
        if (!remoteOfferApplied.add(viewerPeerId)) return
        val pc = createOrGetPeerConnection(viewerPeerId) ?: return
        _connectionState.value = WebRtcConnectionState.CONNECTING
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver("viewerSetRemoteOffer") {
            override fun onSetSuccess() {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                }
                pc.createAnswer(object : SimpleSdpObserver("viewerCreateAnswer") {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        val answer = desc ?: return
                        pc.setLocalDescription(object : SimpleSdpObserver("viewerSetLocalAnswer") {
                            override fun onSetSuccess() {
                                onLocalAnswerReady(viewerPeerId, answer.description)
                            }
                        }, answer)
                    }
                }, constraints)
            }
        }, remoteDesc)
    }

    fun applyRemoteIceCandidates(peerId: String, candidates: List<IceCandidatePayload>) {
        if (isReleased || candidates.isEmpty()) return
        val pc = peerConnections[peerId] ?: return
        val seen = appliedRemoteCandidates.getOrPut(peerId) { HashSet() }
        candidates.forEach { item ->
            val dedupKey = "${item.sdpMid}:${item.sdpMLineIndex}:${item.candidate}"
            if (item.candidate.isNotBlank() && seen.add(dedupKey)) {
                pc.addIceCandidate(IceCandidate(item.sdpMid, item.sdpMLineIndex, item.candidate))
            }
        }
    }

    fun removeViewerPeer(viewerPeerId: String) {
        remoteOfferApplied.remove(viewerPeerId)
        remoteAnswerApplied.remove(viewerPeerId)
        appliedRemoteCandidates.remove(viewerPeerId)
        peerConnections.remove(viewerPeerId)?.let { pc ->
            runCatching { pc.close() }
            runCatching { pc.dispose() }
        }
    }

    private fun createOrGetPeerConnection(peerId: String): PeerConnection? {
        peerConnections[peerId]?.let { return it }
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        _connectionState.value = WebRtcConnectionState.CONNECTED
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        _connectionState.value = WebRtcConnectionState.FAILED
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        if (!isHost) _connectionState.value = WebRtcConnectionState.CONNECTING
                    }
                    else -> Unit
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit

            override fun onIceCandidate(candidate: IceCandidate?) {
                val c = candidate ?: return
                onLocalIceCandidate(
                    peerId,
                    IceCandidatePayload(
                        sdpMid = c.sdpMid ?: "0",
                        sdpMLineIndex = c.sdpMLineIndex,
                        candidate = c.sdp
                    )
                )
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null) {
                    bindRemoteVideoTrack(track)
                }
            }

            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dc: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    bindRemoteVideoTrack(track)
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                    track.setVolume(1.0)
                }
            }

            override fun onTrack(transceiver: org.webrtc.RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    bindRemoteVideoTrack(track)
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                    track.setVolume(1.0)
                }
            }
        }
        val pc = peerConnectionFactory.createPeerConnection(rtcConfig, observer)
        if (pc != null) {
            peerConnections[peerId] = pc
        }
        return pc
    }

    private fun bindRemoteVideoTrack(track: VideoTrack) {
        track.setEnabled(true)
        remoteVideoTrack = track
        _hasRemoteVideo.value = true
        mainHandler.post {
            remoteRenderer?.let { renderer ->
                runCatching { track.addSink(renderer) }
            }
        }
    }

    private fun createCameraCapturer(preferFront: Boolean): CameraVideoCapturer? {
        val enumerator: CameraEnumerator = if (Camera2Enumerator.isSupported(appContext)) {
            Camera2Enumerator(appContext)
        } else {
            Camera1Enumerator(false)
        }
        val names = enumerator.deviceNames
        val preferredName = names.firstOrNull { name ->
            if (preferFront) enumerator.isFrontFacing(name) else enumerator.isBackFacing(name)
        } ?: names.firstOrNull()
        return preferredName?.let { enumerator.createCapturer(it, null) }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        stopAndFinalizeReplay()
        restoreAudioMode()
        peerConnections.values.forEach { pc ->
            runCatching { pc.close() }
            runCatching { pc.dispose() }
        }
        peerConnections.clear()
        runCatching {
            localRenderer?.let { localVideoTrack?.removeSink(it) }
        }
        runCatching {
            remoteRenderer?.let { remoteVideoTrack?.removeSink(it) }
        }
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        runCatching { localVideoTrack?.dispose() }
        runCatching { localAudioTrack?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { surfaceTextureHelper?.dispose() }
        runCatching { audioDeviceModule.release() }
        runCatching { peerConnectionFactory.dispose() }
        runCatching { eglBase.release() }
    }

    private open class SimpleSdpObserver(private val tagName: String) : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "$tagName create failed: $error")
        }

        override fun onSetFailure(error: String?) {
            Log.w(TAG, "$tagName set failed: $error")
        }
    }

    companion object {
        private const val TAG = "WebRtcLiveManager"
        @Volatile
        private var factoryInitialized = false

        @Synchronized
        private fun ensureFactoryInitialized(context: Context) {
            if (!factoryInitialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
                factoryInitialized = true
            }
        }
    }
}
