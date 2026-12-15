package com.example.ui.messages

import android.app.DatePickerDialog
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.VyoraChatPresence
import com.example.data.model.VyoraPrivateChat
import com.example.data.model.VyoraPublicRoomMessage
import com.example.data.model.VyoraRankDefaults
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val RoseHeaderStart = Color(0xFFFFDCE8)
private val RoseHeaderEnd = Color(0xFFFFC3D7)
private val RoseCardBg = Color(0xFFFFFAFC)
private val RoseCardMineBg = Color(0xFFFFEAF2)
private val RoseCardBorder = Color(0xFFF3BBD0)
private val RoseCardMineBorder = Color(0xFFEC407A)
private val RoseAccentDark = Color(0xFFD81B60)
private val RoseInk = Color(0xFF3A1424)
private val RoseMuted = Color(0xFF7B5263)
private val RoseInputBarStart = Color(0xFFF48FB1)
private val RoseInputBarEnd = Color(0xFFEC407A)
private val ChatNavyBar = Color(0xFF132B54)
private val ChatCenterBlue = Color(0xFF2196F3)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VyoraChatRegistrationDialog(
    viewModel: VyoraAppViewModel,
    existingProfile: VyoraChatProfile? = null,
    onDismiss: () -> Unit,
    onRegistered: (VyoraChatProfile) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val customRooms by viewModel.vyoraCustomRooms.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val rankConfigs by viewModel.vyoraRankConfigs.collectAsStateWithLifecycle()
    val chatPresences by viewModel.vyoraChatPresences.collectAsStateWithLifecycle()
    val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
    val isArabic = Locale.getDefault().language.startsWith("ar", ignoreCase = true)

    val userRank = VyoraRankDefaults.normalizeRank(
        currentUserProfile?.vyoraRank ?: existingProfile?.vyoraRank ?: 1
    )
    val rankPerm = remember(userRank, rankConfigs) {
        VyoraRankDefaults.resolvePermissions(userRank, rankConfigs)
    }
    val isEditingExisting = existingProfile?.isRegistered == true
    val allowDisplayNameEdit = !isEditingExisting || rankPerm.canChangeDisplayName
    val allowAvatarEdit = !isEditingExisting || rankPerm.canChangeAvatar
    val unlockDisplayNameRank = remember(rankConfigs) { VyoraRankDefaults.firstUnlockRankForDisplayName(rankConfigs) }
    val unlockAvatarRank = remember(rankConfigs) { VyoraRankDefaults.firstUnlockRankForAvatar(rankConfigs) }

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

    var name by remember {
        mutableStateOf(
            existingProfile?.name?.ifBlank { currentUserProfile?.displayName.orEmpty() }
                ?: currentUserProfile?.displayName.orEmpty()
        )
    }
    var pseudonym by remember {
        mutableStateOf(
            existingProfile?.pseudonym?.ifBlank { currentUserProfile?.username.orEmpty() }
                ?: currentUserProfile?.username.orEmpty()
        )
    }
    var ageText by remember {
        mutableStateOf(existingProfile?.age?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var birthdate by remember { mutableStateOf(existingProfile?.birthdate.orEmpty()) }
    var country by remember {
        mutableStateOf(
            existingProfile?.country.orEmpty()
        )
    }
    var avatarUri by remember {
        mutableStateOf(
            existingProfile?.avatarUri?.ifBlank { currentUserProfile?.avatarUrl.orEmpty() }
                ?: currentUserProfile?.avatarUrl.orEmpty()
        )
    }
    var selectedRoomId by remember {
        mutableStateOf(
            existingProfile?.selectedRoomId?.ifBlank { customRooms.firstOrNull()?.id ?: "room_global" }
                ?: customRooms.firstOrNull()?.id
                ?: "room_global"
        )
    }
    var isSaving by remember { mutableStateOf(false) }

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
                val calcAge = (calendar.get(Calendar.YEAR) - year).coerceIn(13, 120)
                if (ageText.isBlank()) {
                    ageText = calcAge.toString()
                }
            },
            calendar.get(Calendar.YEAR) - 18,
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isEditingExisting) {
                    vString(R.string.vyora_chat_edit_profile)
                } else {
                    vString(R.string.vyora_chat_register_title)
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = RoseAccentDark
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = vString(R.string.vyora_chat_register_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (isEditingExisting) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RoseHeaderStart
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Stars, contentDescription = null, tint = RoseAccentDark, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = VyoraRankDefaults.formatRankBadgeText(userRank, isArabic, rankConfigs),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RoseAccentDark
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Avatar photo selection with rank permission check on edits
            Box(
                modifier = Modifier
                    .size(82.dp)
                    .clip(CircleShape)
                    .background(RoseHeaderStart)
                    .border(2.dp, RoseAccentDark.copy(alpha = 0.35f), CircleShape)
                    .clickable(enabled = !isSaving && allowAvatarEdit) {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                contentAlignment = Alignment.Center
            ) {
                if (avatarUri.isNotBlank()) {
                    AsyncImage(
                        model = avatarUri,
                        contentDescription = vString(R.string.vyora_chat_avatar_title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = vString(R.string.vyora_chat_pick_avatar),
                        tint = RoseAccentDark,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            if (allowAvatarEdit) {
                TextButton(
                    enabled = !isSaving,
                    onClick = {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Text(
                        text = if (avatarUri.isBlank()) vString(R.string.vyora_chat_pick_avatar) else vString(R.string.vyora_chat_change_avatar),
                        color = RoseAccentDark
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = vString(R.string.vyora_chat_rank_unlock_avatar_hint, unlockAvatarRank),
                    style = MaterialTheme.typography.labelSmall,
                    color = RoseMuted
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                enabled = !isSaving && allowDisplayNameEdit,
                label = { Text(vString(R.string.vyora_chat_display_name_hint)) },
                supportingText = if (!allowDisplayNameEdit) {
                    { Text(vString(R.string.vyora_chat_rank_unlock_display_name_hint, unlockDisplayNameRank), color = RoseMuted) }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vyora_chat_display_name_input"),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = pseudonym,
                onValueChange = { pseudonym = it },
                enabled = !isSaving,
                label = { Text(vString(R.string.vyora_chat_pseudonym_hint)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = ageText,
                    onValueChange = { input ->
                        ageText = input.filter { it.isDigit() }.take(3)
                    },
                    enabled = !isSaving,
                    label = { Text(vString(R.string.vyora_chat_age_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(0.42f)
                        .testTag("vyora_chat_age_input"),
                    singleLine = true
                )
                Box(modifier = Modifier.weight(0.58f)) {
                    OutlinedTextField(
                        value = birthdate,
                        onValueChange = { birthdate = it },
                        enabled = !isSaving,
                        label = { Text(vString(R.string.vyora_chat_birthdate_hint)) },
                        trailingIcon = {
                            IconButton(
                                enabled = !isSaving,
                                onClick = { datePickerDialog.show() }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = vString(R.string.vyora_chat_select_birthdate),
                                    tint = RoseAccentDark
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(end = 48.dp)
                            .clickable(enabled = !isSaving) { datePickerDialog.show() }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = country,
                onValueChange = { country = it },
                enabled = !isSaving,
                label = { Text(vString(R.string.vyora_chat_country_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vyora_chat_country_input"),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(12.dp))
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
                if (activePresences.isNotEmpty()) {
                    GreenOnlineLamp(
                        showLabel = true,
                        label = vString(R.string.vyora_chat_online_count, activePresences.size)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.height(120.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(customRooms, key = { it.id }) { room ->
                    val isSelected = selectedRoomId == room.id
                    val roomCount = activePresences.count {
                        it.currentRoomId == room.id || (room.id == "room_global" && it.currentRoomId.isBlank())
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) RoseHeaderStart else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (isSelected) BorderStroke(1.dp, RoseAccentDark.copy(alpha = 0.45f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isSaving) { selectedRoomId = room.id }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🌸 ${room.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) RoseInk else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (roomCount > 0) {
                                GreenOnlineLamp(
                                    size = 7.dp,
                                    showLabel = true,
                                    label = roomCount.toString()
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            if (isSelected) {
                                Icon(Icons.Filled.Done, contentDescription = "Selected", tint = RoseAccentDark)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    if (name.isNotBlank() && !isSaving) {
                        scope.launch {
                            isSaving = true
                            val resolvedAvatar = if (allowAvatarEdit) {
                                viewModel.uploadVyoraChatAvatarIfNeeded(avatarUri)
                            } else {
                                existingProfile?.avatarUri ?: avatarUri
                            }
                            val parsedAge = ageText.toIntOrNull()?.coerceIn(0, 120) ?: 0
                            val finalDisplayName = if (allowDisplayNameEdit) {
                                name.trim()
                            } else {
                                existingProfile?.name.orEmpty().ifBlank { name.trim() }
                            }
                            val finalPseudonym = pseudonym.trim()
                            val profile = VyoraChatProfile(
                                name = finalDisplayName,
                                pseudonym = finalPseudonym,
                                birthdate = birthdate.trim(),
                                age = parsedAge,
                                country = country.trim(),
                                avatarUri = resolvedAvatar,
                                isRegistered = true,
                                selectedRoomId = selectedRoomId,
                                vyoraRank = userRank
                            )
                            VyoraChatPrefs.saveProfile(context, profile)
                            viewModel.syncVyoraChatProfileToCloud(
                                name = profile.name,
                                pseudonym = profile.pseudonym,
                                birthdate = profile.birthdate,
                                age = profile.age,
                                country = profile.country,
                                avatarUri = profile.avatarUri,
                                selectedRoomId = profile.selectedRoomId
                            )
                            isSaving = false
                            onRegistered(profile)
                        }
                    }
                },
                enabled = name.isNotBlank() && !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = RoseAccentDark, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vyora_chat_register_submit")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isEditingExisting) {
                        vString(R.string.save)
                    } else {
                        vString(R.string.vyora_chat_start_btn)
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VyoraChatHubScreen(
    viewModel: VyoraAppViewModel,
    initialRoomId: String = "room_global",
    initialPrivatePeerId: String = "",
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isArabic = Locale.getDefault().language.startsWith("ar", ignoreCase = true)

    val currentUserId = viewModel.currentUserId
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val activeUsers by viewModel.activeUsers.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val friendIds by viewModel.friendIds.collectAsStateWithLifecycle()
    val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val chatPresences by viewModel.vyoraChatPresences.collectAsStateWithLifecycle()
    val rankConfigs by viewModel.vyoraRankConfigs.collectAsStateWithLifecycle()
    val chatProfilesMap by viewModel.vyoraChatProfilesMap.collectAsStateWithLifecycle()
    val vyoraPrivateChats by viewModel.vyoraPrivateChats.collectAsStateWithLifecycle()
    val vyoraChatUnreadCount by viewModel.vyoraChatUnreadCount.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val storagePools by viewModel.storagePools.collectAsStateWithLifecycle()

    val resourceWorkerUrl = remember(context) {
        runCatching { context.getString(R.string.r2_signer_base_url).trim() }.getOrDefault("")
    }

    val buildResolvedRoomLink: (String, String) -> String = { roomId, roomName ->
        val origin = com.example.util.ChatRoomShareLinkBuilder.resolveChatOrigin(
            settings = adminSettings,
            storagePools = storagePools,
            fallbackWorkerUrl = resourceWorkerUrl
        )
        com.example.util.ChatRoomShareLinkBuilder.buildRoomDirectLink(
            roomId = roomId,
            roomName = roomName,
            baseUrl = origin,
            fallbackDownloadUrl = adminSettings.resolvedApkDownloadUrl()
        )
    }

    val shareRoomLink: (String, String) -> Unit = { roomId, roomName ->
        val roomLink = buildResolvedRoomLink(roomId, roomName)
        val shareText = com.example.util.ChatRoomShareLinkBuilder.buildRoomShareMessage(
            roomId = roomId,
            roomName = roomName,
            directLink = roomLink,
            fallbackDownloadUrl = adminSettings.resolvedApkDownloadUrl()
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "غرفة شات VYORA: $roomName")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.chat_room_share_btn)))
        }.onFailure {
            clipboardManager.setText(AnnotatedString(roomLink))
            viewModel.showToast(context.getString(R.string.chat_room_copied_toast))
        }
    }

    val copyRoomLink: (String, String) -> Unit = { roomId, roomName ->
        val roomLink = buildResolvedRoomLink(roomId, roomName)
        clipboardManager.setText(AnnotatedString(roomLink))
        viewModel.showToast(context.getString(R.string.chat_room_copied_toast))
    }

    var chatProfile by remember { mutableStateOf(VyoraChatPrefs.getProfile(context)) }
    var currentTab by remember { mutableStateOf(VyoraChatSectionTab.ROOMS) }
    val customRooms by viewModel.vyoraCustomRooms.collectAsStateWithLifecycle()
    var activeRoomId by remember {
        mutableStateOf(
            initialRoomId.ifBlank { chatProfile.selectedRoomId }.ifBlank { "room_global" }
        )
    }
    LaunchedEffect(initialRoomId) {
        val cleanInitial = initialRoomId.trim()
        if (cleanInitial.isNotBlank() && cleanInitial != activeRoomId) {
            activeRoomId = cleanInitial
            currentTab = VyoraChatSectionTab.ROOMS
        }
    }
    var showSwitchRoomSheet by remember { mutableStateOf(false) }
    var showEditProfileSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showPrivateInboxSheet by remember { mutableStateOf(false) }
    var isSearchVisible by remember { mutableStateOf(false) }
    var messageSearchQuery by remember { mutableStateOf("") }
    var showEmojiStrip by remember { mutableStateOf(false) }

    // Moderation & Isolated Private Popup state
    var memberChoiceTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // uid, name, avatar
    var profilePreviewTarget by remember { mutableStateOf<Pair<Triple<String, String, String>, VyoraPrivateChat?>?>(null) }
    var reportTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // uid, username, chatId
    var activePrivatePopup by remember { mutableStateOf<Triple<String, String, Pair<String, String>>?>(null) } // chatId, peerId, (peerName, peerAvatar)

    val activeRoom = remember(customRooms, activeRoomId) {
        customRooms.firstOrNull { it.id == activeRoomId } ?: customRooms.firstOrNull()
    }
    val effectiveRoomId = activeRoom?.id ?: activeRoomId.ifBlank { "room_global" }
    val activeRoomName = activeRoom?.name ?: vString(R.string.vyora_chat_tab_rooms)

    LaunchedEffect(chatProfilesMap[currentUserId], showEditProfileSheet) {
        val cloud = chatProfilesMap[currentUserId]
        if (cloud != null && !showEditProfileSheet) {
            val merged = chatProfile.copy(
                name = cloud.name.ifBlank { chatProfile.name },
                pseudonym = cloud.pseudonym.ifBlank { chatProfile.pseudonym },
                birthdate = cloud.birthdate.ifBlank { chatProfile.birthdate },
                age = if (cloud.age > 0) cloud.age else chatProfile.age,
                country = cloud.country.ifBlank { chatProfile.country },
                avatarUri = cloud.avatarUri.ifBlank { chatProfile.avatarUri },
                selectedRoomId = cloud.selectedRoomId.ifBlank { chatProfile.selectedRoomId },
                vyoraRank = cloud.rank.coerceIn(1, 20),
                isRegistered = true
            )
            if (merged != chatProfile) {
                chatProfile = merged
                VyoraChatPrefs.saveProfile(context, merged)
            }
        }
    }

    val activeUsersMap = remember(activeUsers) {
        activeUsers.associateBy { it.resolvedUserId() }
    }
    val myRank = VyoraRankDefaults.normalizeRank(currentUserProfile?.vyoraRank ?: chatProfile.vyoraRank)
    val myRankPerm = remember(myRank, rankConfigs) { VyoraRankDefaults.resolvePermissions(myRank, rankConfigs) }

    val resolveMemberInfo: (String, String, String) -> Triple<String, String, Int> = { uid, fallbackName, fallbackAvatar ->
        val cp = chatProfilesMap[uid]
        val up = activeUsersMap[uid]
        val resolvedName = cp?.name?.ifBlank { cp.pseudonym }
            ?: fallbackName.ifBlank { up?.displayName?.ifBlank { up.username }.orEmpty() }
            .ifBlank { "عضو فيورا" }
        val resolvedAvatar = cp?.avatarUri?.ifBlank { fallbackAvatar }
            ?: fallbackAvatar.ifBlank { up?.avatarUrl.orEmpty() }
        val resolvedRank = VyoraRankDefaults.normalizeRank(cp?.rank ?: up?.vyoraRank ?: 1)
        Triple(resolvedName, resolvedAvatar, resolvedRank)
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val effectiveChatDisplayName = remember(chatProfile, currentUserProfile) {
        chatProfile.name.ifBlank { chatProfile.pseudonym }
            .ifBlank { currentUserProfile?.displayName.orEmpty() }
            .ifBlank { currentUserProfile?.username.orEmpty() }
            .ifBlank { "عضو فيورا" }
    }
    val effectiveChatAvatar = remember(chatProfile, currentUserProfile) {
        chatProfile.avatarUri.ifBlank { currentUserProfile?.avatarUrl.orEmpty() }
    }

    // Real in-chat presence heartbeat & cleanup on exit
    LaunchedEffect(effectiveRoomId, effectiveChatDisplayName, effectiveChatAvatar, currentUserId) {
        if (currentUserId.isBlank()) return@LaunchedEffect
        val httpsAvatar = viewModel.uploadVyoraChatAvatarIfNeeded(effectiveChatAvatar)
        if (httpsAvatar.isNotBlank() && chatProfile.avatarUri != httpsAvatar) {
            val synced = chatProfile.copy(avatarUri = httpsAvatar, selectedRoomId = effectiveRoomId)
            chatProfile = synced
            VyoraChatPrefs.saveProfile(context, synced)
        }
        while (isActive) {
            viewModel.updateVyoraChatPresence(
                roomId = effectiveRoomId,
                displayName = effectiveChatDisplayName,
                avatarUrl = httpsAvatar.ifBlank { effectiveChatAvatar },
                inChat = true
            )
            delay(25_000L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.leaveVyoraChatPresence(
                roomId = effectiveRoomId,
                displayName = effectiveChatDisplayName,
                avatarUrl = effectiveChatAvatar
            )
        }
    }

    // Strict active in-chat members only (never whole platform users!)
    val activePresences = remember(chatPresences, blockedIds, nowMs) {
        chatPresences.filter { it.isCurrentlyOnline(nowMs) && it.resolvedUserId() !in blockedIds }
    }
    val roomOnlineCount = remember(activePresences, effectiveRoomId) {
        activePresences.count {
            it.currentRoomId == effectiveRoomId ||
                (effectiveRoomId == "room_global" && it.currentRoomId.isBlank())
        }
    }
    val availableInChat = remember(activePresences, currentUserId) {
        activePresences
            .filter { it.resolvedUserId() != currentUserId }
            .sortedByDescending { it.lastActiveMs }
    }
    val friendsInChat = remember(availableInChat, followingIds, friendIds) {
        availableInChat.filter {
            val uid = it.resolvedUserId()
            uid in friendIds || uid in followingIds
        }
    }

    val publicMessages by viewModel.observePublicRoomMessages(effectiveRoomId)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val visibleRoomMessages = remember(publicMessages, messageSearchQuery) {
        if (messageSearchQuery.isBlank()) publicMessages
        else publicMessages.filter {
            it.text.contains(messageSearchQuery, ignoreCase = true) ||
                it.senderName.contains(messageSearchQuery, ignoreCase = true)
        }
    }

    var messageText by remember { mutableStateOf("") }
    var activeReplyDraft by remember { mutableStateOf<VyoraReplyDraft?>(null) }
    val pendingMentions = remember { mutableStateMapOf<String, String>() }
    val localLikedOverrides = remember { mutableStateMapOf<String, Boolean>() }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var showInteractionsSheet by remember { mutableStateOf(false) }
    var interactionsInitialTab by remember { mutableStateOf(VyoraInteractionTab.REPLIES) }
    val roomListState = rememberLazyListState()

    LaunchedEffect(publicMessages, currentUserId) {
        val byId = publicMessages.associateBy { it.id }
        localLikedOverrides.keys.toList().forEach { id ->
            val msg = byId[id]
            if (msg == null) {
                localLikedOverrides.remove(id)
            } else {
                val serverLiked = currentUserId in msg.likedBy
                if (localLikedOverrides[id] == serverLiked) {
                    localLikedOverrides.remove(id)
                }
            }
        }
    }

    val effectiveRoomMessages = remember(publicMessages, localLikedOverrides.toMap(), currentUserId) {
        publicMessages.map { msg ->
            val override = localLikedOverrides[msg.id]
            if (override == null || currentUserId.isBlank()) msg
            else {
                val nextLikes = if (override) (msg.likedBy + currentUserId).distinct()
                else msg.likedBy.filterNot { it == currentUserId }
                msg.copy(likedBy = nextLikes)
            }
        }
    }
    val effectiveVisibleMessages = remember(effectiveRoomMessages, messageSearchQuery) {
        if (messageSearchQuery.isBlank()) effectiveRoomMessages
        else effectiveRoomMessages.filter {
            it.text.contains(messageSearchQuery, ignoreCase = true) ||
                it.senderName.contains(messageSearchQuery, ignoreCase = true)
        }
    }
    val repliesCountByMessageId = remember(effectiveRoomMessages) {
        effectiveRoomMessages
            .filter { it.replyToMessageId.isNotBlank() }
            .groupingBy { it.replyToMessageId }
            .eachCount()
    }
    val publicInteractionSummary = remember(effectiveRoomMessages) {
        VyoraChatInteractionHelper.buildPublicInteractionSummary(effectiveRoomMessages)
    }
    val mentionCandidates = remember(
        activePresences,
        effectiveRoomMessages,
        chatProfilesMap,
        activeUsersMap,
        currentUserId,
        isAdmin,
        isArabic
    ) {
        VyoraChatInteractionHelper.buildPublicMentionCandidates(
            presences = activePresences,
            publicMessages = effectiveRoomMessages,
            chatProfilesMap = chatProfilesMap,
            activeUsersMap = activeUsersMap,
            currentUserId = currentUserId,
            isCurrentUserDeveloper = isAdmin,
            isArabic = isArabic
        )
    }
    val activeMentionMatch = remember(messageText) {
        VyoraChatInteractionHelper.findActiveMentionQuery(messageText)
    }
    val filteredMentionCandidates = remember(mentionCandidates, activeMentionMatch) {
        val match = activeMentionMatch ?: return@remember emptyList()
        VyoraChatInteractionHelper.filterMentionCandidates(mentionCandidates, match.query)
    }

    val togglePublicLike: (String) -> Unit = { msgId ->
        if (msgId.isNotBlank() && currentUserId.isNotBlank()) {
            val target = effectiveRoomMessages.firstOrNull { it.id == msgId }
            if (target != null) {
                localLikedOverrides[msgId] = currentUserId !in target.likedBy
            }
            viewModel.togglePublicRoomMessageLike(effectiveRoomId, msgId)
        }
    }

    val jumpToRoomMessage: (String) -> Unit = { targetId ->
        val idx = effectiveVisibleMessages.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            scope.launch {
                roomListState.animateScrollToItem(idx)
                highlightedMessageId = targetId
                delay(1800L)
                if (highlightedMessageId == targetId) highlightedMessageId = null
            }
        }
    }

    LaunchedEffect(visibleRoomMessages.size, currentTab, messageSearchQuery) {
        if (currentTab == VyoraChatSectionTab.ROOMS &&
            messageSearchQuery.isBlank() &&
            visibleRoomMessages.isNotEmpty()
        ) {
            roomListState.animateScrollToItem(visibleRoomMessages.lastIndex)
        }
    }

    BackHandler {
        if (isSearchVisible) {
            isSearchVisible = false
            messageSearchQuery = ""
        } else if (currentTab != VyoraChatSectionTab.ROOMS) {
            currentTab = VyoraChatSectionTab.ROOMS
        } else {
            onBack()
        }
    }

    val openIsolatedPrivatePopup: (String, String, String) -> Unit = { peerId, rawPeerName, rawPeerAvatar ->
        if (peerId.isNotBlank() && peerId != currentUserId) {
            if (!myRankPerm.canSendPrivateChat) {
                viewModel.showToast(context.getString(R.string.vyora_chat_rank_label, myRank))
            } else {
                val (resolvedName, resolvedAvatar, _) = resolveMemberInfo(peerId, rawPeerName, rawPeerAvatar)
                scope.launch {
                    val chatId = viewModel.openVyoraPrivateChat(
                        peerId = peerId,
                        peerName = resolvedName,
                        peerAvatarUrl = resolvedAvatar,
                        selfName = effectiveChatDisplayName,
                        selfAvatarUrl = effectiveChatAvatar
                    )
                    if (chatId != null) {
                        activePrivatePopup = Triple(chatId, peerId, resolvedName to resolvedAvatar)
                    }
                }
            }
        }
    }

    LaunchedEffect(initialPrivatePeerId, currentUserId) {
        if (initialPrivatePeerId.isNotBlank() && currentUserId.isNotBlank() && initialPrivatePeerId != currentUserId) {
            openIsolatedPrivatePopup(initialPrivatePeerId, "", "")
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            when (currentTab) {
                VyoraChatSectionTab.ROOMS -> {
                    Surface(
                        color = Color.Transparent,
                        shadowElevation = 3.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(listOf(RoseHeaderStart, RoseHeaderEnd))
                                )
                                .statusBarsPadding()
                        ) {
                            // Subtle floral corner accents matching reference style
                            Text(
                                text = "🌸🌹",
                                fontSize = 24.sp,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 8.dp, top = 2.dp)
                                    .alpha(0.32f)
                            )
                            Text(
                                text = "🌺🌸",
                                fontSize = 22.sp,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 10.dp, bottom = 2.dp)
                                    .alpha(0.28f)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(60.dp)
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.testTag("vyora_chat_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = vString(R.string.back),
                                        tint = RoseInk
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "🌸 $activeRoomName",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = RoseInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (roomOnlineCount > 0) {
                                            GreenOnlineLamp(size = 7.dp)
                                        }
                                        Text(
                                            text = vString(R.string.vyora_chat_online_count, roomOnlineCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = RoseMuted
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        interactionsInitialTab = VyoraInteractionTab.REPLIES
                                        showInteractionsSheet = true
                                    },
                                    modifier = Modifier.testTag("vyora_public_interactions_btn")
                                ) {
                                    Box(contentAlignment = Alignment.TopEnd) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = vString(R.string.vyora_chat_interactions_btn_cd),
                                            tint = RoseInk
                                        )
                                        if (publicInteractionSummary.totalCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(RoseAccentDark)
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = if (publicInteractionSummary.totalCount > 99) "99+" else publicInteractionSummary.totalCount.toString(),
                                                    color = Color.White,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        isSearchVisible = !isSearchVisible
                                        if (!isSearchVisible) messageSearchQuery = ""
                                    },
                                    modifier = Modifier.testTag("vyora_chat_search_button")
                                ) {
                                    Icon(
                                        imageVector = if (isSearchVisible) Icons.Filled.Close else Icons.Filled.Search,
                                        contentDescription = vString(R.string.vyora_chat_search_messages),
                                        tint = RoseInk
                                    )
                                }

                                IconButton(
                                    onClick = { shareRoomLink(effectiveRoomId, activeRoomName) },
                                    modifier = Modifier.testTag("vyora_chat_share_room_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = vString(R.string.chat_room_share_cd),
                                        tint = RoseInk
                                    )
                                }

                                Box {
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier.testTag("vyora_chat_more_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MoreVert,
                                            contentDescription = vString(R.string.vyora_chat_switch_room),
                                            tint = RoseInk
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(vString(R.string.chat_room_share_btn)) },
                                            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                shareRoomLink(effectiveRoomId, activeRoomName)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(vString(R.string.chat_room_copy_link_btn)) },
                                            leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                copyRoomLink(effectiveRoomId, activeRoomName)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(vString(R.string.vyora_chat_my_profile_btn)) },
                                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                profilePreviewTarget = Triple(currentUserId, effectiveChatDisplayName, effectiveChatAvatar) to null
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(vString(R.string.vyora_chat_edit_profile)) },
                                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showEditProfileSheet = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(vString(R.string.vyora_chat_switch_room)) },
                                            leadingIcon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showSwitchRoomSheet = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                VyoraChatSectionTab.FRIENDS, VyoraChatSectionTab.AVAILABLE_USERS -> {
                    val isFriendsTab = currentTab == VyoraChatSectionTab.FRIENDS
                    val count = if (isFriendsTab) friendsInChat.size else availableInChat.size
                    Surface(
                        color = RoseHeaderStart,
                        shadowElevation = 3.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .height(60.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = vString(R.string.back),
                                    tint = RoseInk
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (isFriendsTab) vString(R.string.vyora_chat_tab_friends) else vString(R.string.vyora_chat_tab_available),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RoseInk
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (count > 0) {
                                        GreenOnlineLamp(size = 7.dp)
                                    }
                                    Text(
                                        text = vString(R.string.vyora_chat_online_count, count),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RoseMuted
                                    )
                                }
                            }
                            IconButton(onClick = { showEditProfileSheet = true }) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = vString(R.string.vyora_chat_edit_profile),
                                    tint = RoseInk
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            // Outer navy surface touches the very bottom edge (navigationBarsPadding is inside) to eliminate any black bar gap
            Surface(
                color = ChatNavyBar,
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(64.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    VyoraBottomNavItem(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        label = vString(R.string.vyora_chat_messages_nav),
                        selected = showPrivateInboxSheet,
                        badgeCount = vyoraChatUnreadCount,
                        onClick = { showPrivateInboxSheet = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vyora_chat_nav_private_messages")
                    )

                    VyoraBottomNavItem(
                        icon = Icons.Filled.Forum,
                        label = vString(R.string.vyora_chat_tab_rooms),
                        selected = currentTab == VyoraChatSectionTab.ROOMS,
                        badgeCount = 0,
                        onClick = { currentTab = VyoraChatSectionTab.ROOMS },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vyora_chat_nav_rooms")
                    )

                    VyoraBottomNavItem(
                        icon = Icons.Filled.Groups,
                        label = vString(R.string.vyora_chat_rooms_btn),
                        selected = false,
                        badgeCount = 0,
                        onClick = { showSwitchRoomSheet = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vyora_chat_switch_room_center_btn")
                    )

                    VyoraBottomNavItem(
                        icon = Icons.Filled.PeopleAlt,
                        label = vString(R.string.vyora_chat_tab_friends),
                        selected = currentTab == VyoraChatSectionTab.FRIENDS,
                        badgeCount = friendsInChat.size,
                        onClick = { currentTab = VyoraChatSectionTab.FRIENDS },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vyora_chat_nav_friends")
                    )

                    VyoraBottomNavItem(
                        icon = Icons.Filled.Groups,
                        label = vString(R.string.vyora_chat_tab_available),
                        selected = currentTab == VyoraChatSectionTab.AVAILABLE_USERS,
                        badgeCount = availableInChat.size,
                        onClick = { currentTab = VyoraChatSectionTab.AVAILABLE_USERS },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vyora_chat_nav_available")
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            when (currentTab) {
                VyoraChatSectionTab.ROOMS -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Pink Rose Wallpaper Background
                        Image(
                            painter = painterResource(id = R.drawable.img_rose_chat_bg_1797000022996),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFFFFEBF2).copy(alpha = 0.25f))
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .imePadding()
                        ) {
                            AnimatedVisibility(visible = isSearchVisible) {
                                Surface(
                                    color = RoseCardBg.copy(alpha = 0.96f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, RoseCardBorder)
                                ) {
                                    OutlinedTextField(
                                        value = messageSearchQuery,
                                        onValueChange = { messageSearchQuery = it },
                                        placeholder = { Text(vString(R.string.vyora_chat_search_messages)) },
                                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = RoseAccentDark) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            // Pinned Rose Welcome Notice
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFFFBFC).copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, RoseCardBorder),
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = vString(R.string.vyora_chat_rose_welcome, activeRoomName),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = RoseInk,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }

                            // Public Room Messages List (Text-Only + Sender Header + Swipe-to-Reply + Likes + Mentions)
                            if (effectiveVisibleMessages.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = RoseCardBg.copy(alpha = 0.92f),
                                        border = BorderStroke(1.dp, RoseCardBorder)
                                    ) {
                                        Text(
                                            text = vString(R.string.vyora_chat_no_messages_in_room),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = RoseInk,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(18.dp)
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = roomListState,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(effectiveVisibleMessages, key = { it.id }) { msg ->
                                        SwipeToReplyContainer(
                                            enabled = msg.id.isNotBlank(),
                                            onSwipeReply = {
                                                activeReplyDraft = VyoraChatInteractionHelper.toReplyDraft(msg, isArabic)
                                            },
                                            accentColor = RoseAccentDark,
                                            modifier = Modifier.testTag("vyora_public_swipe_${msg.id}")
                                        ) {
                                            PublicRoseMessageCard(
                                                message = msg,
                                                isMine = msg.senderId == currentUserId,
                                                isVerified = msg.senderId in verifiedUserIds,
                                                isLikedByMe = currentUserId in msg.likedBy,
                                                repliesCount = repliesCountByMessageId[msg.id] ?: 0,
                                                isHighlighted = highlightedMessageId == msg.id,
                                                allowedEditWindowMinutes = adminSettings.chatMessageEditWindowMin.coerceIn(5L, 30L),
                                                onMemberTap = {
                                                    if (msg.senderId.isNotBlank() && msg.senderId != currentUserId) {
                                                        memberChoiceTarget = Triple(
                                                            msg.senderId,
                                                            msg.senderName,
                                                            msg.senderAvatarUrl
                                                        )
                                                    } else if (msg.senderId == currentUserId) {
                                                        profilePreviewTarget = Triple(currentUserId, effectiveChatDisplayName, effectiveChatAvatar) to null
                                                    }
                                                },
                                                onReplyTap = {
                                                    activeReplyDraft = VyoraChatInteractionHelper.toReplyDraft(msg, isArabic)
                                                },
                                                onLikeTap = { togglePublicLike(msg.id) },
                                                onLikesCountTap = {
                                                    interactionsInitialTab = VyoraInteractionTab.LIKES
                                                    showInteractionsSheet = true
                                                },
                                                onRepliesCountTap = {
                                                    interactionsInitialTab = VyoraInteractionTab.REPLIES
                                                    showInteractionsSheet = true
                                                },
                                                onReplyQuoteTap = {
                                                    if (msg.replyToMessageId.isNotBlank()) {
                                                        jumpToRoomMessage(msg.replyToMessageId)
                                                    }
                                                },
                                                onEditMessage = { newText ->
                                                    viewModel.editPublicRoomMessage(
                                                        roomId = effectiveRoomId,
                                                        messageId = msg.id,
                                                        newText = newText,
                                                        allowedWindowMinutes = adminSettings.chatMessageEditWindowMin
                                                    )
                                                },
                                                onCopiedToast = {
                                                    viewModel.showToast(context.getString(R.string.vyora_chat_text_copied_toast))
                                                },
                                                onReportMessage = {
                                                    if (msg.senderId.isNotBlank() && msg.senderId != currentUserId) {
                                                        reportTarget = Triple(msg.senderId, msg.senderName.ifBlank { "عضو فيورا" }, "")
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = showEmojiStrip) {
                                Surface(
                                    color = Color(0xFFFFE5EF),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        listOf("🌹", "🌸", "🌺", "💖", "✨", "👋", "😊", "🎉").forEach { emoji ->
                                            Text(
                                                text = emoji,
                                                fontSize = 22.sp,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable { messageText += emoji }
                                                    .padding(6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // @ Mention Autocomplete Panel (Includes Developer/المبرمج & Room Members)
                            VyoraMentionPickerPanel(
                                visible = activeMentionMatch != null && filteredMentionCandidates.isNotEmpty(),
                                candidates = filteredMentionCandidates,
                                accentColor = RoseAccentDark,
                                cardBg = RoseCardBg,
                                borderColor = RoseCardBorder,
                                inkColor = RoseInk,
                                mutedColor = RoseMuted,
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

                            // Active Reply Banner (WhatsApp-style quoted message preview)
                            activeReplyDraft?.let { draft ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    VyoraActiveReplyBanner(
                                        draft = draft,
                                        accentColor = RoseAccentDark,
                                        backgroundColor = Color(0xFFFFF4F8),
                                        inkColor = RoseInk,
                                        mutedColor = RoseMuted,
                                        onCancel = { activeReplyDraft = null },
                                        cancelTag = "vyora_public_reply_cancel"
                                    )
                                }
                            }

                            // Strictly Text-Only Pink Rose Input Bar (NO image/video/audio uploads in public rooms)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(listOf(RoseInputBarStart, RoseInputBarEnd))
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = Color.White,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .clickable { messageText += "🌹 " },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = "🌹", fontSize = 18.sp)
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
                                                .size(38.dp)
                                                .testTag("vyora_public_mention_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AlternateEmail,
                                                contentDescription = vString(R.string.vyora_chat_mention_btn_cd),
                                                tint = RoseAccentDark,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 4.dp, vertical = 8.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (messageText.isEmpty()) {
                                                Text(
                                                    text = vString(R.string.type_message),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = Color(0xFF9E7B89)
                                                )
                                            }
                                            BasicTextField(
                                                value = messageText,
                                                onValueChange = { messageText = it },
                                                textStyle = TextStyle(
                                                    color = RoseInk,
                                                    fontSize = 15.sp
                                                ),
                                                singleLine = false,
                                                maxLines = 4,
                                                cursorBrush = SolidColor(RoseAccentDark),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("vyora_public_message_input")
                                            )
                                        }

                                        IconButton(
                                            onClick = { showEmojiStrip = !showEmojiStrip },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Mood,
                                                contentDescription = "Emojis",
                                                tint = RoseInputBarEnd
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(4.dp))

                                        IconButton(
                                            onClick = {
                                                val clean = viewModel.filterProfanity(messageText.trim())
                                                if (clean.isNotBlank()) {
                                                    val resolvedMentions = VyoraChatInteractionHelper.resolveSentMentions(
                                                        text = clean,
                                                        pendingMentions = pendingMentions,
                                                        candidates = mentionCandidates
                                                    )
                                                    val reply = activeReplyDraft
                                                    viewModel.sendPublicRoomMessage(
                                                        roomId = effectiveRoomId,
                                                        senderName = effectiveChatDisplayName,
                                                        senderAvatarUrl = effectiveChatAvatar,
                                                        text = clean,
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
                                                    showEmojiStrip = false
                                                }
                                            },
                                            enabled = messageText.isNotBlank(),
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(if (messageText.isNotBlank()) RoseAccentDark else Color(0xFFE0B4C5))
                                                .testTag("vyora_public_send_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = vString(R.string.send),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                VyoraChatSectionTab.FRIENDS -> {
                    InChatMembersTabContent(
                        presences = friendsInChat,
                        customRooms = customRooms,
                        verifiedUserIds = verifiedUserIds,
                        searchPlaceholder = "بحث في الأصدقاء المتواجدين…",
                        emptyMessage = vString(R.string.vyora_chat_no_friends_in_chat),
                        onMemberClick = { member ->
                            val uid = member.resolvedUserId()
                            memberChoiceTarget = Triple(uid, member.displayName, member.avatarUrl)
                        },
                        onOpenPrivateChat = { member ->
                            val uid = member.resolvedUserId()
                            openIsolatedPrivatePopup(uid, member.displayName, member.avatarUrl)
                        },
                        onReportMember = { member ->
                            val uid = member.resolvedUserId()
                            reportTarget = Triple(uid, member.displayName.ifBlank { member.username }.ifBlank { "عضو" }, "")
                        }
                    )
                }

                VyoraChatSectionTab.AVAILABLE_USERS -> {
                    InChatMembersTabContent(
                        presences = availableInChat,
                        customRooms = customRooms,
                        verifiedUserIds = verifiedUserIds,
                        searchPlaceholder = "بحث في المتاحين داخل الدردشة…",
                        emptyMessage = vString(R.string.vyora_chat_no_available_in_chat),
                        onMemberClick = { member ->
                            val uid = member.resolvedUserId()
                            memberChoiceTarget = Triple(uid, member.displayName, member.avatarUrl)
                        },
                        onOpenPrivateChat = { member ->
                            val uid = member.resolvedUserId()
                            openIsolatedPrivatePopup(uid, member.displayName, member.avatarUrl)
                        },
                        onReportMember = { member ->
                            val uid = member.resolvedUserId()
                            reportTarget = Triple(uid, member.displayName.ifBlank { member.username }.ifBlank { "عضو" }, "")
                        }
                    )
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
                        fontWeight = FontWeight.Bold,
                        color = RoseInk
                    )
                    if (activePresences.isNotEmpty()) {
                        GreenOnlineLamp(
                            showLabel = true,
                            label = vString(R.string.vyora_chat_online_count, activePresences.size)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    modifier = Modifier.height(290.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(customRooms, key = { it.id }) { room ->
                        val isSelected = effectiveRoomId == room.id
                        val count = activePresences.count {
                            it.currentRoomId == room.id || (room.id == "room_global" && it.currentRoomId.isBlank())
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) RoseHeaderStart else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (isSelected) BorderStroke(1.dp, RoseAccentDark.copy(alpha = 0.5f)) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeRoomId = room.id
                                    val updatedProfile = chatProfile.copy(selectedRoomId = room.id)
                                    chatProfile = updatedProfile
                                    VyoraChatPrefs.saveProfile(context, updatedProfile)
                                    currentTab = VyoraChatSectionTab.ROOMS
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
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "🌸 ${room.name}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) RoseInk else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (room.type == "country") "غرفة دولة 🌍" else "غرفة عامة 🌹",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) RoseMuted else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (count > 0) {
                                    GreenOnlineLamp(
                                        size = 8.dp,
                                        showLabel = true,
                                        label = count.toString()
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                IconButton(
                                    onClick = { shareRoomLink(room.id, room.name) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = vString(R.string.chat_room_share_btn),
                                        tint = RoseMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(Icons.Filled.Done, contentDescription = "Selected", tint = RoseAccentDark)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditProfileSheet) {
        VyoraChatRegistrationDialog(
            viewModel = viewModel,
            existingProfile = chatProfile,
            onDismiss = { showEditProfileSheet = false },
            onRegistered = { updated ->
                chatProfile = updated
                activeRoomId = updated.selectedRoomId
                showEditProfileSheet = false
            }
        )
    }

    if (showPrivateInboxSheet) {
        VyoraPrivateInboxSheet(
            chats = vyoraPrivateChats,
            currentUserId = currentUserId,
            blockedIds = blockedIds,
            chatProfilesMap = chatProfilesMap,
            activeUsersMap = activeUsersMap,
            rankConfigs = rankConfigs,
            isArabic = isArabic,
            onSelectSenderForActions = { chat, peerId, peerName, peerAvatar ->
                showPrivateInboxSheet = false
                profilePreviewTarget = Triple(peerId, peerName, peerAvatar) to chat
            },
            onReportChat = { chat, peerId, peerName ->
                reportTarget = Triple(peerId, peerName, chat.id)
            },
            onDismiss = { showPrivateInboxSheet = false }
        )
    }

    memberChoiceTarget?.let { (uid, rawName, rawAvatar) ->
        val (resolvedName, resolvedAvatar, resolvedRank) = resolveMemberInfo(uid, rawName, rawAvatar)
        VyoraMemberChoiceDialog(
            memberName = resolvedName,
            memberAvatarUrl = resolvedAvatar,
            memberRank = resolvedRank,
            rankConfigs = rankConfigs,
            isArabic = isArabic,
            onViewProfile = {
                memberChoiceTarget = null
                val existingChat = vyoraPrivateChats.firstOrNull { it.peerIdFor(currentUserId) == uid }
                profilePreviewTarget = Triple(uid, resolvedName, resolvedAvatar) to existingChat
            },
            onSendMessage = {
                memberChoiceTarget = null
                openIsolatedPrivatePopup(uid, resolvedName, resolvedAvatar)
            },
            onReportMember = {
                memberChoiceTarget = null
                reportTarget = Triple(uid, resolvedName, "")
            },
            onDismiss = { memberChoiceTarget = null }
        )
    }

    profilePreviewTarget?.let { (memberTriple, existingChat) ->
        val (uid, rawName, rawAvatar) = memberTriple
        val isSelfProfile = uid == currentUserId
        val (resolvedName, resolvedAvatar, resolvedRank) = resolveMemberInfo(uid, rawName, rawAvatar)
        val cp = chatProfilesMap[uid]
        val up = activeUsersMap[uid]
        val finalName = if (isSelfProfile) effectiveChatDisplayName else resolvedName
        val finalAvatar = if (isSelfProfile) effectiveChatAvatar.ifBlank { resolvedAvatar } else resolvedAvatar
        val pseudonym = if (isSelfProfile) chatProfile.pseudonym else cp?.pseudonym.orEmpty().ifBlank { up?.username.orEmpty() }
        val age = if (isSelfProfile) (cp?.age?.takeIf { it > 0 } ?: chatProfile.age) else (cp?.age ?: 0)
        val country = if (isSelfProfile) cp?.country.orEmpty().ifBlank { chatProfile.country } else cp?.country.orEmpty()
        val birthdate = if (isSelfProfile) cp?.birthdate.orEmpty().ifBlank { chatProfile.birthdate } else cp?.birthdate.orEmpty()
        val isBlocked = uid in blockedIds
        VyoraChatUserProfileDialog(
            memberName = finalName,
            memberPseudonym = pseudonym,
            memberAvatarUrl = finalAvatar,
            memberAge = age,
            memberCountry = country,
            memberBirthdate = birthdate,
            memberRank = resolvedRank,
            rankConfigs = rankConfigs,
            isArabic = isArabic,
            isBlocked = isBlocked,
            canChat = !isSelfProfile,
            isSelf = isSelfProfile,
            onEditOwnProfile = if (isSelfProfile) {
                {
                    profilePreviewTarget = null
                    showEditProfileSheet = true
                }
            } else null,
            onToggleBlock = { viewModel.toggleBlockUser(uid) },
            onReportMember = {
                profilePreviewTarget = null
                reportTarget = Triple(uid, finalName, existingChat?.id.orEmpty())
            },
            onChatReply = {
                profilePreviewTarget = null
                openIsolatedPrivatePopup(uid, finalName, finalAvatar)
            },
            onClearChat = if (existingChat != null) {
                {
                    viewModel.clearVyoraPrivateChat(existingChat.id)
                    profilePreviewTarget = null
                }
            } else null,
            onDismiss = { profilePreviewTarget = null }
        )
    }

    reportTarget?.let { (uid, uname, chatId) ->
        VyoraReportUserDialog(
            reportedUsername = uname,
            onSubmit = { reason, details ->
                viewModel.submitVyoraChatReport(
                    reportedUserId = uid,
                    reportedUsername = uname,
                    reason = reason,
                    details = details,
                    chatId = chatId
                )
                reportTarget = null
            },
            onDismiss = { reportTarget = null }
        )
    }

    activePrivatePopup?.let { (chatId, peerId, peerPair) ->
        val (resolvedName, resolvedAvatar, resolvedRank) = resolveMemberInfo(peerId, peerPair.first, peerPair.second)
        VyoraRedRosePrivateChatDialog(
            viewModel = viewModel,
            chatId = chatId,
            peerId = peerId,
            peerName = resolvedName,
            peerAvatarUrl = resolvedAvatar,
            peerRank = resolvedRank,
            selfDisplayName = effectiveChatDisplayName,
            selfAvatarUrl = effectiveChatAvatar,
            onOpenPeerProfile = {
                val existingChat = vyoraPrivateChats.firstOrNull { it.id == chatId }
                profilePreviewTarget = Triple(peerId, resolvedName, resolvedAvatar) to existingChat
            },
            onOpenReport = {
                reportTarget = Triple(peerId, resolvedName, chatId)
            },
            onDismiss = { activePrivatePopup = null }
        )
    }

    if (showInteractionsSheet) {
        VyoraChatInteractionsSheet(
            summary = publicInteractionSummary,
            initialTab = interactionsInitialTab,
            currentUserId = currentUserId,
            chatProfilesMap = chatProfilesMap,
            activeUsersMap = activeUsersMap,
            isPrivateTheme = false,
            onJumpToMessage = jumpToRoomMessage,
            onToggleLike = togglePublicLike,
            onReplyToItem = { item ->
                activeReplyDraft = VyoraReplyDraft(
                    messageId = item.messageId,
                    senderId = item.senderId,
                    senderName = item.senderName.ifBlank { "عضو فيورا" },
                    previewText = VyoraChatInteractionHelper.previewTextForMessage(item.messageType, item.text, isArabic),
                    messageType = item.messageType
                )
            },
            onDismiss = { showInteractionsSheet = false }
        )
    }
}

@Composable
private fun VyoraBottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) Color(0xFF64B5F6) else Color.White.copy(alpha = 0.78f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(RoseAccentDark)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PublicRoseMessageCard(
    message: VyoraPublicRoomMessage,
    isMine: Boolean,
    isVerified: Boolean,
    isLikedByMe: Boolean,
    repliesCount: Int,
    isHighlighted: Boolean,
    allowedEditWindowMinutes: Long,
    onMemberTap: () -> Unit,
    onReplyTap: () -> Unit,
    onLikeTap: () -> Unit,
    onLikesCountTap: () -> Unit,
    onRepliesCountTap: () -> Unit,
    onReplyQuoteTap: () -> Unit,
    onEditMessage: (String) -> Unit,
    onCopiedToast: () -> Unit,
    onReportMessage: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var showMessageMenu by remember { mutableStateOf(false) }
    var menuOpenedAtMs by remember { mutableLongStateOf(0L) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editDraft by remember(message.id, message.text) { mutableStateOf(message.text) }

    val timeLabel = remember(message.createdAt, message.createdAtMs) {
        val date: Date? = message.createdAt?.toDate() ?: message.createdAtMs.takeIf { it > 0L }?.let { Date(it) }
        if (date != null) {
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
        } else {
            ""
        }
    }
    val senderTitle = message.senderName.ifBlank { "عضو فيورا" }
    val canStartPrivateChat = !isMine && message.senderId.isNotBlank()
    val safeWindowMinutes = allowedEditWindowMinutes.coerceIn(5L, 30L)
    val createdMs = message.createdAtMs.takeIf { it > 0L } ?: (message.createdAt?.toDate()?.time ?: 0L)
    val effectiveNowMs = if (menuOpenedAtMs > 0L) menuOpenedAtMs else System.currentTimeMillis()
    val isWithinEditWindow = createdMs <= 0L || (effectiveNowMs - createdMs) <= safeWindowMinutes * 60_000L
    val openContextMenu = {
        menuOpenedAtMs = System.currentTimeMillis()
        showMessageMenu = true
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = when {
            isHighlighted -> Color(0xFFFFD8E6)
            isMine -> RoseCardMineBg.copy(alpha = 0.96f)
            else -> RoseCardBg.copy(alpha = 0.96f)
        },
        border = BorderStroke(
            width = if (isHighlighted) 2.dp else 1.dp,
            color = when {
                isHighlighted -> RoseAccentDark
                isMine -> RoseCardMineBorder.copy(alpha = 0.55f)
                else -> RoseCardBorder
            }
        ),
        shadowElevation = if (isHighlighted) 4.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {},
                onLongClick = openContextMenu
            )
            .testTag("vyora_public_msg_card_${message.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // Sender Avatar + Name Header shown at the top of EVERY message
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = message.senderId.isNotBlank(), onClick = onMemberTap)
                        .padding(vertical = 2.dp)
                ) {
                    VyoraAvatar(
                        avatarUrl = message.senderAvatarUrl,
                        name = senderTitle,
                        size = 40.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = senderTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (canStartPrivateChat) RoseInk else RoseAccentDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isVerified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        VerifiedBlueBadge(size = 15.dp)
                    }
                    if (isMine) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RoseAccentDark.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "أنت",
                                color = RoseAccentDark,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (timeLabel.isNotBlank() || message.isEdited) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = buildString {
                            if (message.isEdited) {
                                append(vString(R.string.vyora_chat_edited_badge))
                                if (timeLabel.isNotBlank()) append(" • ")
                            }
                            append(timeLabel)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = RoseMuted
                    )
                }
                if (canStartPrivateChat) {
                    IconButton(
                        onClick = onReportMessage,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("vyora_public_msg_report_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Flag,
                            contentDescription = vString(R.string.vyora_chat_report_flag_cd),
                            tint = RoseAccentDark.copy(alpha = 0.72f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (message.replyToMessageId.isNotBlank() || message.replyToText.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                VyoraReplyQuoteBox(
                    senderName = message.replyToSenderName,
                    previewText = message.replyToText,
                    accentColor = RoseAccentDark,
                    backgroundColor = Color(0xFFFFF1F6),
                    titleColor = RoseAccentDark,
                    bodyColor = RoseMuted,
                    onClick = onReplyQuoteTap,
                    modifier = Modifier.padding(start = 50.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val styledBody = remember(message.text, message.mentionedNames) {
                VyoraChatInteractionHelper.buildMentionAnnotatedString(
                    text = message.text,
                    mentionedNames = message.mentionedNames,
                    mentionColor = RoseAccentDark,
                    developerColor = Color(0xFFB26A00)
                )
            }

            Box(
                modifier = Modifier
                    .padding(start = 50.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .combinedClickable(
                        onClick = openContextMenu,
                        onLongClick = openContextMenu
                    )
                    .padding(vertical = 2.dp, horizontal = 2.dp)
                    .testTag("vyora_public_msg_text_${message.id}")
            ) {
                Text(
                    text = styledBody,
                    style = MaterialTheme.typography.bodyLarge,
                    color = RoseInk
                )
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
                            modifier = Modifier.testTag("vyora_public_msg_edit_menu_${message.id}")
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
                    if (message.text.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text(vString(R.string.vyora_chat_copy_text_action)) },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                            onClick = {
                                showMessageMenu = false
                                clipboardManager.setText(AnnotatedString(message.text))
                                onCopiedToast()
                            }
                        )
                    }
                    if (canStartPrivateChat) {
                        DropdownMenuItem(
                            text = { Text(vString(R.string.vyora_chat_report_flag_cd)) },
                            leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                            onClick = {
                                showMessageMenu = false
                                onReportMessage()
                            }
                        )
                    }
                }
            }

            // Interactive Actions Row: Like/Unlike, Reply, Replies & Likes List Badges
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 42.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isLikedByMe) RoseAccentDark.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable(enabled = message.id.isNotBlank(), onClick = onLikeTap)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("vyora_public_msg_like_${message.id}")
                ) {
                    Icon(
                        imageVector = if (isLikedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isLikedByMe) {
                            vString(R.string.vyora_chat_unlike_cd)
                        } else {
                            vString(R.string.vyora_chat_like_cd)
                        },
                        tint = if (isLikedByMe) RoseAccentDark else RoseMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    if (message.likedBy.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = message.likedBy.size.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isLikedByMe) RoseAccentDark else RoseMuted
                        )
                    }
                }

                if (message.likedBy.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RoseHeaderStart.copy(alpha = 0.7f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onLikesCountTap)
                    ) {
                        Text(
                            text = vString(R.string.vyora_chat_likes_count, message.likedBy.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = RoseAccentDark,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = message.id.isNotBlank(), onClick = onReplyTap)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("vyora_public_msg_reply_${message.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = vString(R.string.vyora_chat_reply_action),
                        tint = RoseMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = vString(R.string.vyora_chat_reply_action),
                        style = MaterialTheme.typography.labelSmall,
                        color = RoseMuted,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (repliesCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFEAF2),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onRepliesCountTap)
                    ) {
                        Text(
                            text = vString(R.string.vyora_chat_replies_count, repliesCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = RoseAccentDark,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = RoseCardBg,
            title = {
                Text(
                    text = vString(R.string.vyora_chat_edit_message_title),
                    fontWeight = FontWeight.Bold,
                    color = RoseInk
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
                        .testTag("vyora_public_edit_dialog_input")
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
                    colors = ButtonDefaults.buttonColors(containerColor = RoseAccentDark, contentColor = Color.White),
                    modifier = Modifier.testTag("vyora_public_edit_dialog_save")
                ) {
                    Text(vString(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(vString(R.string.cancel_action), color = RoseMuted)
                }
            }
        )
    }
}

@Composable
private fun InChatMembersTabContent(
    presences: List<VyoraChatPresence>,
    customRooms: List<VyoraAppViewModel.VyoraCustomRoom>,
    verifiedUserIds: Set<String>,
    searchPlaceholder: String,
    emptyMessage: String,
    onMemberClick: (VyoraChatPresence) -> Unit,
    onOpenPrivateChat: (VyoraChatPresence) -> Unit,
    onReportMember: (VyoraChatPresence) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(presences, query) {
        if (query.isBlank()) presences
        else presences.filter {
            it.displayName.contains(query, ignoreCase = true) ||
                it.username.contains(query, ignoreCase = true)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_rose_chat_bg_1797000022996),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFFF2F7).copy(alpha = 0.65f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(searchPlaceholder) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = RoseAccentDark) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RoseCardBg, RoundedCornerShape(16.dp))
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = RoseCardBg,
                        border = BorderStroke(1.dp, RoseCardBorder)
                    ) {
                        Text(
                            text = emptyMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = RoseInk,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.resolvedUserId() }) { member ->
                        val uid = member.resolvedUserId()
                        val roomLabel = remember(member.currentRoomId, customRooms) {
                            customRooms.firstOrNull { it.id == member.currentRoomId }?.name
                                ?: customRooms.firstOrNull()?.name
                                ?: "الغرفة العامة"
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = RoseCardBg,
                            border = BorderStroke(1.dp, RoseCardBorder),
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onMemberClick(member) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box {
                                    VyoraAvatar(
                                        avatarUrl = member.avatarUrl,
                                        name = member.displayName.ifBlank { "عضو" },
                                        size = 48.dp
                                    )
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
                                        Text(
                                            text = member.displayName.ifBlank { "عضو فيورا" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = RoseInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (member.isVerified || uid in verifiedUserIds) {
                                            VerifiedBlueBadge(size = 15.dp)
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        GreenOnlineLamp(
                                            size = 8.dp,
                                            showLabel = true,
                                            label = vString(R.string.vyora_chat_online_lamp)
                                        )
                                        Text(
                                            text = "• 🌸 $roomLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RoseMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { onReportMember(member) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Flag,
                                        contentDescription = vString(R.string.vyora_chat_report_flag_cd),
                                        tint = RoseAccentDark.copy(alpha = 0.78f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Button(
                                    onClick = { onOpenPrivateChat(member) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RedRosePrimary,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = vString(R.string.vyora_chat_private_chat),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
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
