package com.example.ui.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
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
import com.example.data.model.AgencyMember
import com.example.data.model.AgencyPayoutRequest
import com.example.data.model.UserProfile
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.vString
import java.util.Locale

@Composable
fun AdminAgenciesTab(
    viewModel: VyoraAppViewModel,
    users: List<UserProfile>,
    settings: AdminSettings,
    onOpenUserProfile: (String) -> Unit
) {
    val agencies by viewModel.adminAgencies.collectAsStateWithLifecycle()
    val members by viewModel.adminAgencyMembers.collectAsStateWithLifecycle()
    val joinRequests by viewModel.adminAgencyJoinRequests.collectAsStateWithLifecycle()
    val payouts by viewModel.adminAgencyPayouts.collectAsStateWithLifecycle()
    val ledger by viewModel.adminAgencyLedger.collectAsStateWithLifecycle()
    val isBusy by viewModel.isAgencyBusy.collectAsStateWithLifecycle()
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl

    val pendingJoins = remember(joinRequests) {
        joinRequests.filter { it.status == AgencyJoinRequest.STATUS_PENDING }
    }
    val pendingPayouts = remember(payouts) {
        payouts.filter { it.status == AgencyPayoutRequest.STATUS_PENDING }
    }

    var editingAgency by remember { mutableStateOf<Agency?>(null) }
    var agencyName by remember { mutableStateOf("") }
    var agencyDesc by remember { mutableStateOf("") }
    var customCode by remember { mutableStateOf("") }
    var commissionStr by remember { mutableStateOf("10") }
    var selectedManager by remember { mutableStateOf<UserProfile?>(null) }
    var showManagerPicker by remember { mutableStateOf(false) }

    var useCustomBonus by remember { mutableStateOf(false) }
    var customBonusPctStr by remember { mutableStateOf("5") }
    var customFlatBonusStr by remember { mutableStateOf("250") }
    var customMinHoursStr by remember { mutableStateOf("20") }
    var customMinHostsStr by remember { mutableStateOf("2") }
    var customMinGiftPtsStr by remember { mutableStateOf("1000") }

    var bonusEnabled by remember(settings.agencyBonusEnabled) { mutableStateOf(settings.agencyBonusEnabled) }
    var minHoursStr by remember(settings.agencyMinMonthlyHours) { mutableStateOf(settings.agencyMinMonthlyHours.toString()) }
    var minHostsStr by remember(settings.agencyMinActiveHosts) { mutableStateOf(settings.agencyMinActiveHosts.toString()) }
    var minGiftPtsStr by remember(settings.agencyMinMonthlyGiftPoints) { mutableStateOf(settings.agencyMinMonthlyGiftPoints.toString()) }
    var defaultBonusPctStr by remember(settings.agencyDefaultBonusPercent) { mutableStateOf(settings.agencyDefaultBonusPercent.toString()) }
    var defaultFlatBonusStr by remember(settings.agencyDefaultFlatBonusPoints) { mutableStateOf(settings.agencyDefaultFlatBonusPoints.toString()) }

    var expandedAgencyId by remember { mutableStateOf<String?>(null) }

    val resetAgencyForm: () -> Unit = {
        editingAgency = null
        agencyName = ""
        agencyDesc = ""
        customCode = ""
        commissionStr = "10"
        selectedManager = null
        useCustomBonus = false
        customBonusPctStr = settings.agencyDefaultBonusPercent.toString()
        customFlatBonusStr = settings.agencyDefaultFlatBonusPoints.toString()
        customMinHoursStr = settings.agencyMinMonthlyHours.toString()
        customMinHostsStr = settings.agencyMinActiveHosts.toString()
        customMinGiftPtsStr = settings.agencyMinMonthlyGiftPoints.toString()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Pending Broadcaster Join Requests (Admin approval required before linking)
        if (pendingJoins.isNotEmpty()) {
            item {
                Text(
                    text = vString(R.string.agency_admin_pending_joins, pendingJoins.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AmberGold
                )
            }
            items(pendingJoins, key = { "ajr_${it.id}" }) { req ->
                AdminJoinReviewCard(
                    request = req,
                    isBusy = isBusy,
                    onApprove = { note -> viewModel.adminReviewAgencyJoinRequest(req, true, note) },
                    onReject = { note -> viewModel.adminReviewAgencyJoinRequest(req, false, note) },
                    onOpenUser = { onOpenUserProfile(req.hostUserId) }
                )
            }
        }

        // 2. Pending Agency Payout Requests (Admin review before disbursement)
        if (pendingPayouts.isNotEmpty()) {
            item {
                Text(
                    text = vString(R.string.agency_admin_pending_payouts, pendingPayouts.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldLive
                )
            }
            items(pendingPayouts, key = { "apr_${it.id}" }) { payout ->
                AdminPayoutReviewCard(
                    payout = payout,
                    isBusy = isBusy,
                    onApprove = { note -> viewModel.adminReviewAgencyPayout(payout, true, note) },
                    onReject = { note -> viewModel.adminReviewAgencyPayout(payout, false, note) }
                )
            }
        }

        // 3. Global Monthly Bonus Rules & Targets
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AmberGold)
                            Text(
                                text = vString(R.string.agency_admin_bonus_rules_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Switch(checked = bonusEnabled, onCheckedChange = { bonusEnabled = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minHostsStr,
                            onValueChange = { ch -> minHostsStr = ch.filter { it.isDigit() } },
                            label = { Text("الحد الأدنى للمذيعين") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minHoursStr,
                            onValueChange = { ch -> minHoursStr = ch.filter { it.isDigit() } },
                            label = { Text("ساعات البث/شهر") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minGiftPtsStr,
                            onValueChange = { ch -> minGiftPtsStr = ch.filter { it.isDigit() } },
                            label = { Text("نقاط الهدايا/شهر") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = defaultBonusPctStr,
                            onValueChange = { ch -> defaultBonusPctStr = ch.filter { it.isDigit() } },
                            label = { Text("نسبة المكافأة %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = defaultFlatBonusStr,
                        onValueChange = { ch -> defaultFlatBonusStr = ch.filter { it.isDigit() } },
                        label = { Text("مكافأة ثابتة عند تحقيق الهدف (نقطة)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            viewModel.adminSaveAgencyBonusSettings(
                                bonusEnabled = bonusEnabled,
                                minMonthlyHours = minHoursStr.toLongOrNull() ?: 20L,
                                minActiveHosts = minHostsStr.toLongOrNull() ?: 2L,
                                minMonthlyGiftPoints = minGiftPtsStr.toLongOrNull() ?: 1000L,
                                defaultBonusPercent = defaultBonusPctStr.toLongOrNull() ?: 5L,
                                defaultFlatBonusPoints = defaultFlatBonusStr.toLongOrNull() ?: 250L
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_save_agency_bonus_rules_btn")
                    ) {
                        Text(vString(R.string.save_changes))
                    }
                }
            }
        }

        // 4. Create / Edit Agency Form
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Business, contentDescription = null, tint = ElectricViolet)
                            Text(
                                text = vString(R.string.agency_admin_create_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (editingAgency != null) {
                            TextButton(onClick = resetAgencyForm) {
                                Text("إلغاء التعديل")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = agencyName,
                        onValueChange = { agencyName = it.take(100) },
                        label = { Text("اسم الوكالة") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_agency_name_input")
                    )
                    OutlinedTextField(
                        value = agencyDesc,
                        onValueChange = { agencyDesc = it.take(500) },
                        label = { Text("وصف الوكالة / الملاحظات") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = { showManagerPicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_pick_agency_manager_btn")
                    ) {
                        Icon(Icons.Filled.PersonSearch, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = selectedManager?.let {
                                "المدير: ${it.displayName.ifBlank { it.username }} (@${it.username})"
                            } ?: vString(R.string.agency_admin_pick_manager),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = commissionStr,
                            onValueChange = { ch -> commissionStr = ch.filter { it.isDigit() } },
                            label = { Text("عمولة الوكالة % (0-50)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_agency_commission_input")
                        )
                        OutlinedTextField(
                            value = customCode,
                            onValueChange = { customCode = AgencyCalculator.normalizeInviteCode(it) },
                            label = { Text("كود دعوة (اختياري)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("تخصيص شروط ومكافآت لهذه الوكالة", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = useCustomBonus, onCheckedChange = { useCustomBonus = it })
                    }

                    if (useCustomBonus) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customBonusPctStr,
                                onValueChange = { ch -> customBonusPctStr = ch.filter { it.isDigit() } },
                                label = { Text("مكافأة %") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customFlatBonusStr,
                                onValueChange = { ch -> customFlatBonusStr = ch.filter { it.isDigit() } },
                                label = { Text("مكافأة ثابتة") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customMinHostsStr,
                                onValueChange = { ch -> customMinHostsStr = ch.filter { it.isDigit() } },
                                label = { Text("أدنى مذيعين") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customMinHoursStr,
                                onValueChange = { ch -> customMinHoursStr = ch.filter { it.isDigit() } },
                                label = { Text("أدنى ساعات") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customMinGiftPtsStr,
                                onValueChange = { ch -> customMinGiftPtsStr = ch.filter { it.isDigit() } },
                                label = { Text("أدنى هدايا") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val mgr = selectedManager ?: return@Button
                            viewModel.adminCreateOrUpdateAgency(
                                existingAgencyId = editingAgency?.id,
                                name = agencyName,
                                description = agencyDesc,
                                manager = mgr,
                                commissionPercent = commissionStr.toLongOrNull() ?: 10L,
                                useCustomBonusRules = useCustomBonus,
                                bonusPercent = customBonusPctStr.toLongOrNull() ?: settings.agencyDefaultBonusPercent,
                                flatBonusPoints = customFlatBonusStr.toLongOrNull() ?: settings.agencyDefaultFlatBonusPoints,
                                minMonthlyHours = customMinHoursStr.toLongOrNull() ?: settings.agencyMinMonthlyHours,
                                minActiveHosts = customMinHostsStr.toLongOrNull() ?: settings.agencyMinActiveHosts,
                                minMonthlyGiftPoints = customMinGiftPtsStr.toLongOrNull() ?: settings.agencyMinMonthlyGiftPoints,
                                customInviteCode = customCode.ifBlank { null },
                                onSaved = { resetAgencyForm() }
                            )
                        },
                        enabled = !isBusy && agencyName.isNotBlank() && selectedManager != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_save_agency_btn")
                    ) {
                        Text(if (editingAgency == null) "إنشاء الوكالة وتوليد الكود" else vString(R.string.save_changes))
                    }
                }
            }
        }

        // 5. Registered Agencies List
        item {
            Text(
                text = vString(R.string.agency_admin_agencies_list, agencies.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(agencies, key = { "ag_${it.id}" }) { agency ->
            val agMembers = members.filter { it.agencyId == agency.id && it.status == AgencyMember.STATUS_ACTIVE }
            val monthKey = AgencyCalculator.currentMonthKey()
            val bonusEval = AgencyCalculator.evaluateMonthlyBonus(agency, agMembers, settings, monthKey)
            val isExpanded = expandedAgencyId == agency.id

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(agency.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "المدير: @${agency.managerUsername} • الكود: ${agency.inviteCode}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberGold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = (if (agency.isActive()) EmeraldLive else CrimsonError).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (agency.isActive()) vString(R.string.agency_status_active) else vString(R.string.agency_status_paused),
                                color = if (agency.isActive()) EmeraldLive else CrimsonError,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "العمولة: ${agency.commissionPercent}% • المذيعون: ${agMembers.size} • بث الشهر: ${AgencyCalculator.formatDurationHoursMinutes(bonusEval.monthLiveSeconds, isArabic)} • هدايا الشهر: ${bonusEval.monthGiftPoints} ن",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "المتاح: ${agency.availableBalancePoints} ن • قيد المراجعة: ${agency.pendingPayoutPoints} ن • المصروف: ${agency.totalPaidOutPoints} ن",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldLive
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                editingAgency = agency
                                agencyName = agency.name
                                agencyDesc = agency.description
                                customCode = agency.inviteCode
                                commissionStr = agency.commissionPercent.toString()
                                selectedManager = users.firstOrNull { it.resolvedUserId() == agency.managerUserId }
                                    ?: UserProfile(
                                        userId = agency.managerUserId,
                                        username = agency.managerUsername,
                                        displayName = agency.managerDisplayName
                                    )
                                useCustomBonus = agency.useCustomBonusRules
                                customBonusPctStr = agency.bonusPercent.toString()
                                customFlatBonusStr = agency.flatBonusPoints.toString()
                                customMinHoursStr = agency.minMonthlyHours.toString()
                                customMinHostsStr = agency.minActiveHosts.toString()
                                customMinGiftPtsStr = agency.minMonthlyGiftPoints.toString()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(vString(R.string.agency_admin_edit_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { viewModel.adminToggleAgencyStatus(agency) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (agency.isActive()) vString(R.string.agency_admin_toggle_pause) else vString(R.string.agency_admin_toggle_activate),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.adminRegenerateAgencyCode(agency) }
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = vString(R.string.agency_regenerate_code_btn), modifier = Modifier.size(16.dp))
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.adminAwardAgencyMonthlyBonus(agency, monthKey) },
                            enabled = !isBusy && agency.isActive() && !bonusEval.alreadyClaimed && bonusEval.isEligible,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = when {
                                    bonusEval.alreadyClaimed -> vString(R.string.agency_bonus_awarded_badge)
                                    bonusEval.isEligible -> "${vString(R.string.agency_admin_award_bonus_btn)} (${bonusEval.calculatedBonusPoints} ن)"
                                    else -> "المكافأة (${bonusEval.calculatedBonusPoints} ن)"
                                },
                                color = Color.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = { expandedAgencyId = if (isExpanded) null else agency.id }
                        ) {
                            Text(if (isExpanded) "إخفاء المذيعين" else "عرض المذيعين (${agMembers.size})")
                        }
                    }

                    if (isExpanded) {
                        HorizontalDivider()
                        if (agMembers.isEmpty()) {
                            Text(
                                text = vString(R.string.agency_no_hosts),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            agMembers.forEach { member ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("@${member.hostUsername}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "بث: ${AgencyCalculator.formatDurationHoursMinutes(member.liveSecondsTotal, isArabic)} • هدايا: ${member.totalGiftPoints} ن",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { viewModel.adminRemoveAgencyMember(member) }) {
                                        Text(vString(R.string.agency_admin_remove_host), color = CrimsonError)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Recent Financial Ledger
        if (ledger.isNotEmpty()) {
            item {
                Text(
                    text = vString(R.string.agency_ledger_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(ledger.take(30), key = { "aled_${it.id}" }) { entry ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${entry.agencyName} • ${entry.description.ifBlank { entry.type }}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = entry.monthKey,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${if (entry.pointsAmount >= 0) "+" else ""}${entry.pointsAmount} ن",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (entry.pointsAmount >= 0) EmeraldLive else CrimsonError
                        )
                    }
                }
            }
        }
    }

    if (showManagerPicker) {
        var search by remember { mutableStateOf("") }
        val filtered = remember(users, search) {
            val q = search.trim().lowercase(Locale.US)
            if (q.isBlank()) users.take(40)
            else users.filter {
                it.username.lowercase(Locale.US).contains(q) ||
                    it.displayName.lowercase(Locale.US).contains(q) ||
                    it.resolvedUserId().lowercase(Locale.US).contains(q)
            }.take(40)
        }
        AlertDialog(
            onDismissRequest = { showManagerPicker = false },
            title = { Text(vString(R.string.agency_admin_pick_manager)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("ابحث بالاسم أو اليوزر...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        items(filtered, key = { it.resolvedUserId() }) { u ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedManager = u
                                        showManagerPicker = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VyoraAvatar(avatarUrl = u.avatarUrl, name = u.username, size = 34.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.displayName.ifBlank { u.username }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("@${u.username}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showManagerPicker = false }) { Text(vString(R.string.dismiss)) }
            }
        )
    }
}

@Composable
private fun AdminJoinReviewCard(
    request: AgencyJoinRequest,
    isBusy: Boolean,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onOpenUser: () -> Unit
) {
    var reviewNote by remember { mutableStateOf("") }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenUser() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VyoraAvatar(avatarUrl = request.hostAvatarUrl, name = request.hostUsername, size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${request.hostDisplayName.ifBlank { request.hostUsername }} (@${request.hostUsername})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "يطلب الانضمام إلى: ${request.agencyName} (${request.inviteCode})",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCyan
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
            OutlinedTextField(
                value = reviewNote,
                onValueChange = { reviewNote = it.take(200) },
                label = { Text("ملاحظة القرار (اختياري)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onApprove(reviewNote) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("موافقة وربط", color = Color.Black, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onReject(reviewNote) },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("رفض", color = CrimsonError)
                }
            }
        }
    }
}

@Composable
private fun AdminPayoutReviewCard(
    payout: AgencyPayoutRequest,
    isBusy: Boolean,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit
) {
    var reviewNote by remember { mutableStateOf("") }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${payout.agencyName} (@${payout.managerUsername})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${payout.pointsRequested} نقطة ($${String.format(Locale.US, "%.2f", payout.amountUsd)}) • ${payout.method}",
                style = MaterialTheme.typography.bodyMedium,
                color = EmeraldLive,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "الحساب: ${payout.accountDetails}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = reviewNote,
                onValueChange = { reviewNote = it.take(200) },
                label = { Text("ملاحظة المراجعة المالية (اختياري)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onApprove(reviewNote) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("اعتماد الصرف", color = Color.Black, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onReject(reviewNote) },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("رفض وإرجاع", color = CrimsonError)
                }
            }
        }
    }
}
