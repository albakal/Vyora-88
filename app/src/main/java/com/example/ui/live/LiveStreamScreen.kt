package com.example.ui.live

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ChannelAdResolver
import com.example.data.model.LiveComment
import com.example.data.model.LiveGift
import com.example.data.model.LiveGiftCatalog
import com.example.data.model.LiveGiftItem
import com.example.data.model.LiveStream
import com.example.data.model.LiveBattle
import com.example.data.repository.LivePeerSignaling
import com.example.live.WebRtcConnectionState
import com.example.live.WebRtcLiveManager
import com.example.media.FaceFilterPreset
import com.example.ui.VyoraAppViewModel
import com.example.ui.channels.ChannelLogoWatermarkOverlay
import com.example.ui.channels.ChannelNewsTickerBar
import com.example.ui.channels.UnifiedBottomBannerAdBar
import com.example.ui.channels.buildEffectiveChannelNewsItems
import com.example.ui.components.FaceFilterBar
import com.example.ui.components.InteractiveGameOverlayCanvas
import com.example.ui.components.InteractiveGameSelectorBar
import com.example.ui.components.InteractiveGameType
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraLiveBadge
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveLobbyScreen(
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onOpenAgencies: () -> Unit = {},
    onOpenChannels: () -> Unit = {},
    onEnterStream: (streamId: String, isHost: Boolean) -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val scope = rememberCoroutineScope()
    val streams by viewModel.activeLiveStreams.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val incomingBattleInvites by viewModel.observeIncomingBattleInvites().collectAsStateWithLifecycle(initialValue = emptyList())
    var showStartDialog by remember { mutableStateOf(false) }
    var streamTitle by remember { mutableStateOf("") }
    var isStartingLive by remember { mutableStateOf(false) }

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        hasPermissions = res[Manifest.permission.CAMERA] == true && res[Manifest.permission.RECORD_AUDIO] == true
        if (hasPermissions) {
            showStartDialog = true
        } else {
            viewModel.showToast(context.getString(R.string.permission_camera_audio))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.tab_live)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = onOpenAgencies,
                        modifier = Modifier.testTag("live_lobby_agencies_btn")
                    ) {
                        Text(vString(R.string.live_agencies_chip), color = tokens.secondary)
                    }
                    Button(
                        onClick = {
                            if (hasPermissions) {
                                showStartDialog = true
                            } else {
                                permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.tertiary,
                            contentColor = tokens.onTertiary
                        ),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .testTag("open_go_live_dialog_btn")
                    ) {
                        Text(vString(R.string.studio_go_live), color = tokens.onTertiary)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenChannels,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("live_lobby_vyora_channels_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Radio,
                        contentDescription = vString(R.string.vyora_channels_title),
                        tint = tokens.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = vString(R.string.vyora_channels_entry_btn),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.secondary
                    )
                }
            }

            if (incomingBattleInvites.isNotEmpty()) {
                val topInvite = incomingBattleInvites.first()
                IncomingPkInviteBanner(
                    invite = topInvite,
                    onAccept = {
                        viewModel.respondToLiveBattleInvite(
                            invite = topInvite,
                            accept = true,
                            myCurrentStreamId = "",
                            onJoinHostRoom = { targetStreamId ->
                                onEnterStream(targetStreamId, false)
                            }
                        )
                    },
                    onDecline = {
                        viewModel.respondToLiveBattleInvite(invite = topInvite, accept = false)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (streams.isEmpty()) {
                VyoraEmptyState(
                    iconKind = VyoraThemeIconKind.LIVE,
                    title = vString(R.string.no_live_streams),
                    subtitle = vString(R.string.studio_go_live),
                    actionLabel = vString(R.string.start_live_btn),
                    onAction = {
                        if (hasPermissions) showStartDialog = true
                        else permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                items(streams, key = { it.id }) { stream ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEnterStream(stream.id, stream.hostId == viewModel.currentUserId) }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VyoraAvatar(
                                avatarUrl = stream.hostAvatarUrl,
                                name = stream.hostUsername,
                                size = 54.dp,
                                isLive = true
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stream.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("@${stream.hostUsername}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (stream.hostId in verifiedUserIds) {
                                        VerifiedBlueBadge(size = 14.dp)
                                    }
                                }
                                if (stream.giftsCount > 0L) {
                                    Text(
                                        text = "🎁 ${vString(R.string.live_gifts_total_pts, stream.giftsCount.toInt(), stream.giftsPointsTotal.toInt())}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFACC15)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = tokens.tertiary
                            ) {
                                Text(
                                    text = buildString {
                                        append(vString(R.string.live_viewers, stream.viewerCount.toInt()))
                                        val spkCount = stream.activeSpeakerIds().size
                                        if (spkCount > 1) {
                                            append(" • ")
                                            append(vString(R.string.live_speakers_count_badge, spkCount))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.onTertiary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    if (showStartDialog) {
        AlertDialog(
            onDismissRequest = { if (!isStartingLive) showStartDialog = false },
            title = { Text(vString(R.string.start_live_btn)) },
            text = {
                OutlinedTextField(
                    value = streamTitle,
                    onValueChange = { streamTitle = it },
                    label = { Text(vString(R.string.live_title_hint)) },
                    enabled = !isStartingLive,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_title_input")
                )
            },
            confirmButton = {
                Button(
                    enabled = !isStartingLive,
                    modifier = Modifier.testTag("confirm_start_live_btn"),
                    onClick = {
                        isStartingLive = true
                        scope.launch {
                            val created = viewModel.startLiveStream(streamTitle)
                            isStartingLive = false
                            if (created != null) {
                                showStartDialog = false
                                streamTitle = ""
                                onEnterStream(created.id, true)
                            }
                        }
                    }
                ) {
                    if (isStartingLive) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(vString(R.string.start_live_btn))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isStartingLive,
                    onClick = { showStartDialog = false }
                ) {
                    Text(vString(R.string.dismiss))
                }
            }
        )
    }
}

@Composable
fun LiveRoomScreen(
    streamId: String,
    isHost: Boolean,
    viewModel: VyoraAppViewModel,
    onExit: () -> Unit,
    onNavigateToWalletTopUp: () -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val scope = rememberCoroutineScope()
    val stream by viewModel.observeLiveStream(streamId).collectAsStateWithLifecycle(initialValue = null)
    val comments by viewModel.observeLiveComments(streamId).collectAsStateWithLifecycle(initialValue = emptyList())
    val liveGifts by viewModel.observeLiveGifts(streamId).collectAsStateWithLifecycle(initialValue = emptyList())
    val wallet by viewModel.wallet.collectAsStateWithLifecycle()
    val giftCatalog by viewModel.giftCatalog.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val globalTvNews by viewModel.globalTvNews.collectAsStateWithLifecycle()
    val activeUsers by viewModel.activeUsers.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val linkedChannel = remember(channels, streamId) {
        channels.firstOrNull { !it.isQuranRadio && it.activeLiveStreamId == streamId }
            ?: viewModel.resolveChannelForLiveStream(streamId)
    }
    val channelNews by remember(linkedChannel?.id) {
        val chId = linkedChannel?.id.orEmpty()
        if (chId.isNotBlank()) viewModel.observeChannelNews(chId) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val linkedChannelAds by remember(linkedChannel?.id) {
        val chId = linkedChannel?.id.orEmpty()
        if (chId.isNotBlank()) viewModel.observeChannelAds(chId, includeInactive = false) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activePlatformAds by viewModel.activeAds.collectAsStateWithLifecycle()
    val serverOffsetMs by viewModel.serverClockOffsetMs.collectAsStateWithLifecycle()
    var nowMs by remember(serverOffsetMs) { mutableLongStateOf(System.currentTimeMillis() + serverOffsetMs) }
    LaunchedEffect(serverOffsetMs) {
        while (true) {
            nowMs = System.currentTimeMillis() + serverOffsetMs
            delay(10_000L)
        }
    }
    val eligibleLiveBanners = remember(linkedChannel, linkedChannelAds, activePlatformAds, adminSettings.adsEnabled, nowMs / 10_000L) {
        val ch = linkedChannel
        if (ch != null && ch.isQuranRadio) return@remember emptyList()
        ChannelAdResolver.buildEligibleBottomBannerRotation(
            channelId = ch?.id.orEmpty(),
            channelAds = linkedChannelAds,
            platformAds = activePlatformAds,
            allowChannelAds = ch != null && ch.canRunAds && !ch.isSuspendedByAdmin,
            allowPlatformAds = ch != null && !ch.isSuspendedByAdmin && adminSettings.adsEnabled,
            nowMs = nowMs
        )
    }
    var liveBannerIndex by remember(streamId) { mutableIntStateOf(0) }
    var liveBannerCycle by remember(streamId) { mutableIntStateOf(0) }
    LaunchedEffect(eligibleLiveBanners) {
        if (eligibleLiveBanners.isEmpty()) return@LaunchedEffect
        while (true) {
            val item = eligibleLiveBanners[liveBannerIndex % eligibleLiveBanners.size]
            delay(item.rotationDurationSec * 1000L)
            liveBannerIndex = (liveBannerIndex + 1) % eligibleLiveBanners.size
            liveBannerCycle += 1
        }
    }
    val effectiveChannelNews = remember(linkedChannel, channelNews, globalTvNews, stream?.title) {
        val ch = linkedChannel ?: return@remember emptyList()
        val raw = (channelNews + globalTvNews)
            .filter { it.isEligibleAt(nowMs) }
            .sortedByDescending { it.priority }
        buildEffectiveChannelNewsItems(
            channel = ch,
            rawEligibleNews = raw,
            nowPlayingTitle = stream?.title
        )
    }

    var commentText by remember { mutableStateOf("") }
    var isMicMuted by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var showGameBar by remember { mutableStateOf(false) }
    var activeGame by remember { mutableStateOf(InteractiveGameType.NONE) }
    var showGiftSheet by remember { mutableStateOf(false) }
    var showSpeakersSheet by remember { mutableStateOf(false) }
    var sendingGiftId by remember { mutableStateOf<String?>(null) }
    var kickCandidateComment by remember { mutableStateOf<LiveComment?>(null) }
    val activeLiveStreams by viewModel.activeLiveStreams.collectAsStateWithLifecycle()
    val activeBattleStreamId = stream?.resolvedBattleStreamId()?.ifBlank { streamId } ?: streamId
    val activeBattle by viewModel.observeActiveBattle(activeBattleStreamId).collectAsStateWithLifecycle(initialValue = null)
    val battlePendingTaps by viewModel.battlePendingTaps.collectAsStateWithLifecycle()
    val incomingBattleInvites by viewModel.observeIncomingBattleInvites().collectAsStateWithLifecycle(initialValue = emptyList())
    val acceptedSentBattleInvites by viewModel.observeAcceptedSentBattleInvites().collectAsStateWithLifecycle(initialValue = emptyList())
    var showBattleStartDialog by remember { mutableStateOf(false) }
    var battleNowMs by remember(activeBattle?.id, serverOffsetMs) {
        mutableLongStateOf(System.currentTimeMillis() + serverOffsetMs)
    }

    LaunchedEffect(activeBattle?.id, activeBattle?.status, serverOffsetMs) {
        val currentBattle = activeBattle
        if (currentBattle != null && currentBattle.status == "active") {
            while (true) {
                val now = System.currentTimeMillis() + serverOffsetMs
                battleNowMs = now
                if (currentBattle.isTimeUp(now)) {
                    if (isHost || viewModel.currentUserId == currentBattle.host1Id || viewModel.currentUserId == currentBattle.host2Id) {
                        viewModel.settleLiveBattleResult(activeBattleStreamId, currentBattle)
                    }
                    break
                }
                delay(500L)
            }
        }
    }

    LaunchedEffect(acceptedSentBattleInvites, isHost, stream) {
        if (isHost && acceptedSentBattleInvites.isNotEmpty()) {
            acceptedSentBattleInvites.forEach { invite ->
                viewModel.handleAcceptedSentBattleInvite(invite, stream)
            }
        }
    }

    val activeStream = stream
    val myUid = viewModel.currentUserId
    val isCoHost = !isHost && activeStream != null && myUid in activeStream.coHostIds
    val isSpeaker = isHost || isCoHost
    val hasRequestedJoin = !isSpeaker && activeStream != null && myUid in activeStream.speakerRequestIds
    val activeSpeakerIds = remember(activeStream, isHost, myUid) {
        activeStream?.activeSpeakerIds(LiveStream.MAX_LIVE_SPEAKERS)
            ?: if (isHost) listOf(myUid) else emptyList()
    }
    var viewerSupportHost1 by remember(activeBattle?.id, myUid, isHost) {
        mutableStateOf(
            when {
                activeBattle == null -> true
                myUid == activeBattle?.host2Id -> false
                else -> true
            }
        )
    }

    var bannerGift by remember(streamId) { mutableStateOf<LiveGift?>(null) }
    var lastShownGiftId by remember(streamId) { mutableStateOf<String?>(null) }
    var giftsBaselineCaptured by remember(streamId) { mutableStateOf(false) }

    LaunchedEffect(liveGifts) {
        val latest = liveGifts.lastOrNull()
        if (!giftsBaselineCaptured) {
            giftsBaselineCaptured = true
            if (latest != null) {
                val ageSec = (System.currentTimeMillis() / 1000L) - (latest.createdAt?.seconds ?: 0L)
                if (ageSec <= 12L) {
                    lastShownGiftId = latest.id
                    bannerGift = latest
                    delay(3800L)
                    if (bannerGift?.id == latest.id) bannerGift = null
                } else {
                    lastShownGiftId = latest.id
                }
            }
            return@LaunchedEffect
        }
        if (latest != null && latest.id != lastShownGiftId) {
            lastShownGiftId = latest.id
            bannerGift = latest
            delay(3800L)
            if (bannerGift?.id == latest.id) {
                bannerGift = null
            }
        }
    }

    var hasAudioOnlyPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasSpeakerPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                hasAudioOnlyPermission
        )
    }
    val isAudioOnlyRole = !isHost && activeStream != null && activeStream.isAudioOnlySpeaker(myUid)
    val hasRequiredSpeakerPermissions = if (isAudioOnlyRole) hasAudioOnlyPermission else hasSpeakerPermissions

    val speakerPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val micOk = res[Manifest.permission.RECORD_AUDIO] == true || hasAudioOnlyPermission
        val camOk = res[Manifest.permission.CAMERA] == true
        hasAudioOnlyPermission = micOk
        hasSpeakerPermissions = camOk && micOk
        if (!(if (isAudioOnlyRole) micOk else (camOk && micOk))) {
            viewModel.showToast(
                context.getString(if (isAudioOnlyRole) R.string.permission_audio_only else R.string.permission_camera_audio)
            )
        }
    }

    val audioCallInPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioOnlyPermission = granted
        if (granted) {
            viewModel.requestJoinLiveAsAudioCaller(streamId)
        } else {
            viewModel.showToast(context.getString(R.string.permission_audio_only))
        }
    }

    LaunchedEffect(isSpeaker, isAudioOnlyRole) {
        if (isSpeaker) {
            if (isAudioOnlyRole && !hasAudioOnlyPermission) {
                speakerPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            } else if (!isAudioOnlyRole && !hasSpeakerPermissions) {
                speakerPermLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
            }
        }
    }

    val replayFile = remember(streamId, isHost) {
        if (isHost) {
            val dir = File(context.cacheDir, "live_replays").apply { mkdirs() }
            File(dir, "live_${streamId}_${System.currentTimeMillis()}.mp4")
        } else {
            null
        }
    }

    val hasExited = remember(streamId) { AtomicBoolean(false) }

    // Free multi-host WebRTC P2P manager supporting 1 host + up to 3 co-hosts (4 split-screen speakers)
    val webRtcManager = remember(streamId, isHost) {
        WebRtcLiveManager(
            context = context,
            isPrimaryHost = isHost,
            onLocalOfferReady = { peerDocId, nonce, sdp ->
                scope.launch { viewModel.publishLiveHostOffer(streamId, peerDocId, sdp, nonce) }
            },
            onLocalAnswerReady = { peerDocId, nonce, sdp ->
                scope.launch { viewModel.publishLiveViewerAnswer(streamId, peerDocId, sdp, nonce) }
            },
            onLocalIceCandidate = { peerDocId, fromBroadcaster, _, candidate ->
                scope.launch { viewModel.appendLiveIceCandidate(streamId, peerDocId, fromBroadcaster, candidate) }
            },
            onPeerConnectionFailed = { failedPeerId, isOutbound ->
                scope.launch {
                    if (!isOutbound && !hasExited.get()) {
                        viewModel.removeLivePeerSlot(streamId, failedPeerId)
                        delay(500L)
                        val spkId = failedPeerId.substringBefore("__")
                        if (spkId.isNotBlank() && spkId != myUid && !hasExited.get()) {
                            viewModel.ensureLiveSpeakerReceiverSlot(streamId, spkId, forceReset = true)
                        }
                    }
                }
            }
        )
    }

    val connState by webRtcManager.connectionState.collectAsStateWithLifecycle()
    val hasLocalVideo by webRtcManager.hasLocalVideo.collectAsStateWithLifecycle()
    val remoteVideoSpeakerIds by webRtcManager.remoteVideoSpeakerIds.collectAsStateWithLifecycle()
    val renderedVideoSpeakerIds by webRtcManager.renderedVideoSpeakerIds.collectAsStateWithLifecycle()
    val remoteAudioSpeakerIds by webRtcManager.remoteAudioSpeakerIds.collectAsStateWithLifecycle()
    val activeFilter by webRtcManager.filterPreset.collectAsStateWithLifecycle()
    val beautyIntensity by webRtcManager.beautyIntensityState.collectAsStateWithLifecycle()
    val detectedFaces by webRtcManager.detectedFaces.collectAsStateWithLifecycle()
    val isRecordingReplay by webRtcManager.isRecordingReplay.collectAsStateWithLifecycle()

    var prevCoHostState by remember(streamId) { mutableStateOf(false) }
    LaunchedEffect(isCoHost) {
        if (!isHost && isCoHost != prevCoHostState) {
            prevCoHostState = isCoHost
            if (isCoHost) {
                viewModel.showToast(context.getString(R.string.live_promoted_cohost_toast))
            } else {
                viewModel.showToast(context.getString(R.string.live_removed_cohost_toast))
            }
        }
    }

    LaunchedEffect(activeGame, isSpeaker) {
        if (isSpeaker) {
            webRtcManager.setFaceTrackingEnabled(activeGame == InteractiveGameType.STAR_CATCHER)
        } else {
            webRtcManager.setFaceTrackingEnabled(false)
        }
    }

    var showHostEndChoiceDialog by remember { mutableStateOf(false) }

    val finalizeAndExitLiveRoom: (saveRecording: Boolean, () -> Unit) -> Unit = { saveRecording, navigateAction ->
        if (hasExited.compareAndSet(false, true)) {
            if (isHost) {
                val finalized = webRtcManager.stopAndFinalizeReplay()
                if (saveRecording) {
                    viewModel.endAndSaveLiveStream(
                        context = context,
                        streamId = streamId,
                        streamTitle = stream?.title.orEmpty(),
                        recordedFilePath = finalized?.absolutePath
                    )
                } else {
                    viewModel.endAndDiscardLiveStream(
                        streamId = streamId,
                        recordedFilePath = finalized?.absolutePath ?: replayFile?.absolutePath
                    )
                }
            } else {
                if (isCoHost) {
                    viewModel.removeLiveCoHost(streamId, myUid)
                }
                if (hasRequestedJoin) {
                    viewModel.cancelLiveSpeakerRequest(streamId)
                }
                viewModel.joinOrLeaveLiveViewer(streamId, -1L)
                viewModel.removeAllInboundLivePeersForMe(streamId)
            }
            navigateAction()
        }
    }

    val exitLiveRoom: (() -> Unit) -> Unit = { navigateAction ->
        finalizeAndExitLiveRoom(true, navigateAction)
    }

    val handleExit: () -> Unit = {
        if (isHost) {
            showHostEndChoiceDialog = true
        } else {
            finalizeAndExitLiveRoom(false, onExit)
        }
    }

    KeepScreenOnEffect(enabled = !hasExited.get())

    LaunchedEffect(stream?.kickedUserIds, isHost) {
        if (!isHost && stream != null && myUid in stream!!.kickedUserIds) {
            viewModel.showToast(context.getString(R.string.live_you_were_kicked))
            finalizeAndExitLiveRoom(false, onExit)
        }
    }

    BackHandler(onBack = handleExit)

    // Viewer presence counter (once per join for non-primary-hosts)
    DisposableEffect(streamId, isHost) {
        if (!isHost) {
            viewModel.joinOrLeaveLiveViewer(streamId, 1L)
        }
        onDispose {
            if (!isHost) {
                if (isCoHost) {
                    viewModel.removeLiveCoHost(streamId, myUid)
                }
                viewModel.removeAllInboundLivePeersForMe(streamId)
                viewModel.removeAllOutboundLivePeersForMe(streamId)
            }
            webRtcManager.release()
        }
    }

    // Start/stop local camera & mic dynamically when host, video co-host, or audio-only caller
    LaunchedEffect(streamId, isSpeaker, isAudioOnlyRole, hasRequiredSpeakerPermissions) {
        if (isSpeaker && hasRequiredSpeakerPermissions) {
            if (isAudioOnlyRole) {
                webRtcManager.startLocalAudioOnlyMedia()
            } else {
                webRtcManager.startLocalMedia(recordingOutputFile = if (isHost) replayFile else null)
            }
        } else if (!isHost && !isCoHost) {
            webRtcManager.stopLocalMediaForDemotion()
            viewModel.removeAllOutboundLivePeersForMe(streamId)
        }
    }

    // Track which remote speakers were reset once for this LiveRoomScreen session
    val initializedReceiverSpeakers = remember(streamId) { HashSet<String>() }
    LaunchedEffect(streamId, activeSpeakerIds, myUid) {
        val remoteSpeakers = activeSpeakerIds.filter { it != myUid && it.isNotBlank() }
        remoteSpeakers.forEach { spkId ->
            val firstTimeInRoom = initializedReceiverSpeakers.add(spkId)
            viewModel.ensureLiveSpeakerReceiverSlot(
                streamId = streamId,
                broadcasterId = spkId,
                forceReset = firstTimeInRoom
            )
        }
    }

    val reconnectAllInboundSpeakers: () -> Unit = {
        scope.launch {
            val remoteSpeakers = activeSpeakerIds.filter { it != myUid && it.isNotBlank() }
            remoteSpeakers.forEach { spkId ->
                webRtcManager.removeSpeakerInboundConnections(spkId)
            }
            viewModel.removeAllInboundLivePeersForMe(streamId)
            delay(300L)
            remoteSpeakers.forEach { spkId ->
                if (!hasExited.get()) {
                    viewModel.ensureLiveSpeakerReceiverSlot(
                        streamId = streamId,
                        broadcasterId = spkId,
                        forceReset = true
                    )
                }
            }
        }
    }

    val hasAnyRemoteMedia = renderedVideoSpeakerIds.isNotEmpty() ||
        remoteAudioSpeakerIds.isNotEmpty() ||
        (remoteVideoSpeakerIds.isNotEmpty() && connState == WebRtcConnectionState.CONNECTED)
    var isStalledConnection by remember(streamId, connState, hasAnyRemoteMedia) { mutableStateOf(false) }

    // Automatic ICE stall recovery watchdog for viewers (retries cleanly up to 3 times if ICE stalls)
    LaunchedEffect(streamId, isHost, activeSpeakerIds, connState, hasAnyRemoteMedia) {
        val hasRemoteSpeakers = activeSpeakerIds.any { it.isNotBlank() && it != myUid }
        if (!isHost && hasRemoteSpeakers && !hasAnyRemoteMedia && connState != WebRtcConnectionState.CONNECTED) {
            var retries = 0
            while (retries < 3 && !hasExited.get()) {
                delay(9_000L)
                if (hasExited.get()) break
                val currentlyConnected = webRtcManager.connectionState.value == WebRtcConnectionState.CONNECTED ||
                    webRtcManager.renderedVideoSpeakerIds.value.isNotEmpty() ||
                    webRtcManager.remoteAudioSpeakerIds.value.isNotEmpty()
                if (currentlyConnected) break
                isStalledConnection = true
                retries++
                val remoteSpeakers = activeSpeakerIds.filter { it != myUid && it.isNotBlank() }
                remoteSpeakers.forEach { spkId -> webRtcManager.removeSpeakerInboundConnections(spkId) }
                remoteSpeakers.forEach { spkId ->
                    viewModel.ensureLiveSpeakerReceiverSlot(streamId, spkId, forceReset = true)
                }
            }
            isStalledConnection = webRtcManager.connectionState.value != WebRtcConnectionState.CONNECTED &&
                webRtcManager.renderedVideoSpeakerIds.value.isEmpty() &&
                webRtcManager.remoteAudioSpeakerIds.value.isEmpty()
        } else {
            isStalledConnection = false
        }
    }

    // Outbound broadcaster signaling (Host, Co-Hosts & Audio Callers publish WebRTC offers to receivers)
    LaunchedEffect(streamId, isSpeaker, hasRequiredSpeakerPermissions, myUid) {
        if (isSpeaker && hasRequiredSpeakerPermissions) {
            viewModel.observeOutboundLivePeers(streamId, myUid).collect { outboundPeers ->
                val diff = com.example.live.LiveSignalingCoordinator.reconcileOutboundPeers(
                    myUid = myUid,
                    activeOutboundPeerIds = webRtcManager.snapshotOutboundPeerIds(),
                    snapshotPeers = outboundPeers
                )
                diff.departedPeerIds.forEach { departedPeerId ->
                    webRtcManager.removePeer(departedPeerId)
                }
                diff.peersNeedingOffer.forEach { peer ->
                    webRtcManager.createOfferForReceiver(peer.id, peer.sessionNonce)
                }
                diff.peersWithAnswer.forEach { peer ->
                    webRtcManager.applyReceiverAnswer(peer.id, peer.answerSdp, peer.sessionNonce)
                }
                diff.peersWithViewerIce.forEach { peer ->
                    webRtcManager.applyRemoteIceCandidates(peer.id, peer.parsedViewerCandidates(), peer.sessionNonce)
                }
            }
        }
    }

    // Inbound receiver signaling (All viewers & co-hosts receive video/audio from all remote speakers)
    val latestActiveSpeakers by androidx.compose.runtime.rememberUpdatedState(activeSpeakerIds)
    LaunchedEffect(streamId, myUid, stream?.hostId) {
        val defaultHost = stream?.hostId.orEmpty()
        viewModel.observeInboundLivePeers(streamId, myUid).collect { inboundPeers ->
            val diff = com.example.live.LiveSignalingCoordinator.reconcileInboundPeers(
                myUid = myUid,
                defaultHostId = defaultHost,
                currentSpeakers = latestActiveSpeakers,
                activeRemoteVideoSpeakerIds = webRtcManager.remoteVideoSpeakerIds.value,
                snapshotPeers = inboundPeers
            )
            diff.obsoletePeerIds.forEach { obsoleteId ->
                webRtcManager.removePeer(obsoleteId)
                viewModel.removeLivePeerSlot(streamId, obsoleteId)
            }
            diff.peersNeedingAnswer.forEach { peer ->
                webRtcManager.applySpeakerOfferAndCreateAnswer(
                    peerDocId = peer.id,
                    speakerId = peer.broadcasterId,
                    offerSdp = peer.offerSdp,
                    sessionNonce = peer.sessionNonce
                )
            }
            diff.peersWithHostIce.forEach { peer ->
                webRtcManager.applyRemoteIceCandidates(
                    peerDocId = peer.id,
                    candidates = peer.parsedHostCandidates(),
                    sessionNonce = peer.sessionNonce
                )
            }
            diff.staleSpeakersToClean.forEach { departedId ->
                webRtcManager.removeSpeakerInboundConnections(departedId)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .background(
                Brush.verticalGradient(listOf(tokens.primary.copy(alpha = 0.28f), Color.Black))
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        LiveMultiSpeakerGrid(
            stream = activeStream,
            fallbackHostId = activeStream?.hostId.orEmpty(),
            currentUserId = myUid,
            isPrimaryHost = isHost,
            isLocalSpeakerActive = isSpeaker,
            hasLocalPermissions = hasRequiredSpeakerPermissions,
            hasLocalVideo = hasLocalVideo && !isAudioOnlyRole,
            remoteVideoSpeakerIds = remoteVideoSpeakerIds,
            renderedVideoSpeakerIds = renderedVideoSpeakerIds,
            isRemoteConnected = connState == WebRtcConnectionState.CONNECTED,
            isConnectionStalledOrFailed = !isHost && (connState == WebRtcConnectionState.FAILED || isStalledConnection),
            onRetryConnection = reconnectAllInboundSpeakers,
            verifiedUserIds = verifiedUserIds,
            webRtcManager = webRtcManager,
            onRemoveCoHost = { coHostId -> viewModel.removeLiveCoHost(streamId, coHostId) },
            onRequestPermissions = {
                if (isAudioOnlyRole) {
                    speakerPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                } else {
                    speakerPermLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Interactive AR / Mini-Games Layer over LIVE Video
        if (activeGame != InteractiveGameType.NONE) {
            InteractiveGameOverlayCanvas(
                activeGame = activeGame,
                faces = detectedFaces,
                onDismissGame = { activeGame = InteractiveGameType.NONE },
                onChallengePicked = { challenge ->
                    if (isHost) {
                        viewModel.sendLiveComment(streamId, "🎯 $challenge")
                    } else {
                        viewModel.showToast("🎯 $challenge")
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 110.dp, bottom = 240.dp)
            )
        }

        // PK Battle Header, Tapping Dock, Winner Overlay & Opponent Picker
        val currentBattle = activeBattle
        if (currentBattle != null) {
            val pendingPair = battlePendingTaps[currentBattle.id] ?: (0L to 0L)
            val displayScore1 = currentBattle.score1 + pendingPair.first
            val displayScore2 = currentBattle.score2 + pendingPair.second
            val displayTaps1 = currentBattle.taps1 + pendingPair.first
            val displayTaps2 = currentBattle.taps2 + pendingPair.second
            val battleRemSec = currentBattle.effectiveRemainingSec(battleNowMs)
            val isBattleEnded = currentBattle.isEnded(battleNowMs)
            val isHost1User = myUid == currentBattle.host1Id || (isHost && currentBattle.host1Id.isBlank())
            val isHost2User = myUid == currentBattle.host2Id
            val isParticipantLocked = isHost1User || isHost2User
            val effectiveTapSideHost1 = when {
                isHost1User -> true
                isHost2User -> false
                else -> viewerSupportHost1
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 104.dp, start = 12.dp, end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PkBattleScoreBanner(
                    battle = currentBattle,
                    remainingSec = battleRemSec,
                    displayScore1 = displayScore1,
                    displayScore2 = displayScore2,
                    displayTaps1 = displayTaps1,
                    displayTaps2 = displayTaps2,
                    isHost = isHost,
                    onEndEarly = {
                        val earlyWinner = when {
                            displayScore1 > displayScore2 -> currentBattle.host1Id
                            displayScore2 > displayScore1 -> currentBattle.host2Id
                            else -> LiveBattle.DRAW_WINNER_ID
                        }
                        viewModel.settleLiveBattleResult(
                            activeBattleStreamId,
                            currentBattle.copy(
                                score1 = displayScore1,
                                score2 = displayScore2,
                                taps1 = displayTaps1,
                                taps2 = displayTaps2,
                                winnerId = earlyWinner
                            )
                        )
                    }
                )
            }

            if (!isBattleEnded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 148.dp, end = 14.dp),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    PkBattleTapDock(
                        battle = currentBattle,
                        isParticipantLockedSide = isParticipantLocked,
                        supportHost1 = effectiveTapSideHost1,
                        onSelectSupportSide = { viewerSupportHost1 = it },
                        onTap = { tapHost1 ->
                            viewModel.sendBattleTap(activeBattleStreamId, currentBattle.id, tapHost1)
                        }
                    )
                }
            } else {
                PkBattleResultOverlay(
                    battle = currentBattle,
                    displayScore1 = displayScore1,
                    displayScore2 = displayScore2,
                    isHost = isHost,
                    onRematch = {
                        viewModel.startLiveBattle(
                            streamId = activeBattleStreamId,
                            host2Id = currentBattle.host2Id,
                            host2Username = currentBattle.host2Username,
                            host2AvatarUrl = currentBattle.host2AvatarUrl,
                            durationSec = currentBattle.durationSec,
                            host2StreamId = currentBattle.host2StreamId
                        )
                    },
                    onClose = {
                        val finalWinner = when {
                            displayScore1 > displayScore2 -> currentBattle.host1Id
                            displayScore2 > displayScore1 -> currentBattle.host2Id
                            else -> LiveBattle.DRAW_WINNER_ID
                        }
                        viewModel.endLiveBattle(
                            streamId = activeBattleStreamId,
                            battleId = currentBattle.id,
                            winnerId = finalWinner,
                            host2StreamId = currentBattle.host2StreamId
                        )
                    }
                )
            }
        }

        if (incomingBattleInvites.isNotEmpty() && currentBattle == null) {
            val topInvite = incomingBattleInvites.first()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 104.dp, start = 14.dp, end = 14.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                IncomingPkInviteBanner(
                    invite = topInvite,
                    onAccept = {
                        viewModel.respondToLiveBattleInvite(
                            invite = topInvite,
                            accept = true,
                            myCurrentStreamId = streamId
                        )
                    },
                    onDecline = {
                        viewModel.respondToLiveBattleInvite(invite = topInvite, accept = false)
                    }
                )
            }
        }

        if (showBattleStartDialog && activeStream != null) {
            PkBattleSetupSheet(
                currentStream = activeStream,
                currentUserId = myUid,
                activeLiveStreams = activeLiveStreams,
                activeUsers = activeUsers,
                onStartImmediateBattle = { h2Id, h2Name, h2Avatar, durSec ->
                    viewModel.startLiveBattle(
                        streamId = streamId,
                        host2Id = h2Id,
                        host2Username = h2Name,
                        host2AvatarUrl = h2Avatar,
                        durationSec = durSec
                    )
                },
                onSendBattleInvite = { toUid, toName, toAvatar, toStreamId, durSec ->
                    viewModel.sendLiveBattleInvite(
                        battleStreamId = streamId,
                        toUserId = toUid,
                        toUsername = toName,
                        toAvatarUrl = toAvatar,
                        toStreamId = toStreamId,
                        durationSec = durSec
                    )
                },
                onDismiss = { showBattleStartDialog = false }
            )
        }

        // Channel Logo Watermark Overlay when broadcasting from a VYORA TV channel
        if (linkedChannel != null && linkedChannel.logoUrl.startsWith("https://")) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 92.dp, bottom = 270.dp)
            ) {
                ChannelLogoWatermarkOverlay(
                    logoUrl = linkedChannel.logoUrl,
                    logoPosition = linkedChannel.resolvedLogoPosition(),
                    logoSize = linkedChannel.resolvedLogoSize(),
                    channelName = linkedChannel.name
                )
            }
        }

        // Top Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    VyoraAvatar(
                        avatarUrl = stream?.hostAvatarUrl.orEmpty(),
                        name = stream?.hostUsername ?: "Host",
                        size = 42.dp,
                        isLive = true
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = stream?.title ?: "LIVE",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (stream?.hostId != null && stream!!.hostId in verifiedUserIds) {
                                VerifiedBlueBadge(size = 15.dp)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = null, tint = tokens.secondary, modifier = Modifier.size(14.dp))
                            Text(
                                text = vString(R.string.live_viewers, (stream?.viewerCount ?: 1L).toInt()),
                                color = Color.White.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (connState == WebRtcConnectionState.CONNECTED || isHost) EmeraldLive.copy(alpha = 0.25f) else tokens.primary.copy(alpha = 0.35f)
                            ) {
                                Text(
                                    text = if (isHost) vString(R.string.live_host_broadcasting)
                                    else if (connState == WebRtcConnectionState.CONNECTED) vString(R.string.live_connected)
                                    else vString(R.string.live_connecting),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isHost && isRecordingReplay) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFDC2626).copy(alpha = 0.85f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.FiberManualRecord, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
                                Text(vString(R.string.live_rec_badge), style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (isHost) {
                        val reqCount = activeStream?.speakerRequestIds?.count { it !in activeSpeakerIds } ?: 0
                        val badgeFg = if (reqCount > 0) tokens.onTertiary else tokens.onPrimary
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (reqCount > 0) tokens.tertiary else tokens.primary.copy(alpha = 0.88f),
                            modifier = Modifier
                                .clickable { showSpeakersSheet = true }
                                .testTag("live_manage_speakers_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Group, contentDescription = null, tint = badgeFg, modifier = Modifier.size(15.dp))
                                Text(
                                    text = if (reqCount > 0) {
                                        "${vString(R.string.live_manage_speakers_btn, activeSpeakerIds.size)} • +$reqCount"
                                    } else {
                                        vString(R.string.live_manage_speakers_btn, activeSpeakerIds.size)
                                    },
                                    color = badgeFg,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else if (isCoHost) {
                        OutlinedButton(
                            onClick = { viewModel.removeLiveCoHost(streamId, myUid) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("live_leave_stage_btn")
                        ) {
                            Text(vString(R.string.live_leave_stage_btn), color = tokens.secondary, style = MaterialTheme.typography.labelSmall)
                        }
                    } else if (activeStream != null) {
                        val stageHasRoom = activeSpeakerIds.size < LiveStream.MAX_LIVE_SPEAKERS
                        if (hasRequestedJoin) {
                            OutlinedButton(
                                onClick = { viewModel.cancelLiveSpeakerRequest(streamId) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("live_cancel_join_req_btn")
                            ) {
                                Text(vString(R.string.live_request_pending_btn), color = tokens.secondary, style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (stageHasRoom) {
                            Button(
                                onClick = {
                                    if (!hasSpeakerPermissions) {
                                        speakerPermLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                                    }
                                    viewModel.requestJoinLiveAsSpeaker(streamId)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primary,
                                    contentColor = tokens.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("live_request_join_btn")
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = tokens.onPrimary, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(vString(R.string.live_request_join_btn), color = tokens.onPrimary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (!isHost && stream != null && stream!!.hostId !in followingIds) {
                        Button(
                            onClick = {
                                val currentStream = stream ?: return@Button
                                viewModel.followOrUnfollowCreator(
                                    userId = currentStream.hostId,
                                    username = currentStream.hostUsername,
                                    avatarUrl = currentStream.hostAvatarUrl
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.tertiary,
                                contentColor = tokens.onTertiary
                            )
                        ) {
                            Text(vString(R.string.follow), color = tokens.onTertiary)
                        }
                    }
                    IconButton(
                        onClick = handleExit,
                        modifier = Modifier.testTag("live_close_exit_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = vString(R.string.end_live_btn), tint = Color.White)
                    }
                }
            }

            // Host quick Voice Call-In + TikTok PK Battle Start Button (accessible for Host / Co-host)
            val canInitiateBattle = isHost || isSpeaker || (activeStream != null && (activeStream.hostId == myUid || myUid in activeStream.coHostIds))
            if (canInitiateBattle && activeStream != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isHost || (activeStream.hostId == myUid)) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (activeStream.hostAskingAudioInput) EmeraldLive else Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier
                                .clickable {
                                    viewModel.setLiveAudioCallInSettings(
                                        streamId = streamId,
                                        allowAudioCallIns = true,
                                        hostAskingAudioInput = !activeStream.hostAskingAudioInput
                                    )
                                }
                                .testTag("live_host_toggle_audio_ask_btn")
                        ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = null,
                                tint = if (activeStream.hostAskingAudioInput) Color.Black else EmeraldLive,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (activeStream.hostAskingAudioInput) {
                                    vString(R.string.live_audio_callin_stop_ask_btn)
                                } else {
                                    vString(R.string.live_audio_callin_ask_btn)
                                },
                                color = if (activeStream.hostAskingAudioInput) Color.Black else Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    }

                    if (activeBattle == null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFE11D48),
                            modifier = Modifier
                                .clickable { showBattleStartDialog = true }
                                .testTag("start_pk_battle_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(text = "⚔️", fontSize = 13.sp)
                                Text(
                                    text = vString(R.string.pk_battle_btn),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            } else if (!isHost && activeStream != null) {
                val stageHasRoom = activeSpeakerIds.size < LiveStream.MAX_LIVE_SPEAKERS
                if (activeStream.hostAskingAudioInput && !isCoHost && !hasRequestedJoin && stageHasRoom) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmeraldLive.copy(alpha = 0.94f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_host_asking_audio_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Text(
                                text = vString(R.string.live_audio_callin_host_prompt_banner),
                                color = Color.Black,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (hasAudioOnlyPermission) {
                                        viewModel.requestJoinLiveAsAudioCaller(streamId)
                                    } else {
                                        audioCallInPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = EmeraldLive),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("live_prompt_audio_callin_btn")
                            ) {
                                Text(vString(R.string.live_audio_callin_request_btn), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (activeStream.allowAudioCallIns && !isCoHost && !hasRequestedJoin && stageHasRoom) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (hasAudioOnlyPermission) {
                                    viewModel.requestJoinLiveAsAudioCaller(streamId)
                                } else {
                                    audioCallInPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("live_request_audio_callin_btn")
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(vString(R.string.live_audio_callin_request_btn), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                if (hasSpeakerPermissions) {
                                    viewModel.requestJoinLiveAsSpeaker(streamId)
                                } else {
                                    speakerPermLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("live_request_video_callin_btn")
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(vString(R.string.live_request_join_btn), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                } else if (isAudioOnlyRole) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldLive.copy(alpha = 0.2f),
                        modifier = Modifier.border(1.dp, EmeraldLive, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(16.dp))
                            Text(
                                text = vString(R.string.live_audio_callin_active_status),
                                color = EmeraldLive,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            TextButton(
                                onClick = { viewModel.removeLiveCoHost(streamId, myUid) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("live_end_audio_callin_btn")
                            ) {
                                Text(vString(R.string.live_audio_callin_leave_btn), color = tokens.tertiary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Live gifts counter badge
            val giftsTotal = stream?.giftsPointsTotal ?: 0L
            val giftsCnt = stream?.giftsCount ?: 0L
            if (giftsCnt > 0L || isHost) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = if (giftsCnt > 0L) {
                            "🎁 ${vString(R.string.live_gifts_total_pts, giftsCnt.toInt(), giftsTotal.toInt())}"
                        } else {
                            "🎁 ${vString(R.string.live_host_self_gift_hint)}"
                        },
                        color = Color(0xFFFACC15),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Celebratory animated incoming gift banner
            AnimatedVisibility(
                visible = bannerGift != null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut()
            ) {
                bannerGift?.let { g ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = tokens.primary.copy(alpha = 0.92f),
                        modifier = Modifier
                            .border(1.5.dp, Color(0xFFFACC15), RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = g.giftEmoji, fontSize = 26.sp)
                            Text(
                                text = vString(
                                    R.string.live_gift_received_banner,
                                    g.senderUsername,
                                    g.giftName,
                                    g.giftEmoji,
                                    g.pointsCost.toInt()
                                ),
                                color = tokens.onPrimary,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        // Bottom Live Join Request Popup, Comments, Host Filters + Controls
        val pendingRequests = remember(activeStream?.speakerRequestIds, activeSpeakerIds) {
            activeStream?.speakerRequestIds?.filter { it !in activeSpeakerIds }.orEmpty()
        }
        val canApproveMoreSpeakers = (activeStream?.coHostIds?.size ?: 0) < LiveStream.MAX_CO_HOSTS

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = isHost && pendingRequests.isNotEmpty(),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                val firstReqUid = pendingRequests.firstOrNull()
                if (firstReqUid != null) {
                    val reqUser = activeUsers.firstOrNull { it.resolvedUserId() == firstReqUid }
                    val reqName = activeStream?.speakerRequestNames?.get(firstReqUid)
                        ?.ifBlank { reqUser?.username }
                        ?.ifBlank { "user_${firstReqUid.take(5)}" }
                        ?: reqUser?.username?.ifBlank { "Guest" }
                        ?: "Guest"
                    val reqAvatar = reqUser?.avatarUrl.orEmpty()
                    val extraCount = (pendingRequests.size - 1).coerceAtLeast(0)
                    val wantsAudio = activeStream?.isAudioRequest(firstReqUid) == true

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = tokens.overlayBarBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, if (wantsAudio) EmeraldLive else tokens.secondary.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                            .testTag("live_join_request_popup")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VyoraAvatar(
                                avatarUrl = reqAvatar,
                                name = reqName,
                                size = 40.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (wantsAudio) {
                                        vString(R.string.live_audio_callin_badge)
                                    } else {
                                        vString(R.string.live_join_request_popup_title)
                                    },
                                    color = if (wantsAudio) EmeraldLive else tokens.secondary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (extraCount > 0) "@$reqName (+$extraCount)" else "@$reqName",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (extraCount > 0) {
                                TextButton(
                                    onClick = { showSpeakersSheet = true },
                                    modifier = Modifier.testTag("live_join_request_view_all_btn")
                                ) {
                                    Text(
                                        text = "+$extraCount",
                                        color = tokens.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.declineLiveSpeakerRequest(streamId, firstReqUid) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("live_join_popup_decline_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = vString(R.string.dismiss),
                                    tint = tokens.tertiary
                                )
                            }
                            Button(
                                enabled = canApproveMoreSpeakers,
                                onClick = {
                                    viewModel.approveLiveCoHost(streamId, firstReqUid, reqName, asAudioOnly = wantsAudio)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldLive,
                                    contentColor = Color.Black
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("live_join_popup_accept_btn")
                            ) {
                                Icon(
                                    imageVector = if (wantsAudio) Icons.Filled.Mic else Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (wantsAudio) {
                                        vString(R.string.live_audio_callin_approve_btn)
                                    } else {
                                        vString(R.string.live_approve_speaker_btn)
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(comments, key = { it.id }) { comment ->
                    val canKick = isHost &&
                        comment.userId.isNotBlank() &&
                        comment.userId != viewModel.currentUserId &&
                        comment.userId !in (stream?.kickedUserIds ?: emptyList())
                    Surface(
                        color = Color.Black.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            if (comment.userId in verifiedUserIds) {
                                VerifiedBlueBadge(size = 14.dp)
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "@${comment.username}: ${comment.text}",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (canKick) {
                                Spacer(modifier = Modifier.width(6.dp))
                                IconButton(
                                    onClick = { kickCandidateComment = comment },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("live_kick_viewer_${comment.userId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PersonRemove,
                                        contentDescription = vString(R.string.live_kick_viewer_cd),
                                        tint = tokens.tertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showGameBar) {
                InteractiveGameSelectorBar(
                    selectedGame = activeGame,
                    onSelectGame = { picked ->
                        activeGame = picked
                        if (picked == InteractiveGameType.NONE) {
                            showGameBar = false
                        }
                    }
                )
            }

            AnimatedVisibility(visible = isSpeaker && showFilters) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FaceFilterBar(
                        selectedPreset = activeFilter,
                        onSelectPreset = { webRtcManager.setFilterPreset(it) },
                        beautyIntensity = beautyIntensity,
                        onBeautyIntensityChange = { webRtcManager.setBeautyIntensity(it) },
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    placeholder = { Text(vString(R.string.comment_hint), color = Color.White.copy(alpha = 0.6f)) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        if (commentText.isNotBlank()) {
                            viewModel.sendLiveComment(streamId, commentText)
                            commentText = ""
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(tokens.primary)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = vString(R.string.send), tint = tokens.onPrimary)
                }
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = {
                        showGameBar = !showGameBar
                        if (showGameBar) showFilters = false
                    },
                    modifier = Modifier.testTag("live_toggle_games_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SportsEsports,
                        contentDescription = vString(R.string.games_bar_title),
                        tint = if (activeGame != InteractiveGameType.NONE || showGameBar) tokens.secondary else Color.White
                    )
                }
                if (isSpeaker) {
                    if (!isAudioOnlyRole) {
                        IconButton(
                            onClick = {
                                showFilters = !showFilters
                                if (showFilters) showGameBar = false
                            },
                            modifier = Modifier.testTag("live_toggle_filters_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FaceRetouchingNatural,
                                contentDescription = vString(R.string.filters_title),
                                tint = if (activeFilter != FaceFilterPreset.NONE || showFilters) tokens.secondary else Color.White
                            )
                        }
                    }
                    IconButton(onClick = {
                        isMicMuted = !isMicMuted
                        webRtcManager.setMicMuted(isMicMuted)
                    }) {
                        Icon(
                            imageVector = if (isMicMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = "Mute",
                            tint = Color.White
                        )
                    }
                    if (!isAudioOnlyRole) {
                        IconButton(onClick = {
                            webRtcManager.switchCamera()
                        }) {
                            Icon(Icons.Filled.Cameraswitch, contentDescription = "Switch Camera", tint = Color.White)
                        }
                    }
                }
                if (!isHost) {
                    IconButton(
                        onClick = { showGiftSheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF59E0B))
                            .testTag("open_live_gift_sheet_btn")
                    ) {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.GIFT,
                            contentDescription = vString(R.string.live_send_gift),
                            size = 24.dp,
                            isSelected = true,
                            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) Color.Black else null
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = { viewModel.sendLiveLike(streamId) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(tokens.tertiary)
                    ) {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.LIKE,
                            contentDescription = "Like",
                            size = 24.dp,
                            isSelected = true,
                            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.onTertiary else null
                        )
                    }
                }
            }

            if (linkedChannel != null && effectiveChannelNews.isNotEmpty()) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    ChannelNewsTickerBar(
                        items = effectiveChannelNews,
                        speed = linkedChannel.resolvedTickerSpeed(),
                        tickerEnabled = linkedChannel.newsTickerEnabled && adminSettings.globalNewsTickerEnabled,
                        blockedByAdmin = linkedChannel.tickerBlockedByAdmin
                    )
                }
            }
            if (linkedChannel != null && eligibleLiveBanners.isNotEmpty()) {
                val activeBanner = eligibleLiveBanners[liveBannerIndex % eligibleLiveBanners.size]
                UnifiedBottomBannerAdBar(
                    banner = activeBanner,
                    compact = true,
                    onChannelImpression = { ad ->
                        viewModel.recordChannelAdMetric(
                            channelId = linkedChannel.id,
                            adId = ad.id,
                            isClick = false,
                            cycleKey = liveBannerCycle
                        )
                    },
                    onChannelClick = { ad ->
                        viewModel.recordChannelAdMetric(
                            channelId = linkedChannel.id,
                            adId = ad.id,
                            isClick = true
                        )
                    },
                    onPlatformImpression = { adId -> viewModel.recordAdImpression(adId) },
                    onPlatformClick = { ad -> viewModel.recordAdClick(ad.id) }
                )
            }
        }
    }

    if (showSpeakersSheet && isHost && activeStream != null) {
        LiveSpeakersManagementSheet(
            stream = activeStream,
            verifiedUserIds = verifiedUserIds,
            onApproveSpeaker = { uid, username, asAudioOnly ->
                viewModel.approveLiveCoHost(streamId, uid, username, asAudioOnly = asAudioOnly)
            },
            onDeclineSpeaker = { uid ->
                viewModel.declineLiveSpeakerRequest(streamId, uid)
            },
            onRemoveCoHost = { uid ->
                viewModel.removeLiveCoHost(streamId, uid)
            },
            onToggleAudioCallIns = { allow, asking ->
                viewModel.setLiveAudioCallInSettings(streamId, allow, asking)
            },
            onDismiss = { showSpeakersSheet = false }
        )
    }

    kickCandidateComment?.let { target ->
        AlertDialog(
            onDismissRequest = { kickCandidateComment = null },
            title = { Text(vString(R.string.live_kick_confirm_title)) },
            text = { Text(vString(R.string.live_kick_confirm_body, target.username)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.kickLiveViewer(streamId, target.userId, target.username)
                        kickCandidateComment = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.tertiary,
                        contentColor = tokens.onTertiary
                    ),
                    modifier = Modifier.testTag("live_kick_confirm_btn")
                ) {
                    Text(vString(R.string.live_kick_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { kickCandidateComment = null }) {
                    Text(vString(R.string.dismiss))
                }
            }
        )
    }

    if (showGiftSheet && !isHost) {
        val activeStream = stream
        if (activeStream != null) {
            val safeWalletPoints = (wallet?.points ?: 0L).coerceAtLeast(0L)
            val currentLiveBattle = activeBattle?.takeIf { !it.isEnded(battleNowMs) }
            val defaultGiftToHost1 = when {
                currentLiveBattle == null -> true
                myUid == currentLiveBattle.host2Id -> false
                activeStream.id == currentLiveBattle.host2StreamId -> false
                else -> viewerSupportHost1
            }
            LiveGiftBottomSheet(
                walletPoints = safeWalletPoints,
                items = giftCatalog,
                hostSharePercent = adminSettings.hostGiftSharePercent.coerceIn(0L, 100L),
                pointValueUsd = adminSettings.pointValueUsd,
                sendingGiftId = sendingGiftId,
                activeBattle = currentLiveBattle,
                initialBattleTargetHost1 = defaultGiftToHost1,
                onOpenTopUp = {
                    showGiftSheet = false
                    exitLiveRoom(onNavigateToWalletTopUp)
                },
                onSendGift = { giftItem, targetHost1 ->
                    val currentBalance = (wallet?.points ?: 0L).coerceAtLeast(0L)
                    if (currentBalance < giftItem.pointsCost) {
                        val isAr = context.resources.configuration.locales[0]?.language == "ar"
                        viewModel.showToast(
                            context.getString(
                                R.string.live_gift_redirect_topup,
                                giftItem.localizedName(isAr),
                                giftItem.pointsCost.toInt()
                            )
                        )
                        showGiftSheet = false
                        exitLiveRoom(onNavigateToWalletTopUp)
                        return@LiveGiftBottomSheet
                    }
                    sendingGiftId = giftItem.id
                    scope.launch {
                        val result = viewModel.sendLiveGift(
                            stream = activeStream,
                            gift = giftItem,
                            activeBattleStreamId = if (currentLiveBattle != null) activeBattleStreamId else "",
                            activeBattleId = currentLiveBattle?.id.orEmpty(),
                            battleTargetIsHost1 = targetHost1
                        )
                        sendingGiftId = null
                        result.onSuccess {
                            showGiftSheet = false
                        }.onFailure { err ->
                            val msg = err.localizedMessage.orEmpty()
                            if (msg.startsWith("INSUFFICIENT_BALANCE")) {
                                val isAr = context.resources.configuration.locales[0]?.language == "ar"
                                viewModel.showToast(
                                    context.getString(
                                        R.string.live_gift_redirect_topup,
                                        giftItem.localizedName(isAr),
                                        giftItem.pointsCost.toInt()
                                    )
                                )
                                showGiftSheet = false
                                exitLiveRoom(onNavigateToWalletTopUp)
                            }
                        }
                    }
                },
                onDismiss = { if (sendingGiftId == null) showGiftSheet = false }
            )
        }
    }

    if (showHostEndChoiceDialog && isHost) {
        AlertDialog(
            onDismissRequest = { showHostEndChoiceDialog = false },
            title = {
                Text(
                    text = vString(R.string.live_end_recording_choice_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = vString(R.string.live_end_recording_choice_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            showHostEndChoiceDialog = false
                            finalizeAndExitLiveRoom(true, onExit)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldLive,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("live_end_save_recording_btn")
                    ) {
                        Text(
                            text = vString(R.string.live_end_save_7days_btn),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showHostEndChoiceDialog = false
                            finalizeAndExitLiveRoom(false, onExit)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("live_end_discard_recording_btn")
                    ) {
                        Text(
                            text = vString(R.string.live_end_discard_btn),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        onClick = { showHostEndChoiceDialog = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("live_end_cancel_btn")
                    ) {
                        Text(vString(R.string.live_end_continue_btn))
                    }
                }
            },
            dismissButton = {},
            modifier = Modifier
                .navigationBarsPadding()
                .testTag("live_end_recording_choice_dialog")
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveGiftBottomSheet(
    walletPoints: Long,
    items: List<LiveGiftItem>,
    hostSharePercent: Long,
    pointValueUsd: Double,
    sendingGiftId: String?,
    activeBattle: LiveBattle? = null,
    initialBattleTargetHost1: Boolean = true,
    onOpenTopUp: () -> Unit,
    onSendGift: (LiveGiftItem, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val appSharePercent = (100L - hostSharePercent).coerceIn(0L, 100L)
    val catalogItems = items.ifEmpty { LiveGiftCatalog.items }
    var targetHost1 by remember(activeBattle?.id, initialBattleTargetHost1) {
        mutableStateOf(initialBattleTargetHost1)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.live_gift_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.primary.copy(alpha = 0.2f),
                    modifier = Modifier.clickable(enabled = sendingGiftId == null) { onOpenTopUp() }
                ) {
                    Text(
                        text = vString(R.string.live_gift_balance, walletPoints.coerceAtLeast(0L).toInt()),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.secondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (activeBattle != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = vString(R.string.pk_battle_gift_target_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFD700),
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (targetHost1) Color(0xFF2563EB) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { targetHost1 = true }
                                .testTag("live_gift_target_host1_btn")
                        ) {
                            Text(
                                text = "@${activeBattle.host1Username.ifBlank { "Host 1" }}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (!targetHost1) Color(0xFFE11D48) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { targetHost1 = false }
                                .testTag("live_gift_target_host2_btn")
                        ) {
                            Text(
                                text = "@${activeBattle.host2Username.ifBlank { "Challenger" }}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.live_gift_split_info, hostSharePercent.toInt(), appSharePercent.toInt()),
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldLive,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = onOpenTopUp,
                    enabled = sendingGiftId == null,
                    modifier = Modifier.testTag("live_gift_topup_btn")
                ) {
                    Text(vString(R.string.live_gift_topup_cta), color = tokens.secondary, fontWeight = FontWeight.Bold)
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
            ) {
                items(catalogItems, key = { it.id }) { item ->
                    val canAfford = walletPoints >= item.pointsCost
                    val isSendingThis = sendingGiftId == item.id
                    val accent = Color(item.accentHex)
                    val usdCost = (item.pointsCost * pointValueUsd).coerceAtLeast(0.0)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (canAfford) 0.9f else 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .border(1.2.dp, accent.copy(alpha = if (canAfford) 0.8f else 0.25f), RoundedCornerShape(16.dp))
                            .clickable(enabled = sendingGiftId == null) { onSendGift(item, targetHost1) }
                            .testTag("live_gift_item_${item.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isSendingThis) {
                                CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp, color = accent)
                            } else {
                                Text(text = item.emoji, fontSize = 26.sp)
                            }
                            Text(
                                text = item.localizedName(isArabic),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = accent.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = "${item.pointsCost} pts",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (canAfford) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = String.format(java.util.Locale.US, "$%.2f", usdCost),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
