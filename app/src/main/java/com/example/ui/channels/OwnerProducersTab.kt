package com.example.ui.channels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.ChannelProducer
import com.example.data.model.UserProfile
import com.example.data.model.VyoraChannel
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerProducersTab(
    channel: VyoraChannel,
    producers: List<ChannelProducer>,
    activeUsers: List<UserProfile>,
    verifiedUserIds: Set<String>,
    isBusy: Boolean,
    viewModel: VyoraAppViewModel
) {
    val tokens = VyoraTheme.tokens
    var showAddDialog by remember { mutableStateOf(false) }
    var editingProducer by remember { mutableStateOf<ChannelProducer?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = tokens.secondary)
                        Text(
                            text = vString(R.string.producers_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = vString(R.string.producers_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        enabled = !isBusy,
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("owner_add_producer_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(vString(R.string.producers_add_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (producers.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Text(
                        text = vString(R.string.producers_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(producers, key = { "producer_${it.userId}" }) { producer ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.22f)),
                    modifier = Modifier.testTag("producer_card_${producer.userId}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VyoraAvatar(
                                avatarUrl = producer.avatarUrl,
                                name = producer.displayName.ifBlank { producer.username },
                                size = 46.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = producer.displayName.ifBlank { "@${producer.username}" },
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (producer.userId in verifiedUserIds) {
                                        VerifiedBlueBadge(size = 14.dp)
                                    }
                                }
                                Text(
                                    text = buildString {
                                        if (producer.username.isNotBlank()) append("@${producer.username}")
                                        if (producer.roleTitle.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(producer.roleTitle)
                                        }
                                        if (producer.specialty.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(producer.specialty)
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.secondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { editingProducer = producer },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("edit_producer_${producer.userId}")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = vString(R.string.producers_edit_title))
                            }
                            IconButton(
                                onClick = { viewModel.removeChannelProducer(channel.id, producer.userId) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("delete_producer_${producer.userId}")
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = vString(R.string.delete),
                                    tint = CrimsonError
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (producer.canAddPrograms) {
                                ProducerPermissionPill(vString(R.string.producers_perm_add_programs))
                            }
                            if (producer.canEditSchedule) {
                                ProducerPermissionPill(vString(R.string.producers_perm_edit_schedule))
                            }
                            if (producer.canStartLive) {
                                ProducerPermissionPill(vString(R.string.producers_perm_start_live))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingProducer != null) {
        ProducerEditorDialog(
            channel = channel,
            initialProducer = editingProducer,
            existingProducerIds = producers.map { it.userId }.toSet(),
            activeUsers = activeUsers,
            verifiedUserIds = verifiedUserIds,
            isBusy = isBusy,
            onDismiss = {
                showAddDialog = false
                editingProducer = null
            },
            onSave = { user, roleTitle, specialty, canAdd, canEditSched, canLive ->
                viewModel.upsertChannelProducer(
                    channel = channel,
                    targetUser = user,
                    roleTitle = roleTitle,
                    specialty = specialty,
                    canAddPrograms = canAdd,
                    canEditSchedule = canEditSched,
                    canStartLive = canLive,
                    onDone = {
                        showAddDialog = false
                        editingProducer = null
                    }
                )
            }
        )
    }
}

@Composable
private fun ProducerPermissionPill(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = EmeraldLive.copy(alpha = 0.16f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = EmeraldLive,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ProducerEditorDialog(
    channel: VyoraChannel,
    initialProducer: ChannelProducer?,
    existingProducerIds: Set<String>,
    activeUsers: List<UserProfile>,
    verifiedUserIds: Set<String>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        user: UserProfile,
        roleTitle: String,
        specialty: String,
        canAddPrograms: Boolean,
        canEditSchedule: Boolean,
        canStartLive: Boolean
    ) -> Unit
) {
    val tokens = VyoraTheme.tokens
    var searchQuery by remember { mutableStateOf("") }
    var selectedUser by remember(initialProducer) {
        mutableStateOf(
            initialProducer?.let { p ->
                activeUsers.firstOrNull { (it.userId.ifBlank { it.id }) == p.userId } ?: UserProfile(
                    userId = p.userId,
                    username = p.username,
                    displayName = p.displayName,
                    avatarUrl = p.avatarUrl
                )
            }
        )
    }
    var roleTitle by remember(initialProducer) { mutableStateOf(initialProducer?.roleTitle.orEmpty()) }
    var specialty by remember(initialProducer) { mutableStateOf(initialProducer?.specialty.orEmpty()) }
    var canAddPrograms by remember(initialProducer) { mutableStateOf(initialProducer?.canAddPrograms ?: true) }
    var canEditSchedule by remember(initialProducer) { mutableStateOf(initialProducer?.canEditSchedule ?: true) }
    var canStartLive by remember(initialProducer) { mutableStateOf(initialProducer?.canStartLive ?: false) }

    val candidateUsers = remember(activeUsers, searchQuery, channel.ownerUserId, existingProducerIds) {
        val q = searchQuery.trim().lowercase()
        activeUsers
            .filter { (it.userId.ifBlank { it.id }).isNotBlank() && (it.userId.ifBlank { it.id }) != channel.ownerUserId }
            .filter { u ->
                q.isEmpty() ||
                    u.username.lowercase().contains(q) ||
                    u.displayName.lowercase().contains(q)
            }
            .sortedBy { (it.userId.ifBlank { it.id }) in existingProducerIds }
            .take(25)
    }

    val quickRoles = listOf("مخرج", "مذيع", "معد برامج", "محرر محتوى")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .widthIn(max = 520.dp)
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = vString(R.string.producers_edit_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                if (initialProducer == null) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        label = { Text(vString(R.string.producers_search_users_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("producer_user_search_input")
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(candidateUsers, key = { it.userId.ifBlank { it.id } }) { user ->
                            val userEffectiveId = user.userId.ifBlank { user.id }
                            val isSelected = selectedUser?.let { it.userId.ifBlank { it.id } } == userEffectiveId
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) tokens.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = if (isSelected) BorderStroke(1.2.dp, tokens.primary) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedUser = user }
                                    .testTag("pick_producer_user_${userEffectiveId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    VyoraAvatar(
                                        avatarUrl = user.avatarUrl,
                                        name = user.displayName.ifBlank { user.username },
                                        size = 36.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = user.displayName.ifBlank { "@${user.username}" },
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (userEffectiveId in verifiedUserIds) {
                                                VerifiedBlueBadge(size = 13.dp)
                                            }
                                        }
                                        Text(
                                            text = "@${user.username}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isSelected) {
                                        Text("✓", color = tokens.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.primary.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VyoraAvatar(
                                avatarUrl = initialProducer.avatarUrl,
                                name = initialProducer.displayName.ifBlank { initialProducer.username },
                                size = 40.dp
                            )
                            Column {
                                Text(
                                    text = initialProducer.displayName.ifBlank { "@${initialProducer.username}" },
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "@${initialProducer.username}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quickRoles) { r ->
                        FilterChip(
                            selected = roleTitle == r,
                            onClick = { roleTitle = r },
                            label = { Text(r) }
                        )
                    }
                }

                OutlinedTextField(
                    value = roleTitle,
                    onValueChange = { roleTitle = it },
                    label = { Text(vString(R.string.producers_role_title_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("producer_role_input")
                )

                OutlinedTextField(
                    value = specialty,
                    onValueChange = { specialty = it },
                    label = { Text(vString(R.string.producers_specialty_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("producer_specialty_input")
                )

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(vString(R.string.producers_perm_add_programs), modifier = Modifier.weight(1f))
                    Switch(
                        checked = canAddPrograms,
                        onCheckedChange = { canAddPrograms = it },
                        modifier = Modifier.testTag("producer_perm_add_programs_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(vString(R.string.producers_perm_edit_schedule), modifier = Modifier.weight(1f))
                    Switch(
                        checked = canEditSchedule,
                        onCheckedChange = { canEditSchedule = it },
                        modifier = Modifier.testTag("producer_perm_edit_schedule_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(vString(R.string.producers_perm_start_live), modifier = Modifier.weight(1f))
                    Switch(
                        checked = canStartLive,
                        onCheckedChange = { canStartLive = it },
                        modifier = Modifier.testTag("producer_perm_start_live_switch")
                    )
                }

                val target = selectedUser
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(vString(R.string.dismiss))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = !isBusy && target != null && (canAddPrograms || canEditSchedule || canStartLive),
                        onClick = {
                            if (target != null) {
                                onSave(target, roleTitle, specialty, canAddPrograms, canEditSchedule, canStartLive)
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("producer_save_confirm_btn")
                    ) {
                        Text(vString(R.string.producers_save_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
