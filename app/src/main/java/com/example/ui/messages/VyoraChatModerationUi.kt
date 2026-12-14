package com.example.ui.messages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.model.VyoraChatUserProfile
import com.example.data.model.VyoraPrivateChat
import com.example.data.model.VyoraRankConfig
import com.example.data.model.VyoraRankDefaults
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.vString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val RedRosePrimary = Color(0xFFB71C1C)
internal val RedRoseDark = Color(0xFF7F001D)
internal val RedRoseAccent = Color(0xFFD81B60)
internal val RedRoseSoftBg = Color(0xFFFFF1F3)
internal val RedRoseCardBorder = Color(0xFFF2B3BE)
internal val RedRoseInk = Color(0xFF3E0B18)
internal val RedRoseMuted = Color(0xFF7E4150)

@Composable
fun VyoraMemberChoiceDialog(
    memberName: String,
    memberAvatarUrl: String,
    memberRank: Int,
    rankConfigs: List<VyoraRankConfig>,
    isArabic: Boolean,
    onViewProfile: () -> Unit,
    onSendMessage: () -> Unit,
    onReportMember: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RedRoseSoftBg,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = onReportMember,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("vyora_choice_report_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Flag,
                            contentDescription = vString(R.string.vyora_chat_report_flag_cd),
                            tint = RedRosePrimary
                        )
                    }
                }
                VyoraAvatar(avatarUrl = memberAvatarUrl, name = memberName, size = 64.dp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = memberName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = RedRoseInk,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RedRosePrimary.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "🌹 ${VyoraRankDefaults.formatRankBadgeText(memberRank, isArabic, rankConfigs)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = RedRosePrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSendMessage,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RedRosePrimary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("vyora_choice_send_message_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(vString(R.string.vyora_chat_send_private_btn), fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onViewProfile,
                    border = BorderStroke(1.dp, RedRosePrimary.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("vyora_choice_view_profile_btn")
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = RedRosePrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = vString(R.string.vyora_chat_view_profile_btn),
                        color = RedRosePrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.vyora_chat_close_preview), color = RedRoseMuted)
            }
        }
    )
}

