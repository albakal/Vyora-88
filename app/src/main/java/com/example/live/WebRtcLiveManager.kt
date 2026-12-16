package com.example.live

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.media.FaceFilterPreset
import com.example.media.FaceFilterProcessor
import com.example.media.NormalizedFaceLandmarks
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.RoomOptions
import io.livekit.android.audio.AudioBufferCallback
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.renderer.TextureViewRenderer
import io.livekit.android.room.Room
import io.livekit.android.room.participant.RemoteParticipant
import io.livekit.android.room.participant.VideoTrackPublishOptions
import io.livekit.android.room.track.CameraPosition
import io.livekit.android.room.track.LocalAudioTrack
import io.livekit.android.room.track.LocalAudioTrackOptions
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.LocalVideoTrackOptions
import io.livekit.android.room.track.RemoteAudioTrack
import io.livekit.android.room.track.RemoteTrackPublication
import io.livekit.android.room.track.RemoteVideoTrack
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoEncoding
import io.livekit.android.room.track.VideoPreset169
import livekit.org.webrtc.RtpParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import livekit.org.webrtc.VideoFrame
import livekit.org.webrtc.VideoProcessor
import livekit.org.webrtc.VideoSink
import java.io.File
import java.nio.ByteBuffer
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
 * Multi-host LiveKit SFU video + audio manager backed by open-source self-hosted LiveKit Server.
 * Supports 1 host + up to 3 co-hosts/callers broadcasting simultaneously (up to 4 split-screen
 * speakers) with unlimited concurrent viewers, ML Kit AR face filters, and MP4 replay recording.
 */
