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
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Button
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ChatMessage
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.StandaloneVideoPlayer
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import com.example.ui.feed.StoriesStrip
import com.example.ui.feed.StoryViewerDialog
import com.example.data.model.UserStory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsListScreen(
    viewModel: VyoraAppViewModel,
    onOpenChat: (conversationId: String, peerId: String) -> Unit,
    onOpenVyoraChat: (roomId: String) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val users by viewModel.activeUsers.collectAsStateWithLifecycle()
    val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
    val activeStories by viewModel.activeStories.collectAsStateWithLifecycle()
    val chatPresences by viewModel.vyoraChatPresences.collectAsStateWithLifecycle()
    val currentUserId = viewModel.currentUserId
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showRegistrationDialog by remember { mutableStateOf(false) }
    var selectedStoryIndex by remember { mutableStateOf<Int?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (isActive) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val realActiveInChatCount = remember(chatPresences, blockedIds, nowMs) {
        chatPresences.count { it.isCurrentlyOnline(nowMs) && it.resolvedUserId() !in blockedIds }
    }

    val openVyoraChat = {
        if (!VyoraChatPrefs.isRegistered(context)) {
            showRegistrationDialog = true
        } else {
            val savedRoomId = VyoraChatPrefs.getProfile(context).selectedRoomId
            onOpenVyoraChat(savedRoomId)
        }
    }

    val visibleConversations = remember(conversations, blockedIds, searchQuery) {
        conversations.filter { conv ->
            val peerId = conv.participantIds.firstOrNull { it != viewModel.currentUserId }
            val peer = users.firstOrNull { it.userId == peerId }
            val matchesSearch = searchQuery.isBlank() ||
                peer?.displayName?.contains(searchQuery, ignoreCase = true) == true ||
                conv.lastMessage.contains(searchQuery, ignoreCase = true)
            peerId != null && peerId !in blockedIds && matchesSearch
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.box_of_roses_title), fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(
                        onClick = openVyoraChat,
                        modifier = Modifier.testTag("top_vyora_chat_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                contentDescription = vString(R.string.vyora_chat_title),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "شات فيورا",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (realActiveInChatCount > 0) {
                                GreenOnlineLamp(size = 7.dp)
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewChatSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("new_chat_fab")
            ) {
                VyoraThemeIcon(
                    kind = VyoraThemeIconKind.MESSAGES,
                    contentDescription = vString(R.string.new_chat),
                    size = 26.dp,
                    isSelected = true,
                    tintOverride = if (VyoraTheme.tokens.id == AppThemeCatalog.THEME_DEFAULT) MaterialTheme.colorScheme.onPrimary else null
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Horizontal Stories Strip at Top of Messages
            if (activeStories.isNotEmpty()) {
                StoriesStrip(
                    stories = activeStories,
                    currentUserId = currentUserId,
                    verifiedUserIds = verifiedUserIds,
                    onStoryClick = { idx -> selectedStoryIndex = idx },
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            // Interactive Vyora Chat Entry Card with Real Active In-Chat Presence Count
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable { openVyoraChat() }
                    .testTag("open_vyora_chat_banner")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "شات فيورا الجماعي",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (realActiveInChatCount > 0) {
                                GreenOnlineLamp(
                                    size = 9.dp,
                                    showLabel = true,
                                    label = vString(R.string.vyora_chat_online_count, realActiveInChatCount)
                                )
                            }
                        }
                        Text(
                            text = "غرف الدردشة • الأصدقاء • الأشخاص المتاحون",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (visibleConversations.isEmpty()) {
                VyoraEmptyState(
                    iconKind = VyoraThemeIconKind.MESSAGES,
                    title = vString(R.string.box_of_roses_title),
                    subtitle = vString(R.string.no_messages_yet),
                    actionLabel = vString(R.string.new_chat),
                    onAction = { showNewChatSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visibleConversations, key = { it.id }) { conv ->
                        val peerId = conv.participantIds.firstOrNull { it != viewModel.currentUserId }.orEmpty()
                        val peer = users.firstOrNull { it.userId == peerId }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenChat(conv.id, peerId) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VyoraAvatar(
                                    avatarUrl = peer?.avatarUrl.orEmpty(),
                                    name = peer?.displayName ?: peerId.take(2),
                                    size = 48.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = peer?.displayName ?: "@${peerId.take(8)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (peer?.isVerified == true) {
                                            VerifiedBlueBadge(size = 15.dp)
                                        }
                                    }
                                    Text(
                                        text = conv.lastMessage.ifBlank { "Tap to chat" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteConversation(conv.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete_chat), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedStoryIndex != null) {
        StoryViewerDialog(
            stories = activeStories,
            initialIndex = selectedStoryIndex ?: 0,
            verifiedUserIds = verifiedUserIds,
            onMarkViewed = { storyId -> viewModel.markStoryViewed(storyId) },
            canDeleteStory = { story -> story.userId == currentUserId },
            onDeleteStory = { story -> scope.launch { viewModel.deleteStory(story.id) } },
            onDismiss = { selectedStoryIndex = null }
        )
    }

    if (showRegistrationDialog) {
        VyoraChatRegistrationDialog(
            viewModel = viewModel,
            onDismiss = { showRegistrationDialog = false },
            onRegistered = { profile ->
                showRegistrationDialog = false
                onOpenVyoraChat(profile.selectedRoomId)
            }
        )
    }

    if (showNewChatSheet) {
        ModalBottomSheet(onDismissRequest = { showNewChatSheet = false }) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(vString(R.string.new_chat), style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val candidates = users.filter { it.userId != viewModel.currentUserId && it.userId !in blockedIds }
                    items(candidates, key = { it.userId }) { user ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showNewChatSheet = false
                                    scope.launch {
                                        val convId = viewModel.openConversationWith(user.userId)
                                        if (convId != null) {
                                            onOpenChat(convId, user.userId)
                                        }
                                    }
                                }
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                VyoraAvatar(avatarUrl = user.avatarUrl, name = user.displayName, size = 42.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                                        if (user.isVerified) {
                                            VerifiedBlueBadge(size = 15.dp)
                                        }
                                    }
                                    Text("@${user.username}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    conversationId: String,
    peerId: String,
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val users by viewModel.activeUsers.collectAsStateWithLifecycle()
    val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
    val messages by viewModel.observeMessages(conversationId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val customRooms by viewModel.vyoraCustomRooms.collectAsStateWithLifecycle()
    val isRoom = peerId.startsWith("room_")
    val cleanRoomId = peerId.removePrefix("room_")
    val currentRoom = if (isRoom) {
        customRooms.firstOrNull { it.id == cleanRoomId || it.id == peerId || "room_${it.id}" == peerId }
    } else null
    var showInvitePrivateSheet by remember { mutableStateOf(false) }
    var showSwitchRoomSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val chatPresences by viewModel.vyoraChatPresences.collectAsStateWithLifecycle()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val activePresences = remember(chatPresences, blockedIds, nowMs) {
        chatPresences.filter { it.isCurrentlyOnline(nowMs) && it.resolvedUserId() !in blockedIds }
    }

    val observedPeer by remember(peerId, isRoom) {
        if (isRoom || peerId.isBlank()) flowOf(null) else viewModel.observeUserProfile(peerId)
    }.collectAsStateWithLifecycle(initialValue = null)
    val peer = observedPeer ?: users.firstOrNull { it.resolvedUserId() == peerId }
    val participantIds = remember(viewModel.currentUserId, peerId) {
        listOf(viewModel.currentUserId, peerId).filter { it.isNotBlank() }.distinct().sorted()
    }
    var messageText by remember { mutableStateOf("") }
    var isRecordingAudio by remember { mutableStateOf(false) }
    var audioStartMs by remember { mutableLongStateOf(0L) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.sendChatMessage(conversationId, participantIds, "image", mediaUri = uri)
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.sendChatMessage(conversationId, participantIds, "video", mediaUri = uri)
        }
    }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            viewModel.showToast("Microphone permission required for voice notes")
        }
    }

    LaunchedEffect(messages) {
        messages.forEach { msg ->
            if (msg.senderId != viewModel.currentUserId && viewModel.currentUserId !in msg.readBy) {
                viewModel.markMessageRead(conversationId, msg)
            }
        }
    }

    DisposableEffect(conversationId, viewModel) {
        viewModel.setActiveChatConversation(conversationId)
        onDispose {
            viewModel.setActiveChatConversation(null)
            try {
                mediaRecorder?.release()
            } catch (_: Exception) {
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (isRoom) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (currentRoom != null && currentRoom.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = currentRoom.thumbnailUrl,
                                    contentDescription = currentRoom.name,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Filled.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = currentRoom?.name ?: "غرفة شات فيورا",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val roomActiveCount = activePresences.count {
                                        it.currentRoomId == currentRoom?.id || it.currentRoomId == peerId
                                    }
                                    if (roomActiveCount > 0) {
                                        GreenOnlineLamp(
                                            size = 8.dp,
                                            showLabel = true,
                                            label = vString(R.string.vyora_chat_online_count, roomActiveCount)
                                        )
                                    }
                                }
                                Text(
                                    text = if (currentRoom?.type == "country") "غرفة دولة 🌍" else "غرفة عامة 🌟",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            VyoraAvatar(avatarUrl = peer?.avatarUrl.orEmpty(), name = peer?.displayName ?: "U", size = 36.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = peer?.displayName ?: "@${peerId.take(8)}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (peer?.isVerified == true) {
                                Spacer(modifier = Modifier.width(5.dp))
                                VerifiedBlueBadge(size = 16.dp)
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isRoom) {
                        IconButton(
                            onClick = { showSwitchRoomSheet = true },
                            modifier = Modifier.testTag("switch_room_action_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = vString(R.string.vyora_chat_switch_room),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { showInvitePrivateSheet = true }) {
                            Icon(
                                imageVector = Icons.Filled.PersonAdd,
                                contentDescription = vString(R.string.vyora_chat_invite_private),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        IconButton(onClick = {
                            viewModel.toggleBlockUser(peerId)
                            onBack()
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Block,
                                contentDescription = if (peerId in blockedIds) vString(R.string.unblock_user) else vString(R.string.block_user),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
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
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == viewModel.currentUserId
                    val isRead = msg.readBy.size >= 2
                    val sender = users.firstOrNull { it.userId == msg.senderId }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                    ) {
                        if (!isMine && isRoom) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(bottom = 2.dp, start = 4.dp)
                            ) {
                                VyoraAvatar(
                                    avatarUrl = sender?.avatarUrl.orEmpty(),
                                    name = sender?.displayName ?: "User",
                                    size = 20.dp
                                )
                                Text(
                                    text = sender?.displayName ?: "عضو فيورا",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        ChatBubble(
                            message = msg,
                            isMine = isMine,
                            isRead = isRead,
                            cleanText = viewModel.filterProfanity(msg.text)
                        )
                    }
                }
            }

            if (isRecordingAudio) {
                Surface(color = tokens.tertiary.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(vString(R.string.recording_voice), color = tokens.tertiary, style = MaterialTheme.typography.labelLarge)
                        IconButton(onClick = {
                            try {
                                mediaRecorder?.stop()
                                mediaRecorder?.release()
                            } catch (_: Exception) {
                            }
                            mediaRecorder = null
                            isRecordingAudio = false
                            val f = audioFile
                            if (f != null && f.exists()) {
                                val duration = (System.currentTimeMillis() - audioStartMs).coerceAtLeast(1000L)
                                viewModel.sendChatMessage(
                                    conversationId = conversationId,
                                    participantIds = participantIds,
                                    type = "audio",
                                    mediaUri = Uri.fromFile(f),
                                    audioDurationMs = duration
                                )
                            }
                        }) {
                            Icon(Icons.Filled.Stop, contentDescription = "Send Voice", tint = tokens.tertiary)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isPrivateChat = participantIds.size <= 2 && peerId.isNotBlank() && !peerId.startsWith("room_")
                if (isPrivateChat) {
                    IconButton(onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Filled.Image, contentDescription = "Photo", tint = tokens.secondary)
                    }
                    IconButton(onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }) {
                        Icon(Icons.Filled.Videocam, contentDescription = "Video", tint = tokens.primary)
                    }
                }
                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    placeholder = { Text(vString(R.string.type_message)) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (messageText.isBlank() && isPrivateChat) {
                    IconButton(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (!hasMic) {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                val outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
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
                                    rec.release()
                                }
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(tokens.tertiary)
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = vString(R.string.voice_note_hold), tint = tokens.onTertiary)
                    }
                } else {
                    IconButton(
                        onClick = {
                            val clean = viewModel.filterProfanity(messageText.trim())
                            if (clean.isNotBlank()) {
                                viewModel.sendChatMessage(conversationId, participantIds, "text", text = clean)
                                messageText = ""
                            }
                        },
                        enabled = messageText.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (messageText.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = vString(R.string.send),
                            tint = if (messageText.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showInvitePrivateSheet) {
        ModalBottomSheet(onDismissRequest = { showInvitePrivateSheet = false }) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(vString(R.string.vyora_chat_invite_private), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val candidates = users.filter { it.userId != viewModel.currentUserId && it.userId !in blockedIds }
                    items(candidates, key = { it.userId }) { user ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showInvitePrivateSheet = false
                                    scope.launch {
                                        val convId = viewModel.openConversationWith(user.userId)
                                        if (convId != null) {
                                            viewModel.sendChatMessage(
                                                conversationId = convId,
                                                participantIds = listOf(viewModel.currentUserId, user.userId).sorted(),
                                                type = "text",
                                                text = "مرحباً! أرسلت لك دعوة محادثة خاصة من ${currentRoom?.name ?: "شات فيورا"} 💬"
                                            )
                                            onBack()
                                        }
                                    }
                                }
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                VyoraAvatar(avatarUrl = user.avatarUrl, name = user.displayName, size = 40.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("دعوة للخاص ✉️", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSwitchRoomSheet) {
        ModalBottomSheet(onDismissRequest = { showSwitchRoomSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = vString(R.string.vyora_chat_switch_room),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (activePresences.isNotEmpty()) {
                        GreenOnlineLamp(
                            showLabel = true,
                            label = vString(R.string.vyora_chat_online_count, activePresences.size)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(customRooms, key = { it.id }) { room ->
                        val isSelected = room.id == cleanRoomId || room.id == peerId || "room_${room.id}" == peerId
                        val roomCount = activePresences.count {
                            it.currentRoomId == room.id || (room.id == "room_global" && it.currentRoomId.isBlank())
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showSwitchRoomSheet = false
                                    val target = "room_${room.id.removePrefix("room_")}"
                                    scope.launch {
                                        val newCid = viewModel.openConversationWith(target)
                                        if (newCid != null) {
                                            viewModel.setActiveChatConversation(newCid)
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (room.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = room.thumbnailUrl,
                                        contentDescription = room.name,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(room.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                    Text(if (room.type == "country") "غرفة دولة 🌍" else "غرفة عامة 🌟", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (roomCount > 0) {
                                    GreenOnlineLamp(size = 8.dp, showLabel = true, label = roomCount.toString())
                                }
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Filled.Done, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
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
private fun ChatBubble(
    message: ChatMessage,
    isMine: Boolean,
    isRead: Boolean,
    cleanText: String = message.text
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    var isPlayingVoice by remember { mutableStateOf(false) }
    var activeMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var showVideoDialog by remember { mutableStateOf(false) }
    var showImageDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeMediaPlayer?.stop() }
            runCatching { activeMediaPlayer?.release() }
            activeMediaPlayer = null
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                when (message.type) {
                    "image" -> {
                        if (message.mediaUrl.isNotBlank()) {
                            AsyncImage(
                                model = message.mediaUrl,
                                contentDescription = "Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(210.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showImageDialog = true }
                            )
                        }
                    }
                    "video" -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isMine) Color.Black.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (message.mediaUrl.isNotBlank()) {
                                        showVideoDialog = true
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(tokens.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = vString(R.string.vyora_chat_tap_play_video),
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = vString(R.string.vyora_chat_tap_play_video),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    "audio" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                if (isPlayingVoice) {
                                    runCatching { activeMediaPlayer?.stop() }
                                    runCatching { activeMediaPlayer?.release() }
                                    activeMediaPlayer = null
                                    isPlayingVoice = false
                                } else if (message.mediaUrl.isNotBlank()) {
                                    isPlayingVoice = true
                                    try {
                                        val mp = MediaPlayer().apply {
                                            setDataSource(context, Uri.parse(message.mediaUrl))
                                            setOnPreparedListener { start() }
                                            setOnCompletionListener { player ->
                                                isPlayingVoice = false
                                                runCatching { player.release() }
                                                activeMediaPlayer = null
                                            }
                                            setOnErrorListener { player, _, _ ->
                                                isPlayingVoice = false
                                                runCatching { player.release() }
                                                activeMediaPlayer = null
                                                true
                                            }
                                            prepareAsync()
                                        }
                                        activeMediaPlayer = mp
                                    } catch (_: Exception) {
                                        isPlayingVoice = false
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isPlayingVoice) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = "Voice note",
                                tint = if (isMine) MaterialTheme.colorScheme.onPrimary else tokens.secondary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Voice ${(message.audioDurationMs / 1000L).coerceAtLeast(1)}s",
                                color = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = cleanText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (isMine) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isRead) Icons.Filled.DoneAll else Icons.Filled.Done,
                            contentDescription = if (isRead) "Read" else "Sent",
                            tint = if (isRead) tokens.secondary else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }

    if (showVideoDialog && message.mediaUrl.isNotBlank()) {
        Dialog(
            onDismissRequest = { showVideoDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                StandaloneVideoPlayer(
                    videoUrl = message.mediaUrl,
                    useController = true,
                    loop = false,
                    modifier = Modifier.fillMaxSize()
                )
                Button(
                    onClick = { showVideoDialog = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                ) {
                    Text(vString(R.string.vyora_chat_close_preview))
                }
            }
        }
    }

    if (showImageDialog && message.mediaUrl.isNotBlank()) {
        Dialog(
            onDismissRequest = { showImageDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { showImageDialog = false },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = message.mediaUrl,
                    contentDescription = "Photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Button(
                    onClick = { showImageDialog = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                ) {
                    Text(vString(R.string.vyora_chat_close_preview))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VyoraChatRoomsDialog(
    viewModel: VyoraAppViewModel,
    onDismiss: () -> Unit,
    onOpenChat: (conversationId: String, peerId: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    if (!VyoraChatPrefs.isRegistered(context)) {
        VyoraChatRegistrationDialog(
            viewModel = viewModel,
            onDismiss = onDismiss,
            onRegistered = { profile ->
                onDismiss()
                val cleanRoomId = profile.selectedRoomId.removePrefix("room_")
                val targetPeerId = "room_$cleanRoomId"
                scope.launch {
                    val convId = viewModel.openConversationWith(targetPeerId)
                    if (convId != null) {
                        onOpenChat(convId, targetPeerId)
                    }
                }
            }
        )
    } else {
        val customRooms by viewModel.vyoraCustomRooms.collectAsStateWithLifecycle()
        val chatPresences by viewModel.vyoraChatPresences.collectAsStateWithLifecycle()
        val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
        val activePresences = remember(chatPresences, blockedIds) {
            val now = System.currentTimeMillis()
            chatPresences.filter { it.isCurrentlyOnline(now) && it.resolvedUserId() !in blockedIds }
        }
        var selectedRoomId by remember { mutableStateOf(customRooms.firstOrNull()?.id ?: "room_global") }

        ModalBottomSheet(onDismissRequest = onDismiss) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(vString(R.string.vyora_chat_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (activePresences.isNotEmpty()) {
                        GreenOnlineLamp(
                            showLabel = true,
                            label = vString(R.string.vyora_chat_online_count, activePresences.size)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(vString(R.string.vyora_chat_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))

                Text("اختر الغرفة التفاعلية:", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.height(200.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(customRooms, key = { it.id }) { room ->
                        val isSelected = selectedRoomId == room.id
                        val roomCount = activePresences.count {
                            it.currentRoomId == room.id || (room.id == "room_global" && it.currentRoomId.isBlank())
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedRoomId = room.id }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (room.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = room.thumbnailUrl,
                                        contentDescription = room.name,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                Text(room.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                if (roomCount > 0) {
                                    GreenOnlineLamp(size = 8.dp, showLabel = true, label = roomCount.toString())
                                }
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Filled.Done, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        onDismiss()
                        scope.launch {
                            val cleanRoomId = selectedRoomId.removePrefix("room_")
                            val targetPeerId = "room_$cleanRoomId"
                            val convId = viewModel.openConversationWith(targetPeerId)
                            if (convId != null) {
                                onOpenChat(convId, targetPeerId)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(vString(R.string.join_room_btn), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}



