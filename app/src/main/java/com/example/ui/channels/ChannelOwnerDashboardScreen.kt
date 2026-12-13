package com.example.ui.channels

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelBroadcastMode
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelLogoPosition
import com.example.data.model.ChannelLogoSize
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelNewsItem
import com.example.data.model.ChannelRevenueCalculator
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.NewsTickerSpeed
import com.example.data.model.VyoraChannel
import com.example.data.remote.FreeCinemaCatalogService
import com.example.data.remote.LicensedMovieItem
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class OwnerDashboardTab(val labelRes: Int) {
    OVERVIEW(R.string.vyora_tv_tab_overview),
    PROGRAMS(R.string.vyora_tv_tab_programs),
    CINEMA(R.string.vyora_tv_tab_cinema),
    CONTENT_PREP(R.string.vyora_tv_tab_content_prep),
    MONTAGE(R.string.vyora_tv_tab_montage),
    PRODUCERS(R.string.vyora_tv_tab_producers),
    ADS(R.string.vyora_tv_tab_ads),
    TICKER(R.string.vyora_tv_tab_ticker),
    FINANCE(R.string.vyora_tv_tab_finance)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelOwnerDashboardScreen(
    channelId: String,
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onEnterLiveStream: (streamId: String, isHost: Boolean) -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()

    val channelFlow = remember(channelId) { viewModel.observeChannel(channelId) }
    val channel by channelFlow.collectAsStateWithLifecycle(initialValue = null)
    val protectedCfgFlow = remember(channelId) { viewModel.observeChannelProtectedConfig(channelId) }
    val protectedCfg by protectedCfgFlow.collectAsStateWithLifecycle(initialValue = null)
    val moviesFlow = remember(channelId) { viewModel.observeChannelMovies(channelId) }
    val movies by moviesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val adsFlow = remember(channelId) { viewModel.observeChannelAds(channelId, includeInactive = true) }
    val ads by adsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val newsFlow = remember(channelId) { viewModel.observeChannelNews(channelId) }
    val channelNews by newsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val subsFlow = remember(channelId) { viewModel.observeChannelSubscribers(channelId) }
    val subscribers by subsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val ledgerFlow = remember(channelId) { viewModel.observeChannelLedger(channelId) }
    val ledger by ledgerFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val payoutFlow = remember(channelId) { viewModel.observeChannelPayoutRequests(channelId) }
    val payouts by payoutFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val producersFlow = remember(channelId) { viewModel.observeChannelProducers(channelId) }
    val producers by producersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val draftsFlow = remember(channelId) { viewModel.observeChannelContentDrafts(channelId) }
    val contentDrafts by draftsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val settings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val cinemaCatalog by viewModel.freeCinemaCatalog.collectAsStateWithLifecycle()
    val activeUsers by viewModel.activeUsers.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val isSearchingCinema by viewModel.isSearchingCinema.collectAsStateWithLifecycle()
    val isChannelBusy by viewModel.isChannelBusy.collectAsStateWithLifecycle()
    val isUploading by viewModel.isTvMediaUploading.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.channelVideoUploadProgress.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()

    val ch = channel
    val isOwnerOrAdmin = ch != null && !ch.isQuranRadio && (ch.ownerUserId == viewModel.currentUserId || isAdmin)
    val myProducer = remember(producers, viewModel.currentUserId, isOwnerOrAdmin) {
        if (isOwnerOrAdmin) null
        else producers.firstOrNull { it.userId == viewModel.currentUserId && it.hasAnyPermission() }
    }
    val hasDashboardAccess = ch != null && !ch.isQuranRadio && (isOwnerOrAdmin || myProducer != null)

    val visibleTabs = remember(isOwnerOrAdmin, myProducer) {
        if (isOwnerOrAdmin) {
            OwnerDashboardTab.entries.toList()
        } else {
            val p = myProducer
            buildList {
                if (p != null && (p.canAddPrograms || p.canEditSchedule)) {
                    add(OwnerDashboardTab.PROGRAMS)
                }
                if (p != null && p.hasAnyPermission()) {
                    add(OwnerDashboardTab.CINEMA)
                }
                if (p != null && p.canAccessContentStudio()) {
                    add(OwnerDashboardTab.CONTENT_PREP)
                    add(OwnerDashboardTab.MONTAGE)
                }
            }.ifEmpty { listOf(OwnerDashboardTab.CINEMA) }
        }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val safeTabIndex = selectedTabIndex.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0))
    val currentTab = visibleTabs.getOrElse(safeTabIndex) { OwnerDashboardTab.OVERVIEW }

    LaunchedEffect(ch?.id, ch?.smartSlug, ch?.smartLinkUrl) {
        if (ch != null && hasDashboardAccess) {
            viewModel.ensureChannelSmartLinkPersisted(ch)
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = ch?.name ?: vString(R.string.vyora_tv_owner_dashboard_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = myProducer?.roleTitle?.takeIf { it.isNotBlank() }
                                ?: vString(R.string.vyora_tv_owner_dashboard_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("owner_dashboard_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = vString(R.string.back))
                    }
                },
                actions = {
                    if (ch != null && hasDashboardAccess) {
                        IconButton(
                            onClick = {
                                val msg = viewModel.buildShareChannelMessage(ch, isArabic)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, null))
                            },
                            modifier = Modifier.testTag("owner_top_share_channel_btn")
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
        }
    ) { padding ->
        if (ch == null || !hasDashboardAccess) {
            VyoraEmptyState(
                iconKind = VyoraThemeIconKind.LIVE,
                title = vString(R.string.vyora_tv_owner_dashboard_title),
                subtitle = vString(R.string.channels_waiting_subtitle),
                modifier = Modifier.fillMaxSize().padding(padding)
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (ch.isSuspendedByAdmin) {
                Surface(
                    color = CrimsonError.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = ch.suspensionReason.ifBlank { vString(R.string.vyora_tv_suspended_notice) },
                        color = CrimsonError,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            ScrollableTabRow(
                selectedTabIndex = safeTabIndex,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                visibleTabs.forEachIndexed { idx, tab ->
                    Tab(
                        selected = idx == safeTabIndex,
                        onClick = { selectedTabIndex = idx },
                        text = { Text(vString(tab.labelRes), fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.testTag("owner_dashboard_tab_${tab.name.lowercase()}")
                    )
                }
            }

            val allowAddPrograms = isOwnerOrAdmin || (myProducer?.canAddPrograms == true)
            val allowEditSchedule = isOwnerOrAdmin || (myProducer?.canEditSchedule == true)
            val allowStartLive = isOwnerOrAdmin || (myProducer?.canStartLive == true)

            Box(
                modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                when (currentTab) {
                    OwnerDashboardTab.OVERVIEW -> OwnerOverviewBrandingTab(
                        channel = ch,
                        protectedStreamUrl = protectedCfg?.streamUrl?.ifBlank { ch.streamUrl } ?: ch.streamUrl,
                        backupStreamUrl = protectedCfg?.backupStreamUrl.orEmpty(),
                        settings = settings,
                        isArabic = isArabic,
                        isBusy = isChannelBusy,
                        isUploading = isUploading,
                        viewModel = viewModel
                    )
                    OwnerDashboardTab.PROGRAMS -> OwnerProgramsScheduleTab(
                        channel = ch,
                        movies = movies,
                        isArabic = isArabic,
                        isBusy = isChannelBusy,
                        isUploading = isUploading,
                        viewModel = viewModel,
                        canAddPrograms = allowAddPrograms,
                        canEditSchedule = allowEditSchedule
                    )
                    OwnerDashboardTab.CINEMA -> OwnerCinemaLiveTab(
                        channel = ch,
                        movies = movies,
                        cinemaCatalog = cinemaCatalog,
                        isSearchingCinema = isSearchingCinema,
                        isBusy = isChannelBusy,
                        isUploading = isUploading,
                        uploadProgress = uploadProgress,
                        isAdminActor = isAdmin,
                        canStartLive = allowStartLive,
                        canAddPrograms = allowAddPrograms,
                        canEditSchedule = allowEditSchedule,
                        viewModel = viewModel,
                        onEnterLiveStream = onEnterLiveStream
                    )
                    OwnerDashboardTab.CONTENT_PREP -> OwnerContentPrepTab(
                        channel = ch,
                        drafts = contentDrafts,
                        isArabic = isArabic,
                        isUploading = isUploading,
                        uploadProgress = uploadProgress,
                        isBusy = isChannelBusy,
                        isAdminActor = isAdmin,
                        viewModel = viewModel,
                        onOpenMontageTab = {
                            val idx = visibleTabs.indexOf(OwnerDashboardTab.MONTAGE)
                            if (idx >= 0) selectedTabIndex = idx
                        }
                    )
                    OwnerDashboardTab.MONTAGE -> OwnerMontageTab(
                        channel = ch,
                        drafts = contentDrafts,
                        isArabic = isArabic,
                        isUploading = isUploading,
                        uploadProgress = uploadProgress,
                        isBusy = isChannelBusy,
                        isAdminActor = isAdmin,
                        viewModel = viewModel
                    )
                    OwnerDashboardTab.PRODUCERS -> OwnerProducersTab(
                        channel = ch,
                        producers = producers,
                        activeUsers = activeUsers,
                        verifiedUserIds = verifiedUserIds,
                        isBusy = isChannelBusy,
                        viewModel = viewModel
                    )
                    OwnerDashboardTab.ADS -> OwnerAdsTab(
                        channel = ch,
                        ads = ads,
                        settings = settings,
                        isArabic = isArabic,
                        isUploading = isUploading,
                        viewModel = viewModel
                    )
                    OwnerDashboardTab.TICKER -> OwnerTickerTab(
                        channel = ch,
                        protectedStreamUrl = protectedCfg?.streamUrl?.ifBlank { ch.streamUrl } ?: ch.streamUrl,
                        backupStreamUrl = protectedCfg?.backupStreamUrl.orEmpty(),
                        newsItems = channelNews,
                        isArabic = isArabic,
                        isBusy = isChannelBusy,
                        viewModel = viewModel
                    )
                    OwnerDashboardTab.FINANCE -> OwnerFinanceAlertsTab(
                        channel = ch,
                        subscribers = subscribers,
                        ledger = ledger,
                        payouts = payouts,
                        pointValueUsd = settings.pointValueUsd,
                        isBusy = isChannelBusy,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerOverviewBrandingTab(
    channel: VyoraChannel,
    protectedStreamUrl: String,
    backupStreamUrl: String,
    settings: com.example.data.model.AdminSettings,
    isArabic: Boolean,
    isBusy: Boolean,
    isUploading: Boolean,
    viewModel: VyoraAppViewModel
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tokens = VyoraTheme.tokens
    val smartLinkUrl = remember(channel, settings) {
        viewModel.resolveChannelSmartUrl(channel)
    }
    val smartLinkCopiedToast = vString(R.string.channel_smart_link_copied_toast)
    var name by remember(channel.id, channel.name) { mutableStateOf(channel.name) }
    var desc by remember(channel.id, channel.description) { mutableStateOf(channel.description) }
    var category by remember(channel.id, channel.category) { mutableStateOf(channel.category) }
    var hours by remember(channel.id, channel.operatingHours) { mutableStateOf(channel.operatingHours) }
    var logoPos by remember(channel.id, channel.logoPosition) { mutableStateOf(channel.logoPosition) }
    var logoSize by remember(channel.id, channel.logoSize) { mutableStateOf(channel.logoSize) }

    var isEncrypted by remember(channel.id, channel.isEncrypted) { mutableStateOf(channel.isEncrypted) }
    var subPriceStr by remember(channel.id, channel.subscriptionPricePoints) {
        mutableStateOf(channel.subscriptionPricePoints.toString())
    }
    var subDaysStr by remember(channel.id, channel.subscriptionDurationDays) {
        mutableStateOf(channel.subscriptionDurationDays.toString())
    }
    var extEnabled by remember(channel.id, channel.externalStreamEnabled) { mutableStateOf(channel.externalStreamEnabled) }
    var extType by remember(channel.id, channel.externalStreamType) { mutableStateOf(channel.externalStreamType) }
    var extLabel by remember(channel.id, channel.externalStreamLabel) { mutableStateOf(channel.externalStreamLabel) }
    var streamUrl by remember(channel.id, protectedStreamUrl) { mutableStateOf(protectedStreamUrl) }
    var backupUrl by remember(channel.id, backupStreamUrl) { mutableStateOf(backupStreamUrl) }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            viewModel.uploadAndSetChannelLogo(channel.id, uri, logoPos, logoSize)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, tokens.secondary.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("owner_channel_smart_link_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                tint = tokens.secondary
                            )
                            Text(
                                text = vString(R.string.channel_smart_link_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = EmeraldLive.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = vString(R.string.channel_smart_link_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldLive,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = vString(R.string.channel_smart_link_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.primary.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                text = smartLinkUrl,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.secondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .testTag("owner_channel_smart_link_text")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            enabled = smartLinkUrl.isNotBlank(),
                            onClick = {
                                if (smartLinkUrl.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(smartLinkUrl))
                                    viewModel.showToast(smartLinkCopiedToast)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("owner_channel_copy_link_btn")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = vString(R.string.channel_smart_link_copy_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            enabled = smartLinkUrl.isNotBlank(),
                            onClick = {
                                val shareMsg = viewModel.buildShareChannelMessage(channel, isArabic)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareMsg)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, null))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("owner_channel_share_link_btn")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = vString(R.string.channel_smart_link_share_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("شعار القناة (يظهر أثناء المشاهدة)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (channel.logoUrl.isNotBlank()) {
                            AsyncImage(
                                model = channel.logoUrl,
                                contentDescription = channel.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = tokens.primary.copy(alpha = 0.16f),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Image, contentDescription = null, tint = tokens.secondary)
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                enabled = !isUploading,
                                onClick = {
                                    logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_upload_logo_btn")
                            ) {
                                Text(if (isUploading) "جاري الرفع…" else vString(R.string.vyora_tv_logo_upload_btn))
                            }
                            if (channel.logoUrl.isNotBlank()) {
                                OutlinedButton(
                                    enabled = !isBusy,
                                    onClick = { viewModel.deleteChannelLogo(channel.id, logoPos, logoSize) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_delete_logo_btn")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(vString(R.string.vyora_tv_logo_remove_btn), color = CrimsonError)
                                }
                            }
                        }
                    }

                    Text("مكان الشعار", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ChannelLogoPosition.entries, key = { it.key }) { pos ->
                            FilterChip(
                                selected = logoPos == pos.key,
                                onClick = {
                                    logoPos = pos.key
                                    viewModel.updateChannelLogoPlacement(channel.id, channel.logoUrl, pos.key, logoSize)
                                },
                                label = { Text(pos.label(isArabic)) }
                            )
                        }
                    }

                    Text("حجم الشعار", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ChannelLogoSize.entries, key = { it.key }) { sz ->
                            FilterChip(
                                selected = logoSize == sz.key,
                                onClick = {
                                    logoSize = sz.key
                                    viewModel.updateChannelLogoPlacement(channel.id, channel.logoUrl, logoPos, sz.key)
                                },
                                label = { Text(sz.label(isArabic)) }
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("هوية القناة والتشفير والبث الخارجي", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم القناة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("الوصف") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ChannelCategory.selectableForCreators(), key = { it.key }) { cat ->
                            FilterChip(selected = category == cat.key, onClick = { category = cat.key }, label = { Text(cat.label(isArabic)) })
                        }
                    }
                    OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("ساعات العمل") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = AmberGold)
                            Column {
                                Text("تشفير القناة (اشتراك مدفوع)", fontWeight = FontWeight.Bold)
                                if (!channel.canUseEncryption) {
                                    Text("موقوف من الإدارة", style = MaterialTheme.typography.labelSmall, color = CrimsonError)
                                }
                            }
                        }
                        Switch(
                            enabled = channel.canUseEncryption,
                            checked = isEncrypted,
                            onCheckedChange = { isEncrypted = it },
                            modifier = Modifier.testTag("owner_encrypt_switch")
                        )
                    }

                    if (isEncrypted) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = subPriceStr,
                                onValueChange = { subPriceStr = it },
                                label = { Text("سعر الاشتراك (نقاط)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = subDaysStr,
                                onValueChange = { subDaysStr = it },
                                label = { Text("المدة (أيام)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "الحد المسموح من الإدارة: ${settings.channelSubMinPricePoints} – ${settings.channelSubMaxPricePoints} نقطة (رسوم المنصة ${settings.channelSubPlatformPercent}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(vString(R.string.channels_ext_stream_toggle))
                        Switch(checked = extEnabled, onCheckedChange = { extEnabled = it })
                    }
                    if (extEnabled || streamUrl.isNotBlank()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ExternalStreamContentType.selectableForLinking(), key = { it.key }) { t ->
                                FilterChip(selected = extType == t.key, onClick = { extType = t.key }, label = { Text(t.label(isArabic)) })
                            }
                        }
                        OutlinedTextField(value = extLabel, onValueChange = { extLabel = it }, label = { Text(vString(R.string.channels_ext_stream_name_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = streamUrl, onValueChange = { streamUrl = it }, label = { Text(vString(R.string.channels_ext_stream_url_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = backupUrl, onValueChange = { backupUrl = it }, label = { Text("رابط البث الاحتياطي (اختياري HTTPS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }

                    Button(
                        enabled = !isBusy && name.isNotBlank(),
                        onClick = {
                            viewModel.saveOwnerChannelTvConfig(
                                channel = channel,
                                name = name,
                                description = desc,
                                category = category,
                                operatingHours = hours,
                                externalStreamEnabled = extEnabled,
                                externalStreamType = extType,
                                externalStreamLabel = extLabel,
                                streamUrl = streamUrl,
                                backupStreamUrl = backupUrl,
                                isEncrypted = isEncrypted,
                                subscriptionPricePoints = subPriceStr.toLongOrNull() ?: channel.subscriptionPricePoints,
                                subscriptionDurationDays = subDaysStr.toLongOrNull() ?: channel.subscriptionDurationDays,
                                adRevenueSharePercent = channel.adRevenueSharePercent,
                                newsTickerEnabled = channel.newsTickerEnabled,
                                newsTickerSpeed = channel.newsTickerSpeed
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("owner_save_overview_btn")
                    ) {
                        Text(vString(R.string.save), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerCinemaLiveTab(
    channel: VyoraChannel,
    movies: List<ChannelMovie>,
    cinemaCatalog: List<LicensedMovieItem>,
    isSearchingCinema: Boolean,
    isBusy: Boolean,
    isUploading: Boolean,
    uploadProgress: Int,
    isAdminActor: Boolean,
    canStartLive: Boolean,
    canAddPrograms: Boolean,
    canEditSchedule: Boolean,
    viewModel: VyoraAppViewModel,
    onEnterLiveStream: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var libraryKindFilter by remember { mutableStateOf("all") }
    var pendingLicensedPick by remember { mutableStateOf<LicensedMovieItem?>(null) }
    var pendingCustomSlotType by remember { mutableStateOf<String?>(null) }
    var pendingLocalVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingShortOnly by remember { mutableStateOf(false) }
    var editingMovie by remember { mutableStateOf<ChannelMovie?>(null) }

    val conflictsMap = remember(movies) {
        ChannelRevenueCalculator.findConflictingItemsMap(movies)
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pendingLocalVideoUri = uri
        }
    }
    var hasLivePerms by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        hasLivePerms = res[Manifest.permission.CAMERA] == true && res[Manifest.permission.RECORD_AUDIO] == true
        if (hasLivePerms) {
            scope.launch {
                val created = viewModel.triggerChannelLiveOverride(channel, startInAppBroadcast = true)
                if (created != null) {
                    onEnterLiveStream(created.id, true)
                }
            }
        }
    }

    val isLiveOverride = channel.resolvedBroadcastMode() == ChannelBroadcastMode.LIVE_OVERRIDE
    val canUploadCloud = channel.canUploadMovies || isAdminActor

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (canStartLive) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = if (isLiveOverride) CrimsonError.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.2.dp, if (isLiveOverride) CrimsonError else tokens.primary.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isLiveOverride) "وضع البث المباشر الفوري مفعّل الآن" else "التحكم الفوري بين السينما والبث المباشر",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            enabled = !isBusy,
                            onClick = {
                                if (hasLivePerms) {
                                    scope.launch {
                                        val created = viewModel.triggerChannelLiveOverride(channel, startInAppBroadcast = true)
                                        if (created != null) {
                                            onEnterLiveStream(created.id, true)
                                        }
                                    }
                                } else {
                                    permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = MaterialTheme.colorScheme.onError),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("owner_stop_movie_go_live_btn")
                        ) {
                            Icon(Icons.Filled.LiveTv, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(vString(R.string.vyora_tv_stop_movie_go_live), fontWeight = FontWeight.Bold)
                        }
                        if (isLiveOverride) {
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = { viewModel.resumeChannelAutoCinema(channel) },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_resume_cinema_btn")
                            ) {
                                Text(vString(R.string.vyora_tv_resume_cinema), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Sequential Multi-Live Links & TV Programs Scheduler
        if (canAddPrograms) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, tokens.secondary.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = tokens.secondary)
                            Text(
                                text = vString(R.string.vyora_tv_sequential_scheduler_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = vString(R.string.vyora_tv_sequential_scheduler_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { pendingCustomSlotType = ChannelMovieSourceType.LIVE_STREAM_LINK.key },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = MaterialTheme.colorScheme.onPrimary),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("owner_add_live_link_slot_btn")
                            ) {
                                Icon(Icons.Filled.LiveTv, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(vString(R.string.vyora_tv_add_live_link_slot_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { pendingCustomSlotType = ChannelMovieSourceType.PROGRAM.key },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("owner_add_program_slot_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(vString(R.string.vyora_tv_add_program_slot_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        if (canUploadCloud && canAddPrograms) {
            item {
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("رفع فيديو سحابي أو فيديو قصير (<= 20 دقيقة)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(vString(R.string.vyora_tv_short_video_limit_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !isUploading,
                                onClick = {
                                    pendingShortOnly = true
                                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("owner_upload_short_video_btn")
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("فيديو <= 20د", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                enabled = !isUploading,
                                onClick = {
                                    pendingShortOnly = false
                                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("owner_upload_cloud_movie_btn")
                            ) {
                                Text("رفع فيلم", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Surface(color = CrimsonError.copy(alpha = 0.12f), shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = vString(R.string.vyora_tv_upload_locked_admin_notice),
                        color = CrimsonError,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            Text(vString(R.string.vyora_tv_free_library_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                val filters = listOf(
                    "all" to R.string.vyora_tv_library_filter_all,
                    "arabic_movie" to R.string.vyora_tv_library_filter_ar_movies,
                    "foreign_movie" to R.string.vyora_tv_library_filter_en_movies,
                    "arabic_series" to R.string.vyora_tv_library_filter_ar_series,
                    "foreign_series" to R.string.vyora_tv_library_filter_en_series
                )
                items(filters, key = { it.first }) { (key, labelRes) ->
                    FilterChip(
                        selected = libraryKindFilter == key,
                        onClick = {
                            libraryKindFilter = key
                            viewModel.searchFreeCinemaLibrary(searchQuery, key)
                        },
                        label = { Text(vString(labelRes)) }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("ابحث في مكتبة الأفلام والمسلسلات المجانية...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("owner_cinema_search_input")
                )
                Button(
                    onClick = { viewModel.searchFreeCinemaLibrary(searchQuery, libraryKindFilter) },
                    modifier = Modifier.height(52.dp).testTag("owner_cinema_search_btn")
                ) {
                    if (isSearchingCinema) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.Search, contentDescription = null)
                }
            }
        }

        val filteredCinemaCatalog = cinemaCatalog.filter {
            FreeCinemaCatalogService.matchesCategoryOrKindFilter(it, libraryKindFilter)
        }
        items(filteredCinemaCatalog, key = { "lib_${it.id}" }) { item ->
            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = FreeCinemaCatalogService.resolveWorkingPosterUrl(item.posterUrl),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${if (item.mediaKind == "series") "مسلسل" else "فيلم"} • ${item.durationSec / 60} د • ${item.licenseAttribution}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        enabled = canAddPrograms,
                        onClick = { pendingLicensedPick = item },
                        modifier = Modifier.height(48.dp).testTag("schedule_library_movie_${item.id}")
                    ) {
                        Text("جدولة")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.vyora_tv_organized_schedule_title, movies.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (conflictsMap.isNotEmpty()) {
                    Text(
                        text = vString(R.string.vyora_tv_conflicts_badge, conflictsMap.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonError,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        items(movies, key = { "mov_${it.id}" }) { mov ->
            val itemConflicts = conflictsMap[mov.id].orEmpty()
            val hasConflict = itemConflicts.isNotEmpty()
            val dayFmt = remember(mov.scheduledStartAtMs) {
                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(mov.scheduledStartAtMs))
            }
            val rangeFmt = remember(mov.scheduledStartAtMs, mov.scheduledEndAtMs, mov.durationSec) {
                val f = SimpleDateFormat("HH:mm", Locale.getDefault())
                "${f.format(Date(mov.scheduledStartAtMs))} → ${f.format(Date(mov.effectiveEndAtMs()))}"
            }
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = if (hasConflict) CrimsonError.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
                ),
                border = if (hasConflict) BorderStroke(1.4.dp, CrimsonError) else null
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (mov.posterUrl.startsWith("https://")) {
                            AsyncImage(
                                model = FreeCinemaCatalogService.resolveWorkingPosterUrl(mov.posterUrl),
                                contentDescription = mov.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (hasConflict) CrimsonError.copy(alpha = 0.16f) else tokens.primary.copy(alpha = 0.15f),
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (mov.resolvedSourceType() == ChannelMovieSourceType.LIVE_STREAM_LINK ||
                                            mov.resolvedSourceType() == ChannelMovieSourceType.LIVE_INAPP
                                        ) Icons.Filled.LiveTv else Icons.Filled.Movie,
                                        contentDescription = null,
                                        tint = if (hasConflict) CrimsonError else tokens.secondary
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(mov.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "$dayFmt • $rangeFmt (${mov.effectiveDurationSec() / 60} د)",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${mov.resolvedSourceType().label(isArabic)} • ${mov.resolvedStatus().label(isArabic)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (mov.resolvedStatus() == ChannelMovieStatus.STOPPED_FOR_LIVE || hasConflict) {
                                    CrimsonError
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        IconButton(enabled = canEditSchedule, onClick = { editingMovie = mov }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit schedule")
                        }
                        IconButton(
                            enabled = canEditSchedule,
                            onClick = { viewModel.cancelOrDeleteChannelMovie(channel.id, mov.id, deletePermanently = true) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete), tint = CrimsonError)
                        }
                    }

                    if (hasConflict) {
                        val firstConf = itemConflicts.first()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                            Text(
                                text = "تداخل مع «${firstConf.existingItem.title}» (${firstConf.overlapMinutes} د)" +
                                    if (mov.adminConflictOverride) " • تم التجاوز إدارياً" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonError,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    pendingLicensedPick?.let { pick ->
        val suggestedStart = remember(movies) {
            movies.maxOfOrNull { it.effectiveEndAtMs() }
                ?.coerceAtLeast(System.currentTimeMillis() + 5_000L)
                ?: (System.currentTimeMillis() + 5_000L)
        }
        ChannelMovieScheduleDialog(
            initialTitle = pick.title,
            initialDescription = pick.description,
            initialDurationSec = pick.durationSec,
            initialStartMs = suggestedStart,
            initialSourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            initialMediaUrl = pick.mediaUrl,
            initialMediaKind = pick.mediaKind,
            existingSchedule = movies,
            isAdminActor = isAdminActor,
            allowTypeSelection = false,
            isShortVideoOnly = false,
            hasLocalVideoUri = false,
            isUploading = false,
            uploadProgress = 0,
            onDismiss = { pendingLicensedPick = null },
            onConfirm = { payload ->
                viewModel.upsertChannelMovie(
                    channel = channel,
                    existingMovieId = null,
                    title = payload.title,
                    description = payload.description,
                    posterUrl = pick.posterUrl,
                    mediaUrl = pick.mediaUrl,
                    backupMediaUrl = payload.backupMediaUrl,
                    mediaKind = pick.mediaKind,
                    sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
                    licenseAttribution = pick.licenseAttribution,
                    durationSec = payload.durationSec,
                    scheduledStartAtMs = payload.startAtMs,
                    scheduledEndAtMs = payload.endAtMs,
                    allowConflictOverride = payload.allowConflictOverride,
                    onDone = { pendingLicensedPick = null }
                )
            }
        )
    }

    pendingCustomSlotType?.let { slotType ->
        val suggestedStart = remember(movies) {
            movies.maxOfOrNull { it.effectiveEndAtMs() }
                ?.coerceAtLeast(System.currentTimeMillis() + 10_000L)
                ?: (System.currentTimeMillis() + 10_000L)
        }
        ChannelMovieScheduleDialog(
            initialTitle = "",
            initialDescription = "",
            initialDurationSec = 3600L,
            initialStartMs = suggestedStart,
            initialSourceType = slotType,
            initialMediaKind = if (slotType == ChannelMovieSourceType.PROGRAM.key) "program" else "live",
            existingSchedule = movies,
            isAdminActor = isAdminActor,
            allowTypeSelection = true,
            isShortVideoOnly = false,
            hasLocalVideoUri = false,
            isUploading = false,
            uploadProgress = 0,
            onDismiss = { pendingCustomSlotType = null },
            onConfirm = { payload ->
                viewModel.upsertChannelMovie(
                    channel = channel,
                    existingMovieId = null,
                    title = payload.title,
                    description = payload.description,
                    posterUrl = "",
                    mediaUrl = payload.mediaUrl,
                    backupMediaUrl = payload.backupMediaUrl,
                    mediaKind = payload.mediaKind,
                    sourceType = payload.sourceType,
                    licenseAttribution = "VYORA TV Schedule",
                    durationSec = payload.durationSec,
                    scheduledStartAtMs = payload.startAtMs,
                    scheduledEndAtMs = payload.endAtMs,
                    allowConflictOverride = payload.allowConflictOverride,
                    onDone = { pendingCustomSlotType = null }
                )
            }
        )
    }

    pendingLocalVideoUri?.let { localUri ->
        ChannelMovieScheduleDialog(
            initialTitle = "",
            initialDescription = "",
            initialDurationSec = 300L,
            initialStartMs = System.currentTimeMillis() + 120_000L,
            existingSchedule = movies,
            isAdminActor = isAdminActor,
            isShortVideoOnly = pendingShortOnly,
            hasLocalVideoUri = true,
            isUploading = isUploading,
            uploadProgress = uploadProgress,
            onDismiss = { pendingLocalVideoUri = null },
            onConfirm = { payload ->
                viewModel.uploadCloudVideoAndScheduleMovie(
                    context = context,
                    channel = channel,
                    title = payload.title,
                    description = payload.description,
                    videoUri = localUri,
                    coverUri = null,
                    sourceType = payload.sourceType,
                    scheduledStartAtMs = payload.startAtMs,
                    allowConflictOverride = payload.allowConflictOverride,
                    onDone = { pendingLocalVideoUri = null }
                )
            }
        )
    }

    editingMovie?.let { mov ->
        ChannelMovieScheduleDialog(
            initialTitle = mov.title,
            initialDescription = mov.description,
            initialDurationSec = mov.effectiveDurationSec(),
            initialStartMs = mov.scheduledStartAtMs,
            initialEndMs = mov.effectiveEndAtMs(),
            initialSourceType = mov.sourceType,
            initialMediaUrl = mov.mediaUrl,
            initialBackupMediaUrl = mov.backupMediaUrl,
            initialMediaKind = mov.mediaKind,
            editingItemId = mov.id,
            existingSchedule = movies,
            isAdminActor = isAdminActor,
            allowTypeSelection = mov.resolvedSourceType().allowsExplicitEndTime(),
            isShortVideoOnly = mov.sourceType == ChannelMovieSourceType.SHORT_VIDEO.key,
            hasLocalVideoUri = false,
            isUploading = false,
            uploadProgress = 0,
            onDismiss = { editingMovie = null },
            onConfirm = { payload ->
                viewModel.upsertChannelMovie(
                    channel = channel,
                    existingMovieId = mov.id,
                    title = payload.title,
                    description = payload.description,
                    posterUrl = mov.posterUrl,
                    mediaUrl = payload.mediaUrl.ifBlank { mov.mediaUrl },
                    backupMediaUrl = payload.backupMediaUrl,
                    mediaKind = payload.mediaKind,
                    sourceType = payload.sourceType,
                    licenseAttribution = mov.licenseAttribution,
                    durationSec = payload.durationSec,
                    scheduledStartAtMs = payload.startAtMs,
                    scheduledEndAtMs = payload.endAtMs,
                    allowConflictOverride = payload.allowConflictOverride,
                    onDone = { editingMovie = null }
                )
            }
        )
    }
}

@Composable
private fun OwnerAdsTab(
    channel: VyoraChannel,
    ads: List<ChannelAd>,
    settings: com.example.data.model.AdminSettings,
    isArabic: Boolean,
    isUploading: Boolean,
    viewModel: VyoraAppViewModel
) {
    val tokens = VyoraTheme.tokens
    var editingAd by remember { mutableStateOf<ChannelAd?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = AmberGold)
                        Text("باب إعلانات القناة المستقل (داخل قناتك فقط)", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "المشاهدات: ${channel.totalAdImpressions} • النقرات: ${channel.totalAdClicks} • أرباح الإعلانات: ${channel.totalAdRevenuePoints} نقطة",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.secondary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!channel.canRunAds) {
                        Text("إعلانات هذه القناة معطّلة من الإدارة العامة.", color = CrimsonError, style = MaterialTheme.typography.labelMedium)
                    } else {
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_add_channel_ad_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إضافة إعلان للقناة", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        items(ads, key = { "ad_${it.id}" }) { ad ->
            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ad.title, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${ad.resolvedPlacement().label(isArabic)} • ${if (ad.isActive) "نشط" else "موقوف"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ad.isActive) EmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { editingAd = ad }) { Icon(Icons.Filled.Edit, contentDescription = "Edit ad") }
                        IconButton(onClick = { viewModel.deleteChannelAd(channel.id, ad.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete), tint = CrimsonError)
                        }
                    }
                    Text(
                        text = "المشاهدات: ${ad.impressionsCount} • النقرات: ${ad.clicksCount} • CTR: ${ad.ctrPercent()}% • الأرباح: ${ad.earnedPoints} نقطة (حصتك ${ad.ownerSharePercent}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.secondary
                    )
                }
            }
        }
    }

    if (showCreateDialog || editingAd != null) {
        ChannelAdEditorDialog(
            initial = editingAd,
            settings = settings,
            isArabic = isArabic,
            isUploading = isUploading,
            onDismiss = {
                showCreateDialog = false
                editingAd = null
            },
            onSave = { t, body, mType, mUri, existUrl, plc, cta, sMs, eMs, dispSec, maxRep, intSec, act, share ->
                viewModel.uploadChannelAdMediaAndSave(
                    channel = channel,
                    existingAd = editingAd,
                    title = t,
                    bodyText = body,
                    mediaType = mType,
                    mediaUri = mUri,
                    existingMediaUrl = existUrl,
                    placement = plc,
                    ctaUrl = cta,
                    startAtMs = sMs,
                    endAtMs = eMs,
                    displayDurationSec = dispSec,
                    maxRepeats = maxRep,
                    repeatIntervalSec = intSec,
                    isActive = act,
                    ownerSharePercent = share,
                    onDone = {
                        showCreateDialog = false
                        editingAd = null
                    }
                )
            }
        )
    }
}

@Composable
private fun OwnerTickerTab(
    channel: VyoraChannel,
    protectedStreamUrl: String,
    backupStreamUrl: String,
    newsItems: List<ChannelNewsItem>,
    isArabic: Boolean,
    isBusy: Boolean,
    viewModel: VyoraAppViewModel
) {
    val tokens = VyoraTheme.tokens
    var tickerEnabled by remember(channel.id, channel.newsTickerEnabled) { mutableStateOf(channel.newsTickerEnabled) }
    var tickerSpeed by remember(channel.id, channel.newsTickerSpeed) { mutableStateOf(channel.newsTickerSpeed) }
    var editingNews by remember { mutableStateOf<ChannelNewsItem?>(null) }
    var showCreateNews by remember { mutableStateOf(false) }

    val isBlocked = channel.tickerBlockedByAdmin || !channel.canManageNewsTicker

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إعدادات الشريط الإخباري السفلي للقناة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (isBlocked) {
                        Text("شريط الأخبار محجوب حالياً من إدارة VYORA TV.", color = CrimsonError, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("إظهار شريط الأخبار للمشاهدين")
                        Switch(enabled = !isBlocked, checked = tickerEnabled, onCheckedChange = { tickerEnabled = it })
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(NewsTickerSpeed.entries, key = { it.key }) { spd ->
                            FilterChip(selected = tickerSpeed == spd.key, onClick = { tickerSpeed = spd.key }, label = { Text(spd.label(isArabic)) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isBusy && !isBlocked,
                            onClick = {
                                viewModel.saveOwnerChannelTvConfig(
                                    channel = channel,
                                    name = channel.name,
                                    description = channel.description,
                                    category = channel.category,
                                    operatingHours = channel.operatingHours,
                                    externalStreamEnabled = channel.externalStreamEnabled,
                                    externalStreamType = channel.externalStreamType,
                                    externalStreamLabel = channel.externalStreamLabel,
                                    streamUrl = protectedStreamUrl,
                                    backupStreamUrl = backupStreamUrl,
                                    isEncrypted = channel.isEncrypted,
                                    subscriptionPricePoints = channel.subscriptionPricePoints,
                                    subscriptionDurationDays = channel.subscriptionDurationDays,
                                    adRevenueSharePercent = channel.adRevenueSharePercent,
                                    newsTickerEnabled = tickerEnabled,
                                    newsTickerSpeed = tickerSpeed
                                )
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("حفظ الإعداد") }

                        OutlinedButton(
                            enabled = !isBlocked,
                            onClick = { showCreateNews = true },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_add_news_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إضافة خبر")
                        }
                    }
                }
            }
        }

        items(newsItems, key = { "news_${it.id}" }) { item ->
            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.text, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${if (item.isActive) "نشط" else "مخفي"} • أولوية ${item.priority}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isActive) EmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { editingNews = item }) { Icon(Icons.Filled.Edit, contentDescription = "Edit news") }
                    IconButton(onClick = { viewModel.deleteTvNewsItem(item.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete), tint = CrimsonError)
                    }
                }
            }
        }
    }

    if (showCreateNews || editingNews != null) {
        ChannelNewsEditorDialog(
            initial = editingNews,
            onDismiss = {
                showCreateNews = false
                editingNews = null
            },
            onSave = { txt, hrs, pri, act ->
                val now = System.currentTimeMillis()
                viewModel.upsertTvNewsItem(
                    channelId = channel.id,
                    existingId = editingNews?.id,
                    text = txt,
                    startAtMs = editingNews?.startAtMs?.takeIf { it > 0L } ?: now,
                    endAtMs = now + hrs * 3600_000L,
                    isActive = act,
                    priority = pri,
                    onDone = {
                        showCreateNews = false
                        editingNews = null
                    }
                )
            }
        )
    }
}

@Composable
private fun OwnerFinanceAlertsTab(
    channel: VyoraChannel,
    subscribers: List<com.example.data.model.ChannelSubscription>,
    ledger: List<com.example.data.model.ChannelLedgerEntry>,
    payouts: List<com.example.data.model.ChannelPayoutRequest>,
    pointValueUsd: Double,
    isBusy: Boolean,
    viewModel: VyoraAppViewModel
) {
    val tokens = VyoraTheme.tokens
    var alertMessage by remember { mutableStateOf("") }
    var withdrawPointsStr by remember { mutableStateOf("") }
    var payoutMethod by remember { mutableStateOf("vodafone_cash") }
    var accountDetails by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = tokens.secondary)
                        Text(vString(R.string.vyora_tv_send_alert_btn), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = alertMessage,
                        onValueChange = { alertMessage = it },
                        label = { Text("نص الإشعار للمتابعين والتنبيه المثبت بالقناة") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("owner_follower_alert_input")
                    )
                    Button(
                        enabled = !isBusy && alertMessage.isNotBlank(),
                        onClick = {
                            viewModel.sendChannelFollowerAlert(channel, alertMessage) {
                                alertMessage = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_send_alert_btn")
                    ) {
                        Text(vString(R.string.vyora_tv_send_alert_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Payments, contentDescription = null, tint = EmeraldLive)
                        Text("المحفظة المالية للقناة والسحب", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    val availUsd = channel.availableEarningsPoints * pointValueUsd.coerceIn(0.0001, 1.0)
                    Text(
                        text = String.format(Locale.US, "الرصيد المتاح للسحب: %d نقطة ($%.2f)", channel.availableEarningsPoints, availUsd),
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldLive,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "المسحوب سابقاً: ${channel.withdrawnEarningsPoints} • المشتركون: ${channel.totalSubscribersCount} • عائد الاشتراكات: ${channel.totalSubscriptionRevenuePoints} • عائد الإعلانات: ${channel.totalAdRevenuePoints}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = withdrawPointsStr,
                        onValueChange = { withdrawPointsStr = it },
                        label = { Text("عدد النقاط للتحويل أو الصرف") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !isBusy && (withdrawPointsStr.toLongOrNull() ?: 0L) >= 1L,
                        onClick = {
                            val pts = withdrawPointsStr.toLongOrNull() ?: return@Button
                            viewModel.transferChannelEarningsToWallet(channel.id, pts) { withdrawPointsStr = "" }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = MaterialTheme.colorScheme.onPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_transfer_wallet_btn")
                    ) {
                        Text("تحويل فوري إلى محفظة VYORA الشخصية", fontWeight = FontWeight.Bold)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("vodafone_cash" to "فودافون كاش", "instapay" to "إنستا باي", "bank" to "حساب بنكي")) { (key, lbl) ->
                            FilterChip(selected = payoutMethod == key, onClick = { payoutMethod = key }, label = { Text(lbl) })
                        }
                    }
                    OutlinedTextField(
                        value = accountDetails,
                        onValueChange = { accountDetails = it },
                        label = { Text("رقم المحفظة أو الحساب الخارجي") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        enabled = !isBusy && (withdrawPointsStr.toLongOrNull() ?: 0L) >= 1L && accountDetails.isNotBlank(),
                        onClick = {
                            val pts = withdrawPointsStr.toLongOrNull() ?: return@OutlinedButton
                            viewModel.requestChannelExternalPayout(channel.id, pts, payoutMethod, accountDetails) {
                                withdrawPointsStr = ""
                                accountDetails = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_request_payout_btn")
                    ) {
                        Text("إرسال طلب صرف خارجي للإدارة")
                    }
                }
            }
        }

        if (subscribers.isNotEmpty()) {
            item { Text("المشتركون الحاليون (${subscribers.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            items(subscribers, key = { "sub_${it.id}" }) { sub ->
                val expLabel = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(sub.expiresAtMs))
                Card(shape = MaterialTheme.shapes.small, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("@${sub.username}", fontWeight = FontWeight.SemiBold)
                        Text("ينتهي $expLabel • +${sub.ownerPointsEarned} ن", style = MaterialTheme.typography.labelSmall, color = tokens.secondary)
                    }
                }
            }
        }

        if (payouts.isNotEmpty()) {
            item { Text("طلبات الصرف الخارجي (${payouts.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            items(payouts, key = { "pay_${it.id}" }) { p ->
                Card(shape = MaterialTheme.shapes.small, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${p.pointsRequested} نقطة (${p.method})", fontWeight = FontWeight.SemiBold)
                        Text(p.status, color = tokens.secondary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (ledger.isNotEmpty()) {
            item { Text("سجل العمليات المالية للقناة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            items(ledger, key = { "led_${it.id}" }) { entry ->
                Card(shape = MaterialTheme.shapes.small, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.description.ifBlank { entry.type }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("إجمالي ${entry.grossPoints} • حصتك ${entry.ownerSharePercent}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${entry.ownerPoints} ن", color = EmeraldLive, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