@Composable
fun VyoraChatUserProfileDialog(
    memberName: String,
    memberPseudonym: String,
    memberAvatarUrl: String,
    memberAge: Int,
    memberCountry: String,
    memberBirthdate: String,
    memberRank: Int,
    rankConfigs: List<VyoraRankConfig>,
    isArabic: Boolean,
    isBlocked: Boolean,
    canChat: Boolean,
    isSelf: Boolean = false,
    onEditOwnProfile: (() -> Unit)? = null,
    onToggleBlock: () -> Unit,
    onReportMember: () -> Unit,
    onChatReply: () -> Unit,
    onClearChat: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RedRoseSoftBg,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isSelf) {
                        IconButton(
                            onClick = onReportMember,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("vyora_profile_report_flag_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Flag,
                                contentDescription = vString(R.string.vyora_chat_report_flag_cd),
                                tint = RedRosePrimary
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(48.dp))
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = vString(R.string.vyora_chat_close_preview),
                            tint = RedRoseMuted
                        )
                    }
                }
                VyoraAvatar(avatarUrl = memberAvatarUrl, name = memberName, size = 76.dp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = memberName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = RedRoseInk
                )
                if (memberPseudonym.isNotBlank() && memberPseudonym != memberName) {
                    Text(
                        text = "@$memberPseudonym",
                        style = MaterialTheme.typography.bodySmall,
                        color = RedRoseMuted
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RedRosePrimary
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Stars, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = VyoraRankDefaults.formatRankBadgeText(memberRank, isArabic, rankConfigs),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (memberAge > 0 || memberCountry.isNotBlank() || memberBirthdate.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, RedRoseCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (memberAge > 0) {
                                    Text(
                                        text = vString(R.string.vyora_chat_age_label, memberAge),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = RedRoseInk
                                    )
                                }
                                if (memberCountry.isNotBlank()) {
                                    Text(
                                        text = vString(R.string.vyora_chat_country_label, memberCountry),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = RedRosePrimary
                                    )
                                }
                            }
                            if (memberBirthdate.isNotBlank()) {
                                Text(
                                    text = memberBirthdate,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RedRoseMuted
                                )
                            }
                        }
                    }
                }

                if (canChat && !isBlocked) {
                    Button(
                        onClick = onChatReply,
                        colors = ButtonDefaults.buttonColors(containerColor = RedRosePrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("vyora_profile_chat_reply_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.vyora_chat_reply_chat_btn), fontWeight = FontWeight.Bold)
                    }
                }



                if (isSelf && onEditOwnProfile != null) {
                    Button(
                        onClick = onEditOwnProfile,
                        colors = ButtonDefaults.buttonColors(containerColor = RedRosePrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("vyora_profile_edit_self_btn")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.vyora_chat_edit_profile), fontWeight = FontWeight.Bold)
                    }
                }

                if (!isSelf) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onToggleBlock,
                            border = BorderStroke(1.dp, RedRosePrimary.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("vyora_profile_block_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (isBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                contentDescription = null,
                                tint = RedRosePrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isBlocked) vString(R.string.unblock_user) else vString(R.string.block_user),
                                color = RedRosePrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (onClearChat != null) {
                            OutlinedButton(
                                onClick = onClearChat,
                                border = BorderStroke(1.dp, RedRoseCardBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("vyora_profile_clear_chat_btn")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = RedRoseInk, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = vString(R.string.vyora_chat_clear_chat_btn),
                                    color = RedRoseInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun VyoraReportUserDialog(
    reportedUsername: String,
    onSubmit: (reason: String, details: String) -> Unit,
    onDismiss: () -> Unit
) {
    val reasons = listOf(
        vString(R.string.vyora_chat_report_reason_abuse),
        vString(R.string.vyora_chat_report_reason_inappropriate),
        vString(R.string.vyora_chat_report_reason_harassment),
        vString(R.string.vyora_chat_report_reason_impersonation),
        vString(R.string.vyora_chat_report_reason_other)
    )
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RedRoseSoftBg,
        icon = {
            Icon(Icons.Filled.Flag, contentDescription = null, tint = RedRosePrimary)
        },
        title = {
            Text(
                text = vString(R.string.vyora_chat_report_title),
                fontWeight = FontWeight.Bold,
                color = RedRoseInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = vString(R.string.vyora_chat_report_subtitle, reportedUsername),
                    style = MaterialTheme.typography.bodySmall,
                    color = RedRoseMuted
                )
                reasons.forEach { reason ->
                    FilterChip(
                        selected = selectedReason == reason,
                        onClick = { selectedReason = reason },
                        label = { Text(reason) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text(vString(R.string.vyora_chat_report_details_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedReason, details.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = RedRosePrimary, contentColor = Color.White),
                modifier = Modifier.testTag("vyora_report_submit_btn")
            ) {
                Text(vString(R.string.vyora_chat_report_submit_btn), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.dismiss), color = RedRoseMuted)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VyoraPrivateInboxSheet(
    chats: List<VyoraPrivateChat>,
    currentUserId: String,
    blockedIds: Set<String>,
    chatProfilesMap: Map<String, VyoraChatUserProfile>,
    activeUsersMap: Map<String, UserProfile>,
    rankConfigs: List<VyoraRankConfig>,
    isArabic: Boolean,
    onSelectSenderForActions: (chat: VyoraPrivateChat, peerId: String, peerName: String, peerAvatar: String) -> Unit,
    onReportChat: (chat: VyoraPrivateChat, peerId: String, peerName: String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = RedRoseSoftBg,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(RedRoseDark, RedRosePrimary, RedRoseAccent)))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = vString(R.string.vyora_chat_private_inbox_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(text = "🌹❤️", fontSize = 22.sp)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = vString(R.string.vyora_chat_private_inbox_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }

            if (chats.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = vString(R.string.vyora_chat_private_inbox_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RedRoseInk,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(chats, key = { it.id }) { chat ->
                        val peerId = chat.peerIdFor(currentUserId)
                        val chatProf = chatProfilesMap[peerId]
                        val platformUser = activeUsersMap[peerId]
                        val peerName = chatProf?.pseudonym?.ifBlank { chatProf.name }
                            ?: chat.peerNameFor(currentUserId).ifBlank {
                                platformUser?.displayName?.ifBlank { platformUser.username }.orEmpty()
                            }.ifBlank { "عضو فيورا" }
                        val peerAvatar = chatProf?.avatarUri?.ifBlank { chat.peerAvatarFor(currentUserId) }
                            ?: chat.peerAvatarFor(currentUserId).ifBlank { platformUser?.avatarUrl.orEmpty() }
                        val peerRank = chatProf?.rank ?: platformUser?.vyoraRank ?: 1
                        val unread = chat.unreadCountFor(currentUserId)
                        val isBlocked = peerId in blockedIds
                        val clearedAt = chat.clearedAtMsFor(currentUserId)
                        val visibleLastMsg = if (chat.lastMessageAtMs > clearedAt) chat.lastMessage else ""
                        val timeText = remember(chat.lastMessageAtMs) {
                            if (chat.lastMessageAtMs > 0L) {
                                SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(chat.lastMessageAtMs))
                            } else ""
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (unread > 0) Color.White else Color(0xFFFFF8F9),
                            border = BorderStroke(
                                width = if (unread > 0) 1.5.dp else 1.dp,
                                color = if (unread > 0) RedRosePrimary else RedRoseCardBorder
                            ),
                            shadowElevation = if (unread > 0) 3.dp else 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSenderForActions(chat, peerId, peerName, peerAvatar) }
                                .testTag("vyora_private_inbox_row_$peerId")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box {
                                    VyoraAvatar(avatarUrl = peerAvatar, name = peerName, size = 48.dp)
                                    Text(
                                        text = "🌹",
                                        fontSize = 13.sp,
                                        modifier = Modifier.align(Alignment.BottomEnd)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = peerName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = RedRoseInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = RedRosePrimary.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = "V$peerRank",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = RedRosePrimary,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                        if (isBlocked) {
                                            Icon(
                                                imageVector = Icons.Filled.Block,
                                                contentDescription = null,
                                                tint = RedRosePrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = visibleLastMsg.ifBlank { "🌹 " + VyoraRankDefaults.formatRankBadgeText(peerRank, isArabic, rankConfigs) },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (unread > 0) RedRosePrimary else RedRoseMuted,
                                        fontWeight = if (unread > 0) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    if (timeText.isNotBlank()) {
                                        Text(
                                            text = timeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RedRoseMuted
                                        )
                                    }
                                    if (unread > 0) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(RedRosePrimary)
                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = if (unread > 99) "99+" else unread.toString(),
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { onReportChat(chat, peerId, peerName) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("vyora_inbox_report_flag_$peerId")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Flag,
                                        contentDescription = vString(R.string.vyora_chat_report_flag_cd),
                                        tint = RedRosePrimary.copy(alpha = 0.8f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = RedRoseCardBorder.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
