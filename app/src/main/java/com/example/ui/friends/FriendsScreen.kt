package com.example.ui.friends

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.model.UserStory
import com.example.data.model.VideoPost
import com.example.media.VyoraPlayerPool
import com.example.ui.UiState
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.ReportDialog
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.feed.CommentsBottomSheet
import com.example.ui.feed.ProfilePhotoPreviewDialog
import com.example.ui.feed.ShareAndDownloadBottomSheet
import com.example.ui.feed.StoryViewerDialog
import com.example.ui.feed.UserAvatarChoiceSheet
import com.example.ui.feed.VideoFeedItem
import com.example.ui.feed.storiesForUser
import com.example.ui.feed.userHasActiveStories
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import com.example.util.VideoShareLinkBuilder
import kotlinx.coroutines.launch

@Composable
fun FriendsScreen(
    viewModel: VyoraAppViewModel,
    isScreenActive: Boolean = true,
    onOpenUserProfile: (String) -> Unit,
    onOpenChat: (String, String) -> Unit,
    onOpenSoundDetail: (String, String, String) -> Unit = { _, _, _ -> },
    onOpenCreate: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val tokens = VyoraTheme.tokens

    val users by viewModel.activeUsers.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val friendIds by viewModel.friendIds.collectAsStateWithLifecycle()
    val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
    val followRequests by viewModel.followRequests.collectAsStateWithLifecycle()
    val incomingFriendRequests by viewModel.incomingFriendRequests.collectAsStateWithLifecycle()
    val feedState by viewModel.feedVideos.collectAsStateWithLifecycle()
    val bookmarkedIds by viewModel.bookmarkedIds.collectAsStateWithLifecycle()
    val likedVideoIds by viewModel.likedVideoIds.collectAsStateWithLifecycle()
    val repostedIds by viewModel.repostedIds.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val activeDownloadVideoId by viewModel.activeDownloadVideoId.collectAsStateWithLifecycle()
    val activeStories by viewModel.activeStories.collectAsStateWithLifecycle()
    val isPublishingStory by viewModel.isPublishingStory.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var showRequestsDrawer by remember { mutableStateOf(false) }

    val playerPool = remember(context) { VyoraPlayerPool(context) }
    val imageLoader = remember(context) { coil.ImageLoader(context) }
    var commentTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var shareTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var reportTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var avatarChoiceTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var photoPreviewTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var activeUserStories by remember { mutableStateOf<List<UserStory>>(emptyList()) }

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

    LaunchedEffect(isScreenActive) {
        if (!isScreenActive) {
            playerPool.pauseAll()
        }
    }

    val suggestedUsers = remember(users, followingIds, blockedIds) {
        val eligible = users.filter {
            val uid = it.resolvedUserId()
            uid.isNotBlank() && uid != viewModel.currentUserId && uid !in blockedIds
        }
        val notFollowing = eligible.filter { it.resolvedUserId() !in followingIds }
        val alreadyFollowing = eligible.filter { it.resolvedUserId() in followingIds }
        notFollowing + alreadyFollowing
    }

    val filteredSearchUsers = remember(users, searchQuery, blockedIds) {
        val q = searchQuery.trim().lowercase().removePrefix("@")
        if (q.isEmpty()) emptyList()
        else users.filter {
            val uid = it.resolvedUserId()
            uid.isNotBlank() && uid != viewModel.currentUserId && uid !in blockedIds
        }.filter { it.username.lowercase().contains(q) || it.displayName.lowercase().contains(q) }
    }

    val friendsVideos = remember(feedState, followingIds, friendIds, blockedIds) {
        val all = (feedState as? UiState.Success)?.data ?: emptyList()
        all.filter { (it.userId in followingIds || it.userId in friendIds) && it.userId !in blockedIds }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when (feedState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.secondary)
                }
            }
            else -> {
                if (friendsVideos.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 130.dp, start = 20.dp, end = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        VyoraEmptyState(
                            iconKind = VyoraThemeIconKind.FRIENDS,
                            title = vString(R.string.friends_empty_title),
                            subtitle = vString(R.string.friends_empty_subtitle),
                            actionLabel = vString(R.string.studio_record_video),
                            onAction = onOpenCreate
                        )
                    }
                } else {
                    val pagerState = rememberPagerState(pageCount = { friendsVideos.size })
                    var lastTrackedFriendVideoId by remember { mutableStateOf("") }

                    LaunchedEffect(pagerState.currentPage, friendsVideos, isScreenActive, activeUserStories.isEmpty()) {
                        val currentVideo = friendsVideos.getOrNull(pagerState.currentPage)
                        if (currentVideo != null && isScreenActive && activeUserStories.isEmpty()) {
                            if (lastTrackedFriendVideoId.isNotEmpty() && lastTrackedFriendVideoId != currentVideo.id) {
                                viewModel.onFeedVideoSwiped()
                            }
                            lastTrackedFriendVideoId = currentVideo.id
                            playerPool.pauseAllExcept(currentVideo.id)
                            viewModel.recordView(currentVideo.id)
                            friendsVideos.getOrNull(pagerState.currentPage + 1)?.let { nextVid ->
                                playerPool.prewarmNextPlayer(nextVid.id, nextVid.videoUrl)
                            }
                            val upcomingUrls = listOfNotNull(
                                friendsVideos.getOrNull(pagerState.currentPage + 1)?.videoUrl,
                                friendsVideos.getOrNull(pagerState.currentPage + 2)?.videoUrl
                            )
                            if (upcomingUrls.isNotEmpty()) {
                                playerPool.prefetchUrls(upcomingUrls)
                            }
                            listOfNotNull(
                                friendsVideos.getOrNull(pagerState.currentPage + 1)?.thumbnailUrl,
                                friendsVideos.getOrNull(pagerState.currentPage + 2)?.thumbnailUrl
                            ).filter { it.isNotBlank() }.forEach { thumbUrl ->
                                imageLoader.enqueue(coil.request.ImageRequest.Builder(context).data(thumbUrl).build())
                            }
                        } else {
                            playerPool.pauseAll()
                        }
                    }

                    VerticalPager(
                        state = pagerState,
                        key = { pageIndex -> friendsVideos.getOrNull(pageIndex)?.id ?: pageIndex },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("friends_video_vertical_pager"),
                        beyondViewportPageCount = 1
                    ) { pageIndex ->
                        val video = friendsVideos[pageIndex]
                        val isPageFocused = isScreenActive && activeUserStories.isEmpty() && pagerState.currentPage == pageIndex
                        val isBookmarked = video.id in bookmarkedIds
                        val isLiked = video.id in likedVideoIds
                        val isReposted = video.id in repostedIds
                        val isFollowing = video.userId in followingIds

                        VideoFeedItem(
                            video = video,
                            playerPool = playerPool,
                            isFocused = isPageFocused,
                            isOwnVideo = video.userId == viewModel.currentUserId,
                            isFollowing = isFollowing,
                            isBookmarked = isBookmarked,
                            isLiked = isLiked,
                            isReposted = isReposted,
                            isCreatorVerified = video.userId in verifiedUserIds,
                            hasCreatorActiveStory = userHasActiveStories(activeStories, video.userId),
                            safetyFilterEnabled = adminSettings.contentSafetyFilterEnabled,
                            allowSwimwearMode = adminSettings.allowSwimwearMode,
                            isDownloading = activeDownloadVideoId == video.id,
                            downloadProgress = if (activeDownloadVideoId == video.id) downloadProgress else null,
                            onFocusedPlaybackChanged = {},
                            onToggleLike = { likeOnly -> viewModel.toggleLike(video, likeOnly = likeOnly) },
                            onToggleBookmark = { viewModel.toggleBookmark(video.id) },
                            onToggleRepost = { viewModel.toggleRepost(video) },
                            onStartDuet = {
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
                            onCreatorAvatarClick = {
                                avatarChoiceTargetUser = users.firstOrNull { it.resolvedUserId() == video.userId }
                                    ?: UserProfile(
                                        userId = video.userId,
                                        username = video.creatorUsername,
                                        displayName = video.creatorUsername,
                                        avatarUrl = video.creatorAvatarUrl,
                                        isVerified = video.userId in verifiedUserIds
                                    )
                            },
                            onOpenProfile = { onOpenUserProfile(video.userId) },
                            onOpenSound = { onOpenSoundDetail(video.soundId, video.soundTitle, video.id) },
                            onReport = { reportTargetVideo = video }
                        )
                    }
                }
            }
        }

        // Top Gradient Scrim + Search Bar + Horizontal Follow Suggestions Row Directly Below Search Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.84f),
                            Color.Black.copy(alpha = 0.56f),
                            Color.Transparent
                        )
                    )
                )
                .statusBarsPadding()
                .padding(top = 8.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.SEARCH,
                            contentDescription = null,
                            size = 22.dp,
                            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) Color.White else null
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = vString(R.string.dismiss), tint = Color.White)
                            }
                        }
                    },
                    placeholder = {
                        Text(
                            text = vString(R.string.search_hint),
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = tokens.overlayBarBg,
                        unfocusedContainerColor = tokens.surface.copy(alpha = 0.65f),
                        focusedBorderColor = tokens.secondary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                        cursorColor = tokens.secondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("friends_search_input")
                )

                val totalPendingRequests = followRequests.size + incomingFriendRequests.size
                if (totalPendingRequests > 0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.overlayBarBg,
                        modifier = Modifier
                            .border(1.dp, tokens.secondary.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            .clickable { showRequestsDrawer = !showRequestsDrawer }
                            .testTag("friends_follow_requests_toggle")
                    ) {
                        Box(modifier = Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                            BadgedBox(badge = {
                                Badge(containerColor = tokens.tertiary) {
                                    Text("$totalPendingRequests", color = tokens.onTertiary)
                                }
                            }) {
                                VyoraThemeIcon(
                                    kind = VyoraThemeIconKind.NOTIFICATIONS,
                                    contentDescription = vString(R.string.incoming_friend_requests_title),
                                    size = 24.dp,
                                    tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.secondary else null
                                )
                            }
                        }
                    }
                }
            }

            if (showRequestsDrawer && (followRequests.isNotEmpty() || incomingFriendRequests.isNotEmpty())) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.overlayBarBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (incomingFriendRequests.isNotEmpty()) {
                            Text(
                                text = vString(R.string.incoming_friend_requests_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.primary,
                                fontWeight = FontWeight.Bold
                            )
                            incomingFriendRequests.take(5).forEach { req ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenUserProfile(req.requesterId) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VyoraAvatar(avatarUrl = req.requesterAvatarUrl, name = req.requesterUsername, size = 36.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = req.requesterDisplayName.ifBlank { "@${req.requesterUsername}" },
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "@${req.requesterUsername}",
                                            color = Color.White.copy(alpha = 0.65f),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(onClick = { viewModel.respondToFriendRequest(req, true) }) {
                                        Icon(Icons.Filled.Check, contentDescription = vString(R.string.accept_friend), tint = tokens.secondary)
                                    }
                                    IconButton(onClick = { viewModel.respondToFriendRequest(req, false) }) {
                                        Icon(Icons.Filled.Close, contentDescription = vString(R.string.reject_friend), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                        if (followRequests.isNotEmpty()) {
                            Text(
                                text = vString(R.string.follow_requests_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.secondary,
                                fontWeight = FontWeight.Bold
                            )
                            followRequests.take(4).forEach { req ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VyoraAvatar(avatarUrl = req.requesterAvatarUrl, name = req.requesterUsername, size = 36.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "@${req.requesterUsername}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { viewModel.respondToFollowRequest(req, true) }) {
                                        Icon(Icons.Filled.Check, contentDescription = vString(R.string.accept), tint = tokens.secondary)
                                    }
                                    IconButton(onClick = { viewModel.respondToFollowRequest(req, false) }) {
                                        Icon(Icons.Filled.Close, contentDescription = vString(R.string.reject), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (searchQuery.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = tokens.overlayBarBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .heightIn(max = 260.dp)
                ) {
                    if (filteredSearchUsers.isEmpty()) {
                        Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = vString(R.string.friends_search_no_users),
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredSearchUsers, key = { "fsearch_${it.resolvedUserId()}" }) { user ->
                                val uid = user.resolvedUserId()
                                val isFollowing = uid in followingIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenUserProfile(uid) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VyoraAvatar(
                                        avatarUrl = user.avatarUrl,
                                        name = user.displayName,
                                        size = 40.dp,
                                        hasActiveStory = userHasActiveStories(activeStories, uid),
                                        onClick = { avatarChoiceTargetUser = user }
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = user.displayName,
                                                color = Color.White,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (user.isVerified) {
                                                VerifiedBlueBadge(size = 15.dp)
                                            }
                                        }
                                        Text(
                                            text = "@${user.username}",
                                            color = Color.White.copy(alpha = 0.72f),
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            val convId = viewModel.openConversationWith(uid)
                                            if (convId != null) onOpenChat(convId, uid)
                                        }
                                    }) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = vString(R.string.nav_messages), tint = tokens.primary)
                                    }
                                    Button(
                                        onClick = { viewModel.followOrUnfollow(user) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isFollowing) tokens.surfaceElevated else tokens.primary,
                                            contentColor = if (isFollowing) tokens.onBackground else tokens.onPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 38.dp)
                                    ) {
                                        Text(
                                            text = if (isFollowing) vString(R.string.following_label) else vString(R.string.follow),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (suggestedUsers.isNotEmpty()) {
                    // Horizontal Follow Suggestions Row right beneath the search bar (StoriesStrip removed to preserve feed space)
                    Text(
                        text = vString(R.string.suggestions_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("friends_suggestions_row"),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(suggestedUsers, key = { "fsug_${it.resolvedUserId()}" }) { user ->
                            val uid = user.resolvedUserId()
                            val isFollowing = uid in followingIds
                            FriendsOverlaySuggestionCard(
                                user = user,
                                isFollowing = isFollowing,
                                hasActiveStory = userHasActiveStories(activeStories, uid),
                                onAvatarClick = { avatarChoiceTargetUser = user },
                                onOpenProfile = { onOpenUserProfile(uid) },
                                onToggleFollow = { viewModel.followOrUnfollow(user) },
                                onOpenChat = {
                                    scope.launch {
                                        val convId = viewModel.openConversationWith(uid)
                                        if (convId != null) onOpenChat(convId, uid)
                                    }
                                }
                            )
                        }
                    }
                }
            }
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
        val soundExtractionProgress by viewModel.soundExtractionProgress.collectAsStateWithLifecycle()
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

    if (avatarChoiceTargetUser != null) {
        val target = avatarChoiceTargetUser!!
        val uid = target.resolvedUserId()
        val userStories = storiesForUser(activeStories, uid)
        UserAvatarChoiceSheet(
            displayName = target.displayName.ifBlank { target.username },
            username = target.username,
            avatarUrl = target.avatarUrl,
            isVerified = target.isVerified || uid in verifiedUserIds,
            userStories = userStories,
            showOpenProfileOption = true,
            onViewPhoto = { photoPreviewTargetUser = target },
            onViewStory = {
                if (userStories.isNotEmpty()) {
                    activeUserStories = userStories
                } else {
                    viewModel.showToast(context.getString(R.string.avatar_choice_no_story))
                }
            },
            onOpenProfile = { onOpenUserProfile(uid) },
            onDismiss = { avatarChoiceTargetUser = null }
        )
    }

    if (photoPreviewTargetUser != null) {
        val target = photoPreviewTargetUser!!
        val uid = target.resolvedUserId()
        ProfilePhotoPreviewDialog(
            displayName = target.displayName.ifBlank { target.username },
            username = target.username,
            avatarUrl = target.avatarUrl,
            isVerified = target.isVerified || uid in verifiedUserIds,
            onDismiss = { photoPreviewTargetUser = null }
        )
    }

    if (activeUserStories.isNotEmpty()) {
        StoryViewerDialog(
            stories = activeUserStories,
            initialIndex = 0,
            verifiedUserIds = verifiedUserIds,
            onMarkViewed = { storyId -> viewModel.markStoryViewed(storyId) },
            canDeleteStory = { story -> story.userId == viewModel.currentUserId || viewModel.isAdmin.value },
            onDeleteStory = { story -> viewModel.deleteStory(story.id) },
            onDismiss = { activeUserStories = emptyList() }
        )
    }
}

@Composable
private fun FriendsOverlaySuggestionCard(
    user: UserProfile,
    isFollowing: Boolean,
    hasActiveStory: Boolean,
    onAvatarClick: () -> Unit,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenChat: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.overlayBarBg,
        modifier = Modifier
            .width(154.dp)
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .clickable { onOpenProfile() }
            .testTag("friends_suggestion_card_${user.userId}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VyoraAvatar(
                    avatarUrl = user.avatarUrl,
                    name = user.displayName,
                    size = 38.dp,
                    hasActiveStory = hasActiveStory,
                    onClick = onAvatarClick
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (user.isVerified) {
                            VerifiedBlueBadge(size = 13.dp)
                        }
                    }
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isFollowing) {
                    OutlinedButton(
                        onClick = onToggleFollow,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    ) {
                        Text(
                            text = vString(R.string.following_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                } else {
                    Button(
                        onClick = onToggleFollow,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(vString(R.string.follow), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .size(34.dp)
                        .clickable { onOpenChat() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = vString(R.string.nav_messages),
                            tint = tokens.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

