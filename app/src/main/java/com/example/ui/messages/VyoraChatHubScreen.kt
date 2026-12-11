package com.example.ui.messages

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VyoraChatRegistrationDialog(
    viewModel: VyoraAppViewModel,
    onDismiss: () -> Unit,
    onRegistered: (VyoraChatProfile) -> Unit
) {
    val context = LocalContext.current
    val customRooms by viewModel.vyoraCustomRooms.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()

    var name by remember { mutableStateOf(currentUserProfile?.displayName.orEmpty()) }
    var pseudonym by remember { mutableStateOf(currentUserProfile?.username.orEmpty()) }
    var birthdate by remember { mutableStateOf("") }
    var avatarUri by remember { mutableStateOf(currentUserProfile?.avatarUrl.orEmpty()) }
    var selectedRoomId by remember { mutableStateOf(customRooms.firstOrNull()?.id ?: "room_global") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            avatarUri = uri.toString()
        }
    }

    val calendar = remember { Calendar.getInstance() }
    val datePickerDialog = remember(context) {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val m = (month + 1).toString().padStart(2, '0')
                val d = dayOfMonth.toString().padStart(2, '0')
                birthdate = "$year-$m-$d"
            },
            calendar.get(Calendar.YEAR) - 18,
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = vString(R.string.vyora_chat_register_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = vString(R.string.vyora_chat_register_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            // Avatar photo selection with round preview
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                contentAlignment = Alignment.Center
            ) {
                if (avatarUri.isNotBlank()) {
                    AsyncImage(
                        model = avatarUri,
                        contentDescription = "Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = vString(R.string.vyora_chat_pick_avatar),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            TextButton(
                onClick = {
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            ) {
                Text(if (avatarUri.isBlank()) vString(R.string.vyora_chat_pick_avatar) else vString(R.string.vyora_chat_change_avatar))
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Full Name Input
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(vString(R.string.vyora_chat_full_name_hint)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Pseudonym / Alias Input
            OutlinedTextField(
                value = pseudonym,
                onValueChange = { pseudonym = it },
                label = { Text(vString(R.string.vyora_chat_pseudonym_hint)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Birthdate with interactive Calendar button
            OutlinedTextField(
                value = birthdate,
                onValueChange = { birthdate = it },
                label = { Text(vString(R.string.vyora_chat_birthdate_hint)) },
                trailingIcon = {
                    IconButton(onClick = { datePickerDialog.show() }) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = vString(R.string.vyora_chat_select_birthdate),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { datePickerDialog.show() },
                singleLine = true
            )

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.vyora_chat_select_room),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                GreenOnlineLamp(showLabel = true)
            }
            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.height(130.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(customRooms, key = { it.id }) { room ->
                    val isSelected = selectedRoomId == room.id
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedRoomId = room.id }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = room.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(Icons.Filled.Done, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = {
                    if (name.isNotBlank() && pseudonym.isNotBlank()) {
                        val profile = VyoraChatProfile(
                            name = name.trim(),
                            pseudonym = pseudonym.trim(),
                            birthdate = birthdate.trim(),
                            avatarUri = avatarUri.trim(),
                            isRegistered = true,
                            selectedRoomId = selectedRoomId
                        )
                        VyoraChatPrefs.saveProfile(context, profile)
                        onRegistered(profile)
                    }
                },
                enabled = name.isNotBlank() && pseudonym.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(vString(R.string.vyora_chat_start_btn), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VyoraChatHubScreen(
    viewModel: VyoraAppViewModel,
    initialRoomId: String = "room_global",
    onBack: () -> Unit,
    onOpenPrivateChat: (conversationId: String, peerId: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = VyoraTheme.tokens

    var currentTab by remember { mutableStateOf(VyoraChatSectionTab.ROOMS) }
    val customRooms by viewModel.vyoraCustomRooms.collectAsStateWithLifecycle()
    var activeRoomId by remember { mutableStateOf(initialRoomId) }
    var showSwitchRoomSheet by remember { mutableStateOf(false) }

    val activeRoom = remember(customRooms, activeRoomId) {
        customRooms.firstOrNull { it.id == activeRoomId } ?: customRooms.firstOrNull()
    }
    val targetPeerId = remember(activeRoom) {
        "room_${activeRoom?.id?.removePrefix("room_") ?: "global"}"
    }

    var conversationId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(targetPeerId) {
        val cid = viewModel.openConversationWith(targetPeerId)
        conversationId = cid
    }

    val messages by (conversationId?.let { viewModel.observeMessages(it) } ?: flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val users by viewModel.activeUsers.collectAsStateWithLifecycle()
    val currentUserId = viewModel.currentUserId

    var messageText by remember { mutableStateOf("") }
    var isRecordingAudio by remember { mutableStateOf(false) }
    var audioStartMs by remember { mutableLongStateOf(0L) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && conversationId != null) {
            val pIds = listOf(currentUserId, targetPeerId).sorted()
            viewModel.sendChatMessage(conversationId!!, pIds, "image", mediaUri = uri)
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && conversationId != null) {
            val pIds = listOf(currentUserId, targetPeerId).sorted()
            viewModel.sendChatMessage(conversationId!!, pIds, "video", mediaUri = uri)
        }
    }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            viewModel.showToast("Microphone permission required for voice notes")
        }
    }

    DisposableEffect(conversationId) {
        if (conversationId != null) {
            viewModel.setActiveChatConversation(conversationId)
        }
        onDispose {
            viewModel.setActiveChatConversation(null)
            try {
                mediaRecorder?.release()
            } catch (_: Exception) {}
        }
    }

    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = when (currentTab) {
                                        VyoraChatSectionTab.ROOMS -> activeRoom?.name ?: vString(R.string.vyora_chat_tab_rooms)
                                        VyoraChatSectionTab.FRIENDS -> vString(R.string.vyora_chat_tab_friends)
                                        VyoraChatSectionTab.AVAILABLE_USERS -> vString(R.string.vyora_chat_tab_available)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                GreenOnlineLamp(showLabel = true)
                            }
                            Text(
                                text = when (currentTab) {
                                    VyoraChatSectionTab.ROOMS -> if (activeRoom?.type == "country") "غرفة دولة 🌍" else "غرفة عامة 🌟"
                                    VyoraChatSectionTab.FRIENDS -> "أصدقاؤك المتصلون الآن"
                                    VyoraChatSectionTab.AVAILABLE_USERS -> "مجتمع فيورا التفاعلي"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (currentTab == VyoraChatSectionTab.ROOMS) {
                        OutlinedButton(
                            onClick = { showSwitchRoomSheet = true },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(vString(R.string.vyora_chat_switch_room), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.navigationBarsPadding(),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                NavigationBarItem(
                    selected = currentTab == VyoraChatSectionTab.ROOMS,
                    onClick = { currentTab = VyoraChatSectionTab.ROOMS },
                    icon = { Icon(Icons.Filled.Forum, contentDescription = null) },
                    label = { Text(vString(R.string.vyora_chat_tab_rooms)) }
                )
                NavigationBarItem(
                    selected = currentTab == VyoraChatSectionTab.FRIENDS,
                    onClick = { currentTab = VyoraChatSectionTab.FRIENDS },
                    icon = { Icon(Icons.Filled.PeopleAlt, contentDescription = null) },
                    label = { Text(vString(R.string.vyora_chat_tab_friends)) }
                )
                NavigationBarItem(
                    selected = currentTab == VyoraChatSectionTab.AVAILABLE_USERS,
                    onClick = { currentTab = VyoraChatSectionTab.AVAILABLE_USERS },
                    icon = { Icon(Icons.Filled.WifiTethering, contentDescription = null) },
                    label = { Text(vString(R.string.vyora_chat_tab_available)) }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (currentTab) {
                VyoraChatSectionTab.ROOMS -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                    ) {
                        // Room Banner with Switch Room quick trigger
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Text(
                                        text = "${activeRoom?.name ?: ""} • ${vString(R.string.vyora_chat_active_room)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                TextButton(onClick = { showSwitchRoomSheet = true }) {
                                    Text(vString(R.string.vyora_chat_switch_room), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        // Sequential Messages List
                        if (messages.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = vString(R.string.vyora_chat_no_messages_in_room),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(messages, key = { it.id }) { msg ->
                                    val isMine = msg.senderId == currentUserId
                                    val senderUser = users.firstOrNull { it.userId == msg.senderId }
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                                    ) {
                                        if (!isMine) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(bottom = 2.dp, start = 4.dp)
                                            ) {
                                                VyoraAvatar(
                                                    avatarUrl = senderUser?.avatarUrl.orEmpty(),
                                                    name = senderUser?.displayName ?: "User",
                                                    size = 20.dp
                                                )
                                                Text(
                                                    text = senderUser?.displayName ?: "عضو فيورا",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.widthIn(max = 280.dp)
                                        ) {
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Chat Input Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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

                            IconButton(
                                onClick = {
                                    val clean = viewModel.filterProfanity(messageText.trim())
                                    if (clean.isNotBlank() && conversationId != null) {
                                        val pIds = listOf(currentUserId, targetPeerId).sorted()
                                        viewModel.sendChatMessage(conversationId!!, pIds, "text", text = clean)
                                        messageText = ""
                                    }
                                },
                                enabled = messageText.isNotBlank(),
                                modifier = Modifier
                                    .size(46.dp)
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

                VyoraChatSectionTab.FRIENDS -> {
                    var friendSearchQuery by remember { mutableStateOf("") }
                    val filteredFriends = remember(users, currentUserId, friendSearchQuery) {
                        users.filter {
                            it.userId != currentUserId &&
                                (friendSearchQuery.isBlank() || it.displayName.contains(friendSearchQuery, ignoreCase = true) || it.username.contains(friendSearchQuery, ignoreCase = true))
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        OutlinedTextField(
                            value = friendSearchQuery,
                            onValueChange = { friendSearchQuery = it },
                            placeholder = { Text("بحث في الأصدقاء…") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredFriends, key = { it.userId }) { friend ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box {
                                            VyoraAvatar(avatarUrl = friend.avatarUrl, name = friend.displayName, size = 48.dp)
                                            GreenOnlineLamp(
                                                size = 11.dp,
                                                modifier = Modifier.align(Alignment.BottomEnd)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(friend.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                                if (friend.isVerified) {
                                                    VerifiedBlueBadge(size = 15.dp)
                                                }
                                            }
                                            Text("@${friend.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }

                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    val convId = viewModel.openConversationWith(friend.userId)
                                                    if (convId != null) {
                                                        onOpenPrivateChat(convId, friend.userId)
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(vString(R.string.vyora_chat_private_chat), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                VyoraChatSectionTab.AVAILABLE_USERS -> {
                    var availableSearchQuery by remember { mutableStateOf("") }
                    val availableUsers = remember(users, currentUserId, availableSearchQuery) {
                        users.filter {
                            it.userId != currentUserId &&
                                (availableSearchQuery.isBlank() || it.displayName.contains(availableSearchQuery, ignoreCase = true) || it.username.contains(availableSearchQuery, ignoreCase = true))
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        OutlinedTextField(
                            value = availableSearchQuery,
                            onValueChange = { availableSearchQuery = it },
                            placeholder = { Text("بحث في الأشخاص المتاحين…") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(availableUsers, key = { it.userId }) { user ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box {
                                            VyoraAvatar(avatarUrl = user.avatarUrl, name = user.displayName, size = 48.dp)
                                            GreenOnlineLamp(
                                                size = 11.dp,
                                                modifier = Modifier.align(Alignment.BottomEnd)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                                if (user.isVerified) {
                                                    VerifiedBlueBadge(size = 15.dp)
                                                }
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                GreenOnlineLamp(size = 8.dp, showLabel = true, label = vString(R.string.vyora_chat_online_lamp))
                                                Text("• @${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val convId = viewModel.openConversationWith(user.userId)
                                                        if (convId != null) {
                                                            onOpenPrivateChat(convId, user.userId)
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Text(vString(R.string.vyora_chat_private_chat), style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal Sheet to Switch Rooms
    if (showSwitchRoomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSwitchRoomSheet = false }
        ) {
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
                    GreenOnlineLamp(showLabel = true)
                }
                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    modifier = Modifier.height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(customRooms, key = { it.id }) { room ->
                        val isSelected = activeRoomId == room.id
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeRoomId = room.id
                                    showSwitchRoomSheet = false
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
                                GreenOnlineLamp(size = 8.dp)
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
