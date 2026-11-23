package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AdCampaign
import com.example.data.model.AdminSettings
import com.example.data.model.SupportTicket
import com.example.data.model.VideoPost
import com.example.media.formatCompactCount
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.StandaloneVideoPlayer
import com.example.ui.profile.SupportMessageBubble
import com.example.ui.profile.SupportTicketStatusBadge
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.vString

@Composable
fun ReportedVideoPreviewDialog(
    video: VideoPost,
    onRemoveVideo: (String) -> Unit,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(vString(R.string.report_video_preview_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "@${video.creatorUsername.ifBlank { video.userId.take(8) }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (video.status == "active") EmeraldLive.copy(alpha = 0.16f) else CrimsonError.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (video.status == "active") {
                                vString(R.string.report_video_status_active)
                            } else {
                                vString(R.string.report_video_status_removed)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (video.status == "active") EmeraldLive else CrimsonError,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (video.videoUrl.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(9f / 14f)
                            .heightIn(max = 320.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        StandaloneVideoPlayer(
                            videoUrl = video.videoUrl,
                            useController = true,
                            loop = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Text(
                        text = vString(R.string.report_video_missing_url),
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonError
                    )
                }

                if (video.caption.isNotBlank()) {
                    Text(text = video.caption, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    text = "${formatCompactCount(video.viewsCount)} views • ${formatCompactCount(video.likesCount)} likes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (video.status == "active") {
                Button(
                    onClick = {
                        onRemoveVideo(video.id)
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                    modifier = Modifier.testTag("preview_remove_reported_video_btn")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(vString(R.string.remove_content))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onClose, modifier = Modifier.testTag("preview_close_reported_video_btn")) {
                Text(vString(R.string.dismiss))
            }
        }
    )
}

@Composable
fun AdminSupportSection(
    viewModel: VyoraAppViewModel,
    settings: AdminSettings
) {
    val tickets by viewModel.adminSupportTickets.collectAsStateWithLifecycle()
    val isSupportBusy by viewModel.isSupportBusy.collectAsStateWithLifecycle()

    var supportEnabled by remember(settings.supportEnabled) { mutableStateOf(settings.supportEnabled) }
    var aiAutoEnabled by remember(settings.supportAiAutoReplyEnabled) { mutableStateOf(settings.supportAiAutoReplyEnabled) }
    var welcomeNote by remember(settings.supportWelcomeMessage) { mutableStateOf(settings.supportWelcomeMessage) }
    var activeTicketId by remember { mutableStateOf<String?>(null) }
    val selectedTicket = remember(tickets, activeTicketId) {
        tickets.firstOrNull { it.id == activeTicketId }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = NeonCyan)
                        Text(
                            text = vString(R.string.admin_support_controls_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = vString(R.string.admin_support_enabled_label),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = supportEnabled,
                            onCheckedChange = { supportEnabled = it },
                            modifier = Modifier.testTag("admin_support_enabled_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = vString(R.string.admin_support_ai_label),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = aiAutoEnabled,
                            onCheckedChange = { aiAutoEnabled = it },
                            modifier = Modifier.testTag("admin_support_ai_switch")
                        )
                    }
                    OutlinedTextField(
                        value = welcomeNote,
                        onValueChange = { welcomeNote = it },
                        label = { Text(vString(R.string.admin_support_welcome_label)) },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_support_welcome_input")
                    )
                    Button(
                        onClick = {
                            viewModel.adminSaveSupportSettings(
                                supportEnabled = supportEnabled,
                                aiAutoReplyEnabled = aiAutoEnabled,
                                welcomeMessage = welcomeNote
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_save_support_settings_btn")
                    ) {
                        Text(vString(R.string.admin_save_support_settings_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text(
                text = vString(R.string.admin_support_tickets_title, tickets.size),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (tickets.isEmpty()) {
            item {
                Text(
                    text = vString(R.string.admin_support_no_tickets),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(tickets, key = { it.id }) { ticket ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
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
                                Text(
                                    text = ticket.subject.ifBlank { "Support Inquiry" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "@${ticket.username.ifBlank { ticket.userId.take(8) }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan
                                )
                            }
                            SupportTicketStatusBadge(ticket = ticket)
                        }
                        if (ticket.lastMessage.isNotBlank()) {
                            Text(
                                text = ticket.lastMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { activeTicketId = ticket.id },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier.testTag("admin_open_support_ticket_${ticket.id}")
                            ) {
                                Text(
                                    if (ticket.handledByHuman) vString(R.string.support_open_thread_btn)
                                    else vString(R.string.support_join_reply_btn)
                                )
                            }
                            if (ticket.status != "resolved") {
                                OutlinedButton(
                                    onClick = { viewModel.resolveSupportTicket(ticket.id) },
                                    modifier = Modifier.testTag("admin_resolve_support_ticket_${ticket.id}")
                                ) {
                                    Text(vString(R.string.support_resolve_btn))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedTicket != null) {
        AdminSupportReplyDialog(
            ticket = selectedTicket,
            viewModel = viewModel,
            isBusy = isSupportBusy,
            onDismiss = { activeTicketId = null }
        )
    }
}

@Composable
private fun AdminSupportReplyDialog(
    ticket: SupportTicket,
    viewModel: VyoraAppViewModel,
    isBusy: Boolean,
    onDismiss: () -> Unit
) {
    val messages by viewModel.observeSupportMessages(ticket.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var replyText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(ticket.subject.ifBlank { "Support Inquiry" })
                Text(
                    text = "@${ticket.username.ifBlank { ticket.userId.take(8) }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SupportTicketStatusBadge(ticket = ticket)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        SupportMessageBubble(message = msg)
                    }
                }
                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    placeholder = { Text(vString(R.string.support_moderator_reply_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_support_reply_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = replyText.trim()
                    if (clean.isNotEmpty() && !isBusy) {
                        replyText = ""
                        viewModel.moderatorJoinAndReplySupport(ticket.id, clean)
                    }
                },
                enabled = replyText.isNotBlank() && !isBusy,
                modifier = Modifier.testTag("admin_support_send_reply_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(vString(R.string.support_send_reply_btn))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ticket.status != "resolved") {
                    TextButton(
                        onClick = {
                            viewModel.resolveSupportTicket(ticket.id)
                            onDismiss()
                        }
                    ) {
                        Text(vString(R.string.support_resolve_btn))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(vString(R.string.dismiss))
                }
            }
        }
    )
}

@Composable
fun AdminAdsSection(
    viewModel: VyoraAppViewModel,
    settings: AdminSettings
) {
    val allAds by viewModel.adminAds.collectAsStateWithLifecycle()

    var adsEnabled by remember(settings.adsEnabled) { mutableStateOf(settings.adsEnabled) }
    var interstitialPrice by remember(settings.interstitialAdPricePoints) {
        mutableStateOf(settings.interstitialAdPricePoints.toString())
    }
    var bannerPrice by remember(settings.bannerAdPricePoints) {
        mutableStateOf(settings.bannerAdPricePoints.toString())
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = AmberGold)
                        Text(
                            text = vString(R.string.ad_admin_controls_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = vString(R.string.ad_admin_enabled_label),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = adsEnabled,
                            onCheckedChange = { adsEnabled = it },
                            modifier = Modifier.testTag("admin_ads_enabled_switch")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = interstitialPrice,
                            onValueChange = { interstitialPrice = it },
                            label = { Text(vString(R.string.ad_admin_interstitial_price_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_interstitial_price_input")
                        )
                        OutlinedTextField(
                            value = bannerPrice,
                            onValueChange = { bannerPrice = it },
                            label = { Text(vString(R.string.ad_admin_banner_price_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_banner_price_input")
                        )
                    }
                    Button(
                        onClick = {
                            viewModel.adminSaveAdSettings(
                                adsEnabled = adsEnabled,
                                interstitialAdPricePoints = interstitialPrice.toLongOrNull() ?: settings.interstitialAdPricePoints,
                                bannerAdPricePoints = bannerPrice.toLongOrNull() ?: settings.bannerAdPricePoints
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = Color.Black),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_save_ad_settings_btn")
                    ) {
                        Text(vString(R.string.ad_admin_save_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text(
                text = vString(R.string.ad_admin_campaigns_title, allAds.size),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        items(allAds, key = { it.id }) { ad: AdCampaign ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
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
                            Text(ad.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "@${ad.username} • ${ad.adType.uppercase()} • ${ad.pointsCost} pts",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan
                            )
                        }
                        Text(
                            text = ad.status.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = when (ad.status) {
                                "active" -> EmeraldLive
                                "rejected" -> CrimsonError
                                else -> AmberGold
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(ad.details, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = vString(R.string.ad_stats_line, ad.impressionsCount.toInt(), ad.clicksCount.toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (ad.status != "active") {
                            Button(
                                onClick = { viewModel.adminUpdateAdStatus(ad.id, "active") },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                modifier = Modifier.testTag("admin_activate_ad_${ad.id}")
                            ) {
                                Text(vString(R.string.ad_resume_btn))
                            }
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.adminUpdateAdStatus(ad.id, "paused") },
                                modifier = Modifier.testTag("admin_pause_ad_${ad.id}")
                            ) {
                                Text(vString(R.string.ad_pause_btn))
                            }
                        }
                        if (ad.status != "rejected") {
                            TextButton(
                                onClick = { viewModel.adminUpdateAdStatus(ad.id, "rejected") },
                                modifier = Modifier.testTag("admin_reject_ad_${ad.id}")
                            ) {
                                Text(vString(R.string.ad_admin_reject_btn), color = CrimsonError)
                            }
                        }
                    }
                }
            }
        }
    }
}
