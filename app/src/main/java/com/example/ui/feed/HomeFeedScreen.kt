package com.example.ui.feed

import android.content.Intent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.CommentReactionType
import com.example.data.model.InterestCatalog
import com.example.data.model.LiveStream
import com.example.data.model.UserStory
import com.example.data.model.VideoComment
import com.example.data.model.VideoPost
import com.example.data.model.formatVideoDurationMs
import com.example.media.ContentSafetyShieldOverlay
import com.example.media.VyoraPlayerPool
import com.example.media.formatCompactCount
import com.example.ui.UiState
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.ReportDialog
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.VyoraLiveBadge
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import com.example.util.VideoShareLinkBuilder
import kotlinx.coroutines.delay

sealed class FeedEntry {
    data class Video(val post: VideoPost) : FeedEntry()
    data class Live(val stream: LiveStream) : FeedEntry()
}

@Composable
fun HomeFeedScreen(
    viewModel: VyoraAppViewModel,
    isScreenActive: Boolean,
    onOpenSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenLiveLobby: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onOpenSoundDetail: (String, String, String) -> Unit,
    onOpenCreate: () -> Unit,
    onOpenWallet: () -> Unit = {},
    onOpenLiveStream: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = VyoraTheme.tokens
    val feedState by viewModel.feedVideos.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
    val hiddenVideoIds by viewModel.hiddenVideoIds.collectAsStateWithLifecycle()
    val activeLiveStreams by viewModel.activeLiveStreams.collectAsStateWithLifecycle()
    val bookmarkedIds by viewModel.bookmarkedIds.collectAsStateWithLifecycle()
    val likedVideoIds by viewModel.likedVideoIds.collectAsStateWithLifecycle()
    val repostedIds by viewModel.repostedIds.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val activeDownloadVideoId by viewModel.activeDownloadVideoId.collectAsStateWithLifecycle()
    val activeStories by viewModel.activeStories.collectAsStateWithLifecycle()
    val isPublishingStory by viewModel.isPublishingStory.collectAsStateWithLifecycle()
    val soundExtractionProgress by viewModel.soundExtractionProgress.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val activeUsers by viewModel.activeUsers.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val pendingSharedWatchTarget by viewModel.pendingSharedWatchTarget.collectAsStateWithLifecycle()
    val watchWheelState by viewModel.watchWheelState.collectAsStateWithLifecycle()
    val wallet by viewModel.wallet.collectAsStateWithLifecycle()

    val unreadCount = remember(notifications) { notifications.count { !it.isRead } }
    var selectedTab by remember { mutableStateOf(0) } // 0 = For You, 1 = Following
    val playerPool = remember(context) { VyoraPlayerPool(context) }
    val imageLoader = remember(context) { context.imageLoader }

    var commentTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var shareTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var reportTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var showWatchWheelDialog by remember { mutableStateOf(false) }
    var activeUserStories by remember { mutableStateOf<List<UserStory>>(emptyList()) }
    var avatarChoiceTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var photoPreviewTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var currentFocusedVideoId by remember { mutableStateOf("") }
    var lastSwipedTrackedId by remember { mutableStateOf("") }
    var isCurrentVideoActivelyPlaying by remember { mutableStateOf(false) }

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
            isCurrentVideoActivelyPlaying = false
        }
    }

    LaunchedEffect(
        isScreenActive,
        isCurrentVideoActivelyPlaying,
        currentFocusedVideoId,
        adminSettings.watchWheelEnabled,
        commentTargetVideo,
        reportTargetVideo,
        showWatchWheelDialog
    ) {
        val activeFeed = isScreenActive &&
            currentFocusedVideoId.isNotBlank() &&
            commentTargetVideo == null &&
            reportTargetVideo == null
        if (!adminSettings.watchWheelEnabled || !activeFeed || !isCurrentVideoActivelyPlaying) {
            viewModel.onFeedPlaybackTick(
                videoId = currentFocusedVideoId,
                deltaMillis = 0L,
                isScreenActive = activeFeed,
                isVideoPlaying = isCurrentVideoActivelyPlaying
            )
            return@LaunchedEffect
        }
        while (true) {
            delay(250L)
            viewModel.onFeedPlaybackTick(
                videoId = currentFocusedVideoId,
                deltaMillis = 250L,
                isScreenActive = true,
                isVideoPlaying = true
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when (val state = feedState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.primary)
                }
            }
            is UiState.Error -> {
                VyoraEmptyState(
                    icon = Icons.Filled.Refresh,
                    title = "Connection Error",
                    subtitle = state.message,
                    actionLabel = vString(R.string.sync_now),
                    onAction = { viewModel.retryFeed() },
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            is UiState.Success -> {
                val userInterests = currentUserProfile?.interests.orEmpty()
                val visibleVideos = remember(state.data, selectedTab, followingIds, blockedIds, hiddenVideoIds, userInterests) {
                    val unblocked = state.data.filter { it.userId !in blockedIds && it.id !in hiddenVideoIds }
                    if (selectedTab == 1) {
                        unblocked.filter { it.userId in followingIds }
                    } else {
                        FeedRecommendationEngine.rankForYouFeed(
                            videos = unblocked,
                            userInterests = userInterests,
                            followingIds = followingIds
                        )
                    }
                }

                val feedEntries = remember(visibleVideos, activeLiveStreams, selectedTab, followingIds) {
                    if (selectedTab == 1) {
                        val result = mutableListOf<FeedEntry>()
                        val followedLives = activeLiveStreams.filter { it.isActive && it.hostId in followingIds }
                        followedLives.forEach { result.add(FeedEntry.Live(it)) }
                        visibleVideos.forEach { result.add(FeedEntry.Video(it)) }
                        result
                    } else {
                        val result = mutableListOf<FeedEntry>()
                        val publicLives = activeLiveStreams.filter { it.isActive && it.isPublicPlatformLive() }
                        var liveIdx = 0
                        visibleVideos.forEachIndexed { index, video ->
                            result.add(FeedEntry.Video(video))
                            if ((index + 1) % 3 == 0 && liveIdx < publicLives.size) {
                                result.add(FeedEntry.Live(publicLives[liveIdx]))
                                liveIdx++
                            }
                        }
                        if (result.none { it is FeedEntry.Live } && publicLives.isNotEmpty()) {
                            result.add(0, FeedEntry.Live(publicLives.first()))
                        }
                        result
                    }
                }

                LaunchedEffect(pendingSharedWatchTarget, selectedTab) {
                    if (pendingSharedWatchTarget != null && selectedTab != 0) {
                        selectedTab = 0
                    }
                }

                if (feedEntries.isEmpty()) {
                    VyoraEmptyState(
                        iconKind = VyoraThemeIconKind.VIDEO_CLIP,
                        title = vString(R.string.empty_feed_title),
                        subtitle = vString(R.string.empty_feed_subtitle),
                        actionLabel = vString(R.string.studio_record_video),
                        onAction = onOpenCreate,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    val pagerState = rememberPagerState(pageCount = { feedEntries.size })

                    LaunchedEffect(pendingSharedWatchTarget, feedEntries, selectedTab) {
                        val target = pendingSharedWatchTarget ?: return@LaunchedEffect
                        if (selectedTab != 0) {
                            selectedTab = 0
                            return@LaunchedEffect
                        }
                        val targetCleanUrl = target.videoUrl.substringBefore('?').trim()
                        val idx = feedEntries.indexOfFirst { entry ->
                            entry is FeedEntry.Video && (
                                (target.videoId.isNotBlank() && entry.post.id == target.videoId) ||
                                (target.videoUrl.isNotBlank() && entry.post.videoUrl == target.videoUrl) ||
                                (targetCleanUrl.isNotBlank() && entry.post.videoUrl.substringBefore('?').trim() == targetCleanUrl) ||
                                (target.title.isNotBlank() && entry.post.caption == target.title)
                            )
                        }
                        if (idx >= 0) {
                            pagerState.scrollToPage(idx)
                            viewModel.consumePendingSharedWatchTarget()
                        } else if (feedEntries.isNotEmpty()) {
                            viewModel.consumePendingSharedWatchTarget()
                        }
                    }

                    LaunchedEffect(pagerState.currentPage, feedEntries, isScreenActive) {
                        val currentEntry = feedEntries.getOrNull(pagerState.currentPage)
                        if (currentEntry is FeedEntry.Video && isScreenActive) {
                            val currentVideo = currentEntry.post
                            if (lastSwipedTrackedId.isNotEmpty() && lastSwipedTrackedId != currentVideo.id) {
                                viewModel.onFeedVideoSwiped()
                            }
                            lastSwipedTrackedId = currentVideo.id
                            currentFocusedVideoId = currentVideo.id
                            playerPool.pauseAllExcept(currentVideo.id)
                            viewModel.recordView(currentVideo.id)
                            val nextVideo = (feedEntries.getOrNull(pagerState.currentPage + 1) as? FeedEntry.Video)?.post
                            if (nextVideo != null) {
                                playerPool.prewarmNextPlayer(nextVideo.id, nextVideo.videoUrl)
                            }
                            val upcomingUrls = listOfNotNull(
                                (feedEntries.getOrNull(pagerState.currentPage + 1) as? FeedEntry.Video)?.post?.videoUrl,
                                (feedEntries.getOrNull(pagerState.currentPage + 2) as? FeedEntry.Video)?.post?.videoUrl
                            )
                            if (upcomingUrls.isNotEmpty()) {
                                playerPool.prefetchUrls(upcomingUrls)
                            }
                            listOfNotNull(
                                (feedEntries.getOrNull(pagerState.currentPage + 1) as? FeedEntry.Video)?.post?.thumbnailUrl,
                                (feedEntries.getOrNull(pagerState.currentPage + 2) as? FeedEntry.Video)?.post?.thumbnailUrl
                            ).filter { it.isNotBlank() }.forEach { thumbUrl ->
                                imageLoader.enqueue(ImageRequest.Builder(context).data(thumbUrl).build())
                            }
                        } else {
                            currentFocusedVideoId = ""
                            isCurrentVideoActivelyPlaying = false
                            playerPool.pauseAll()
                        }
                    }

                    VerticalPager(
                        state = pagerState,
                        key = { pageIndex ->
                            when (val item = feedEntries.getOrNull(pageIndex)) {
                                is FeedEntry.Video -> "vid_${item.post.id}"
                                is FeedEntry.Live -> "live_${item.stream.id}"
                                null -> pageIndex
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("video_vertical_pager"),
                        beyondViewportPageCount = 1
                    ) { pageIndex ->
                        when (val entry = feedEntries.getOrNull(pageIndex)) {
                            is FeedEntry.Video -> {
                                val video = entry.post
                                val isPageFocused = isScreenActive && pagerState.currentPage == pageIndex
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
                                    onFocusedPlaybackChanged = { active ->
                                        if (isPageFocused) {
                                            isCurrentVideoActivelyPlaying = active
                                        }
                                    },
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
                                    onCreatorAvatarClick = { avatarChoiceTargetVideo = video },
                                    onOpenProfile = { onOpenUserProfile(video.userId) },
                                    onOpenSound = { onOpenSoundDetail(video.soundId, video.soundTitle, video.id) },
                                    onReport = { reportTargetVideo = video }
                                )
                            }
                            is FeedEntry.Live -> {
                                EmbeddedLiveFeedItem(
                                    stream = entry.stream,
                                    isFocused = isScreenActive && pagerState.currentPage == pageIndex,
                                    onEnterLive = { onOpenLiveStream(entry.stream.id) }
                                )
                            }
                            null -> {}
                        }
                    }
                }
            }
        }

        // Top Floating Bar (StoriesStrip intentionally removed from main feed to maximize video space)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onOpenLiveLobby,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("top_live_button")
                ) {
                    VyoraThemeIcon(
                        kind = VyoraThemeIconKind.LIVE,
                        contentDescription = vString(R.string.tab_live),
                        size = 25.dp,
                        isSelected = true,
                        tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.tertiary else null
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    FeedTopTab(
                        label = vString(R.string.tab_following),
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        tag = "tab_following"
                    )
                    FeedTopTab(
                        label = vString(R.string.tab_for_you),
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        tag = "tab_for_you"
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("top_notifications_button")
                    ) {
                        BadgedBox(badge = {
                            if (unreadCount > 0) {
                                Badge(containerColor = tokens.tertiary) { Text("$unreadCount", color = tokens.onTertiary) }
                            }
                        }) {
                            VyoraThemeIcon(
                                kind = VyoraThemeIconKind.NOTIFICATIONS,
                                contentDescription = vString(R.string.notifications_title),
                                size = 24.dp,
                                tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) Color.White else null
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("top_explore_button")
                    ) {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.EXPLORE,
                            contentDescription = vString(R.string.explore_tab_label),
                            size = 24.dp,
                            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.secondary else null
                        )
                    }
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("top_search_button")
                    ) {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.SEARCH,
                            contentDescription = vString(R.string.search_hint),
                            size = 24.dp,
                            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) Color.White else null
                        )
                    }
                }
            }
        }
        // Floating Watch Earnings Wheel (controlled by Admin ON/OFF toggle)
        AnimatedVisibility(
            visible = adminSettings.watchWheelEnabled && watchWheelState.enabled,
            enter = fadeIn() + scaleIn(spring()),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = 66.dp, start = 14.dp)
        ) {
            WatchEarningsWheelBadge(
                state = watchWheelState,
                onClick = { showWatchWheelDialog = true }
            )
        }
    }

    if (showWatchWheelDialog) {
        WatchEarningsWheelDialog(
            state = watchWheelState,
            walletPoints = wallet?.points ?: 0L,
            onDismiss = { showWatchWheelDialog = false },
            onOpenWallet = onOpenWallet
        )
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
            },
            onHideVideo = {
                viewModel.hideVideo(target.id)
                viewModel.showToast(context.getString(R.string.hide_video_opt))
            },
            onBlockUser = {
                viewModel.toggleBlockUser(target.userId)
                viewModel.showToast(context.getString(R.string.block_user))
            }
        )
    }

    if (avatarChoiceTargetVideo != null) {
        val target = avatarChoiceTargetVideo!!
        val userStories = storiesForUser(activeStories, target.userId)
        UserAvatarChoiceSheet(
            displayName = target.creatorUsername,
            username = target.creatorUsername,
            avatarUrl = target.creatorAvatarUrl,
            isVerified = target.userId in verifiedUserIds,
            userStories = userStories,
            showOpenProfileOption = true,
            onViewPhoto = { photoPreviewTargetVideo = target },
            onViewStory = {
                if (userStories.isNotEmpty()) {
                    activeUserStories = userStories
                } else {
                    viewModel.showToast(context.getString(R.string.avatar_choice_no_story))
                }
            },
            onOpenProfile = { onOpenUserProfile(target.userId) },
            onDismiss = { avatarChoiceTargetVideo = null }
        )
    }

    if (photoPreviewTargetVideo != null) {
        val target = photoPreviewTargetVideo!!
        ProfilePhotoPreviewDialog(
            displayName = target.creatorUsername,
            username = target.creatorUsername,
            avatarUrl = target.creatorAvatarUrl,
            isVerified = target.userId in verifiedUserIds,
            onDismiss = { photoPreviewTargetVideo = null }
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
private fun FeedTopTab(label: String, selected: Boolean, onClick: () -> Unit, tag: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) VyoraTheme.tokens.secondary else Color.Transparent)
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun VideoFeedItem(
    video: VideoPost,
    playerPool: VyoraPlayerPool,
    isFocused: Boolean,
    isOwnVideo: Boolean,
    isFollowing: Boolean,
    isBookmarked: Boolean,
    isLiked: Boolean,
    isReposted: Boolean = false,
    isCreatorVerified: Boolean = false,
    hasCreatorActiveStory: Boolean = false,
    safetyFilterEnabled: Boolean = false,
    allowSwimwearMode: Boolean = true,
    isDownloading: Boolean = false,
    downloadProgress: Int? = null,
    onFocusedPlaybackChanged: (Boolean) -> Unit,
    onToggleLike: (likeOnly: Boolean) -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleRepost: () -> Unit = {},
    onStartDuet: () -> Unit = {},
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onDownload: (() -> Unit)? = null,
    onFollowCreator: () -> Unit,
    onCreatorAvatarClick: (() -> Unit)? = null,
    onOpenProfile: () -> Unit,
    onOpenSound: () -> Unit,
    onReport: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val haptic = LocalHapticFeedback.current
    var playerViewRef by remember(video.id) { mutableStateOf<PlayerView?>(null) }
    var player by remember(video.id, video.videoUrl) {
        mutableStateOf(playerPool.getOrPreparePlayer(video.id, video.videoUrl))
    }
    var isManuallyPaused by remember(video.id) { mutableStateOf(false) }
    var isSpeedBoosted by remember(video.id) { mutableStateOf(false) }
    var currentPositionMs by remember(video.id) { mutableLongStateOf(0L) }
    var durationMs by remember(video.id, video.videoUrl) {
        mutableLongStateOf((video.durationSec.coerceAtLeast(0L)) * 1000L)
    }
    var isScrubbing by remember(video.id) { mutableStateOf(false) }
    var scrubPositionMs by remember(video.id) { mutableLongStateOf(0L) }
    var isFirstFrameRendered by remember(video.id, video.videoUrl) { mutableStateOf(false) }
    var isBuffering by remember(video.id, video.videoUrl) { mutableStateOf(true) }
    var isExoPlaying by remember(video.id, video.videoUrl) { mutableStateOf(false) }
    var hasPlaybackError by remember(video.id, video.videoUrl) { mutableStateOf(false) }
    var retryAttempts by remember(video.id, video.videoUrl) { mutableIntStateOf(0) }
    var showHeartBurst by remember(video.id) { mutableStateOf(false) }
    var showVideoActionsSheet by remember(video.id) { mutableStateOf(false) }
    val currentIsLiked by rememberUpdatedState(isLiked)
    val currentOnToggleLike by rememberUpdatedState(onToggleLike)

    KeepScreenOnEffect(enabled = isFocused && (!isManuallyPaused || isSpeedBoosted) && !hasPlaybackError && (isExoPlaying || isBuffering))

    LaunchedEffect(isFocused, isManuallyPaused, isSpeedBoosted, video.id, video.videoUrl) {
        if (isFocused) {
            if (!playerPool.isPlayerAlive(video.id, player)) {
                isFirstFrameRendered = false
                hasPlaybackError = false
                isBuffering = true
                player = playerPool.getOrPreparePlayer(video.id, video.videoUrl)
            }
            if (player.playbackState == Player.STATE_IDLE && video.videoUrl.isNotBlank()) {
                player.prepare()
            }
            player.setPlaybackSpeed(if (isSpeedBoosted) 2.0f else 1.0f)
            val shouldPlay = !isManuallyPaused || isSpeedBoosted
            player.playWhenReady = shouldPlay
            onFocusedPlaybackChanged(shouldPlay && !hasPlaybackError)
        } else {
            isSpeedBoosted = false
            isScrubbing = false
            if (playerPool.isPlayerAlive(video.id, player)) {
                player.setPlaybackSpeed(1.0f)
                player.playWhenReady = false
                player.pause()
            }
        }
    }

    LaunchedEffect(player, isFocused, isScrubbing, video.id) {
        if (!isFocused) return@LaunchedEffect
        while (isFocused) {
            if (playerPool.isPlayerAlive(video.id, player)) {
                val actualDuration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                if (actualDuration != null) {
                    durationMs = actualDuration
                }
                if (!isScrubbing) {
                    currentPositionMs = player.currentPosition.coerceAtLeast(0L)
                }
            }
            delay(150L)
        }
    }

    DisposableEffect(player, isFocused) {
        val currentPlayer = player
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameRendered = true
                isBuffering = false
                hasPlaybackError = false
                retryAttempts = 0
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isExoPlaying = isPlaying
                if (isPlaying) {
                    isFirstFrameRendered = true
                    isBuffering = false
                    hasPlaybackError = false
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        isBuffering = true
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                        hasPlaybackError = false
                        val actualDuration = currentPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                        if (actualDuration != null) {
                            durationMs = actualDuration
                        }
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                    }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                isSpeedBoosted = false
                if (retryAttempts < 2 && video.videoUrl.isNotBlank()) {
                    retryAttempts += 1
                    isFirstFrameRendered = false
                    isBuffering = true
                    player = playerPool.recoverFromPlaybackError(
                        videoId = video.id,
                        videoUrl = video.videoUrl,
                        player = currentPlayer,
                        error = error
                    )
                    player.setPlaybackSpeed(1.0f)
                    player.playWhenReady = isFocused && !isManuallyPaused
                } else {
                    hasPlaybackError = true
                }
            }
        }
        currentPlayer.addListener(listener)
        onDispose {
            currentPlayer.removeListener(listener)
            if (playerPool.isPlayerAlive(video.id, currentPlayer)) {
                runCatching { currentPlayer.setPlaybackSpeed(1.0f) }
            }
        }
    }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(750)
            showHeartBurst = false
        }
    }

    val seekByOffset: (Long) -> Unit = { deltaMs ->
        if (playerPool.isPlayerAlive(video.id, player) && !hasPlaybackError) {
            val actualDuration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
            val basePos = player.currentPosition.coerceAtLeast(0L)
            val targetPos = if (actualDuration > 0L) {
                (basePos + deltaMs).coerceIn(0L, actualDuration)
            } else {
                (basePos + deltaMs).coerceAtLeast(0L)
            }
            player.seekTo(targetPos)
            currentPositionMs = targetPos
        }
    }

    val discRotation by rememberInfiniteTransition(label = "disc").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing), RepeatMode.Restart),
        label = "disc_angle"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(video.id) {
                detectTapGestures(
                    onPress = {
                        try {
                            tryAwaitRelease()
                        } finally {
                            if (isSpeedBoosted) {
                                isSpeedBoosted = false
                            }
                        }
                    },
                    onLongPress = {
                        if (isFocused && !hasPlaybackError) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isSpeedBoosted = true
                        }
                    },
                    onTap = { isManuallyPaused = !isManuallyPaused },
                    onDoubleTap = {
                        showHeartBurst = true
                        if (!currentIsLiked) {
                            currentOnToggleLike(true)
                        }
                    }
                )
            }
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as PlayerView).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setKeepContentOnPlayerReset(false)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    this.player = player
                }.also { playerViewRef = it }
            },
            update = { view ->
                playerViewRef = view
                if (view.player !== player) {
                    view.player = player
                }
            },
            onRelease = { view ->
                view.player = null
                if (playerViewRef === view) {
                    playerViewRef = null
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Cover thumbnail shown until first video frame renders (prevents black screen!)
        if ((!isFirstFrameRendered || hasPlaybackError) && video.thumbnailUrl.isNotBlank()) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Sensitive Content Visual Filter (covers exposed chest/groin/buttocks while allowing swimwear)
        ContentSafetyShieldOverlay(
            enabled = safetyFilterEnabled && !hasPlaybackError,
            allowSwimwearMode = allowSwimwearMode,
            videoId = video.id,
            isFocused = isFocused,
            playerView = playerViewRef,
            modifier = Modifier.fillMaxSize()
        )

        // Bottom cinema gradient scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
        )

        // Smooth buffering spinner while loading/rebuffering focused stream
        if (isFocused && isBuffering && !hasPlaybackError && !isManuallyPaused) {
            CircularProgressIndicator(
                color = tokens.secondary,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .testTag("video_buffering_indicator_${video.id}")
            )
        }

        // Tap-to-retry pill if network/decoder failed after auto-retry
        if (hasPlaybackError) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .clickable {
                        retryAttempts = 0
                        hasPlaybackError = false
                        isFirstFrameRendered = false
                        isBuffering = true
                        player = playerPool.getOrPreparePlayer(video.id, video.videoUrl)
                        player.prepare()
                        player.playWhenReady = isFocused && !isManuallyPaused
                    }
                    .testTag("video_retry_pill_${video.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = tokens.secondary, modifier = Modifier.size(20.dp))
                    Text(
                        text = vString(R.string.video_playback_error_retry),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }

        // 2x Playback Speed Badge while holding screen
        AnimatedVisibility(
            visible = isSpeedBoosted && isFocused && !hasPlaybackError,
            enter = fadeIn() + scaleIn(spring()),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 68.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, tokens.secondary.copy(alpha = 0.7f)),
                modifier = Modifier.testTag("video_speed_2x_badge_${video.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FastForward,
                        contentDescription = null,
                        tint = tokens.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = vString(R.string.video_speed_2x_badge),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Play / Pause + Quick -10s / +10s Seek Controls
        AnimatedVisibility(
            visible = isManuallyPaused && !hasPlaybackError && !isSpeedBoosted,
            enter = fadeIn() + scaleIn(spring()),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { seekByOffset(-10_000L) }
                            .testTag("video_rewind_10s_${video.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Replay10,
                                contentDescription = vString(R.string.video_rewind_10s),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = vString(R.string.video_rewind_10s),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier
                            .size(72.dp)
                            .clickable { isManuallyPaused = false }
                            .testTag("video_play_resume_${video.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Paused",
                                tint = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { seekByOffset(10_000L) }
                            .testTag("video_forward_10s_${video.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Forward10,
                                contentDescription = vString(R.string.video_forward_10s),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = vString(R.string.video_forward_10s),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        }

        // Double-Tap Heart Burst
        AnimatedVisibility(
            visible = showHeartBurst,
            enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = tokens.tertiary,
                modifier = Modifier.size(104.dp)
            )
        }

        // Right/End Interaction Rail (compact spacing & merged Duet + Report tab)
        VideoActionRail(
            video = video,
            isOwnVideo = isOwnVideo,
            isFollowing = isFollowing,
            isBookmarked = isBookmarked,
            isLiked = isLiked,
            isReposted = isReposted,
            hasCreatorActiveStory = hasCreatorActiveStory,
            isDownloading = isDownloading,
            downloadProgress = downloadProgress,
            discRotation = if (isFocused && !isManuallyPaused) discRotation else 0f,
            onCreatorClick = { (onCreatorAvatarClick ?: onOpenProfile).invoke() },
            onFollowCreator = onFollowCreator,
            onToggleLike = { onToggleLike(false) },
            onOpenComments = onOpenComments,
            onToggleBookmark = onToggleBookmark,
            onToggleRepost = onToggleRepost,
            onShare = onShare,
            onDownload = onDownload,
            onOpenMoreActions = { showVideoActionsSheet = true },
            onOpenSound = onOpenSound,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 22.dp)
        )

        // Bottom Left/Start Metadata Overlay
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 78.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable { onOpenProfile() }
                ) {
                    Text(
                        text = "@${video.creatorUsername}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    if (isCreatorVerified) {
                        VerifiedBlueBadge(size = 16.dp)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(formatCompactCount(video.viewsCount), style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
                if (video.isLiveReplay) {
                    val badgeText = if (video.replayExpiresAtMs > 0L) {
                        val remDays = video.replayRemainingDaysCeil()
                        "${vString(R.string.live_replay_badge)} • ${vString(R.string.live_replay_days_left_suffix, remDays)}"
                    } else {
                        vString(R.string.live_replay_badge)
                    }
                    VyoraLiveBadge(
                        label = badgeText,
                        containerColor = tokens.tertiary.copy(alpha = 0.85f),
                        contentColor = tokens.onTertiary
                    )
                }
            }

            if (video.duetSourceUsername.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = tokens.secondary.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, tokens.secondary.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .clickable { onStartDuet() }
                        .testTag("duet_source_pill_${video.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Splitscreen,
                            contentDescription = null,
                            tint = tokens.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = vString(R.string.duet_with_creator_pill, video.duetSourceUsername),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (video.caption.isNotBlank()) {
                Text(
                    text = video.caption,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onOpenSound() }
            ) {
                VyoraThemeIcon(
                    kind = VyoraThemeIconKind.MUSIC,
                    contentDescription = null,
                    size = 16.dp,
                    tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.secondary else null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = video.soundTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Interactive Bottom Scrubbing Seek Bar & Live Timestamp Pill
        if (durationMs > 0L && !hasPlaybackError) {
            val activePosMs = if (isScrubbing) scrubPositionMs else currentPositionMs.coerceIn(0L, durationMs)
            val seekCd = vString(R.string.video_seek_bar_cd)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = isScrubbing || isManuallyPaused,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .padding(bottom = 2.dp)
                            .testTag("video_seek_preview_${video.id}")
                    ) {
                        Text(
                            text = "${formatVideoDurationMs(activePosMs)} / ${formatVideoDurationMs(durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Slider(
                        value = activePosMs.toFloat(),
                        onValueChange = { nextVal ->
                            isScrubbing = true
                            scrubPositionMs = nextVal.toLong().coerceIn(0L, durationMs)
                        },
                        onValueChangeFinished = {
                            val target = scrubPositionMs.coerceIn(0L, durationMs)
                            if (playerPool.isPlayerAlive(video.id, player)) {
                                player.seekTo(target)
                            }
                            currentPositionMs = target
                            isScrubbing = false
                        },
                        valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = if (isScrubbing || isManuallyPaused) Color.White else tokens.secondary,
                            activeTrackColor = tokens.secondary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = seekCd }
                            .testTag("video_seek_slider_${video.id}")
                    )
                }
            }
        }
    }

    if (showVideoActionsSheet) {
        VideoMoreActionsBottomSheet(
            videoId = video.id,
            onDuetClick = {
                showVideoActionsSheet = false
                onStartDuet()
            },
            onReportClick = {
                showVideoActionsSheet = false
                onReport()
            },
            onDismiss = { showVideoActionsSheet = false }
        )
    }
}

@Composable
internal fun VideoActionRail(
    video: VideoPost,
    isOwnVideo: Boolean,
    isFollowing: Boolean,
    isBookmarked: Boolean,
    isLiked: Boolean,
    isReposted: Boolean,
    hasCreatorActiveStory: Boolean,
    isDownloading: Boolean,
    downloadProgress: Int?,
    discRotation: Float,
    onCreatorClick: () -> Unit,
    onFollowCreator: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleRepost: () -> Unit,
    onShare: () -> Unit,
    onDownload: (() -> Unit)?,
    onOpenMoreActions: () -> Unit,
    onOpenSound: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = VyoraTheme.tokens
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(contentAlignment = Alignment.BottomCenter) {
            VyoraAvatar(
                avatarUrl = video.creatorAvatarUrl,
                name = video.creatorUsername,
                size = 42.dp,
                hasActiveStory = hasCreatorActiveStory,
                onClick = onCreatorClick
            )
            if (!isOwnVideo && !isFollowing) {
                Surface(
                    shape = CircleShape,
                    color = tokens.tertiary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onFollowCreator() }
                        .testTag("follow_badge_${video.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = vString(R.string.follow),
                            tint = tokens.onTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        ActionRailItem(
            iconKind = VyoraThemeIconKind.LIKE,
            isSelected = isLiked,
            defaultTint = if (isLiked) tokens.tertiary else Color.White,
            count = formatCompactCount(video.likesCount),
            onClick = onToggleLike,
            tag = "like_button_${video.id}"
        )

        ActionRailItem(
            iconKind = VyoraThemeIconKind.COMMENT,
            isSelected = false,
            defaultTint = Color.White,
            count = formatCompactCount(video.commentsCount),
            onClick = onOpenComments,
            tag = "comment_button_${video.id}"
        )

        ActionRailItem(
            iconKind = VyoraThemeIconKind.BOOKMARK,
            isSelected = isBookmarked,
            defaultTint = if (isBookmarked) tokens.secondary else Color.White,
            count = formatCompactCount(video.bookmarksCount),
            onClick = onToggleBookmark,
            tag = "bookmark_button_${video.id}"
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable { onToggleRepost() }
                .testTag("repost_button_${video.id}")
        ) {
            Icon(
                imageVector = Icons.Filled.Repeat,
                contentDescription = vString(R.string.repost_action_label),
                tint = if (isReposted) tokens.secondary else Color.White,
                modifier = Modifier.size(25.dp)
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = formatCompactCount(video.repostsCount),
                style = MaterialTheme.typography.labelSmall,
                color = if (isReposted) tokens.secondary else Color.White
            )
        }

        ActionRailItem(
            iconKind = VyoraThemeIconKind.SHARE,
            isSelected = false,
            defaultTint = Color.White,
            count = formatCompactCount(video.sharesCount),
            onClick = onShare,
            tag = "share_button_${video.id}"
        )

        if (onDownload != null) {
            DownloadRailItem(
                isDownloading = isDownloading,
                progressPercent = downloadProgress,
                onClick = onDownload,
                tag = "download_button_${video.id}"
            )
        }

        // Merged Duet + Report Tab
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable { onOpenMoreActions() }
                .testTag("more_actions_button_${video.id}")
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = vString(R.string.video_more_actions_label),
                tint = Color.White,
                modifier = Modifier.size(25.dp)
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = vString(R.string.video_more_actions_short),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }

        // Rotating Music Disc
        Surface(
            shape = CircleShape,
            color = tokens.surface,
            modifier = Modifier
                .size(38.dp)
                .rotate(discRotation)
                .clickable { onOpenSound() }
                .testTag("sound_disc_button_${video.id}")
        ) {
            Box(contentAlignment = Alignment.Center) {
                VyoraThemeIcon(
                    kind = VyoraThemeIconKind.MUSIC,
                    contentDescription = video.soundTitle,
                    size = 20.dp,
                    isSelected = true,
                    tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.secondary else null
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoMoreActionsBottomSheet(
    videoId: String,
    onDuetClick: () -> Unit,
    onReportClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("video_more_actions_sheet_$videoId"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = vString(R.string.video_more_actions_label),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = vString(R.string.pk_battle_close_btn)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { onDuetClick() }
                    .testTag("duet_button_$videoId")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Splitscreen,
                        contentDescription = vString(R.string.duet_action_label),
                        tint = tokens.secondary,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = vString(R.string.duet_action_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = vString(R.string.duet_action_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { onReportClick() }
                    .testTag("report_button_$videoId")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = vString(R.string.report),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = vString(R.string.report),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = vString(R.string.report_action_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ActionRailItem(
    iconKind: VyoraThemeIconKind,
    isSelected: Boolean,
    defaultTint: Color,
    count: String,
    onClick: () -> Unit,
    tag: String
) {
    val tokens = VyoraTheme.tokens
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
            .testTag(tag)
    ) {
        VyoraThemeIcon(
            kind = iconKind,
            contentDescription = null,
            size = 27.dp,
            isSelected = isSelected,
            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) defaultTint else null
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(text = count, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}

@Composable
private fun DownloadRailItem(
    isDownloading: Boolean,
    progressPercent: Int?,
    onClick: () -> Unit,
    tag: String
) {
    val tokens = VyoraTheme.tokens
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(enabled = !isDownloading) { onClick() }
            .testTag(tag)
    ) {
        if (isDownloading) {
            Box(
                modifier = Modifier.size(27.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = tokens.secondary,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = vString(R.string.download_progress_short, progressPercent ?: 0),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.secondary
            )
        } else {
            VyoraThemeIcon(
                kind = VyoraThemeIconKind.DOWNLOAD,
                contentDescription = vString(R.string.download_action_short),
                size = 27.dp,
                tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) Color.White else null
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = vString(R.string.download_action_short),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommentsBottomSheet(
    video: VideoPost,
    viewModel: VyoraAppViewModel,
    onDismiss: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val comments by viewModel.observeComments(video.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val myCommentReactions by viewModel.myCommentReactions.collectAsStateWithLifecycle()
    var commentText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<VideoComment?>(null) }
    var reportComment by remember { mutableStateOf<VideoComment?>(null) }

    LaunchedEffect(video.id, comments.map { it.id }) {
        if (comments.isNotEmpty()) {
            viewModel.syncCommentReactions(video.id, comments.map { it.id })
        }
    }

    val topLevelComments = remember(comments) {
        comments.filter { it.parentCommentId.isBlank() }
    }
    val repliesByParent = remember(comments) {
        comments.filter { it.parentCommentId.isNotBlank() }
            .groupBy { it.parentCommentId }
            .mapValues { (_, list) -> list.sortedBy { it.createdAt?.seconds ?: 0L } }
    }
    val orphanReplies = remember(comments, topLevelComments) {
        val parentIds = topLevelComments.map { it.id }.toSet()
        comments.filter { it.parentCommentId.isNotBlank() && it.parentCommentId !in parentIds }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = vString(R.string.comments_title, comments.size),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = vString(R.string.dismiss))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(topLevelComments, key = { it.id }) { item ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CommentItemRow(
                            item = item,
                            isReply = false,
                            isVerified = item.userId in verifiedUserIds,
                            selectedReaction = myCommentReactions[item.id],
                            onToggleReaction = { reaction -> viewModel.toggleCommentReaction(video.id, item, reaction) },
                            onReply = { replyTarget = item },
                            onReport = { reportComment = item }
                        )
                        val children = repliesByParent[item.id].orEmpty()
                        children.forEach { child ->
                            CommentItemRow(
                                item = child,
                                isReply = true,
                                isVerified = child.userId in verifiedUserIds,
                                selectedReaction = myCommentReactions[child.id],
                                onToggleReaction = { reaction -> viewModel.toggleCommentReaction(video.id, child, reaction) },
                                onReply = { replyTarget = item },
                                onReport = { reportComment = child }
                            )
                        }
                    }
                }
                if (orphanReplies.isNotEmpty()) {
                    items(orphanReplies, key = { "orphan_${it.id}" }) { orphan ->
                        CommentItemRow(
                            item = orphan,
                            isReply = false,
                            isVerified = orphan.userId in verifiedUserIds,
                            selectedReaction = myCommentReactions[orphan.id],
                            onToggleReaction = { reaction -> viewModel.toggleCommentReaction(video.id, orphan, reaction) },
                            onReply = { replyTarget = orphan },
                            onReport = { reportComment = orphan }
                        )
                    }
                }
            }

            if (replyTarget != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.primary.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = vString(R.string.comment_replying_to, replyTarget!!.username),
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.secondary
                        )
                        IconButton(
                            onClick = { replyTarget = null },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = vString(R.string.comment_cancel_reply),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    placeholder = {
                        Text(
                            if (replyTarget != null) vString(R.string.comment_replying_to, replyTarget!!.username)
                            else vString(R.string.comment_hint)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("comment_text_field"),
                    maxLines = 3
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (commentText.isNotBlank()) {
                            val parent = replyTarget
                            viewModel.addComment(
                                video = video,
                                text = commentText,
                                parentCommentId = parent?.parentCommentId?.ifBlank { parent.id } ?: "",
                                replyToUsername = parent?.username.orEmpty()
                            )
                            commentText = ""
                            replyTarget = null
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("send_comment_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = vString(R.string.send), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }

    if (reportComment != null) {
        val target = reportComment!!
        ReportDialog(
            onDismiss = { reportComment = null },
            onSubmit = { reason, details ->
                val taggedDetails = "[video:${video.id}] $details".trim()
                viewModel.submitReport(
                    targetType = "comment",
                    targetId = target.id,
                    reason = reason,
                    details = taggedDetails,
                    videoId = video.id,
                    targetUserId = target.userId,
                    targetUsername = target.username,
                    commentText = target.text
                )
                reportComment = null
            }
        )
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommentItemRow(
    item: VideoComment,
    isReply: Boolean,
    isVerified: Boolean = false,
    selectedReaction: CommentReactionType? = null,
    onToggleReaction: (CommentReactionType) -> Unit = {},
    onReply: () -> Unit,
    onReport: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    var showReactionTray by remember(item.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReply) 42.dp else 0.dp),
        verticalAlignment = Alignment.Top
    ) {
        VyoraAvatar(
            avatarUrl = item.avatarUrl,
            name = item.username,
            size = if (isReply) 28.dp else 36.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "@${item.username}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                if (isVerified) {
                    VerifiedBlueBadge(size = 14.dp)
                }
                if (item.replyToUsername.isNotBlank()) {
                    Text(
                        text = "-> @${item.replyToUsername}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.secondary
                    )
                }
            }
            Text(item.text, style = MaterialTheme.typography.bodyLarge)

            val activeCounts = CommentReactionType.entries.filter { item.countFor(it) > 0L }
            if (activeCounts.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    activeCounts.forEach { reactionType ->
                        val isSelected = selectedReaction == reactionType
                        val count = item.countFor(reactionType)
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) {
                                tokens.primary.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) tokens.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onToggleReaction(reactionType) }
                                .testTag("comment_reaction_chip_${reactionType.key}_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(reactionType.emoji, fontSize = 12.sp)
                                Text(
                                    text = formatCompactCount(count),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) tokens.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selectedReaction != null || showReactionTray) {
                        tokens.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    },
                    border = if (selectedReaction != null) {
                        BorderStroke(1.dp, tokens.primary.copy(alpha = 0.6f))
                    } else {
                        null
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showReactionTray = !showReactionTray }
                        .testTag("comment_react_btn_${item.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(selectedReaction?.emoji ?: "👍", fontSize = 13.sp)
                        Text(
                            text = selectedReaction?.label(isArabic) ?: vString(R.string.comment_react_btn),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selectedReaction != null) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedReaction != null) tokens.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                TextButton(
                    onClick = onReply,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("reply_comment_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = tokens.secondary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = vString(R.string.comment_reply),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.secondary
                    )
                }
            }

            AnimatedVisibility(
                visible = showReactionTray,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .testTag("comment_reaction_tray_${item.id}")
                ) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CommentReactionType.entries.forEach { reactionOption ->
                            val isSelected = selectedReaction == reactionOption
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) tokens.primary.copy(alpha = 0.22f) else Color.Transparent,
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        showReactionTray = false
                                        onToggleReaction(reactionOption)
                                    }
                                    .testTag("comment_react_opt_${reactionOption.key}_${item.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(reactionOption.emoji, fontSize = 15.sp)
                                    Text(
                                        text = reactionOption.label(isArabic),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) tokens.secondary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        IconButton(
            onClick = onReport,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("report_comment_flag_${item.id}")
        ) {
            Surface(
                shape = CircleShape,
                color = tokens.tertiary.copy(alpha = 0.14f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = vString(R.string.report_comment_flag_cd),
                        tint = tokens.tertiary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareAndDownloadBottomSheet(
    video: VideoPost,
    soundExtractionProgress: Int? = null,
    isPublishingStory: Boolean = false,
    isReposted: Boolean = false,
    onToggleRepost: (() -> Unit)? = null,
    onStartDuet: (() -> Unit)? = null,
    onShareToStory: (() -> Unit)? = null,
    onShareLink: () -> Unit,
    onExtractSoundAndStartTrend: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    var showExtractTitleDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = vString(R.string.share_video),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            if (onToggleRepost != null || onStartDuet != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onToggleRepost != null) {
                        Button(
                            onClick = onToggleRepost,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isReposted) tokens.secondary else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (isReposted) tokens.onSecondary else MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("repost_sheet_option_button")
                        ) {
                            Icon(Icons.Filled.Repeat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = vString(if (isReposted) R.string.reposted_badge_label else R.string.repost_action_label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (onStartDuet != null) {
                        OutlinedButton(
                            onClick = onStartDuet,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("duet_sheet_option_button")
                        ) {
                            Icon(Icons.Filled.Splitscreen, contentDescription = null, tint = tokens.secondary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = vString(R.string.duet_action_label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (onShareToStory != null) {
                Button(
                    onClick = onShareToStory,
                    enabled = !isPublishingStory,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.tertiary,
                        contentColor = tokens.onTertiary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("share_story_option_button")
                ) {
                    if (isPublishingStory) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = tokens.onTertiary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(vString(R.string.share_story_loading), color = tokens.onTertiary)
                    } else {
                        Icon(Icons.Filled.AutoStories, contentDescription = null, tint = tokens.onTertiary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(vString(R.string.share_to_vyora_story), color = tokens.onTertiary)
                    }
                }
            }

            OutlinedButton(
                onClick = onShareLink,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("share_link_option_button")
            ) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text(vString(R.string.share_video))
            }

            if (onExtractSoundAndStartTrend != null) {
                OutlinedButton(
                    onClick = { showExtractTitleDialog = true },
                    enabled = soundExtractionProgress == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("extract_sound_trend_button")
                ) {
                    if (soundExtractionProgress != null) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = tokens.secondary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(vString(R.string.extracting_sound_progress, soundExtractionProgress), color = tokens.secondary)
                    } else {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = tokens.secondary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(vString(R.string.extract_sound_btn))
                    }
                }

                if (soundExtractionProgress != null) {
                    LinearProgressIndicator(
                        progress = { (soundExtractionProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = tokens.secondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showExtractTitleDialog && onExtractSoundAndStartTrend != null) {
        val suggestedName = video.soundTitle.takeIf { it.isNotBlank() && it != "Original Sound" }
            ?: "@${video.creatorUsername.ifBlank { "vyora" }} - Trend"
        var trendName by remember(video.id) { mutableStateOf(suggestedName) }
        AlertDialog(
            onDismissRequest = { showExtractTitleDialog = false },
            title = { Text(vString(R.string.extract_sound_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = trendName,
                    onValueChange = { trendName = it },
                    label = { Text(vString(R.string.extract_sound_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("extract_sound_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExtractTitleDialog = false
                        onExtractSoundAndStartTrend(trendName.trim())
                    },
                    modifier = Modifier.testTag("confirm_extract_sound_button")
                ) {
                    Text(vString(R.string.extract_sound_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showExtractTitleDialog = false }) {
                    Text(vString(R.string.dismiss))
                }
            }
        )
    }
}

@Composable
fun EmbeddedLiveFeedItem(
    stream: LiveStream,
    isFocused: Boolean,
    onEnterLive: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F172A),
                        Color(0xFF1E1B4B),
                        Color(0xFF020617)
                    )
                )
            )
            .clickable { onEnterLive() }
            .testTag("embedded_live_item_${stream.id}")
    ) {
        // Decorative radial glow
        Box(
            modifier = Modifier
                .size(280.dp)
                .align(Alignment.Center)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE11D48).copy(alpha = 0.35f),
                            Color(0xFFF59E0B).copy(alpha = 0.15f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        // Top-left live badge
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = 70.dp, start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = Color(0xFFE11D48),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FiberManualRecord,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = "LIVE بث مباشر",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Surface(
                color = Color.Black.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${stream.viewerCount}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        // Center Content: Host Avatar with pulsating live ring, name, title, and CTA
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            VyoraAvatar(
                avatarUrl = stream.hostAvatarUrl,
                name = stream.hostUsername,
                size = 96.dp,
                isLive = true
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "@${stream.hostUsername.ifBlank { "Creator" }}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (stream.title.isNotBlank()) {
                    Text(
                        text = stream.title,
                        color = Color.LightGray,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }

            Button(
                onClick = onEnterLive,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFE11D48),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .padding(top = 12.dp)
                    .height(48.dp)
                    .testTag("enter_live_stream_btn")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "انضم الآن إلى البث المباشر",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}
