package com.example.ui.channels

import android.Manifest
import android.content.Intent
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
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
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
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelAdPlacement
import com.example.data.model.ChannelAdResolver
import com.example.data.model.ChannelAirSlotKind
import com.example.data.model.ChannelBroadcastMode
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelProgram
import com.example.data.model.ChannelRevenueCalculator
import com.example.data.model.ChannelTimelineResolver
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.QuranRadioDefaults
import com.example.data.model.ResolvedBottomBannerAd
import com.example.data.model.VyoraChannel
import com.example.data.model.VyoraNewsDefaults
import com.example.data.remote.FreeCinemaCatalogService
import com.example.data.remote.LicensedMovieItem
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.KeepScreenOnEffect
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
import kotlinx.coroutines.flow.flowOf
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
    val observedChannelStreamId = (remoteChannel ?: allChannels.firstOrNull { it.id == channelId })
        ?.activeLiveStreamId.orEmpty()
    val activeChannelStream by remember(observedChannelStreamId) {
        if (observedChannelStreamId.isNotBlank()) viewModel.observeLiveStream(observedChannelStreamId)
        else flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)
    val giftCatalog by viewModel.giftCatalog.collectAsStateWithLifecycle()
    val wallet by viewModel.wallet.collectAsStateWithLifecycle()
    val settings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val isChannelBusy by viewModel.isChannelBusy.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val serverOffsetMs by viewModel.serverClockOffsetMs.collectAsStateWithLifecycle()
    val activePlatformAds by viewModel.activeAds.collectAsStateWithLifecycle()

    val protectedCfg by remember(channelId) { viewModel.observeChannelProtectedConfig(channelId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val movies by remember(channelId) { viewModel.observeChannelMovies(channelId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val ads by remember(channelId) { viewModel.observeChannelAds(channelId, includeInactive = false) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val channelNews by remember(channelId) { viewModel.observeChannelNews(channelId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val globalNews by viewModel.globalTvNews.collectAsStateWithLifecycle()
    val freeCatalog by viewModel.freeCinemaCatalog.collectAsStateWithLifecycle()
    val isSearchingCinema by viewModel.isSearchingCinema.collectAsStateWithLifecycle()
    val mySub by remember(channelId) { viewModel.observeMyChannelSubscription(channelId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val producers by remember(channelId) { viewModel.observeChannelProducers(channelId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedOnDemandMovie by remember(channelId) { mutableStateOf<LicensedMovieItem?>(null) }
    var librarySearchQuery by remember(channelId) { mutableStateOf("") }
    var libraryKindFilter by remember(channelId) { mutableStateOf("all") }

    LaunchedEffect(Unit) { viewModel.refreshServerClock() }
    var nowMs by remember(serverOffsetMs) { mutableLongStateOf(System.currentTimeMillis() + serverOffsetMs) }
    LaunchedEffect(serverOffsetMs) {
        while (true) {
            nowMs = System.currentTimeMillis() + serverOffsetMs
            delay(1000L)
        }
    }

    val channel: VyoraChannel? = remember(remoteChannel, allChannels, channelId, settings, activeChannelStream) {
        val base = remoteChannel ?: allChannels.firstOrNull { it.id == channelId }
            ?: when (channelId) {
                QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID -> QuranRadioDefaults.buildChannel(settings, null)
                VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID -> VyoraNewsDefaults.buildChannel(null)
                else -> null
            }
        base?.let { ch ->
            val matchedLive = activeChannelStream?.takeIf { it.id == ch.activeLiveStreamId && it.isActive }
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
    val myProducer = remember(producers, viewModel.currentUserId, isOwner, channel) {
        if (channel == null || channel.isQuranRadio || isOwner) null
        else producers.firstOrNull { it.userId == viewModel.currentUserId && it.hasAnyPermission() }
    }
    val canOpenDashboard = isOwner || isAdmin || myProducer != null
    val canStartChannelLive = isOwner || (myProducer?.canStartLive == true)
    val canManageContentLibrary = isOwner || isAdmin || (myProducer?.canAddPrograms == true) || (myProducer?.canEditSchedule == true)
    val isSuspended = channel != null && !channel.isQuranRadio && channel.isSuspendedByAdmin
    val hasAccess = channel != null && (
        channel.isQuranRadio ||
            isOwner ||
            myProducer != null ||
            isAdmin ||
            !channel.isEncrypted ||
            (mySub?.isCurrentlyActive(nowMs) == true)
        )
    val isLiveOverride = channel != null && !channel.isQuranRadio &&
        channel.resolvedBroadcastMode() == ChannelBroadcastMode.LIVE_OVERRIDE
    val timelineResolution = remember(channel, movies, nowMs / 1000L, isArabic) {
        channel?.let { ch ->
            ChannelTimelineResolver.resolveChannelAirState(
                channel = ch,
                movies = movies,
                nowMs = nowMs,
                isArabic = isArabic
            )
        }
    }
    val activeMovie = timelineResolution?.activeItem
    val activeMovieSync = timelineResolution?.activeSync
    val nextScheduledMovie = timelineResolution?.nextScheduledItem
    val conflictsMap = remember(movies) {
        ChannelRevenueCalculator.findConflictingItemsMap(movies)
    }
    val resolvedExternalUrl = remember(channel?.streamUrl, protectedCfg?.streamUrl) {
        protectedCfg?.streamUrl?.takeIf { it.startsWith("https://") } ?: channel?.streamUrl.orEmpty()
    }
    val hasAuthorizedExternalStream = channel != null &&
        !channel.isQuranRadio &&
        !isLiveOverride &&
        resolvedExternalUrl.startsWith("https://") &&
        (channel.externalStreamEnabled || channel.isEncrypted)

    val hasInAppLiveNow = channel != null &&
        !channel.isQuranRadio &&
        !isSuspended &&
        hasAccess &&
        channel.isLive &&
        channel.activeLiveStreamId.isNotBlank()

    val isOnDemandActive = channel != null &&
        !channel.isQuranRadio &&
        !isSuspended &&
        hasAccess &&
        canManageContentLibrary &&
        !hasInAppLiveNow &&
        selectedOnDemandMovie != null

    val activeSourceType = activeMovie?.resolvedSourceType()
    val hasPlayableActiveMedia = activeMovie != null && activeMovie.mediaUrl.startsWith("https://")
    val isScheduledProgramAirCard = channel != null &&
        !channel.isQuranRadio &&
        !isSuspended &&
        hasAccess &&
        !hasInAppLiveNow &&
        !isOnDemandActive &&
        !isLiveOverride &&
        timelineResolution?.kind == ChannelAirSlotKind.SCHEDULED_PROGRAM &&
        activeMovie != null &&
        !hasPlayableActiveMedia
    val shouldPlaySyncedMovie = channel != null &&
        !channel.isQuranRadio &&
        !isSuspended &&
        hasAccess &&
        !hasInAppLiveNow &&
        !isOnDemandActive &&
        !isLiveOverride &&
        timelineResolution?.kind == ChannelAirSlotKind.SYNCED_MEDIA &&
        hasPlayableActiveMedia &&
        activeMovieSync != null
    val isBumperAirCard = channel != null &&
        !channel.isQuranRadio &&
        !isSuspended &&
        hasAccess &&
        !hasInAppLiveNow &&
        !isOnDemandActive &&
        !isLiveOverride &&
        !shouldPlaySyncedMovie &&
        !isScheduledProgramAirCard &&
        !hasAuthorizedExternalStream &&
        timelineResolution?.kind == ChannelAirSlotKind.BUMPER_INTERMISSION
    val syncVodMode = shouldPlaySyncedMovie && activeSourceType != ChannelMovieSourceType.LIVE_STREAM_LINK
    val shouldPlayExtController = channel != null &&
        !channel.isQuranRadio &&
        !isSuspended &&
        hasAccess &&
        !hasInAppLiveNow &&
        (isOnDemandActive || shouldPlaySyncedMovie || (!isBumperAirCard && !isScheduledProgramAirCard && hasAuthorizedExternalStream))
    val showTestBroadcastStandby = channel != null &&
        !channel.isQuranRadio &&
        !isSuspended &&
        hasAccess &&
        !hasInAppLiveNow &&
        !isOnDemandActive &&
        !shouldPlayExtController &&
        !isScheduledProgramAirCard &&
        !isBumperAirCard &&
        !isLiveOverride

    val effectivePlaybackUrl = when {
        hasInAppLiveNow -> ""
        isOnDemandActive -> selectedOnDemandMovie!!.mediaUrl
        shouldPlaySyncedMovie -> activeMovie!!.mediaUrl
        shouldPlayExtController && hasAuthorizedExternalStream -> resolvedExternalUrl
        else -> ""
    }
    val effectiveBackupUrl = if (shouldPlaySyncedMovie) activeMovie!!.backupMediaUrl else ""
    val effectiveTitleHint = when {
        isOnDemandActive -> selectedOnDemandMovie!!.title
        shouldPlaySyncedMovie -> activeMovie!!.title
        else -> channel?.externalStreamLabel.orEmpty()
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
    val liveTargetPositionProvider: (() -> Long)? = remember(syncVodMode, channel, movies, serverOffsetMs, isArabic) {
        if (!syncVodMode || channel == null) {
            null
        } else {
            {
                val freshNowMs = System.currentTimeMillis() + serverOffsetMs
                val freshResolution = ChannelTimelineResolver.resolveChannelAirState(
                    channel = channel,
                    movies = movies,
                    nowMs = freshNowMs,
                    isArabic = isArabic
                )
                freshResolution.activeSync?.positionMs ?: 0L
            }
        }
    }

    LaunchedEffect(
        channel?.id,
        effectivePlaybackUrl,
        effectiveBackupUrl,
        effectiveTitleHint,
        shouldPlayExtController,
        hasInAppLiveNow,
        isBumperAirCard,
        syncVodMode,
        activeMovie?.id,
        selectedOnDemandMovie?.id
    ) {
        if (!hasInAppLiveNow && shouldPlayExtController && effectivePlaybackUrl.startsWith("https://")) {
            extStreamController.startSyncedMedia(
                mediaUrl = effectivePlaybackUrl,
                startPositionMs = if (syncVodMode) liveTargetPositionProvider?.invoke() ?: activeMovieSync?.positionMs ?: 0L else 0L,
                isMovieSyncMode = syncVodMode,
                backupMediaUrl = effectiveBackupUrl,
                titleHint = effectiveTitleHint,
                targetPositionProvider = liveTargetPositionProvider
            )
        } else {
            extStreamController.stopPlaybackCleanly()
        }
    }
    LaunchedEffect(syncVodMode, activeMovie?.id, channel?.id) {
        val chId = channel?.id.orEmpty()
        val mov = activeMovie
        if (syncVodMode && mov != null && chId.isNotBlank()) {
            extStreamController.onSyncedMovieEnded = {
                viewModel.reportChannelMoviePlaybackCompleted(chId, mov.id)
            }
            extStreamController.onSyncedMovieError = { err ->
                viewModel.reportChannelMoviePlaybackFailed(chId, mov.id, err)
            }
        } else {
            extStreamController.onSyncedMovieEnded = null
            extStreamController.onSyncedMovieError = null
        }
    }
    LaunchedEffect(syncVodMode, activeMovie?.id, nowMs / 8_000L) {
        if (syncVodMode && activeMovieSync != null) {
            extStreamController.syncDriftIfNeeded(activeMovieSync.positionMs)
        }
    }
    DisposableEffect(
        lifecycleOwner,
        channel?.id,
        effectivePlaybackUrl,
        effectiveBackupUrl,
        effectiveTitleHint,
        shouldPlayExtController,
        syncVodMode
    ) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> extStreamController.pause()
                Lifecycle.Event.ON_START -> {
                    if (shouldPlayExtController && effectivePlaybackUrl.startsWith("https://")) {
                        extStreamController.startSyncedMedia(
                            mediaUrl = effectivePlaybackUrl,
                            startPositionMs = if (syncVodMode) liveTargetPositionProvider?.invoke() ?: activeMovieSync?.positionMs ?: 0L else 0L,
                            isMovieSyncMode = syncVodMode,
                            backupMediaUrl = effectiveBackupUrl,
                            titleHint = effectiveTitleHint,
                            targetPositionProvider = liveTargetPositionProvider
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
    val effectiveTickerNews = remember(channel, eligibleNews, selectedOnDemandMovie?.title, activeMovie?.title) {
        val ch = channel ?: return@remember eligibleNews
        buildEffectiveChannelNewsItems(
            channel = ch,
            rawEligibleNews = eligibleNews,
            nowPlayingTitle = selectedOnDemandMovie?.title ?: activeMovie?.title
        )
    }

    val eligibleBanners = remember(
        channel?.id,
        channel?.isQuranRadio,
        channel?.canRunAds,
        ads,
        activePlatformAds,
        settings.adsEnabled,
        isSuspended,
        nowMs / 10_000L
    ) {
        val ch = channel ?: return@remember emptyList()
        if (ch.isQuranRadio || isSuspended) return@remember emptyList()
        ChannelAdResolver.buildEligibleBottomBannerRotation(
            channelId = ch.id,
            channelAds = ads,
            platformAds = activePlatformAds,
            allowChannelAds = ch.canRunAds,
            allowPlatformAds = settings.adsEnabled,
            nowMs = nowMs
        )
    }
    var bannerIndex by remember(channelId) { mutableIntStateOf(0) }
    var bannerCycle by remember(channelId) { mutableIntStateOf(0) }
    LaunchedEffect(eligibleBanners) {
        if (eligibleBanners.isEmpty()) return@LaunchedEffect
        while (true) {
            val currentAd = eligibleBanners[bannerIndex % eligibleBanners.size]
            delay(currentAd.rotationDurationSec * 1000L)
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
        if (hasPermissions && ch != null && canStartChannelLive) {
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
    BackHandler(enabled = selectedOnDemandMovie != null) {
        selectedOnDemandMovie = null
    }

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
                },
                actions = {
                    val activeCh = channel
                    if (activeCh != null) {
                        IconButton(
                            onClick = {
                                val msg = viewModel.buildShareChannelMessage(activeCh, isArabic)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, null))
                            },
                            modifier = Modifier.testTag("channel_detail_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = vString(R.string.channel_smart_link_share_cd),
                                tint = tokens.secondary
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (channel != null && eligibleBanners.isNotEmpty()) {
                val bannerItem = eligibleBanners[bannerIndex % eligibleBanners.size]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("channel_detail_pinned_bottom_ad_bar")
                ) {
                    UnifiedBottomBannerAdBar(
                        banner = bannerItem,
                        onChannelImpression = { ad ->
                            viewModel.recordChannelAdMetric(
                                channelId = channel.id,
                                adId = ad.id,
                                isClick = false,
                                cycleKey = bannerCycle
                            )
                        },
                        onChannelClick = { ad ->
                            viewModel.recordChannelAdMetric(
                                channelId = channel.id,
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

        val unifiedViewerSchedule = remember(movies, channel.programs) {
            val activeMovies = movies
                .filter { it.resolvedStatus() != ChannelMovieStatus.CANCELLED }
                .sortedWith(
                    compareBy<ChannelMovie> { if (it.sortOrder > 0L) it.sortOrder else Long.MAX_VALUE }
                        .thenBy { it.scheduledStartAtMs }
                        .thenBy { it.id }
                )
            val seenIds = activeMovies.map { it.id }.toSet()
            val seenTitles = activeMovies.map { it.title.trim().lowercase() }.toSet()
            val legacyOnly = channel.programs
                .filter { p ->
                    p.isAutoEnabled &&
                        p.title.isNotBlank() &&
                        p.id !in seenIds &&
                        p.title.trim().lowercase() !in seenTitles
                }
                .sortedBy { it.sortOrder }
                .mapIndexed { idx, p ->
                    ChannelMovie(
                        id = p.id.ifBlank { "prog_$idx" },
                        title = p.title,
                        description = p.description,
                        posterUrl = p.posterUrl,
                        sourceType = ChannelMovieSourceType.PROGRAM.key,
                        durationSec = p.effectiveDurationMinutes() * 60L,
                        scheduledStartAtMs = p.startAtMs,
                        scheduledEndAtMs = p.endAtMs
                    )
                }
            activeMovies + legacyOnly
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
                                                    channel.effectiveViewerCount(listOfNotNull(activeChannelStream)).toInt()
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

                    // Instant Live Override Banner (only while waiting for WebRTC live handshake)
                    if (isLiveOverride && !hasInAppLiveNow) {
                        item {
                            ChannelLiveOverrideBanner(
                                isLiveOverride = true,
                                isLiveStreamConnected = false
                            )
                        }
                    }

                    // Encrypted Channel Subscription Paywall OR Embedded Live / Media Player / Bumper + Logo + Ticker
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
                    } else if (hasInAppLiveNow) {
                        item {
                            ChannelEmbeddedLivePlayerCard(
                                channel = channel,
                                streamId = channel.activeLiveStreamId,
                                viewModel = viewModel,
                                verifiedUserIds = verifiedUserIds,
                                isOwnerOrAdmin = canManageContentLibrary,
                                onEndBroadcast = { viewModel.endChannelLiveBroadcast(channel) },
                                onOpenGiftSheet = { showGiftSheet = true },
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
                                        items = effectiveTickerNews,
                                        speed = channel.resolvedTickerSpeed(),
                                        tickerEnabled = channel.newsTickerEnabled && settings.globalNewsTickerEnabled,
                                        blockedByAdmin = channel.tickerBlockedByAdmin
                                    )
                                },
                                fullscreenBottomBanner = {
                                    if (eligibleBanners.isNotEmpty()) {
                                        val fsBanner = eligibleBanners[bannerIndex % eligibleBanners.size]
                                        UnifiedBottomBannerAdBar(
                                            banner = fsBanner,
                                            compact = true,
                                            onChannelImpression = { ad ->
                                                viewModel.recordChannelAdMetric(
                                                    channelId = channel.id,
                                                    adId = ad.id,
                                                    isClick = false,
                                                    cycleKey = bannerCycle
                                                )
                                            },
                                            onChannelClick = { ad ->
                                                viewModel.recordChannelAdMetric(
                                                    channelId = channel.id,
                                                    adId = ad.id,
                                                    isClick = true
                                                )
                                            },
                                            onPlatformImpression = { adId -> viewModel.recordAdImpression(adId) },
                                            onPlatformClick = { ad -> viewModel.recordAdClick(ad.id) },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                },
                                onOpenInteractiveRoom = onEnterLiveStream
                            )
                        }
                    } else if (shouldPlayExtController) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChannelInternetStreamPlayerCard(
                                    channel = channel,
                                    streamState = extStreamState,
                                    controller = extStreamController,
                                    onPlay = {
                                        extStreamController.startSyncedMedia(
                                            mediaUrl = effectivePlaybackUrl,
                                            startPositionMs = if (syncVodMode) liveTargetPositionProvider?.invoke() ?: activeMovieSync?.positionMs ?: 0L else 0L,
                                            isMovieSyncMode = syncVodMode,
                                            backupMediaUrl = effectiveBackupUrl,
                                            titleHint = effectiveTitleHint,
                                            targetPositionProvider = liveTargetPositionProvider
                                        )
                                    },
                                    onPause = { extStreamController.pause() },
                                    onReconnect = { extStreamController.reconnectNow() },
                                    onToggleMute = { extStreamController.toggleMute() },
                                    playerTitleOverride = selectedOnDemandMovie?.title ?: activeMovie?.title,
                                    playerSubtitleOverride = selectedOnDemandMovie?.description?.takeIf { it.isNotBlank() }
                                        ?: activeMovie?.description?.takeIf { it.isNotBlank() }
                                        ?: activeMovie?.resolvedSourceType()?.label(isArabic),
                                    badgeLabelOverride = when {
                                        isOnDemandActive -> vString(R.string.vyora_tv_ondemand_badge)
                                        shouldPlaySyncedMovie -> vString(R.string.vyora_tv_cinema_now_playing, activeMovie!!.title).take(26)
                                        else -> null
                                    },
                                    isAudioOnlyOverride = if (isOnDemandActive || shouldPlaySyncedMovie) false else null,
                                    allowSeekControls = false,
                                    allowPauseControl = false,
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
                                            items = effectiveTickerNews,
                                            speed = channel.resolvedTickerSpeed(),
                                            tickerEnabled = channel.newsTickerEnabled && settings.globalNewsTickerEnabled,
                                            blockedByAdmin = channel.tickerBlockedByAdmin
                                        )
                                    },
                                    fullscreenBottomBanner = {
                                        if (eligibleBanners.isNotEmpty()) {
                                            val fsBanner = eligibleBanners[bannerIndex % eligibleBanners.size]
                                            UnifiedBottomBannerAdBar(
                                                banner = fsBanner,
                                                compact = true,
                                                onChannelImpression = { ad ->
                                                    viewModel.recordChannelAdMetric(
                                                        channelId = channel.id,
                                                        adId = ad.id,
                                                        isClick = false,
                                                        cycleKey = bannerCycle
                                                    )
                                                },
                                                onChannelClick = { ad ->
                                                    viewModel.recordChannelAdMetric(
                                                        channelId = channel.id,
                                                        adId = ad.id,
                                                        isClick = true
                                                    )
                                                },
                                                onPlatformImpression = { adId -> viewModel.recordAdImpression(adId) },
                                                onPlatformClick = { ad -> viewModel.recordAdClick(ad.id) },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                )
                                if (isOnDemandActive) {
                                    OutlinedButton(
                                        onClick = { selectedOnDemandMovie = null },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("exit_ondemand_movie_btn")
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(vString(R.string.vyora_tv_exit_ondemand_btn), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else if (isScheduledProgramAirCard && activeMovie != null) {
                        item {
                            val nextProgramStr = nextScheduledMovie?.let {
                                val t = ChannelProgram.formatTimestampAsBroadcastTime(it.scheduledStartAtMs, isArabic)
                                if (t.isNotBlank()) "${it.title} — $t" else it.title
                            }.orEmpty()
                            ChannelScheduledProgramAirCard(
                                channel = channel,
                                programItem = activeMovie,
                                nowMs = nowMs,
                                nextLabel = nextProgramStr,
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
                                        items = effectiveTickerNews,
                                        speed = channel.resolvedTickerSpeed(),
                                        tickerEnabled = channel.newsTickerEnabled && settings.globalNewsTickerEnabled,
                                        blockedByAdmin = channel.tickerBlockedByAdmin
                                    )
                                },
                                fullscreenBottomBanner = {
                                    if (eligibleBanners.isNotEmpty()) {
                                        val fsBanner = eligibleBanners[bannerIndex % eligibleBanners.size]
                                        UnifiedBottomBannerAdBar(
                                            banner = fsBanner,
                                            compact = true,
                                            onChannelImpression = { ad ->
                                                viewModel.recordChannelAdMetric(
                                                    channelId = channel.id,
                                                    adId = ad.id,
                                                    isClick = false,
                                                    cycleKey = bannerCycle
                                                )
                                            },
                                            onChannelClick = { ad ->
                                                viewModel.recordChannelAdMetric(
                                                    channelId = channel.id,
                                                    adId = ad.id,
                                                    isClick = true
                                                )
                                            },
                                            onPlatformImpression = { adId -> viewModel.recordAdImpression(adId) },
                                            onPlatformClick = { ad -> viewModel.recordAdClick(ad.id) },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            )
                        }
                    } else if (isBumperAirCard && timelineResolution != null) {
                        item {
                            ChannelBumperAirCard(
                                channel = channel,
                                upcomingPrograms = timelineResolution.upcomingForBumper,
                                nextScheduledItem = timelineResolution.nextScheduledItem,
                                durationSec = timelineResolution.bumperDurationSec,
                                remainingSec = timelineResolution.bumperRemainingSec,
                                progress = timelineResolution.bumperProgress,
                                isArabic = isArabic,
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
                                        items = effectiveTickerNews,
                                        speed = channel.resolvedTickerSpeed(),
                                        tickerEnabled = channel.newsTickerEnabled && settings.globalNewsTickerEnabled,
                                        blockedByAdmin = channel.tickerBlockedByAdmin
                                    )
                                },
                                fullscreenBottomBanner = {
                                    if (eligibleBanners.isNotEmpty()) {
                                        val fsBanner = eligibleBanners[bannerIndex % eligibleBanners.size]
                                        UnifiedBottomBannerAdBar(
                                            banner = fsBanner,
                                            compact = true,
                                            onChannelImpression = { ad ->
                                                viewModel.recordChannelAdMetric(
                                                    channelId = channel.id,
                                                    adId = ad.id,
                                                    isClick = false,
                                                    cycleKey = bannerCycle
                                                )
                                            },
                                            onChannelClick = { ad ->
                                                viewModel.recordChannelAdMetric(
                                                    channelId = channel.id,
                                                    adId = ad.id,
                                                    isClick = true
                                                )
                                            },
                                            onPlatformImpression = { adId -> viewModel.recordAdImpression(adId) },
                                            onPlatformClick = { ad -> viewModel.recordAdClick(ad.id) },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            )
                        }
                    } else if (showTestBroadcastStandby) {
                        item {
                            ChannelTestBroadcastStandbyCard(
                                channel = channel,
                                nextScheduledItem = nextScheduledMovie,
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
                                        items = effectiveTickerNews,
                                        speed = channel.resolvedTickerSpeed(),
                                        tickerEnabled = channel.newsTickerEnabled && settings.globalNewsTickerEnabled,
                                        blockedByAdmin = channel.tickerBlockedByAdmin
                                    )
                                },
                                fullscreenBottomBanner = {
                                    if (eligibleBanners.isNotEmpty()) {
                                        val fsBanner = eligibleBanners[bannerIndex % eligibleBanners.size]
                                        UnifiedBottomBannerAdBar(
                                            banner = fsBanner,
                                            compact = true,
                                            onChannelImpression = { ad ->
                                                viewModel.recordChannelAdMetric(
                                                    channelId = channel.id,
                                                    adId = ad.id,
                                                    isClick = false,
                                                    cycleKey = bannerCycle
                                                )
                                            },
                                            onChannelClick = { ad ->
                                                viewModel.recordChannelAdMetric(
                                                    channelId = channel.id,
                                                    adId = ad.id,
                                                    isClick = true
                                                )
                                            },
                                            onPlatformImpression = { adId -> viewModel.recordAdImpression(adId) },
                                            onPlatformClick = { ad -> viewModel.recordAdClick(ad.id) },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }

                    // Broadcast metadata card: Working Hours & Upcoming Notice (live already embedded above)
                    val showWaitingNotice = !hasInAppLiveNow &&
                        !shouldPlayExtController &&
                        !isScheduledProgramAirCard &&
                        !isBumperAirCard &&
                        !isLiveOverride &&
                        !showTestBroadcastStandby
                    val showBroadcastCard = hasAccess && !isSuspended && (
                        showWaitingNotice ||
                            channel.operatingHours.isNotBlank() ||
                            channel.upcomingStartAtLabel.isNotBlank() ||
                            channel.upcomingBroadcastNote.isNotBlank()
                        )

                    if (showBroadcastCard) {
                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (showWaitingNotice) {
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

                    // Owner & Producer controls OR Viewer Send Gift button
                    item {
                        if (canOpenDashboard || canStartChannelLive) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (canStartChannelLive) {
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
                                    }

                                    if (canOpenDashboard) {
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
                                }

                                if (isOwner) {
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

                    // Scheduled Cinema, TV Programs & Live Streams Queue (Owner & Admin Only — hidden from regular viewers)
                    if (canManageContentLibrary && hasAccess && !isSuspended && movies.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = vString(R.string.vyora_tv_organized_schedule_title, movies.size),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (conflictsMap.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = CrimsonError.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = vString(R.string.vyora_tv_conflicts_badge, conflictsMap.size),
                                            color = CrimsonError,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                        val sortedSchedule = movies.sortedBy { it.scheduledStartAtMs }
                        items(sortedSchedule.take(20), key = { "ch_mov_${it.id}" }) { mov ->
                            val startDateStr = remember(mov.scheduledStartAtMs) {
                                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(mov.scheduledStartAtMs))
                            }
                            val rangeStr = remember(mov.scheduledStartAtMs, mov.durationSec, mov.scheduledEndAtMs) {
                                val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                                "${fmt.format(Date(mov.scheduledStartAtMs))} → ${fmt.format(Date(mov.effectiveEndAtMs()))}"
                            }
                            val isPlayingNow = activeMovie?.id == mov.id
                            val hasConflict = conflictsMap[mov.id]?.isNotEmpty() == true
                            val poster = remember(mov.posterUrl) {
                                FreeCinemaCatalogService.resolveWorkingPosterUrl(mov.posterUrl)
                            }
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = when {
                                        hasConflict -> CrimsonError.copy(alpha = 0.10f)
                                        isPlayingNow -> EmeraldLive.copy(alpha = 0.14f)
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                ),
                                border = when {
                                    hasConflict -> BorderStroke(1.2.dp, CrimsonError)
                                    isPlayingNow -> BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.6f))
                                    else -> null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ch_schedule_item_${mov.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (poster.startsWith("https://")) {
                                        AsyncImage(
                                            model = poster,
                                            contentDescription = mov.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.Movie,
                                            contentDescription = null,
                                            tint = if (isPlayingNow) EmeraldLive else tokens.secondary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(mov.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "$startDateStr • $rangeStr (${mov.durationSec / 60} د)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = mov.resolvedSourceType().label(isArabic),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.secondary
                                        )
                                        if (hasConflict) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = vString(R.string.vyora_tv_schedule_conflict_short),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CrimsonError,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    if (isPlayingNow) {
                                        VyoraLiveBadge(label = vString(R.string.channels_live_badge))
                                    } else {
                                        Text(
                                            text = mov.resolvedStatus().label(isArabic),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (mov.resolvedStatus() == ChannelMovieStatus.STOPPED_FOR_LIVE || hasConflict) {
                                                CrimsonError
                                            } else tokens.secondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Free Public-Domain Movies & Classic Series On-Demand Library (Owner & Admin Only — hidden from regular viewers)
                    if (canManageContentLibrary && hasAccess && !isSuspended && !channel.isQuranRadio) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = vString(R.string.vyora_tv_free_library_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val filterItems = listOf(
                                        "all" to R.string.vyora_tv_library_filter_all,
                                        "arabic_movie" to R.string.vyora_tv_library_filter_ar_movies,
                                        "foreign_movie" to R.string.vyora_tv_library_filter_en_movies,
                                        "arabic_series" to R.string.vyora_tv_library_filter_ar_series,
                                        "foreign_series" to R.string.vyora_tv_library_filter_en_series
                                    )
                                    items(filterItems, key = { it.first }) { (key, labelRes) ->
                                        FilterChip(
                                            selected = libraryKindFilter == key,
                                            onClick = {
                                                libraryKindFilter = key
                                                viewModel.searchFreeCinemaLibrary(
                                                    query = librarySearchQuery,
                                                    mediaKindFilter = key.takeIf { it != "all" }
                                                )
                                            },
                                            label = { Text(vString(labelRes)) }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = librarySearchQuery,
                                        onValueChange = { librarySearchQuery = it },
                                        placeholder = { Text(vString(R.string.vyora_tv_library_search_hint)) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            viewModel.searchFreeCinemaLibrary(
                                                query = librarySearchQuery,
                                                mediaKindFilter = libraryKindFilter.takeIf { it != "all" }
                                            )
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("channel_free_library_search_btn")
                                    ) {
                                        if (isSearchingCinema) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Filled.Search, contentDescription = vString(R.string.vyora_tv_library_search_hint))
                                        }
                                    }
                                }
                            }
                        }

                        val displayedCatalog = freeCatalog.filter {
                            FreeCinemaCatalogService.matchesCategoryOrKindFilter(it, libraryKindFilter)
                        }
                        items(displayedCatalog, key = { "free_lib_${it.id}" }) { item ->
                            val isSelectedNow = selectedOnDemandMovie?.id == item.id
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelectedNow) tokens.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface
                                ),
                                border = if (isSelectedNow) BorderStroke(1.2.dp, tokens.primary) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AsyncImage(
                                        model = FreeCinemaCatalogService.resolveWorkingPosterUrl(item.posterUrl),
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(item.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${item.year.ifBlank { "Classic" }} • ${item.durationSec / 60} د • ${item.licenseAttribution}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.secondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.description.isNotBlank()) {
                                            Text(
                                                text = item.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = { selectedOnDemandMovie = item },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isSelectedNow) EmeraldLive else tokens.primary,
                                            contentColor = tokens.onPrimary
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("watch_free_movie_${item.id}")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(vString(R.string.vyora_tv_watch_now_btn), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Unified Channel Programs Schedule (shows both Cinema/Media slots & legacy Programs with posters)
                    item {
                        Text(
                            text = vString(R.string.channels_programs_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (unifiedViewerSchedule.isEmpty()) {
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
                        items(unifiedViewerSchedule, key = { "viewer_sched_${it.id}_${it.title}" }) { item ->
                            val posterUrl = remember(item.posterUrl) {
                                FreeCinemaCatalogService.resolveWorkingPosterUrl(item.posterUrl)
                            }
                            val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
                            val isNow = activeMovie?.id == item.id
                            val timeInfo = if (item.scheduledStartAtMs > 0L) {
                                "${timeFmt.format(Date(item.scheduledStartAtMs))} → ${timeFmt.format(Date(item.effectiveEndAtMs()))}"
                            } else {
                                "${item.effectiveDurationSec() / 60} د"
                            }
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isNow) EmeraldLive.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
                                ),
                                border = if (isNow) BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.55f)) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (posterUrl.startsWith("https://")) {
                                        AsyncImage(
                                            model = posterUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = tokens.primary.copy(alpha = 0.14f),
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.Schedule,
                                                    contentDescription = null,
                                                    tint = tokens.secondary
                                                )
                                            }
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$timeInfo • ${item.resolvedSourceType().label(isArabic)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isNow) EmeraldLive else tokens.secondary
                                        )
                                        if (item.description.isNotBlank()) {
                                            Text(
                                                text = item.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (isNow) {
                                        VyoraLiveBadge(label = vString(R.string.channels_live_badge))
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
            onSendGift = { giftItem, _ ->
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
                    val liveTarget = activeChannelStream?.takeIf {
                        hasInAppLiveNow && it.isActive && it.hostId != viewModel.currentUserId
                    }
                    val failureErr: Throwable? = if (liveTarget != null) {
                        viewModel.sendLiveGift(liveTarget, giftItem).exceptionOrNull()
                    } else {
                        viewModel.sendChannelGift(channel, giftItem).exceptionOrNull()
                    }
                    sendingGiftId = null
                    if (failureErr == null) {
                        showGiftSheet = false
                    } else {
                        val msg = failureErr.localizedMessage.orEmpty()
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

    KeepScreenOnEffect(enabled = isPlaying || isBusy)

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
