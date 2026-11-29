package com.example.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.SupportFaqEntry
import com.example.data.model.SupportMessage
import com.example.data.model.SupportTicket
import com.example.data.remote.SupportLibraryMatcher
import com.example.data.remote.WhatsappPrivacyHelper
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val tickets by viewModel.mySupportTickets.collectAsStateWithLifecycle()
    val faqs by viewModel.supportFaqs.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val isSupportBusy by viewModel.isSupportBusy.collectAsStateWithLifecycle()
    val supportAiError by viewModel.supportAiError.collectAsStateWithLifecycle()

    val isArabic = remember { Locale.getDefault().language == "ar" }
    var activeTicketId by remember { mutableStateOf<String?>(null) }
    val selectedTicket = remember(tickets, activeTicketId) {
        tickets.firstOrNull { it.id == activeTicketId }
    }

    if (selectedTicket != null) {
        BackHandler {
            activeTicketId = null
            viewModel.clearSupportAiError()
        }
        SupportConversationScreen(
            ticket = selectedTicket,
            viewModel = viewModel,
            adminSettings = adminSettings,
            isBusy = isSupportBusy,
            aiError = supportAiError,
            onBack = {
                activeTicketId = null
                viewModel.clearSupportAiError()
            }
        )
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("all") }
    var expandedFaqId by remember { mutableStateOf<String?>(null) }
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    val categories = remember {
        listOf(
            "all" to R.string.support_library_category_all,
            "wallet" to R.string.support_library_category_wallet,
            "live" to R.string.support_library_category_live,
            "agency" to R.string.support_library_category_agency,
            "account" to R.string.support_library_category_account,
            "studio" to R.string.support_library_category_studio,
            "earn" to R.string.support_library_category_earn
        )
    }

    val filteredFaqs = remember(faqs, searchQuery, selectedCategory) {
        val normQuery = SupportLibraryMatcher.normalizeText(searchQuery)
        val queryTokens = SupportLibraryMatcher.tokenize(searchQuery)
        faqs.filter { faq ->
            val catOk = selectedCategory == "all" || faq.category.equals(selectedCategory, ignoreCase = true)
            if (!catOk) return@filter false
            if (normQuery.isBlank()) return@filter true
            val combined = SupportLibraryMatcher.normalizeText(
                "${faq.questionAr} ${faq.questionEn} ${faq.answerAr} ${faq.answerEn} ${faq.keywords.joinToString(" ")}"
            )
            combined.contains(normQuery) || (queryTokens.isNotEmpty() && queryTokens.any { combined.contains(it) })
        }
    }

    val whatsappAvailable = remember(adminSettings) {
        WhatsappPrivacyHelper.isWhatsappHandoffConfigured(adminSettings)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.support_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("support_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (!adminSettings.supportEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                VyoraEmptyState(
                    iconKind = VyoraThemeIconKind.SUPPORT,
                    title = vString(R.string.support_screen_title),
                    subtitle = vString(R.string.settings_support_disabled)
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (adminSettings.supportWelcomeMessage.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = VyoraTheme.tokens.primary.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.MenuBook, contentDescription = null, tint = VyoraTheme.tokens.secondary)
                            Text(
                                text = adminSettings.supportWelcomeMessage,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            // Community Replies Library Section
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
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
                            Icon(Icons.Filled.MenuBook, contentDescription = null, tint = VyoraTheme.tokens.secondary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = vString(R.string.support_library_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = vString(R.string.support_library_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(vString(R.string.support_library_search_hint)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("support_library_search_input")
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(categories, key = { it.first }) { (catKey, labelRes) ->
                                FilterChip(
                                    selected = selectedCategory == catKey,
                                    onClick = { selectedCategory = catKey },
                                    label = { Text(vString(labelRes)) },
                                    modifier = Modifier.testTag("support_cat_$catKey")
                                )
                            }
                        }

                        if (filteredFaqs.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AmberGold.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = vString(R.string.support_library_empty),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (whatsappAvailable) {
                                        Button(
                                            onClick = {
                                                viewModel.openSmartWhatsappSupport(
                                                    context = context,
                                                    ticket = SupportTicket(subject = searchQuery.trim())
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = EmeraldLive,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("support_library_whatsapp_btn")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(vString(R.string.support_whatsapp_cta), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        } else {
                            filteredFaqs.take(8).forEach { faq ->
                                val expanded = expandedFaqId == faq.id
                                SupportFaqExpandableItem(
                                    faq = faq,
                                    isArabic = isArabic,
                                    expanded = expanded,
                                    onToggle = {
                                        expandedFaqId = if (expanded) null else faq.id
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // New Inquiry Ticket Form
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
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
                            Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = VyoraTheme.tokens.secondary)
                            Text(
                                text = vString(R.string.support_new_inquiry_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (!supportAiError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CrimsonError.copy(alpha = 0.15f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = supportAiError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonError,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it },
                            label = { Text(vString(R.string.support_subject_label)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("support_subject_input")
                        )

                        OutlinedTextField(
                            value = message,
                            onValueChange = { message = it },
                            placeholder = { Text(vString(R.string.support_message_hint)) },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("support_initial_message_input")
                        )

                        if (isSupportBusy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = vString(R.string.support_ai_thinking),
                                style = MaterialTheme.typography.labelMedium,
                                color = VyoraTheme.tokens.secondary
                            )
                        }

                        Button(
                            onClick = {
                                val cleanMsg = message.trim()
                                if (cleanMsg.isNotEmpty() && !isSupportBusy) {
                                    viewModel.createSupportTicket(
                                        subject = subject.trim().ifBlank { "VYORA Support" },
                                        message = cleanMsg
                                    ) { createdId ->
                                        subject = ""
                                        message = ""
                                        activeTicketId = createdId
                                    }
                                }
                            },
                            enabled = message.isNotBlank() && !isSupportBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VyoraTheme.tokens.secondary,
                                contentColor = VyoraTheme.tokens.onSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("support_create_ticket_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(vString(R.string.support_send_btn), fontWeight = FontWeight.Bold)
                        }

                        if (whatsappAvailable) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldLive.copy(alpha = 0.1f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Shield,
                                            contentDescription = null,
                                            tint = EmeraldLive,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = vString(R.string.support_whatsapp_privacy_note),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.openSmartWhatsappSupport(
                                                context = context,
                                                ticket = SupportTicket(
                                                    subject = subject.trim().ifBlank { message.trim() }
                                                )
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("support_whatsapp_direct_btn")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = EmeraldLive)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(vString(R.string.support_whatsapp_cta), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (tickets.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = vString(R.string.support_my_tickets_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(tickets, key = { it.id }) { ticket ->
                    SupportTicketRowCard(
                        ticket = ticket,
                        onClick = { activeTicketId = ticket.id }
                    )
                }
            }
        }
    }
}

@Composable
private fun SupportFaqExpandableItem(
    faq: SupportFaqEntry,
    isArabic: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val questionText = if (isArabic) faq.questionAr.ifBlank { faq.questionEn } else faq.questionEn.ifBlank { faq.questionAr }
    val answerText = if (isArabic) faq.answerAr.ifBlank { faq.answerEn } else faq.answerEn.ifBlank { faq.answerAr }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .testTag("support_faq_item_${faq.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = questionText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = VyoraTheme.tokens.secondary
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = answerText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun SupportTicketRowCard(
    ticket: SupportTicket,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("support_ticket_card_${ticket.id}")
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
                    text = ticket.subject.ifBlank { "VYORA Support" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                SupportTicketStatusBadge(ticket = ticket)
            }
            if (ticket.lastMessage.isNotBlank()) {
                Text(
                    text = ticket.lastMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SupportTicketStatusBadge(ticket: SupportTicket) {
    val (label, color) = when {
        ticket.status == "resolved" -> vString(R.string.support_resolved_badge) to MaterialTheme.colorScheme.outline
        ticket.handledByHuman -> {
            val modName = ticket.assignedModeratorName.ifBlank { "Staff" }
            vString(R.string.support_mod_badge, modName) to EmeraldLive
        }
        ticket.whatsappHandoffSuggested || ticket.status == "whatsapp_handoff" -> {
            vString(R.string.support_whatsapp_badge) to AmberGold
        }
        else -> vString(R.string.support_ai_badge) to VyoraTheme.tokens.secondary
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupportConversationScreen(
    ticket: SupportTicket,
    viewModel: VyoraAppViewModel,
    adminSettings: AdminSettings,
    isBusy: Boolean,
    aiError: String?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val messages by viewModel.observeSupportMessages(ticket.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val listState = rememberLazyListState()
    var replyText by remember { mutableStateOf("") }
    val whatsappAvailable = remember(adminSettings) {
        WhatsappPrivacyHelper.isWhatsappHandoffConfigured(adminSettings)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = ticket.subject.ifBlank { vString(R.string.support_thread_title) },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                ticket.handledByHuman -> vString(R.string.support_mod_badge, ticket.assignedModeratorName.ifBlank { "Staff" })
                                ticket.whatsappHandoffSuggested || ticket.status == "whatsapp_handoff" -> vString(R.string.support_whatsapp_badge)
                                else -> vString(R.string.support_ai_badge)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                ticket.handledByHuman -> EmeraldLive
                                ticket.whatsappHandoffSuggested || ticket.status == "whatsapp_handoff" -> AmberGold
                                else -> VyoraTheme.tokens.secondary
                            }
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("support_thread_back_btn")) {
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
                .imePadding()
        ) {
            if (ticket.handledByHuman) {
                Surface(
                    color = EmeraldLive.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(18.dp))
                        Text(
                            text = vString(R.string.support_ai_paused_notice),
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldLive
                        )
                    }
                }
            } else if (!adminSettings.supportAiAutoReplyEnabled && ticket.status != "resolved") {
                Surface(
                    color = AmberGold.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = vString(R.string.support_ai_disabled_notice),
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberGold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            if (whatsappAvailable && ticket.status != "resolved" &&
                (ticket.whatsappHandoffSuggested || ticket.status == "whatsapp_handoff")
            ) {
                Surface(
                    color = EmeraldLive.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Forum, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(18.dp))
                            Text(
                                text = vString(R.string.support_whatsapp_privacy_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Button(
                            onClick = { viewModel.openSmartWhatsappSupport(context, ticket) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldLive,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("support_thread_whatsapp_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(vString(R.string.support_whatsapp_cta), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (!aiError.isNullOrBlank()) {
                Surface(
                    color = CrimsonError.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = aiError,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonError
                        )
                        if (!ticket.handledByHuman && ticket.status != "resolved") {
                            OutlinedButton(
                                onClick = { viewModel.retrySupportAiReply(ticket.id) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("support_retry_ai_btn")
                            ) {
                                Text(vString(R.string.support_ai_retry_btn))
                            }
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    SupportMessageBubble(message = msg)
                }
                if (isBusy) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = vString(R.string.support_ai_thinking),
                                style = MaterialTheme.typography.labelMedium,
                                color = VyoraTheme.tokens.secondary
                            )
                        }
                    }
                }
            }

            if (ticket.status != "resolved") {
                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            placeholder = { Text(vString(R.string.support_message_hint)) },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("support_reply_input")
                        )
                        IconButton(
                            onClick = {
                                val text = replyText.trim()
                                if (text.isNotEmpty() && !isBusy) {
                                    replyText = ""
                                    viewModel.sendSupportMessage(ticket.id, text)
                                }
                            },
                            enabled = replyText.isNotBlank() && !isBusy,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("support_reply_send_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = vString(R.string.support_send_btn),
                                tint = VyoraTheme.tokens.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SupportMessageBubble(message: SupportMessage) {
    val tokens = VyoraTheme.tokens
    val isUser = message.senderRole == "user"
    val isLibrary = message.senderRole == "library" || message.senderRole == "ai"
    val bubbleColor = when {
        isUser -> tokens.primary.copy(alpha = 0.25f)
        isLibrary -> tokens.secondary.copy(alpha = 0.14f)
        else -> AmberGold.copy(alpha = 0.18f)
    }
    val senderLabel = when {
        isUser -> vString(R.string.support_user_sender_label)
        isLibrary -> vString(R.string.support_ai_sender_name)
        else -> vString(R.string.support_mod_sender_prefix, message.senderName.ifBlank { "Moderator" })
    }
    val senderColor = when {
        isUser -> tokens.secondary
        isLibrary -> tokens.secondary
        else -> AmberGold
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bubbleColor,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = senderLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = senderColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
