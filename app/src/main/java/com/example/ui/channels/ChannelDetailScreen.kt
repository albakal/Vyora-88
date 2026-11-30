package com.example.ui.channels

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelAdPlacement
import com.example.data.model.ChannelBroadcastMode
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelProgram
import com.example.data.model.ChannelRevenueCalculator
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.QuranRadioDefaults
import com.example.data.model.VyoraChannel
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.live.LiveGiftBottomSheet
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraLiveBadge
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelDetailScreen(
    channelId: String,
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onEnterLiveStream: (streamId: String, isHost: Boolean) -> Unit,
    onNavigateToWalletTopUp: () -> Unit,
    onOpenOwnerDashboard: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()

    val channelFlow = remember(channelId) { viewModel.observeChannel(channelId) }
    val remoteChannel by channelFlow.collectAsStateWithLifecycle(initialValue = null)
    val allChannels by viewModel.channels.collectAsStateWithLifecycle()
    val liveStreams by viewModel.activeLiveStreams.collectAsStateWithLifecycle()
    val giftCatalog by viewModel.giftCatalog.collectAsStateWithLifecycle()
    val wallet by viewModel.wallet.collectAsStateWithLifecycle()
    val settings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val isChannelBusy by viewModel.isChannelBusy.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val serverOffsetMs by viewModel.serverClockOffsetMs.collectAsStateWithLifecycle()

    val protectedCfg by remember(channelId) { viewModel.observeChannelProtectedConfig(channelId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val movies by remember(channelId) { viewModel.observeChannelMovies(channelId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val ads by remember(channelId) { viewModel.observeChannelAds(channelId, includeInactive = false) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val channelNews by remember(channelId) { viewModel.observeChannelNews(channelId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val globalNews by viewModel.globalTvNews.collectAsStateWithLifecycle()
    val mySub by remember(channelId) { viewModel.observeMyChannelSubscription(channelId) }
        .collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(Unit) { viewModel.refreshServerClock() }
    var nowMs by remember(serverOffsetMs) { mutableLongStateOf(System.currentTimeMillis() + serverOffsetMs) }
    LaunchedEffect(serverOffsetMs) {
        while (true) {
            nowMs = System.currentTimeMillis() + serverOffsetMs
            delay(1000L)
        }
    }

    val channel: VyoraChannel? = remember(remoteChannel, allChannels, channelId, settings, liveStreams) {
        val base = remoteChannel ?: allChannels.firstOrNull { it.id == channelId }
            ?: if (channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
                QuranRadioDefaults.buildChannel(settings, null)
            } else null
        base?.let { ch ->
            val matchedLive = liveStreams.firstOrNull { it.id == ch.activeLiveStreamId && it.isActive }
            if (!ch.isQuranRadio && matchedLive != null) {
                ch.copy(
                    isLive = true,
                    viewerCount = maxOf(ch.viewerCount, matchedLive.viewerCount)
                )
            } else if (!ch.isQuranRadio && ch.hasActiveExternalStream()) {
                ch.copy(isLive = true)
            } else ch
        }
    }

    val isOwner = channel != null && !channel.isQuranRadio && channel.ownerUserId == viewModel.currentUserId
    val isSuspended = channel != null && !channel.isQuranRadio && channel.isSuspendedByAdmin
    val hasAccess = channel != null && (
        channel.isQuranRadio ||
            isOwner ||
            isAdmin ||
            !channel.isEncrypted ||
            (mySub?.isCurrentlyActive(nowMs) == true)
        )
    val isLiveOverride = channel != null && !channel.isQuranRadio &&
        channel.resolvedBroadcastMode() == ChannelBroadcastMode.LIVE_OVERRIDE
    val (activeMovie, activeMovieSync) = remember(movies, channel?.broadcastMode, nowMs / 1000L) {
        ChannelRevenueCalculator.resolveActiveMovie(movies, channel?.broadcastMode ?: "auto_cinema", nowMs)
    }
    val resolvedExternalUrl = remember(channel?.streamUrl, protectedCfg?.streamUrl) {
        protectedCfg?.streamUrl?.takeIf { it.startsWith("https://") } ?: channel?.streamUrl.orEmpty()
    }
    val hasAuthorizedExternalStream = channel != null &&
        !channel.isQuranRadio &&
        !isLiveOverride &&
        resolvedExternalUrl.startsWith("https://") &&
        (channel.externalStreamEnabled || channel.isEncrypted)

    val shouldPlaySyncedMovie = channel != null &&
        !channel.isQuranRadio &&
        !isSuspended &&
        hasAccess &&
        activeMovie != null &&
        activeMovieSync != null
    val shouldPlayExtController = channel != null &&
        !channel.isQuranRadio &&
        !isSuspended &&
        hasAccess &&
        (shouldPlaySyncedMovie || hasAuthorizedExternalStream)
    val effectivePlaybackUrl = when {
        shouldPlaySyncedMovie -> activeMovie!!.mediaUrl
        hasAuthorizedExternalStream -> resolvedExternalUrl
        else -> ""
    }

    // Track viewer presence on creator channels when viewing the channel page
    DisposableEffect(channelId) {
        if (channelId.isNotBlank() && channelId != QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            viewModel.updateChannelViewerPresence(channelId, +1L)
        }
        onDispose {
            if (channelId.isNotBlank() && channelId != QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
                viewModel.updateChannelViewerPresence(channelId, -1L)
            }
        }
    }

    // Standalone Media3 ExoPlayer controller with auto-reconnect for Holy Quran Radio
    val radioController = remember(context) { QuranRadioPlayerController(context) }
    val radioState by radioController.state.collectAsStateWithLifecycle()

    // Dedicated Media3 HLS/DASH/MP4 live internet stream & synced cinema player
    val extStreamController = remember(context) { ChannelInternetStreamController(context) }
    val extStreamState by extStreamController.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(channel?.isQuranRadio, channel?.streamUrl, channel?.isActive) {
        val ch = channel
        if (ch != null && ch.isQuranRadio && ch.isActive && ch.streamUrl.startsWith("https://")) {
            radioController.startOrResume(ch.streamUrl)
        }
    }
    LaunchedEffect(channel?.id, effectivePlaybackUrl, shouldPlayExtController, shouldPlaySyncedMovie, activeMovie?.id) {
        if (shouldPlayExtController && effectivePlaybackUrl.startsWith("https://")) {
            extStreamController.startSyncedMedia(
                mediaUrl = effectivePlaybackUrl,
                startPositionMs = if (shouldPlaySyncedMovie) activeMovieSync?.positionMs ?: 0L else 0L,
                isMovieSyncMode = shouldPlaySyncedMovie
            )
        } else {
            extStreamController.pause()
        }
    }
    LaunchedEffect(shouldPlaySyncedMovie, activeMovie?.id, nowMs / 8_000L) {
        if (shouldPlaySyncedMovie && activeMovieSync != null) {
            extStreamController.syncDriftIfNeeded(activeMovieSync.positionMs)
        }
    }
    DisposableEffect(lifecycleOwner, channel?.id, effectivePlaybackUrl, shouldPlayExtController, shouldPlaySyncedMovie) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> extStreamController.pause()
                Lifecycle.Event.ON_START -> {
                    if (shouldPlayExtController && effectivePlaybackUrl.startsWith("https://")) {
                        extStreamController.startSyncedMedia(
                            mediaUrl = effectivePlaybackUrl,
                            startPositionMs = if (shouldPlaySyncedMovie) activeMovieSync?.positionMs ?: 0L else 0L,
                            isMovieSyncMode = shouldPlaySyncedMovie
                        )
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            radioController.release()
            extStreamController.release()
        }
    }

    val eligibleNews = remember(globalNews, channelNews, nowMs / 10_000L) {
        (channelNews + globalNews)
            .filter { it.isEligibleAt(nowMs) }
            .sortedByDescending { it.priority }
    }

    val eligibleBanners = remember(ads, nowMs / 10_000L) {
        ads.filter { it.isEligibleAt(nowMs) && it.resolvedPlacement() == ChannelAdPlacement.BANNER }
    }
    var bannerIndex by remember { mutableIntStateOf(0) }
    var bannerCycle by remember { mutableIntStateOf(0) }
    LaunchedEffect(eligibleBanners) {
        if (eligibleBanners.isEmpty()) return@LaunchedEffect
        while (true) {
            val currentAd = eligibleBanners[bannerIndex % eligibleBanners.size]
            delay(currentAd.displayDurationSec.coerceIn(3L, 60L) * 1000L)
            bannerIndex = (bannerIndex + 1) % eligibleBanners.size
            bannerCycle += 1
        }
    }

    val interstitialShownCounts = remember(channelId) { mutableStateMapOf<String, Int>() }
    val interstitialLastShownMs = remember(channelId) { mutableStateMapOf<String, Long>() }
    var activeInterstitialAd by remember { mutableStateOf<ChannelAd?>(null) }
    var activeInterstitialCycle by remember { mutableIntStateOf(0) }
    LaunchedEffect(ads, hasAccess, isSuspended, channel?.isQuranRadio, channel?.canRunAds) {
        if (channel == null || channel.isQuranRadio || !hasAccess || isSuspended || !channel.canRunAds) return@LaunchedEffect
        while (true) {
            delay(4000L)
            if (activeInterstitialAd == null) {
                val nowCheck = System.currentTimeMillis() + serverOffsetMs
                val candidate = ads.firstOrNull { ad ->
                    ad.resolvedPlacement() == ChannelAdPlacement.INTERSTITIAL &&
                        ad.isEligibleAt(nowCheck) &&
                        (interstitialShownCounts[ad.id] ?: 0) < ad.maxRepeats.toInt() &&
                        (nowCheck - (interstitialLastShownMs[ad.id] ?: 0L)) >= ad.repeatIntervalSec * 1000L
                }
                if (candidate != null) {
                    val nextCount = (interstitialShownCounts[candidate.id] ?: 0) + 1
                    interstitialShownCounts[candidate.id] = nextCount
                    interstitialLastShownMs[candidate.id] = nowCheck
                    activeInterstitialCycle = nextCount
                    activeInterstitialAd = candidate
                }
            }
        }
    }

    var showScheduleDialog by remember { mutableStateOf(false) }
    var showGiftSheet by remember { mutableStateOf(false) }
    var sendingGiftId by remember { mutableStateOf<String?>(null) }
    var isStartingLive by remember { mutableStateOf(false) }

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        hasPermissions = res[Manifest.permission.CAMERA] == true && res[Manifest.permission.RECORD_AUDIO] == true
        val ch = channel
        if (hasPermissions && ch != null && isOwner) {
            scope.launch {
                isStartingLive = true
                val started = viewModel.startLiveBroadcastForChannel(ch)
                isStartingLive = false
                if (started != null) {
                    onEnterLiveStream(started.id, true)
                }
            }
        } else if (!hasPermissions) {
            viewModel.showToast(context.getString(R.string.permission_camera_audio))
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = channel?.name ?: vString(R.string.vyora_channels_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("channel_detail_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = vString(R.string.back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (channel == null) {
            VyoraEmptyState(
                iconKind = VyoraThemeIconKind.LIVE,
                title = vString(R.string.channels_waiting_title),
                subtitle = vString(R.string.channels_waiting_subtitle),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (channel.isQuranRadio) {
                    item {
                        QuranRadioPlayerCard(
                            channel = channel,
                            radioState = radioState,
                            onPlay = { radioController.startOrResume(channel.streamUrl) },
                            onPause = { radioController.pause() },
                            onReconnect = { radioController.reconnectNow() }
                        )
                    }
                } else {
                    // Header card with owner info, category, live status & real-time viewer count
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    VyoraAvatar(
                                        avatarUrl = channel.avatarUrl,
                                        name = channel.name,
                                        size = 64.dp,
                                        isLive = channel.isLive
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = channel.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = tokens.primary.copy(alpha = 0.18f)
                                            ) {
                                                Text(
                                                    text = channel.resolvedCategory().label(isArabic),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.secondary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (channel.ownerUsername.isNotBlank()) {
                                                Text(
                                                    text = "@${channel.ownerUsername}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (channel.ownerUserId in verifiedUserIds) {
                                                    VerifiedBlueBadge(size = 15.dp)
                                                }
                                            }
                                        }
                                    }
                                }

                                if (channel.description.isNotBlank()) {
                                    Text(
                                        text = channel.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Always show live viewer count to viewers & channel owner when broadcasting
                                    if (channel.isLive) {
                                        VyoraLiveBadge(label = vString(R.string.channels_live_badge))
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = tokens.primary.copy(alpha = 0.14f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Visibility,
                                                contentDescription = null,
                                                tint = tokens.secondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = vString(
                                                    R.string.channels_viewers_count,
                                                    channel.effectiveViewerCount(liveStreams).toInt()
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.secondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                        if (!isQuranBadgePlaceholder(channel)) {
                                            if (channel.isEncrypted) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = AmberGold.copy(alpha = 0.16f)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Filled.Lock, contentDescription = null, tint = AmberGold, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = if (mySub?.isCurrentlyActive(nowMs) == true) {
                                                                vString(R.string.vyora_tv_subscribed_badge)
                                                            } else {
                                                                vString(R.string.vyora_tv_encrypted_badge)
                                                            },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = AmberGold,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (channel.giftsCount > 0L) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = AmberGold.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "🎁 ${vString(R.string.channels_gifts_stats, channel.giftsCount.toInt(), channel.giftsPointsTotal.toInt())}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = AmberGold,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                    // Admin Suspension Notice
                    if (isSuspended) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = CrimsonError.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, CrimsonError),
                                modifier = Modifier.fillMaxWidth().testTag("vyora_tv_suspended_notice")
                            ) {
                                Text(
                                    text = channel.suspensionReason.ifBlank { vString(R.string.vyora_tv_suspended_notice) },
                                    color = CrimsonError,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    // Pinned Channel Notification Alert
                    if (channel.pinnedNotificationText.isNotBlank()) {
                        item {
                            ChannelPinnedAlertCard(channel = channel)
                        }
                    }

                    // Instant Live Override Banner
                    if (isLiveOverride) {
                        item {
                            ChannelLiveOverrideBanner(
                                isLiveOverride = true,
                                isLiveStreamConnected = channel.isLive && channel.activeLiveStreamId.isNotBlank()
                            )
                        }
                    }

                    // Encrypted Channel Subscription Paywall OR Authorized Video Player + Logo + Ticker
                    if (!isSuspended && !hasAccess) {
                        item {
                            ChannelEncryptionPaywallCard(
                                channel = channel,
                                walletPoints = (wallet?.points ?: 0L).coerceAtLeast(0L),
                                pointValueUsd = settings.pointValueUsd,
                                isBusy = isChannelBusy,
                                onSubscribe = {
                                    viewModel.subscribeToChannel(
                                        channel = channel,
                                        onInsufficientBalance = { _ -> onNavigateToWalletTopUp() }
                                    )
                                },
                                onTopUp = onNavigateToWalletTopUp
                            )
                        }
                    } else if (shouldPlayExtController) {
                        item {
                            ChannelInternetStreamPlayerCard(
                                channel = channel,
                                streamState = extStreamState,
                                controller = extStreamController,
                                onPlay = {
                                    extStreamController.startSyncedMedia(
                                        mediaUrl = effectivePlaybackUrl,
                                        startPositionMs = if (shouldPlaySyncedMovie) activeMovieSync?.positionMs ?: 0L else 0L,
                                        isMovieSyncMode = shouldPlaySyncedMovie
                                    )
                                },
                                onPause = { extStreamController.pause() },
                                onReconnect = { extStreamController.reconnectNow() },
                                onToggleMute = { extStreamController.toggleMute() },
                                playerTitleOverride = activeMovie?.title,
                                playerSubtitleOverride = activeMovie?.description?.takeIf { it.isNotBlank() }
                                    ?: activeMovie?.resolvedSourceType()?.label(isArabic),
                                badgeLabelOverride = if (shouldPlaySyncedMovie) {
                                    vString(R.string.vyora_tv_cinema_now_playing, activeMovie!!.title).take(24)
                                } else null,
                                isAudioOnlyOverride = if (shouldPlaySyncedMovie) false else null,
                                overlayContent = {
                                    ChannelLogoWatermarkOverlay(
                                        logoUrl = channel.logoUrl,
                                        logoPosition = channel.resolvedLogoPosition(),
                                        logoSize = channel.resolvedLogoSize(),
                                        channelName = channel.name
                                    )
                                },
                                bottomOverlayContent = {
                                    ChannelNewsTickerBar(
                                        items = eligibleNews,
                                        speed = channel.resolvedTickerSpeed(),
                                        tickerEnabled = channel.newsTickerEnabled && settings.globalNewsTickerEnabled,
                                        blockedByAdmin = channel.tickerBlockedByAdmin
                                    )
                                }
                            )
                        }
                    }

                    // Per-Channel Isolated Fixed Banner Ad
                    if (hasAccess && !isSuspended && channel.canRunAds && eligibleBanners.isNotEmpty()) {
                        val bannerAd = eligibleBanners[bannerIndex % eligibleBanners.size]
                        item {
                            ChannelFixedBannerAdBar(
                                ad = bannerAd,
                                onImpression = {
                                    viewModel.recordChannelAdMetric(
                                        channelId = channel.id,
                                        adId = bannerAd.id,
                                        isClick = false,
                                        cycleKey = bannerCycle
                                    )
                                },
                                onClick = {
                                    viewModel.recordChannelAdMetric(
                                        channelId = channel.id,
                                        adId = bannerAd.id,
                                        isClick = true
                                    )
                                }
                            )
                        }
                    }

                    // Broadcast state card: Live Watch button OR Friendly Waiting message + Working Hours
                    val hasInAppLive = channel.isLive && channel.activeLiveStreamId.isNotBlank()
                    val showWaitingNotice = !hasInAppLive && !shouldPlayExtController && !isLiveOverride
                    val showBroadcastCard = hasAccess && !isSuspended && (
                        hasInAppLive || showWaitingNotice ||
                            channel.operatingHours.isNotBlank() ||
                            channel.upcomingStartAtLabel.isNotBlank() ||
                            channel.upcomingBroadcastNote.isNotBlank()
                        )

                    if (showBroadcastCard) {
                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (hasInAppLive) {
                                        EmeraldLive.copy(alpha = 0.12f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    }
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (hasInAppLive) EmeraldLive.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (hasInAppLive) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.LiveTv,
                                                contentDescription = null,
                                                tint = EmeraldLive
                                            )
                                            Text(
                                                text = vString(R.string.channels_live_badge),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldLive
                                            )
                                        }
                                        Button(
                                            onClick = { onEnterLiveStream(channel.activeLiveStreamId, isOwner) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = EmeraldLive,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("channel_watch_live_btn")
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = vString(R.string.channels_watch_live_btn),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else if (showWaitingNotice) {
                                        Text(
                                            text = vString(R.string.channels_waiting_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = vString(R.string.channels_waiting_subtitle),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (channel.operatingHours.isNotBlank()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.Schedule,
                                                contentDescription = null,
                                                tint = tokens.secondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${vString(R.string.channels_working_hours_label)}: ${channel.operatingHours}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    if (channel.upcomingStartAtLabel.isNotBlank() || channel.upcomingBroadcastNote.isNotBlank()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.EventAvailable,
                                                contentDescription = null,
                                                tint = AmberGold,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = buildString {
                                                    append(vString(R.string.channels_upcoming_broadcast_label))
                                                    append(": ")
                                                    if (channel.upcomingStartAtLabel.isNotBlank()) {
                                                        append(channel.upcomingStartAtLabel)
                                                    }
                                                    if (channel.upcomingBroadcastNote.isNotBlank()) {
                                                        if (channel.upcomingStartAtLabel.isNotBlank()) append(" — ")
                                                        append(channel.upcomingBroadcastNote)
                                                    }
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = AmberGold,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Owner controls OR Viewer Send Gift button
                    item {
                        if (isOwner) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        enabled = !isStartingLive,
                                        onClick = {
                                            if (channel.isLive && channel.activeLiveStreamId.isNotBlank()) {
                                                onEnterLiveStream(channel.activeLiveStreamId, true)
                                            } else if (hasPermissions) {
                                                scope.launch {
                                                    isStartingLive = true
                                                    val started = viewModel.triggerChannelLiveOverride(channel, startInAppBroadcast = true)
                                                    isStartingLive = false
                                                    if (started != null) {
                                                        onEnterLiveStream(started.id, true)
                                                    }
                                                }
                                            } else {
                                                permLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.CAMERA,
                                                        Manifest.permission.RECORD_AUDIO
                                                    )
                                                )
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.tertiary,
                                            contentColor = tokens.onTertiary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                            .testTag("channel_owner_go_live_btn")
                                    ) {
                                        if (isStartingLive) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.dp,
                                                color = tokens.onTertiary
                                            )
                                        } else {
                                            Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (channel.isLive) vString(R.string.channels_watch_live_btn)
                                                else vString(R.string.channels_start_live_btn),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = { onOpenOwnerDashboard(channel.id) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.primary,
                                            contentColor = tokens.onPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                            .testTag("channel_owner_open_dashboard_btn")
                                    ) {
                                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = vString(R.string.vyora_tv_open_owner_panel),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { showScheduleDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("channel_owner_manage_schedule_btn")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(vString(R.string.channels_manage_schedule_btn))
                                }
                            }
                        } else if (channel.ownerUserId.isNotBlank() && !isSuspended) {
                            Button(
                                onClick = { showGiftSheet = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberGold,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("channel_send_gift_btn")
                            ) {
                                Icon(Icons.Filled.CardGiftcard, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = vString(R.string.channels_send_gift_btn),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Scheduled Cinema & Short Videos Queue
                    if (hasAccess && !isSuspended && movies.isNotEmpty()) {
                        item {
                            Text(
                                text = vString(R.string.vyora_tv_tab_cinema),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(movies.take(10), key = { "ch_mov_${it.id}" }) { mov ->
                            val timeStr = remember(mov.scheduledStartAtMs) {
                                SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(mov.scheduledStartAtMs))
                            }
                            val isPlayingNow = activeMovie?.id == mov.id
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isPlayingNow) EmeraldLive.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.Movie, contentDescription = null, tint = if (isPlayingNow) EmeraldLive else tokens.secondary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(mov.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "$timeStr • ${mov.durationSec / 60} د • ${mov.resolvedSourceType().label(isArabic)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isPlayingNow) {
                                        VyoraLiveBadge(label = vString(R.string.channels_live_badge))
                                    } else {
                                        Text(
                                            text = mov.resolvedStatus().label(isArabic),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (mov.resolvedStatus() == ChannelMovieStatus.STOPPED_FOR_LIVE) CrimsonError else tokens.secondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Channel Programs Schedule
                    item {
                        Text(
                            text = vString(R.string.channels_programs_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (channel.programs.isEmpty()) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = vString(R.string.channels_no_programs),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(channel.programs, key = { it.id.ifBlank { it.title } }) { prog ->
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = prog.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val timeInfo = listOf(prog.scheduleDays, prog.formattedTimeRange())
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                    if (timeInfo.isNotBlank()) {
                                        Text(
                                            text = timeInfo,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = tokens.secondary
                                        )
                                    }
                                    if (prog.description.isNotBlank()) {
                                        Text(
                                            text = prog.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScheduleDialog && channel != null && isOwner) {
        ChannelScheduleEditorDialog(
            channel = channel,
            isBusy = isChannelBusy,
            isArabic = isArabic,
            onDismiss = { if (!isChannelBusy) showScheduleDialog = false },
            onSave = { name, desc, cat, hours, note, startLabel, programs, extEnabled, extType, extLabel, streamUrl ->
                viewModel.saveChannelSchedule(
                    channelId = channel.id,
                    name = name,
                    description = desc,
                    category = cat,
                    operatingHours = hours,
                    upcomingBroadcastNote = note,
                    upcomingStartAtLabel = startLabel,
                    programs = programs,
                    externalStreamEnabled = extEnabled,
                    externalStreamType = extType,
                    externalStreamLabel = extLabel,
                    streamUrl = streamUrl,
                    onDone = { showScheduleDialog = false }
                )
            }
        )
    }

    if (showGiftSheet && channel != null && !channel.isQuranRadio && !isOwner) {
        val safeWalletPoints = (wallet?.points ?: 0L).coerceAtLeast(0L)
        LiveGiftBottomSheet(
            walletPoints = safeWalletPoints,
            items = giftCatalog,
            hostSharePercent = settings.hostGiftSharePercent.coerceIn(0L, 100L),
            pointValueUsd = settings.pointValueUsd,
            sendingGiftId = sendingGiftId,
            onOpenTopUp = {
                showGiftSheet = false
                onNavigateToWalletTopUp()
            },
            onSendGift = { giftItem ->
                val currentBalance = (wallet?.points ?: 0L).coerceAtLeast(0L)
                if (currentBalance < giftItem.pointsCost) {
                    viewModel.showToast(
                        context.getString(
                            R.string.live_gift_redirect_topup,
                            giftItem.localizedName(isArabic),
                            giftItem.pointsCost.toInt()
                        )
                    )
                    showGiftSheet = false
                    onNavigateToWalletTopUp()
                    return@LiveGiftBottomSheet
                }
                sendingGiftId = giftItem.id
                scope.launch {
                    val result = viewModel.sendChannelGift(channel, giftItem)
                    sendingGiftId = null
                    result.onSuccess {
                        showGiftSheet = false
                    }.onFailure { err ->
                        val msg = err.localizedMessage.orEmpty()
                        if (msg.startsWith("INSUFFICIENT_BALANCE")) {
                            showGiftSheet = false
                            onNavigateToWalletTopUp()
                        }
                    }
                }
            },
            onDismiss = { if (sendingGiftId == null) showGiftSheet = false }
        )
    }

    val interstitial = activeInterstitialAd
    if (interstitial != null && channel != null && !channel.isQuranRadio) {
        ChannelInterstitialAdDialog(
            ad = interstitial,
            onImpression = {
                viewModel.recordChannelAdMetric(
                    channelId = channel.id,
                    adId = interstitial.id,
                    isClick = false,
                    cycleKey = activeInterstitialCycle
                )
            },
            onClick = {
                viewModel.recordChannelAdMetric(
                    channelId = channel.id,
                    adId = interstitial.id,
                    isClick = true
                )
            },
            onDismiss = { activeInterstitialAd = null }
        )
    }
}

private fun isQuranBadgePlaceholder(channel: VyoraChannel): Boolean = channel.isQuranRadio

@Composable
private fun QuranRadioPlayerCard(
    channel: VyoraChannel,
    radioState: QuranRadioUiState,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onReconnect: () -> Unit
) {
    val isPlaying = radioState.status == QuranRadioPlaybackStatus.PLAYING
    val isBusy = radioState.status == QuranRadioPlaybackStatus.BUFFERING ||
        radioState.status == QuranRadioPlaybackStatus.RECONNECTING

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = EmeraldLive.copy(alpha = 0.14f)),
        border = BorderStroke(1.2.dp, EmeraldLive.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quran_radio_player_card")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = EmeraldLive.copy(alpha = 0.22f),
                modifier = Modifier.size(80.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Radio,
                        contentDescription = channel.name,
                        tint = EmeraldLive,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            Surface(shape = RoundedCornerShape(10.dp), color = EmeraldLive) {
                Text(
                    text = vString(R.string.channels_free_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            Text(
                text = channel.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = when (radioState.status) {
                    QuranRadioPlaybackStatus.PLAYING -> vString(R.string.channels_quran_listening_now)
                    QuranRadioPlaybackStatus.BUFFERING -> vString(R.string.channels_quran_buffering)
                    QuranRadioPlaybackStatus.RECONNECTING -> vString(R.string.channels_quran_reconnecting, radioState.reconnectAttempt)
                    QuranRadioPlaybackStatus.PAUSED -> vString(R.string.channels_quran_paused)
                    QuranRadioPlaybackStatus.ERROR -> vString(R.string.channels_quran_error)
                    QuranRadioPlaybackStatus.IDLE -> vString(R.string.channels_quran_buffering)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (radioState.status == QuranRadioPlaybackStatus.ERROR) CrimsonError else EmeraldLive,
                fontWeight = FontWeight.SemiBold
            )

            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = EmeraldLive
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { if (isPlaying) onPause() else onPlay() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldLive,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("quran_radio_play_pause_btn")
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
                    onClick = onReconnect,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("quran_radio_reconnect_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(vString(R.string.channels_quran_reconnect_btn))
                }
            }

            Text(
                text = vString(R.string.channels_quran_free_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ChannelScheduleEditorDialog(
    channel: VyoraChannel,
    isBusy: Boolean,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        description: String,
        category: String,
        operatingHours: String,
        upcomingNote: String,
        upcomingStartAt: String,
        programs: List<ChannelProgram>,
        externalStreamEnabled: Boolean,
        externalStreamType: String,
        externalStreamLabel: String,
        streamUrl: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(channel.name) }
    var description by remember { mutableStateOf(channel.description) }
    var selectedCategory by remember { mutableStateOf(channel.category) }
    var operatingHours by remember { mutableStateOf(channel.operatingHours) }
    var upcomingNote by remember { mutableStateOf(channel.upcomingBroadcastNote) }
    var upcomingStartAt by remember { mutableStateOf(channel.upcomingStartAtLabel) }
    var extEnabled by remember { mutableStateOf(channel.externalStreamEnabled) }
    var extType by remember {
        mutableStateOf(
            channel.resolvedExternalStreamType().let {
                if (it == ExternalStreamContentType.NONE) ExternalStreamContentType.FOREIGN_MOVIES.key else it.key
            }
        )
    }
    var extLabel by remember { mutableStateOf(channel.externalStreamLabel) }
    var streamUrl by remember { mutableStateOf(channel.streamUrl) }
    val trimmedUrl = streamUrl.trim()
    val urlInvalid = extEnabled && !trimmedUrl.startsWith("https://")

    val programs = remember {
        mutableStateListOf<ChannelProgram>().apply { addAll(channel.programs) }
    }

    var newTitle by remember { mutableStateOf("") }
    var newDays by remember { mutableStateOf("") }
    var newStart by remember { mutableStateOf("") }
    var newEnd by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(vString(R.string.channels_manage_channel_btn)) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(450.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(vString(R.string.channels_buy_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(vString(R.string.channels_buy_desc_label)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ChannelCategory.selectableForCreators(), key = { it.key }) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat.key,
                                onClick = { selectedCategory = cat.key },
                                label = { Text(cat.label(isArabic)) }
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = operatingHours,
                        onValueChange = { operatingHours = it },
                        label = { Text(vString(R.string.channels_working_hours_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = upcomingStartAt,
                        onValueChange = { upcomingStartAt = it },
                        label = { Text(vString(R.string.channels_upcoming_broadcast_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = upcomingNote,
                        onValueChange = { upcomingNote = it },
                        label = { Text(vString(R.string.channels_program_desc_label)) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // External Internet Live Stream Configuration (Movies / Sports / Live TV / Audio)
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = vString(R.string.channels_ext_stream_section),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = vString(R.string.channels_ext_stream_toggle),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = extEnabled,
                            onCheckedChange = { extEnabled = it },
                            modifier = Modifier.testTag("channel_ext_stream_switch")
                        )
                    }
                    if (extEnabled) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = vString(R.string.channels_ext_stream_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = vString(R.string.channels_ext_stream_type_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ExternalStreamContentType.selectableForLinking(), key = { it.key }) { type ->
                                FilterChip(
                                    selected = extType == type.key,
                                    onClick = { extType = type.key },
                                    label = { Text(type.label(isArabic)) },
                                    modifier = Modifier.testTag("channel_ext_stream_type_${type.key}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = extLabel,
                            onValueChange = { extLabel = it },
                            label = { Text(vString(R.string.channels_ext_stream_name_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = streamUrl,
                            onValueChange = { streamUrl = it },
                            label = { Text(vString(R.string.channels_ext_stream_url_label)) },
                            placeholder = { Text("https://example.com/live/stream.m3u8") },
                            singleLine = true,
                            isError = urlInvalid,
                            supportingText = {
                                if (urlInvalid) {
                                    Text(
                                        text = vString(R.string.channels_ext_stream_invalid_url),
                                        color = CrimsonError
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("channel_ext_stream_url_input")
                        )
                    }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = vString(R.string.channels_programs_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                items(programs, key = { it.id.ifBlank { it.title } }) { prog ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prog.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                val sub = listOf(prog.scheduleDays, prog.formattedTimeRange()).filter { it.isNotBlank() }.joinToString(" • ")
                                if (sub.isNotBlank()) {
                                    Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { programs.remove(prog) }) {
                                Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete), tint = CrimsonError)
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = vString(R.string.channels_program_add_btn),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text(vString(R.string.channels_program_title_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newDays,
                        onValueChange = { newDays = it },
                        label = { Text(vString(R.string.channels_program_days_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newStart,
                            onValueChange = { newStart = it },
                            label = { Text(vString(R.string.channels_program_start_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = newEnd,
                            onValueChange = { newEnd = it },
                            label = { Text(vString(R.string.channels_program_end_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text(vString(R.string.channels_program_desc_label)) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        enabled = newTitle.isNotBlank(),
                        onClick = {
                            programs.add(
                                ChannelProgram(
                                    id = UUID.randomUUID().toString().replace("-", "").take(12),
                                    title = newTitle.trim(),
                                    scheduleDays = newDays.trim(),
                                    startTime = newStart.trim(),
                                    endTime = newEnd.trim(),
                                    description = newDesc.trim()
                                )
                            )
                            newTitle = ""
                            newDays = ""
                            newStart = ""
                            newEnd = ""
                            newDesc = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(vString(R.string.channels_program_add_btn))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && name.isNotBlank() && !urlInvalid,
                onClick = {
                    onSave(
                        name,
                        description,
                        selectedCategory,
                        operatingHours,
                        upcomingNote,
                        upcomingStartAt,
                        programs.toList(),
                        extEnabled,
                        if (extEnabled) extType else ExternalStreamContentType.NONE.key,
                        if (extEnabled) extLabel.trim() else "",
                        if (extEnabled) trimmedUrl else ""
                    )
                },
                modifier = Modifier.testTag("channel_save_schedule_confirm_btn")
            ) {
                Text(vString(R.string.channels_save_schedule_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.dismiss))
            }
        }
    )
}
