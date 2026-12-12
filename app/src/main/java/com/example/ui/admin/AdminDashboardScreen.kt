package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import com.example.ui.components.StandaloneVideoPlayer
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.OpenInFull
import coil.compose.AsyncImage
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.AppRevenueEntry
import com.example.data.model.GiftCatalogEntry
import com.example.data.model.ModeratorSpecialty
import com.example.data.model.TrendingSong
import com.example.data.model.UserProfile
import com.example.data.model.VideoComment
import com.example.data.model.VyoraRankDefaults
import com.example.earn.EarnLogic
import com.example.media.ApkExportHelper
import com.example.media.CloudSongCategory
import com.example.media.VideoCompressionReport
import com.example.media.formatCompactCount
import com.example.ui.FeedInteractionReducer
import com.example.ui.ReportedVideoPreviewUiState
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminDashboardScreen(
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminAccess by viewModel.adminAccess.collectAsStateWithLifecycle()
    val users by viewModel.adminUsers.collectAsStateWithLifecycle()
    val videos by viewModel.adminVideos.collectAsStateWithLifecycle()
    val reports by viewModel.adminReports.collectAsStateWithLifecycle()
    val withdrawals by viewModel.adminWithdrawals.collectAsStateWithLifecycle()
    val adminTopUps by viewModel.adminTopUpRequests.collectAsStateWithLifecycle()
    val giftCatalogEntries by viewModel.giftCatalogEntries.collectAsStateWithLifecycle()
    val trendingSongs by viewModel.trendingSongs.collectAsStateWithLifecycle()
    val appRevenueEntries by viewModel.appRevenueEntries.collectAsStateWithLifecycle()
    val adminRoles by viewModel.adminRoles.collectAsStateWithLifecycle()
    val liveStreams by viewModel.adminLiveStreams.collectAsStateWithLifecycle()
    val settings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val storagePools by viewModel.storagePools.collectAsStateWithLifecycle()
    val storageHealthSummary by viewModel.storageHealthSummary.collectAsStateWithLifecycle()
    val isRunningSmartCleanup by viewModel.isRunningSmartCleanup.collectAsStateWithLifecycle()
    val storageOperationLogs by viewModel.storageOperationLogs.collectAsStateWithLifecycle()
    val backupHealthSnapshots by viewModel.backupHealthSnapshots.collectAsStateWithLifecycle()
    val backupRemoteFiles by viewModel.backupRemoteFiles.collectAsStateWithLifecycle()
    val backupRemoteFilesByPool by viewModel.backupRemoteFilesByPool.collectAsStateWithLifecycle()
    val selectedBackupPoolId by viewModel.selectedBackupPoolId.collectAsStateWithLifecycle()
    val isRefreshingBackupHealth by viewModel.isRefreshingBackupHealth.collectAsStateWithLifecycle()
    val r2Quota by viewModel.r2QuotaSummary.collectAsStateWithLifecycle()
    val r2UsageError by viewModel.r2UsageError.collectAsStateWithLifecycle()
    val isLoadingR2 by viewModel.isLoadingR2Usage.collectAsStateWithLifecycle()
    val reportedVideoPreviewState by viewModel.reportedVideoPreviewState.collectAsStateWithLifecycle()
    val inlineReportedReportId by viewModel.inlineReportedReportId.collectAsStateWithLifecycle()
    val inlineReportedVideo by viewModel.inlineReportedVideo.collectAsStateWithLifecycle()
    val isLoadingReportedVideo by viewModel.isLoadingReportedVideo.collectAsStateWithLifecycle()
    val isGatewayBusy by viewModel.isGatewayBusy.collectAsStateWithLifecycle()
    val gatewayConfigStatus by viewModel.gatewayConfigStatus.collectAsStateWithLifecycle()
    val isCheckingAppVersion by viewModel.isCheckingAppVersion.collectAsStateWithLifecycle()
    val appVersionCheckResult by viewModel.appVersionCheckResult.collectAsStateWithLifecycle()
    val currentDeviceDownloadUrl by viewModel.currentDeviceDownloadUrl.collectAsStateWithLifecycle()
    val isDemoSeedBusy by viewModel.isDemoSeedBusy.collectAsStateWithLifecycle()
    val lastDemoSeedSummary by viewModel.lastDemoSeedSummary.collectAsStateWithLifecycle()
    val vyoraRankConfigs by viewModel.vyoraRankConfigs.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var userSearch by remember { mutableStateOf("") }
    var grantTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var rankTargetUser by remember { mutableStateOf<UserProfile?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.ADMIN,
                            contentDescription = null,
                            size = 24.dp,
                            isSelected = true
                        )
                        Text(vString(R.string.admin_dashboard))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        val hasConsoleAccess = isAdmin || adminAccess.hasAccess
        if (!hasConsoleAccess) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                VyoraEmptyState(
                    iconKind = VyoraThemeIconKind.ADMIN,
                    title = "Admin Access Restricted",
                    subtitle = "Only verified administrators or assigned moderators can access the VYORA console."
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "VYORA v${com.example.BuildConfig.VERSION_NAME} (Build ${com.example.BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "تم التحديث بنجاح ✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            val overviewLabel = vString(R.string.admin_overview)
            val usersLabel = vString(R.string.admin_users)
            val reportsLabel = vString(R.string.admin_reports)
            val financeLabel = vString(R.string.admin_withdrawals)
            val settingsLabel = vString(R.string.admin_settings_tab)
            val themesLabel = vString(R.string.admin_themes_tab)
            val earnLabel = vString(R.string.admin_earn_tab)
            val trendsLabel = vString(R.string.admin_gifts_trends_tab)
            val supportLabel = vString(R.string.admin_support_tab)
            val adsLabel = vString(R.string.admin_ads_tab)
            val agenciesLabel = vString(R.string.admin_agencies_tab)
            val channelsLabel = vString(R.string.admin_channels_tab)
            val vyoraChatLabel = vString(R.string.admin_vyorachat_tab)
            val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl

            val tabItems = remember(adminAccess, overviewLabel, usersLabel, reportsLabel, financeLabel, settingsLabel, themesLabel, earnLabel, trendsLabel, supportLabel, adsLabel, agenciesLabel, channelsLabel, vyoraChatLabel) {
                buildList {
                    add("overview" to overviewLabel)
                    if (adminAccess.canAccess(ModeratorSpecialty.USERS)) add("users" to usersLabel)
                    if (adminAccess.canAccess(ModeratorSpecialty.REPORTS)) add("reports" to reportsLabel)
                    if (adminAccess.canAccess(ModeratorSpecialty.FINANCE)) add("finance" to financeLabel)
                    if (adminAccess.canAccess(ModeratorSpecialty.AGENCIES) || adminAccess.canAccess(ModeratorSpecialty.FINANCE) || adminAccess.isSuperAdmin) {
                        add("agencies" to agenciesLabel)
                    }
                    if (adminAccess.canAccess(ModeratorSpecialty.SETTINGS) || adminAccess.canAccess(ModeratorSpecialty.FINANCE) || adminAccess.canAccess(ModeratorSpecialty.AGENCIES) || adminAccess.isSuperAdmin) {
                        add("channels" to channelsLabel)
                    }
                    if (adminAccess.canAccess(ModeratorSpecialty.SETTINGS) || adminAccess.isSuperAdmin) {
                        add("vyora_chat" to vyoraChatLabel)
                    }
                    if (adminAccess.canAccess(ModeratorSpecialty.REPORTS) || adminAccess.canAccess(ModeratorSpecialty.USERS) || adminAccess.isSuperAdmin) {
                        add("support" to supportLabel)
                    }
                    if (adminAccess.canAccess(ModeratorSpecialty.FINANCE) || adminAccess.canAccess(ModeratorSpecialty.SETTINGS) || adminAccess.isSuperAdmin) {
                        add("ads" to adsLabel)
                    }
                    if (adminAccess.canAccess(ModeratorSpecialty.SETTINGS) || adminAccess.isSuperAdmin) {
                        add("themes" to themesLabel)
                        add("settings" to settingsLabel)
                    }
                    if (adminAccess.canAccess(ModeratorSpecialty.EARN)) add("earn" to earnLabel)
                    if (adminAccess.canAccess(ModeratorSpecialty.TRENDS_GIFTS)) add("trends" to trendsLabel)
                }
            }
            val safeTabIndex = selectedTab.coerceIn(0, (tabItems.size - 1).coerceAtLeast(0))
            val activeTabKey = tabItems.getOrNull(safeTabIndex)?.first ?: "overview"

            ScrollableTabRow(selectedTabIndex = safeTabIndex, edgePadding = 12.dp) {
                tabItems.forEachIndexed { idx, (_, label) ->
                    Tab(
                        selected = safeTabIndex == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label) }
                    )
                }
            }

            when (activeTabKey) {
                "overview" -> {
                    val activeVideos = videos.filter { it.status == "active" }
                    val totalViews = activeVideos.sumOf { it.viewsCount }
                    val pendingReports = reports.count { it.status == "pending" }
                    val pendingWithdrawals = withdrawals.count { it.status == "pending" }
                    val pendingTopUps = adminTopUps.count { it.status == "pending" }
                    val appRevenuePts = appRevenueEntries.sumOf { it.appPointsEarned }
                    val activeLives = liveStreams.filter { it.isActive }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = VyoraTheme.tokens.primary.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (adminAccess.isSuperAdmin) {
                                            vString(R.string.admin_role_super)
                                        } else {
                                            vString(R.string.admin_role_moderator)
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = VyoraTheme.tokens.secondary
                                    )
                                    if (!adminAccess.isSuperAdmin && adminAccess.permissions.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(adminAccess.permissions.toList(), key = { "my_spec_${it.key}" }) { spec ->
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.surface
                                                ) {
                                                    Text(
                                                        text = vString(spec.labelResId),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AdminStatCard("Users", users.size.toString(), VyoraTheme.tokens.primary, Modifier.weight(1f))
                                AdminStatCard("Active Videos", activeVideos.size.toString(), VyoraTheme.tokens.secondary, Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AdminStatCard("Total Views", formatCompactCount(totalViews), EmeraldLive, Modifier.weight(1f))
                                AdminStatCard("Active LIVE", activeLives.size.toString(), VyoraTheme.tokens.tertiary, Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AdminStatCard("Pending Reports", pendingReports.toString(), CrimsonError, Modifier.weight(1f))
                                AdminStatCard("Pending Payouts", pendingWithdrawals.toString(), AmberGold, Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AdminStatCard("Pending Top-Ups", pendingTopUps.toString(), VyoraTheme.tokens.secondary, Modifier.weight(1f))
                                AdminStatCard("App Revenue", "${appRevenuePts} pts", EmeraldLive, Modifier.weight(1f))
                            }
                        }

                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = vString(R.string.watch_wheel_admin_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "+${settings.watchWheelPointsPerCycle} pts / ${settings.watchWheelCycleSec}s • max ${settings.watchWheelDailyCapCycles}/day",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = settings.watchWheelEnabled,
                                        enabled = adminAccess.canAccess(ModeratorSpecialty.SETTINGS),
                                        onCheckedChange = { checked ->
                                            viewModel.adminUpdateWatchWheelSettings(enabled = checked)
                                        },
                                        modifier = Modifier.testTag("admin_overview_watch_wheel_switch")
                                    )
                                }
                            }
                        }

                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Security,
                                                contentDescription = null,
                                                tint = EmeraldLive,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = vString(R.string.admin_safety_filter_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = vString(R.string.admin_safety_filter_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = VyoraTheme.tokens.secondary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = vString(R.string.admin_safety_filter_swimwear_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VyoraTheme.tokens.secondary,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = settings.contentSafetyFilterEnabled,
                                        enabled = adminAccess.canAccess(ModeratorSpecialty.SETTINGS),
                                        onCheckedChange = { checked ->
                                            viewModel.adminUpdateContentSafetyFilter(
                                                enabled = checked,
                                                allowSwimwear = true
                                            )
                                        },
                                        modifier = Modifier.testTag("admin_overview_safety_filter_switch")
                                    )
                                }
                            }
                        }

                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Filled.CloudQueue, contentDescription = null, tint = VyoraTheme.tokens.secondary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = vString(R.string.r2_admin_monitor_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.refreshR2Usage() },
                                            enabled = !isLoadingR2,
                                            modifier = Modifier.testTag("admin_refresh_r2_usage_button")
                                        ) {
                                            Icon(Icons.Filled.Refresh, contentDescription = vString(R.string.r2_admin_refresh_usage))
                                        }
                                    }

                                    val isCloudinaryActive = settings.cloudinaryCloudName.isNotBlank() &&
                                        settings.cloudinaryUploadPreset.isNotBlank() &&
                                        (settings.storageBackend == "cloudinary" || settings.r2SignerBaseUrl.isBlank())
                                    val quota = r2Quota
                                    if (isCloudinaryActive) {
                                        Text(
                                            text = vString(R.string.cloudinary_active_summary, settings.cloudinaryCloudName),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EmeraldLive,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else if (quota != null) {
                                        val usedMb = quota.storageBytes / (1024.0 * 1024.0)
                                        val limitGb = quota.storageLimitBytes / 1_000_000_000.0
                                        val alertTint = when (quota.alertLevel) {
                                            "hard_cap", "critical" -> CrimsonError
                                            "warning" -> AmberGold
                                            else -> EmeraldLive
                                        }
                                        LinearProgressIndicator(
                                            progress = { (quota.usagePercent.toFloat() / 100f).coerceIn(0f, 1f) },
                                            color = alertTint,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                        )
                                        Text(
                                            text = String.format(
                                                Locale.US,
                                                "Storage: %.1f MB / %.1f GB cap (%.1f%% • %s)",
                                                usedMb,
                                                limitGb,
                                                quota.usagePercent,
                                                quota.alertLevel.uppercase(Locale.US)
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = alertTint,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Class A: ${quota.classAOps}/${quota.classALimit} • Class B: ${quota.classBOps}/${quota.classBLimit} • \$0 Egress",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Text(
                                            text = r2UsageError ?: vString(R.string.r2_worker_not_configured),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (adminAccess.canAccess(ModeratorSpecialty.SETTINGS) || adminAccess.canAccess(ModeratorSpecialty.USERS) || adminAccess.isSuperAdmin) {
                            item {
                                val seededUsersCount = remember(users) {
                                    users.count {
                                        it.seedTag == com.example.data.remote.DemoContentCatalog.SEED_TAG ||
                                            it.userId.startsWith(com.example.data.remote.DemoContentCatalog.SEED_USER_PREFIX)
                                    }
                                }
                                val seededVideosCount = remember(videos) {
                                    videos.count {
                                        it.seedTag == com.example.data.remote.DemoContentCatalog.SEED_TAG ||
                                            it.id.startsWith(com.example.data.remote.DemoContentCatalog.SEED_VIDEO_PREFIX)
                                    }
                                }
                                AdminDemoSeederSection(
                                    isBusy = isDemoSeedBusy,
                                    lastSummary = lastDemoSeedSummary,
                                    currentSeededUsersCount = seededUsersCount,
                                    currentSeededVideosCount = seededVideosCount,
                                    enabled = adminAccess.canAccess(ModeratorSpecialty.SETTINGS) || adminAccess.canAccess(ModeratorSpecialty.USERS) || adminAccess.isSuperAdmin,
                                    onSeedDemoData = { cats, perCat, includeUsersFlag ->
                                        viewModel.adminSeedDemoContent(
                                            selectedCategories = cats,
                                            videosPerCategory = perCat,
                                            includeUsers = includeUsersFlag
                                        )
                                    },
                                    onClearDemoData = {
                                        viewModel.adminClearDemoContent()
                                    }
                                )
                            }
                        }

                        if (activeLives.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Active Live Broadcasts",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(activeLives, key = { it.id }) { stream ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.LiveTv, contentDescription = null, tint = VyoraTheme.tokens.tertiary)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(stream.title, style = MaterialTheme.typography.titleSmall)
                                            Text("@${stream.hostUsername} • ${stream.viewerCount} viewers", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Button(
                                            onClick = { viewModel.adminEndLiveStream(stream.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonError)
                                        ) {
                                            Text(vString(R.string.end_live_btn))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "users" -> {
                    val filteredUsers = remember(users, userSearch) {
                        val q = userSearch.trim().lowercase().removePrefix("@")
                        if (q.isEmpty()) users else users.filter {
                            it.username.lowercase().contains(q) ||
                                it.displayName.lowercase().contains(q) ||
                                it.userId.lowercase().contains(q)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = userSearch,
                                onValueChange = { userSearch = it },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                label = { Text("Search users by name or UID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        items(filteredUsers, key = { it.userId }) { user ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        VyoraAvatar(
                                            avatarUrl = user.avatarUrl,
                                            name = user.displayName,
                                            size = 44.dp,
                                            onClick = { onOpenUserProfile(user.userId) }
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Text(
                                                    text = user.displayName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (user.isVerified) {
                                                    VerifiedBlueBadge(size = 16.dp)
                                                }
                                            }
                                            Text("@${user.username} • ${user.followersCount} followers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = AmberGold.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "V${VyoraRankDefaults.normalizeRank(user.vyoraRank)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AmberGold,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (user.isVerified) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = VerifiedBlue.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = vString(R.string.verified_status_chip),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = VerifiedBlue,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        if (user.isBanned) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = CrimsonError.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "BANNED",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CrimsonError,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { grantTargetUser = user },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.Stars, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberGold)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Grant Pts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.adminSetUserVerified(user.userId, !user.isVerified) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_toggle_verify_${user.userId}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Verified,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (user.isVerified) MaterialTheme.colorScheme.onSurfaceVariant else VerifiedBlue
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (user.isVerified) vString(R.string.admin_unverify_user_btn) else vString(R.string.admin_verify_user_btn),
                                                color = if (user.isVerified) MaterialTheme.colorScheme.onSurface else VerifiedBlue,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (user.userId != viewModel.currentUserId) {
                                            Button(
                                                onClick = { viewModel.adminSetUserBanned(user.userId, !user.isBanned) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (user.isBanned) EmeraldLive else CrimsonError
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = if (user.isBanned) vString(R.string.unban_user) else vString(R.string.ban_user),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { rankTargetUser = user },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_set_rank_${user.userId}")
                                    ) {
                                        Icon(Icons.Filled.Stars, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberGold)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = vString(R.string.admin_set_rank_btn, VyoraRankDefaults.normalizeRank(user.vyoraRank))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                "reports" -> {
                    var reportFilter by remember { mutableStateOf("all") }
                    val filteredReports = remember(reports, reportFilter) {
                        when (reportFilter) {
                            "pending" -> reports.filter { it.status.equals("pending", ignoreCase = true) }
                            "comment" -> reports.filter { it.targetType.trim().equals("comment", ignoreCase = true) }
                            "video" -> reports.filter { it.targetType.trim().equals("video", ignoreCase = true) }
                            else -> reports
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(
                                text = "Moderation Reports (${filteredReports.size}/${reports.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        item {
                            val pendingCount = reports.count { it.status.equals("pending", ignoreCase = true) }
                            val commentCount = reports.count { it.targetType.trim().equals("comment", ignoreCase = true) }
                            val videoCount = reports.count { it.targetType.trim().equals("video", ignoreCase = true) }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item {
                                    FilterChip(
                                        selected = reportFilter == "all",
                                        onClick = { reportFilter = "all" },
                                        label = { Text("${vString(R.string.admin_reports_filter_all)} (${reports.size})") },
                                        modifier = Modifier.testTag("reports_filter_all")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = reportFilter == "pending",
                                        onClick = { reportFilter = "pending" },
                                        label = { Text("${vString(R.string.admin_reports_filter_pending)} ($pendingCount)") },
                                        modifier = Modifier.testTag("reports_filter_pending")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = reportFilter == "comment",
                                        onClick = { reportFilter = "comment" },
                                        label = { Text("${vString(R.string.admin_reports_filter_comments)} ($commentCount)") },
                                        modifier = Modifier.testTag("reports_filter_comments")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = reportFilter == "video",
                                        onClick = { reportFilter = "video" },
                                        label = { Text("${vString(R.string.admin_reports_filter_videos)} ($videoCount)") },
                                        modifier = Modifier.testTag("reports_filter_videos")
                                    )
                                }
                            }
                        }
                        if (filteredReports.isEmpty()) {
                            item {
                                Text(
                                    text = "No moderation reports matching filter.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(filteredReports, key = { it.id }) { rep ->
                                val isCommentReport = rep.targetType.trim().equals("comment", ignoreCase = true)
                                val reportVideoId = remember(rep) {
                                    FeedInteractionReducer.extractReportTargetVideoId(rep)
                                }
                                val fetchedComment by produceState<VideoComment?>(
                                    initialValue = null,
                                    key1 = rep.id,
                                    key2 = reportVideoId,
                                    key3 = rep.targetId
                                ) {
                                    if (isCommentReport && rep.commentText.isBlank() && reportVideoId.isNotBlank() && rep.targetId.isNotBlank()) {
                                        value = viewModel.fetchReportedComment(reportVideoId, rep.targetId)
                                    }
                                }
                                val resolvedCommentText = rep.commentText.ifBlank { fetchedComment?.text.orEmpty() }
                                val resolvedCommentAuthor = rep.targetUsername.ifBlank { fetchedComment?.username.orEmpty() }
                                val resolvedCommentAuthorUid = rep.targetUserId.ifBlank { fetchedComment?.userId.orEmpty() }

                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_report_card_${rep.id}")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                if (isCommentReport) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = CrimsonError.copy(alpha = 0.14f)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(Icons.Filled.Flag, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(13.dp))
                                                            Text(
                                                                text = vString(R.string.admin_reported_comment_badge),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = CrimsonError,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = if (isCommentReport) rep.reason else "${rep.targetType.uppercase()} • ${rep.reason}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = rep.status.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = when (rep.status.lowercase()) {
                                                    "approved" -> EmeraldLive
                                                    "dismissed" -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    else -> AmberGold
                                                }
                                            )
                                        }

                                        if (isCommentReport) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.28f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    if (resolvedCommentAuthor.isNotBlank()) {
                                                        Text(
                                                            text = "${vString(R.string.admin_comment_author_label)}: @$resolvedCommentAuthor",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = VyoraTheme.tokens.secondary,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                    if (resolvedCommentText.isNotBlank()) {
                                                        Text(
                                                            text = "\"$resolvedCommentText\"",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    } else if (fetchedComment == null && rep.status != "pending") {
                                                        Text(
                                                            text = vString(R.string.admin_comment_already_removed),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        val cleanDetails = rep.details.replace(Regex("^\\[video:[a-zA-Z0-9_-]+]\\s*"), "").trim()
                                        if (cleanDetails.isNotBlank()) {
                                            Text(cleanDetails, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Text("Target ID: ${rep.targetId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                                        val isVideoWatchable = reportVideoId.isNotEmpty()
                                        val isInlinePlayingThisReport = isVideoWatchable &&
                                            inlineReportedReportId == rep.id &&
                                            inlineReportedVideo != null
                                        if (isLoadingReportedVideo && inlineReportedReportId == rep.id) {
                                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (isVideoWatchable) {
                                                Button(
                                                    onClick = { viewModel.openReportedVideoPreview(reportVideoId, rep.id) },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = VyoraTheme.tokens.primary,
                                                        contentColor = VyoraTheme.tokens.onPrimary
                                                    ),
                                                    modifier = Modifier.testTag("watch_reported_video_${rep.id}")
                                                ) {
                                                    Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = VyoraTheme.tokens.secondary, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(vString(R.string.admin_watch_reported_video_btn), color = VyoraTheme.tokens.onPrimary)
                                                }
                                            }
                                            if (isCommentReport) {
                                                Button(
                                                    onClick = { viewModel.adminDeleteReportedComment(rep) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                                                    modifier = Modifier.testTag("delete_reported_comment_${rep.id}")
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(vString(R.string.admin_delete_reported_comment))
                                                }
                                                if (resolvedCommentAuthorUid.isNotBlank() &&
                                                    resolvedCommentAuthorUid != viewModel.currentUserId &&
                                                    adminAccess.canAccess(ModeratorSpecialty.USERS)
                                                ) {
                                                    OutlinedButton(
                                                        onClick = { viewModel.adminSetUserBanned(resolvedCommentAuthorUid, true) },
                                                        modifier = Modifier.testTag("ban_reported_comment_author_${rep.id}")
                                                    ) {
                                                        Icon(Icons.Filled.Block, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(vString(R.string.admin_ban_comment_author), color = CrimsonError)
                                                    }
                                                }
                                            } else if (isVideoWatchable) {
                                                Button(
                                                    onClick = {
                                                        viewModel.closeInlineReportedVideo()
                                                        viewModel.adminRemoveVideo(reportVideoId)
                                                        viewModel.adminResolveReport(rep.id, "approved")
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError)
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(vString(R.string.remove_content))
                                                }
                                            }
                                        }
                                        if (isInlinePlayingThisReport) {
                                            val previewVideo = inlineReportedVideo!!
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = Color(0xFF0A0A12),
                                                tonalElevation = 4.dp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp)
                                                    .testTag("inline_reported_video_player_${rep.id}")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "@${previewVideo.creatorUsername.ifBlank { previewVideo.userId.take(8) }} • ${formatCompactCount(previewVideo.viewsCount)} views",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = Color.White,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            IconButton(
                                                                onClick = { viewModel.openReportedVideoPreview(previewVideo.id, rep.id) },
                                                                modifier = Modifier.testTag("expand_reported_video_${rep.id}")
                                                            ) {
                                                                Icon(
                                                                    Icons.Filled.OpenInFull,
                                                                    contentDescription = vString(R.string.admin_expand_video_player_btn),
                                                                    tint = VyoraTheme.tokens.secondary,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                            IconButton(onClick = { viewModel.closeInlineReportedVideo() }) {
                                                                Icon(
                                                                    Icons.Filled.Close,
                                                                    contentDescription = vString(R.string.admin_hide_video_player_btn),
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    if (previewVideo.videoUrl.isNotBlank()) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(300.dp)
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(Color.Black)
                                                        ) {
                                                            StandaloneVideoPlayer(
                                                                videoUrl = previewVideo.videoUrl,
                                                                useController = true,
                                                                loop = true,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                        }
                                                    } else {
                                                        Text(
                                                            text = vString(R.string.report_video_missing_url),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = CrimsonError
                                                        )
                                                    }
                                                    if (previewVideo.caption.isNotBlank()) {
                                                        Text(
                                                            text = previewVideo.caption,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = Color.White.copy(alpha = 0.88f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { viewModel.adminResolveReport(rep.id, "approved") }) {
                                                Text(vString(R.string.approve))
                                            }
                                            TextButton(onClick = { viewModel.adminResolveReport(rep.id, "dismissed") }) {
                                                Text(vString(R.string.dismiss))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Recent Active Videos (${videos.count { it.status == "active" }})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(videos.filter { it.status == "active" }.take(25), key = { it.id }) { vid ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(vid.caption.ifBlank { vid.id }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("@${vid.creatorUsername} • ${formatCompactCount(vid.viewsCount)} views", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { viewModel.openReportedVideoPreview(vid.id) }) {
                                        Icon(Icons.Filled.PlayCircle, contentDescription = vString(R.string.admin_watch_reported_video_btn), tint = VyoraTheme.tokens.secondary)
                                    }
                                    IconButton(onClick = { viewModel.adminRemoveVideo(vid.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = vString(R.string.remove_content), tint = CrimsonError)
                                    }
                                }
                            }
                        }
                    }
                }

                "finance" -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = vString(R.string.admin_topups_section),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (adminTopUps.isEmpty()) {
                            item {
                                Text(
                                    text = "No wallet top-up requests yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(adminTopUps, key = { "adm_tu_${it.id}" }) { req ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = String.format(Locale.US, "%.0f EGP (+%d pts • $%.2f)", req.amountEgp, req.pointsRequested, req.amountUsd),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = req.status.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when (req.status) {
                                                    "approved" -> EmeraldLive
                                                    "rejected" -> CrimsonError
                                                    else -> AmberGold
                                                }
                                            )
                                        }
                                        Text("${req.method} • Ref: ${req.senderReference}", style = MaterialTheme.typography.bodyMedium)
                                        if (req.webhookVerified) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = EmeraldLive.copy(alpha = 0.16f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Icons.Filled.Verified, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(14.dp))
                                                    Text(
                                                        text = "${vString(R.string.wallet_gateway_webhook_badge)} • ${req.gatewayProvider.uppercase()} ${req.gatewayTransactionId}".trim(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = EmeraldLive,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                        Text("@${req.username.ifBlank { req.userId }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (req.status == "pending") {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = { viewModel.adminReviewTopUpRequest(req.id, approve = true) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("admin_approve_topup_${req.id}")
                                                ) {
                                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(vString(R.string.approve))
                                                }
                                                Button(
                                                    onClick = { viewModel.adminReviewTopUpRequest(req.id, approve = false) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("admin_reject_topup_${req.id}")
                                                ) {
                                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(vString(R.string.reject))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = vString(R.string.admin_withdrawals),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (withdrawals.isEmpty()) {
                            item {
                                VyoraEmptyState(
                                    icon = Icons.Filled.AdminPanelSettings,
                                    title = vString(R.string.admin_withdrawals),
                                    subtitle = "No withdrawal requests found."
                                )
                            }
                        } else {
                            items(withdrawals, key = { it.id }) { req ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = String.format(Locale.US, "$%.2f (%s)", req.amountUsd, req.method),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = req.status.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when (req.status) {
                                                    "approved" -> EmeraldLive
                                                    "rejected" -> CrimsonError
                                                    else -> AmberGold
                                                }
                                            )
                                        }
                                        Text("Account: ${req.accountDetails}", style = MaterialTheme.typography.bodyMedium)
                                        Text("User UID: ${req.userId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (req.status == "pending") {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = { viewModel.adminReviewWithdrawal(req, approve = true) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(vString(R.string.approve))
                                                }
                                                Button(
                                                    onClick = { viewModel.adminReviewWithdrawal(req, approve = false) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(vString(R.string.reject))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "settings" -> {
                    val context = LocalContext.current
                    val clipboard = LocalClipboardManager.current
                    val invalidUrlMsg = vString(R.string.admin_apk_url_invalid)
                    val selectSpecialtyErrMsg = vString(R.string.admin_select_specialty_error)
                    val canEditSettings = adminAccess.canAccess(ModeratorSpecialty.SETTINGS)

                    var pointValue by remember(settings.pointValueUsd) { mutableStateOf(settings.pointValueUsd.toString()) }
                    var usdToEgpRateInput by remember(settings.usdToEgpRate) { mutableStateOf(settings.usdToEgpRate.toString()) }
                    var minWithdraw by remember(settings.minWithdrawalUsd) { mutableStateOf(settings.minWithdrawalUsd.toString()) }
                    var maxDuration by remember(settings.maxVideoDurationSec) { mutableStateOf(settings.maxVideoDurationSec.toString()) }
                    var hostShareFloat by remember(settings.hostGiftSharePercent) { mutableFloatStateOf(settings.hostGiftSharePercent.toFloat()) }
                    var verificationFeeInput by remember(settings.verificationFeePoints) { mutableStateOf(settings.verificationFeePoints.toString()) }
                    var vodafoneCashInput by remember(settings.vodafoneCashNumber) { mutableStateOf(settings.vodafoneCashNumber) }
                    var instaPayHandleInput by remember(settings.instaPayHandle) { mutableStateOf(settings.instaPayHandle) }
                    var instaPayLinkInput by remember(settings.instaPayPaymentLink) { mutableStateOf(settings.instaPayPaymentLink) }
                    var autoGatewayInput by remember(settings.autoPaymentGatewayUrl) { mutableStateOf(settings.autoPaymentGatewayUrl) }
                    var gatewayEnabled by remember(settings.paymentGatewayEnabled) { mutableStateOf(settings.paymentGatewayEnabled) }
                    var gatewayProvider by remember(settings.paymentGatewayProvider) { mutableStateOf(settings.paymentGatewayProvider.ifBlank { "paymob" }) }
                    var gatewayWorkerUrl by remember(settings.paymentGatewayWorkerBaseUrl, settings.r2SignerBaseUrl) {
                        mutableStateOf(settings.paymentGatewayWorkerBaseUrl.ifBlank { settings.r2SignerBaseUrl })
                    }
                    var gatewayMerchantId by remember(settings.gatewayMerchantId) { mutableStateOf(settings.gatewayMerchantId) }
                    var gatewayPublicKey by remember(settings.gatewayPublicKey) { mutableStateOf(settings.gatewayPublicKey) }
                    var gatewayCardId by remember(settings.gatewayCardIntegrationId) { mutableStateOf(settings.gatewayCardIntegrationId) }
                    var gatewayWalletId by remember(settings.gatewayWalletIntegrationId) { mutableStateOf(settings.gatewayWalletIntegrationId) }
                    var gatewaySettlementAccount by remember(settings.gatewaySettlementAccount) { mutableStateOf(settings.gatewaySettlementAccount) }
                    var gatewaySettlementWallet by remember(settings.gatewaySettlementWallet) { mutableStateOf(settings.gatewaySettlementWallet) }
                    var showGatewaySecretsDialog by remember { mutableStateOf(false) }
                    var showPaymentConfirmDialog by remember { mutableStateOf(false) }
                    var rewardsEnabled by remember(settings.rewardsEnabled) { mutableStateOf(settings.rewardsEnabled) }

                    var watchWheelEnabled by remember(settings.watchWheelEnabled) { mutableStateOf(settings.watchWheelEnabled) }
                    var watchWheelCycleSec by remember(settings.watchWheelCycleSec) { mutableStateOf(settings.watchWheelCycleSec.toString()) }
                    var watchWheelPoints by remember(settings.watchWheelPointsPerCycle) { mutableStateOf(settings.watchWheelPointsPerCycle.toString()) }
                    var watchWheelDailyCap by remember(settings.watchWheelDailyCapCycles) { mutableStateOf(settings.watchWheelDailyCapCycles.toString()) }
                    var r2SignerUrl by remember(settings.r2SignerBaseUrl) { mutableStateOf(settings.r2SignerBaseUrl) }
                    var cloudinaryCloudName by remember(settings.cloudinaryCloudName) { mutableStateOf(settings.cloudinaryCloudName) }
                    var cloudinaryPreset by remember(settings.cloudinaryUploadPreset) { mutableStateOf(settings.cloudinaryUploadPreset) }
                    var selectedStorageTab by remember(settings.storageBackend, settings.r2SignerBaseUrl) {
                        mutableStateOf(
                            if (settings.storageBackend == "worker_s3" && settings.cloudinaryCloudName.isBlank()) "worker_s3"
                            else "cloudinary"
                        )
                    }
                    var apkDownloadUrlInput by remember(settings.apkDownloadUrl) {
                        mutableStateOf(settings.resolvedApkDownloadUrl())
                    }
                    var latestVersionInput by remember(settings.appLatestVersion) {
                        mutableStateOf(settings.resolvedAppLatestVersion())
                    }
                    var minSupportedVersionInput by remember(settings.appMinSupportedVersion) {
                        mutableStateOf(settings.resolvedMinSupportedVersion())
                    }
                    var apkPromptEnabled by remember(settings.appUpdatePromptEnabled) {
                        mutableStateOf(settings.appUpdatePromptEnabled)
                    }
                    var apkForceMandatory by remember(settings.appUpdateForceMandatory) {
                        mutableStateOf(settings.appUpdateForceMandatory)
                    }
                    var apkUpdateMessageInput by remember(settings.appUpdateMessage) {
                        mutableStateOf(settings.appUpdateMessage)
                    }
                    var autoFailoverEnabled by remember(settings.autoFailoverEnabled) {
                        mutableStateOf(settings.autoFailoverEnabled)
                    }
                    var showAddPoolDialog by remember { mutableStateOf(false) }
                    var editingStoragePool by remember { mutableStateOf<com.example.data.model.CloudStoragePool?>(null) }
                    var editingRulePool by remember { mutableStateOf<com.example.data.model.CloudStoragePool?>(null) }

                    var newAdminUid by remember { mutableStateOf("") }
                    var newAdminEmail by remember { mutableStateOf("") }
                    var newAdminUsername by remember { mutableStateOf("") }
                    var newAdminDisplayName by remember { mutableStateOf("") }
                    var selectedRoleType by remember { mutableStateOf("moderator") }
                    var selectedSpecialties by remember {
                        mutableStateOf(setOf(ModeratorSpecialty.REPORTS, ModeratorSpecialty.USERS))
                    }

                    LaunchedEffect(settings.resolvedPaymentWorkerBaseUrl()) {
                        if (settings.resolvedPaymentWorkerBaseUrl().startsWith("https://")) {
                            viewModel.adminFetchGatewayConfigStatus()
                        }
                    }

                    LaunchedEffect(settings) {
                        pointValue = settings.pointValueUsd.toString()
                        usdToEgpRateInput = settings.usdToEgpRate.toString()
                        minWithdraw = settings.minWithdrawalUsd.toString()
                        maxDuration = settings.maxVideoDurationSec.toString()
                        hostShareFloat = settings.hostGiftSharePercent.toFloat()
                        verificationFeeInput = settings.verificationFeePoints.toString()
                        vodafoneCashInput = settings.vodafoneCashNumber
                        instaPayHandleInput = settings.instaPayHandle
                        instaPayLinkInput = settings.instaPayPaymentLink
                        autoGatewayInput = settings.autoPaymentGatewayUrl
                        gatewayEnabled = settings.paymentGatewayEnabled
                        gatewayProvider = settings.paymentGatewayProvider.ifBlank { "paymob" }
                        gatewayWorkerUrl = settings.paymentGatewayWorkerBaseUrl.ifBlank { settings.r2SignerBaseUrl }
                        gatewayMerchantId = settings.gatewayMerchantId
                        gatewayPublicKey = settings.gatewayPublicKey
                        gatewayCardId = settings.gatewayCardIntegrationId
                        gatewayWalletId = settings.gatewayWalletIntegrationId
                        gatewaySettlementAccount = settings.gatewaySettlementAccount
                        gatewaySettlementWallet = settings.gatewaySettlementWallet
                        rewardsEnabled = settings.rewardsEnabled
                        watchWheelEnabled = settings.watchWheelEnabled
                        watchWheelCycleSec = settings.watchWheelCycleSec.toString()
                        watchWheelPoints = settings.watchWheelPointsPerCycle.toString()
                        watchWheelDailyCap = settings.watchWheelDailyCapCycles.toString()
                        r2SignerUrl = settings.r2SignerBaseUrl
                        cloudinaryCloudName = settings.cloudinaryCloudName
                        cloudinaryPreset = settings.cloudinaryUploadPreset
                        selectedStorageTab = if (settings.storageBackend == "worker_s3") "worker_s3" else "cloudinary"
                        apkDownloadUrlInput = settings.resolvedApkDownloadUrl()
                        latestVersionInput = settings.resolvedAppLatestVersion()
                        minSupportedVersionInput = settings.resolvedMinSupportedVersion()
                        apkPromptEnabled = settings.appUpdatePromptEnabled
                        apkForceMandatory = settings.appUpdateForceMandatory
                        apkUpdateMessageInput = settings.appUpdateMessage
                    }

                    if (showGatewaySecretsDialog) {
                        var secretApiKey by remember { mutableStateOf("") }
                        var secretKeyInput by remember { mutableStateOf("") }
                        var hmacSecretInput by remember { mutableStateOf("") }
                        var saJsonInput by remember { mutableStateOf("") }

                        AlertDialog(
                            onDismissRequest = { showGatewaySecretsDialog = false },
                            title = { Text(vString(R.string.admin_gateway_secrets_title), fontWeight = FontWeight.Bold) },
                            text = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isGatewayBusy) {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                    OutlinedTextField(
                                        value = secretApiKey,
                                        onValueChange = { secretApiKey = it },
                                        label = { Text(vString(R.string.admin_gateway_api_key)) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = secretKeyInput,
                                        onValueChange = { secretKeyInput = it },
                                        label = { Text(vString(R.string.admin_gateway_secret_key)) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = hmacSecretInput,
                                        onValueChange = { hmacSecretInput = it },
                                        label = { Text(vString(R.string.admin_gateway_hmac_secret)) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = saJsonInput,
                                        onValueChange = { saJsonInput = it },
                                        label = { Text(vString(R.string.admin_gateway_sa_json)) },
                                        minLines = 3,
                                        maxLines = 6,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            },
                            confirmButton = {
                                Button(
                                    enabled = !isGatewayBusy && (
                                        secretApiKey.isNotBlank() ||
                                            secretKeyInput.isNotBlank() ||
                                            hmacSecretInput.isNotBlank() ||
                                            saJsonInput.isNotBlank()
                                        ),
                                    onClick = {
                                        viewModel.adminSyncGatewaySecretsAndWebhook(
                                            workerBaseUrl = gatewayWorkerUrl,
                                            provider = gatewayProvider,
                                            merchantId = gatewayMerchantId,
                                            publicKey = gatewayPublicKey,
                                            cardIntegrationId = gatewayCardId,
                                            walletIntegrationId = gatewayWalletId,
                                            apiKey = secretApiKey,
                                            secretKey = secretKeyInput,
                                            hmacSecret = hmacSecretInput,
                                            serviceAccountJson = saJsonInput
                                        ) {
                                            showGatewaySecretsDialog = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black)
                                ) {
                                    Text(vString(R.string.save_changes), fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showGatewaySecretsDialog = false }) {
                                    Text(vString(R.string.cancel_action))
                                }
                            }
                        )
                    }

                    if (showPaymentConfirmDialog) {
                        val summaryLines = buildList {
                            if (vodafoneCashInput.isNotBlank()) add("• Vodafone Cash: ${vodafoneCashInput.trim()}")
                            if (instaPayHandleInput.isNotBlank()) add("• InstaPay: ${instaPayHandleInput.trim()}")
                            if (instaPayLinkInput.isNotBlank()) add("• InstaPay Link: ${instaPayLinkInput.trim()}")
                            if (autoGatewayInput.isNotBlank()) add("• Auto Gateway URL: ${autoGatewayInput.trim()}")
                            add("• Approved Gateway: ${gatewayProvider.uppercase()} (${if (gatewayEnabled) "ON" else "OFF"})")
                            if (gatewaySettlementAccount.isNotBlank()) add("• Settlement Account: ${gatewaySettlementAccount.trim()}")
                            if (gatewaySettlementWallet.isNotBlank()) add("• Settlement Wallet: ${gatewaySettlementWallet.trim()}")
                        }.ifEmpty { listOf("• Clear payment details") }.joinToString("\n")

                        AlertDialog(
                            onDismissRequest = { showPaymentConfirmDialog = false },
                            title = { Text(vString(R.string.admin_payment_confirm_title), fontWeight = FontWeight.Bold) },
                            text = { Text(vString(R.string.admin_payment_confirm_body, summaryLines)) },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        viewModel.adminSaveGatewayAndPaymentSettings(
                                            vodafoneCashNumber = vodafoneCashInput,
                                            instaPayHandle = instaPayHandleInput,
                                            instaPayPaymentLink = instaPayLinkInput,
                                            autoPaymentGatewayUrl = autoGatewayInput,
                                            paymentGatewayProvider = gatewayProvider,
                                            paymentGatewayEnabled = gatewayEnabled,
                                            paymentGatewayWorkerBaseUrl = gatewayWorkerUrl,
                                            gatewayMerchantId = gatewayMerchantId,
                                            gatewayPublicKey = gatewayPublicKey,
                                            gatewayCardIntegrationId = gatewayCardId,
                                            gatewayWalletIntegrationId = gatewayWalletId,
                                            gatewaySettlementAccount = gatewaySettlementAccount,
                                            gatewaySettlementWallet = gatewaySettlementWallet
                                        )
                                        showPaymentConfirmDialog = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                    modifier = Modifier.testTag("admin_payment_confirm_btn")
                                ) {
                                    Text(vString(R.string.confirm_action), fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = { showPaymentConfirmDialog = false },
                                    modifier = Modifier.testTag("admin_payment_cancel_btn")
                                ) {
                                    Text(vString(R.string.cancel_action))
                                }
                            },
                            modifier = Modifier.testTag("admin_payment_confirm_dialog")
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (canEditSettings) {
                            item {
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Security,
                                                    contentDescription = null,
                                                    tint = EmeraldLive,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = vString(R.string.admin_safety_filter_title),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Text(
                                                text = vString(R.string.admin_safety_filter_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = VyoraTheme.tokens.secondary.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = vString(R.string.admin_safety_filter_swimwear_badge),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = VyoraTheme.tokens.secondary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = settings.contentSafetyFilterEnabled,
                                            onCheckedChange = { checked ->
                                                viewModel.adminUpdateContentSafetyFilter(
                                                    enabled = checked,
                                                    allowSwimwear = true
                                                )
                                            },
                                            modifier = Modifier.testTag("admin_content_safety_filter_switch")
                                        )
                                    }
                                }
                            }

                            item {
                                val hasAnyPaymentData = vodafoneCashInput.isNotBlank() ||
                                    instaPayHandleInput.isNotBlank() ||
                                    instaPayLinkInput.isNotBlank() ||
                                    autoGatewayInput.isNotBlank() ||
                                    gatewayEnabled ||
                                    gatewayWorkerUrl.isNotBlank() ||
                                    gatewayMerchantId.isNotBlank() ||
                                    gatewaySettlementAccount.isNotBlank() ||
                                    gatewaySettlementWallet.isNotBlank()
                                val savedHasAnyPaymentData = settings.vodafoneCashNumber.isNotBlank() ||
                                    settings.instaPayHandle.isNotBlank() ||
                                    settings.instaPayPaymentLink.isNotBlank() ||
                                    settings.autoPaymentGatewayUrl.isNotBlank() ||
                                    settings.paymentGatewayEnabled ||
                                    settings.paymentGatewayWorkerBaseUrl.isNotBlank() ||
                                    settings.gatewayMerchantId.isNotBlank() ||
                                    settings.gatewaySettlementAccount.isNotBlank() ||
                                    settings.gatewaySettlementWallet.isNotBlank()
                                val isPaymentModified = vodafoneCashInput.trim() != settings.vodafoneCashNumber.trim() ||
                                    instaPayHandleInput.trim() != settings.instaPayHandle.trim() ||
                                    instaPayLinkInput.trim() != settings.instaPayPaymentLink.trim() ||
                                    autoGatewayInput.trim() != settings.autoPaymentGatewayUrl.trim() ||
                                    gatewayEnabled != settings.paymentGatewayEnabled ||
                                    gatewayProvider != settings.paymentGatewayProvider.ifBlank { "paymob" } ||
                                    gatewayWorkerUrl.trim() != settings.paymentGatewayWorkerBaseUrl.ifBlank { settings.r2SignerBaseUrl }.trim() ||
                                    gatewayMerchantId.trim() != settings.gatewayMerchantId.trim() ||
                                    gatewayPublicKey.trim() != settings.gatewayPublicKey.trim() ||
                                    gatewayCardId.trim() != settings.gatewayCardIntegrationId.trim() ||
                                    gatewayWalletId.trim() != settings.gatewayWalletIntegrationId.trim() ||
                                    gatewaySettlementAccount.trim() != settings.gatewaySettlementAccount.trim() ||
                                    gatewaySettlementWallet.trim() != settings.gatewaySettlementWallet.trim()
                                val canSavePayment = isPaymentModified && (hasAnyPaymentData || savedHasAnyPaymentData)

                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.Payment, contentDescription = null, tint = EmeraldLive)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = vString(R.string.admin_payment_data_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = vString(R.string.admin_payment_data_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedTextField(
                                            value = vodafoneCashInput,
                                            onValueChange = { vodafoneCashInput = it },
                                            label = { Text(vString(R.string.admin_vfc_number)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_vfc_number_input")
                                        )
                                        OutlinedTextField(
                                            value = instaPayHandleInput,
                                            onValueChange = { instaPayHandleInput = it },
                                            label = { Text(vString(R.string.admin_instapay_handle)) },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_instapay_handle_input")
                                        )
                                        OutlinedTextField(
                                            value = instaPayLinkInput,
                                            onValueChange = { instaPayLinkInput = it },
                                            label = { Text(vString(R.string.admin_instapay_link)) },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_instapay_link_input")
                                        )
                                        OutlinedTextField(
                                            value = autoGatewayInput,
                                            onValueChange = { autoGatewayInput = it },
                                            label = { Text(vString(R.string.admin_auto_gateway_url)) },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_auto_gateway_input")
                                        )

                                        // Programmatic Approved Payment Gateway + Webhooks Section
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.Filled.Lock, contentDescription = null, tint = VyoraTheme.tokens.secondary, modifier = Modifier.size(18.dp))
                                                    Text(
                                                        text = vString(R.string.admin_gateway_section_title),
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = VyoraTheme.tokens.secondary
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = vString(R.string.admin_gateway_enable),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Switch(
                                                        checked = gatewayEnabled,
                                                        onCheckedChange = { gatewayEnabled = it },
                                                        modifier = Modifier.testTag("admin_gateway_enabled_switch")
                                                    )
                                                }
                                                Text(
                                                    text = vString(R.string.admin_gateway_provider),
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    items(listOf("paymob" to "Paymob", "kashier" to "Kashier", "stripe" to "Stripe")) { (key, title) ->
                                                        FilterChip(
                                                            selected = gatewayProvider == key,
                                                            onClick = { gatewayProvider = key },
                                                            label = { Text(title) },
                                                            modifier = Modifier.testTag("admin_gateway_provider_$key")
                                                        )
                                                    }
                                                }
                                                OutlinedTextField(
                                                    value = gatewayWorkerUrl,
                                                    onValueChange = { gatewayWorkerUrl = it },
                                                    label = { Text(vString(R.string.admin_gateway_worker_url)) },
                                                    singleLine = true,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("admin_gateway_worker_url_input")
                                                )
                                                OutlinedTextField(
                                                    value = gatewayMerchantId,
                                                    onValueChange = { gatewayMerchantId = it },
                                                    label = { Text(vString(R.string.admin_gateway_merchant_id)) },
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                OutlinedTextField(
                                                    value = gatewayPublicKey,
                                                    onValueChange = { gatewayPublicKey = it },
                                                    label = { Text(vString(R.string.admin_gateway_public_key)) },
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                if (gatewayProvider == "paymob") {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        OutlinedTextField(
                                                            value = gatewayCardId,
                                                            onValueChange = { gatewayCardId = it },
                                                            label = { Text(vString(R.string.admin_gateway_card_id)) },
                                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                            singleLine = true,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        OutlinedTextField(
                                                            value = gatewayWalletId,
                                                            onValueChange = { gatewayWalletId = it },
                                                            label = { Text(vString(R.string.admin_gateway_wallet_id)) },
                                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                            singleLine = true,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                                OutlinedTextField(
                                                    value = gatewaySettlementAccount,
                                                    onValueChange = { gatewaySettlementAccount = it },
                                                    label = { Text(vString(R.string.admin_gateway_settlement_account)) },
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                OutlinedTextField(
                                                    value = gatewaySettlementWallet,
                                                    onValueChange = { gatewaySettlementWallet = it },
                                                    label = { Text(vString(R.string.admin_gateway_settlement_wallet)) },
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )

                                                val cleanBase = gatewayWorkerUrl.trim().trimEnd('/')
                                                if (cleanBase.startsWith("https://")) {
                                                    val webhookUrl = "$cleanBase/v1/payments/webhook/$gatewayProvider"
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = MaterialTheme.colorScheme.surface,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(10.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = vString(R.string.admin_gateway_webhook_url_label),
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                                Text(
                                                                    text = webhookUrl,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = VyoraTheme.tokens.secondary,
                                                                    maxLines = 2
                                                                )
                                                            }
                                                            IconButton(onClick = {
                                                                clipboard.setText(AnnotatedString(webhookUrl))
                                                                viewModel.showToast(context.getString(R.string.wallet_topup_copied))
                                                            }) {
                                                                Icon(Icons.Filled.ContentCopy, contentDescription = vString(R.string.wallet_topup_copy), tint = VyoraTheme.tokens.secondary)
                                                            }
                                                        }
                                                    }
                                                }

                                                val isSecretsReady = gatewayConfigStatus?.readyForAutoWebhooks ?: settings.gatewaySecretsConfigured
                                                Text(
                                                    text = if (isSecretsReady) vString(R.string.admin_gateway_secrets_ready) else vString(R.string.admin_gateway_secrets_missing),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (isSecretsReady) EmeraldLive else AmberGold,
                                                    fontWeight = FontWeight.SemiBold
                                                )

                                                OutlinedButton(
                                                    onClick = { showGatewaySecretsDialog = true },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("admin_gateway_secrets_btn")
                                                ) {
                                                    Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(vString(R.string.admin_gateway_secrets_btn), fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                val linkTrim = instaPayLinkInput.trim()
                                                val gwTrim = autoGatewayInput.trim()
                                                val workerTrim = gatewayWorkerUrl.trim()
                                                if ((linkTrim.isNotEmpty() && !linkTrim.startsWith("https://")) ||
                                                    (gwTrim.isNotEmpty() && !gwTrim.startsWith("https://")) ||
                                                    (workerTrim.isNotEmpty() && !workerTrim.startsWith("https://"))
                                                ) {
                                                    viewModel.showToast(invalidUrlMsg)
                                                } else {
                                                    showPaymentConfirmDialog = true
                                                }
                                            },
                                            enabled = canSavePayment && !isGatewayBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("admin_save_payment_button")
                                        ) {
                                            Text(vString(R.string.admin_save_payment_btn), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            item {
                                val hostPct = hostShareFloat.toInt().coerceIn(0, 100)
                                val appPct = 100 - hostPct
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(vString(R.string.admin_economy_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        OutlinedTextField(
                                            value = pointValue,
                                            onValueChange = { pointValue = it },
                                            label = { Text("Point Value (USD)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = usdToEgpRateInput,
                                            onValueChange = { usdToEgpRateInput = it },
                                            label = { Text(vString(R.string.admin_usd_egp_rate)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = vString(R.string.admin_host_share_percent, hostPct, appPct),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = EmeraldLive,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Slider(
                                            value = hostShareFloat,
                                            onValueChange = { hostShareFloat = it },
                                            valueRange = 0f..100f
                                        )
                                        OutlinedTextField(
                                            value = minWithdraw,
                                            onValueChange = { minWithdraw = it },
                                            label = { Text("Minimum Withdrawal (USD)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = maxDuration,
                                            onValueChange = { maxDuration = it },
                                            label = { Text("Max Video Duration (sec)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = verificationFeeInput,
                                            onValueChange = { verificationFeeInput = it.filter { ch -> ch.isDigit() } },
                                            label = { Text(vString(R.string.admin_verification_fee_label)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_verification_fee_input")
                                        )
                                        val previewFeePts = verificationFeeInput.toLongOrNull()?.coerceIn(1L, 1_000_000L) ?: settings.verificationFeePoints
                                        val previewFeeUsd = Math.round(previewFeePts * (pointValue.toDoubleOrNull() ?: settings.pointValueUsd).coerceIn(0.0001, 1.0) * 100.0) / 100.0
                                        val previewFeeEgp = Math.round(previewFeeUsd * (usdToEgpRateInput.toDoubleOrNull() ?: settings.usdToEgpRate).coerceIn(1.0, 5000.0) * 100.0) / 100.0
                                        Text(
                                            text = vString(R.string.admin_verification_fee_preview, previewFeeEgp, previewFeeUsd),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = VerifiedBlue
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Creator View Rewards Enabled", style = MaterialTheme.typography.bodyLarge)
                                            Switch(checked = rewardsEnabled, onCheckedChange = { rewardsEnabled = it })
                                        }
                                        Button(
                                            onClick = {
                                                viewModel.adminSaveEconomyAndPayments(
                                                    pointValueUsd = pointValue.toDoubleOrNull() ?: 0.01,
                                                    usdToEgpRate = usdToEgpRateInput.toDoubleOrNull() ?: 50.0,
                                                    minWithdrawalUsd = minWithdraw.toDoubleOrNull() ?: 10.0,
                                                    hostGiftSharePercent = hostPct.toLong(),
                                                    verificationFeePoints = previewFeePts,
                                                    rewardsEnabled = rewardsEnabled,
                                                    maxVideoDurationSec = maxDuration.toLongOrNull() ?: 180L,
                                                    vodafoneCashNumber = vodafoneCashInput,
                                                    instaPayHandle = instaPayHandleInput,
                                                    instaPayPaymentLink = instaPayLinkInput,
                                                    autoPaymentGatewayUrl = autoGatewayInput
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_save_economy_button")
                                        ) {
                                            Text(vString(R.string.save_changes))
                                        }
                                    }
                                }
                            }

                            item {
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(
                                            text = vString(R.string.watch_wheel_admin_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = vString(R.string.watch_wheel_admin_toggle),
                                                style = MaterialTheme.typography.bodyLarge,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Switch(
                                                checked = watchWheelEnabled,
                                                onCheckedChange = { checked ->
                                                    watchWheelEnabled = checked
                                                    viewModel.adminUpdateWatchWheelSettings(
                                                        enabled = checked,
                                                        cycleSec = watchWheelCycleSec.toLongOrNull() ?: settings.watchWheelCycleSec,
                                                        pointsPerCycle = watchWheelPoints.toLongOrNull() ?: settings.watchWheelPointsPerCycle,
                                                        dailyCapCycles = watchWheelDailyCap.toLongOrNull() ?: settings.watchWheelDailyCapCycles
                                                    )
                                                },
                                                modifier = Modifier.testTag("admin_watch_wheel_switch")
                                            )
                                        }
                                        OutlinedTextField(
                                            value = watchWheelCycleSec,
                                            onValueChange = { watchWheelCycleSec = it },
                                            label = { Text(vString(R.string.watch_wheel_admin_cycle_sec)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = watchWheelPoints,
                                            onValueChange = { watchWheelPoints = it },
                                            label = { Text(vString(R.string.watch_wheel_admin_points)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = watchWheelDailyCap,
                                            onValueChange = { watchWheelDailyCap = it },
                                            label = { Text(vString(R.string.watch_wheel_admin_daily_cap)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = {
                                                viewModel.adminUpdateWatchWheelSettings(
                                                    enabled = watchWheelEnabled,
                                                    cycleSec = watchWheelCycleSec.toLongOrNull() ?: 30L,
                                                    pointsPerCycle = watchWheelPoints.toLongOrNull() ?: 5L,
                                                    dailyCapCycles = watchWheelDailyCap.toLongOrNull() ?: 60L
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = VyoraTheme.tokens.primary,
                                                contentColor = VyoraTheme.tokens.onPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_save_watch_wheel_button")
                                        ) {
                                            Text(vString(R.string.watch_wheel_admin_save))
                                        }
                                    }
                                }
                            }

                            item {
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = vString(R.string.r2_admin_monitor_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilterChip(
                                                selected = selectedStorageTab == "cloudinary",
                                                onClick = { selectedStorageTab = "cloudinary" },
                                                label = { Text(vString(R.string.storage_mode_cloudinary), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            FilterChip(
                                                selected = selectedStorageTab == "worker_s3",
                                                onClick = { selectedStorageTab = "worker_s3" },
                                                label = { Text(vString(R.string.storage_mode_worker_s3), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (selectedStorageTab == "cloudinary") {
                                            Text(
                                                text = vString(R.string.cloudinary_setup_hint),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            OutlinedTextField(
                                                value = cloudinaryCloudName,
                                                onValueChange = { cloudinaryCloudName = it },
                                                label = { Text(vString(R.string.cloudinary_cloud_name_label)) },
                                                placeholder = { Text("dxyz123abc") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("admin_cloudinary_cloud_name_input")
                                            )
                                            OutlinedTextField(
                                                value = cloudinaryPreset,
                                                onValueChange = { cloudinaryPreset = it },
                                                label = { Text(vString(R.string.cloudinary_upload_preset_label)) },
                                                placeholder = { Text("vyora_unsigned") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("admin_cloudinary_preset_input")
                                            )
                                            Button(
                                                onClick = { viewModel.adminUpdateCloudinaryConfig(cloudinaryCloudName, cloudinaryPreset) },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("admin_save_cloudinary_button")
                                            ) {
                                                Text(vString(R.string.cloudinary_save_button))
                                            }
                                        } else {
                                            OutlinedTextField(
                                                value = r2SignerUrl,
                                                onValueChange = { r2SignerUrl = it },
                                                label = { Text(vString(R.string.r2_admin_worker_url_label)) },
                                                placeholder = { Text("https://vyora-b2-signer.your-subdomain.workers.dev") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("admin_r2_worker_url_input")
                                            )
                                            Button(
                                                onClick = { viewModel.adminUpdateR2SignerBaseUrl(r2SignerUrl) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = VyoraTheme.tokens.secondary,
                                                    contentColor = VyoraTheme.tokens.onSecondary
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("admin_save_r2_url_button")
                                            ) {
                                                Text(vString(R.string.r2_admin_save_url))
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(6.dp))
                                        androidx.compose.material3.HorizontalDivider()

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = vString(R.string.storage_auto_failover_title),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = vString(R.string.storage_auto_failover_desc),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Switch(
                                                checked = autoFailoverEnabled,
                                                onCheckedChange = { checked ->
                                                    autoFailoverEnabled = checked
                                                    viewModel.adminSetAutoFailover(checked)
                                                },
                                                modifier = Modifier.testTag("admin_storage_auto_failover_switch")
                                            )
                                        }

                                        Text(
                                            text = vString(R.string.storage_pools_section_title, storagePools.size),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = VyoraTheme.tokens.secondary
                                        )

                                        if (storagePools.isEmpty()) {
                                            Text(
                                                text = vString(R.string.storage_pools_empty_hint),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            storagePools.forEach { pool ->
                                                val effUsed = pool.effectiveUsedBytes()
                                                val effCap = pool.effectiveCapacityBytes()
                                                val effRemaining = pool.remainingBytes()
                                                val effFiles = pool.effectiveFilesCount()
                                                val thresholdReached = pool.isThresholdReached()
                                                val liveSnapshot = backupHealthSnapshots[pool.id]
                                                val statusColor = when {
                                                    pool.status == "full" -> AmberGold
                                                    thresholdReached -> AmberGold
                                                    pool.status == "active" -> EmeraldLive
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("admin_storage_pool_${pool.id}")
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = pool.label.ifBlank { pool.provider },
                                                                    style = MaterialTheme.typography.labelLarge,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = "${pool.provider.uppercase()} • P${pool.priority} • $effFiles files • ${vString(R.string.storage_pool_threshold_badge, pool.normalizedAlertThresholdPercent())}",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            }
                                                            Column(
                                                                horizontalAlignment = Alignment.End,
                                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(8.dp),
                                                                    color = statusColor.copy(alpha = 0.2f)
                                                                ) {
                                                                    Text(
                                                                        text = pool.status.uppercase(),
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = statusColor,
                                                                        fontWeight = FontWeight.Bold,
                                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                                    )
                                                                }
                                                                if (thresholdReached && pool.status == "active") {
                                                                    Surface(
                                                                        shape = RoundedCornerShape(6.dp),
                                                                        color = AmberGold.copy(alpha = 0.2f)
                                                                    ) {
                                                                        Text(
                                                                            text = vString(R.string.storage_pool_threshold_reached_badge),
                                                                            style = MaterialTheme.typography.labelSmall,
                                                                            color = AmberGold,
                                                                            fontWeight = FontWeight.Bold,
                                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        LinearProgressIndicator(
                                                            progress = { pool.usageFraction() },
                                                            color = if (pool.status == "full" || thresholdReached) AmberGold else VyoraTheme.tokens.secondary,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(6.dp)
                                                        )
                                                        Text(
                                                            text = "${VideoCompressionReport.formatBytesCompact(effUsed)} / ${VideoCompressionReport.formatBytesCompact(effCap)} (${String.format(Locale.US, "%.1f", pool.usagePercent())}%)",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        if (pool.provider == "vyora_backup") {
                                                            Row(
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(6.dp),
                                                                    color = if (pool.credentialsEncrypted) {
                                                                        EmeraldLive.copy(alpha = 0.16f)
                                                                    } else {
                                                                        VyoraTheme.tokens.secondary.copy(alpha = 0.14f)
                                                                    }
                                                                ) {
                                                                    Text(
                                                                        text = if (pool.credentialsEncrypted) {
                                                                            vString(R.string.storage_vyora_encrypted_badge)
                                                                        } else {
                                                                            vString(R.string.storage_vyora_legacy_badge)
                                                                        },
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = if (pool.credentialsEncrypted) EmeraldLive else VyoraTheme.tokens.secondary,
                                                                        fontWeight = FontWeight.Bold,
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                    )
                                                                }
                                                                if (pool.maskedServiceUrl.isNotBlank()) {
                                                                    Text(
                                                                        text = pool.maskedServiceUrl,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                        modifier = Modifier.weight(1f, fill = false)
                                                                    )
                                                                }
                                                            }
                                                            if (pool.maskedApiKey.isNotBlank()) {
                                                                Text(
                                                                    text = "${vString(R.string.storage_vyora_security_key_label)}: ${pool.maskedApiKey}",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            }
                                                            if (liveSnapshot != null) {
                                                                if (liveSnapshot.reachable) {
                                                                    Text(
                                                                        text = vString(
                                                                            R.string.storage_backup_health_ok,
                                                                            liveSnapshot.latencyMs.toInt(),
                                                                            liveSnapshot.filesCount ?: effFiles.toInt()
                                                                        ),
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = EmeraldLive,
                                                                        fontWeight = FontWeight.SemiBold
                                                                    )
                                                                    Text(
                                                                        text = vString(
                                                                            R.string.storage_backup_health_stats,
                                                                            liveSnapshot.capacityBytes?.let { VideoCompressionReport.formatBytesCompact(it) }
                                                                                ?: VideoCompressionReport.formatBytesCompact(effCap),
                                                                            liveSnapshot.usedBytes?.let { VideoCompressionReport.formatBytesCompact(it) }
                                                                                ?: VideoCompressionReport.formatBytesCompact(effUsed),
                                                                            liveSnapshot.remainingBytes?.let { VideoCompressionReport.formatBytesCompact(it) }
                                                                                ?: VideoCompressionReport.formatBytesCompact(effRemaining)
                                                                        ),
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                    )
                                                                } else {
                                                                    Text(
                                                                        text = vString(
                                                                            R.string.storage_backup_health_error,
                                                                            liveSnapshot.httpStatus,
                                                                            liveSnapshot.error.ifBlank { "Unreachable" }
                                                                        ),
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = CrimsonError,
                                                                        fontWeight = FontWeight.SemiBold
                                                                    )
                                                                }
                                                            } else if (pool.lastHealthError.isNotBlank()) {
                                                                Text(
                                                                    text = pool.lastHealthError,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = CrimsonError
                                                                )
                                                            }
                                                        }
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            val nextStatus = if (pool.status == "active") "disabled" else "active"
                                                            OutlinedButton(
                                                                onClick = { viewModel.adminToggleStoragePool(pool.id, nextStatus) },
                                                                modifier = Modifier.weight(1f)
                                                            ) {
                                                                Text(
                                                                    text = if (pool.status == "active") {
                                                                        vString(R.string.storage_pool_pause_btn)
                                                                    } else {
                                                                        vString(R.string.storage_pool_activate_btn)
                                                                    },
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            OutlinedButton(
                                                                onClick = { editingRulePool = pool },
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .testTag("admin_edit_pool_rules_${pool.id}")
                                                            ) {
                                                                Text(
                                                                    text = vString(R.string.storage_pool_edit_rules_btn),
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            IconButton(
                                                                onClick = { editingStoragePool = pool },
                                                                modifier = Modifier.testTag("admin_edit_storage_pool_${pool.id}")
                                                            ) {
                                                                Icon(Icons.Filled.Edit, contentDescription = "Edit Pool", tint = VyoraTheme.tokens.secondary)
                                                            }
                                                            IconButton(
                                                                onClick = { viewModel.adminDeleteStoragePool(pool.id) },
                                                                modifier = Modifier.testTag("admin_delete_storage_pool_${pool.id}")
                                                            ) {
                                                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = CrimsonError)
                                                            }
                                                        }
                                                        if (pool.provider == "vyora_backup") {
                                                            OutlinedButton(
                                                                onClick = { viewModel.adminRefreshBackupPoolHealth(pool) },
                                                                enabled = !isRefreshingBackupHealth,
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .heightIn(min = 44.dp)
                                                                    .testTag("admin_refresh_backup_health_${pool.id}")
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Filled.Refresh,
                                                                    contentDescription = null,
                                                                    tint = VyoraTheme.tokens.secondary,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                                Spacer(modifier = Modifier.width(8.dp))
                                                                Text(
                                                                    text = if (isRefreshingBackupHealth) {
                                                                        vString(R.string.storage_pool_refreshing_btn)
                                                                    } else {
                                                                        vString(R.string.storage_pool_refresh_health_btn)
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = { showAddPoolDialog = true },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("admin_add_storage_pool_btn")
                                        ) {
                                            Icon(Icons.Filled.CloudQueue, contentDescription = null, tint = VyoraTheme.tokens.secondary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(vString(R.string.storage_pool_add_btn))
                                        }

                                        if (showAddPoolDialog) {
                                            AddFreeStoragePoolDialog(
                                                defaultPriority = (storagePools.maxOfOrNull { it.priority } ?: 0) + 1,
                                                defaultWorkerUrl = r2SignerUrl.trim(),
                                                onDismiss = { showAddPoolDialog = false },
                                                onSave = { label, provider, cloudName, uploadPreset, endpointUrl, anonKey, bucketName, serviceUrl, securityKey, capGb, priority, thresholdPct ->
                                                    viewModel.adminSaveStoragePool(
                                                        label = label,
                                                        provider = provider,
                                                        cloudName = cloudName,
                                                        uploadPreset = uploadPreset,
                                                        endpointUrl = endpointUrl,
                                                        anonKey = anonKey,
                                                        bucketName = bucketName,
                                                        capacityGb = capGb,
                                                        priority = priority,
                                                        alertThresholdPercent = thresholdPct,
                                                        serviceUrl = serviceUrl,
                                                        securityKey = securityKey,
                                                        onSaved = { showAddPoolDialog = false }
                                                    )
                                                }
                                            )
                                        }

                                        editingStoragePool?.let { poolToEdit ->
                                            AddFreeStoragePoolDialog(
                                                editingPool = poolToEdit,
                                                defaultPriority = poolToEdit.priority,
                                                defaultWorkerUrl = r2SignerUrl.trim(),
                                                onDismiss = { editingStoragePool = null },
                                                onSave = { label, provider, cloudName, uploadPreset, endpointUrl, anonKey, bucketName, serviceUrl, securityKey, capGb, priority, thresholdPct ->
                                                    viewModel.adminSaveStoragePool(
                                                        poolId = poolToEdit.id,
                                                        label = label,
                                                        provider = provider,
                                                        cloudName = cloudName,
                                                        uploadPreset = uploadPreset,
                                                        endpointUrl = endpointUrl,
                                                        anonKey = anonKey,
                                                        bucketName = bucketName,
                                                        capacityGb = capGb,
                                                        priority = priority,
                                                        alertThresholdPercent = thresholdPct,
                                                        serviceUrl = serviceUrl,
                                                        securityKey = securityKey,
                                                        onSaved = { editingStoragePool = null }
                                                    )
                                                }
                                            )
                                        }

                                        editingRulePool?.let { targetPool ->
                                            EditPoolRulesDialog(
                                                pool = targetPool,
                                                onDismiss = { editingRulePool = null },
                                                onSave = { newPriority, newThreshold ->
                                                    viewModel.adminUpdatePoolPriorityAndThreshold(
                                                        poolId = targetPool.id,
                                                        priority = newPriority,
                                                        alertThresholdPercent = newThreshold
                                                    )
                                                    editingRulePool = null
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                val fmtBytes = { b: Long -> VideoCompressionReport.formatBytesCompact(b) }
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.testTag("admin_smart_storage_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = vString(R.string.admin_smart_storage_title),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = vString(R.string.admin_smart_storage_desc),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Filled.CloudQueue,
                                                contentDescription = null,
                                                tint = EmeraldLive,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }

                                        if (storageHealthSummary.totalCapacityBytes > 0L) {
                                            LinearProgressIndicator(
                                                progress = { (storageHealthSummary.usagePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                                color = if (storageHealthSummary.usagePercent >= 85.0) AmberGold else EmeraldLive,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(7.dp)
                                            )
                                            Text(
                                                text = vString(
                                                    R.string.admin_smart_storage_quota_line,
                                                    fmtBytes(storageHealthSummary.totalUsedBytes),
                                                    fmtBytes(storageHealthSummary.totalCapacityBytes),
                                                    storageHealthSummary.usagePercent,
                                                    fmtBytes(storageHealthSummary.remainingBytes)
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = EmeraldLive.copy(alpha = 0.14f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = vString(
                                                    R.string.admin_smart_storage_saved_line,
                                                    fmtBytes(storageHealthSummary.totalSavedBytes),
                                                    fmtBytes(storageHealthSummary.compressionSavedBytes),
                                                    fmtBytes(storageHealthSummary.deduplicationSavedBytes)
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldLive,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }

                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            storageHealthSummary.breakdownByTier
                                                .filter { it.count > 0 || it.classification.isProtectedFromAutoDeletion() }
                                                .forEach { tier ->
                                                    val tierColor = if (tier.classification.isProtectedFromAutoDeletion()) {
                                                        VyoraTheme.tokens.secondary
                                                    } else {
                                                        AmberGold
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = tierColor.copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = "${tier.classification.label(isArabic)}: ${tier.count} (${fmtBytes(tier.totalBytes)})",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = tierColor,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                        }

                                        val lastLog = storageHealthSummary.lastCleanupLog
                                        Text(
                                            text = if (lastLog != null) {
                                                vString(
                                                    R.string.admin_smart_storage_last_cleanup,
                                                    lastLog.triggeredBy,
                                                    fmtBytes(lastLog.freedBytes),
                                                    lastLog.deletedCount.toInt(),
                                                    fmtBytes(lastLog.localCacheFreedBytes),
                                                    lastLog.skippedProtectedCount.toInt()
                                                )
                                            } else {
                                                vString(R.string.admin_smart_storage_no_cleanup_yet)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        Button(
                                            onClick = { viewModel.adminRunSmartStorageCleanup() },
                                            enabled = !isRunningSmartCleanup,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = EmeraldLive,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_run_smart_cleanup_btn")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (isRunningSmartCleanup) {
                                                    vString(R.string.admin_smart_cleanup_running_btn)
                                                } else {
                                                    vString(R.string.admin_run_smart_cleanup_btn)
                                                },
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                val vyoraBackupPools = storagePools.filter { it.provider == "vyora_backup" && it.isConfigured() }
                                val activeBackupPool = vyoraBackupPools.firstOrNull { it.id == selectedBackupPoolId }
                                    ?: vyoraBackupPools.firstOrNull()
                                val activeFiles = activeBackupPool?.let { backupRemoteFilesByPool[it.id] } ?: backupRemoteFiles
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.testTag("admin_backup_files_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = vString(R.string.storage_backup_files_title, activeFiles.size),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (activeBackupPool != null) {
                                                IconButton(
                                                    onClick = { viewModel.adminRefreshBackupPoolHealth(activeBackupPool) },
                                                    enabled = !isRefreshingBackupHealth,
                                                    modifier = Modifier.testTag("admin_refresh_backup_files_btn")
                                                ) {
                                                    Icon(Icons.Filled.Refresh, contentDescription = vString(R.string.storage_pool_refresh_health_btn))
                                                }
                                            }
                                        }
                                        if (vyoraBackupPools.size > 1) {
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                items(vyoraBackupPools, key = { it.id }) { bp ->
                                                    FilterChip(
                                                        selected = bp.id == activeBackupPool?.id,
                                                        onClick = { viewModel.selectBackupPoolForFiles(bp.id) },
                                                        label = { Text(bp.label.ifBlank { bp.id }, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                                    )
                                                }
                                            }
                                        }
                                        if (activeFiles.isEmpty()) {
                                            Text(
                                                text = vString(R.string.storage_backup_files_empty),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            activeFiles.take(15).forEach { file ->
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("admin_backup_file_${file.fileId}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = file.filename.ifBlank { file.fileId },
                                                                style = MaterialTheme.typography.labelLarge,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = vString(
                                                                    R.string.storage_backup_file_meta,
                                                                    file.category.ifBlank { "media" },
                                                                    file.visibility.ifBlank { "public" },
                                                                    VideoCompressionReport.formatBytesCompact(file.sizeBytes)
                                                                ),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            if (file.cdnUrl.isNotBlank()) {
                                                                Text(
                                                                    text = file.cdnUrl,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = VyoraTheme.tokens.secondary,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                        if (activeBackupPool != null) {
                                                            IconButton(
                                                                onClick = { viewModel.adminDeleteBackupRemoteFile(activeBackupPool, file.fileId) },
                                                                modifier = Modifier.testTag("admin_delete_backup_file_${file.fileId}")
                                                            ) {
                                                                Icon(Icons.Filled.Delete, contentDescription = "Delete Remote File", tint = CrimsonError)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.testTag("admin_storage_operation_logs_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = vString(R.string.storage_operation_logs_title, storageOperationLogs.size),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (storageOperationLogs.isEmpty()) {
                                            Text(
                                                text = vString(R.string.storage_operation_logs_empty),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            storageOperationLogs.take(12).forEach { log ->
                                                val sevColor = when (log.severity.lowercase()) {
                                                    "error" -> CrimsonError
                                                    "warning" -> AmberGold
                                                    else -> EmeraldLive
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = sevColor.copy(alpha = 0.08f),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                text = log.eventType.uppercase(),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = sevColor,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                            val codeTag = if (log.httpCode > 0) "HTTP ${log.httpCode}" else log.provider
                                                            Text(
                                                                text = codeTag,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                        val transition = if (log.targetPoolId.isNotBlank()) {
                                                            "${log.poolLabel.ifBlank { log.poolId }} → ${log.targetProvider.ifBlank { log.targetPoolId }}"
                                                        } else {
                                                            log.poolLabel.ifBlank { log.poolId }
                                                        }
                                                        if (transition.isNotBlank()) {
                                                            Text(
                                                                text = transition,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Text(
                                                            text = log.message,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.Download, contentDescription = null, tint = VyoraTheme.tokens.secondary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = vString(R.string.admin_apk_url_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = vString(R.string.admin_apk_url_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = latestVersionInput,
                                                onValueChange = { latestVersionInput = it },
                                                label = { Text(vString(R.string.admin_apk_latest_version_label)) },
                                                placeholder = { Text(com.example.BuildConfig.VERSION_NAME) },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("admin_apk_latest_version_input")
                                            )
                                            OutlinedTextField(
                                                value = minSupportedVersionInput,
                                                onValueChange = { minSupportedVersionInput = it },
                                                label = { Text(vString(R.string.admin_apk_min_version_label)) },
                                                placeholder = { Text("1.0") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("admin_apk_min_version_input")
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val installedVer = com.example.BuildConfig.VERSION_NAME
                                                latestVersionInput = installedVer
                                                apkPromptEnabled = true
                                                val candidate = apkDownloadUrlInput.trim()
                                                    .takeIf { it.startsWith("https://") }
                                                    ?: settings.resolvedApkDownloadUrl()
                                                viewModel.adminUpdateApkDownloadUrl(
                                                    rawUrl = candidate,
                                                    latestVersion = installedVer,
                                                    minSupportedVersion = minSupportedVersionInput.trim(),
                                                    promptEnabled = true,
                                                    updateMessage = apkUpdateMessageInput.trim(),
                                                    forceMandatory = apkForceMandatory
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_apk_sync_installed_button")
                                        ) {
                                            Text(
                                                text = vString(
                                                    R.string.admin_apk_sync_installed_btn,
                                                    com.example.BuildConfig.VERSION_NAME
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedTextField(
                                            value = apkDownloadUrlInput,
                                            onValueChange = { apkDownloadUrlInput = it },
                                            label = { Text(vString(R.string.admin_apk_url_label)) },
                                            placeholder = { Text(AdminSettings.DEFAULT_APK_DOWNLOAD_URL) },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_apk_download_url_input")
                                        )
                                        val hasUrlDiff = com.example.data.model.AppUpdateUrlComparator.isDifferentDownloadUrl(
                                            currentDeviceUrl = currentDeviceDownloadUrl,
                                            targetDownloadUrl = apkDownloadUrlInput.trim().ifBlank { settings.resolvedApkDownloadUrl() }
                                        )
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = (if (hasUrlDiff) VyoraTheme.tokens.secondary else EmeraldLive).copy(alpha = 0.12f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_apk_url_comparison_card")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = vString(R.string.admin_apk_device_url_label, currentDeviceDownloadUrl),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = vString(R.string.admin_apk_dashboard_url_label, settings.resolvedApkDownloadUrl()),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (hasUrlDiff) {
                                                        vString(R.string.admin_apk_urls_differ_status)
                                                    } else {
                                                        vString(R.string.admin_apk_urls_match_status)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (hasUrlDiff) VyoraTheme.tokens.secondary else EmeraldLive
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = vString(R.string.admin_apk_prompt_toggle),
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Switch(
                                                checked = apkPromptEnabled,
                                                onCheckedChange = { apkPromptEnabled = it },
                                                modifier = Modifier.testTag("admin_apk_prompt_switch")
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = vString(R.string.admin_apk_policy_section_label),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                FilterChip(
                                                    selected = !apkForceMandatory,
                                                    onClick = { apkForceMandatory = false },
                                                    label = {
                                                        Text(
                                                            text = vString(R.string.admin_apk_policy_optional_label),
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("admin_apk_policy_optional_chip")
                                                )
                                                FilterChip(
                                                    selected = apkForceMandatory,
                                                    onClick = { apkForceMandatory = true },
                                                    label = {
                                                        Text(
                                                            text = vString(R.string.admin_apk_policy_mandatory_label),
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("admin_apk_policy_mandatory_chip")
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = apkUpdateMessageInput,
                                            onValueChange = { apkUpdateMessageInput = it },
                                            label = { Text(vString(R.string.admin_apk_update_msg_label)) },
                                            maxLines = 3,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_apk_update_msg_input")
                                        )
                                        Text(
                                            text = vString(R.string.admin_apk_url_current, settings.resolvedApkDownloadUrl()),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EmeraldLive,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.testAppVersionCheckApi(
                                                    currentDownloadUrl = currentDeviceDownloadUrl,
                                                    installedVersion = com.example.BuildConfig.VERSION_NAME
                                                )
                                            },
                                            enabled = !isCheckingAppVersion,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_test_version_api_button")
                                        ) {
                                            if (isCheckingAppVersion) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = VyoraTheme.tokens.secondary
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(vString(R.string.admin_apk_testing_api_btn), maxLines = 1)
                                            } else {
                                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(vString(R.string.admin_apk_test_api_btn), maxLines = 1)
                                            }
                                        }
                                        if (appVersionCheckResult != null) {
                                            val res = appVersionCheckResult!!
                                            Surface(
                                                shape = MaterialTheme.shapes.small,
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("admin_apk_api_result_card")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "نتيجة فحص نقطة الاتصال (${if (res.checkedViaApi) "سيرفر API" else "بيانات محلية"}):",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = EmeraldLive
                                                    )
                                                    Text(
                                                        text = "• حالة الرسالة: " + when {
                                                            !res.promptEnabled -> "موقفة من لوحة التحكم"
                                                            res.policy == "mandatory" -> "إجباري بدون زر تخطي"
                                                            res.policy == "optional" -> "اختياري مع زر تخطي"
                                                            else -> "متطابق — لا يوجد رابط جديد"
                                                        },
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                    if (res.currentDownloadUrl.isNotBlank()) {
                                                        Text(
                                                            text = "• رابط الجهاز الحالي: ${res.currentDownloadUrl}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (res.downloadUrl.isNotBlank()) {
                                                        Text(
                                                            text = "• رابط التنزيل الجديد: ${res.downloadUrl}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                val candidate = apkDownloadUrlInput.trim()
                                                if (candidate.isNotEmpty() && !com.example.data.model.AppUpdateUrlComparator.isValidHttpsUrl(candidate)) {
                                                    viewModel.showToast(invalidUrlMsg)
                                                } else {
                                                    viewModel.adminUpdateApkDownloadUrl(
                                                        rawUrl = candidate,
                                                        latestVersion = latestVersionInput.trim(),
                                                        minSupportedVersion = minSupportedVersionInput.trim(),
                                                        promptEnabled = apkPromptEnabled,
                                                        updateMessage = apkUpdateMessageInput.trim(),
                                                        forceMandatory = apkForceMandatory
                                                    )
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = VyoraTheme.tokens.secondary,
                                                contentColor = VyoraTheme.tokens.onSecondary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_save_apk_url_button")
                                        ) {
                                            Text(vString(R.string.admin_apk_url_save))
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    apkDownloadUrlInput = AdminSettings.DEFAULT_APK_DOWNLOAD_URL
                                                    latestVersionInput = ""
                                                    minSupportedVersionInput = ""
                                                    apkPromptEnabled = false
                                                    apkForceMandatory = false
                                                    viewModel.adminUpdateApkDownloadUrl(
                                                        rawUrl = "",
                                                        latestVersion = "",
                                                        minSupportedVersion = "",
                                                        promptEnabled = false,
                                                        updateMessage = apkUpdateMessageInput.trim(),
                                                        forceMandatory = false
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("admin_reset_apk_url_button")
                                            ) {
                                                Text(vString(R.string.admin_apk_url_reset), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val targetUrl = apkDownloadUrlInput.trim()
                                                        .takeIf { it.startsWith("https://") }
                                                        ?: settings.resolvedApkDownloadUrl()
                                                    if (!EarnLogic.openExternalUrl(context, targetUrl)) {
                                                        viewModel.showToast(invalidUrlMsg)
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("admin_test_apk_url_button")
                                            ) {
                                                Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(vString(R.string.admin_apk_url_test), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    ApkExportHelper.exportAndShareCurrentApk(context)
                                                        .onSuccess { fileName ->
                                                            viewModel.showToast(context.getString(R.string.export_current_apk_success, fileName))
                                                        }
                                                        .onFailure { err ->
                                                            viewModel.showToast(context.getString(R.string.export_current_apk_failed, err.localizedMessage ?: "Error"))
                                                        }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_export_current_apk_button")
                                        ) {
                                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(vString(R.string.export_current_apk_btn), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Security, contentDescription = null, tint = VyoraTheme.tokens.primary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = vString(R.string.admin_moderators_section),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (!adminAccess.isSuperAdmin) {
                                        Text(
                                            text = vString(R.string.admin_super_only_notice),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AmberGold
                                        )
                                    } else {
                                        if (users.isNotEmpty()) {
                                            Text(
                                                text = vString(R.string.admin_pick_user_optional),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("admin_moderator_user_picker")
                                            ) {
                                                items(users.take(25), key = { "pick_${it.userId}" }) { candidate ->
                                                    val existingRole = adminRoles.firstOrNull { it.userId == candidate.userId }
                                                    FilterChip(
                                                        selected = newAdminUid == candidate.userId,
                                                        onClick = {
                                                            newAdminUid = candidate.userId
                                                            newAdminUsername = candidate.username
                                                            newAdminDisplayName = candidate.displayName
                                                            if (existingRole != null) {
                                                                newAdminEmail = existingRole.email
                                                                selectedRoleType = existingRole.role
                                                                selectedSpecialties = ModeratorSpecialty.fromKeys(existingRole.permissions)
                                                                    .ifEmpty { setOf(ModeratorSpecialty.REPORTS) }
                                                            }
                                                        },
                                                        label = {
                                                            Text(
                                                                "@${candidate.username}",
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        OutlinedTextField(
                                            value = newAdminUid,
                                            onValueChange = { newAdminUid = it },
                                            label = { Text("Target User UID") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_mod_uid_input")
                                        )
                                        OutlinedTextField(
                                            value = newAdminEmail,
                                            onValueChange = { newAdminEmail = it },
                                            label = { Text("User Email (optional)") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_mod_email_input")
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilterChip(
                                                selected = selectedRoleType == "moderator",
                                                onClick = { selectedRoleType = "moderator" },
                                                label = { Text(vString(R.string.admin_role_moderator)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("admin_role_chip_moderator")
                                            )
                                            FilterChip(
                                                selected = selectedRoleType == "super_admin",
                                                onClick = { selectedRoleType = "super_admin" },
                                                label = { Text(vString(R.string.admin_role_super)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("admin_role_chip_super")
                                            )
                                        }

                                        if (selectedRoleType == "moderator") {
                                            Text(
                                                text = vString(R.string.admin_select_specialties),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = VyoraTheme.tokens.secondary
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                ModeratorSpecialty.entries.chunked(2).forEach { rowSpecs ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        rowSpecs.forEach { spec ->
                                                            val checked = spec in selectedSpecialties
                                                            FilterChip(
                                                                selected = checked,
                                                                onClick = {
                                                                    selectedSpecialties = if (checked) {
                                                                        selectedSpecialties - spec
                                                                    } else {
                                                                        selectedSpecialties + spec
                                                                    }
                                                                },
                                                                leadingIcon = if (checked) {
                                                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                                                } else null,
                                                                label = {
                                                                    Text(
                                                                        text = vString(spec.labelResId),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                },
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .testTag("admin_spec_chip_${spec.key}")
                                                            )
                                                        }
                                                        if (rowSpecs.size == 1) {
                                                            Spacer(modifier = Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                val uid = newAdminUid.trim()
                                                if (uid.isBlank()) {
                                                    viewModel.showToast("Target User UID required")
                                                } else if (selectedRoleType == "moderator" && selectedSpecialties.isEmpty()) {
                                                    viewModel.showToast(selectSpecialtyErrMsg)
                                                } else {
                                                    val matchedUser = users.firstOrNull { it.userId == uid }
                                                    viewModel.adminAssignRole(
                                                        targetUid = uid,
                                                        email = newAdminEmail.trim(),
                                                        role = selectedRoleType,
                                                        username = newAdminUsername.ifBlank { matchedUser?.username.orEmpty() },
                                                        displayName = newAdminDisplayName.ifBlank { matchedUser?.displayName.orEmpty() },
                                                        permissions = if (selectedRoleType == "super_admin") {
                                                            ModeratorSpecialty.entries.map { it.key }
                                                        } else {
                                                            selectedSpecialties.map { it.key }
                                                        }
                                                    )
                                                    newAdminUid = ""
                                                    newAdminEmail = ""
                                                    newAdminUsername = ""
                                                    newAdminDisplayName = ""
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = VyoraTheme.tokens.primary,
                                                contentColor = VyoraTheme.tokens.onPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_save_moderator_btn")
                                        ) {
                                            Text(vString(R.string.admin_add_moderator_btn), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        items(adminRoles, key = { it.userId }) { role ->
                            val roleSpecs = ModeratorSpecialty.fromKeys(role.permissions)
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            val titleLabel = when {
                                                role.username.isNotBlank() && role.displayName.isNotBlank() ->
                                                    "${role.displayName} (@${role.username})"
                                                role.username.isNotBlank() -> "@${role.username}"
                                                role.email.isNotBlank() -> role.email
                                                else -> role.userId
                                            }
                                            Text(titleLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = "${role.role.uppercase()} • ${role.email.ifBlank { role.userId }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (adminAccess.isSuperAdmin) {
                                            IconButton(
                                                onClick = {
                                                    newAdminUid = role.userId
                                                    newAdminEmail = role.email
                                                    newAdminUsername = role.username
                                                    newAdminDisplayName = role.displayName
                                                    selectedRoleType = role.role
                                                    selectedSpecialties = roleSpecs.ifEmpty {
                                                        setOf(ModeratorSpecialty.REPORTS)
                                                    }
                                                },
                                                modifier = Modifier.testTag("admin_edit_role_${role.userId}")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = vString(R.string.admin_edit_specialties), tint = VyoraTheme.tokens.secondary)
                                            }
                                            if (role.userId != viewModel.currentUserId) {
                                                IconButton(
                                                    onClick = { viewModel.adminRemoveRole(role.userId) },
                                                    modifier = Modifier.testTag("admin_delete_role_${role.userId}")
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Remove Role", tint = CrimsonError)
                                                }
                                            }
                                        }
                                    }
                                    if (role.role != "super_admin" && roleSpecs.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(roleSpecs.toList(), key = { "${role.userId}_${it.key}" }) { spec ->
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = VyoraTheme.tokens.primary.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = vString(spec.labelResId),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = VyoraTheme.tokens.secondary,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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

                "agencies" -> {
                    AdminAgenciesTab(
                        viewModel = viewModel,
                        users = users,
                        settings = settings,
                        onOpenUserProfile = onOpenUserProfile
                    )
                }

                "support" -> {
                    AdminSupportSection(viewModel = viewModel, settings = settings)
                }

                "ads" -> {
                    AdminAdsSection(viewModel = viewModel, settings = settings)
                }

                "themes" -> {
                    AdminThemesSection(
                        activeThemeId = settings.activeThemeId,
                        onSelectTheme = { preset ->
                            viewModel.updateAdminTheme(preset.id, preset.localizedName(isArabic))
                        },
                        onResetDefault = {
                            val defaultPreset = AppThemeCatalog.presets.first()
                            viewModel.updateAdminTheme(defaultPreset.id, defaultPreset.localizedName(isArabic))
                        }
                    )
                }

                "channels" -> {
                    AdminChannelsSection(viewModel = viewModel, settings = settings)
                }

                "vyora_chat" -> {
                    val customRooms by viewModel.vyoraCustomRooms.collectAsStateWithLifecycle()
                    val wordBlacklist by viewModel.wordBlacklist.collectAsStateWithLifecycle()
                    var newRoomName by remember { mutableStateOf("") }
                    var newRoomThumbnailUrl by remember { mutableStateOf("") }
                    var newRoomType by remember { mutableStateOf("public") }
                    var newBlackword by remember { mutableStateOf("") }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item {
                            Text("إدارة غرف شات فيورا والفلتر", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = newRoomName,
                                onValueChange = { newRoomName = it },
                                label = { Text("اسم الغرفة (مثال: غرفة الرياض 🇸🇦)") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = newRoomThumbnailUrl,
                                onValueChange = { newRoomThumbnailUrl = it },
                                label = { Text("رابط الصورة المصغرة للغرفة (اختياري URL)") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = newRoomType == "public",
                                    onClick = { newRoomType = "public" },
                                    label = { Text(vString(R.string.room_type_public)) }
                                )
                                FilterChip(
                                    selected = newRoomType == "country",
                                    onClick = { newRoomType = "country" },
                                    label = { Text(vString(R.string.room_type_country)) }
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (newRoomName.isNotBlank()) {
                                        viewModel.createVyoraRoom(newRoomName, newRoomThumbnailUrl, newRoomType)
                                        newRoomName = ""
                                        newRoomThumbnailUrl = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(vString(R.string.create_room_btn))
                            }
                        }

                        item {
                            Text("الغرف الحالية (${customRooms.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }

                        items(customRooms, key = { it.id }) { room ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (room.thumbnailUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = room.thumbnailUrl,
                                            contentDescription = room.name,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(room.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text("النوع: ${if (room.type == "country") "دولة" else "عامة"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { viewModel.deleteVyoraRoom(room.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }

                        item {
                            androidx.compose.material3.HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text("فلتر حجب الكلمات البذيئة (Word Blacklist)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = newBlackword,
                                onValueChange = { newBlackword = it },
                                label = { Text(vString(R.string.blacklist_word_hint)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (newBlackword.isNotBlank()) {
                                        viewModel.addBlacklistWord(newBlackword)
                                        newBlackword = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("إضافة كلمة للحجب الفوري")
                            }
                        }

                        items(wordBlacklist.toList()) { word ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(word, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { viewModel.removeBlacklistWord(word) }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                }
                            }
                        }

                        item {
                            AdminVyoraRanksAndReportsSection(
                                viewModel = viewModel,
                                isArabic = Locale.getDefault().language.startsWith("ar", ignoreCase = true),
                                onOpenUserProfile = onOpenUserProfile
                            )
                        }
                    }
                }

                "earn" -> {
                    AdminEarnSection(viewModel = viewModel)
                }

                else -> {
                    AdminGiftsTrendsAndRevenueSection(
                        viewModel = viewModel,
                        settings = settings,
                        giftCatalogEntries = giftCatalogEntries,
                        trendingSongs = trendingSongs,
                        appRevenueEntries = appRevenueEntries
                    )
                }
            }
        }
    }

    if (reportedVideoPreviewState !is ReportedVideoPreviewUiState.Hidden) {
        ReportedVideoPreviewDialog(
            state = reportedVideoPreviewState,
            onRetry = { vidId, repId -> viewModel.openReportedVideoPreview(vidId, repId) },
            onRemoveVideo = { vidId, repId ->
                viewModel.adminRemoveVideo(vidId)
                if (repId.isNotBlank()) {
                    viewModel.adminResolveReport(repId, "approved")
                }
            },
            onDismissReport = { repId -> viewModel.adminResolveReport(repId, "dismissed") },
            onClose = { viewModel.closeReportedVideoPreview() }
        )
    }

    grantTargetUser?.let { target ->
        var pointsStr by remember { mutableStateOf("100") }
        var reasonStr by remember { mutableStateOf("Creator bonus") }
        AlertDialog(
            onDismissRequest = { grantTargetUser = null },
            title = { Text("Grant Points to @${target.username}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pointsStr,
                        onValueChange = { pointsStr = it },
                        label = { Text("Points") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reasonStr,
                        onValueChange = { reasonStr = it },
                        label = { Text("Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val pts = pointsStr.toLongOrNull() ?: 0L
                    if (pts != 0L) {
                        viewModel.adminGrantPoints(target.userId, pts, reasonStr.ifBlank { "Admin adjustment" })
                    }
                    grantTargetUser = null
                }) {
                    Text(vString(R.string.approve))
                }
            },
            dismissButton = {
                TextButton(onClick = { grantTargetUser = null }) {
                    Text(vString(R.string.dismiss))
                }
            }
        )
    }

    rankTargetUser?.let { target ->
        AdminAssignUserRankDialog(
            user = target,
            rankConfigs = vyoraRankConfigs,
            isArabic = Locale.getDefault().language.startsWith("ar", ignoreCase = true),
            onAssign = { chosenRank ->
                viewModel.adminSetUserVyoraRank(target.userId, chosenRank)
                rankTargetUser = null
            },
            onDismiss = { rankTargetUser = null }
        )
    }
}

@Composable
private fun AdminGiftsTrendsAndRevenueSection(
    viewModel: VyoraAppViewModel,
    settings: AdminSettings,
    giftCatalogEntries: List<GiftCatalogEntry>,
    trendingSongs: List<TrendingSong>,
    appRevenueEntries: List<AppRevenueEntry>
) {
    var giftId by remember { mutableStateOf("") }
    var giftNameAr by remember { mutableStateOf("") }
    var giftNameEn by remember { mutableStateOf("") }
    var giftEmoji by remember { mutableStateOf("🎁") }
    var giftPoints by remember { mutableStateOf("25") }
    var giftOrder by remember { mutableStateOf("10") }

    var songId by remember { mutableStateOf("") }
    var songTitle by remember { mutableStateOf("") }
    var songArtist by remember { mutableStateOf("") }
    var songAudioUrl by remember { mutableStateOf("") }
    var songGenre by remember { mutableStateOf("Trending") }
    var songRank by remember { mutableStateOf("1") }
    var songDuration by remember { mutableStateOf("30") }

    val totalAppRevenuePts = appRevenueEntries.sumOf { it.appPointsEarned }
    val totalAppRevenueUsd = appRevenueEntries.sumOf { it.amountUsd }
    val appPct = (100L - settings.hostGiftSharePercent.coerceIn(0L, 100L)).coerceIn(0L, 100L)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = vString(R.string.admin_revenue_section, appPct.toInt()),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = vString(R.string.admin_revenue_total, totalAppRevenuePts.toInt(), totalAppRevenueUsd),
                        style = MaterialTheme.typography.titleSmall,
                        color = EmeraldLive,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (appRevenueEntries.isNotEmpty()) {
            items(appRevenueEntries.take(15), key = { "rev_${it.id}" }) { entry ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "+${entry.appPointsEarned} pts (App ${entry.appSharePercent}%)",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldLive,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Stream ${entry.streamId.take(8)} • Gross ${entry.grossPoints} pts • Host ${entry.hostPoints} pts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "$%.3f", entry.amountUsd),
                            style = MaterialTheme.typography.labelLarge,
                            color = VyoraTheme.tokens.secondary
                        )
                    }
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = VyoraTheme.tokens.tertiary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.admin_gifts_section), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = giftId,
                        onValueChange = { giftId = it },
                        label = { Text("Gift ID (e.g. rose, spark)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = giftNameAr,
                            onValueChange = { giftNameAr = it },
                            label = { Text("Arabic Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = giftNameEn,
                            onValueChange = { giftNameEn = it },
                            label = { Text("English Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = giftEmoji,
                            onValueChange = { giftEmoji = it },
                            label = { Text("Emoji") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = giftPoints,
                            onValueChange = { giftPoints = it },
                            label = { Text("Points Cost") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = giftOrder,
                            onValueChange = { giftOrder = it },
                            label = { Text("Order") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val pts = giftPoints.toLongOrNull() ?: 10L
                                if ((giftNameAr.isNotBlank() || giftNameEn.isNotBlank()) && pts > 0L) {
                                    viewModel.adminSaveGiftItem(
                                        giftId = giftId.trim(),
                                        nameAr = giftNameAr.trim(),
                                        nameEn = giftNameEn.trim(),
                                        emoji = giftEmoji.trim(),
                                        pointsCost = pts,
                                        sortOrder = giftOrder.toLongOrNull() ?: 10L
                                    )
                                    giftId = ""
                                    giftNameAr = ""
                                    giftNameEn = ""
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_save_gift_button")
                        ) {
                            Text(vString(R.string.admin_add_update_gift))
                        }
                        OutlinedButton(
                            onClick = { viewModel.adminSeedDefaultGifts() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(vString(R.string.admin_seed_gifts), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        items(giftCatalogEntries, key = { "gcat_${it.id}" }) { g ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${g.emoji} ", style = MaterialTheme.typography.titleLarge)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${g.nameAr} / ${g.nameEn}", style = MaterialTheme.typography.titleSmall)
                        Text("${g.pointsCost} pts • id=${g.id}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = {
                        giftId = g.id
                        giftNameAr = g.nameAr
                        giftNameEn = g.nameEn
                        giftEmoji = g.emoji
                        giftPoints = g.pointsCost.toString()
                        giftOrder = g.sortOrder.toString()
                    }) {
                        Text("Edit")
                    }
                    IconButton(onClick = { viewModel.adminDeleteGiftItem(g.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete Gift", tint = CrimsonError)
                    }
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = VyoraTheme.tokens.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.admin_trends_section), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = songTitle,
                        onValueChange = { songTitle = it },
                        label = { Text("Song Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = songArtist,
                        onValueChange = { songArtist = it },
                        label = { Text("Artist") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = songAudioUrl,
                        onValueChange = { songAudioUrl = it },
                        label = { Text("Direct Cloud Audio URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(CloudSongCategory.entries.filter { it != CloudSongCategory.ALL }, key = { "adm_cat_${it.id}" }) { cat ->
                            FilterChip(
                                selected = songGenre.equals(cat.genreTag, ignoreCase = true),
                                onClick = { songGenre = cat.genreTag },
                                label = { Text(vString(cat.labelResId)) },
                                modifier = Modifier.testTag("admin_song_cat_${cat.id}")
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = songGenre,
                            onValueChange = { songGenre = it },
                            label = { Text("Genre / Category") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = songRank,
                            onValueChange = { songRank = it },
                            label = { Text("Rank") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = songDuration,
                            onValueChange = { songDuration = it },
                            label = { Text("Sec") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = {
                            if (songTitle.isNotBlank() && songAudioUrl.trim().startsWith("https://")) {
                                viewModel.adminSaveTrendingSong(
                                    songId = songId,
                                    title = songTitle.trim(),
                                    artist = songArtist.trim().ifBlank { "VYORA Trending" },
                                    audioUrl = songAudioUrl.trim(),
                                    genre = songGenre.trim().ifBlank { "Trending" },
                                    durationSec = songDuration.toLongOrNull() ?: 30L,
                                    trendRank = songRank.toLongOrNull() ?: 1L
                                )
                                songId = ""
                                songTitle = ""
                                songArtist = ""
                                songAudioUrl = ""
                            } else {
                                viewModel.showToast("أدخل اسم الأغنية ورابط صوت يبدأ بـ https://")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VyoraTheme.tokens.secondary,
                            contentColor = VyoraTheme.tokens.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_publish_trending_song_button")
                    ) {
                        Text(vString(R.string.admin_add_update_song), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(trendingSongs, key = { "ts_${it.id}" }) { song ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("#${song.trendRank} ", color = AmberGold, fontWeight = FontWeight.Bold)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("[${song.genre}] • ${song.artist} • ${song.usesCount} uses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { viewModel.adminDeleteTrendingSong(song.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete Trending Song", tint = CrimsonError)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStatCard(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}

@Composable
private fun AddFreeStoragePoolDialog(
    editingPool: com.example.data.model.CloudStoragePool? = null,
    defaultPriority: Int,
    defaultWorkerUrl: String = "",
    onDismiss: () -> Unit,
    onSave: (
        label: String,
        provider: String,
        cloudName: String,
        uploadPreset: String,
        endpointUrl: String,
        anonKey: String,
        bucketName: String,
        serviceUrl: String,
        securityKey: String,
        capacityGb: Double,
        priority: Int,
        alertThresholdPercent: Int
    ) -> Unit
) {
    val isEditing = editingPool != null
    var provider by remember(editingPool?.id) { mutableStateOf(editingPool?.provider ?: "cloudinary") }
    var label by remember(editingPool?.id) { mutableStateOf(editingPool?.label ?: "") }
    var cloudName by remember(editingPool?.id) { mutableStateOf(editingPool?.cloudName ?: "") }
    var uploadPreset by remember(editingPool?.id) { mutableStateOf(editingPool?.uploadPreset ?: "") }
    var endpointUrl by remember(editingPool?.id) { mutableStateOf(editingPool?.endpointUrl ?: "") }
    var anonKey by remember(editingPool?.id) { mutableStateOf(editingPool?.anonKey ?: "") }
    var bucketName by remember(editingPool?.id) { mutableStateOf(editingPool?.bucketName ?: "vyora-media") }
    var serviceUrl by remember(editingPool?.id) { mutableStateOf("") }
    var securityKey by remember(editingPool?.id) { mutableStateOf("") }
    var showSecurityKey by remember { mutableStateOf(false) }
    var capacityGb by remember(editingPool?.id) {
        val capVal = editingPool?.let { (it.capacityBytes / 1_000_000_000.0).let { g -> if (g == g.toLong().toDouble()) g.toLong().toString() else g.toString() } } ?: "25"
        mutableStateOf(capVal)
    }
    var priority by remember(editingPool?.id) { mutableStateOf((editingPool?.priority ?: defaultPriority).toString()) }
    var thresholdPct by remember(editingPool?.id) { mutableStateOf((editingPool?.normalizedAlertThresholdPercent() ?: 85).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = vString(if (isEditing) R.string.storage_pool_edit_dialog_full_title else R.string.storage_pool_add_dialog_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isEditing) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = provider == "cloudinary",
                                onClick = {
                                    provider = "cloudinary"
                                    if (capacityGb == "1" || capacityGb == "10" || capacityGb == "50") capacityGb = "25"
                                },
                                label = { Text("Cloudinary (25GB)") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = provider == "supabase",
                                onClick = {
                                    provider = "supabase"
                                    if (capacityGb == "25" || capacityGb == "10" || capacityGb == "50") capacityGb = "1"
                                },
                                label = { Text("Supabase (1GB)") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = provider == "worker_s3",
                                onClick = {
                                    provider = "worker_s3"
                                    if (capacityGb == "25" || capacityGb == "1" || capacityGb == "50") capacityGb = "10"
                                },
                                label = { Text("Worker S3 (10GB)") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = provider == "vyora_backup",
                                onClick = {
                                    provider = "vyora_backup"
                                    if (capacityGb == "25" || capacityGb == "1" || capacityGb == "10") capacityGb = "50"
                                    if (label.isBlank()) label = "VYORA Backup Server"
                                },
                                label = { Text(vString(R.string.storage_mode_vyora_backup)) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(vString(R.string.storage_pool_label_input)) },
                    placeholder = { Text("Account #2 / Backup Pool") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                when (provider) {
                    "cloudinary" -> {
                        OutlinedTextField(
                            value = cloudName,
                            onValueChange = { cloudName = it },
                            label = { Text(vString(R.string.cloudinary_cloud_name_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = uploadPreset,
                            onValueChange = { uploadPreset = it },
                            label = { Text(vString(R.string.cloudinary_upload_preset_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    "supabase" -> {
                        OutlinedTextField(
                            value = endpointUrl,
                            onValueChange = { endpointUrl = it },
                            label = { Text(vString(R.string.storage_pool_supabase_url_label)) },
                            placeholder = { Text("https://xxxx.supabase.co") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = anonKey,
                            onValueChange = { anonKey = it },
                            label = { Text(vString(R.string.storage_pool_supabase_key_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = bucketName,
                            onValueChange = { bucketName = it },
                            label = { Text(vString(R.string.storage_pool_supabase_bucket_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    "vyora_backup" -> {
                        OutlinedTextField(
                            value = serviceUrl,
                            onValueChange = { serviceUrl = it },
                            label = { Text(vString(R.string.storage_vyora_service_url_label)) },
                            placeholder = { Text(vString(R.string.storage_vyora_service_url_hint)) },
                            supportingText = if (editingPool?.maskedServiceUrl?.isNotBlank() == true) {
                                {
                                    Text(
                                        vString(R.string.storage_vyora_keep_existing_hint, editingPool.maskedServiceUrl),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            } else null,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pool_vyora_service_url_input")
                        )
                        OutlinedTextField(
                            value = securityKey,
                            onValueChange = { securityKey = it },
                            label = { Text(vString(R.string.storage_vyora_security_key_label)) },
                            placeholder = { Text(vString(R.string.storage_vyora_security_key_hint)) },
                            visualTransformation = if (showSecurityKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showSecurityKey = !showSecurityKey }) {
                                    Icon(
                                        imageVector = if (showSecurityKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Toggle key visibility"
                                    )
                                }
                            },
                            supportingText = if (editingPool?.maskedApiKey?.isNotBlank() == true) {
                                {
                                    Text(
                                        vString(R.string.storage_vyora_keep_existing_hint, editingPool.maskedApiKey),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            } else null,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pool_vyora_security_key_input")
                        )
                        OutlinedTextField(
                            value = endpointUrl,
                            onValueChange = { endpointUrl = it },
                            label = { Text(vString(R.string.storage_vyora_worker_proxy_optional_label)) },
                            placeholder = { Text("https://vyora-signer.workers.dev") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pool_vyora_worker_proxy_input")
                        )
                        if (defaultWorkerUrl.startsWith("https://") && endpointUrl.trim() != defaultWorkerUrl) {
                            TextButton(
                                onClick = { endpointUrl = defaultWorkerUrl },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = vString(R.string.storage_vyora_fill_worker_btn),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = VyoraTheme.tokens.secondary.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = vString(R.string.storage_backup_multi_secret_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = VyoraTheme.tokens.secondary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = endpointUrl,
                            onValueChange = { endpointUrl = it },
                            label = { Text(vString(R.string.r2_admin_worker_url_label)) },
                            placeholder = { Text("https://vyora-signer.workers.dev") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = capacityGb,
                        onValueChange = { ch -> capacityGb = ch.filter { it.isDigit() || it == '.' } },
                        label = { Text(vString(R.string.storage_pool_capacity_gb_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = priority,
                        onValueChange = { ch -> priority = ch.filter { it.isDigit() } },
                        label = { Text(vString(R.string.storage_pool_priority_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = thresholdPct,
                        onValueChange = { ch -> thresholdPct = ch.filter { it.isDigit() } },
                        label = { Text(vString(R.string.storage_pool_threshold_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        label,
                        provider,
                        cloudName,
                        uploadPreset,
                        endpointUrl,
                        anonKey,
                        bucketName,
                        serviceUrl,
                        securityKey,
                        capacityGb.toDoubleOrNull() ?: 25.0,
                        priority.toIntOrNull() ?: defaultPriority,
                        (thresholdPct.toIntOrNull() ?: 85).coerceIn(10, 100)
                    )
                },
                modifier = Modifier.testTag("save_storage_pool_dialog_btn")
            ) {
                Text(vString(R.string.save_changes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.dismiss))
            }
        }
    )
}

@Composable
private fun EditPoolRulesDialog(
    pool: com.example.data.model.CloudStoragePool,
    onDismiss: () -> Unit,
    onSave: (priority: Int, alertThresholdPercent: Int) -> Unit
) {
    var priority by remember(pool.id) { mutableStateOf(pool.priority.toString()) }
    var thresholdPct by remember(pool.id) { mutableStateOf(pool.normalizedAlertThresholdPercent().toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(vString(R.string.storage_pool_edit_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = pool.label.ifBlank { pool.provider },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = priority,
                    onValueChange = { ch -> priority = ch.filter { it.isDigit() } },
                    label = { Text(vString(R.string.storage_pool_priority_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = thresholdPct,
                    onValueChange = { ch -> thresholdPct = ch.filter { it.isDigit() } },
                    label = { Text(vString(R.string.storage_pool_threshold_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        (priority.toIntOrNull() ?: pool.priority).coerceAtLeast(1),
                        (thresholdPct.toIntOrNull() ?: pool.normalizedAlertThresholdPercent()).coerceIn(10, 100)
                    )
                },
                modifier = Modifier.testTag("save_pool_rules_dialog_btn")
            ) {
                Text(vString(R.string.save_changes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.dismiss))
            }
        }
    )
}
