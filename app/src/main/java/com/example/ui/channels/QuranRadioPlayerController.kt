package com.example.ui.channels

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class QuranRadioPlaybackStatus {
    IDLE,
    BUFFERING,
    PLAYING,
    PAUSED,
    RECONNECTING,
    ERROR
}

data class QuranRadioUiState(
    val status: QuranRadioPlaybackStatus = QuranRadioPlaybackStatus.IDLE,
    val reconnectAttempt: Int = 0,
    val streamUrl: String = "",
    val errorDetail: String = ""
)

class QuranRadioPlayerController(
    context: Context
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var reconnectJob: Job? = null
    private var wantsPlayback: Boolean = false
    private var currentStreamUrl: String = ""
    private var reconnectAttempts = 0

    private val _state = MutableStateFlow(QuranRadioUiState())
    val state: StateFlow<QuranRadioUiState> = _state.asStateFlow()

    private fun ensurePlayer(): ExoPlayer {
        val existing = player
        if (existing != null) return existing
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()
        return ExoPlayer.Builder(appContext)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { exo ->
                exo.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_BUFFERING -> {
                                if (wantsPlayback) {
                                    _state.value = _state.value.copy(
                                        status = if (reconnectAttempts > 0) {
                                            QuranRadioPlaybackStatus.RECONNECTING
                                        } else {
                                            QuranRadioPlaybackStatus.BUFFERING
                                        },
                                        reconnectAttempt = reconnectAttempts
                                    )
                                }
                            }
                            Player.STATE_READY -> {
                                if (exo.playWhenReady) {
                                    reconnectAttempts = 0
                                    reconnectJob?.cancel()
                                    _state.value = _state.value.copy(
                                        status = QuranRadioPlaybackStatus.PLAYING,
                                        reconnectAttempt = 0,
                                        errorDetail = ""
                                    )
                                } else {
                                    _state.value = _state.value.copy(
                                        status = QuranRadioPlaybackStatus.PAUSED
                                    )
                                }
                            }
                            Player.STATE_ENDED -> {
                                if (wantsPlayback) {
                                    scheduleAutoReconnect("Stream ended unexpectedly")
                                }
                            }
                            Player.STATE_IDLE -> Unit
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) {
                            reconnectAttempts = 0
                            reconnectJob?.cancel()
                            _state.value = _state.value.copy(
                                status = QuranRadioPlaybackStatus.PLAYING,
                                reconnectAttempt = 0,
                                errorDetail = ""
                            )
                        } else if (!wantsPlayback) {
                            _state.value = _state.value.copy(status = QuranRadioPlaybackStatus.PAUSED)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (wantsPlayback) {
                            scheduleAutoReconnect(error.localizedMessage ?: "Network drop")
                        } else {
                            _state.value = _state.value.copy(
                                status = QuranRadioPlaybackStatus.ERROR,
                                errorDetail = error.localizedMessage.orEmpty()
                            )
                        }
                    }
                })
                player = exo
            }
    }

    fun startOrResume(streamUrl: String) {
        val cleanUrl = streamUrl.trim()
        if (!cleanUrl.startsWith("https://")) {
            _state.value = _state.value.copy(
                status = QuranRadioPlaybackStatus.ERROR,
                errorDetail = "Invalid HTTPS stream URL"
            )
            return
        }
        wantsPlayback = true
        val urlChanged = cleanUrl != currentStreamUrl
        currentStreamUrl = cleanUrl
        reconnectJob?.cancel()
        val exo = ensurePlayer()
        if (urlChanged || exo.playbackState == Player.STATE_IDLE) {
            reconnectAttempts = 0
            _state.value = QuranRadioUiState(
                status = QuranRadioPlaybackStatus.BUFFERING,
                streamUrl = cleanUrl
            )
            exo.setMediaItem(MediaItem.fromUri(cleanUrl))
            exo.prepare()
        } else {
            _state.value = _state.value.copy(
                status = if (exo.isPlaying) QuranRadioPlaybackStatus.PLAYING else QuranRadioPlaybackStatus.BUFFERING,
                streamUrl = cleanUrl
            )
        }
        exo.playWhenReady = true
    }

    fun pause() {
        wantsPlayback = false
        reconnectJob?.cancel()
        player?.playWhenReady = false
        _state.value = _state.value.copy(status = QuranRadioPlaybackStatus.PAUSED)
    }

    fun reconnectNow() {
        val url = currentStreamUrl
        if (url.isBlank()) return
        reconnectAttempts = 0
        wantsPlayback = true
        reconnectJob?.cancel()
        val exo = ensurePlayer()
        _state.value = _state.value.copy(
            status = QuranRadioPlaybackStatus.BUFFERING,
            reconnectAttempt = 0,
            errorDetail = ""
        )
        exo.stop()
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.prepare()
        exo.playWhenReady = true
    }

    private fun scheduleAutoReconnect(reason: String) {
        if (!wantsPlayback || currentStreamUrl.isBlank()) return
        if (reconnectAttempts >= 8) {
            _state.value = _state.value.copy(
                status = QuranRadioPlaybackStatus.ERROR,
                errorDetail = reason
            )
            return
        }
        reconnectJob?.cancel()
        reconnectAttempts += 1
        val attemptNow = reconnectAttempts
        _state.value = _state.value.copy(
            status = QuranRadioPlaybackStatus.RECONNECTING,
            reconnectAttempt = attemptNow,
            errorDetail = reason
        )
        reconnectJob = scope.launch {
            val backoffMs = (2000L * attemptNow).coerceAtMost(12_000L)
            delay(backoffMs)
            if (!wantsPlayback || currentStreamUrl.isBlank()) return@launch
            val exo = ensurePlayer()
            exo.stop()
            exo.setMediaItem(MediaItem.fromUri(currentStreamUrl))
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    fun release() {
        wantsPlayback = false
        reconnectJob?.cancel()
        player?.release()
        player = null
        scope.cancel()
    }
}