class WebRtcLiveManager(
    context: Context,
    private val isPrimaryHost: Boolean
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val room: Room = run {
        runCatching { LiveKit.init(appContext) }
        LiveKit.create(
            appContext = appContext,
            options = RoomOptions(
                adaptiveStream = false,
                dynacast = false
            )
        )
    }
    private var eventCollectorJob: Job? = null
    private var connectJob: Job? = null

    private var localVideoTrack: LocalVideoTrack? = null
    private var localAudioTrack: LocalAudioTrack? = null

    private val mediaLock = Any()
    private val stateLock = Any()
    private var localRenderer: TextureViewRenderer? = null
    private var boundLocalTrack: LocalVideoTrack? = null
    private val initializedRenderers: MutableSet<TextureViewRenderer> =
        Collections.newSetFromMap(WeakHashMap())
    private val remoteRenderers = LinkedHashMap<String, TextureViewRenderer>()
    private val remoteVideoTrackMap = LinkedHashMap<String, RemoteVideoTrack>()
    private val boundRemoteTrackPairs = LinkedHashMap<String, Pair<RemoteVideoTrack, TextureViewRenderer>>()
    private val remoteProbeSinks = LinkedHashMap<String, Pair<RemoteVideoTrack, VideoSink>>()
    private val remoteAudioSpeakerMap = LinkedHashMap<String, RemoteAudioTrack>()

    @Volatile
    private var isRemoteAudioMuted: Boolean = false
    @Volatile
    private var isLocalAudioOnlyMode: Boolean = false
    @Volatile
    private var isMicMutedState: Boolean = false
    @Volatile
    private var isBroadcasterActive: Boolean = isPrimaryHost
    @Volatile
    private var isRoomConnected: Boolean = false
    @Volatile
    private var activeRoomToken: String = ""
    @Volatile
    private var activeRoomWsUrl: String = ""

    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerState: Boolean = false
    @Volatile
    private var isReleased = false
    @Volatile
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

    init {
        configureAudioForLive()
        _connectionState.value = WebRtcConnectionState.CONNECTING
        startRoomEventObserver()
    }

    fun reportConnectionFailure(reason: String) {
        if (isReleased) return
        val clean = reason.trim().ifBlank { "LiveKit handshake failed" }
        Log.w(TAG, "Reported live connection failure: $clean")
        isRoomConnected = false
        _lastErrorReason.value = clean
        _connectionState.value = WebRtcConnectionState.FAILED
    }

    private fun startRoomEventObserver() {
        eventCollectorJob?.cancel()
        eventCollectorJob = managerScope.launch {
            room.events.collect { event ->
                if (isReleased) return@collect
                when (event) {
                    is RoomEvent.Connected -> {
                        isRoomConnected = true
                        _lastErrorReason.value = null
                        _connectionState.value = WebRtcConnectionState.CONNECTED
                        syncExistingRemoteParticipants()
                        syncLocalMediaPublishing()
                    }
                    is RoomEvent.Reconnecting -> {
                        if (!isBroadcasterActive && _remoteVideoSpeakerIds.value.isEmpty()) {
                            _connectionState.value = WebRtcConnectionState.CONNECTING
                        }
                    }
                    is RoomEvent.Reconnected -> {
                        isRoomConnected = true
                        _lastErrorReason.value = null
                        _connectionState.value = WebRtcConnectionState.CONNECTED
                        syncExistingRemoteParticipants()
                        syncLocalMediaPublishing()
                    }
                    is RoomEvent.Disconnected -> {
                        isRoomConnected = false
                        clearAllRemoteTrackState()
                        if (!isReleased) {
                            val errMsg = event.error?.localizedMessage
                            if (!errMsg.isNullOrBlank()) {
                                _lastErrorReason.value = errMsg
                                _connectionState.value = WebRtcConnectionState.FAILED
                            } else {
                                _connectionState.value = WebRtcConnectionState.IDLE
                            }
                        }
                    }
                    is RoomEvent.FailedToConnect -> {
                        isRoomConnected = false
                        _lastErrorReason.value = event.error.localizedMessage ?: "LiveKit connection failed"
                        _connectionState.value = WebRtcConnectionState.FAILED
                    }
                    is RoomEvent.ParticipantConnected -> {
                        syncRemoteParticipant(event.participant)
                    }
                    is RoomEvent.ParticipantPermissionsChanged -> {
                        if (event.participant == room.localParticipant) {
                            syncLocalMediaPublishing()
                        }
                    }
                    is RoomEvent.TrackPublished -> {
                        val pub = event.publication as? RemoteTrackPublication
                        if (pub != null) {
                            runCatching {
                                if (!pub.subscribed) pub.setSubscribed(true)
                                pub.setEnabled(true)
                            }
                            val speakerId = event.participant.identity?.value.orEmpty()
                            if (speakerId.isNotBlank()) {
                                when (val track = pub.track) {
                                    is RemoteVideoTrack -> bindRemoteVideoTrack(speakerId, track)
                                    is RemoteAudioTrack -> bindRemoteAudioTrack(speakerId, track)
                                    else -> Unit
                                }
                            }
                        }
                    }
                    is RoomEvent.TrackSubscribed -> {
                        (event.publication as? RemoteTrackPublication)?.let { rtp ->
                            runCatching { rtp.setEnabled(true) }
                        }
                        val speakerId = event.participant.identity?.value.orEmpty()
                        if (speakerId.isNotBlank()) {
                            when (val track = event.track) {
                                is RemoteVideoTrack -> bindRemoteVideoTrack(speakerId, track)
                                is RemoteAudioTrack -> bindRemoteAudioTrack(speakerId, track)
                                else -> Unit
                            }
                        }
                    }
                    is RoomEvent.TrackSubscriptionFailed -> {
                        val msg = event.exception.localizedMessage ?: "Track subscription failed"
                        Log.w(TAG, "TrackSubscriptionFailed (${event.sid}): $msg")
                        _lastErrorReason.value = msg
                    }
                    is RoomEvent.TrackUnsubscribed -> {
                        val speakerId = event.participant.identity?.value.orEmpty()
                        if (speakerId.isNotBlank()) {
                            when (event.track) {
                                is RemoteVideoTrack -> removeRemoteVideoTrack(speakerId)
                                is RemoteAudioTrack -> removeRemoteAudioTrack(speakerId)
                                else -> Unit
                            }
                        }
                    }
                    is RoomEvent.ParticipantDisconnected -> {
                        val speakerId = event.participant.identity?.value.orEmpty()
                        if (speakerId.isNotBlank()) {
                            removeSpeakerInboundConnections(speakerId)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun connectToLiveKitRoom(wsUrl: String, token: String, forceReconnect: Boolean = false) {
        if (isReleased || wsUrl.isBlank() || token.isBlank()) return
        if (!forceReconnect && isRoomConnected && wsUrl == activeRoomWsUrl && token == activeRoomToken) {
            syncExistingRemoteParticipants()
            syncLocalMediaPublishing()
            return
        }
        activeRoomWsUrl = wsUrl
        activeRoomToken = token
        connectJob?.cancel()
        connectJob = managerScope.launch {
            if (!isRoomConnected || forceReconnect) {
                _lastErrorReason.value = null
                _connectionState.value = WebRtcConnectionState.CONNECTING
            }
            if (forceReconnect) {
                isRoomConnected = false
                clearAllRemoteTrackState()
                runCatching { room.disconnect() }
            }
            val connectOptions = ConnectOptions(
                autoSubscribe = true,
                iceServers = WebRtcIceConfig.buildIceServers()
            )
            runCatching {
                room.connect(url = wsUrl, token = token, options = connectOptions)
            }.onSuccess {
                isRoomConnected = true
                _lastErrorReason.value = null
                _connectionState.value = WebRtcConnectionState.CONNECTED
                syncExistingRemoteParticipants()
                syncLocalMediaPublishing()
            }.onFailure { err ->
                Log.e(TAG, "Failed to connect LiveKit room", err)
                isRoomConnected = false
                _lastErrorReason.value = err.localizedMessage ?: "LiveKit connect failed"
                _connectionState.value = WebRtcConnectionState.FAILED
            }
        }
    }

    private fun syncExistingRemoteParticipants() {
        room.remoteParticipants.values.forEach { participant ->
            syncRemoteParticipant(participant)
        }
    }

    private fun syncRemoteParticipant(participant: RemoteParticipant) {
        val speakerId = participant.identity?.value.orEmpty()
        if (speakerId.isBlank()) return
        participant.videoTrackPublications.forEach { (pub, track) ->
            (pub as? RemoteTrackPublication)?.let { rtp ->
                runCatching {
                    if (!rtp.subscribed) rtp.setSubscribed(true)
                    rtp.setEnabled(true)
                }
            }
            val rvt = (track as? RemoteVideoTrack) ?: (pub.track as? RemoteVideoTrack)
            if (rvt != null) bindRemoteVideoTrack(speakerId, rvt)
        }
        participant.audioTrackPublications.forEach { (pub, track) ->
            (pub as? RemoteTrackPublication)?.let { rtp ->
                runCatching {
                    if (!rtp.subscribed) rtp.setSubscribed(true)
                    rtp.setEnabled(true)
                }
            }
            val rat = (track as? RemoteAudioTrack) ?: (pub.track as? RemoteAudioTrack)
            if (rat != null) bindRemoteAudioTrack(speakerId, rat)
        }
    }

    private fun syncLocalMediaPublishing() {
        if (isReleased || !isRoomConnected) return
        val shouldPublish = synchronized(stateLock) { isBroadcasterActive }
        val audioOnly = isLocalAudioOnlyMode
        managerScope.launch {
            val lp = room.localParticipant
            if (!shouldPublish) {
                unpublishLocalTracksFromRoom()
                return@launch
            }
            val canPublish = lp.permissions?.canPublish ?: true
            if (!canPublish) {
                if (isPrimaryHost) {
                    _lastErrorReason.value = "Publish permission denied by LiveKit token"
                    _connectionState.value = WebRtcConnectionState.FAILED
                }
                return@launch
            }

            val audioTrack = ensureLocalAudioTrack()
            if (audioTrack != null && lp.getTrackPublication(Track.Source.MICROPHONE) == null) {
                runCatching { lp.publishAudioTrack(audioTrack) }
                    .onFailure { err ->
                        Log.w(TAG, "Publish audio failed", err)
                        _lastErrorReason.value = err.localizedMessage ?: "Audio publish failed"
                    }
            }

            if (audioOnly) {
                lp.getTrackPublication(Track.Source.CAMERA)?.track?.let { existing ->
                    if (existing is LocalVideoTrack) {
                        runCatching { lp.unpublishTrack(existing) }
                    }
                }
            } else {
                val videoTrack = localVideoTrack
                if (videoTrack != null && lp.getTrackPublication(Track.Source.CAMERA) == null) {
                    val publishOptions = VideoTrackPublishOptions(
                        name = "vyora_video_0",
                        videoEncoding = VideoEncoding(maxBitrate = 950_000, maxFps = 24),
                        simulcast = false,
                        degradationPreference = RtpParameters.DegradationPreference.BALANCED,
                        videoCodec = "VP8"
                    )
                    runCatching { lp.publishVideoTrack(videoTrack, options = publishOptions) }
                        .onFailure { err ->
                            Log.w(TAG, "Publish video failed", err)
                            _lastErrorReason.value = err.localizedMessage ?: "Video publish failed"
                            _connectionState.value = WebRtcConnectionState.FAILED
                        }
                }
            }
        }
    }

    private suspend fun unpublishLocalTracksFromRoom() {
        val lp = room.localParticipant
        localVideoTrack?.let { vt ->
            if (lp.getTrackPublication(Track.Source.CAMERA)?.track === vt) {
                runCatching { lp.unpublishTrack(vt) }
            }
        }
        localAudioTrack?.let { at ->
            if (lp.getTrackPublication(Track.Source.MICROPHONE)?.track === at) {
                runCatching { lp.unpublishTrack(at) }
            }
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
        val snapshot = synchronized(mediaLock) { remoteAudioSpeakerMap.values.toList() }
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
            if (isLocalAudioOnlyMode && localAudioTrack != null) {
                syncLocalMediaPublishing()
                return
            }
            isBroadcasterActive = true
            isLocalAudioOnlyMode = true
        }
        teardownLocalVideoOnly()

        try {
            val audio = ensureLocalAudioTrack()
            _hasLocalAudio.value = audio != null
            if (isRoomConnected) {
                _connectionState.value = WebRtcConnectionState.CONNECTED
            }
            _lastErrorReason.value = null
            syncLocalMediaPublishing()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize local LiveKit audio-only mic", e)
            _lastErrorReason.value = e.localizedMessage ?: "Microphone init failed"
            _connectionState.value = WebRtcConnectionState.FAILED
        }
    }

    fun startLocalMedia(recordingOutputFile: File? = null) {
        synchronized(stateLock) {
            if (isReleased) return
            if (localVideoTrack != null && !isLocalAudioOnlyMode) {
                syncLocalMediaPublishing()
                return
            }
            isBroadcasterActive = true
            isLocalAudioOnlyMode = false
        }
        if (recordingOutputFile != null && isPrimaryHost) {
            startRecordingReplay(recordingOutputFile)
        }
        try {
            val audio = ensureLocalAudioTrack()
            _hasLocalAudio.value = audio != null

            val track = room.localParticipant.createVideoTrack(
                name = "vyora_video_0",
                options = LocalVideoTrackOptions(
                    position = if (currentFrontCamera) CameraPosition.FRONT else CameraPosition.BACK,
                    captureParams = VideoPreset169.H540.capture.copy(adaptOutputToDimensions = true)
                ),
                videoProcessor = createFilterVideoProcessor()
            )
            track.startCapture()
            track.enabled = true
            localVideoTrack = track
            _hasLocalVideo.value = true
            _lastErrorReason.value = null

            val renderer = synchronized(mediaLock) {
                boundLocalTrack = null
                localRenderer
            }
            if (renderer != null) {
                mainHandler.post {
                    if (!isReleased) {
                        runCatching {
                            renderer.setMirror(currentFrontCamera)
                            renderer.setEnableHardwareScaler(true)
                            track.enabled = true
                            track.removeRenderer(renderer)
                            track.addRenderer(renderer)
                            synchronized(mediaLock) {
                                if (localVideoTrack === track && localRenderer === renderer) {
                                    boundLocalTrack = track
                                }
                            }
                        }
                    }
                }
            }
            if (isRoomConnected) {
                _connectionState.value = WebRtcConnectionState.CONNECTED
            }
            syncLocalMediaPublishing()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize local LiveKit camera/audio", e)
            teardownLocalVideoOnly()
            synchronized(stateLock) { isLocalAudioOnlyMode = true }
            _hasLocalVideo.value = false
            _lastErrorReason.value = e.localizedMessage ?: "Camera init error"
            if (localAudioTrack != null) {
                syncLocalMediaPublishing()
            } else {
                _connectionState.value = WebRtcConnectionState.FAILED
            }
        }
    }

    private fun createFilterVideoProcessor(): VideoProcessor = object : VideoProcessor {
        @Volatile
        private var videoSink: VideoSink? = null
        private val filterProcessingInFlight = AtomicBoolean(false)

        override fun setSink(sink: VideoSink?) {
            videoSink = sink
        }

        override fun onCapturerStarted(success: Boolean) {
            if (!success) {
                Log.w(TAG, "LiveKit camera capturer started=false")
            }
        }

        override fun onCapturerStopped() = Unit

        override fun onFrameCaptured(frame: VideoFrame) {
            val preset = activeFilter
            if (preset == FaceFilterPreset.NONE && !faceTrackingEnabled) {
                videoSink?.onFrame(frame)
                if (isPrimaryHost) {
                    liveRecorder?.onVideoFrame(frame)
                }
                return
            }

            if (preset != FaceFilterPreset.NONE) {
                if (filterProcessingInFlight.compareAndSet(false, true)) {
                    var outFrame: VideoFrame? = null
                    try {
                        outFrame = FaceFilterProcessor.applyPresetToWebRtcFrame(
                            frame = frame,
                            preset = preset,
                            cachedFaces = cachedFaces,
                            beautyIntensity = beautyIntensity,
                            requestFaceDetect = { rotatedBmp ->
                                val now = System.currentTimeMillis()
                                if (now - lastFaceDetectMs >= 120L && faceDetectInFlight.compareAndSet(false, true)) {
                                    lastFaceDetectMs = now
                                    FaceFilterProcessor.detectFacesAsyncFromBitmap(rotatedBmp, mirrorX = false) { faces ->
                                        cachedFaces = faces
                                        _detectedFaces.value = faces
                                        faceDetectInFlight.set(false)
                                    }
                                }
                            }
                        )
                        videoSink?.onFrame(outFrame)
                        if (isPrimaryHost) {
                            liveRecorder?.onVideoFrame(outFrame)
                        }
                    } catch (e: Exception) {
                        videoSink?.onFrame(frame)
                        if (isPrimaryHost) {
                            liveRecorder?.onVideoFrame(frame)
                        }
                    } finally {
                        if (outFrame != null && outFrame !== frame) {
                            outFrame.release()
                        }
                        filterProcessingInFlight.set(false)
                    }
                } else {
                    videoSink?.onFrame(frame)
                    if (isPrimaryHost) {
                        liveRecorder?.onVideoFrame(frame)
                    }
                }
            } else {
                if (faceTrackingEnabled) {
                    val now = System.currentTimeMillis()
                    if (now - lastFaceDetectMs >= 200L && faceDetectInFlight.compareAndSet(false, true)) {
                        lastFaceDetectMs = now
                        FaceFilterProcessor.detectFacesFromWebRtcFrame(frame, mirrorX = true) { faces ->
                            cachedFaces = faces
                            _detectedFaces.value = faces
                            faceDetectInFlight.set(false)
                        }
                    }
                }
                videoSink?.onFrame(frame)
                if (isPrimaryHost) {
                    liveRecorder?.onVideoFrame(frame)
                }
            }
        }
    }

    private fun ensureLocalAudioTrack(): LocalAudioTrack? {
        localAudioTrack?.let { return it }
        val track = room.localParticipant.createAudioTrack(
            name = "vyora_audio_0",
            options = LocalAudioTrackOptions(
                echoCancellation = true,
                noiseSuppression = true,
                autoGainControl = true
            )
        )
        track.enabled = !isMicMutedState
        if (isPrimaryHost) {
            track.setAudioBufferCallback(object : AudioBufferCallback {
                override fun onBuffer(
                    buffer: ByteBuffer,
                    audioFormat: Int,
                    channelCount: Int,
                    sampleRate: Int,
                    bytesRead: Int,
                    captureTimeNs: Long
                ): Long {
                    val recorder = liveRecorder
                    if (recorder != null && bytesRead > 0) {
                        val dup = buffer.duplicate()
                        val copy = ByteArray(bytesRead.coerceAtMost(dup.remaining()))
                        dup.get(copy)
                        recorder.onAudioPcm(copy, sampleRate, channelCount)
                    }
                    return captureTimeNs
                }
            })
        }
        localAudioTrack = track
        return track
    }

    private fun teardownLocalVideoOnly() {
        val renderer = synchronized(mediaLock) {
            boundLocalTrack = null
            localRenderer
        }
        val track = localVideoTrack
        localVideoTrack = null
        if (track != null) {
            managerScope.launch {
                if (room.localParticipant.getTrackPublication(Track.Source.CAMERA)?.track === track) {
                    runCatching { room.localParticipant.unpublishTrack(track) }
                }
            }
            if (renderer != null) {
                runCatching { track.removeRenderer(renderer) }
            }
            runCatching { track.stopCapture() }
            runCatching { track.dispose() }
        }
        _hasLocalVideo.value = false
    }

    fun stopLocalMediaForDemotion() {
        if (isPrimaryHost || isReleased) return
        synchronized(stateLock) {
            isBroadcasterActive = false
            isLocalAudioOnlyMode = false
        }
        _hasLocalVideo.value = false
        _hasLocalAudio.value = false
        teardownLocalVideoOnly()
        val at = localAudioTrack
        localAudioTrack = null
        if (at != null) {
            managerScope.launch {
                if (room.localParticipant.getTrackPublication(Track.Source.MICROPHONE)?.track === at) {
                    runCatching { room.localParticipant.unpublishTrack(at) }
                }
                runCatching { at.setAudioBufferCallback(null) }
                runCatching { at.dispose() }
            }
        }
    }

    fun attachLocalRenderer(renderer: TextureViewRenderer) {
        if (isReleased) return
        val currentTrackSnapshot = localVideoTrack
        val (needsInit, alreadyBound) = synchronized(mediaLock) {
            val isSame = localRenderer === renderer &&
                boundLocalTrack === currentTrackSnapshot &&
                currentTrackSnapshot != null
            localRenderer = renderer
            val initNeeded = initializedRenderers.add(renderer)
            initNeeded to isSame
        }
        if (needsInit) {
            runCatching { room.initVideoRenderer(renderer) }
                .onFailure { Log.w(TAG, "Local renderer init failed/already initialized", it) }
        }
        if (alreadyBound) return
        mainHandler.post {
            if (!isReleased) {
                runCatching {
                    renderer.setMirror(currentFrontCamera)
                    renderer.setEnableHardwareScaler(true)
                    localVideoTrack?.let { track ->
                        val skipDuplicateBind = synchronized(mediaLock) {
                            localRenderer !== renderer || boundLocalTrack === track
                        }
                        if (!skipDuplicateBind) {
                            track.enabled = true
                            track.removeRenderer(renderer)
                            track.addRenderer(renderer)
                            synchronized(mediaLock) {
                                if (localRenderer === renderer && localVideoTrack === track) {
                                    boundLocalTrack = track
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun detachLocalRenderer(renderer: TextureViewRenderer) {
        val track = localVideoTrack
        synchronized(mediaLock) {
            if (localRenderer === renderer) {
                localRenderer = null
                boundLocalTrack = null
            }
        }
        runCatching { track?.removeRenderer(renderer) }
        runCatching { renderer.clearImage() }
    }

    fun attachRemoteRenderer(speakerId: String, renderer: TextureViewRenderer) {
        if (isReleased || speakerId.isBlank()) return
        val (needsInit, track, alreadyBound) = synchronized(mediaLock) {
            remoteRenderers[speakerId] = renderer
            val initNeeded = initializedRenderers.add(renderer)
            val resolvedTrack = remoteVideoTrackMap[speakerId]
                ?: if (remoteVideoTrackMap.size == 1 && remoteRenderers.size == 1) {
                    remoteVideoTrackMap.values.firstOrNull()
                } else {
                    null
                }
            val prevBound = boundRemoteTrackPairs[speakerId]
            val sameBinding = resolvedTrack != null &&
                prevBound != null &&
                prevBound.first === resolvedTrack &&
                prevBound.second === renderer
            Triple(initNeeded, resolvedTrack, sameBinding)
        }
        if (needsInit) {
            runCatching { room.initVideoRenderer(renderer) }
                .onFailure { Log.w(TAG, "Remote renderer init failed for $speakerId", it) }
        }
        if (alreadyBound) return
        mainHandler.post {
            if (!isReleased) {
                runCatching {
                    renderer.setMirror(false)
                    renderer.setEnableHardwareScaler(true)
                    track?.let { t -> attachTrackToRemoteRenderer(speakerId, t, renderer) }
                }
            }
        }
    }

    fun detachRemoteRenderer(speakerId: String, renderer: TextureViewRenderer) {
        val (track, boundPair, probePair) = synchronized(mediaLock) {
            if (remoteRenderers[speakerId] === renderer) {
                remoteRenderers.remove(speakerId)
            }
            val bound = boundRemoteTrackPairs[speakerId]
            if (bound?.second === renderer) {
                boundRemoteTrackPairs.remove(speakerId)
            }
            val probe = remoteProbeSinks.remove(speakerId)
            Triple(remoteVideoTrackMap[speakerId], bound, probe)
        }
        if (probePair != null) {
            runCatching { probePair.first.removeRenderer(probePair.second) }
        }
        if (boundPair != null && boundPair.second === renderer) {
            runCatching { boundPair.first.removeRenderer(renderer) }
        }
        runCatching { track?.removeRenderer(renderer) }
        runCatching { renderer.clearImage() }
    }

    private fun attachTrackToRemoteRenderer(
        speakerId: String,
        track: RemoteVideoTrack,
        renderer: TextureViewRenderer
    ) {
        val (alreadyBound, prevBound, prevProbe) = synchronized(mediaLock) {
            val cur = boundRemoteTrackPairs[speakerId]
            if (cur != null && cur.first === track && cur.second === renderer) {
                Triple(true, null, null)
            } else {
                boundRemoteTrackPairs[speakerId] = track to renderer
                Triple(false, cur, remoteProbeSinks.remove(speakerId))
            }
        }
        if (alreadyBound) return
        if (prevProbe != null) {
            runCatching { prevProbe.first.removeRenderer(prevProbe.second) }
        }
        if (prevBound != null) {
            runCatching { prevBound.first.removeRenderer(prevBound.second) }
        }

        // Attach TextureViewRenderer directly so LiveKit RemoteVideoTrack sees ViewVisibility
        runCatching { track.removeRenderer(renderer) }
        runCatching { track.addRenderer(renderer) }

        if (speakerId !in _renderedVideoSpeakerIds.value) {
            lateinit var probeSink: VideoSink
            probeSink = VideoSink {
                if (!isReleased) {
                    mainHandler.post {
                        if (!isReleased) {
                            _renderedVideoSpeakerIds.value = _renderedVideoSpeakerIds.value + speakerId
                            _connectionState.value = WebRtcConnectionState.CONNECTED
                            runCatching { track.removeRenderer(probeSink) }
                            synchronized(mediaLock) {
                                val existing = remoteProbeSinks[speakerId]
                                if (existing?.second === probeSink) {
                                    remoteProbeSinks.remove(speakerId)
                                }
                            }
                        }
                    }
                }
            }
            synchronized(mediaLock) {
                remoteProbeSinks[speakerId] = track to probeSink
            }
            runCatching { track.addRenderer(probeSink) }
        }
    }

    private fun bindRemoteAudioTrack(speakerId: String, track: RemoteAudioTrack) {
        val alreadySame = synchronized(mediaLock) {
            val prev = remoteAudioSpeakerMap[speakerId]
            if (prev === track) {
                true
            } else {
                remoteAudioSpeakerMap[speakerId] = track
                _remoteAudioSpeakerIds.value = remoteAudioSpeakerMap.keys.toSet()
                false
            }
        }
        if (!alreadySame) {
            runCatching {
                track.setVolume(if (isRemoteAudioMuted) 0.0 else 1.0)
            }
        }
    }

    private fun bindRemoteVideoTrack(speakerId: String, track: RemoteVideoTrack) {
        val (targetKey, renderer) = synchronized(mediaLock) {
            remoteVideoTrackMap[speakerId] = track
            _remoteVideoSpeakerIds.value = remoteVideoTrackMap.keys.toSet()
            _hasRemoteVideo.value = true
            val directRenderer = remoteRenderers[speakerId]
            if (directRenderer != null) {
                speakerId to directRenderer
            } else if (remoteVideoTrackMap.size == 1 && remoteRenderers.size == 1) {
                val entry = remoteRenderers.entries.first()
                entry.key to entry.value
            } else {
                speakerId to null
            }
        }
        if (renderer != null) {
            mainHandler.post {
                if (!isReleased) {
                    attachTrackToRemoteRenderer(targetKey, track, renderer)
                }
            }
        }
    }

    private fun removeRemoteVideoTrack(speakerId: String) {
        val (track, renderer, probePair) = synchronized(mediaLock) {
            val t = remoteVideoTrackMap.remove(speakerId)
            val bound = boundRemoteTrackPairs.remove(speakerId)
            val r = bound?.second ?: remoteRenderers[speakerId]
            val p = remoteProbeSinks.remove(speakerId)
            _remoteVideoSpeakerIds.value = remoteVideoTrackMap.keys.toSet()
            _hasRemoteVideo.value = remoteVideoTrackMap.isNotEmpty()
            _renderedVideoSpeakerIds.value = _renderedVideoSpeakerIds.value - speakerId
            Triple(t, r, p)
        }
        mainHandler.post {
            if (probePair != null) runCatching { probePair.first.removeRenderer(probePair.second) }
            if (track != null && renderer != null) runCatching { track.removeRenderer(renderer) }
        }
    }

    private fun removeRemoteAudioTrack(speakerId: String) {
        synchronized(mediaLock) {
            remoteAudioSpeakerMap.remove(speakerId)
            _remoteAudioSpeakerIds.value = remoteAudioSpeakerMap.keys.toSet()
        }
    }

    private fun clearAllRemoteTrackState() {
        val (tracksAndRenderers, probes) = synchronized(mediaLock) {
            val tr = remoteVideoTrackMap.map { (spk, trk) ->
                trk to (boundRemoteTrackPairs[spk]?.second ?: remoteRenderers[spk])
            }
            val pr = remoteProbeSinks.values.toList()
            remoteVideoTrackMap.clear()
            boundRemoteTrackPairs.clear()
            remoteProbeSinks.clear()
            remoteAudioSpeakerMap.clear()
            _remoteVideoSpeakerIds.value = emptySet()
            _renderedVideoSpeakerIds.value = emptySet()
            _remoteAudioSpeakerIds.value = emptySet()
            _hasRemoteVideo.value = false
            tr to pr
        }
        mainHandler.post {
            probes.forEach { (trk, sink) ->
                runCatching { trk.removeRenderer(sink) }
            }
            tracksAndRenderers.forEach { (trk, renderer) ->
                if (renderer != null) runCatching { trk.removeRenderer(renderer) }
            }
        }
    }

    fun removeSpeakerInboundConnections(speakerId: String) {
        removeRemoteVideoTrack(speakerId)
        removeRemoteAudioTrack(speakerId)
    }

    fun setMicMuted(muted: Boolean) {
        isMicMutedState = muted
        localAudioTrack?.enabled = !muted
    }

    fun switchCamera() {
        val track = localVideoTrack ?: return
        val nextFront = !currentFrontCamera
        val nextPos = if (nextFront) CameraPosition.FRONT else CameraPosition.BACK
        runCatching {
            track.switchCamera(position = nextPos)
            currentFrontCamera = nextFront
            FaceFilterProcessor.resetSmoothing()
            mainHandler.post {
                synchronized(mediaLock) { localRenderer }?.let { renderer ->
                    runCatching { renderer.setMirror(nextFront) }
                }
            }
        }.onFailure {
            Log.w(TAG, "Camera switch error", it)
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        stopAndFinalizeReplay()
        restoreAudioMode()
        connectJob?.cancel()
        eventCollectorJob?.cancel()

        val (locRend, remBindings, probeList) = synchronized(mediaLock) {
            val lr = localRenderer
            localRenderer = null
            boundLocalTrack = null
            val rl = remoteRenderers.map { (spk, r) ->
                (boundRemoteTrackPairs[spk]?.first ?: remoteVideoTrackMap[spk]) to r
            }
            val pl = remoteProbeSinks.values.toList()
            remoteRenderers.clear()
            remoteVideoTrackMap.clear()
            boundRemoteTrackPairs.clear()
            remoteProbeSinks.clear()
            remoteAudioSpeakerMap.clear()
            Triple(lr, rl, pl)
        }
        val initRenderers = synchronized(mediaLock) {
            val list = initializedRenderers.toList()
            initializedRenderers.clear()
            list
        }
        runCatching { locRend?.let { localVideoTrack?.removeRenderer(it) } }
        probeList.forEach { (track, sink) ->
            runCatching { track.removeRenderer(sink) }
        }
        remBindings.forEach { (track, renderer) ->
            runCatching { track?.removeRenderer(renderer) }
        }
        initRenderers.forEach { r ->
            runCatching { r.clearImage() }
            runCatching { r.release() }
        }
        runCatching { localVideoTrack?.stopCapture() }
        runCatching { localVideoTrack?.dispose() }
        runCatching { localAudioTrack?.setAudioBufferCallback(null) }
        runCatching { localAudioTrack?.dispose() }
        localVideoTrack = null
        localAudioTrack = null
        runCatching { room.disconnect() }
        runCatching { room.release() }
        managerScope.cancel()
    }

    companion object {
        private const val TAG = "WebRtcLiveManager"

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
    }
}
