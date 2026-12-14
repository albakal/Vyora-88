package com.example.ui.messages

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.VyoraPrivateMessage
import com.example.data.model.VyoraRankDefaults
import com.example.ui.components.StandaloneVideoPlayer
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VyoraRedRosePrivateChatDialog(
    viewModel: VyoraAppViewModel,
    chatId: String,
    peerId: String,
    peerName: String,
    peerAvatarUrl: String,
    peerRank: Int,
    selfDisplayName: String,
    selfAvatarUrl: String,
    onOpenPeerProfile: () -> Unit,
    onOpenReport: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isArabic = Locale.getDefault().language.startsWith("ar", ignoreCase = true)
    val currentUserId = viewModel.currentUserId
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
    val privateChats by viewModel.vyoraPrivateChats.collectAsStateWithLifecycle()
    val activeUsers by viewModel.activeUsers.collectAsStateWithLifecycle()
    val chatPresences by viewModel.vyoraChatPresences.collectAsStateWithLifecycle()
    val chatProfilesMap by viewModel.vyoraChatProfilesMap.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val allMessages by viewModel.observeVyoraPrivateMessages(chatId)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val activeUsersMap = remember(activeUsers) {
        activeUsers.associateBy { it.resolvedUserId() }
    }
    val currentChat = remember(privateChats, chatId) {
        privateChats.firstOrNull { it.id == chatId }
    }
    val clearedAtMs = currentChat?.clearedAtMsFor(currentUserId) ?: 0L
    val localLikedOverrides = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(allMessages, currentUserId) {
        val byId = allMessages.associateBy { it.id }
        localLikedOverrides.keys.toList().forEach { id ->
            val msg = byId[id]
            if (msg == null) {
                localLikedOverrides.remove(id)
            } else if (localLikedOverrides[id] == (currentUserId in msg.likedBy)) {
                localLikedOverrides.remove(id)
            }
        }
    }

    val visibleMessages = remember(allMessages, clearedAtMs, localLikedOverrides.toMap(), currentUserId) {
        allMessages
            .filter { VyoraRankDefaults.isMessageVisibleAfterClear(it.createdAtMs, clearedAtMs) }
            .map { msg ->
                val override = localLikedOverrides[msg.id]
                if (override == null || currentUserId.isBlank()) msg
                else {
                    val nextLikes = if (override) (msg.likedBy + currentUserId).distinct()
                    else msg.likedBy.filterNot { it == currentUserId }
                    msg.copy(likedBy = nextLikes)
                }
            }
    }
    val participantIds = remember(currentUserId, peerId) {
        listOf(currentUserId, peerId).sorted()
    }
    val isBlocked = peerId in blockedIds

    var messageText by remember { mutableStateOf("") }
    var activeReplyDraft by remember { mutableStateOf<VyoraReplyDraft?>(null) }
    val pendingMentions = remember { mutableStateMapOf<String, String>() }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var showInteractionsSheet by remember { mutableStateOf(false) }
    var interactionsInitialTab by remember { mutableStateOf(VyoraInteractionTab.REPLIES) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var isRecordingAudio by remember { mutableStateOf(false) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    var audioStartMs by remember { mutableLongStateOf(0L) }
    val listState = rememberLazyListState()

    val privateInteractionSummary = remember(visibleMessages) {
        VyoraChatInteractionHelper.buildPrivateInteractionSummary(visibleMessages)
    }
    val privateMentionCandidates = remember(
        peerId,
        peerName,
        peerAvatarUrl,
        currentUserId,
        selfDisplayName,
        selfAvatarUrl,
        chatPresences,
        chatProfilesMap,
        activeUsersMap,
        isAdmin,
        isArabic
    ) {
        VyoraChatInteractionHelper.buildPrivateMentionCandidates(
            peerId = peerId,
            peerName = peerName,
            peerAvatarUrl = peerAvatarUrl,
            selfId = currentUserId,
            selfName = selfDisplayName,
            selfAvatarUrl = selfAvatarUrl,
            presences = chatPresences,
            chatProfilesMap = chatProfilesMap,
            activeUsersMap = activeUsersMap,
            isCurrentUserDeveloper = isAdmin,
            isArabic = isArabic
        )
    }
    val activeMentionMatch = remember(messageText) {
        VyoraChatInteractionHelper.findActiveMentionQuery(messageText)
    }
    val filteredMentionCandidates = remember(privateMentionCandidates, activeMentionMatch) {
        val match = activeMentionMatch ?: return@remember emptyList()
        VyoraChatInteractionHelper.filterMentionCandidates(privateMentionCandidates, match.query)
    }

    val togglePrivateLike: (String) -> Unit = { msgId ->
        if (msgId.isNotBlank() && currentUserId.isNotBlank()) {
            val target = visibleMessages.firstOrNull { it.id == msgId }
            if (target != null) {
                localLikedOverrides[msgId] = currentUserId !in target.likedBy
            }
            viewModel.toggleVyoraPrivateMessageLike(chatId, msgId)
        }
    }

    val jumpToPrivateMessage: (String) -> Unit = { targetId ->
        val idx = visibleMessages.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            scope.launch {
                listState.animateScrollToItem(idx)
                highlightedMessageId = targetId
                delay(1800L)
                if (highlightedMessageId == targetId) highlightedMessageId = null
            }
        }
    }

    val startVoiceRecording: () -> Unit = {
        val outFile = File(context.cacheDir, "vyora_voice_${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setOutputFile(outFile.absolutePath)
            rec.prepare()
            rec.start()
            mediaRecorder = rec
            audioFile = outFile
            audioStartMs = System.currentTimeMillis()
            isRecordingAudio = true
        } catch (_: Exception) {
            runCatching { rec.release() }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceRecording()
        } else {
            viewModel.showToast(context.getString(R.string.permission_audio_only))
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val reply = activeReplyDraft
            viewModel.sendVyoraPrivateMessage(
                chatId = chatId,
                participantIds = participantIds,
                senderName = selfDisplayName,
                senderAvatarUrl = selfAvatarUrl,
                type = "image",
                mediaUri = uri,
                replyToMessageId = reply?.messageId.orEmpty(),
                replyToSenderName = reply?.senderName.orEmpty(),
                replyToText = reply?.previewText.orEmpty(),
                replyToType = reply?.messageType ?: "text"
            )
            activeReplyDraft = null
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val reply = activeReplyDraft
            viewModel.sendVyoraPrivateMessage(
                chatId = chatId,
                participantIds = participantIds,
                senderName = selfDisplayName,
                senderAvatarUrl = selfAvatarUrl,
                type = "video",
                mediaUri = uri,
                replyToMessageId = reply?.messageId.orEmpty(),
                replyToSenderName = reply?.senderName.orEmpty(),
                replyToText = reply?.previewText.orEmpty(),
                replyToType = reply?.messageType ?: "text"
            )
            activeReplyDraft = null
        }
    }

    LaunchedEffect(chatId, allMessages.size) {
        viewModel.markVyoraPrivateChatRead(chatId)
    }

    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaRecorder?.stop() }
            runCatching { mediaRecorder?.release() }
            mediaRecorder = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 28.dp)
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = RedRoseSoftBg,
                border = BorderStroke(1.5.dp, RedRosePrimary.copy(alpha = 0.65f)),
                shadowElevation = 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 420.dp, max = 640.dp)
                    .testTag("vyora_red_rose_private_popup")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Crimson & Red-Rose Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(RedRoseDark, RedRosePrimary, RedRoseAccent)
                                )
                            )
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "🌹❤️🌹",
                            fontSize = 20.sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .alpha(0.24f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onOpenPeerProfile)
                                    .padding(4.dp)
                            ) {
                                VyoraAvatar(avatarUrl = peerAvatarUrl, name = peerName, size = 40.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = peerName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "🌹 ${vString(R.string.vyora_chat_rank_label, peerRank)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onOpenReport,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("vyora_popup_flag_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Flag,
                                    contentDescription = vString(R.string.vyora_chat_report_flag_cd),
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = { showClearConfirm = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("vyora_popup_clear_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteSweep,
                                    contentDescription = vString(R.string.vyora_chat_clear_chat_btn),
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = { viewModel.toggleBlockUser(peerId) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("vyora_popup_block_btn")
                            ) {
                                Icon(
                                    imageVector = if (isBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                    contentDescription = if (isBlocked) vString(R.string.unblock_user) else vString(R.string.block_user),
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("vyora_popup_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = vString(R.string.vyora_chat_close_preview),
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // Slim Interactions Summary Strip (Replies / Mentions / Likes tabs 1-tap away)
                    Surface(
                        color = Color(0xFFFFE9EE),
                        border = BorderStroke(0.5.dp, RedRoseCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                interactionsInitialTab = VyoraInteractionTab.REPLIES
                                showInteractionsSheet = true
                            }
                            .testTag("vyora_popup_interactions_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = vString(R.string.vyora_chat_interactions_btn_cd),
                                    tint = RedRosePrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = vString(R.string.vyora_chat_interactions_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RedRosePrimary
                                )
                            }
                            Text(
                                text = "↩️ ${privateInteractionSummary.replies.size}  •  @ ${privateInteractionSummary.mentions.size}  •  ❤️ ${privateInteractionSummary.likes.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = RedRoseInk
                            )
                        }
                    }

                    // Messages Area with subtle Red-Rose motif
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFFFFF0F3), Color(0xFFFFE4EA))
                                )
                            )
                    ) {
                        Text(
                            text = "🌹  ❤️  🌺\n❤️  🌹  ❤️",
                            fontSize = 36.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .alpha(0.08f)
                        )
                        if (visibleMessages.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White.copy(alpha = 0.92f),
                                    border = BorderStroke(1.dp, RedRoseCardBorder)
                                ) {
                                    Text(
                                        text = vString(R.string.vyora_chat_popup_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RedRoseInk,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(visibleMessages, key = { it.id }) { msg ->
                                    SwipeToReplyContainer(
                                        enabled = msg.id.isNotBlank(),
                                        onSwipeReply = {
                                            activeReplyDraft = VyoraChatInteractionHelper.toReplyDraft(msg, peerName, isArabic)
                                        },
                                        accentColor = RedRosePrimary,
                                        modifier = Modifier.testTag("vyora_private_swipe_${msg.id}")
                                    ) {
                                        VyoraPrivateRoseBubble(
                                            message = msg,
                                            isMine = msg.senderId == currentUserId,
                                            cleanText = viewModel.filterProfanity(msg.text),
                                            isLikedByMe = currentUserId in msg.likedBy,
                                            isHighlighted = highlightedMessageId == msg.id,
                                            allowedEditWindowMinutes = adminSettings.chatMessageEditWindowMin.coerceIn(5L, 30L),
                                            onReplyTap = {
                                                activeReplyDraft = VyoraChatInteractionHelper.toReplyDraft(msg, peerName, isArabic)
                                            },
                                            onLikeTap = { togglePrivateLike(msg.id) },
                                            onLikesCountTap = {
                                                interactionsInitialTab = VyoraInteractionTab.LIKES
                                                showInteractionsSheet = true
                                            },
                                            onReplyQuoteTap = {
                                                if (msg.replyToMessageId.isNotBlank()) {
                                                    jumpToPrivateMessage(msg.replyToMessageId)
                                                }
                                            },
                                            onEditMessage = { newText ->
                                                viewModel.editVyoraPrivateMessage(
                                                    chatId = chatId,
                                                    messageId = msg.id,
                                                    newText = newText,
                                                    allowedWindowMinutes = adminSettings.chatMessageEditWindowMin
                                                )
                                            },
                                            onCopiedToast = {
                                                viewModel.showToast(context.getString(R.string.vyora_chat_text_copied_toast))
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isRecordingAudio) {
                        Surface(
                            color = RedRosePrimary.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = vString(R.string.recording_voice),
                                    color = RedRosePrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = {
                                        runCatching { mediaRecorder?.stop() }
                                        runCatching { mediaRecorder?.release() }
                                        mediaRecorder = null
                                        isRecordingAudio = false
                                        val file = audioFile
                                        if (file != null && file.exists()) {
                                            val dur = (System.currentTimeMillis() - audioStartMs).coerceAtLeast(1000L)
                                            val reply = activeReplyDraft
                                            viewModel.sendVyoraPrivateMessage(
                                                chatId = chatId,
                                                participantIds = participantIds,
                                                senderName = selfDisplayName,
                                                senderAvatarUrl = selfAvatarUrl,
                                                type = "audio",
                                                mediaUri = Uri.fromFile(file),
                                                audioDurationMs = dur,
                                                replyToMessageId = reply?.messageId.orEmpty(),
                                                replyToSenderName = reply?.senderName.orEmpty(),
                                                replyToText = reply?.previewText.orEmpty(),
                                                replyToType = reply?.messageType ?: "text"
                                            )
                                            activeReplyDraft = null
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = "Send Voice", tint = RedRosePrimary)
                                }
                            }
                        }
                    }

                    // @ Mention Picker inside Private Chat (Developer / Peer / Members)
                    VyoraMentionPickerPanel(
                        visible = activeMentionMatch != null && filteredMentionCandidates.isNotEmpty(),
                        candidates = filteredMentionCandidates,
                        accentColor = RedRosePrimary,
                        cardBg = Color.White,
                        borderColor = RedRoseCardBorder,
                        inkColor = RedRoseInk,
                        mutedColor = RedRoseMuted,
                        onSelect = { candidate ->
                            val match = activeMentionMatch ?: return@VyoraMentionPickerPanel
                            messageText = VyoraChatInteractionHelper.applyMentionCandidate(
                                text = messageText,
                                match = match,
                                candidate = candidate
                            )
                            pendingMentions[candidate.userId] = candidate.displayName
                        }
                    )

                    // Quoted Reply Preview Banner above Private Chat Input
                    activeReplyDraft?.let { draft ->
                        VyoraActiveReplyBanner(
                            draft = draft,
                            accentColor = RedRosePrimary,
                            backgroundColor = Color(0xFFFFF5F7),
                            inkColor = RedRoseInk,
                            mutedColor = RedRoseMuted,
                            onCancel = { activeReplyDraft = null },
                            cancelTag = "vyora_private_reply_cancel"
                        )
                    }

                    // Input Bar (Text, Image, Video, Voice)
                    Surface(
                        color = Color.White,
                        shadowElevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isBlocked) {
                            Text(
                                text = vString(R.string.cannot_message_blocked_user),
                                color = RedRosePrimary,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vyora_popup_image_btn")
                                ) {
                                    Icon(Icons.Filled.Image, contentDescription = "Photo", tint = RedRosePrimary)
                                }
                                IconButton(
                                    onClick = {
                                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vyora_popup_video_btn")
                                ) {
                                    Icon(Icons.Filled.Videocam, contentDescription = "Video", tint = RedRoseAccent)
                                }
                                IconButton(
                                    onClick = {
                                        messageText = when {
                                            messageText.isEmpty() -> "@"
                                            messageText.last().isWhitespace() -> "$messageText@"
                                            else -> "$messageText @"
                                        }
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vyora_popup_mention_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AlternateEmail,
                                        contentDescription = vString(R.string.vyora_chat_mention_btn_cd),
                                        tint = RedRosePrimary
                                    )
                                }
                                OutlinedTextField(
                                    value = messageText,
                                    onValueChange = { messageText = it },
                                    placeholder = { Text(vString(R.string.type_message), maxLines = 1) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(22.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = RedRosePrimary,
                                        unfocusedBorderColor = RedRoseCardBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("vyora_popup_text_input")
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                if (messageText.isBlank()) {
                                    IconButton(
                                        onClick = {
                                            val hasMic = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasMic) startVoiceRecording()
                                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(RedRoseAccent)
                                            .testTag("vyora_popup_mic_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Mic,
                                            contentDescription = vString(R.string.voice_note_hold),
                                            tint = Color.White
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            val trimmed = messageText.trim()
                                            if (trimmed.isNotBlank()) {
                                                val resolvedMentions = VyoraChatInteractionHelper.resolveSentMentions(
                                                    text = trimmed,
                                                    pendingMentions = pendingMentions,
                                                    candidates = privateMentionCandidates
                                                )
                                                val reply = activeReplyDraft
                                                viewModel.sendVyoraPrivateMessage(
                                                    chatId = chatId,
                                                    participantIds = participantIds,
                                                    senderName = selfDisplayName,
                                                    senderAvatarUrl = selfAvatarUrl,
                                                    type = "text",
                                                    text = trimmed,
                                                    replyToMessageId = reply?.messageId.orEmpty(),
                                                    replyToSenderName = reply?.senderName.orEmpty(),
                                                    replyToText = reply?.previewText.orEmpty(),
                                                    replyToType = reply?.messageType ?: "text",
                                                    mentionedUserIds = resolvedMentions.userIds,
                                                    mentionedNames = resolvedMentions.names
                                                )
                                                messageText = ""
                                                activeReplyDraft = null
                                                pendingMentions.clear()
                                            }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(RedRosePrimary)
                                            .testTag("vyora_popup_send_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = vString(R.string.send),
                                            tint = Color.White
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

    if (showInteractionsSheet) {
        VyoraChatInteractionsSheet(
            summary = privateInteractionSummary,
            initialTab = interactionsInitialTab,
            currentUserId = currentUserId,
            chatProfilesMap = chatProfilesMap,
            activeUsersMap = activeUsersMap,
            isPrivateTheme = true,
            onJumpToMessage = jumpToPrivateMessage,
            onToggleLike = togglePrivateLike,
            onReplyToItem = { item ->
                activeReplyDraft = VyoraReplyDraft(
                    messageId = item.messageId,
                    senderId = item.senderId,
                    senderName = item.senderName.ifBlank { peerName },
                    previewText = VyoraChatInteractionHelper.previewTextForMessage(item.messageType, item.text, isArabic),
                    messageType = item.messageType
                )
            },
            onDismiss = { showInteractionsSheet = false }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = RedRoseSoftBg,
            title = { Text(vString(R.string.vyora_chat_clear_chat_confirm_title), fontWeight = FontWeight.Bold, color = RedRoseInk) },
            text = { Text(vString(R.string.vyora_chat_clear_chat_confirm_body), color = RedRoseMuted) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearVyoraPrivateChat(chatId)
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedRosePrimary, contentColor = Color.White),
                    modifier = Modifier.testTag("vyora_confirm_clear_chat_btn")
                ) {
                    Text(vString(R.string.vyora_chat_clear_chat_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(vString(R.string.dismiss), color = RedRoseMuted)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VyoraPrivateRoseBubble(
    message: VyoraPrivateMessage,
    isMine: Boolean,
    cleanText: String,
    isLikedByMe: Boolean,
    isHighlighted: Boolean,
    allowedEditWindowMinutes: Long,
    onReplyTap: () -> Unit,
    onLikeTap: () -> Unit,
    onLikesCountTap: () -> Unit,
    onReplyQuoteTap: () -> Unit,
    onEditMessage: (String) -> Unit,
    onCopiedToast: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var isPlayingVoice by remember { mutableStateOf(false) }
    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var showImagePreview by remember { mutableStateOf(false) }
    var showVideoPreview by remember { mutableStateOf(false) }
    var showMessageMenu by remember { mutableStateOf(false) }
    var menuOpenedAtMs by remember { mutableLongStateOf(0L) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editDraft by remember(message.id, message.text) { mutableStateOf(message.text) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activePlayer?.stop() }
            runCatching { activePlayer?.release() }
            activePlayer = null
        }
    }

    val timeStr = remember(message.createdAtMs) {
        if (message.createdAtMs > 0L) SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(message.createdAtMs)) else ""
    }
    val safeWindowMinutes = allowedEditWindowMinutes.coerceIn(5L, 30L)
    val effectiveNowMs = if (menuOpenedAtMs > 0L) menuOpenedAtMs else System.currentTimeMillis()
    val isWithinEditWindow = message.createdAtMs <= 0L || (effectiveNowMs - message.createdAtMs) <= safeWindowMinutes * 60_000L
    val openContextMenu = {
        menuOpenedAtMs = System.currentTimeMillis()
        showMessageMenu = true
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = when {
                isHighlighted && isMine -> Color(0xFF9C1028)
                isHighlighted -> Color(0xFFFFD8E0)
                isMine -> RedRosePrimary
                else -> Color.White
            },
            border = when {
                isHighlighted -> BorderStroke(2.dp, Color(0xFFFFB300))
                isMine -> null
                else -> BorderStroke(1.dp, RedRoseCardBorder)
            },
            modifier = Modifier
                .widthIn(max = 270.dp)
                .combinedClickable(
                    onClick = { if (message.type == "text") openContextMenu() },
                    onLongClick = openContextMenu
                )
                .testTag("vyora_private_msg_bubble_${message.id}")
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                if (message.replyToMessageId.isNotBlank() || message.replyToText.isNotBlank()) {
                    VyoraReplyQuoteBox(
                        senderName = message.replyToSenderName,
                        previewText = message.replyToText,
                        accentColor = if (isMine) Color(0xFFFFD54F) else RedRosePrimary,
                        backgroundColor = if (isMine) Color.Black.copy(alpha = 0.18f) else RedRoseSoftBg,
                        titleColor = if (isMine) Color(0xFFFFE082) else RedRosePrimary,
                        bodyColor = if (isMine) Color.White.copy(alpha = 0.88f) else RedRoseMuted,
                        onClick = onReplyQuoteTap
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                when (message.type) {
                    "image" -> if (message.mediaUrl.isNotBlank()) {
                        AsyncImage(
                            model = message.mediaUrl,
                            contentDescription = "Photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(190.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showImagePreview = true }
                        )
                    }
                    "video" -> Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isMine) Color.Black.copy(alpha = 0.25f) else RedRoseSoftBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (message.mediaUrl.isNotBlank()) showVideoPreview = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = vString(R.string.vyora_chat_tap_play_video),
                                tint = if (isMine) Color.White else RedRosePrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = vString(R.string.vyora_chat_tap_play_video),
                                color = if (isMine) Color.White else RedRoseInk,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    "audio" -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            if (isPlayingVoice) {
                                runCatching { activePlayer?.stop() }
                                runCatching { activePlayer?.release() }
                                activePlayer = null
                                isPlayingVoice = false
                            } else if (message.mediaUrl.isNotBlank()) {
                                isPlayingVoice = true
                                try {
                                    activePlayer = MediaPlayer().apply {
                                        setDataSource(context, Uri.parse(message.mediaUrl))
                                        setOnPreparedListener { start() }
                                        setOnCompletionListener {
                                            isPlayingVoice = false
                                            runCatching { it.release() }
                                            activePlayer = null
                                        }
                                        setOnErrorListener { player, _, _ ->
                                            isPlayingVoice = false
                                            runCatching { player.release() }
                                            activePlayer = null
                                            true
                                        }
                                        prepareAsync()
                                    }
                                } catch (_: Exception) {
                                    isPlayingVoice = false
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (isPlayingVoice) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = "Voice Note",
                            tint = if (isMine) Color.White else RedRosePrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "🎙️ ${(message.audioDurationMs / 1000L).coerceAtLeast(1)}s",
                            color = if (isMine) Color.White else RedRoseInk,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    else -> {
                        val styledText = remember(cleanText, message.mentionedNames, isMine) {
                            VyoraChatInteractionHelper.buildMentionAnnotatedString(
                                text = cleanText,
                                mentionedNames = message.mentionedNames,
                                mentionColor = if (isMine) Color(0xFFFFEB3B) else RedRosePrimary,
                                developerColor = if (isMine) Color(0xFFFFD54F) else Color(0xFFB26A00)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .combinedClickable(
                                    onClick = openContextMenu,
                                    onLongClick = openContextMenu
                                )
                                .testTag("vyora_private_msg_text_${message.id}")
                        ) {
                            Text(
                                text = styledText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isMine) Color.White else RedRoseInk
                            )
                        }
                    }
                }
                DropdownMenu(
                    expanded = showMessageMenu,
                    onDismissRequest = { showMessageMenu = false }
                ) {
                    if (isMine && message.type == "text" && message.id.isNotBlank()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isWithinEditWindow) {
                                        vString(R.string.vyora_chat_edit_text_action)
                                    } else {
                                        vString(R.string.vyora_chat_edit_window_expired, safeWindowMinutes.toInt())
                                    }
                                )
                            },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            enabled = isWithinEditWindow,
                            onClick = {
                                showMessageMenu = false
                                editDraft = message.text
                                showEditDialog = true
                            },
                            modifier = Modifier.testTag("vyora_private_msg_edit_menu_${message.id}")
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(vString(R.string.vyora_chat_reply_action)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null) },
                        onClick = {
                            showMessageMenu = false
                            onReplyTap()
                        }
                    )
                    if (cleanText.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text(vString(R.string.vyora_chat_copy_text_action)) },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                            onClick = {
                                showMessageMenu = false
                                clipboardManager.setText(AnnotatedString(message.text.ifBlank { cleanText }))
                                onCopiedToast()
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isLikedByMe) {
                                        if (isMine) Color.White.copy(alpha = 0.22f) else RedRosePrimary.copy(alpha = 0.12f)
                                    } else Color.Transparent
                                )
                                .clickable(enabled = message.id.isNotBlank(), onClick = onLikeTap)
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                .testTag("vyora_private_msg_like_${message.id}")
                        ) {
                            Icon(
                                imageVector = if (isLikedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (isLikedByMe) {
                                    vString(R.string.vyora_chat_unlike_cd)
                                } else {
                                    vString(R.string.vyora_chat_like_cd)
                                },
                                tint = when {
                                    isMine && isLikedByMe -> Color(0xFFFFD54F)
                                    isMine -> Color.White.copy(alpha = 0.85f)
                                    isLikedByMe -> RedRosePrimary
                                    else -> RedRoseMuted
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            if (message.likedBy.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = message.likedBy.size.toString(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isMine) Color.White else RedRosePrimary,
                                    modifier = Modifier.clickable(onClick = onLikesCountTap)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = message.id.isNotBlank(), onClick = onReplyTap)
                                .padding(horizontal = 5.dp, vertical = 3.dp)
                                .testTag("vyora_private_msg_reply_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Reply,
                                contentDescription = vString(R.string.vyora_chat_reply_action),
                                tint = if (isMine) Color.White.copy(alpha = 0.85f) else RedRoseMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    if (timeStr.isNotBlank() || message.isEdited) {
                        Text(
                            text = buildString {
                                if (message.isEdited) {
                                    append(vString(R.string.vyora_chat_edited_badge))
                                    if (timeStr.isNotBlank()) append(" • ")
                                }
                                append(timeStr)
                            },
                            fontSize = 10.sp,
                            color = if (isMine) Color.White.copy(alpha = 0.78f) else RedRoseMuted
                        )
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = RedRoseSoftBg,
            title = {
                Text(
                    text = vString(R.string.vyora_chat_edit_message_title),
                    fontWeight = FontWeight.Bold,
                    color = RedRoseInk
                )
            },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { editDraft = it.take(2000) },
                    label = { Text(vString(R.string.vyora_chat_edit_message_hint)) },
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vyora_private_edit_dialog_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = editDraft.trim()
                        if (trimmed.isNotEmpty() && trimmed != message.text.trim()) {
                            onEditMessage(trimmed)
                        }
                        showEditDialog = false
                    },
                    enabled = editDraft.trim().isNotEmpty() && editDraft.trim() != message.text.trim(),
                    colors = ButtonDefaults.buttonColors(containerColor = RedRosePrimary, contentColor = Color.White),
                    modifier = Modifier.testTag("vyora_private_edit_dialog_save")
                ) {
                    Text(vString(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(vString(R.string.cancel_action), color = RedRoseMuted)
                }
            }
        )
    }

    if (showImagePreview && message.mediaUrl.isNotBlank()) {
        Dialog(onDismissRequest = { showImagePreview = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { showImagePreview = false },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(model = message.mediaUrl, contentDescription = "Photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                Button(
                    onClick = { showImagePreview = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                ) { Text(vString(R.string.vyora_chat_close_preview)) }
            }
        }
    }

    if (showVideoPreview && message.mediaUrl.isNotBlank()) {
        Dialog(onDismissRequest = { showVideoPreview = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                StandaloneVideoPlayer(videoUrl = message.mediaUrl, useController = true, loop = false, modifier = Modifier.fillMaxSize())
                Button(
                    onClick = { showVideoPreview = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                ) { Text(vString(R.string.vyora_chat_close_preview)) }
            }
        }
    }
}
