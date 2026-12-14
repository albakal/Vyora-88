package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.model.VyoraChatReport
import com.example.data.model.VyoraRankConfig
import com.example.data.model.VyoraRankDefaults
import com.example.ui.VyoraAppViewModel
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.vString

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAssignUserRankDialog(
    user: UserProfile,
    rankConfigs: List<VyoraRankConfig>,
    isArabic: Boolean,
    onAssign: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedRank by remember(user.userId) {
        mutableIntStateOf(VyoraRankDefaults.normalizeRank(user.vyoraRank))
    }
    val selectedConfig = remember(selectedRank, rankConfigs) {
        VyoraRankDefaults.resolvePermissions(selectedRank, rankConfigs)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Stars, contentDescription = null, tint = AmberGold)
                Text(
                    text = vString(R.string.admin_rank_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${user.displayName} (@${user.username})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (r in VyoraRankDefaults.MIN_RANK..VyoraRankDefaults.MAX_RANK) {
                        FilterChip(
                            selected = selectedRank == r,
                            onClick = { selectedRank = r },
                            label = { Text("$r") },
                            modifier = Modifier.testTag("admin_rank_chip_$r")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = VyoraRankDefaults.formatRankBadgeText(
                                rank = selectedRank,
                                isArabic = isArabic,
                                configs = rankConfigs
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${vString(R.string.admin_perm_change_pseudonym)}: " +
                                if (selectedConfig.canChangePseudonym) "✓" else "✕",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "${vString(R.string.admin_perm_change_avatar)}: " +
                                if (selectedConfig.canChangeAvatar) "✓" else "✕",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "${vString(R.string.admin_perm_send_private)}: " +
                                if (selectedConfig.canSendPrivateChat) "✓" else "✕",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "${vString(R.string.admin_perm_vip_rooms)}: " +
                                if (selectedConfig.canEnterVipRooms) "✓" else "✕",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAssign(selectedRank) },
                modifier = Modifier.testTag("admin_confirm_assign_rank_btn")
            ) {
                Text(vString(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.cancel_action))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminVyoraRanksAndReportsSection(
    viewModel: VyoraAppViewModel,
    isArabic: Boolean,
    onOpenUserProfile: (String) -> Unit
) {
    val rankConfigs by viewModel.vyoraRankConfigs.collectAsStateWithLifecycle()
    val reports by viewModel.vyoraChatReports.collectAsStateWithLifecycle()

    var editableConfigs by remember { mutableStateOf(rankConfigs) }
    var selectedRank by remember { mutableIntStateOf(1) }

    LaunchedEffect(rankConfigs) {
        editableConfigs = rankConfigs
    }

    val activeConfig = remember(editableConfigs, selectedRank) {
        VyoraRankDefaults.resolvePermissions(selectedRank, editableConfigs)
    }

    fun updateActiveConfig(transform: (VyoraRankConfig) -> VyoraRankConfig) {
        editableConfigs = (VyoraRankDefaults.MIN_RANK..VyoraRankDefaults.MAX_RANK).map { rankNum ->
            val current = VyoraRankDefaults.resolvePermissions(rankNum, editableConfigs)
            if (rankNum == selectedRank) transform(current) else current
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Stars, contentDescription = null, tint = AmberGold)
            Text(
                text = vString(R.string.admin_rank_permissions_section),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (r in VyoraRankDefaults.MIN_RANK..VyoraRankDefaults.MAX_RANK) {
                FilterChip(
                    selected = selectedRank == r,
                    onClick = { selectedRank = r },
                    label = { Text("$r") },
                    modifier = Modifier.testTag("admin_config_rank_chip_$r")
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = VyoraRankDefaults.formatRankBadgeText(
                        rank = activeConfig.rank,
                        isArabic = isArabic,
                        configs = editableConfigs
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = if (isArabic) activeConfig.titleAr else activeConfig.titleEn,
                    onValueChange = { updated ->
                        updateActiveConfig { cfg ->
                            if (isArabic) cfg.copy(titleAr = updated.take(40))
                            else cfg.copy(titleEn = updated.take(40))
                        }
                    },
                    label = {
                        Text(if (isArabic) "مسمى الرتبة بالعربية" else "Rank Title (English)")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                RankPermissionSwitchRow(
                    label = vString(R.string.admin_perm_change_pseudonym),
                    checked = activeConfig.canChangePseudonym,
                    testTag = "admin_switch_pseudonym_${activeConfig.rank}",
                    onCheckedChange = { enabled ->
                        updateActiveConfig { it.copy(canChangePseudonym = enabled) }
                    }
                )
                RankPermissionSwitchRow(
                    label = vString(R.string.admin_perm_change_avatar),
                    checked = activeConfig.canChangeAvatar,
                    testTag = "admin_switch_avatar_${activeConfig.rank}",
                    onCheckedChange = { enabled ->
                        updateActiveConfig { it.copy(canChangeAvatar = enabled) }
                    }
                )
                RankPermissionSwitchRow(
                    label = vString(R.string.admin_perm_send_private),
                    checked = activeConfig.canSendPrivateChat,
                    testTag = "admin_switch_private_${activeConfig.rank}",
                    onCheckedChange = { enabled ->
                        updateActiveConfig { it.copy(canSendPrivateChat = enabled) }
                    }
                )
                RankPermissionSwitchRow(
                    label = vString(R.string.admin_perm_vip_rooms),
                    checked = activeConfig.canEnterVipRooms,
                    testTag = "admin_switch_vip_${activeConfig.rank}",
                    onCheckedChange = { enabled ->
                        updateActiveConfig { it.copy(canEnterVipRooms = enabled) }
                    }
                )

                Button(
                    onClick = { viewModel.adminSaveVyoraRankConfigs(editableConfigs) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_save_ranks_configs_btn")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(vString(R.string.admin_save_ranks_btn))
                }
            }
        }

        val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
        val activeUsers by viewModel.activeUsers.collectAsStateWithLifecycle()
        var editWindowMinutesText by remember(adminSettings.chatMessageEditWindowMin) {
            mutableStateOf(adminSettings.chatMessageEditWindowMin.toString())
        }
        var userSearchQuery by remember { mutableStateOf("") }
        var rankAssignTarget by remember { mutableStateOf<UserProfile?>(null) }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isArabic) "مهلة تعديل الرسائل (5 إلى 30 دقيقة)" else "Message Edit Window (5 to 30 mins)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isArabic) "تحديد المدة المسموحة للمستخدم لتعديل رسالته بعد إرسالها (من 5 دقائق إلى نصف ساعة)" else "Set allowed time window for users to edit messages after sending (5m to 30m)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5L, 10L, 15L, 20L, 30L).forEach { preset ->
                        FilterChip(
                            selected = editWindowMinutesText.toLongOrNull() == preset,
                            onClick = { editWindowMinutesText = preset.toString() },
                            label = {
                                Text(if (isArabic) "$preset د" else "${preset}m")
                            },
                            modifier = Modifier.testTag("admin_edit_window_chip_$preset")
                        )
                    }
                }
                OutlinedTextField(
                    value = editWindowMinutesText,
                    onValueChange = { input ->
                        editWindowMinutesText = input.filter { it.isDigit() }.take(2)
                    },
                    label = { Text(if (isArabic) "الدقائق (5 - 30)" else "Minutes (5 - 30)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_edit_window_input")
                )
                Button(
                    onClick = {
                        val mins = (editWindowMinutesText.toLongOrNull() ?: 15L).coerceIn(5L, 30L)
                        editWindowMinutesText = mins.toString()
                        viewModel.adminUpdateChatMessageEditWindow(mins)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_save_edit_window_btn")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "حفظ مهلة التعديل" else "Save Edit Window")
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Stars, contentDescription = null, tint = AmberGold)
                    Text(
                        text = if (isArabic) "إضافة وتعديل رتب الأعضاء (1 – 20)" else "Assign & Edit Member Ranks (1 – 20)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedTextField(
                    value = userSearchQuery,
                    onValueChange = { userSearchQuery = it },
                    placeholder = {
                        Text(if (isArabic) "ابحث بالاسم أو اسم المستخدم…" else "Search by name or @username…")
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_rank_user_search_input")
                )
                val matchingUsers = remember(activeUsers, userSearchQuery) {
                    val q = userSearchQuery.trim()
                    val base = activeUsers.filter { !it.isHiddenFromPlatform() }
                    val filtered = if (q.isBlank()) base else base.filter {
                        it.displayName.contains(q, ignoreCase = true) ||
                            it.username.contains(q, ignoreCase = true) ||
                            it.userId.contains(q, ignoreCase = true)
                    }
                    filtered.take(8)
                }
                if (matchingUsers.isEmpty()) {
                    Text(
                        text = if (isArabic) "لا يوجد أعضاء مطابقون للبحث" else "No matching users found",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    matchingUsers.forEach { member ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { rankAssignTarget = member }
                                .testTag("admin_quick_rank_user_${member.resolvedUserId()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = member.displayName.ifBlank { member.username }.ifBlank { member.resolvedUserId().take(8) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (member.username.isNotBlank()) {
                                        Text(
                                            text = "@${member.username}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { rankAssignTarget = member },
                                    modifier = Modifier.testTag("admin_quick_set_rank_btn_${member.resolvedUserId()}")
                                ) {
                                    Icon(Icons.Filled.Stars, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(vString(R.string.admin_set_rank_btn, VyoraRankDefaults.normalizeRank(member.vyoraRank)))
                                }
                            }
                        }
                    }
                }
            }
        }

        rankAssignTarget?.let { target ->
            AdminAssignUserRankDialog(
                user = target,
                rankConfigs = rankConfigs,
                isArabic = isArabic,
                onAssign = { chosenRank ->
                    viewModel.adminSetUserVyoraRank(target.resolvedUserId(), chosenRank)
                    rankAssignTarget = null
                },
                onDismiss = { rankAssignTarget = null }
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Flag, contentDescription = null, tint = CrimsonError)
            Text(
                text = vString(R.string.admin_rank_reports_section, reports.size),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (reports.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isArabic) "لا توجد بلاغات شات فيورا حالياً" else "No Vyora Chat reports yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            reports.forEach { report ->
                AdminVyoraChatReportCard(
                    report = report,
                    isArabic = isArabic,
                    onOpenUserProfile = onOpenUserProfile,
                    onResolve = { ban ->
                        viewModel.adminResolveVyoraChatReport(
                            reportId = report.id,
                            newStatus = "resolved",
                            banUser = ban,
                            reportedUserId = report.reportedUserId
                        )
                    },
                    onDismissReport = {
                        viewModel.adminResolveVyoraChatReport(
                            reportId = report.id,
                            newStatus = "dismissed"
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun RankPermissionSwitchRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun AdminVyoraChatReportCard(
    report: VyoraChatReport,
    isArabic: Boolean,
    onOpenUserProfile: (String) -> Unit,
    onResolve: (banUser: Boolean) -> Unit,
    onDismissReport: () -> Unit
) {
    val statusColor = when (report.status) {
        "resolved" -> EmeraldLive
        "dismissed" -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> CrimsonError
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_vyora_report_${report.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "@${report.reportedUsername.ifBlank { report.reportedUserId.take(8) }}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            if (report.reportedUserId.isNotBlank()) {
                                onOpenUserProfile(report.reportedUserId)
                            }
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = report.status.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = if (isArabic) {
                    "المُبلّغ: ${report.reporterUsername.ifBlank { report.reporterId.take(8) }} • السبب: ${report.reason}"
                } else {
                    "Reporter: ${report.reporterUsername.ifBlank { report.reporterId.take(8) }} • Reason: ${report.reason}"
                },
                style = MaterialTheme.typography.bodySmall
            )
            if (report.details.isNotBlank()) {
                Text(
                    text = report.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (report.status == "pending") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onResolve(false) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp), tint = EmeraldLive)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isArabic) "قبول" else "Resolve", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onDismissReport,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isArabic) "تجاهل" else "Dismiss", maxLines = 1)
                    }
                    Button(
                        onClick = { onResolve(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isArabic) "حظر" else "Ban", maxLines = 1)
                    }
                }
            }
        }
    }
}
