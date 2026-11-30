package com.example.ui.channels

import android.content.Context
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.VyoraChannel
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraLiveBadge
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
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
import kotlin.math.abs

enum class InternetStreamStatus {
    IDLE,
    BUFFERING,
    PLAYING,
    PAUSED,
    RECONNECTING,
    ERROR
}

data class InternetStreamUiState(
    val status: InternetStreamStatus = InternetStreamStatus.IDLE,
    val reconnectAttempt: Int = 0,
    val streamUrl: String = "",
    val isMuted: Boolean = false,
    val hasVideoTrack: Boolean = true,
    val isMovieSyncMode: Boolean = false,
    val errorDetail: String = ""
)

@OptIn(UnstableApi::class)
class ChannelInternetStreamController(
    context: Context
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var reconnectJob: Job? = null
    private var wantsPlayback: Boolean = false
    private var currentStreamUrl: String = ""
    private var reconnectAttempts = 0
    private var pendingSeekPositionMs: Long = -1L
    private var currentIsMovieSync: Boolean = false

    private val _state = MutableStateFlow(InternetStreamUiState())
    val state: StateFlow<InternetStreamUiState> = _state.asStateFlow()

    fun playerOrNull(): ExoPlayer? = player

    private fun ensurePlayer(): ExoPlayer {
        val existing = player
        if (existing != null) return existing
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setUserAgent("VYORA-TV/1.5 (Android)")
        val mediaSourceFactory = DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(httpFactory)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(mediaSourceFactory)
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
                                            InternetStreamStatus.RECONNECTING
                                        } else {
                                            InternetStreamStatus.BUFFERING
                                        },
                                        reconnectAttempt = reconnectAttempts
                                    )
                                }
                            }
                            Player.STATE_READY -> {
                                if (pendingSeekPositionMs > 0L) {
                                    val seekTarget = pendingSeekPositionMs
                                    pendingSeekPositionMs = -1L
                                    if (abs(exo.currentPosition - seekTarget) > 3_500L) {
                                        exo.seekTo(seekTarget)
                                    }
                                }
                                if (exo.playWhenReady) {
                                    reconnectAttempts = 0
                                    reconnectJob?.cancel()
                                    _state.value = _state.value.copy(
                                        status = InternetStreamStatus.PLAYING,
                                        reconnectAttempt = 0,
                                        errorDetail = ""
                                    )
                                } else {
                                    _state.value = _state.value.copy(status = InternetStreamStatus.PAUSED)
                                }
                            }
                            Player.STATE_ENDED -> {
                                if (wantsPlayback && !currentIsMovieSync) {
                                    scheduleAutoReconnect("Stream ended")
                                } else {
                                    wantsPlayback = false
                                    _state.value = _state.value.copy(status = InternetStreamStatus.PAUSED)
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
                                status = InternetStreamStatus.PLAYING,
                                reconnectAttempt = 0,
                                errorDetail = ""
                            )
                        } else if (!wantsPlayback && _state.value.status != InternetStreamStatus.ERROR) {
                            _state.value = _state.value.copy(status = InternetStreamStatus.PAUSED)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (wantsPlayback) {
                            scheduleAutoReconnect(error.localizedMessage ?: "Network drop")
                        } else {
                            _state.value = _state.value.copy(
                                status = InternetStreamStatus.ERROR,
                                errorDetail = error.localizedMessage.orEmpty()
                            )
                        }
                    }
                })
                player = exo
            }
    }

    fun startOrResume(streamUrl: String) {
        startSyncedMedia(mediaUrl = streamUrl, startPositionMs = 0L, isMovieSyncMode = false)
    }

    fun startSyncedMedia(
        mediaUrl: String,
        startPositionMs: Long = 0L,
        isMovieSyncMode: Boolean = false
    ) {
        val cleanUrl = mediaUrl.trim()
        if (!cleanUrl.startsWith("https://")) {
            _state.value = _state.value.copy(
                status = InternetStreamStatus.ERROR,
                errorDetail = "Invalid HTTPS stream URL"
            )
            return
        }
        wantsPlayback = true
        currentIsMovieSync = isMovieSyncMode
        val urlChanged = cleanUrl != currentStreamUrl
        currentStreamUrl = cleanUrl
        reconnectJob?.cancel()
        val exo = ensurePlayer()
        if (urlChanged || exo.playbackState == Player.STATE_IDLE) {
            reconnectAttempts = 0
            pendingSeekPositionMs = if (isMovieSyncMode && startPositionMs > 0L) startPositionMs else -1L
            _state.value = _state.value.copy(
                status = InternetStreamStatus.BUFFERING,
                reconnectAttempt = 0,
                streamUrl = cleanUrl,
                isMovieSyncMode = isMovieSyncMode,
                errorDetail = ""
            )
            exo.setMediaItem(MediaItem.fromUri(cleanUrl))
            exo.prepare()
            if (pendingSeekPositionMs > 0L) {
                exo.seekTo(pendingSeekPositionMs)
            }
        } else {
            if (isMovieSyncMode && startPositionMs > 0L) {
                syncDriftIfNeeded(startPositionMs)
            }
            _state.value = _state.value.copy(
                status = if (exo.isPlaying) InternetStreamStatus.PLAYING else InternetStreamStatus.BUFFERING,
                streamUrl = cleanUrl,
                isMovieSyncMode = isMovieSyncMode
            )
        }
        exo.playWhenReady = true
    }

    fun syncDriftIfNeeded(targetPositionMs: Long) {
        val exo = player ?: return
        if (!currentIsMovieSync || targetPositionMs <= 0L) return
        if (exo.playbackState == Player.STATE_READY && abs(exo.currentPosition - targetPositionMs) > 3_500L) {
            exo.seekTo(targetPositionMs)
        }
    }

    fun pause() {
        wantsPlayback = false
        reconnectJob?.cancel()
        player?.playWhenReady = false
        _state.value = _state.value.copy(status = InternetStreamStatus.PAUSED)
    }

    fun toggleMute() {
        val exo = player ?: ensurePlayer()
        val nextMuted = !_state.value.isMuted
        exo.volume = if (nextMuted) 0f else 1f
        _state.value = _state.value.copy(isMuted = nextMuted)
    }

    fun reconnectNow() {
        val url = currentStreamUrl
        if (url.isBlank()) return
        reconnectAttempts = 0
        wantsPlayback = true
        reconnectJob?.cancel()
        val exo = ensurePlayer()
        _state.value = _state.value.copy(
            status = InternetStreamStatus.BUFFERING,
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
        if (reconnectAttempts >= 6) {
            _state.value = _state.value.copy(
                status = InternetStreamStatus.ERROR,
                errorDetail = reason
            )
            return
        }
        reconnectJob?.cancel()
        reconnectAttempts += 1
        val attemptNow = reconnectAttempts
        _state.value = _state.value.copy(
            status = InternetStreamStatus.RECONNECTING,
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

@OptIn(UnstableApi::class)
@Composable
fun ChannelInternetStreamPlayerCard(
    channel: VyoraChannel,
    streamState: InternetStreamUiState,
    controller: ChannelInternetStreamController,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onReconnect: () -> Unit,
    onToggleMute: () -> Unit,
    playerTitleOverride: String? = null,
    playerSubtitleOverride: String? = null,
    badgeLabelOverride: String? = null,
    isAudioOnlyOverride: Boolean? = null,
    overlayContent: @Composable BoxScope.() -> Unit = {},
    bottomOverlayContent: @Composable BoxScope.() -> Unit = {}
) {
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val extType = channel.resolvedExternalStreamType()
    val isAudioOnly = isAudioOnlyOverride ?: (extType == ExternalStreamContentType.AUDIO_RADIO)
    val isPlaying = streamState.status == InternetStreamStatus.PLAYING
    val isBusy = streamState.status == InternetStreamStatus.BUFFERING ||
        streamState.status == InternetStreamStatus.RECONNECTING
    var isFullscreen by remember { mutableStateOf(false) }

    val typeIcon = when {
        streamState.isMovieSyncMode -> Icons.Filled.Movie
        extType == ExternalStreamContentType.FOREIGN_MOVIES -> Icons.Filled.Movie
        extType == ExternalStreamContentType.SPORTS -> Icons.Filled.SportsSoccer
        extType == ExternalStreamContentType.AUDIO_RADIO -> Icons.Filled.Radio
        else -> Icons.Filled.LiveTv
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, tokens.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("channel_internet_stream_player_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = extType.label(isArabic),
                        tint = tokens.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = playerTitleOverride
                                ?: channel.externalStreamLabel.ifBlank { extType.label(isArabic) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = playerSubtitleOverride ?: extType.label(isArabic),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                VyoraLiveBadge(label = badgeLabelOverride ?: vString(R.string.channels_live_badge))
            }

            if (!isAudioOnly) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isFullscreen) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = !streamState.isMovieSyncMode
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { pv ->
                                pv.useController = !streamState.isMovieSyncMode
                                val target = controller.playerOrNull()
                                if (pv.player !== target) {
                                    pv.player = target
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    overlayContent()

                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            color = EmeraldLive,
                            strokeWidth = 3.dp
                        )
                    }

                    IconButton(
                        onClick = { isFullscreen = true },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(48.dp)
                            .testTag("channel_ext_stream_fullscreen_btn")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.55f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = vString(R.string.channels_ext_stream_fullscreen),
                                tint = Color.White,
                                modifier = Modifier.padding(6.dp)
                            )
                        }
                    }

                    bottomOverlayContent()
                }
            }

            Text(
                text = when (streamState.status) {
                    InternetStreamStatus.PLAYING -> vString(R.string.channels_ext_stream_playing)
                    InternetStreamStatus.BUFFERING -> vString(R.string.channels_ext_stream_buffering)
                    InternetStreamStatus.RECONNECTING -> vString(R.string.channels_ext_stream_reconnecting, streamState.reconnectAttempt)
                    InternetStreamStatus.PAUSED -> vString(R.string.channels_quran_paused)
                    InternetStreamStatus.ERROR -> vString(R.string.channels_ext_stream_error)
                    InternetStreamStatus.IDLE -> vString(R.string.channels_ext_stream_buffering)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (streamState.status == InternetStreamStatus.ERROR) CrimsonError else EmeraldLive,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { if (isPlaying) onPause() else onPlay() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldLive,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("channel_ext_stream_play_pause_btn")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPlaying) vString(R.string.channels_quran_pause_btn)
                        else vString(R.string.channels_quran_play_btn),
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("channel_ext_stream_mute_btn")
                ) {
                    Icon(
                        imageVector = if (streamState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (streamState.isMuted) {
                            vString(R.string.channels_ext_stream_unmute)
                        } else {
                            vString(R.string.channels_ext_stream_mute)
                        }
                    )
                }

                OutlinedButton(
                    onClick = onReconnect,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("channel_ext_stream_reconnect_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = vString(R.string.channels_quran_reconnect_btn)
                    )
                }
            }
        }
    }

    if (isFullscreen && !isAudioOnly) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = !streamState.isMovieSyncMode
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { pv ->
                        pv.useController = !streamState.isMovieSyncMode
                        val target = controller.playerOrNull()
                        if (pv.player !== target) {
                            pv.player = target
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                overlayContent()
                bottomOverlayContent()
                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(48.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.65f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloseFullscreen,
                            contentDescription = vString(R.string.back),
                            tint = Color.White,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}
