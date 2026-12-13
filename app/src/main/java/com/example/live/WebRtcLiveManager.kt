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
import org.webrtc.RendererCommon
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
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
import java.util.Collections
import java.util.WeakHashMap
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
 * Multi-host WebRTC live video + audio manager backed by STUN + TURN ICE servers
 * and Firestore realtime signaling (/live_streams/{streamId}/peers/{broadcasterId}__{receiverId}).
 * Supports 1 host + up to 3 co-hosts broadcasting simultaneously (up to 4 split-screen speakers)
 * and unlimited concurrent viewers.
 */
class WebRtcLiveManager(
    context: Context,
    private val isPrimaryHost: Boolean,
    private val onLocalOfferReady: (peerDocId: String, sessionNonce: String, sdp: String) -> Unit = { _, _, _ -> },
    private val onLocalAnswerReady: (peerDocId: String, sessionNonce: String, sdp: String) -> Unit = { _, _, _ -> },
    private val onLocalIceCandidate: (
        peerDocId: String,
        fromBroadcaster: Boolean,
        sessionNonce: String,
        candidate: IceCandidatePayload
    ) -> Unit = { _, _, _, _ -> },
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

    private val mediaLock = Any()
    private var localRenderer: SurfaceViewRenderer? = null
    private val initializedRenderers: MutableSet<SurfaceViewRenderer> =
        Collections.newSetFromMap(WeakHashMap())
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
    private val peerSessionNonces = HashMap<String, String>()
    private val outboundPeerIds = HashSet<String>()
    private val pendingOfferPeers = LinkedHashMap<String, String>() // peerDocId -> sessionNonce
    private val inboundPeerToSpeaker = HashMap<String, String>()
    private val appliedRemoteCandidates = LinkedHashMap<String, MutableSet<String>>()
    private val pendingRemoteCandidates = LinkedHashMap<String, MutableList<IceCandidatePayload>>()
    private val remoteDescriptionSet = HashSet<String>()
    private val remoteOfferSignatures = HashMap<String, String>()
    private val remoteAnswerSignatures = HashMap<String, String>()

    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerState: Boolean = false
    @Volatile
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

    private val _renderedVideoSpeakerIds = MutableStateFlow<Set<String>>(emptySet())
    val renderedVideoSpeakerIds: StateFlow<Set<String>> = _renderedVideoSpeakerIds.asStateFlow()

    private val _remoteAudioSpeakerIds = MutableStateFlow<Set<String>>(emptySet())
    val remoteAudioSpeakerIds: StateFlow<Set<String>> = _remoteAudioSpeakerIds.asStateFlow()

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    private val _hasLocalVideo = MutableStateFlow(false)
    val hasLocalVideo: StateFlow<Boolean> = _hasLocalVideo.asStateFlow()

    private val _hasLocalAudio = MutableStateFlow(false)
    val hasLocalAudio: StateFlow<Boolean> = _hasLocalAudio.asStateFlow()

    private val _lastErrorReason = MutableStateFlow<String?>(null)
    val lastErrorReason: StateFlow<String?> = _lastErrorReason.asStateFlow()

    private val iceServers: List<PeerConnection.IceServer> = WebRtcIceConfig.buildIceServers()

    init {
        ensureFactoryInitialized(appContext)
        audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                    Log.w(TAG, "AudioRecord init error: $errorMessage")
                }

                override fun onWebRtcAudioRecordStartError(
                    errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                    errorMessage: String?
                ) {
                    Log.w(TAG, "AudioRecord start error ($errorCode): $errorMessage")
                }

                override fun onWebRtcAudioRecordError(errorMessage: String?) {
                    Log.w(TAG, "AudioRecord error: $errorMessage")
                }
            })
            .setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                    Log.w(TAG, "AudioTrack init error: $errorMessage")
                }

                override fun onWebRtcAudioTrackStartError(
                    errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                    errorMessage: String?
                ) {
                    Log.w(TAG, "AudioTrack start error ($errorCode): $errorMessage")
                }

                override fun onWebRtcAudioTrackError(errorMessage: String?) {
                    Log.w(TAG, "AudioTrack error: $errorMessage")
                }
            })
            .setSamplesReadyCallback { audioSamples ->
                liveRecorder?.onAudioSamples(audioSamples)
            }
            .createAudioDeviceModule()

        // Use Constrained Baseline H.264 (enableH264HighProfile = false) + VP8 for reliable hardware/software decode across all Android SoCs.
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, false)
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

    fun snapshotOutboundPeerIds(): Set<String> = synchronized(stateLock) {
        outboundPeerIds.toSet()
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
        val snapshot = synchronized(mediaLock) { remoteAudioTracks.values.toList() }
        snapshot.forEach { track ->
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
        teardownLocalVideoOnly()

        try {
            ensureLocalAudioTrack()
            _hasLocalAudio.value = localAudioTrack != null
            _connectionState.value = WebRtcConnectionState.CONNECTED
            _lastErrorReason.value = null
            flushQueuedOffers()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize local WebRTC audio-only mic", e)
            _lastErrorReason.value = e.localizedMessage ?: "Microphone init failed"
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
            ensureLocalAudioTrack()
            _hasLocalAudio.value = localAudioTrack != null

            val capturerSpec = createCameraCapturer(preferFront = currentFrontCamera)
            if (capturerSpec != null) {
                val (capturer, captureWidth, captureHeight, captureFps) = capturerSpec
                videoCapturer = capturer
                surfaceTextureHelper = SurfaceTextureHelper.create("VyoraCaptureThread", eglBase.eglBaseContext)
                videoSource = peerConnectionFactory.createVideoSource(capturer.isScreencast).apply {
                    setVideoProcessor(object : VideoProcessor {
                        @Volatile
                        private var videoSink: VideoSink? = null

                        override fun setSink(sink: VideoSink?) {
                            videoSink = sink
                        }

                        override fun onCapturerStarted(success: Boolean) {
                            if (!success) {
                                Log.w(TAG, "Camera capturer started=false")
                            }
                        }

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

                            // Forward live WebRTC frame FIRST before async replay encoding so broadcast never stalls
                            videoSink?.onFrame(outFrame)
                            if (isPrimaryHost) {
                                liveRecorder?.onVideoFrame(outFrame)
                            }
                            if (outFrame !== frame) {
                                outFrame.release()
                            }
                        }
                    })
                }
                capturer.initialize(surfaceTextureHelper, appContext, videoSource?.capturerObserver)
                startCapturerSafely(capturer, captureWidth, captureHeight, captureFps)
                localVideoTrack = peerConnectionFactory.createVideoTrack("vyora_video_0", videoSource).apply {
                    setEnabled(true)
                }
                _hasLocalVideo.value = true
                _lastErrorReason.value = null
                val track = localVideoTrack
                val renderer = synchronized(mediaLock) { localRenderer }
                if (track != null && renderer != null) {
                    mainHandler.post {
                        runCatching {
                            track.removeSink(renderer)
                            track.addSink(renderer)
                        }
                    }
                }
                _connectionState.value = WebRtcConnectionState.CONNECTED
                flushQueuedOffers()
            } else {
                Log.w(TAG, "No camera capturer available on device; falling back to audio-only broadcast")
                teardownLocalVideoOnly()
                synchronized(stateLock) { isLocalAudioOnlyMode = true }
                _hasLocalVideo.value = false
                _lastErrorReason.value = "Camera unavailable; streaming audio"
                if (localAudioTrack != null) {
                    _connectionState.value = WebRtcConnectionState.CONNECTED
                    flushQueuedOffers()
                } else {
                    _connectionState.value = WebRtcConnectionState.FAILED
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize local WebRTC camera/audio", e)
            teardownLocalVideoOnly()
            synchronized(stateLock) { isLocalAudioOnlyMode = true }
            _hasLocalVideo.value = false
            _lastErrorReason.value = e.localizedMessage ?: "Camera init error"
            if (localAudioTrack != null) {
                flushQueuedOffers()
            } else {
                _connectionState.value = WebRtcConnectionState.FAILED
            }
        }
    }

    private fun ensureLocalAudioTrack() {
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
    }

    private fun startCapturerSafely(
        capturer: CameraVideoCapturer,
        width: Int,
        height: Int,
        fps: Int
    ) {
        try {
            capturer.startCapture(width, height, fps)
        } catch (primaryErr: Exception) {
            Log.w(TAG, "Capture ${width}x${height}@$fps failed, trying 640x480@20fps", primaryErr)
            try {
                capturer.startCapture(640, 480, 20)
            } catch (fallbackErr: Exception) {
                Log.w(TAG, "Capture 640x480@20fps failed, trying 320x240@15fps", fallbackErr)
                capturer.startCapture(320, 240, 15)
            }
        }
    }

    private fun flushQueuedOffers() {
        val queued = synchronized(stateLock) {
            val items = pendingOfferPeers.entries.map { it.key to it.value }
            pendingOfferPeers.clear()
            items
        }
        queued.forEach { (peerDocId, nonce) ->
            createOfferForReceiver(peerDocId, nonce)
        }
    }

    private fun teardownLocalVideoOnly() {
        val renderer = synchronized(mediaLock) { localRenderer }
        val track = localVideoTrack
        if (renderer != null && track != null) {
            runCatching { track.removeSink(renderer) }
        }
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
    }

    fun stopLocalMediaForDemotion() {
        if (isPrimaryHost || isReleased) return
        isBroadcasterActive = false
        isLocalAudioOnlyMode = false
        _hasLocalVideo.value = false
        _hasLocalAudio.value = false
        val outboundSnapshot = synchronized(stateLock) {
            pendingOfferPeers.clear()
            outboundPeerIds.toList()
        }
        outboundSnapshot.forEach { peerDocId ->
            removePeer(peerDocId)
        }
        teardownLocalVideoOnly()
        runCatching { localAudioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        localAudioTrack = null
        audioSource = null
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        if (isReleased) return
        val needsInit = synchronized(mediaLock) {
            localRenderer = renderer
            initializedRenderers.add(renderer)
        }
        if (needsInit) {
            runCatching { renderer.init(eglBase.eglBaseContext, null) }
                .onFailure {
                    Log.w(TAG, "Local renderer init failed/already initialized", it)
                }
        }
        mainHandler.post {
            if (!isReleased) {
                runCatching {
                    renderer.setMirror(currentFrontCamera)
                    renderer.setEnableHardwareScaler(true)
                    renderer.setZOrderMediaOverlay(true)
                    localVideoTrack?.let { track ->
                        track.setEnabled(true)
                        track.removeSink(renderer)
                        track.addSink(renderer)
                    }
                }
            }
        }
    }

    fun detachLocalRenderer(renderer: SurfaceViewRenderer) {
        val track = localVideoTrack
        synchronized(mediaLock) {
            if (localRenderer === renderer) {
                localRenderer = null
            }
        }
        runCatching { track?.removeSink(renderer) }
        runCatching { renderer.clearImage() }
    }

    fun attachRemoteRenderer(speakerId: String, renderer: SurfaceViewRenderer) {
        if (isReleased || speakerId.isBlank()) return
        val (needsInit, track) = synchronized(mediaLock) {
            remoteRenderers[speakerId] = renderer
            val initNeeded = initializedRenderers.add(renderer)
            initNeeded to remoteVideoTrackMap[speakerId]
        }
        if (needsInit) {
            val events = object : RendererCommon.RendererEvents {
                override fun onFirstFrameRendered() {
                    mainHandler.post {
                        if (!isReleased) {
                            _renderedVideoSpeakerIds.value = _renderedVideoSpeakerIds.value + speakerId
                            _connectionState.value = WebRtcConnectionState.CONNECTED
                        }
                    }
                }

                override fun onFrameResolutionChanged(videoWidth: Int, videoHeight: Int, rotation: Int) = Unit
            }
            runCatching { renderer.init(eglBase.eglBaseContext, events) }
                .onFailure {
                    Log.w(TAG, "Remote renderer init failed for $speakerId", it)
                }
        }
        mainHandler.post {
            if (!isReleased) {
                runCatching {
                    renderer.setMirror(false)
                    renderer.setEnableHardwareScaler(true)
                    renderer.setZOrderMediaOverlay(true)
                    track?.let { t ->
                        t.setEnabled(true)
                        t.removeSink(renderer)
                        t.addSink(renderer)
                    }
                }
            }
        }
    }

    fun detachRemoteRenderer(speakerId: String, renderer: SurfaceViewRenderer) {
        val track = synchronized(mediaLock) {
            if (remoteRenderers[speakerId] === renderer) {
                remoteRenderers.remove(speakerId)
            }
            remoteVideoTrackMap[speakerId]
        }
        runCatching { track?.removeSink(renderer) }
        runCatching { renderer.clearImage() }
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
                    synchronized(mediaLock) {
                        localRenderer
                    }?.let { renderer ->
                        runCatching { renderer.setMirror(isFront) }
                    }
                }
            }

            override fun onCameraSwitchError(errorDescription: String?) {
                Log.w(TAG, "Camera switch error: $errorDescription")
            }
        })
    }

    /** Broadcaster side (Host or Co-Host): creates an offer for a receiver peerDocId (`{myUid}__{receiverUid}`). */
    fun createOfferForReceiver(peerDocId: String, sessionNonce: String = "") {
        if (!isBroadcasterActive || isReleased || peerDocId.isBlank()) return
        val existingToReplace = synchronized(stateLock) {
            val mediaReady = localAudioTrack != null && (isLocalAudioOnlyMode || localVideoTrack != null)
            if (!mediaReady) {
                pendingOfferPeers[peerDocId] = sessionNonce
                return
            }
            val existingPc = peerConnections[peerDocId]
            val existingNonce = peerSessionNonces[peerDocId]
            if (existingPc != null) {
                val isSameSession = existingNonce == sessionNonce
                val iceState = runCatching { existingPc.iceConnectionState() }.getOrNull()
                val isAlive = iceState != PeerConnection.IceConnectionState.FAILED &&
                    iceState != PeerConnection.IceConnectionState.CLOSED
                if (isSameSession && isAlive) {
                    return
                }
                true
            } else {
                false
            }
        }

        if (existingToReplace) {
            removePeer(peerDocId)
        }

        val audioOnlySnapshot: Boolean
        val pc: PeerConnection = synchronized(stateLock) {
            if (isReleased) return
            audioOnlySnapshot = isLocalAudioOnlyMode
            outboundPeerIds.add(peerDocId)
            peerSessionNonces[peerDocId] = sessionNonce
            createOrGetPeerConnection(peerDocId, isOutboundBroadcaster = true, sessionNonce = sessionNonce)
        } ?: return

        localAudioTrack?.let { pc.addTrack(it, listOf("vyora_live_stream")) }
        if (!audioOnlySnapshot) {
            localVideoTrack?.let { pc.addTrack(it, listOf("vyora_live_stream")) }
        }
        pc.transceivers.forEach { transceiver ->
            transceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_ONLY
        }

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(object : SimpleSdpObserver("broadcasterCreateOffer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                val rawSdp = desc?.description ?: return
                val preferredSdp = preferVp8Codec(rawSdp)
                val stillCurrent = synchronized(stateLock) {
                    !isReleased && peerConnections[peerDocId] === pc && peerSessionNonces[peerDocId] == sessionNonce
                }
                if (!stillCurrent) return
                val modifiedDesc = SessionDescription(SessionDescription.Type.OFFER, preferredSdp)
                pc.setLocalDescription(object : SimpleSdpObserver("broadcasterSetLocalOffer") {
                    override fun onSetSuccess() {
                        val valid = synchronized(stateLock) {
                            !isReleased && peerConnections[peerDocId] === pc && peerSessionNonces[peerDocId] == sessionNonce
                        }
                        if (valid) {
                            onLocalOfferReady(peerDocId, sessionNonce, preferredSdp)
                        }
                    }
                }, modifiedDesc)
            }
        }, constraints)
    }

    /** Broadcaster side: applies incoming receiver SDP Answer. */
    fun applyReceiverAnswer(peerDocId: String, answerSdp: String, sessionNonce: String = "") {
        if (!isBroadcasterActive || isReleased || answerSdp.isBlank()) return
        val preferredAnswer = preferVp8Codec(answerSdp)
        val signature = "${sessionNonce}:${preferredAnswer.hashCode()}"
        val pc = synchronized(stateLock) {
            val activeNonce = peerSessionNonces[peerDocId]
            if (activeNonce != null && sessionNonce.isNotBlank() && activeNonce != sessionNonce) {
                return
            }
            if (remoteAnswerSignatures[peerDocId] == signature) return
            remoteAnswerSignatures[peerDocId] = signature
            peerConnections[peerDocId]
        } ?: return
        val desc = SessionDescription(SessionDescription.Type.ANSWER, preferredAnswer)
        pc.setRemoteDescription(object : SimpleSdpObserver("broadcasterSetRemoteAnswer") {
            override fun onSetSuccess() {
                flushPendingIceCandidates(peerDocId, pc, sessionNonce)
                rebalanceOutboundVideoEncoders()
            }

            override fun onSetFailure(error: String?) {
                super.onSetFailure(error)
                synchronized(stateLock) {
                    if (remoteAnswerSignatures[peerDocId] == signature) {
                        remoteAnswerSignatures.remove(peerDocId)
                    }
                }
            }
        }, desc)
    }

    /** Receiver side: applies a speaker's SDP Offer and creates SDP Answer. */
    fun applySpeakerOfferAndCreateAnswer(
        peerDocId: String,
        speakerId: String,
        offerSdp: String,
        sessionNonce: String = ""
    ) {
        if (isReleased || offerSdp.isBlank() || peerDocId.isBlank() || speakerId.isBlank()) return
        val preferredOffer = preferVp8Codec(offerSdp)
        val signature = "${sessionNonce}:${preferredOffer.hashCode()}"
        val (alreadyApplied, needReplaceExisting) = synchronized(stateLock) {
            val sameSig = remoteOfferSignatures[peerDocId] == signature
            val existingPc = peerConnections[peerDocId]
            val alive = existingPc != null && runCatching {
                val st = existingPc.iceConnectionState()
                st != PeerConnection.IceConnectionState.FAILED && st != PeerConnection.IceConnectionState.CLOSED
            }.getOrDefault(false)
            if (sameSig && alive) {
                true to false
            } else {
                false to (existingPc != null)
            }
        }
        if (alreadyApplied) return
        if (needReplaceExisting) {
            removePeer(peerDocId)
        }

        val pc = synchronized(stateLock) {
            if (isReleased) return
            remoteOfferSignatures[peerDocId] = signature
            peerSessionNonces[peerDocId] = sessionNonce
            inboundPeerToSpeaker[peerDocId] = speakerId
            createOrGetPeerConnection(peerDocId, isOutboundBroadcaster = false, sessionNonce = sessionNonce)
        } ?: return

        if (!isBroadcasterActive) {
            _connectionState.value = WebRtcConnectionState.CONNECTING
        }
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, preferredOffer)
        pc.setRemoteDescription(object : SimpleSdpObserver("receiverSetRemoteOffer") {
            override fun onSetSuccess() {
                val stillCurrent = synchronized(stateLock) {
                    !isReleased && peerConnections[peerDocId] === pc && peerSessionNonces[peerDocId] == sessionNonce
                }
                if (!stillCurrent) return
                flushPendingIceCandidates(peerDocId, pc, sessionNonce)

                pc.transceivers.forEach { transceiver ->
                    transceiver.direction = RtpTransceiver.RtpTransceiverDirection.RECV_ONLY
                }

                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                }
                pc.createAnswer(object : SimpleSdpObserver("receiverCreateAnswer") {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        val rawAnswer = desc?.description ?: return
                        val preferredAnswer = preferVp8Codec(rawAnswer)
                        val valid = synchronized(stateLock) {
                            !isReleased && peerConnections[peerDocId] === pc && peerSessionNonces[peerDocId] == sessionNonce
                        }
                        if (!valid) return
                        val modifiedAnswerDesc = SessionDescription(SessionDescription.Type.ANSWER, preferredAnswer)
                        pc.setLocalDescription(object : SimpleSdpObserver("receiverSetLocalAnswer") {
                            override fun onSetSuccess() {
                                val currentAfterSet = synchronized(stateLock) {
                                    !isReleased && peerConnections[peerDocId] === pc && peerSessionNonces[peerDocId] == sessionNonce
                                }
                                if (currentAfterSet) {
                                    onLocalAnswerReady(peerDocId, sessionNonce, preferredAnswer)
                                }
                            }
                        }, modifiedAnswerDesc)
                    }
                }, constraints)
            }

            override fun onSetFailure(error: String?) {
                super.onSetFailure(error)
                synchronized(stateLock) {
                    if (remoteOfferSignatures[peerDocId] == signature) {
                        remoteOfferSignatures.remove(peerDocId)
                    }
                }
            }
        }, remoteDesc)
    }

    fun applyRemoteIceCandidates(
        peerDocId: String,
        candidates: List<IceCandidatePayload>,
        sessionNonce: String = ""
    ) {
        if (isReleased || candidates.isEmpty()) return
        val toAddNow = mutableListOf<IceCandidatePayload>()
        val pc: PeerConnection?
        synchronized(stateLock) {
            pc = peerConnections[peerDocId] ?: return
            val activeNonce = peerSessionNonces[peerDocId]
            if (!activeNonce.isNullOrBlank() && sessionNonce.isNotBlank() && activeNonce != sessionNonce) {
                return
            }
            val seen = appliedRemoteCandidates.getOrPut(peerDocId) { HashSet() }
            val ready = peerDocId in remoteDescriptionSet
            candidates.forEach { item ->
                val dedupKey = "${sessionNonce}:${item.sdpMid}:${item.sdpMLineIndex}:${item.candidate}"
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

    private fun flushPendingIceCandidates(peerDocId: String, pc: PeerConnection, sessionNonce: String) {
        val buffered = synchronized(stateLock) {
            if (peerConnections[peerDocId] !== pc || peerSessionNonces[peerDocId] != sessionNonce) {
                return
            }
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
            activeCount <= 2 -> Triple(1_200_000, 30, 1.0)
            activeCount <= 4 -> Triple(750_000, 24, 1.0)
            activeCount <= 8 -> Triple(450_000, 20, 1.25)
            else -> Triple(320_000, 15, 1.5)
        }
        connectionsSnapshot.forEach { pc ->
            runCatching {
                pc.senders
                    .filter { it.track()?.kind() == "video" }
                    .forEach { sender ->
                        val params = sender.parameters
                        params.encodings.forEach { enc ->
                            enc.active = true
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
            pendingOfferPeers.remove(peerDocId)
            val spk = inboundPeerToSpeaker.remove(peerDocId)
            peerSessionNonces.remove(peerDocId)
            remoteOfferSignatures.remove(peerDocId)
            remoteAnswerSignatures.remove(peerDocId)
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
                val (track, renderer) = synchronized(mediaLock) {
                    remoteAudioTracks.remove(peerDocId)
                    remoteAudioSpeakerMap.remove(speakerId)
                    val t = remoteVideoTrackMap.remove(speakerId)
                    val r = remoteRenderers[speakerId]
                    _remoteVideoSpeakerIds.value = remoteVideoTrackMap.keys.toSet()
                    _remoteAudioSpeakerIds.value = remoteAudioSpeakerMap.keys.toSet()
                    _hasRemoteVideo.value = remoteVideoTrackMap.isNotEmpty()
                    _renderedVideoSpeakerIds.value = _renderedVideoSpeakerIds.value - speakerId
                    t to r
                }
                if (track != null && renderer != null) {
                    mainHandler.post { runCatching { track.removeSink(renderer) } }
                }
            }
        } else {
            synchronized(mediaLock) {
                remoteAudioTracks.remove(peerDocId)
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

    private fun createOrGetPeerConnection(
        peerDocId: String,
        isOutboundBroadcaster: Boolean,
        sessionNonce: String
    ): PeerConnection? {
        peerConnections[peerDocId]?.let { return it }
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            iceTransportsType = PeerConnection.IceTransportsType.ALL
        }
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        _lastErrorReason.value = null
                        _connectionState.value = WebRtcConnectionState.CONNECTED
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        val noRemote = synchronized(mediaLock) {
                            remoteVideoTrackMap.isEmpty() && remoteAudioSpeakerMap.isEmpty()
                        }
                        if (!isBroadcasterActive && noRemote) {
                            _connectionState.value = WebRtcConnectionState.FAILED
                        }
                        _lastErrorReason.value = "ICE connection failed"
                        mainHandler.post {
                            val stillSame = synchronized(stateLock) {
                                !isReleased && peerSessionNonces[peerDocId] == sessionNonce
                            }
                            if (stillSame) {
                                removePeer(peerDocId)
                                onPeerConnectionFailed(peerDocId, isOutboundBroadcaster)
                            }
                        }
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        val noRemote = synchronized(mediaLock) {
                            remoteVideoTrackMap.isEmpty() && remoteAudioSpeakerMap.isEmpty()
                        }
                        if (!isBroadcasterActive && noRemote) {
                            _connectionState.value = WebRtcConnectionState.CONNECTING
                        }
                    }
                    else -> Unit
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        _lastErrorReason.value = null
                        _connectionState.value = WebRtcConnectionState.CONNECTED
                    }
                    PeerConnection.PeerConnectionState.FAILED -> {
                        val noRemote = synchronized(mediaLock) {
                            remoteVideoTrackMap.isEmpty() && remoteAudioSpeakerMap.isEmpty()
                        }
                        if (!isBroadcasterActive && noRemote) {
                            _connectionState.value = WebRtcConnectionState.FAILED
                        }
                        mainHandler.post {
                            val stillSame = synchronized(stateLock) {
                                !isReleased && peerSessionNonces[peerDocId] == sessionNonce
                            }
                            if (stillSame) {
                                removePeer(peerDocId)
                                onPeerConnectionFailed(peerDocId, isOutboundBroadcaster)
                            }
                        }
                    }
                    else -> Unit
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit

            override fun onIceCandidate(candidate: IceCandidate?) {
                val c = candidate ?: return
                val valid = synchronized(stateLock) {
                    !isReleased && peerSessionNonces[peerDocId] == sessionNonce
                }
                if (!valid) return
                onLocalIceCandidate(
                    peerDocId,
                    isOutboundBroadcaster,
                    sessionNonce,
                    IceCandidatePayload(
                        sdpMid = c.sdpMid ?: "0",
                        sdpMLineIndex = c.sdpMLineIndex,
                        candidate = c.sdp
                    )
                )
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

            override fun onAddStream(stream: MediaStream?) {
                val speakerId = synchronized(stateLock) { inboundPeerToSpeaker[peerDocId] } ?: return
                stream?.videoTracks?.firstOrNull()?.let { track ->
                    bindRemoteVideoTrack(speakerId, track)
                }
                stream?.audioTracks?.firstOrNull()?.let { track ->
                    bindRemoteAudioTrack(peerDocId, speakerId, track)
                }
            }

            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dc: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track() ?: return
                val speakerId = synchronized(stateLock) { inboundPeerToSpeaker[peerDocId] } ?: return
                when (track) {
                    is VideoTrack -> bindRemoteVideoTrack(speakerId, track)
                    is AudioTrack -> bindRemoteAudioTrack(peerDocId, speakerId, track)
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track() ?: return
                val speakerId = synchronized(stateLock) { inboundPeerToSpeaker[peerDocId] } ?: return
                when (track) {
                    is VideoTrack -> bindRemoteVideoTrack(speakerId, track)
                    is AudioTrack -> bindRemoteAudioTrack(peerDocId, speakerId, track)
                }
            }
        }
        val pc = peerConnectionFactory.createPeerConnection(rtcConfig, observer)
        if (pc != null) {
            peerConnections[peerDocId] = pc
        }
        return pc
    }

    private fun bindRemoteAudioTrack(peerDocId: String, speakerId: String, track: AudioTrack) {
        val alreadySame = synchronized(mediaLock) {
            val prev = remoteAudioSpeakerMap[speakerId]
            if (prev === track) {
                true
            } else {
                remoteAudioTracks[peerDocId] = track
                remoteAudioSpeakerMap[speakerId] = track
                _remoteAudioSpeakerIds.value = remoteAudioSpeakerMap.keys.toSet()
                false
            }
        }
        if (!alreadySame) {
            runCatching {
                track.setEnabled(true)
                track.setVolume(if (isRemoteAudioMuted) 0.0 else 1.0)
            }
        }
    }

    private fun bindRemoteVideoTrack(speakerId: String, track: VideoTrack) {
        track.setEnabled(true)
        val renderer = synchronized(mediaLock) {
            remoteVideoTrackMap[speakerId] = track
            _remoteVideoSpeakerIds.value = remoteVideoTrackMap.keys.toSet()
            _hasRemoteVideo.value = true
            remoteRenderers[speakerId]
        }
        if (renderer != null) {
            mainHandler.post {
                if (!isReleased) {
                    runCatching {
                        track.removeSink(renderer)
                        track.addSink(renderer)
                    }
                }
            }
        }
    }

    private data class CameraCapturerSpec(
        val capturer: CameraVideoCapturer,
        val width: Int,
        val height: Int,
        val fps: Int
    )

    private fun createCameraCapturer(preferFront: Boolean): CameraCapturerSpec? {
        val eventsHandler = object : CameraVideoCapturer.CameraEventsHandler {
            override fun onCameraError(errorDescription: String?) {
                Log.w(TAG, "Camera error: $errorDescription")
                _lastErrorReason.value = errorDescription
            }

            override fun onCameraDisconnected() {
                Log.w(TAG, "Camera disconnected")
            }

            override fun onCameraFreezed(errorDescription: String?) {
                Log.w(TAG, "Camera frozen: $errorDescription")
            }

            override fun onCameraOpening(cameraName: String?) = Unit
            override fun onFirstFrameAvailable() = Unit
            override fun onCameraClosed() = Unit
        }

        val enumerators = buildList {
            if (Camera2Enumerator.isSupported(appContext)) {
                add(Camera2Enumerator(appContext))
            }
            add(Camera1Enumerator(false))
        }

        for (enumerator in enumerators) {
            val spec = tryBuildFromEnumerator(enumerator, preferFront, eventsHandler)
            if (spec != null) return spec
        }
        return null
    }

    private fun tryBuildFromEnumerator(
        enumerator: CameraEnumerator,
        preferFront: Boolean,
        eventsHandler: CameraVideoCapturer.CameraEventsHandler
    ): CameraCapturerSpec? {
        val names = runCatching { enumerator.deviceNames }.getOrNull().orEmpty()
        if (names.isEmpty()) return null
        val ordered = buildList {
            names.filter { if (preferFront) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it) }
                .forEach { add(it) }
            names.filterNot { it in this }.forEach { add(it) }
        }
        for (name in ordered) {
            val capturer = runCatching { enumerator.createCapturer(name, eventsHandler) }.getOrNull()
                ?: continue
            val formats = runCatching { enumerator.getSupportedFormats(name) }.getOrNull().orEmpty()
            val best = formats.minByOrNull { fmt ->
                val areaDiff = kotlin.math.abs((fmt.width * fmt.height) - (640 * 480))
                areaDiff
            }
            val width = best?.width?.coerceIn(240, 1280) ?: 640
            val height = best?.height?.coerceIn(240, 1280) ?: 480
            val maxFps = best?.framerate?.let { (it.max / 1000).coerceIn(15, 24) } ?: 24
            return CameraCapturerSpec(capturer, width, height, maxFps)
        }
        return null
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        stopAndFinalizeReplay()
        restoreAudioMode()
        val pcsToClose = synchronized(stateLock) {
            val list = peerConnections.values.toList()
            peerConnections.clear()
            peerSessionNonces.clear()
            outboundPeerIds.clear()
            pendingOfferPeers.clear()
            inboundPeerToSpeaker.clear()
            remoteOfferSignatures.clear()
            remoteAnswerSignatures.clear()
            remoteDescriptionSet.clear()
            appliedRemoteCandidates.clear()
            pendingRemoteCandidates.clear()
            list
        }
        pcsToClose.forEach { pc ->
            runCatching { pc.close() }
            runCatching { pc.dispose() }
        }
        val (locRend, remList, initRenderers) = synchronized(mediaLock) {
            val lr = localRenderer
            localRenderer = null
            val rl = remoteRenderers.map { (spk, r) -> Triple(spk, remoteVideoTrackMap[spk], r) }
            val initList = initializedRenderers.toList()
            remoteRenderers.clear()
            remoteVideoTrackMap.clear()
            remoteAudioSpeakerMap.clear()
            remoteAudioTracks.clear()
            initializedRenderers.clear()
            Triple(lr, rl, initList)
        }
        runCatching { locRend?.let { localVideoTrack?.removeSink(it) } }
        remList.forEach { (_, track, renderer) ->
            runCatching { track?.removeSink(renderer) }
        }
        initRenderers.forEach { r ->
            runCatching { r.clearImage() }
            runCatching { r.release() }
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

        fun preferVp8Codec(sdp: String): String {
            if (sdp.isBlank()) return sdp
            val lines = sdp.split("\r\n").toMutableList()
            val mVideoIndex = lines.indexOfFirst { it.startsWith("m=video ") }
            if (mVideoIndex == -1) return sdp

            val vp8Line = lines.firstOrNull { line ->
                line.startsWith("a=rtpmap:") && line.contains("VP8/90000", ignoreCase = true)
            } ?: return sdp

            val pt = vp8Line.substringAfter("a=rtpmap:").substringBefore(" ").trim()
            if (pt.isBlank()) return sdp

            val mVideoLine = lines[mVideoIndex]
            val tokens = mVideoLine.split(" ").filter { it.isNotBlank() }
            if (tokens.size <= 3) return sdp

            val header = tokens.subList(0, 3)
            val otherPts = tokens.subList(3, tokens.size).filter { it != pt }
            val newTokens = header + listOf(pt) + otherPts
            lines[mVideoIndex] = newTokens.joinToString(" ")
            return lines.joinToString("\r\n")
        }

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
