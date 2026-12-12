package com.example.ui.profile

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.FollowEdge
import com.example.data.model.FriendRequest
import com.example.data.model.FriendshipStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserStory
import com.example.data.model.VideoPost
import com.example.data.model.VyoraRankDefaults
import com.example.data.model.resolveFriendshipStatus
import com.example.earn.EarnLogic
import com.example.media.BackgroundNotificationScheduler
import com.example.media.LocalNotificationHelper
import com.example.media.VyoraPlayerPool
import com.example.media.formatCompactCount
import java.text.NumberFormat
import com.example.ui.UiState
import com.example.ui.VyoraAppViewModel
import com.example.ui.auth.signOutVyora
import com.example.ui.components.ReportDialog
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.discover.DiscoverVideoTile
import com.example.ui.feed.CommentsBottomSheet
import com.example.ui.feed.ProfilePhotoPreviewDialog
import com.example.ui.feed.ShareAndDownloadBottomSheet
import com.example.ui.feed.StoryViewerDialog
import com.example.ui.feed.UserAvatarChoiceSheet
import com.example.ui.feed.VideoFeedItem
import com.example.ui.feed.storiesForUser
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import com.example.ui.wallet.NotificationSoundSettingsDialog
import com.example.util.VideoShareLinkBuilder
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    targetUserId: String,
    viewModel: VyoraAppViewModel,
    currentLanguage: String,
    currentThemeMode: String,
    onChangeLanguage: (String) -> Unit,
    onChangeTheme: (String) -> Unit,
    onOpenWallet: () -> Unit,
    onOpenWalletVerify: () -> Unit = onOpenWallet,
    onOpenAdmin: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenChat: (String, String) -> Unit,
    onOpenEarnWithUs: () -> Unit = {},
    onOpenUserProfile: (String) -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenCreateAd: () -> Unit = {},
    onOpenAgencies: () -> Unit = {},
    onOpenSoundDetail: (String, String, String) -> Unit = { _, _, _ -> },
    onOpenCreate: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val isOwnProfile = targetUserId == viewModel.currentUserId
    val myProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val activeUsers by viewModel.activeUsers.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
    val friendIds by viewModel.friendIds.collectAsStateWithLifecycle()
    val incomingFriendRequests by viewModel.incomingFriendRequests.collectAsStateWithLifecycle()
    val outgoingFriendRequests by viewModel.outgoingFriendRequests.collectAsStateWithLifecycle()
    val bookmarkedIds by viewModel.bookmarkedIds.collectAsStateWithLifecycle()
    val bookmarkedVideos by viewModel.bookmarkedVideos.collectAsStateWithLifecycle()
    val myRepostedVideos by viewModel.repostedVideos.collectAsStateWithLifecycle()
    val otherRepostedVideos by remember(targetUserId, isOwnProfile) {
        if (isOwnProfile) flowOf(emptyList()) else viewModel.observeUserReposts(targetUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    val profileVideos by viewModel.observeProfileVideos(targetUserId).collectAsStateWithLifecycle(initialValue = emptyList())
    val feedState by viewModel.feedVideos.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val isUpdatingAvatar by viewModel.isUpdatingAvatar.collectAsStateWithLifecycle()
    val isAccountActionBusy by viewModel.isAccountActionBusy.collectAsStateWithLifecycle()
    val activeStories by viewModel.activeStories.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val vyoraRankConfigs by viewModel.vyoraRankConfigs.collectAsStateWithLifecycle()

    val quickAvatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.updateProfileAvatar(uri)
        }
    }

    val observedOtherProfile by remember(targetUserId, isOwnProfile) {
        if (isOwnProfile) flowOf(null) else viewModel.observeUserProfile(targetUserId)
    }.collectAsStateWithLifecycle(initialValue = null)
    val profile = if (isOwnProfile) {
        myProfile
    } else {
        observedOtherProfile ?: activeUsers.firstOrNull { it.resolvedUserId() == targetUserId }
    }
    val isOtherProfileHidden = !isOwnProfile && profile?.isHiddenFromPlatform() == true
    val allVideos = (feedState as? UiState.Success)?.data ?: emptyList()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Videos, 1 = Reposts, 2 = Saved (own), 3 = Drafts (own)
    var showEditProfile by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showNotificationSoundDialog by remember { mutableStateOf(false) }
    var accountStep by remember { mutableStateOf<String?>(null) } // "menu" | "deactivate_reason" | "delete_reason" | "delete_7day_notice"
    var accountActionReason by remember { mutableStateOf("") }
    var editCaptionVideo by remember { mutableStateOf<VideoPost?>(null) }
    var selectedOverlayVideoId by remember { mutableStateOf<String?>(null) }
    var showAvatarChoiceSheet by remember { mutableStateOf(false) }
    var showProfilePhotoPreview by remember { mutableStateOf(false) }
    var activeProfileStories by remember { mutableStateOf<List<UserStory>>(emptyList()) }
    var followListSheetTab by remember { mutableStateOf<Int?>(null) } // 0 = Following, 1 = Followers
    var isOpeningChat by remember { mutableStateOf(false) }
    var showRemoveFriendDialog by remember { mutableStateOf(false) }

    val resolvedTargetUid = profile?.resolvedUserId()?.ifBlank { targetUserId } ?: targetUserId
    val profileUserStories = remember(activeStories, resolvedTargetUid) {
        storiesForUser(activeStories, resolvedTargetUid)
    }

    val activeRepostedVideos = if (isOwnProfile) myRepostedVideos else otherRepostedVideos

    val displayedVideos = remember(
        profileVideos,
        activeRepostedVideos,
        allVideos,
        bookmarkedVideos,
        selectedTab,
        targetUserId,
        bookmarkedIds,
        isOwnProfile
    ) {
        when (selectedTab) {
            0 -> profileVideos
            1 -> activeRepostedVideos
            2 -> if (isOwnProfile) {
                val fromBookmarks = bookmarkedVideos
                if (fromBookmarks.isNotEmpty()) fromBookmarks
                else allVideos.filter { it.id in bookmarkedIds }
            } else {
                emptyList()
            }
            else -> emptyList()
        }
    }

    LaunchedEffect(displayedVideos) {
        if (displayedVideos.isNotEmpty()) {
            viewModel.syncLikesForVideos(displayedVideos.map { it.id })
        }
    }

    Scaffold(
        contentWindowInsets = if (onBack != null) ScaffoldDefaults.contentWindowInsets else WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text("@${profile?.username ?: "creator"}", fontWeight = FontWeight.Bold)
                        if (profile?.isVerified == true) {
                            VerifiedBlueBadge(size = 18.dp)
                        }
                    }
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (isOwnProfile) {
                        IconButton(onClick = onOpenNotifications) {
                            VyoraThemeIcon(
                                kind = VyoraThemeIconKind.NOTIFICATIONS,
                                contentDescription = vString(R.string.notifications_title),
                                size = 24.dp,
                                tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) MaterialTheme.colorScheme.onSurface else null
                            )
                        }
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier.testTag("profile_settings_button")
                        ) {
                            VyoraThemeIcon(
                                kind = VyoraThemeIconKind.SETTINGS,
                                contentDescription = vString(R.string.settings_title),
                                size = 24.dp,
                                tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) MaterialTheme.colorScheme.onSurface else null
                            )
                        }
                    } else if (resolvedTargetUid.isNotBlank() && resolvedTargetUid != viewModel.currentUserId) {
                        val isBlocked = resolvedTargetUid in blockedIds
                        IconButton(
                            onClick = { viewModel.toggleBlockUser(resolvedTargetUid) },
                            modifier = Modifier.testTag("profile_toggle_block_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Block,
                                contentDescription = if (isBlocked) vString(R.string.unblock_user) else vString(R.string.block_user),
                                tint = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (isOtherProfileHidden) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                VyoraEmptyState(
                    icon = Icons.Filled.AccountCircle,
                    title = vString(R.string.account_unavailable_title),
                    subtitle = vString(R.string.account_unavailable_subtitle)
                )
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        VyoraAvatar(
                            avatarUrl = profile?.avatarUrl.orEmpty(),
                            name = profile?.displayName ?: "VYORA",
                            size = 92.dp,
                            hasActiveStory = profileUserStories.isNotEmpty(),
                            onClick = {
                                if (!isOwnProfile) {
                                    showAvatarChoiceSheet = true
                                } else if (profileUserStories.isNotEmpty()) {
                                    showAvatarChoiceSheet = true
                                } else if (!isUpdatingAvatar) {
                                    quickAvatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            }
                        )
                        if (isOwnProfile) {
                            IconButton(
                                enabled = !isUpdatingAvatar,
                                onClick = {
                                    quickAvatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("change_avatar_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isUpdatingAvatar) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                color = tokens.onPrimary,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.PhotoCamera,
                                                contentDescription = vString(R.string.change_profile_photo),
                                                tint = tokens.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = profile?.displayName ?: "Creator",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (profile?.isVerified == true) {
                            VerifiedBlueBadge(size = 20.dp)
                        }
                    }
                    if (!isOwnProfile && profile != null) {
                        val isArRank = java.util.Locale.getDefault().language.startsWith("ar", ignoreCase = true)
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.primary.copy(alpha = 0.14f),
                            modifier = Modifier.testTag("profile_other_user_rank_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stars,
                                    contentDescription = null,
                                    tint = AmberGold,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = VyoraRankDefaults.formatRankBadgeText(
                                        rank = profile.vyoraRank,
                                        isArabic = isArRank,
                                        configs = vyoraRankConfigs
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primary
                                )
                            }
                        }
                    }
                    if (!profile?.bio.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = profile?.bio.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ProfileStat(
                            value = formatCompactCount(profile?.followingCount ?: 0L),
                            label = vString(R.string.following_label),
                            onClick = { followListSheetTab = 0 },
                            modifier = Modifier.testTag("profile_following_stat")
                        )
                        ProfileStat(
                            value = formatCompactCount(profile?.followersCount ?: 0L),
                            label = vString(R.string.followers_label),
                            onClick = {
                                if (isOwnProfile) {
                                    followListSheetTab = 1
                                } else {
                                    viewModel.showToast(context.getString(R.string.profile_followers_only_owner_notice))
                                }
                            },
                            modifier = Modifier.testTag("profile_followers_stat")
                        )
                        ProfileStat(
                            value = formatCompactCount(profile?.likesCount ?: 0L),
                            label = vString(R.string.likes_label),
                            modifier = Modifier.testTag("profile_likes_stat")
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    if (isOwnProfile) {
                        OutlinedButton(
                            onClick = { showEditProfile = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_profile_button")
                        ) {
                            VyoraThemeIcon(
                                kind = VyoraThemeIconKind.EDIT,
                                contentDescription = null,
                                size = 18.dp,
                                tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) MaterialTheme.colorScheme.primary else null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.edit_profile))
                        }
                        val profileSuggestions = remember(activeUsers, followingIds, blockedIds) {
                            val eligible = activeUsers.filter {
                                val uid = it.resolvedUserId()
                                uid.isNotBlank() && uid != viewModel.currentUserId && uid !in blockedIds
                            }
                            val unfollowed = eligible.filter { it.resolvedUserId() !in followingIds }
                            if (unfollowed.isNotEmpty()) unfollowed else eligible
                        }
                        if (profileSuggestions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = vString(R.string.suggestions_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.align(Alignment.Start)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_suggestions_row"),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(profileSuggestions, key = { "psug_${it.resolvedUserId()}" }) { suggested ->
                                    val suggestedUid = suggested.resolvedUserId()
                                    val isFollowingSuggested = suggestedUid in followingIds
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 2.dp,
                                        modifier = Modifier
                                            .width(138.dp)
                                            .border(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                                RoundedCornerShape(14.dp)
                                            )
                                            .clickable { onOpenUserProfile(suggestedUid) }
                                            .testTag("profile_suggestion_card_$suggestedUid")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            VyoraAvatar(
                                                avatarUrl = suggested.avatarUrl,
                                                name = suggested.displayName,
                                                size = 48.dp
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = suggested.displayName,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (suggested.isVerified) {
                                                    VerifiedBlueBadge(size = 13.dp)
                                                }
                                            }
                                            Text(
                                                text = "@${suggested.username}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isFollowingSuggested) {
                                                OutlinedButton(
                                                    onClick = { viewModel.followOrUnfollow(suggested) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(34.dp)
                                                ) {
                                                    Text(vString(R.string.following_label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                                }
                                            } else {
                                                Button(
                                                    onClick = { viewModel.followOrUnfollow(suggested) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(34.dp)
                                                ) {
                                                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(13.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(vString(R.string.follow), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onOpenEarnWithUs,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.tertiary,
                                contentColor = tokens.onTertiary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_earn_with_us_button")
                        ) {
                            VyoraThemeIcon(
                                kind = VyoraThemeIconKind.EARN,
                                contentDescription = null,
                                size = 20.dp,
                                isSelected = true,
                                tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.onTertiary else null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(vString(R.string.earn_program_title))
                        }
                        if (isAdmin) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onOpenAdmin,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primary,
                                    contentColor = tokens.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_admin_dashboard_btn")
                            ) {
                                VyoraThemeIcon(
                                    kind = VyoraThemeIconKind.ADMIN,
                                    contentDescription = null,
                                    size = 20.dp,
                                    isSelected = true,
                                    tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.onPrimary else null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(vString(R.string.admin_dashboard))
                            }
                        }
                    } else if (resolvedTargetUid.isNotBlank() && resolvedTargetUid != viewModel.currentUserId) {
                        val targetProfileForActions = profile ?: UserProfile(
                            id = resolvedTargetUid,
                            userId = resolvedTargetUid,
                            username = "creator"
                        )
                        val isFollowing = resolvedTargetUid in followingIds
                        val friendshipStatus = resolveFriendshipStatus(
                            targetUserId = resolvedTargetUid,
                            currentUserId = viewModel.currentUserId,
                            friendIds = friendIds,
                            incomingRequests = incomingFriendRequests,
                            outgoingRequests = outgoingFriendRequests
                        )
                        val incomingRequest = incomingFriendRequests.firstOrNull {
                            it.requesterId == resolvedTargetUid && it.status == "pending"
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { viewModel.followOrUnfollow(targetProfileForActions) },
                                colors = if (isFollowing) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    ButtonDefaults.buttonColors(
                                        containerColor = tokens.primary,
                                        contentColor = tokens.onPrimary
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("profile_follow_button")
                            ) {
                                Text(
                                    text = if (isFollowing) vString(R.string.following_label) else vString(R.string.follow),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            FilledTonalButton(
                                enabled = !isOpeningChat,
                                onClick = {
                                    if (!isOpeningChat) {
                                        isOpeningChat = true
                                        scope.launch {
                                            try {
                                                val convId = viewModel.openConversationWith(resolvedTargetUid)
                                                if (convId != null) {
                                                    onOpenChat(convId, resolvedTargetUid)
                                                }
                                            } finally {
                                                isOpeningChat = false
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("profile_messages_button")
                            ) {
                                if (isOpeningChat) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Chat,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = vString(R.string.nav_messages),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val addFriendBg = when (friendshipStatus) {
                                FriendshipStatus.NONE -> tokens.primary
                                FriendshipStatus.OUTGOING_PENDING -> MaterialTheme.colorScheme.secondaryContainer
                                FriendshipStatus.INCOMING_PENDING -> tokens.secondary
                                FriendshipStatus.FRIENDS -> EmeraldLive.copy(alpha = 0.2f)
                            }
                            val addFriendTint = when (friendshipStatus) {
                                FriendshipStatus.NONE -> tokens.onPrimary
                                FriendshipStatus.OUTGOING_PENDING -> MaterialTheme.colorScheme.onSecondaryContainer
                                FriendshipStatus.INCOMING_PENDING -> Color.White
                                FriendshipStatus.FRIENDS -> EmeraldLive
                            }
                            val addFriendIcon = when (friendshipStatus) {
                                FriendshipStatus.NONE -> Icons.Filled.Add
                                FriendshipStatus.OUTGOING_PENDING -> Icons.Filled.Schedule
                                FriendshipStatus.INCOMING_PENDING -> Icons.Filled.Check
                                FriendshipStatus.FRIENDS -> Icons.Filled.Group
                            }
                            val addFriendDesc = when (friendshipStatus) {
                                FriendshipStatus.NONE -> vString(R.string.add_friend)
                                FriendshipStatus.OUTGOING_PENDING -> vString(R.string.friend_request_sent)
                                FriendshipStatus.INCOMING_PENDING -> vString(R.string.accept_friend)
                                FriendshipStatus.FRIENDS -> vString(R.string.friends_status_badge)
                            }

                            FilledTonalIconButton(
                                onClick = {
                                    when (friendshipStatus) {
                                        FriendshipStatus.NONE -> viewModel.sendFriendRequest(targetProfileForActions)
                                        FriendshipStatus.OUTGOING_PENDING -> viewModel.cancelFriendRequest(resolvedTargetUid)
                                        FriendshipStatus.INCOMING_PENDING -> {
                                            if (incomingRequest != null) {
                                                viewModel.respondToFriendRequest(incomingRequest, accept = true)
                                            }
                                        }
                                        FriendshipStatus.FRIENDS -> showRemoveFriendDialog = true
                                    }
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = addFriendBg,
                                    contentColor = addFriendTint
                                ),
                                modifier = Modifier
                                    .widthIn(min = 52.dp)
                                    .height(48.dp)
                                    .then(
                                        if (friendshipStatus == FriendshipStatus.FRIENDS) {
                                            Modifier.border(1.dp, EmeraldLive.copy(alpha = 0.7f), CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .testTag("profile_add_friend_button")
                            ) {
                                Icon(
                                    imageVector = addFriendIcon,
                                    contentDescription = addFriendDesc,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        if (friendshipStatus != FriendshipStatus.NONE) {
                            Spacer(modifier = Modifier.height(8.dp))
                            when (friendshipStatus) {
                                FriendshipStatus.OUTGOING_PENDING -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.cancelFriendRequest(resolvedTargetUid) }
                                            .testTag("profile_friend_pending_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Schedule,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = vString(R.string.friend_request_cancel_hint),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }

                                FriendshipStatus.INCOMING_PENDING -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("profile_friend_incoming_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PersonAdd,
                                                contentDescription = null,
                                                tint = tokens.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = vString(R.string.friend_request_received_banner),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (incomingRequest != null) {
                                                Button(
                                                    onClick = { viewModel.respondToFriendRequest(incomingRequest, accept = true) },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 38.dp)
                                                        .testTag("profile_accept_friend_button")
                                                ) {
                                                    Text(vString(R.string.accept_friend), style = MaterialTheme.typography.labelMedium)
                                                }
                                                OutlinedButton(
                                                    onClick = { viewModel.respondToFriendRequest(incomingRequest, accept = false) },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 38.dp)
                                                        .testTag("profile_reject_friend_button")
                                                ) {
                                                    Text(vString(R.string.reject_friend), style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                }

                                FriendshipStatus.FRIENDS -> {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = EmeraldLive.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .clickable { showRemoveFriendDialog = true }
                                            .testTag("profile_friends_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Group,
                                                contentDescription = null,
                                                tint = EmeraldLive,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = vString(R.string.friends_status_badge),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldLive,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                FriendshipStatus.NONE -> Unit
                            }
                        }

                        if (showRemoveFriendDialog) {
                            AlertDialog(
                                onDismissRequest = { showRemoveFriendDialog = false },
                                title = { Text(vString(R.string.remove_friend_title)) },
                                text = {
                                    Text(
                                        vString(
                                            R.string.remove_friend_confirm,
                                            profile?.username?.ifBlank { "user" } ?: "user"
                                        )
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        onClick = {
                                            showRemoveFriendDialog = false
                                            viewModel.removeFriend(resolvedTargetUid)
                                        },
                                        modifier = Modifier.testTag("confirm_remove_friend_button")
                                    ) {
                                        Text(vString(R.string.remove_friend_action))
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showRemoveFriendDialog = false }) {
                                        Text(vString(R.string.cancel_action))
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text(vString(R.string.tab_videos), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("profile_videos_tab")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("${vString(R.string.tab_reposts)} (${activeRepostedVideos.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("profile_reposts_tab")
                    )
                    if (isOwnProfile) {
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text(vString(R.string.tab_saved), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("profile_saved_tab")
                        )
                        Tab(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            text = { Text("${vString(R.string.drafts_tab)} (${drafts.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("profile_drafts_tab")
                        )
                    }
                }
            }

            if (isOwnProfile && selectedTab == 3) {
                if (drafts.isEmpty()) {
                    item {
                        VyoraEmptyState(
                            iconKind = VyoraThemeIconKind.BOOKMARK,
                            title = vString(R.string.drafts_empty_title),
                            subtitle = vString(R.string.drafts_empty_subtitle)
                        )
                    }
                } else {
                    val draftRows = drafts.chunked(2)
                    items(draftRows, key = { row -> row.joinToString("_") { "dft_${it.id}" } }) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            row.forEach { draft ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(0.72f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(tokens.surface)
                                        .clickable {
                                            viewModel.openDraftInStudio(draft)
                                            onOpenCreate()
                                        }
                                        .testTag("profile_draft_tile_${draft.id}")
                                ) {
                                    AsyncImage(
                                        model = java.io.File(draft.coverFilePath.ifBlank { draft.videoFilePath }),
                                        contentDescription = draft.caption.ifBlank { vString(R.string.drafts_untitled) },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.28f))
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = tokens.primary.copy(alpha = 0.88f),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = vString(R.string.drafts_badge),
                                            color = tokens.onPrimary,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteVideoDraft(draft.id) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(48.dp)
                                            .testTag("delete_draft_btn_${draft.id}")
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.65f),
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.Delete,
                                                    contentDescription = vString(R.string.delete_video),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.62f))
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = draft.caption.ifBlank { vString(R.string.drafts_untitled) },
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${draft.durationSec}s · ${vString(R.string.drafts_edit_publish_btn)}",
                                            color = tokens.secondary,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else if (displayedVideos.isEmpty()) {
                item {
                    VyoraEmptyState(
                        iconKind = VyoraThemeIconKind.VIDEO_CLIP,
                        title = vString(if (selectedTab == 1) R.string.reposts_empty_title else R.string.empty_feed_title),
                        subtitle = vString(if (selectedTab == 1) R.string.reposts_empty_subtitle else R.string.empty_feed_subtitle)
                    )
                }
            } else {
                val chunked = displayedVideos.chunked(2)
                items(chunked, key = { row -> row.joinToString("_") { it.id } }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { video ->
                            Box(modifier = Modifier.weight(1f)) {
                                DiscoverVideoTile(
                                    video = video,
                                    onClick = {
                                        selectedOverlayVideoId = video.id
                                    },
                                    modifier = Modifier.testTag("profile_video_tile_${video.id}")
                                )
                                if (isOwnProfile && selectedTab == 0) {
                                    var menuExpanded by remember { mutableStateOf(false) }
                                    Box(modifier = Modifier.align(Alignment.TopEnd)) {
                                        IconButton(onClick = { menuExpanded = true }) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "Options", tint = androidx.compose.ui.graphics.Color.White)
                                        }
                                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                            DropdownMenuItem(
                                                text = { Text(vString(R.string.edit_caption)) },
                                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    editCaptionVideo = video
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(vString(R.string.delete_video)) },
                                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.deleteVideo(video.id)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (showEditProfile && profile != null) {
        EditProfileDialog(
            profile = profile,
            onDismiss = { showEditProfile = false },
            onSave = { username, displayName, bio, avatarUri, isPrivate, interests ->
                viewModel.updateProfile(username, displayName, bio, avatarUri, profile.avatarUrl, isPrivate, interests)
                showEditProfile = false
            }
        )
    }

    if (editCaptionVideo != null) {
        val target = editCaptionVideo!!
        var newCaption by remember(target.id) { mutableStateOf(target.caption) }
        AlertDialog(
            onDismissRequest = { editCaptionVideo = null },
            title = { Text(vString(R.string.edit_caption)) },
            text = {
                OutlinedTextField(value = newCaption, onValueChange = { newCaption = it }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateVideoCaption(target.id, newCaption)
                    editCaptionVideo = null
                }) { Text(vString(R.string.save_changes)) }
            },
            dismissButton = {
                TextButton(onClick = { editCaptionVideo = null }) { Text(vString(R.string.dismiss)) }
            }
        )
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(vString(R.string.settings_title), style = MaterialTheme.typography.titleLarge)

                Text(vString(R.string.language_label), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = currentLanguage == "ar",
                        onClick = {
                            onChangeLanguage("ar")
                            viewModel.updateUserPreferences("ar", currentThemeMode)
                        },
                        label = { Text("العربية (RTL)") }
                    )
                    FilterChip(
                        selected = currentLanguage == "en",
                        onClick = {
                            onChangeLanguage("en")
                            viewModel.updateUserPreferences("en", currentThemeMode)
                        },
                        label = { Text("English (LTR)") }
                    )
                }

                Text(vString(R.string.theme_label), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("dark" to R.string.theme_dark, "light" to R.string.theme_light, "system" to R.string.theme_system).forEach { (mode, res) ->
                        FilterChip(
                            selected = currentThemeMode == mode,
                            onClick = {
                                onChangeTheme(mode)
                                viewModel.updateUserPreferences(currentLanguage, mode)
                            },
                            label = { Text(vString(res)) }
                        )
                    }
                }

                val downloadOpenFailed = vString(R.string.earn_download_open_failed)
                OutlinedButton(
                    onClick = {
                        showSettings = false
                        if (!EarnLogic.openExternalUrl(context, adminSettings.resolvedApkDownloadUrl())) {
                            viewModel.showToast(downloadOpenFailed)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_download_apk_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(vString(R.string.profile_download_latest_apk))
                }

                OutlinedButton(
                    onClick = {
                        showSettings = false
                        scope.launch {
                            com.example.media.ApkExportHelper.exportAndShareCurrentApk(context)
                                .onSuccess { fileName ->
                                    viewModel.showToast(context.getString(R.string.export_current_apk_success, fileName))
                                }
                                .onFailure { err ->
                                    viewModel.showToast(
                                        context.getString(
                                            R.string.export_current_apk_failed,
                                            err.localizedMessage ?: "Error"
                                        )
                                    )
                                }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_export_current_apk_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = tokens.secondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(vString(R.string.export_current_apk_btn))
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                var phoneNotificationsEnabled by remember {
                    mutableStateOf(LocalNotificationHelper.areNotificationsEnabled(context))
                }
                var promptedNotifFromSettings by remember { mutableStateOf(false) }

                DisposableEffect(lifecycleOwner, context) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            phoneNotificationsEnabled = LocalNotificationHelper.areNotificationsEnabled(context)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val settingsNotifPermLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    promptedNotifFromSettings = true
                    phoneNotificationsEnabled = granted && LocalNotificationHelper.areNotificationsEnabled(context)
                    if (granted) {
                        LocalNotificationHelper.ensureChannel(context)
                        BackgroundNotificationScheduler.ensurePeriodicSync(context)
                        BackgroundNotificationScheduler.scheduleCatchUpOnInternet(context, delaySeconds = 5L)
                    } else if (!LocalNotificationHelper.shouldShowNotificationRationale(context)) {
                        LocalNotificationHelper.openAppNotificationSettings(context)
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (phoneNotificationsEnabled) {
                            LocalNotificationHelper.openAppNotificationSettings(context)
                        } else {
                            LocalNotificationHelper.requestNotificationPermissionOrOpenSettings(
                                context = context,
                                alreadyPrompted = promptedNotifFromSettings,
                                launchSystemRequest = {
                                    settingsNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_notifications_button")
                ) {
                    VyoraThemeIcon(
                        kind = VyoraThemeIconKind.NOTIFICATIONS,
                        contentDescription = null,
                        size = 20.dp,
                        isSelected = phoneNotificationsEnabled,
                        tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) {
                            if (phoneNotificationsEnabled) tokens.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        } else null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${vString(R.string.settings_phone_notifications_label)}: " +
                            if (phoneNotificationsEnabled) vString(R.string.settings_notifications_on)
                            else vString(R.string.settings_notifications_off),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        showSettings = false
                        showNotificationSoundDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_notification_sounds_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(vString(R.string.notif_sound_settings_title))
                }

                OutlinedButton(
                    onClick = {
                        showSettings = false
                        onOpenWallet()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_wallet_button")
                ) {
                    VyoraThemeIcon(
                        kind = VyoraThemeIconKind.WALLET,
                        contentDescription = null,
                        size = 20.dp,
                        tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) EmeraldLive else null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(vString(R.string.wallet_earnings))
                }

                OutlinedButton(
                    onClick = {
                        showSettings = false
                        onOpenAgencies()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_agencies_button")
                ) {
                    VyoraThemeIcon(
                        kind = VyoraThemeIconKind.AGENCY,
                        contentDescription = null,
                        size = 20.dp,
                        tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) AmberGold else null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(vString(R.string.settings_agencies_btn))
                }

                if (adminSettings.supportEnabled || isAdmin) {
                    val supportDisabledMsg = vString(R.string.settings_support_disabled)
                    OutlinedButton(
                        onClick = {
                            showSettings = false
                            if (adminSettings.supportEnabled) {
                                onOpenSupport()
                            } else {
                                viewModel.showToast(supportDisabledMsg)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_support_button")
                    ) {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.SUPPORT,
                            contentDescription = null,
                            size = 20.dp,
                            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.secondary else null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.settings_support_btn))
                    }
                }

                if (adminSettings.adsEnabled || isAdmin) {
                    val adsDisabledMsg = vString(R.string.settings_ads_disabled)
                    OutlinedButton(
                        onClick = {
                            showSettings = false
                            if (adminSettings.adsEnabled) {
                                onOpenCreateAd()
                            } else {
                                viewModel.showToast(adsDisabledMsg)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_create_ad_button")
                    ) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = tokens.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.settings_create_ad_btn))
                    }
                }

                OutlinedButton(
                    onClick = {
                        showSettings = false
                        accountActionReason = ""
                        accountStep = "menu"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_account_button")
                ) {
                    VyoraThemeIcon(
                        kind = VyoraThemeIconKind.PROFILE,
                        contentDescription = null,
                        size = 20.dp,
                        tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) VerifiedBlue else null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(vString(R.string.settings_account_btn))
                }

                Button(
                    onClick = {
                        showSettings = false
                        signOutVyora(credentialManager, scope, context = context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(vString(R.string.sign_out))
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showNotificationSoundDialog) {
        NotificationSoundSettingsDialog(
            viewModel = viewModel,
            onDismiss = { showNotificationSoundDialog = false }
        )
    }

    when (accountStep) {
        "menu" -> {
            ModalBottomSheet(onDismissRequest = { accountStep = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = vString(R.string.account_menu_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    val verifyFeePts = adminSettings.verificationFeePoints.coerceIn(1L, 1_000_000L).toInt()
                    val alreadyVerifiedMsg = vString(R.string.account_verify_already_done)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = VerifiedBlue.copy(alpha = 0.10f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                accountStep = null
                                if (profile?.isVerified == true) {
                                    viewModel.showToast(alreadyVerifiedMsg)
                                } else {
                                    onOpenWalletVerify()
                                }
                            }
                            .testTag("account_menu_verify_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.Verified, contentDescription = null, tint = VerifiedBlue)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "1. ${vString(R.string.account_verify_option)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (profile?.isVerified == true) {
                                        vString(R.string.account_verify_already_done)
                                    } else {
                                        vString(R.string.account_verify_option_sub, verifyFeePts)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AmberGold.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                accountActionReason = ""
                                accountStep = "deactivate_reason"
                            }
                            .testTag("account_menu_deactivate_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.PauseCircle, contentDescription = null, tint = AmberGold)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "2. ${vString(R.string.account_deactivate_option)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = vString(R.string.account_deactivate_option_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CrimsonError.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                accountActionReason = ""
                                accountStep = "delete_reason"
                            }
                            .testTag("account_menu_delete_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = CrimsonError)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "3. ${vString(R.string.account_delete_option)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = CrimsonError
                                )
                                Text(
                                    text = vString(R.string.account_delete_option_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        "deactivate_reason" -> {
            BackHandler(enabled = !isAccountActionBusy) {
                accountStep = "menu"
            }
            AlertDialog(
                onDismissRequest = { if (!isAccountActionBusy) accountStep = null },
                title = { Text(vString(R.string.account_deactivate_confirm_title), fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = vString(R.string.account_deactivate_confirm_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = accountActionReason,
                            onValueChange = { accountActionReason = it },
                            label = { Text(vString(R.string.account_reason_label)) },
                            placeholder = { Text(vString(R.string.account_reason_hint)) },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("account_deactivate_reason_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isAccountActionBusy && accountActionReason.isNotBlank(),
                        onClick = {
                            viewModel.deactivateAccount(accountActionReason) {
                                accountStep = null
                                viewModel.clearPendingAccountSignOut()
                                signOutVyora(credentialManager, scope, context = context)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = Color.Black),
                        modifier = Modifier.testTag("account_deactivate_confirm_button")
                    ) {
                        if (isAccountActionBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                        } else {
                            Text(vString(R.string.confirm_action), fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isAccountActionBusy,
                        onClick = { accountStep = "menu" }
                    ) {
                        Text(vString(R.string.cancel_action))
                    }
                }
            )
        }

        "delete_reason" -> {
            BackHandler(enabled = !isAccountActionBusy) {
                accountStep = "menu"
            }
            AlertDialog(
                onDismissRequest = { if (!isAccountActionBusy) accountStep = null },
                title = { Text(vString(R.string.account_delete_confirm_title), fontWeight = FontWeight.Bold, color = CrimsonError) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = vString(R.string.account_delete_confirm_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = accountActionReason,
                            onValueChange = { accountActionReason = it },
                            label = { Text(vString(R.string.account_reason_label)) },
                            placeholder = { Text(vString(R.string.account_reason_hint)) },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("account_delete_reason_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isAccountActionBusy && accountActionReason.isNotBlank(),
                        onClick = {
                            viewModel.requestDeleteAccount(accountActionReason) {
                                accountStep = "delete_7day_notice"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = Color.White),
                        modifier = Modifier.testTag("account_delete_confirm_button")
                    ) {
                        if (isAccountActionBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text(vString(R.string.confirm_action), fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isAccountActionBusy,
                        onClick = { accountStep = "menu" }
                    ) {
                        Text(vString(R.string.cancel_action))
                    }
                }
            )
        }

        "delete_7day_notice" -> {
            AlertDialog(
                onDismissRequest = {},
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        tint = CrimsonError,
                        modifier = Modifier.size(34.dp)
                    )
                },
                title = { Text(vString(R.string.account_delete_7day_title), fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = vString(R.string.account_delete_7day_message),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            accountStep = null
                            viewModel.clearPendingAccountSignOut()
                            signOutVyora(credentialManager, scope, context = context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = Color.White),
                        modifier = Modifier.testTag("account_delete_7day_signout_btn")
                    ) {
                        Text(vString(R.string.account_delete_signout_btn), fontWeight = FontWeight.Bold)
                    }
                },
                modifier = Modifier.testTag("account_delete_7day_notice_dialog")
            )
        }
    }

    val selectedOverlayId = selectedOverlayVideoId
    if (selectedOverlayId != null && displayedVideos.isNotEmpty()) {
        val startIdx = displayedVideos.indexOfFirst { it.id == selectedOverlayId }
            .coerceAtLeast(0)
            .coerceIn(0, displayedVideos.lastIndex)
        key(selectedOverlayId) {
            ProfileVideosPlayerOverlay(
                videos = displayedVideos,
                startIndex = startIdx,
                creatorHandle = profile?.username ?: displayedVideos.firstOrNull()?.creatorUsername.orEmpty(),
                isCreatorProfileVerified = profile?.isVerified == true,
                viewModel = viewModel,
                onOpenSoundDetail = onOpenSoundDetail,
                onOpenCreate = onOpenCreate,
                onClose = { selectedOverlayVideoId = null }
            )
        }
    }

    if (showAvatarChoiceSheet && profile != null) {
        UserAvatarChoiceSheet(
            displayName = profile.displayName.ifBlank { profile.username },
            username = profile.username,
            avatarUrl = profile.avatarUrl,
            isVerified = profile.isVerified || resolvedTargetUid in verifiedUserIds,
            userStories = profileUserStories,
            showOpenProfileOption = false,
            onViewPhoto = { showProfilePhotoPreview = true },
            onViewStory = {
                if (profileUserStories.isNotEmpty()) {
                    activeProfileStories = profileUserStories
                } else {
                    viewModel.showToast(context.getString(R.string.avatar_choice_no_story))
                }
            },
            onDismiss = { showAvatarChoiceSheet = false }
        )
    }

    if (showProfilePhotoPreview && profile != null) {
        ProfilePhotoPreviewDialog(
            displayName = profile.displayName.ifBlank { profile.username },
            username = profile.username,
            avatarUrl = profile.avatarUrl,
            isVerified = profile.isVerified || resolvedTargetUid in verifiedUserIds,
            onDismiss = { showProfilePhotoPreview = false }
        )
    }

    if (activeProfileStories.isNotEmpty()) {
        StoryViewerDialog(
            stories = activeProfileStories,
            initialIndex = 0,
            verifiedUserIds = verifiedUserIds,
            onMarkViewed = { storyId -> viewModel.markStoryViewed(storyId) },
            canDeleteStory = { story -> story.userId == viewModel.currentUserId || isAdmin },
            onDeleteStory = { story -> viewModel.deleteStory(story.id) },
            onDismiss = { activeProfileStories = emptyList() }
        )
    }

    if (followListSheetTab != null) {
        ProfileFollowListSheet(
            initialTab = followListSheetTab!!,
            targetUserId = resolvedTargetUid,
            profile = profile,
            isOwnProfile = isOwnProfile,
            isAdmin = isAdmin,
            viewModel = viewModel,
            onOpenUserProfile = { uid ->
                followListSheetTab = null
                onOpenUserProfile(uid)
            },
            onDismiss = { followListSheetTab = null }
        )
    }
}

@Composable
private fun ProfileStat(
    value: String,
    label: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (onClick != null) {
                    Modifier
                        .clickable(onClick = onClick)
                        .minimumInteractiveComponentSize()
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = VyoraTheme.tokens.secondary)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileFollowListSheet(
    initialTab: Int,
    targetUserId: String,
    profile: UserProfile?,
    isOwnProfile: Boolean,
    isAdmin: Boolean,
    viewModel: VyoraAppViewModel,
    onOpenUserProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canViewFollowing = isOwnProfile || isAdmin || profile?.isPrivate != true
    val canViewFollowers = isOwnProfile

    val followers by remember(targetUserId, canViewFollowers) {
        if (canViewFollowers && targetUserId.isNotBlank()) viewModel.observeFollowers(targetUserId) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val following by remember(targetUserId, canViewFollowing) {
        if (canViewFollowing && targetUserId.isNotBlank()) viewModel.observeFollowing(targetUserId) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeUsers by viewModel.activeUsers.collectAsStateWithLifecycle()
    val myFollowingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var searchQuery by remember { mutableStateOf("") }

    val activeUsersById = remember(activeUsers) {
        activeUsers.associateBy { it.resolvedUserId() }
    }

    val exactFollowersCount = maxOf(
        (profile?.followersCount ?: 0L).coerceAtLeast(0L),
        if (canViewFollowers) followers.size.toLong() else 0L
    )
    val exactFollowingCount = maxOf(
        (profile?.followingCount ?: 0L).coerceAtLeast(0L),
        if (canViewFollowing) following.size.toLong() else 0L
    )
    val numberFmt = remember { NumberFormat.getIntegerInstance() }
    val formattedFollowers = numberFmt.format(exactFollowersCount)
    val formattedFollowing = numberFmt.format(exactFollowingCount)

    val sourceEdges = if (selectedTab == 1) followers else following
    val filteredEdges = remember(sourceEdges, searchQuery, activeUsersById) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) sourceEdges
        else sourceEdges.filter { edge ->
            val edgeUid = edge.userId.ifBlank { edge.id }
            val resolved = activeUsersById[edgeUid]
            val uname = (resolved?.username ?: edge.username).lowercase()
            val dname = (resolved?.displayName ?: edge.username).lowercase()
            uname.contains(q) || dname.contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (selectedTab == 1) {
                            vString(R.string.profile_followers_sheet_title)
                        } else {
                            vString(R.string.profile_following_sheet_title)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "@${profile?.username?.ifBlank { targetUserId.take(8) } ?: "creator"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = vString(R.string.dismiss))
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.primary.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("follow_sheet_exact_count_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.People,
                        contentDescription = null,
                        tint = tokens.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (selectedTab == 1) {
                            vString(R.string.profile_exact_followers_count, formattedFollowers)
                        } else {
                            "${vString(R.string.following_label)}: $formattedFollowing"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.secondary
                    )
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("${vString(R.string.following_label)} ($formattedFollowing)") },
                    modifier = Modifier.testTag("follow_sheet_tab_following")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("${vString(R.string.followers_label)} ($formattedFollowers)") },
                    modifier = Modifier.testTag("follow_sheet_tab_followers")
                )
            }

            val canViewActiveTab = if (selectedTab == 1) canViewFollowers else canViewFollowing
            if (!canViewActiveTab) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    VyoraEmptyState(
                        icon = Icons.Filled.Lock,
                        title = if (selectedTab == 1) {
                            vString(R.string.profile_followers_sheet_title)
                        } else {
                            vString(R.string.profile_following_sheet_title)
                        },
                        subtitle = vString(
                            if (selectedTab == 1) {
                                R.string.profile_followers_only_owner_notice
                            } else {
                                R.string.profile_followers_private_notice
                            }
                        )
                    )
                }
            } else {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text(vString(R.string.profile_followers_search_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("followers_search_input")
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                if (filteredEdges.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        VyoraEmptyState(
                            icon = Icons.Filled.People,
                            title = if (selectedTab == 1) {
                                vString(R.string.profile_followers_sheet_title)
                            } else {
                                vString(R.string.profile_following_sheet_title)
                            },
                            subtitle = if (selectedTab == 1) {
                                vString(R.string.profile_followers_empty)
                            } else {
                                vString(R.string.profile_following_empty)
                            }
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(filteredEdges, key = { "${selectedTab}_${it.userId.ifBlank { it.id }}" }) { edge ->
                            val edgeUid = edge.userId.ifBlank { edge.id }
                            val resolved = activeUsersById[edgeUid]
                            val username = resolved?.username?.ifBlank { edge.username } ?: edge.username.ifBlank { edgeUid.take(8) }
                            val displayName = resolved?.displayName?.ifBlank { username } ?: username
                            val avatarUrl = resolved?.avatarUrl?.ifBlank { edge.avatarUrl } ?: edge.avatarUrl
                            val isVerified = resolved?.isVerified == true || edgeUid in verifiedUserIds
                            val isFollowingUser = edgeUid in myFollowingIds
                            val isMe = edgeUid == viewModel.currentUserId

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { if (edgeUid.isNotBlank()) onOpenUserProfile(edgeUid) }
                                    .testTag("follow_sheet_user_row_$edgeUid")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    VyoraAvatar(
                                        avatarUrl = avatarUrl,
                                        name = displayName,
                                        size = 44.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isVerified) {
                                                VerifiedBlueBadge(size = 14.dp)
                                            }
                                        }
                                        Text(
                                            text = "@$username",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!isMe && edgeUid.isNotBlank()) {
                                        if (isFollowingUser) {
                                            OutlinedButton(
                                                onClick = { viewModel.followOrUnfollowCreator(edgeUid, username, avatarUrl) },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text(vString(R.string.following_label), style = MaterialTheme.typography.labelMedium)
                                            }
                                        } else {
                                            Button(
                                                onClick = { viewModel.followOrUnfollowCreator(edgeUid, username, avatarUrl) },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text(vString(R.string.follow), style = MaterialTheme.typography.labelMedium)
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
}

@Composable
private fun EditProfileDialog(
    profile: com.example.data.model.UserProfile,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Uri?, Boolean, List<String>) -> Unit
) {
    var username by remember { mutableStateOf(profile.username) }
    var displayName by remember { mutableStateOf(profile.displayName) }
    var bio by remember { mutableStateOf(profile.bio) }
    var isPrivate by remember { mutableStateOf(profile.isPrivate) }
    var pickedAvatarUri by remember { mutableStateOf<Uri?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedAvatarUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(vString(R.string.edit_profile)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    if (pickedAvatarUri != null) {
                        AsyncImage(
                            model = pickedAvatarUri,
                            contentDescription = vString(R.string.change_profile_photo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .clickable {
                                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                        )
                    } else {
                        VyoraAvatar(
                            avatarUrl = profile.avatarUrl,
                            name = displayName.ifBlank { profile.username },
                            size = 80.dp,
                            onClick = {
                                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.testTag("dialog_change_avatar_button")
                ) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (pickedAvatarUri != null) vString(R.string.photo_selected)
                        else vString(R.string.change_profile_photo)
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(vString(R.string.username_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_username_input")
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(vString(R.string.display_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_display_name_input")
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text(vString(R.string.bio_label)) },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_bio_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(vString(R.string.private_account))
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(username, displayName, bio, pickedAvatarUri, isPrivate, profile.interests) },
                modifier = Modifier.testTag("save_profile_button")
            ) {
                Text(vString(R.string.save_changes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.dismiss))
            }
        }
    )
}

@Composable
private fun ProfileVideosPlayerOverlay(
    videos: List<VideoPost>,
    startIndex: Int,
    creatorHandle: String,
    isCreatorProfileVerified: Boolean = false,
    viewModel: VyoraAppViewModel,
    onOpenSoundDetail: (String, String, String) -> Unit,
    onOpenCreate: () -> Unit = {},
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val bookmarkedIds by viewModel.bookmarkedIds.collectAsStateWithLifecycle()
    val likedVideoIds by viewModel.likedVideoIds.collectAsStateWithLifecycle()
    val repostedIds by viewModel.repostedIds.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val activeDownloadVideoId by viewModel.activeDownloadVideoId.collectAsStateWithLifecycle()
    val isPublishingStory by viewModel.isPublishingStory.collectAsStateWithLifecycle()
    val soundExtractionProgress by viewModel.soundExtractionProgress.collectAsStateWithLifecycle()
    val activeUsers by viewModel.activeUsers.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()

    val playerPool = remember(context) { VyoraPlayerPool(context) }
    val imageLoader = remember(context) { context.imageLoader }
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { videos.size })

    var commentTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var shareTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var reportTargetVideo by remember { mutableStateOf<VideoPost?>(null) }

    BackHandler(onBack = onClose)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                playerPool.pauseAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerPool.releaseAll()
        }
    }

    LaunchedEffect(pagerState.currentPage, videos) {
        val current = videos.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        playerPool.pauseAllExcept(current.id)
        viewModel.recordView(current.id)
        videos.getOrNull(pagerState.currentPage + 1)?.let { nextVid ->
            playerPool.prewarmNextPlayer(nextVid.id, nextVid.videoUrl)
        }
        val upcomingUrls = listOfNotNull(
            videos.getOrNull(pagerState.currentPage + 1)?.videoUrl,
            videos.getOrNull(pagerState.currentPage + 2)?.videoUrl
        )
        if (upcomingUrls.isNotEmpty()) {
            playerPool.prefetchUrls(upcomingUrls)
        }
        listOfNotNull(
            videos.getOrNull(pagerState.currentPage + 1)?.thumbnailUrl,
            videos.getOrNull(pagerState.currentPage + 2)?.thumbnailUrl
        ).filter { it.isNotBlank() }.forEach { thumbUrl ->
            imageLoader.enqueue(ImageRequest.Builder(context).data(thumbUrl).build())
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .navigationBarsPadding()
            .testTag("profile_videos_player_overlay")
    ) {
        VerticalPager(
            state = pagerState,
            key = { idx -> videos.getOrNull(idx)?.id ?: idx },
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { pageIndex ->
            val video = videos[pageIndex]
            VideoFeedItem(
                video = video,
                playerPool = playerPool,
                isFocused = pagerState.currentPage == pageIndex,
                isOwnVideo = video.userId == viewModel.currentUserId,
                isFollowing = video.userId in followingIds,
                isBookmarked = video.id in bookmarkedIds,
                isLiked = video.id in likedVideoIds,
                isReposted = video.id in repostedIds,
                isCreatorVerified = (video.userId in verifiedUserIds) || isCreatorProfileVerified,
                safetyFilterEnabled = adminSettings.contentSafetyFilterEnabled,
                allowSwimwearMode = adminSettings.allowSwimwearMode,
                isDownloading = activeDownloadVideoId == video.id,
                downloadProgress = if (activeDownloadVideoId == video.id) downloadProgress else null,
                onFocusedPlaybackChanged = {},
                onToggleLike = { likeOnly -> viewModel.toggleLike(video, likeOnly = likeOnly) },
                onToggleBookmark = { viewModel.toggleBookmark(video.id) },
                onToggleRepost = { viewModel.toggleRepost(video) },
                onStartDuet = {
                    onClose()
                    viewModel.startDuetForVideo(video)
                    onOpenCreate()
                },
                onOpenComments = { commentTargetVideo = video },
                onShare = { shareTargetVideo = video },
                onDownload = { viewModel.downloadWatermarkedVideo(context, video) },
                onFollowCreator = {
                    viewModel.followOrUnfollowCreator(
                        userId = video.userId,
                        username = video.creatorUsername,
                        avatarUrl = video.creatorAvatarUrl
                    )
                },
                onOpenProfile = onClose,
                onOpenSound = { onOpenSoundDetail(video.soundId, video.soundTitle, video.id) },
                onReport = { reportTargetVideo = video }
            )
        }

        // Top overlay bar with back/close & creator handle + counter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("close_profile_video_player_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "@$creatorHandle • ${pagerState.currentPage + 1}/${videos.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isCreatorProfileVerified) {
                        VerifiedBlueBadge(size = 15.dp)
                    }
                }
            }
            Spacer(modifier = Modifier.size(48.dp))
        }
    }

    if (commentTargetVideo != null) {
        CommentsBottomSheet(
            video = commentTargetVideo!!,
            viewModel = viewModel,
            onDismiss = { commentTargetVideo = null }
        )
    }

    if (shareTargetVideo != null) {
        val target = shareTargetVideo!!
        ShareAndDownloadBottomSheet(
            video = target,
            soundExtractionProgress = soundExtractionProgress,
            isPublishingStory = isPublishingStory,
            isReposted = target.id in repostedIds,
            onToggleRepost = {
                viewModel.toggleRepost(target)
                shareTargetVideo = null
            },
            onStartDuet = {
                shareTargetVideo = null
                onClose()
                viewModel.startDuetForVideo(target)
                onOpenCreate()
            },
            onShareToStory = {
                viewModel.publishStoryFromVideo(context, target) { ok ->
                    if (ok) shareTargetVideo = null
                }
            },
            onShareLink = {
                viewModel.recordShare(target)
                viewModel.prepareShareVideoMessage(target) { shareText ->
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share via VYORA"))
                }
                shareTargetVideo = null
            },
            onExtractSoundAndStartTrend = { customTitle ->
                viewModel.extractAndUseVideoSound(
                    context = context,
                    video = target,
                    customTitle = customTitle
                ) { extractedSound ->
                    shareTargetVideo = null
                    onClose()
                    onOpenSoundDetail(extractedSound.id, extractedSound.title, target.id)
                }
            },
            onDismiss = { shareTargetVideo = null }
        )
    }

    if (reportTargetVideo != null) {
        val target = reportTargetVideo!!
        ReportDialog(
            onDismiss = { reportTargetVideo = null },
            onSubmit = { reason, details ->
                viewModel.submitReport("video", target.id, reason, details)
                reportTargetVideo = null
            }
        )
    }
}

