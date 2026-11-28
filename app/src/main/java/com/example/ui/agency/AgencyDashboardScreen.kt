package com.example.ui.agency

import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.Agency
import com.example.data.model.AgencyCalculator
import com.example.data.model.AgencyJoinRequest
import com.example.data.model.AgencyLedgerEntry
import com.example.data.model.AgencyMember
import com.example.data.model.AgencyPayoutRequest
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgencyDashboardScreen(
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val managedAgencies by viewModel.myManagedAgencies.collectAsStateWithLifecycle()
    val myMembership by viewModel.myAgencyMembership.collectAsStateWithLifecycle()
    val myJoinRequests by viewModel.myAgencyJoinRequests.collectAsStateWithLifecycle()
    val managedMembers by viewModel.managedAgencyMembers.collectAsStateWithLifecycle()
    val managedJoinRequests by viewModel.managedAgencyJoinRequests.collectAsStateWithLifecycle()
    val managedLedger by viewModel.managedAgencyLedger.collectAsStateWithLifecycle()
    val managedPayouts by viewModel.managedAgencyPayouts.collectAsStateWithLifecycle()
    val lookedUpAgency by viewModel.lookedUpAgency.collectAsStateWithLifecycle()
    val isAgencyBusy by viewModel.isAgencyBusy.collectAsStateWithLifecycle()
    val settings by viewModel.adminSettings.collectAsStateWithLifecycle()

    val primaryManagedAgency = managedAgencies.firstOrNull()
    val isManager = primaryManagedAgency != null
    var selectedPortalTab by remember(isManager) { mutableIntStateOf(if (isManager) 0 else 1) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.agency_dashboard_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("agency_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            if (isManager) {
                TabRow(selectedTabIndex = selectedPortalTab) {
                    Tab(
                        selected = selectedPortalTab == 0,
                        onClick = { selectedPortalTab = 0 },
                        text = { Text(vString(R.string.agency_tab_manager)) },
                        modifier = Modifier.testTag("agency_manager_portal_tab")
                    )
                    Tab(
                        selected = selectedPortalTab == 1,
                        onClick = { selectedPortalTab = 1 },
                        text = { Text(vString(R.string.agency_tab_host)) },
                        modifier = Modifier.testTag("agency_host_portal_tab")
                    )
                }
            }

            if (isManager && selectedPortalTab == 0 && primaryManagedAgency != null) {
                AgencyManagerSection(
                    agency = primaryManagedAgency,
                    members = managedMembers.filter { it.agencyId == primaryManagedAgency.id },
                    joinRequests = managedJoinRequests.filter { it.agencyId == primaryManagedAgency.id },
                    ledger = managedLedger.filter { it.agencyId == primaryManagedAgency.id },
                    payouts = managedPayouts.filter { it.agencyId == primaryManagedAgency.id },
                    settings = settings,
                    isBusy = isAgencyBusy,
                    onRequestPayout = { pts, method, details, done ->
                        viewModel.submitAgencyPayoutRequest(
                            agency = primaryManagedAgency,
                            pointsRequested = pts,
                            method = method,
                            accountDetails = details,
                            onSubmitted = done
                        )
                    },
                    onShowToast = { viewModel.showToast(it) }
                )
            } else {
                HostAgencyPortalSection(
                    myMembership = myMembership,
                    myJoinRequests = myJoinRequests,
                    lookedUpAgency = lookedUpAgency,
                    isBusy = isAgencyBusy,
                    onCheckCode = { code -> viewModel.lookupAgencyByCode(code) },
                    onClearLookup = { viewModel.clearLookedUpAgency() },
                    onSubmitJoin = { code, note, done ->
                        viewModel.submitAgencyJoinRequest(code, note, done)
                    }
                )
            }
        }
    }
}

