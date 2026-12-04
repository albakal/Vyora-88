package com.example.live

import android.content.Context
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
 * Free, cardless multi-host WebRTC live video + audio manager backed by Google public STUN servers
 * and Firestore realtime signaling (/live_streams/{streamId}/peers/{broadcasterId}__{receiverId}).
 * Supports 1 host + up to 3 co-hosts broadcasting simultaneously (up to 4 split-screen speakers).
 */
class WebRtcLiveManager(
    context: Context,
    private val isPrimaryHost: Boolean,
    private val onLocalOfferReady: (peerDocId: String, sdp: String) -> Unit = { _, _ -> },
    private val onLocalAnswerReady: (peerDocId: String, sdp: String) -> Unit = { _, _ -> },
    private val onLocalIceCandidate: (peerDocId: String, fromBroadcaster: Boolean, candidate: IceCandidatePayload) -> Unit = { _, _, _ -> },
    private val onPeerConnectionFailed: (peerDocId: String, isOutboundBroadcaster: Boolean) -> Unit = { _, _ -> }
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
    private val remoteRenderers = LinkedHashMap<String, SurfaceViewRenderer>()
    private val remoteVideoTrackMap = LinkedHashMap<String, VideoTrack>()
    private val remoteAudioSpeakerMap = LinkedHashMap<String, AudioTrack>()
    private val remoteAudioTracks = LinkedHashMap<String, AudioTrack>()
    @Volatile
    private var isRemoteAudioMuted: Boolean = false
    @Volatile
    private var isLocalAudioOnlyMode: Boolean = false

    private val stateLock = Any()
    private val peerConnections = LinkedHashMap<String, PeerConnection>()
    private val outboundPeerIds = HashSet<String>()
    private val pendingOfferPeerIds = LinkedHashSet<String>()
    private val inboundPeerToSpeaker = HashMap<String, String>()
    private val appliedRemoteCandidates = LinkedHashMap<String, MutableSet<String>>()
    private val pendingRemoteCandidates = LinkedHashMap<String, MutableList<IceCandidatePayload>>()
    private val remoteDescriptionSet = HashSet<String>()
    private val remoteOfferApplied = HashSet<String>()
    private val remoteAnswerApplied = HashSet<String>()

    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerState: Boolean = false
    private var isReleased = false
    private var currentFrontCamera = true

    @Volatile
    private var isBroadcasterActive: Boolean = isPrimaryHost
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

    private val _remoteVideoSpeakerIds = MutableStateFlow<Set<String>>(emptySet())
    val remoteVideoSpeakerIds: StateFlow<Set<String>> = _remoteVideoSpeakerIds.asStateFlow()

    private val _remoteAudioSpeakerIds = MutableStateFlow<Set<String>>(emptySet())
    val remoteAudioSpeakerIds: StateFlow<Set<String>> = _remoteAudioSpeakerIds.asStateFlow()

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    private val _hasLocalVideo = MutableStateFlow(false)
    val hasLocalVideo: StateFlow<Boolean> = _hasLocalVideo.asStateFlow()

    private val _hasLocalAudio = MutableStateFlow(false)
    val hasLocalAudio: StateFlow<Boolean> = _hasLocalAudio.asStateFlow()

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
        _connectionState.value = if (isPrimaryHost) {
            WebRtcConnectionState.CONNECTED
        } else {
            WebRtcConnectionState.CONNECTING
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

    fun setRemoteAudioMuted(muted: Boolean) {
        isRemoteAudioMuted = muted
        remoteAudioTracks.values.forEach { track ->
            runCatching { track.setVolume(if (muted) 0.0 else 1.0) }
        }
    }

    fun startRecordingReplay(outputFile: File) {
        if (!isPrimaryHost || isReleased || liveRecorder != null) return
        liveRecorder = LiveBroadcastRecorder(outputFile)
        _isRecordingReplay.value = true
    }

    fun stopAndFinalizeReplay(): File? {
        _isRecordingReplay.value = false
        val rec = liveRecorder ?: return null
        liveRecorder = null
        return rec.stopAndFinalize()
    }

    fun startLocalAudioOnlyMedia() {
        synchronized(stateLock) {
            if (isReleased) return
            if (isLocalAudioOnlyMode && localAudioTrack != null) return
            isBroadcasterActive = true
            isLocalAudioOnlyMode = true
        }
        // Tear down any previous camera capture tracks if switching from video to audio-only
        runCatching { localRenderer?.let { localVideoTrack?.removeSink(it) } }
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        runCatching { localVideoTrack?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { surfaceTextureHelper?.dispose() }
        videoCapturer = null
        localVideoTrack = null
        videoSource = null
        surfaceTextureHelper = null
        _hasLocalVideo.value = false

        try {
            if (audioSource == null || localAudioTrack == null) {
                val audioConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                }
                audioSource = peerConnectionFactory.createAudioSource(audioConstraints)
                localAudioTrack = peerConnectionFactory.createAudioTrack("vyora_audio_0", audioSource).apply {
                    setEnabled(true)
                }
            }
            _hasLocalAudio.value = true
            _connectionState.value = WebRtcConnectionState.CONNECTED
            val queuedPeers = synchronized(stateLock) {
                val items = pendingOfferPeerIds.toList()
                pendingOfferPeerIds.clear()
                items
            }
            queuedPeers.forEach { queuedPeerId ->
                createOfferForReceiver(queuedPeerId)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize local WebRTC audio-only mic", e)
            _connectionState.value = WebRtcConnectionState.FAILED
        }
    }

    fun startLocalMedia(recordingOutputFile: File? = null) {
        synchronized(stateLock) {
            if (isReleased || (localVideoTrack != null && !isLocalAudioOnlyMode)) return
            isBroadcasterActive = true
            isLocalAudioOnlyMode = false
        }
        if (recordingOutputFile != null && isPrimaryHost) {
            startRecordingReplay(recordingOutputFile)
        }
        try {
            if (audioSource == null || localAudioTrack == null) {
                val audioConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                }
                audioSource = peerConnectionFactory.createAudioSource(audioConstraints)
                localAudioTrack = peerConnectionFactory.createAudioTrack("vyora_audio_0", audioSource).apply {
                    setEnabled(true)
                }
            }
            _hasLocalAudio.value = true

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

                            if (isPrimaryHost) {
                                liveRecorder?.onVideoFrame(outFrame)
                            }
                            videoSink?.onFrame(outFrame)
                            if (outFrame !== frame) {
                                outFrame.release()
                            }
                        }
                    })
                }
                capturer.initialize(surfaceTextureHelper, appContext, videoSource?.capturerObserver)
                try {
                    capturer.startCapture(720, 1280, 30)
                } catch (captureErr: Exception) {
                    Log.w(TAG, "720p capture failed, falling back to 480x640@24fps", captureErr)
                    capturer.startCapture(480, 640, 24)
                }
                localVideoTrack = peerConnectionFactory.createVideoTrack("vyora_video_0", videoSource).apply {
                    setEnabled(true)
                }
                _hasLocalVideo.value = true
                localRenderer?.let { renderer ->
                    mainHandler.post {
                        runCatching { localVideoTrack?.addSink(renderer) }
                    }
                }
                val queuedPeers = synchronized(stateLock) {
                    val items = pendingOfferPeerIds.toList()
                    pendingOfferPeerIds.clear()
                    items
                }
                queuedPeers.forEach { queuedPeerId ->
                    createOfferForReceiver(queuedPeerId)
                }
            } else {
                Log.e(TAG, "No camera capturer available on device")
                _connectionState.value = WebRtcConnectionState.FAILED
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize local WebRTC camera/audio", e)
            _connectionState.value = WebRtcConnectionState.FAILED
        }
    }

    fun stopLocalMediaForDemotion() {
        if (isPrimaryHost || isReleased) return
        isBroadcasterActive = false
        isLocalAudioOnlyMode = false
        _hasLocalVideo.value = false
        _hasLocalAudio.value = false
        val outboundSnapshot = synchronized(stateLock) {
            pendingOfferPeerIds.clear()
            outboundPeerIds.toList()
        }
        outboundSnapshot.forEach { peerDocId ->
            removePeer(peerDocId)
        }
        runCatching { localRenderer?.let { localVideoTrack?.removeSink(it) } }
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        runCatching { localVideoTrack?.dispose() }
        runCatching { localAudioTrack?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { surfaceTextureHelper?.dispose() }
        videoCapturer = null
        localVideoTrack = null
        localAudioTrack = null
        videoSource = null
        audioSource = null
        surfaceTextureHelper = null
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        if (isReleased) return
        if (localRenderer !== renderer) {
            localRenderer = renderer
            runCatching {
                renderer.init(eglBase.eglBaseContext, null)
            }
            runCatching {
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

    fun attachRemoteRenderer(speakerId: String, renderer: SurfaceViewRenderer) {
        if (isReleased || speakerId.isBlank()) return
        if (remoteRenderers[speakerId] !== renderer) {
            remoteRenderers[speakerId] = renderer
            runCatching {
                renderer.init(eglBase.eglBaseContext, null)
            }
            runCatching {
                renderer.setMirror(false)
                renderer.setEnableHardwareScaler(true)
                remoteVideoTrackMap[speakerId]?.addSink(renderer)
            }
        }
    }

    fun detachRemoteRenderer(speakerId: String, renderer: SurfaceViewRenderer) {
        runCatching { remoteVideoTrackMap[speakerId]?.removeSink(renderer) }
        if (remoteRenderers[speakerId] === renderer) {
            remoteRenderers.remove(speakerId)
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

    /** Broadcaster side (Host or Co-Host): creates an offer for a receiver peerDocId (`{myUid}__{receiverUid}`). */
    fun createOfferForReceiver(peerDocId: String) {
        if (!isBroadcasterActive || isReleased || peerDocId.isBlank()) return
        val audioOnlySnapshot: Boolean
        val pc: PeerConnection = synchronized(stateLock) {
            audioOnlySnapshot = isLocalAudioOnlyMode
            val mediaReady = localAudioTrack != null && (audioOnlySnapshot || localVideoTrack != null)
            if (!mediaReady) {
                pendingOfferPeerIds.add(peerDocId)
                return
            }
            if (peerConnections.containsKey(peerDocId)) return
            outboundPeerIds.add(peerDocId)
            createOrGetPeerConnection(peerDocId, isOutboundBroadcaster = true)
        } ?: return

        localAudioTrack?.let { pc.addTrack(it, listOf("vyora_live_stream")) }
        if (!audioOnlySnapshot) {
            localVideoTrack?.let { pc.addTrack(it, listOf("vyora_live_stream")) }
            rebalanceOutboundVideoEncoders()
        }

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(object : SimpleSdpObserver("broadcasterCreateOffer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                val sdp = desc ?: return
                pc.setLocalDescription(object : SimpleSdpObserver("broadcasterSetLocalOffer") {
                    override fun onSetSuccess() {
                        onLocalOfferReady(peerDocId, sdp.description)
                    }
                }, sdp)
            }
        }, constraints)
    }

    /** Broadcaster side: applies incoming receiver SDP Answer. */
    fun applyReceiverAnswer(peerDocId: String, answerSdp: String) {
        if (!isBroadcasterActive || isReleased || answerSdp.isBlank()) return
        val pc = synchronized(stateLock) {
            if (!remoteAnswerApplied.add(peerDocId)) return
            peerConnections[peerDocId]
        } ?: return
        val desc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver("broadcasterSetRemoteAnswer") {
            override fun onSetSuccess() {
                flushPendingIceCandidates(peerDocId, pc)
            }
        }, desc)
    }

    /** Receiver side: applies a speaker's SDP Offer and creates SDP Answer. */
    fun applySpeakerOfferAndCreateAnswer(peerDocId: String, speakerId: String, offerSdp: String) {
        if (isReleased || offerSdp.isBlank() || peerDocId.isBlank() || speakerId.isBlank()) return
        val pc = synchronized(stateLock) {
            if (!remoteOfferApplied.add(peerDocId)) return
            inboundPeerToSpeaker[peerDocId] = speakerId
            createOrGetPeerConnection(peerDocId, isOutboundBroadcaster = false)
        } ?: return
        if (!isBroadcasterActive) {
            _connectionState.value = WebRtcConnectionState.CONNECTING
        }
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver("receiverSetRemoteOffer") {
            override fun onSetSuccess() {
                flushPendingIceCandidates(peerDocId, pc)
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                }
                pc.createAnswer(object : SimpleSdpObserver("receiverCreateAnswer") {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        val answer = desc ?: return
                        pc.setLocalDescription(object : SimpleSdpObserver("receiverSetLocalAnswer") {
                            override fun onSetSuccess() {
                                onLocalAnswerReady(peerDocId, answer.description)
                            }
                        }, answer)
                    }
                }, constraints)
            }
        }, remoteDesc)
    }

    fun applyRemoteIceCandidates(peerDocId: String, candidates: List<IceCandidatePayload>) {
        if (isReleased || candidates.isEmpty()) return
        val toAddNow = mutableListOf<IceCandidatePayload>()
        val pc: PeerConnection?
        synchronized(stateLock) {
            pc = peerConnections[peerDocId] ?: return
            val seen = appliedRemoteCandidates.getOrPut(peerDocId) { HashSet() }
            val ready = peerDocId in remoteDescriptionSet
            candidates.forEach { item ->
                val dedupKey = "${item.sdpMid}:${item.sdpMLineIndex}:${item.candidate}"
                if (item.candidate.isNotBlank() && seen.add(dedupKey)) {
                    if (ready) {
                        toAddNow.add(item)
                    } else {
                        pendingRemoteCandidates.getOrPut(peerDocId) { mutableListOf() }.add(item)
                    }
                }
            }
        }
        toAddNow.forEach { item ->
            runCatching {
                pc?.addIceCandidate(IceCandidate(item.sdpMid, item.sdpMLineIndex, item.candidate))
            }
        }
    }

    private fun flushPendingIceCandidates(peerDocId: String, pc: PeerConnection) {
        val buffered = synchronized(stateLock) {
            remoteDescriptionSet.add(peerDocId)
            pendingRemoteCandidates.remove(peerDocId)?.toList().orEmpty()
        }
        buffered.forEach { item ->
            runCatching {
                pc.addIceCandidate(IceCandidate(item.sdpMid, item.sdpMLineIndex, item.candidate))
            }
        }
    }

    private fun rebalanceOutboundVideoEncoders() {
        val (activeCount, connectionsSnapshot) = synchronized(stateLock) {
            outboundPeerIds.size to outboundPeerIds.mapNotNull { peerConnections[it] }
        }
        if (activeCount == 0) return
        val (maxBitrateBps, maxFramerate, scaleDown) = when {
            activeCount <= 2 -> Triple(1_100_000, 30, 1.0)
            activeCount <= 4 -> Triple(750_000, 24, 1.25)
            activeCount <= 8 -> Triple(480_000, 20, 1.5)
            else -> Triple(320_000, 15, 2.0)
        }
        connectionsSnapshot.forEach { pc ->
            runCatching {
                pc.senders
                    .filter { it.track()?.kind() == "video" }
                    .forEach { sender ->
                        val params = sender.parameters
                        params.encodings.forEach { enc ->
                            enc.maxBitrateBps = maxBitrateBps
                            enc.maxFramerate = maxFramerate
                            enc.scaleResolutionDownBy = scaleDown
                        }
                        sender.parameters = params
                    }
            }
        }
    }

    fun removePeer(peerDocId: String) {
        val (wasOutbound, speakerId, pc) = synchronized(stateLock) {
            val outboundRemoved = outboundPeerIds.remove(peerDocId)
            pendingOfferPeerIds.remove(peerDocId)
            val spk = inboundPeerToSpeaker.remove(peerDocId)
            remoteOfferApplied.remove(peerDocId)
            remoteAnswerApplied.remove(peerDocId)
            remoteDescriptionSet.remove(peerDocId)
            appliedRemoteCandidates.remove(peerDocId)
            pendingRemoteCandidates.remove(peerDocId)
            Triple(outboundRemoved, spk, peerConnections.remove(peerDocId))
        }
        pc?.let {
            runCatching { it.close() }
            runCatching { it.dispose() }
        }
        if (wasOutbound) {
            rebalanceOutboundVideoEncoders()
        }
        if (speakerId != null) {
            val stillHasInbound = synchronized(stateLock) { inboundPeerToSpeaker.containsValue(speakerId) }
            if (!stillHasInbound) {
                val track = remoteVideoTrackMap.remove(speakerId)
                val renderer = remoteRenderers[speakerId]
                if (track != null && renderer != null) {
                    mainHandler.post { runCatching { track.removeSink(renderer) } }
                }
                remoteAudioSpeakerMap.remove(speakerId)
                _remoteVideoSpeakerIds.value = remoteVideoTrackMap.keys.toSet()
                _remoteAudioSpeakerIds.value = remoteAudioSpeakerMap.keys.toSet()
                _hasRemoteVideo.value = remoteVideoTrackMap.isNotEmpty()
            }
        }
    }

    fun removeSpeakerInboundConnections(speakerId: String) {
        val matchingPeers = synchronized(stateLock) {
            inboundPeerToSpeaker.entries
                .filter { it.value == speakerId }
                .map { it.key }
        }
        matchingPeers.forEach { removePeer(it) }
    }

    private fun createOrGetPeerConnection(peerDocId: String, isOutboundBroadcaster: Boolean): PeerConnection? {
        peerConnections[peerDocId]?.let { return it }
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
                        if (!isBroadcasterActive && remoteVideoTrackMap.isEmpty()) {
                            _connectionState.value = WebRtcConnectionState.FAILED
                        }
                        mainHandler.post {
                            if (!isReleased) {
                                onPeerConnectionFailed(peerDocId, isOutboundBroadcaster)
                            }
                        }
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        if (!isBroadcasterActive && remoteVideoTrackMap.isEmpty()) {
                            _connectionState.value = WebRtcConnectionState.CONNECTING
                        }
                    }
                    else -> Unit
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit

            override fun onIceCandidate(candidate: IceCandidate?) {
                val c = candidate ?: return
                onLocalIceCandidate(
                    peerDocId,
                    isOutboundBroadcaster,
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
                val speakerId = synchronized(stateLock) { inboundPeerToSpeaker[peerDocId] } ?: return
                if (track != null) {
                    bindRemoteVideoTrack(speakerId, track)
                }
            }

            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dc: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    val speakerId = synchronized(stateLock) { inboundPeerToSpeaker[peerDocId] } ?: return
                    bindRemoteVideoTrack(speakerId, track)
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                    remoteAudioTracks[peerDocId] = track
                    track.setVolume(if (isRemoteAudioMuted) 0.0 else 1.0)
                    synchronized(stateLock) { inboundPeerToSpeaker[peerDocId] }?.let { spkId ->
                        remoteAudioSpeakerMap[spkId] = track
                        _remoteAudioSpeakerIds.value = remoteAudioSpeakerMap.keys.toSet()
                    }
                }
            }

            override fun onTrack(transceiver: org.webrtc.RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    val speakerId = synchronized(stateLock) { inboundPeerToSpeaker[peerDocId] } ?: return
                    bindRemoteVideoTrack(speakerId, track)
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                    remoteAudioTracks[peerDocId] = track
                    track.setVolume(if (isRemoteAudioMuted) 0.0 else 1.0)
                    synchronized(stateLock) { inboundPeerToSpeaker[peerDocId] }?.let { spkId ->
                        remoteAudioSpeakerMap[spkId] = track
                        _remoteAudioSpeakerIds.value = remoteAudioSpeakerMap.keys.toSet()
                    }
                }
            }
        }
        val pc = peerConnectionFactory.createPeerConnection(rtcConfig, observer)
        if (pc != null) {
            peerConnections[peerDocId] = pc
        }
        return pc
    }

    private fun bindRemoteVideoTrack(speakerId: String, track: VideoTrack) {
        track.setEnabled(true)
        remoteVideoTrackMap[speakerId] = track
        _remoteVideoSpeakerIds.value = remoteVideoTrackMap.keys.toSet()
        _hasRemoteVideo.value = true
        mainHandler.post {
            remoteRenderers[speakerId]?.let { renderer ->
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
        synchronized(stateLock) {
            peerConnections.values.forEach { pc ->
                runCatching { pc.close() }
                runCatching { pc.dispose() }
            }
            peerConnections.clear()
            outboundPeerIds.clear()
            pendingOfferPeerIds.clear()
            inboundPeerToSpeaker.clear()
            remoteOfferApplied.clear()
            remoteAnswerApplied.clear()
            remoteDescriptionSet.clear()
            appliedRemoteCandidates.clear()
            pendingRemoteCandidates.clear()
        }
        runCatching {
            localRenderer?.let { localVideoTrack?.removeSink(it) }
        }
        remoteRenderers.forEach { (speakerId, renderer) ->
            runCatching { remoteVideoTrackMap[speakerId]?.removeSink(renderer) }
        }
        remoteRenderers.clear()
        remoteVideoTrackMap.clear()
        remoteAudioSpeakerMap.clear()
        remoteAudioTracks.clear()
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
