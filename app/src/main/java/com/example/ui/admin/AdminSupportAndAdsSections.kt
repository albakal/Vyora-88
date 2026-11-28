package com.example.ui.admin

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AdCampaign
import com.example.data.model.AdminSettings
import com.example.data.model.SupportFaqEntry
import com.example.data.model.SupportTicket
import com.example.data.model.VideoPost
import com.example.earn.EarnLogic
import com.example.media.formatCompactCount
import com.example.ui.ReportedVideoPreviewUiState
import com.example.ui.UiState
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.StandaloneVideoPlayer
import com.example.ui.profile.SupportMessageBubble
import com.example.ui.profile.SupportTicketStatusBadge
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString

@Composable
fun ReportedVideoPreviewDialog(
    state: ReportedVideoPreviewUiState,
    onRetry: (videoId: String, reportId: String) -> Unit,
    onRemoveVideo: (videoId: String, reportId: String) -> Unit,
    onDismissReport: (reportId: String) -> Unit,
    onClose: () -> Unit
) {
    if (state is ReportedVideoPreviewUiState.Hidden) return
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp)
                .testTag("reported_video_preview_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = vString(R.string.report_video_preview_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("preview_close_reported_video_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = vString(R.string.dismiss))
                    }
                }

                when (state) {
                    is ReportedVideoPreviewUiState.Hidden -> Unit

                    is ReportedVideoPreviewUiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = VyoraTheme.tokens.secondary)
                                Text(
                                    text = vString(R.string.report_video_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    is ReportedVideoPreviewUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CrimsonError.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = CrimsonError,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (state.videoId.isNotBlank()) {
                                        OutlinedButton(onClick = { onRetry(state.videoId, state.reportId) }) {
                                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(vString(R.string.video_playback_retry_btn))
                                        }
                                    }
                                    if (state.reportId.isNotBlank()) {
                                        Button(
                                            onClick = {
                                                onDismissReport(state.reportId)
                                                onClose()
                                            }
                                        ) {
                                            Text(vString(R.string.dismiss))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is ReportedVideoPreviewUiState.Ready -> {
                        val video = state.video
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
                                    .height(360.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.Black)
                                    .testTag("reported_video_player_stage")
                            ) {
                                StandaloneVideoPlayer(
                                    videoUrl = video.videoUrl,
                                    useController = true,
                                    loop = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            TextButton(
                                onClick = { EarnLogic.openExternalUrl(context, video.videoUrl) },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(vString(R.string.report_video_open_external))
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onClose,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(vString(R.string.dismiss))
                            }
                            if (video.status == "active") {
                                Button(
                                    onClick = {
                                        onRemoveVideo(video.id, state.reportId)
                                        onClose()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("preview_remove_reported_video_btn")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(vString(R.string.remove_content))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminSupportSection(
    viewModel: VyoraAppViewModel,
    settings: AdminSettings
) {
    val tickets by viewModel.adminSupportTickets.collectAsStateWithLifecycle()
    val adminFaqs by viewModel.adminSupportFaqs.collectAsStateWithLifecycle()
    val privateWhatsappTarget by viewModel.adminPrivateWhatsappTarget.collectAsStateWithLifecycle()
    val isSupportBusy by viewModel.isSupportBusy.collectAsStateWithLifecycle()
    val aiTestState by viewModel.supportAiTestState.collectAsStateWithLifecycle()

    var supportEnabled by remember(settings.supportEnabled) { mutableStateOf(settings.supportEnabled) }
    var aiAutoEnabled by remember(settings.supportAiAutoReplyEnabled) { mutableStateOf(settings.supportAiAutoReplyEnabled) }
    var whatsappHandoffEnabled by remember(settings.whatsappHandoffEnabled) { mutableStateOf(settings.whatsappHandoffEnabled) }
    var welcomeNote by remember(settings.supportWelcomeMessage) { mutableStateOf(settings.supportWelcomeMessage) }
    var whatsappInput by remember { mutableStateOf("") }
    var aiTestQuery by remember { mutableStateOf("") }
    var activeTicketId by remember { mutableStateOf<String?>(null) }
    var editingFaq by remember { mutableStateOf<SupportFaqEntry?>(null) }
    var showCreateFaqDialog by remember { mutableStateOf(false) }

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
                        Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = VyoraTheme.tokens.secondary)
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
                            onCheckedChange = { next ->
                                supportEnabled = next
                                viewModel.adminSaveSupportSettings(
                                    supportEnabled = next,
                                    aiAutoReplyEnabled = aiAutoEnabled,
                                    welcomeMessage = welcomeNote,
                                    whatsappHandoffEnabled = whatsappHandoffEnabled
                                )
                            },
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
                            onCheckedChange = { next ->
                                aiAutoEnabled = next
                                viewModel.adminSaveSupportSettings(
                                    supportEnabled = supportEnabled,
                                    aiAutoReplyEnabled = next,
                                    welcomeMessage = welcomeNote,
                                    whatsappHandoffEnabled = whatsappHandoffEnabled
                                )
                            },
                            modifier = Modifier.testTag("admin_support_ai_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = vString(R.string.admin_whatsapp_enable_label),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = whatsappHandoffEnabled,
                            onCheckedChange = { next ->
                                whatsappHandoffEnabled = next
                                viewModel.adminSaveSupportSettings(
                                    supportEnabled = supportEnabled,
                                    aiAutoReplyEnabled = aiAutoEnabled,
                                    welcomeMessage = welcomeNote,
                                    whatsappHandoffEnabled = next
                                )
                            },
                            modifier = Modifier.testTag("admin_support_whatsapp_switch")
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
                                welcomeMessage = welcomeNote,
                                whatsappHandoffEnabled = whatsappHandoffEnabled
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VyoraTheme.tokens.secondary,
                            contentColor = VyoraTheme.tokens.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_save_support_settings_btn")
                    ) {
                        Text(vString(R.string.admin_save_support_settings_btn), fontWeight = FontWeight.Bold)
                    }

                    // Privacy-Preserving WhatsApp Handoff Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_whatsapp_privacy_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(18.dp))
                                Text(
                                    text = vString(R.string.admin_whatsapp_section_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldLive
                                )
                            }
                            Text(
                                text = vString(R.string.admin_whatsapp_privacy_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val activeRouteMask = when {
                                settings.whatsappMaskLabel.isNotBlank() -> settings.whatsappMaskLabel
                                privateWhatsappTarget.isNotBlank() -> "Configured privately ✓"
                                else -> "Not configured"
                            }
                            Text(
                                text = vString(R.string.admin_whatsapp_saved_mask, activeRouteMask),
                                style = MaterialTheme.typography.labelMedium,
                                color = VyoraTheme.tokens.secondary,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = whatsappInput,
                                onValueChange = { whatsappInput = it },
                                label = { Text(vString(R.string.admin_whatsapp_input_label)) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_whatsapp_private_input")
                            )
                            Button(
                                onClick = {
                                    viewModel.savePrivateSupportWhatsapp(whatsappInput) {
                                        whatsappInput = ""
                                    }
                                },
                                enabled = !isSupportBusy && whatsappInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("admin_whatsapp_save_btn")
                            ) {
                                Text(vString(R.string.admin_whatsapp_save_btn), fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Live Community Library Match Test
                    OutlinedTextField(
                        value = aiTestQuery,
                        onValueChange = { aiTestQuery = it },
                        placeholder = { Text(vString(R.string.admin_support_ai_test_input)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_support_ai_test_input")
                    )

                    OutlinedButton(
                        onClick = { viewModel.testSupportAiConnection(aiTestQuery) },
                        enabled = aiTestState !is UiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_support_ai_test_btn")
                    ) {
                        Text(vString(R.string.admin_support_ai_test_btn), fontWeight = FontWeight.SemiBold)
                    }

                    when (val state = aiTestState) {
                        is UiState.Loading -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        is UiState.Success -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldLive.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = vString(R.string.admin_support_ai_test_success),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldLive,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = state.data,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        is UiState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CrimsonError.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonError,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Community Replies Library Q&A Manager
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.MenuBook, contentDescription = null, tint = VyoraTheme.tokens.secondary)
                            Text(
                                text = vString(R.string.admin_faq_manager_title, adminFaqs.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showCreateFaqDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VyoraTheme.tokens.primary,
                                contentColor = VyoraTheme.tokens.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_faq_add_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.admin_faq_add_btn))
                        }
                        OutlinedButton(
                            onClick = { viewModel.seedDefaultSupportFaqs() },
                            enabled = !isSupportBusy,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("admin_faq_seed_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(vString(R.string.admin_faq_seed_btn))
                        }
                    }

                    adminFaqs.forEach { faq ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = faq.questionAr.ifBlank { faq.questionEn },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${faq.category} • #${faq.sortOrder} • ${faq.keywords.take(4).joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = VyoraTheme.tokens.secondary
                                        )
                                    }
                                    Switch(
                                        checked = faq.isActive,
                                        onCheckedChange = { checked ->
                                            viewModel.upsertSupportFaq(
                                                faqId = faq.id,
                                                category = faq.category,
                                                questionAr = faq.questionAr,
                                                questionEn = faq.questionEn,
                                                answerAr = faq.answerAr,
                                                answerEn = faq.answerEn,
                                                keywordsCsv = faq.keywords.joinToString(", "),
                                                isActive = checked,
                                                sortOrder = faq.sortOrder
                                            )
                                        }
                                    )
                                }
                                Text(
                                    text = faq.answerAr.ifBlank { faq.answerEn },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { editingFaq = faq },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(vString(R.string.agency_admin_edit_btn))
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.deleteSupportFaq(faq.id) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(vString(R.string.ad_delete_btn), color = CrimsonError)
                                    }
                                }
                            }
                        }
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
                                    color = VyoraTheme.tokens.secondary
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
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VyoraTheme.tokens.primary,
                                    contentColor = VyoraTheme.tokens.onPrimary
                                ),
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

    if (showCreateFaqDialog || editingFaq != null) {
        AdminFaqEditorDialog(
            initialFaq = editingFaq,
            isBusy = isSupportBusy,
            onDismiss = {
                showCreateFaqDialog = false
                editingFaq = null
            },
            onSave = { id, cat, qAr, qEn, aAr, aEn, kwCsv, active, order ->
                viewModel.upsertSupportFaq(
                    faqId = id,
                    category = cat,
                    questionAr = qAr,
                    questionEn = qEn,
                    answerAr = aAr,
                    answerEn = aEn,
                    keywordsCsv = kwCsv,
                    isActive = active,
                    sortOrder = order
                ) {
                    showCreateFaqDialog = false
                    editingFaq = null
                }
            }
        )
    }
}

@Composable
private fun AdminFaqEditorDialog(
    initialFaq: SupportFaqEntry?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        faqId: String,
        category: String,
        questionAr: String,
        questionEn: String,
        answerAr: String,
        answerEn: String,
        keywordsCsv: String,
        isActive: Boolean,
        sortOrder: Long
    ) -> Unit
) {
    var category by remember(initialFaq) { mutableStateOf(initialFaq?.category?.ifBlank { "general" } ?: "general") }
    var questionAr by remember(initialFaq) { mutableStateOf(initialFaq?.questionAr.orEmpty()) }
    var questionEn by remember(initialFaq) { mutableStateOf(initialFaq?.questionEn.orEmpty()) }
    var answerAr by remember(initialFaq) { mutableStateOf(initialFaq?.answerAr.orEmpty()) }
    var answerEn by remember(initialFaq) { mutableStateOf(initialFaq?.answerEn.orEmpty()) }
    var keywordsCsv by remember(initialFaq) { mutableStateOf(initialFaq?.keywords?.joinToString(", ").orEmpty()) }
    var sortOrderText by remember(initialFaq) { mutableStateOf((initialFaq?.sortOrder ?: 10L).toString()) }
    var isActive by remember(initialFaq) { mutableStateOf(initialFaq?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialFaq == null) vString(R.string.admin_faq_create_title) else vString(R.string.admin_faq_edit_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(vString(R.string.admin_faq_category)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = questionAr,
                    onValueChange = { questionAr = it },
                    label = { Text(vString(R.string.admin_faq_q_ar)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = questionEn,
                    onValueChange = { questionEn = it },
                    label = { Text(vString(R.string.admin_faq_q_en)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = answerAr,
                    onValueChange = { answerAr = it },
                    label = { Text(vString(R.string.admin_faq_a_ar)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = answerEn,
                    onValueChange = { answerEn = it },
                    label = { Text(vString(R.string.admin_faq_a_en)) },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keywordsCsv,
                    onValueChange = { keywordsCsv = it },
                    label = { Text(vString(R.string.admin_faq_keywords)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sortOrderText,
                    onValueChange = { sortOrderText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(vString(R.string.admin_faq_sort_order)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(vString(R.string.admin_faq_active), modifier = Modifier.weight(1f))
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initialFaq?.id.orEmpty(),
                        category,
                        questionAr,
                        questionEn,
                        answerAr,
                        answerEn,
                        keywordsCsv,
                        isActive,
                        sortOrderText.toLongOrNull() ?: 10L
                    )
                },
                enabled = !isBusy && questionAr.isNotBlank() && answerAr.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black)
            ) {
                Text(vString(R.string.save_changes), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.cancel_action))
            }
        }
    )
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
                    color = VyoraTheme.tokens.secondary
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

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AdminAdsSection(
    viewModel: VyoraAppViewModel,
    settings: AdminSettings
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val allAds by viewModel.adminAds.collectAsStateWithLifecycle()
    val isPublishing by viewModel.isPublishingAd.collectAsStateWithLifecycle()
    val uploadState by viewModel.adUploadState.collectAsStateWithLifecycle()

    var adsEnabled by remember(settings.adsEnabled) { mutableStateOf(settings.adsEnabled) }
    var interstitialPrice by remember(settings.interstitialAdPricePoints) {
        mutableStateOf(settings.interstitialAdPricePoints.toString())
    }
    var bannerPrice by remember(settings.bannerAdPricePoints) {
        mutableStateOf(settings.bannerAdPricePoints.toString())
    }
    var bannerImpCost by remember(settings.bannerImpressionCostPoints) {
        mutableStateOf(settings.bannerImpressionCostPoints.toString())
    }
    var interstitialImpCost by remember(settings.interstitialImpressionCostPoints) {
        mutableStateOf(settings.interstitialImpressionCostPoints.toString())
    }
    var cooldownSec by remember(settings.interstitialCooldownSec) {
        mutableStateOf(settings.interstitialCooldownSec.toString())
    }
    var maxDailyPerUser by remember(settings.interstitialMaxPerDayPerUser) {
        mutableStateOf(settings.interstitialMaxPerDayPerUser.toString())
    }
    var minVideosGap by remember(settings.interstitialMinVideosGap) {
        mutableStateOf(settings.interstitialMinVideosGap.toString())
    }
    var maxVideosGap by remember(settings.interstitialMaxVideosGap) {
        mutableStateOf(settings.interstitialMaxVideosGap.toString())
    }

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingAd by remember { mutableStateOf<AdCampaign?>(null) }
    var previewingAd by remember { mutableStateOf<AdCampaign?>(null) }
    var deletingAd by remember { mutableStateOf<AdCampaign?>(null) }

    val filteredAds = remember(allAds, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        allAds.filter { ad ->
            val statusMatches = statusFilter == "all" || ad.status == statusFilter
            val queryMatches = q.isEmpty() ||
                ad.title.lowercase().contains(q) ||
                ad.details.lowercase().contains(q) ||
                ad.username.lowercase().contains(q)
            statusMatches && queryMatches
        }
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
                            onValueChange = { interstitialPrice = it.filter { c -> c.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_interstitial_price_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_interstitial_price_input")
                        )
                        OutlinedTextField(
                            value = bannerPrice,
                            onValueChange = { bannerPrice = it.filter { c -> c.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_banner_price_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_banner_price_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = interstitialImpCost,
                            onValueChange = { interstitialImpCost = it.filter { c -> c.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_per_view_interstitial_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_interstitial_cpi_input")
                        )
                        OutlinedTextField(
                            value = bannerImpCost,
                            onValueChange = { bannerImpCost = it.filter { c -> c.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_per_view_banner_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_banner_cpi_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cooldownSec,
                            onValueChange = { cooldownSec = it.filter { c -> c.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_cooldown_sec_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_interstitial_cooldown_input")
                        )
                        OutlinedTextField(
                            value = maxDailyPerUser,
                            onValueChange = { maxDailyPerUser = it.filter { c -> c.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_max_daily_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_interstitial_max_daily_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minVideosGap,
                            onValueChange = { minVideosGap = it.filter { c -> c.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_min_videos_gap_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_interstitial_min_gap_input")
                        )
                        OutlinedTextField(
                            value = maxVideosGap,
                            onValueChange = { maxVideosGap = it.filter { c -> c.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_max_videos_gap_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_interstitial_max_gap_input")
                        )
                    }
                    Button(
                        onClick = {
                            viewModel.adminSaveAdSettings(
                                adsEnabled = adsEnabled,
                                interstitialAdPricePoints = interstitialPrice.toLongOrNull() ?: settings.interstitialAdPricePoints,
                                bannerAdPricePoints = bannerPrice.toLongOrNull() ?: settings.bannerAdPricePoints,
                                bannerImpressionCostPoints = bannerImpCost.toLongOrNull() ?: settings.bannerImpressionCostPoints,
                                interstitialImpressionCostPoints = interstitialImpCost.toLongOrNull() ?: settings.interstitialImpressionCostPoints,
                                interstitialCooldownSec = cooldownSec.toLongOrNull() ?: settings.interstitialCooldownSec,
                                interstitialMaxPerDayPerUser = maxDailyPerUser.toLongOrNull() ?: settings.interstitialMaxPerDayPerUser,
                                interstitialMinVideosGap = minVideosGap.toLongOrNull() ?: settings.interstitialMinVideosGap,
                                interstitialMaxVideosGap = maxVideosGap.toLongOrNull() ?: settings.interstitialMaxVideosGap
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.ad_admin_campaigns_title, filteredAds.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VyoraTheme.tokens.secondary,
                        contentColor = VyoraTheme.tokens.onSecondary
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_create_ad_btn")
                ) {
                    Text(vString(R.string.ad_admin_create_btn), fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(vString(R.string.ad_admin_search_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_ads_search_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "all" to vString(R.string.ad_admin_status_all),
                    "active" to vString(R.string.ad_admin_status_active),
                    "paused" to vString(R.string.ad_admin_status_paused),
                    "depleted" to vString(R.string.ad_admin_status_depleted),
                    "rejected" to vString(R.string.ad_admin_status_rejected)
                ).forEach { (key, label) ->
                    androidx.compose.material3.FilterChip(
                        selected = statusFilter == key,
                        onClick = { statusFilter = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("admin_ads_filter_$key")
                    )
                }
            }
        }

        items(filteredAds, key = { it.id }) { ad: AdCampaign ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_ad_card_${ad.id}")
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
                                text = "@${ad.username} • ${ad.adType.uppercase()} • ${ad.mediaType.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = VyoraTheme.tokens.secondary
                            )
                        }
                        Text(
                            text = ad.status.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = when (ad.status) {
                                "active" -> EmeraldLive
                                "rejected", "depleted" -> CrimsonError
                                else -> AmberGold
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (ad.mediaType == "image" && ad.mediaUrl.startsWith("https://")) {
                        coil.compose.AsyncImage(
                            model = ad.mediaUrl,
                            contentDescription = ad.title,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(92.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Text(ad.details, style = MaterialTheme.typography.bodyMedium)
                    val resolvedCta = ad.resolvedCtaUrl()
                    if (resolvedCta.isNotBlank()) {
                        Text(
                            text = "🔗 ${vString(R.string.ad_download_now_btn)}: $resolvedCta",
                            style = MaterialTheme.typography.labelSmall,
                            color = VyoraTheme.tokens.primary
                        )
                    }
                    val modeSummary = if (ad.budgetMode == "until_balance_depleted") {
                        vString(R.string.ad_remaining_balance_line, ad.pointsRemaining.toInt(), ad.pointsCost.toInt()) +
                            " • ${ad.costPerImpression} pts/view"
                    } else {
                        "${vString(R.string.ad_mode_fixed_duration)} (${ad.durationDays}d) • ${ad.pointsCost} pts"
                    }
                    Text(modeSummary, style = MaterialTheme.typography.labelSmall, color = AmberGold)
                    Text(
                        text = vString(R.string.ad_stats_line, ad.impressionsCount.toInt(), ad.clicksCount.toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { previewingAd = ad },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_preview_ad_${ad.id}")
                        ) {
                            Text(vString(R.string.ad_admin_preview_btn))
                        }
                        OutlinedButton(
                            onClick = { editingAd = ad },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_edit_ad_${ad.id}")
                        ) {
                            Text(vString(R.string.ad_edit_btn))
                        }
                        if (ad.status != "active") {
                            Button(
                                onClick = { viewModel.adminUpdateAdStatus(ad.id, "active") },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_activate_ad_${ad.id}")
                            ) {
                                Text(vString(R.string.ad_resume_btn))
                            }
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.adminUpdateAdStatus(ad.id, "paused") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_pause_ad_${ad.id}")
                            ) {
                                Text(vString(R.string.ad_pause_btn))
                            }
                        }
                        if (ad.status != "rejected") {
                            TextButton(
                                onClick = { viewModel.adminUpdateAdStatus(ad.id, "rejected") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_reject_ad_${ad.id}")
                            ) {
                                Text(vString(R.string.ad_admin_reject_btn), color = CrimsonError)
                            }
                        }
                        TextButton(
                            onClick = { deletingAd = ad },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_delete_ad_${ad.id}")
                        ) {
                            Text(vString(R.string.ad_delete_btn), color = CrimsonError)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AdminCreateOrEditAdDialog(
            initialAd = null,
            settings = settings,
            isPublishing = isPublishing,
            uploadState = uploadState,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, details, adType, mediaType, videoUri, imageUri, _, tplId, ctaUrl, mode, days, remPts, cpi, _ ->
                viewModel.adminCreateAd(
                    context = context,
                    title = title,
                    details = details,
                    adType = adType,
                    mediaType = mediaType,
                    videoUri = videoUri,
                    imageUri = imageUri,
                    templateId = tplId,
                    ctaUrl = ctaUrl,
                    budgetMode = mode,
                    durationDays = days,
                    pointsRemaining = remPts,
                    costPerImpression = cpi,
                    onSuccess = { showCreateDialog = false }
                )
            }
        )
    }

    editingAd?.let { ad ->
        AdminCreateOrEditAdDialog(
            initialAd = ad,
            settings = settings,
            isPublishing = isPublishing,
            uploadState = uploadState,
            onDismiss = { editingAd = null },
            onConfirm = { title, details, adType, mediaType, videoUri, imageUri, existingUrl, tplId, ctaUrl, mode, days, remPts, cpi, nextStatus ->
                viewModel.adminEditAdFull(
                    context = context,
                    ad = ad,
                    title = title,
                    details = details,
                    adType = adType,
                    mediaType = mediaType,
                    videoUri = videoUri,
                    imageUri = imageUri,
                    existingMediaUrl = existingUrl,
                    templateId = tplId,
                    ctaUrl = ctaUrl,
                    budgetMode = mode,
                    durationDays = days,
                    pointsRemaining = remPts,
                    costPerImpression = cpi,
                    status = nextStatus,
                    onSuccess = { editingAd = null }
                )
            }
        )
    }

    previewingAd?.let { ad ->
        if (ad.adType == "interstitial") {
            com.example.ui.components.InterstitialAdDialog(
                ad = ad,
                onImpression = {},
                onAdClick = {},
                onDismiss = { previewingAd = null }
            )
        } else {
            AlertDialog(
                onDismissRequest = { previewingAd = null },
                title = { Text(vString(R.string.ad_admin_preview_btn)) },
                text = {
                    com.example.ui.components.AdBannerCard(
                        ad = ad,
                        onImpression = {},
                        onClick = {}
                    )
                },
                confirmButton = {
                    TextButton(onClick = { previewingAd = null }) {
                        Text(vString(R.string.dismiss))
                    }
                }
            )
        }
    }

    deletingAd?.let { ad ->
        com.example.ui.profile.DeleteAdConfirmDialog(
            adTitle = ad.title,
            onDismiss = { deletingAd = null },
            onConfirm = {
                viewModel.deleteAdCampaign(ad.id)
                deletingAd = null
            }
        )
    }
}