@Composable
private fun AgencyManagerSection(
    agency: Agency,
    members: List<AgencyMember>,
    joinRequests: List<AgencyJoinRequest>,
    ledger: List<AgencyLedgerEntry>,
    payouts: List<AgencyPayoutRequest>,
    settings: AdminSettings,
    isBusy: Boolean,
    onRequestPayout: (Long, String, String, () -> Unit) -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tokens = VyoraTheme.tokens
    var subTab by remember { mutableIntStateOf(0) }
    val monthKey = AgencyCalculator.currentMonthKey()
    val bonusEval = remember(agency, members, settings, monthKey) {
        AgencyCalculator.evaluateMonthlyBonus(agency, members, settings, monthKey)
    }

    val copiedCodeMsg = vString(R.string.agency_code_copied_toast)
    val copiedInviteMsg = vString(R.string.agency_invite_copied_toast)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Agency Header & Invite Code Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Business, contentDescription = null, tint = tokens.primary)
                            Text(
                                text = agency.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = (if (agency.isActive()) EmeraldLive else CrimsonError).copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (agency.isActive()) vString(R.string.agency_status_active) else vString(R.string.agency_status_paused),
                                color = if (agency.isActive()) EmeraldLive else CrimsonError,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (agency.description.isNotBlank()) {
                        Text(
                            text = agency.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = tokens.secondary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = vString(R.string.agency_commission_rate, agency.commissionPercent.toInt()),
                                color = tokens.secondary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = tokens.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${members.size} مذيع",
                                color = tokens.primary,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Invite Code Box
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = vString(R.string.agency_invite_code_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = agency.inviteCode,
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                color = AmberGold,
                                modifier = Modifier.testTag("agency_manager_invite_code")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(agency.inviteCode))
                                        onShowToast(copiedCodeMsg)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("agency_copy_code_btn")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(vString(R.string.agency_copy_code_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val inviteText = "انضم الآن إلى وكالة ${agency.name} على تطبيق VYORA باستخدام كود الدعوة: ${agency.inviteCode}"
                                        clipboard.setText(AnnotatedString(inviteText))
                                        onShowToast(copiedInviteMsg)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("agency_copy_invite_btn")
                                ) {
                                    Text(vString(R.string.agency_copy_invite_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(
                                    onClick = {
                                        val inviteText = "انضم الآن إلى وكالة ${agency.name} على تطبيق VYORA باستخدام كود الدعوة: ${agency.inviteCode}"
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, inviteText)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, agency.name))
                                    },
                                    modifier = Modifier.testTag("agency_share_code_btn")
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = vString(R.string.agency_share_code_btn), tint = tokens.secondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Balance & Dues Summary Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AgencyStatBox(
                        title = vString(R.string.agency_available_balance),
                        points = agency.availableBalancePoints,
                        pointValueUsd = settings.pointValueUsd,
                        accent = EmeraldLive,
                        modifier = Modifier.weight(1f)
                    )
                    AgencyStatBox(
                        title = vString(R.string.agency_pending_payouts),
                        points = agency.pendingPayoutPoints,
                        pointValueUsd = settings.pointValueUsd,
                        accent = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AgencyStatBox(
                        title = vString(R.string.agency_paid_out_total),
                        points = agency.totalPaidOutPoints,
                        pointValueUsd = settings.pointValueUsd,
                        accent = tokens.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    AgencyStatBox(
                        title = vString(R.string.agency_total_earned),
                        points = agency.totalEarnedPoints,
                        pointValueUsd = settings.pointValueUsd,
                        accent = tokens.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Monthly Bonus Targets Progress Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AmberGold)
                            Text(
                                text = vString(R.string.agency_monthly_bonus_card, monthKey),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        val statusBadge = when {
                            bonusEval.alreadyClaimed -> vString(R.string.agency_bonus_awarded_badge) to EmeraldLive
                            bonusEval.isEligible -> vString(R.string.agency_bonus_eligible_badge) to tokens.secondary
                            else -> vString(R.string.agency_bonus_in_progress) to AmberGold
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusBadge.second.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = statusBadge.first,
                                color = statusBadge.second,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    TargetProgressRow(
                        label = vString(
                            R.string.agency_target_hosts,
                            bonusEval.activeHostsCount.toInt(),
                            bonusEval.requiredActiveHosts.toInt()
                        ),
                        progress = bonusEval.hostsProgress,
                        met = bonusEval.activeHostsCount >= bonusEval.requiredActiveHosts
                    )
                    TargetProgressRow(
                        label = vString(
                            R.string.agency_target_hours,
                            AgencyCalculator.formatDurationHoursMinutes(bonusEval.monthLiveSeconds, isArabic),
                            (bonusEval.requiredMonthlySeconds / 3600L).toInt()
                        ),
                        progress = bonusEval.hoursProgress,
                        met = bonusEval.monthLiveSeconds >= bonusEval.requiredMonthlySeconds
                    )
                    TargetProgressRow(
                        label = vString(
                            R.string.agency_target_gifts,
                            bonusEval.monthGiftPoints.toInt(),
                            bonusEval.requiredMonthlyGiftPoints.toInt()
                        ),
                        progress = bonusEval.giftPointsProgress,
                        met = bonusEval.monthGiftPoints >= bonusEval.requiredMonthlyGiftPoints
                    )

                    Text(
                        text = vString(
                            R.string.agency_bonus_estimated,
                            bonusEval.calculatedBonusPoints.toInt(),
                            bonusEval.calculatedBonusUsd
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = AmberGold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Manager Sub-tabs
        item {
            TabRow(selectedTabIndex = subTab) {
                Tab(
                    selected = subTab == 0,
                    onClick = { subTab = 0 },
                    text = { Text("${vString(R.string.agency_subtab_hosts)} (${members.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("agency_subtab_hosts")
                )
                Tab(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    text = { Text("${vString(R.string.agency_subtab_requests)} (${joinRequests.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("agency_subtab_requests")
                )
                Tab(
                    selected = subTab == 2,
                    onClick = { subTab = 2 },
                    text = { Text(vString(R.string.agency_subtab_accounts), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("agency_subtab_accounts")
                )
            }
        }

        when (subTab) {
            0 -> {
                if (members.isEmpty()) {
                    item {
                        VyoraEmptyState(
                            icon = Icons.Filled.Group,
                            title = vString(R.string.agency_no_hosts),
                            subtitle = vString(R.string.agency_join_subtitle)
                        )
                    }
                } else {
                    items(members, key = { it.id }) { member ->
                        AgencyMemberCard(member = member)
                    }
                }
            }

            1 -> {
                if (joinRequests.isEmpty()) {
                    item {
                        VyoraEmptyState(
                            icon = Icons.Filled.Group,
                            title = vString(R.string.agency_no_requests),
                            subtitle = vString(R.string.agency_join_subtitle)
                        )
                    }
                } else {
                    items(joinRequests, key = { it.id }) { req ->
                        AgencyJoinRequestCard(request = req, showHostIdentity = true)
                    }
                }
            }

            else -> {
                item {
                    AgencyPayoutRequestCard(
                        agency = agency,
                        pointValueUsd = settings.pointValueUsd,
                        isBusy = isBusy,
                        onSubmit = onRequestPayout
                    )
                }

                if (payouts.isNotEmpty()) {
                    item {
                        Text(
                            text = "سجل طلبات السحب والمراجعة",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(payouts, key = { "pay_${it.id}" }) { payout ->
                        AgencyPayoutRowCard(payout = payout)
                    }
                }

                item {
                    Text(
                        text = vString(R.string.agency_ledger_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (ledger.isEmpty()) {
                    item {
                        Text(
                            text = vString(R.string.agency_no_ledger),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(ledger, key = { "led_${it.id}" }) { entry ->
                        AgencyLedgerRowCard(entry = entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun HostAgencyPortalSection(
    myMembership: AgencyMember?,
    myJoinRequests: List<AgencyJoinRequest>,
    lookedUpAgency: Agency?,
    isBusy: Boolean,
    onCheckCode: (String) -> Unit,
    onClearLookup: () -> Unit,
    onSubmitJoin: (String, String, () -> Unit) -> Unit
) {
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    var codeInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (myMembership != null && myMembership.status == AgencyMember.STATUS_ACTIVE) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = EmeraldLive.copy(alpha = 0.12f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Verified, contentDescription = null, tint = EmeraldLive)
                            Text(
                                text = vString(R.string.agency_member_active_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = myMembership.agencyName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = VyoraTheme.tokens.secondary
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Text(
                            text = "البث هذا الشهر: ${AgencyCalculator.formatDurationHoursMinutes(myMembership.monthLiveSeconds, isArabic)} • الإجمالي: ${AgencyCalculator.formatDurationHoursMinutes(myMembership.liveSecondsTotal, isArabic)} (${myMembership.liveSessionsCount} بث)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "الهدايا المستلمة: ${myMembership.totalGiftsCount} (${myMembership.totalGiftPoints} نقطة) • أرباحك: ${myMembership.hostEarningsPoints} نقطة",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberGold
                        )
                    }
                }
            }
        } else {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = vString(R.string.agency_join_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = vString(R.string.agency_join_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = codeInput,
                                onValueChange = {
                                    codeInput = AgencyCalculator.normalizeInviteCode(it)
                                    onClearLookup()
                                },
                                label = { Text(vString(R.string.agency_code_input_label)) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("agency_join_code_input")
                            )
                            Button(
                                onClick = { onCheckCode(codeInput) },
                                enabled = !isBusy && codeInput.length >= 4,
                                modifier = Modifier.testTag("agency_verify_code_btn")
                            ) {
                                Text(vString(R.string.agency_verify_code_btn))
                            }
                        }

                        if (isBusy) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        }

                        if (lookedUpAgency != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = VyoraTheme.tokens.primary.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = lookedUpAgency.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "مدير الوكالة: @${lookedUpAgency.managerUsername} • ${if (lookedUpAgency.isActive()) vString(R.string.agency_status_active) else vString(R.string.agency_status_paused)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (lookedUpAgency.description.isNotBlank()) {
                                        Text(
                                            text = lookedUpAgency.description,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = noteInput,
                            onValueChange = { noteInput = it.take(400) },
                            label = { Text(vString(R.string.agency_join_note_label)) },
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("agency_join_note_input")
                        )

                        Button(
                            onClick = {
                                onSubmitJoin(codeInput, noteInput) {
                                    codeInput = ""
                                    noteInput = ""
                                }
                            },
                            enabled = !isBusy && codeInput.length >= 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("agency_send_join_btn")
                        ) {
                            Text(vString(R.string.agency_send_join_btn))
                        }
                    }
                }
            }
        }

        if (myJoinRequests.isNotEmpty()) {
            item {
                Text(
                    text = vString(R.string.agency_my_requests_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(myJoinRequests, key = { it.id }) { req ->
                AgencyJoinRequestCard(request = req, showHostIdentity = false)
            }
        }
    }
}

@Composable
private fun AgencyStatBox(
    title: String,
    points: Long,
    pointValueUsd: Double,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val usd = AgencyCalculator.calculateUsd(points, pointValueUsd)
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$points نقطة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = String.format(Locale.US, "$%.2f", usd),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TargetProgressRow(
    label: String,
    progress: Float,
    met: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall)
            if (met) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(16.dp))
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            color = if (met) EmeraldLive else VyoraTheme.tokens.secondary,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        )
    }
}

@Composable
private fun AgencyMemberCard(member: AgencyMember) {
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VyoraAvatar(
                avatarUrl = member.hostAvatarUrl,
                name = member.hostDisplayName.ifBlank { member.hostUsername },
                size = 46.dp
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${member.hostDisplayName.ifBlank { member.hostUsername }} (@${member.hostUsername})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "بث الشهر: ${AgencyCalculator.formatDurationHoursMinutes(member.monthLiveSeconds, isArabic)} • الإجمالي: ${AgencyCalculator.formatDurationHoursMinutes(member.liveSecondsTotal, isArabic)} (${member.liveSessionsCount} جلسة)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "هدايا: ${member.totalGiftsCount} (${member.totalGiftPoints} ن) • عمولة الوكالة: ${member.agencyCommissionPoints} ن",
                    style = MaterialTheme.typography.labelMedium,
                    color = VyoraTheme.tokens.secondary
                )
            }
        }
    }
}

@Composable
private fun AgencyJoinRequestCard(
    request: AgencyJoinRequest,
    showHostIdentity: Boolean
) {
    val (statusLabel, statusColor) = when (request.status) {
        AgencyJoinRequest.STATUS_APPROVED -> vString(R.string.agency_req_status_approved) to EmeraldLive
        AgencyJoinRequest.STATUS_REJECTED -> vString(R.string.agency_req_status_rejected) to CrimsonError
        else -> vString(R.string.agency_req_status_pending) to AmberGold
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showHostIdentity) "@${request.hostUsername}" else request.agencyName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (request.note.isNotBlank()) {
                Text(
                    text = request.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (request.reviewNote.isNotBlank()) {
                Text(
                    text = "ملاحظة الإدارة: ${request.reviewNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
            }
        }
    }
}

@Composable
private fun AgencyPayoutRequestCard(
    agency: Agency,
    pointValueUsd: Double,
    isBusy: Boolean,
    onSubmit: (Long, String, String, () -> Unit) -> Unit
) {
    var pointsStr by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(AgencyPayoutRequest.METHOD_WALLET_TRANSFER) }
    var accountDetails by remember { mutableStateOf("") }

    val parsedPts = pointsStr.toLongOrNull() ?: 0L
    val estUsd = AgencyCalculator.calculateUsd(parsedPts, pointValueUsd)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Payments, contentDescription = null, tint = EmeraldLive)
                Text(
                    text = vString(R.string.agency_payout_request_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "المتاح للسحب: ${agency.availableBalancePoints} نقطة",
                style = MaterialTheme.typography.labelMedium,
                color = EmeraldLive
            )

            OutlinedTextField(
                value = pointsStr,
                onValueChange = { ch -> pointsStr = ch.filter { it.isDigit() } },
                label = { Text(vString(R.string.agency_payout_points_label)) },
                supportingText = {
                    if (parsedPts > 0L) {
                        Text(String.format(Locale.US, "≈ $%.2f", estUsd))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agency_payout_points_input")
            )

            Text(
                text = vString(R.string.agency_payout_method_label),
                style = MaterialTheme.typography.labelMedium
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val methods = listOf(
                    AgencyPayoutRequest.METHOD_WALLET_TRANSFER to R.string.agency_payout_method_wallet,
                    AgencyPayoutRequest.METHOD_VODAFONE_CASH to R.string.agency_payout_method_vfcash,
                    AgencyPayoutRequest.METHOD_INSTAPAY to R.string.agency_payout_method_instapay,
                    AgencyPayoutRequest.METHOD_BANK to R.string.agency_payout_method_bank
                )
                items(methods) { (key, resId) ->
                    FilterChip(
                        selected = method == key,
                        onClick = { method = key },
                        label = { Text(vString(resId)) }
                    )
                }
            }

            if (method != AgencyPayoutRequest.METHOD_WALLET_TRANSFER) {
                OutlinedTextField(
                    value = accountDetails,
                    onValueChange = { accountDetails = it.take(240) },
                    label = { Text(vString(R.string.agency_payout_account_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agency_payout_account_input")
                )
            }

            Button(
                onClick = {
                    onSubmit(parsedPts, method, accountDetails) {
                        pointsStr = ""
                        accountDetails = ""
                    }
                },
                enabled = !isBusy &&
                    agency.isActive() &&
                    parsedPts in 1L..agency.availableBalancePoints &&
                    (method == AgencyPayoutRequest.METHOD_WALLET_TRANSFER || accountDetails.isNotBlank()),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agency_payout_submit_btn")
            ) {
                Text(vString(R.string.agency_payout_submit_btn), color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AgencyPayoutRowCard(payout: AgencyPayoutRequest) {
    val (statusLabel, color) = when (payout.status) {
        AgencyPayoutRequest.STATUS_APPROVED -> vString(R.string.agency_req_status_approved) to EmeraldLive
        AgencyPayoutRequest.STATUS_REJECTED -> vString(R.string.agency_req_status_rejected) to CrimsonError
        else -> vString(R.string.agency_req_status_pending) to AmberGold
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${payout.pointsRequested} نقطة ($${String.format(Locale.US, "%.2f", payout.amountUsd)})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(shape = RoundedCornerShape(6.dp), color = color.copy(alpha = 0.14f)) {
                    Text(
                        text = statusLabel,
                        color = color,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "${payout.method} • ${payout.accountDetails}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (payout.reviewNote.isNotBlank()) {
                Text(text = payout.reviewNote, style = MaterialTheme.typography.labelSmall, color = color)
            }
        }
    }
}

@Composable
private fun AgencyLedgerRowCard(entry: AgencyLedgerEntry) {
    val isDebit = entry.pointsAmount < 0L
    val icon = when (entry.type) {
        AgencyLedgerEntry.TYPE_MONTHLY_BONUS -> Icons.Filled.AutoAwesome
        AgencyLedgerEntry.TYPE_PAYOUT_DEBIT -> Icons.Filled.AccountBalanceWallet
        else -> Icons.Filled.LiveTv
    }
    val tint = when {
        isDebit -> CrimsonError
        entry.type == AgencyLedgerEntry.TYPE_MONTHLY_BONUS -> AmberGold
        else -> EmeraldLive
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.description.ifBlank { entry.type },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (entry.monthKey.isNotBlank()) {
                    Text(
                        text = entry.monthKey,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "${if (entry.pointsAmount >= 0) "+" else ""}${entry.pointsAmount} ن",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tint
            )
        }
    }
}
