package com.example.ui.channels

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ChannelMovie
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.VyoraChannel
import com.example.data.remote.FreeCinemaCatalogService
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.theme.AmberGold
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    private var backupStreamUrl: String = ""
    private var triedBackupForCurrent = false
    private var reconnectAttempts = 0
    private var pendingSeekPositionMs: Long = -1L
    private var liveTargetPositionProvider: (() -> Long)? = null
    private var currentIsMovieSync: Boolean = false

    @Volatile
    var onSyncedMovieEnded: (() -> Unit)? = null

    @Volatile
    var onSyncedMovieError: ((String) -> Unit)? = null

    private val _state = MutableStateFlow(InternetStreamUiState())
    val state: StateFlow<InternetStreamUiState> = _state.asStateFlow()

    fun playerOrNull(): ExoPlayer? = player

    private fun ensurePlayer(): ExoPlayer {
        val existing = player
        if (existing != null) return existing
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(18_000)
            .setReadTimeoutMs(20_000)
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
                                val dynamicTarget = if (currentIsMovieSync) liveTargetPositionProvider?.invoke() else null
                                val seekTarget = when {
                                    dynamicTarget != null && dynamicTarget > 0L -> dynamicTarget
                                    pendingSeekPositionMs > 0L -> pendingSeekPositionMs
                                    else -> -1L
                                }
                                pendingSeekPositionMs = -1L
                                if (seekTarget > 0L) {
                                    val dur = exo.duration
                                    val clamped = if (dur > 0L) seekTarget.coerceIn(0L, (dur - 2_000L).coerceAtLeast(0L)) else seekTarget
                                    if (abs(exo.currentPosition - clamped) > 3_500L) {
                                        exo.seekTo(clamped)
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
                                    val shouldReportSyncedEnd = wantsPlayback && currentIsMovieSync
                                    wantsPlayback = false
                                    _state.value = _state.value.copy(status = InternetStreamStatus.PAUSED)
                                    if (shouldReportSyncedEnd) {
                                        onSyncedMovieEnded?.invoke()
                                    }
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
                        val backup = backupStreamUrl
                        if (wantsPlayback && !triedBackupForCurrent && backup.startsWith("https://") && backup != currentStreamUrl) {
                            triedBackupForCurrent = true
                            currentStreamUrl = backup
                            reconnectAttempts = 0
                            _state.value = _state.value.copy(
                                status = InternetStreamStatus.RECONNECTING,
                                reconnectAttempt = 1,
                                streamUrl = backup,
                                errorDetail = "Switching to backup feed"
                            )
                            exo.stop()
                            exo.setMediaItem(MediaItem.fromUri(backup))
                            exo.prepare()
                            exo.playWhenReady = true
                            return
                        }
                        if (currentIsMovieSync) {
                            onSyncedMovieError?.invoke(error.localizedMessage ?: "Playback exception")
                        }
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
        isMovieSyncMode: Boolean = false,
        backupMediaUrl: String = "",
        titleHint: String = "",
        targetPositionProvider: (() -> Long)? = null
    ) {
        val cleanUrl = FreeCinemaCatalogService.resolveWorkingMediaUrl(mediaUrl, titleHint)
        val cleanBackup = FreeCinemaCatalogService.resolveWorkingMediaUrl(backupMediaUrl, titleHint)
        if (!cleanUrl.startsWith("https://")) {
            _state.value = _state.value.copy(
                status = InternetStreamStatus.ERROR,
                errorDetail = "Invalid HTTPS stream URL"
            )
            return
        }
        wantsPlayback = true
        currentIsMovieSync = isMovieSyncMode
        liveTargetPositionProvider = targetPositionProvider
        val urlChanged = cleanUrl != currentStreamUrl
        currentStreamUrl = cleanUrl
        backupStreamUrl = cleanBackup
        if (urlChanged) {
            triedBackupForCurrent = false
        }
        reconnectJob?.cancel()
        val exo = ensurePlayer()
        if (urlChanged || exo.playbackState == Player.STATE_IDLE || exo.playbackState == Player.STATE_ENDED) {
            reconnectAttempts = 0
            pendingSeekPositionMs = if (startPositionMs > 0L) startPositionMs else -1L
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
            val dur = exo.duration
            val clamped = if (dur > 0L) targetPositionMs.coerceIn(0L, (dur - 2_000L).coerceAtLeast(0L)) else targetPositionMs
            exo.seekTo(clamped)
        }
    }

    fun seekTo(positionMs: Long) {
        val exo = player ?: return
        val dur = exo.duration
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        exo.seekTo(clamped)
    }

    fun pause() {
        wantsPlayback = false
        reconnectJob?.cancel()
        player?.playWhenReady = false
        _state.value = _state.value.copy(status = InternetStreamStatus.PAUSED)
    }

    fun stopPlaybackCleanly() {
        wantsPlayback = false
        reconnectJob?.cancel()
        currentStreamUrl = ""
        backupStreamUrl = ""
        triedBackupForCurrent = false
        reconnectAttempts = 0
        pendingSeekPositionMs = -1L
        player?.let { exo ->
            exo.playWhenReady = false
            exo.stop()
            exo.clearMediaItems()
        }
        _state.value = _state.value.copy(
            status = InternetStreamStatus.IDLE,
            streamUrl = "",
            reconnectAttempt = 0,
            errorDetail = ""
        )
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
        triedBackupForCurrent = false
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
        reconnectJob?.cancel()
        reconnectAttempts = (reconnectAttempts + 1).coerceAtMost(100)
        val attemptNow = reconnectAttempts
        _state.value = _state.value.copy(
            status = InternetStreamStatus.RECONNECTING,
            reconnectAttempt = attemptNow,
            errorDetail = reason
        )
        reconnectJob = scope.launch {
            val backoffMs = (2000L * attemptNow).coerceAtMost(10_000L)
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
private fun createTexturePlayerView(ctx: Context, fillChannelFrame: Boolean = true): PlayerView {
    val inflated = runCatching {
        LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as? PlayerView
    }.getOrNull()
    return (inflated ?: PlayerView(ctx)).apply {
        useController = false
        resizeMode = if (fillChannelFrame) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        } else {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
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
    allowSeekControls: Boolean = !streamState.isMovieSyncMode,
    allowPauseControl: Boolean = false,
    overlayContent: @Composable BoxScope.() -> Unit = {},
    bottomOverlayContent: @Composable BoxScope.() -> Unit = {},
    fullscreenBottomBanner: @Composable () -> Unit = {}
) {
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val extType = channel.resolvedExternalStreamType()
    val isAudioOnly = isAudioOnlyOverride ?: (extType == ExternalStreamContentType.AUDIO_RADIO)
    val isPlaying = streamState.status == InternetStreamStatus.PLAYING
    val isBusy = streamState.status == InternetStreamStatus.BUFFERING ||
        streamState.status == InternetStreamStatus.RECONNECTING
    var isFullscreen by remember { mutableStateOf(false) }

    KeepScreenOnEffect(enabled = !isFullscreen && (isPlaying || isBusy))

    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(streamState.streamUrl, isPlaying) {
        while (true) {
            val exo = controller.playerOrNull()
            if (exo != null && !isScrubbing) {
                val dur = exo.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                val pos = exo.currentPosition.coerceAtLeast(0L)
                durationMs = dur
                positionMs = pos
            }
            delay(500L)
        }
    }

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

            var isBufferingLong by remember(streamState.streamUrl, streamState.status) { mutableStateOf(false) }
            LaunchedEffect(streamState.status, streamState.streamUrl) {
                if (streamState.status == InternetStreamStatus.BUFFERING ||
                    streamState.status == InternetStreamStatus.IDLE
                ) {
                    delay(2600L)
                    isBufferingLong = true
                } else {
                    isBufferingLong = false
                }
            }
            val showInterruptionBanner = streamState.status == InternetStreamStatus.RECONNECTING ||
                streamState.status == InternetStreamStatus.ERROR ||
                isBufferingLong

            if (!isAudioOnly) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(CHANNEL_PLAYER_INLINE_ASPECT_RATIO)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isFullscreen) {
                        AndroidView(
                            factory = { ctx -> createTexturePlayerView(ctx, fillChannelFrame = true) },
                            update = { pv ->
                                pv.useController = false
                                pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                val target = controller.playerOrNull()
                                if (pv.player !== target) {
                                    pv.player = target
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    overlayContent()

                    if (showInterruptionBanner) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .testTag("channel_stream_interrupted_banner")
                        ) {
                            Text(
                                text = vString(R.string.vyora_tv_stream_interrupted_notice),
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    bottomOverlayContent()
                }
            }

            if (!isAudioOnly && allowSeekControls && durationMs > 0L) {
                val sliderVal = if (isScrubbing) {
                    scrubProgress
                } else {
                    (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Slider(
                        value = sliderVal,
                        onValueChange = { pct ->
                            isScrubbing = true
                            scrubProgress = pct
                        },
                        onValueChangeFinished = {
                            isScrubbing = false
                            controller.seekTo((scrubProgress * durationMs).toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = tokens.secondary,
                            activeTrackColor = EmeraldLive
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatClockDuration(
                                if (isScrubbing) (scrubProgress * durationMs).toLong() else positionMs
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatClockDuration(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                if (allowPauseControl) {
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
                } else {
                    // Continuous linear TV channel: show live mute toggle as primary button and never show Pause
                    OutlinedButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("channel_ext_stream_mute_btn")
                    ) {
                        Icon(
                            imageVector = if (streamState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (streamState.isMuted) {
                                vString(R.string.channels_ext_stream_unmute)
                            } else {
                                vString(R.string.channels_ext_stream_mute)
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (allowPauseControl) {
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

                if (!isAudioOnly) {
                    IconButton(
                        onClick = { isFullscreen = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("channel_ext_stream_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fullscreen,
                            contentDescription = vString(R.string.channels_ext_stream_fullscreen),
                            tint = tokens.primary
                        )
                    }
                }
            }
        }
    }

    if (isFullscreen && !isAudioOnly) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            KeepScreenOnEffect(enabled = isPlaying || isBusy)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx -> createTexturePlayerView(ctx, fillChannelFrame = false) },
                    update = { pv ->
                        pv.useController = false
                        val target = controller.playerOrNull()
                        if (pv.player !== target) {
                            pv.player = target
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                overlayContent()
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (allowSeekControls && durationMs > 0L) {
                        val sliderVal = if (isScrubbing) {
                            scrubProgress
                        } else {
                            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            if (allowPauseControl) {
                                IconButton(onClick = { if (isPlaying) onPause() else onPlay() }, modifier = Modifier.size(40.dp)) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White
                                    )
                                }
                            }
                            Slider(
                                value = sliderVal,
                                onValueChange = { pct ->
                                    isScrubbing = true
                                    scrubProgress = pct
                                },
                                onValueChangeFinished = {
                                    isScrubbing = false
                                    controller.seekTo((scrubProgress * durationMs).toLong())
                                },
                                colors = SliderDefaults.colors(thumbColor = tokens.secondary, activeTrackColor = EmeraldLive),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${formatClockDuration(positionMs)} / ${formatClockDuration(durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        bottomOverlayContent()
                    }
                    fullscreenBottomBanner()
                }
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

/**
 * Default 5-second looping "بث تجريبي" standby player shown when a channel has no active live feed,
 * external stream, or scheduled show airing right now.
 */
@Composable
fun ChannelTestBroadcastStandbyCard(
    channel: VyoraChannel,
    nextScheduledItem: ChannelMovie? = null,
    overlayContent: @Composable BoxScope.() -> Unit = {},
    bottomOverlayContent: @Composable BoxScope.() -> Unit = {},
    fullscreenBottomBanner: @Composable () -> Unit = {}
) {
    val tokens = VyoraTheme.tokens
    var isFullscreen by remember { mutableStateOf(false) }

    val nextLabel = remember(nextScheduledItem?.id, nextScheduledItem?.scheduledStartAtMs) {
        nextScheduledItem?.let {
            val hm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it.scheduledStartAtMs))
            "${it.title} • $hm"
        }.orEmpty()
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, tokens.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("channel_test_broadcast_standby_card")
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
                        imageVector = Icons.Filled.Tv,
                        contentDescription = null,
                        tint = tokens.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = channel.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = vString(R.string.vyora_tv_standby_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AmberGold.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = vString(R.string.vyora_tv_standby_pill),
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(CHANNEL_PLAYER_INLINE_ASPECT_RATIO)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                VyoraFiveSecondStandbyStage(isFullscreen = false)
                overlayContent()
                bottomOverlayContent()
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (nextLabel.isNotBlank()) {
                    Text(
                        text = vString(R.string.vyora_tv_cinema_next_up, nextLabel),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.secondary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                IconButton(
                    onClick = { isFullscreen = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("channel_standby_fullscreen_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = vString(R.string.channels_ext_stream_fullscreen),
                        tint = tokens.primary
                    )
                }
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            KeepScreenOnEffect(enabled = true)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                VyoraFiveSecondStandbyStage(isFullscreen = true)
                overlayContent()
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        bottomOverlayContent()
                    }
                    fullscreenBottomBanner()
                }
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

@Composable
private fun VyoraFiveSecondStandbyStage(isFullscreen: Boolean) {
    val infinite = rememberInfiniteTransition(label = "vyora_5s_standby")
    val cycleProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "standby_progress"
    )
    val brandColorA by infinite.animateColor(
        initialValue = Color(0xFF00E5FF),
        targetValue = Color(0xFFFFD54F),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vyora_color_a"
    )
    val brandColorB by infinite.animateColor(
        initialValue = Color(0xFF7C4DFF),
        targetValue = Color(0xFF1DE9B6),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vyora_color_b"
    )
    val brandColorC by infinite.animateColor(
        initialValue = Color(0xFFFF4081),
        targetValue = Color(0xFF38BDF8),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vyora_color_c"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF141B3A),
                        Color(0xFF090D1F),
                        Color(0xFF03050C)
                    )
                )
            )
            .testTag("vyora_5s_standby_stage"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (size.minDimension * 0.36f)
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = brandColorA.copy(alpha = 0.12f),
                radius = radius * (0.95f + 0.08f * kotlin.math.sin(cycleProgress * 6.283185f)),
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(brandColorA, brandColorB, brandColorC, brandColorA)),
                startAngle = cycleProgress * 360f,
                sweepAngle = 210f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
                style = Stroke(width = 3.dp.toPx())
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 10.dp else 6.dp),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Text(
                text = "بث تجريبي",
                color = Color.White,
                fontSize = if (isFullscreen) 24.sp else 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "VYORA",
                style = TextStyle(
                    brush = Brush.linearGradient(listOf(brandColorA, brandColorB, brandColorC)),
                    fontSize = if (isFullscreen) 44.sp else 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 5.sp
                ),
                textAlign = TextAlign.Center
            )
            Text(
                text = "انتظرونا قريباً",
                color = Color.White.copy(alpha = 0.88f),
                fontSize = if (isFullscreen) 20.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .width(if (isFullscreen) 180.dp else 120.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(cycleProgress.coerceIn(0.05f, 1f))
                        .height(3.dp)
                        .background(Brush.horizontalGradient(listOf(brandColorA, brandColorB, brandColorC)))
                )
            }
        }
    }
}

/**
 * Visual broadcast stage when an active scheduled TV Program (without external stream URL)
 * is currently on air on the channel.
 */
@Composable
fun ChannelScheduledProgramAirCard(
    channel: VyoraChannel,
    programItem: ChannelMovie,
    nowMs: Long,
    nextLabel: String = "",
    overlayContent: @Composable BoxScope.() -> Unit = {},
    bottomOverlayContent: @Composable BoxScope.() -> Unit = {},
    fullscreenBottomBanner: @Composable () -> Unit = {}
) {
    val tokens = VyoraTheme.tokens
    var isFullscreen by remember { mutableStateOf(false) }
    KeepScreenOnEffect(enabled = !isFullscreen)
    val startMs = programItem.scheduledStartAtMs
    val endMs = programItem.effectiveEndAtMs().coerceAtLeast(startMs + 60_000L)
    val total = (endMs - startMs).coerceAtLeast(1L)
    val progress = ((nowMs - startMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val timeFmt = remember(startMs, endMs) {
        val f = SimpleDateFormat("HH:mm", Locale.getDefault())
        "${f.format(Date(startMs))} – ${f.format(Date(endMs))}"
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, EmeraldLive.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("channel_scheduled_program_air_card")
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = programItem.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = timeFmt,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.secondary
                    )
                }
                VyoraLiveBadge(label = vString(R.string.vyora_tv_on_air_badge))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(CHANNEL_PLAYER_INLINE_ASPECT_RATIO)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF14213D), Color(0xFF0B0F1A)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (programItem.posterUrl.startsWith("https://")) {
                    AsyncImage(
                        model = FreeCinemaCatalogService.resolveWorkingPosterUrl(programItem.posterUrl),
                        contentDescription = programItem.title,
                        contentScale = ContentScale.Crop,
                        alpha = 0.42f,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldLive,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = programItem.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (programItem.description.isNotBlank()) {
                        Text(
                            text = programItem.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(150.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceAtLeast(0.04f))
                                .height(4.dp)
                                .background(EmeraldLive)
                        )
                    }
                }
                overlayContent()
                bottomOverlayContent()
            }

            // Controls and next-program status below the video box
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (nextLabel.isNotBlank()) {
                        vString(R.string.vyora_tv_cinema_next_up, nextLabel)
                    } else {
                        timeFmt
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.secondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { isFullscreen = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("channel_program_fullscreen_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = vString(R.string.channels_ext_stream_fullscreen),
                        tint = tokens.primary
                    )
                }
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            KeepScreenOnEffect(enabled = true)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF14213D), Color(0xFF03050C)))),
                contentAlignment = Alignment.Center
            ) {
                if (programItem.posterUrl.startsWith("https://")) {
                    AsyncImage(
                        model = FreeCinemaCatalogService.resolveWorkingPosterUrl(programItem.posterUrl),
                        contentDescription = programItem.title,
                        contentScale = ContentScale.Crop,
                        alpha = 0.36f,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 28.dp)
                ) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = EmeraldLive,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = programItem.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    if (programItem.description.isNotBlank()) {
                        Text(
                            text = programItem.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(220.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceAtLeast(0.04f))
                                .height(5.dp)
                                .background(EmeraldLive)
                        )
                    }
                }
                overlayContent()
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        bottomOverlayContent()
                    }
                    fullscreenBottomBanner()
                }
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

private fun formatClockDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

