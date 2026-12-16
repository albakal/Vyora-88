package com.example.live

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.media.FaceFilterPreset
import com.example.media.FaceFilterProcessor
import com.example.media.NormalizedFaceLandmarks
import io.livekit.android.LiveKit
import io.livekit.android.audio.AudioBufferCallback
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.renderer.SurfaceViewRenderer
import io.livekit.android.room.Room
import io.livekit.android.room.participant.VideoTrackPublishOptions
import io.livekit.android.room.track.CameraPosition
import io.livekit.android.room.track.LocalAudioTrack
import io.livekit.android.room.track.LocalAudioTrackOptions
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.LocalVideoTrackOptions
import io.livekit.android.room.track.RemoteAudioTrack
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

    private val room: Room = LiveKit.create(appContext)
    private var eventCollectorJob: Job? = null
    private var connectJob: Job? = null

    private var localVideoTrack: LocalVideoTrack? = null
    private var localAudioTrack: LocalAudioTrack? = null

    private val mediaLock = Any()
    private val stateLock = Any()
    private var localRenderer: SurfaceViewRenderer? = null
    private val initializedRenderers: MutableSet<SurfaceViewRenderer> =
        Collections.newSetFromMap(WeakHashMap())
    private val remoteRenderers = LinkedHashMap<String, SurfaceViewRenderer>()
    private val remoteVideoTrackMap = LinkedHashMap<String, RemoteVideoTrack>()
    private val remoteRenderSinks = LinkedHashMap<String, VideoSink>()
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
        _connectionState.value = if (isPrimaryHost) {
            WebRtcConnectionState.CONNECTING
        } else {
            WebRtcConnectionState.CONNECTING
        }
        startRoomEventObserver()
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
                        syncLocalMediaPublishing()
                    }
                    is RoomEvent.Disconnected -> {
                        isRoomConnected = false
                        clearAllRemoteTrackState()
                        if (!isReleased) {
                            _connectionState.value = WebRtcConnectionState.IDLE
                        }
                    }
                    is RoomEvent.FailedToConnect -> {
                        isRoomConnected = false
                        _lastErrorReason.value = event.error.localizedMessage ?: "LiveKit connection failed"
                        _connectionState.value = WebRtcConnectionState.FAILED
                    }
                    is RoomEvent.ParticipantPermissionsChanged -> {
                        if (event.participant == room.localParticipant) {
                            syncLocalMediaPublishing()
                        }
                    }
                    is RoomEvent.TrackSubscribed -> {
                        val speakerId = event.participant.identity?.value.orEmpty()
                        if (speakerId.isNotBlank()) {
                            when (val track = event.track) {
                                is RemoteVideoTrack -> bindRemoteVideoTrack(speakerId, track)
                                is RemoteAudioTrack -> bindRemoteAudioTrack(speakerId, track)
                                else -> Unit
                            }
                        }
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
            syncLocalMediaPublishing()
            return
        }
        activeRoomWsUrl = wsUrl
        activeRoomToken = token
        connectJob?.cancel()
        connectJob = managerScope.launch {
            if (!isBroadcasterActive && !isRoomConnected) {
                _connectionState.value = WebRtcConnectionState.CONNECTING
            }
            if (forceReconnect) {
                isRoomConnected = false
                clearAllRemoteTrackState()
                runCatching { room.disconnect() }
            }
            runCatching {
                room.connect(url = wsUrl, token = token)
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
            val speakerId = participant.identity?.value.orEmpty()
            if (speakerId.isNotBlank()) {
                participant.videoTrackPublications.forEach { (_, track) ->
                    val rvt = track as? RemoteVideoTrack
                    if (rvt != null) bindRemoteVideoTrack(speakerId, rvt)
                }
                participant.audioTrackPublications.forEach { (_, track) ->
                    val rat = track as? RemoteAudioTrack
                    if (rat != null) bindRemoteAudioTrack(speakerId, rat)
                }
            }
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
            if (!canPublish) return@launch

            val audioTrack = ensureLocalAudioTrack()
            if (audioTrack != null && lp.getTrackPublication(Track.Source.MICROPHONE) == null) {
                runCatching { lp.publishAudioTrack(audioTrack) }
                    .onFailure { Log.w(TAG, "Publish audio failed", it) }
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
                        videoEncoding = VideoEncoding(maxBitrate = 1_200_000, maxFps = 30),
                        simulcast = true,
                        degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE,
                        videoCodec = "VP8"
                    )
                    runCatching { lp.publishVideoTrack(videoTrack, options = publishOptions) }
                        .onFailure { Log.w(TAG, "Publish video failed", it) }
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

            val renderer = synchronized(mediaLock) { localRenderer }
            if (renderer != null) {
                mainHandler.post {
                    runCatching {
                        track.removeRenderer(renderer)
                        track.addRenderer(renderer)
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
        val renderer = synchronized(mediaLock) { localRenderer }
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

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        if (isReleased) return
        val needsInit = synchronized(mediaLock) {
            localRenderer = renderer
            initializedRenderers.add(renderer)
        }
        if (needsInit) {
            runCatching { room.initVideoRenderer(renderer) }
                .onFailure { Log.w(TAG, "Local renderer init failed/already initialized", it) }
        }
        mainHandler.post {
            if (!isReleased) {
                runCatching {
                    renderer.setMirror(currentFrontCamera)
                    renderer.setEnableHardwareScaler(true)
                    renderer.setZOrderMediaOverlay(true)
                    localVideoTrack?.let { track ->
                        track.enabled = true
                        track.removeRenderer(renderer)
                        track.addRenderer(renderer)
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
        runCatching { track?.removeRenderer(renderer) }
        runCatching { renderer.clearImage() }
    }

    fun attachRemoteRenderer(speakerId: String, renderer: SurfaceViewRenderer) {
        if (isReleased || speakerId.isBlank()) return
        val (needsInit, track) = synchronized(mediaLock) {
            remoteRenderers[speakerId] = renderer
            val initNeeded = initializedRenderers.add(renderer)
            val resolvedTrack = remoteVideoTrackMap[speakerId]
                ?: if (remoteVideoTrackMap.size == 1 && remoteRenderers.size == 1) {
                    remoteVideoTrackMap.values.firstOrNull()
                } else {
                    null
                }
            initNeeded to resolvedTrack
        }
        if (needsInit) {
            runCatching { room.initVideoRenderer(renderer) }
                .onFailure { Log.w(TAG, "Remote renderer init failed for $speakerId", it) }
        }
        mainHandler.post {
            if (!isReleased) {
                runCatching {
                    renderer.setMirror(false)
                    renderer.setEnableHardwareScaler(true)
                    renderer.setZOrderMediaOverlay(true)
                    track?.let { t -> attachTrackToRemoteRenderer(speakerId, t, renderer) }
                }
            }
        }
    }

    fun detachRemoteRenderer(speakerId: String, renderer: SurfaceViewRenderer) {
        val (track, sink) = synchronized(mediaLock) {
            if (remoteRenderers[speakerId] === renderer) {
                remoteRenderers.remove(speakerId)
            }
            remoteVideoTrackMap[speakerId] to remoteRenderSinks.remove(speakerId)
        }
        if (track != null) {
            if (sink != null) {
                runCatching { track.removeRenderer(sink) }
            }
            runCatching { track.removeRenderer(renderer) }
        }
        runCatching { renderer.clearImage() }
    }

    private fun attachTrackToRemoteRenderer(
        speakerId: String,
        track: RemoteVideoTrack,
        renderer: SurfaceViewRenderer
    ) {
        val prevSink = synchronized(mediaLock) { remoteRenderSinks.remove(speakerId) }
        if (prevSink != null) {
            runCatching { track.removeRenderer(prevSink) }
        }
        var reportedFirstFrame = false
        val sink = VideoSink { frame ->
            if (!reportedFirstFrame && !isReleased) {
                reportedFirstFrame = true
                mainHandler.post {
                    if (!isReleased) {
                        _renderedVideoSpeakerIds.value = _renderedVideoSpeakerIds.value + speakerId
                        _connectionState.value = WebRtcConnectionState.CONNECTED
                    }
                }
            }
            renderer.onFrame(frame)
        }
        synchronized(mediaLock) {
            remoteRenderSinks[speakerId] = sink
        }
        runCatching { track.removeRenderer(renderer) }
        runCatching { track.addRenderer(sink) }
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
        val (track, renderer, sink) = synchronized(mediaLock) {
            val t = remoteVideoTrackMap.remove(speakerId)
            val r = remoteRenderers[speakerId]
            val s = remoteRenderSinks.remove(speakerId)
            _remoteVideoSpeakerIds.value = remoteVideoTrackMap.keys.toSet()
            _hasRemoteVideo.value = remoteVideoTrackMap.isNotEmpty()
            _renderedVideoSpeakerIds.value = _renderedVideoSpeakerIds.value - speakerId
            Triple(t, r, s)
        }
        if (track != null) {
            mainHandler.post {
                if (sink != null) runCatching { track.removeRenderer(sink) }
                if (renderer != null) runCatching { track.removeRenderer(renderer) }
            }
        }
    }

    private fun removeRemoteAudioTrack(speakerId: String) {
        synchronized(mediaLock) {
            remoteAudioSpeakerMap.remove(speakerId)
            _remoteAudioSpeakerIds.value = remoteAudioSpeakerMap.keys.toSet()
        }
    }

    private fun clearAllRemoteTrackState() {
        val pairs = synchronized(mediaLock) {
            val list = remoteVideoTrackMap.map { (spk, trk) ->
                Triple(spk, trk, remoteRenderSinks[spk])
            }
            remoteVideoTrackMap.clear()
            remoteRenderSinks.clear()
            remoteAudioSpeakerMap.clear()
            _remoteVideoSpeakerIds.value = emptySet()
            _renderedVideoSpeakerIds.value = emptySet()
            _remoteAudioSpeakerIds.value = emptySet()
            _hasRemoteVideo.value = false
            list
        }
        mainHandler.post {
            pairs.forEach { (spk, trk, sink) ->
                if (sink != null) runCatching { trk.removeRenderer(sink) }
                remoteRenderers[spk]?.let { r -> runCatching { trk.removeRenderer(r) } }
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

        val (locRend, remList, initRenderers) = synchronized(mediaLock) {
            val lr = localRenderer
            localRenderer = null
            val rl = remoteRenderers.map { (spk, r) ->
                Triple(remoteVideoTrackMap[spk], remoteRenderSinks[spk], r)
            }
            val initList = initializedRenderers.toList()
            remoteRenderers.clear()
            remoteVideoTrackMap.clear()
            remoteRenderSinks.clear()
            remoteAudioSpeakerMap.clear()
            initializedRenderers.clear()
            Triple(lr, rl, initList)
        }
        runCatching { locRend?.let { localVideoTrack?.removeRenderer(it) } }
        remList.forEach { (track, sink, renderer) ->
            if (sink != null) runCatching { track?.removeRenderer(sink) }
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
