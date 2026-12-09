package com.example.ui.discover

import android.content.Intent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.InterestCatalog
import com.example.data.model.UserProfile
import com.example.data.model.UserStory
import com.example.data.model.VideoPost
import com.example.media.VyoraPlayerPool
import com.example.media.formatCompactCount
import com.example.util.VideoShareLinkBuilder
import com.example.ui.FeedInteractionReducer
import com.example.ui.UiState
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.AdBannerCard
import com.example.ui.components.InterestsPickerBottomSheet
import com.example.ui.components.KeepScreenOnEffect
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
import kotlin.math.absoluteValue

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverSearchScreen(
    viewModel: VyoraAppViewModel,
    isInterstitialShowing: Boolean = false,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onOpenSoundDetail: (String, String, String) -> Unit,
    onOpenCreate: () -> Unit = {}
) {
    val feedState by viewModel.feedVideos.collectAsStateWithLifecycle()
    val users by viewModel.activeUsers.collectAsStateWithLifecycle()
    val blockedIds by viewModel.blockedIds.collectAsStateWithLifecycle()
    val hashtags by viewModel.hashtags.collectAsStateWithLifecycle()
    val sounds by viewModel.sounds.collectAsStateWithLifecycle()
    val trendingSongs by viewModel.trendingSongs.collectAsStateWithLifecycle()
    val cloudAudioTracks by viewModel.cloudAudioTracks.collectAsStateWithLifecycle()
    val profile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val activeAds by viewModel.activeAds.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val activeStories by viewModel.activeStories.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var query by remember { mutableStateOf("") }
    // 0 = All, 1 = Trending, 2 = Newest, 3 = Trend Sounds, 4 = Interests, 5 = Live Replays
    var selectedCategory by remember { mutableIntStateOf(0) }
    var showInterestsSheet by remember { mutableStateOf(false) }
    var exploreReelVideoIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var exploreReelSelectedVideoId by remember { mutableStateOf<String?>(null) }
    var avatarChoiceTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var photoPreviewTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var activeUserStories by remember { mutableStateOf<List<UserStory>>(emptyList()) }

    val bannerAd = remember(activeAds, adminSettings.adsEnabled) {
        if (!adminSettings.adsEnabled) null
        else {
            val nowMs = System.currentTimeMillis()
            val eligible = activeAds.filter { it.adType == "banner" && it.isEligibleToShow(nowMs) }
            if (eligible.isNotEmpty()) eligible.random() else null
        }
    }

    val allVideos = remember(feedState, blockedIds) {
        ((feedState as? UiState.Success)?.data ?: emptyList()).filter { it.userId !in blockedIds }
    }
    val userInterests = profile?.interests ?: emptyList()
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl

    val combinedTrends = remember(trendingSongs, cloudAudioTracks) {
        val curated = trendingSongs.filter { it.isActive }.map { it.toSoundTrack() }
        val extra = cloudAudioTracks.filter { c -> curated.none { it.id == c.id } }
        curated + extra
    }

    val spotlightVideos = remember(allVideos) {
        allVideos
            .sortedByDescending { it.viewsCount + it.likesCount * 3L + it.sharesCount * 4L }
            .take(8)
    }

    val filteredVideos = remember(allVideos, query, selectedCategory, userInterests) {
        val nowMs = System.currentTimeMillis()
        val nonExpired = allVideos.filter { !it.isReplayExpired(nowMs) }
        val q = query.trim().lowercase()
        val matching = if (q.isEmpty()) nonExpired else {
            nonExpired.filter {
                it.caption.lowercase().contains(q) ||
                    it.creatorUsername.lowercase().contains(q) ||
                    it.soundTitle.lowercase().contains(q) ||
                    it.hashtags.any { tag -> tag.contains(q.removePrefix("#")) }
            }
        }
        when (selectedCategory) {
            1 -> matching.sortedByDescending { it.viewsCount + it.likesCount * 2L }
            2 -> matching // newest first
            3 -> matching.filter { it.soundTitle.isNotBlank() && it.soundTitle != "Original Sound" }
                .ifEmpty { matching }
            4 -> matching.filter { v ->
                InterestCatalog.matchesVideo(userInterests, v.caption, v.hashtags, v.category)
            }
                .sortedByDescending { v ->
                    com.example.ui.feed.FeedRecommendationEngine.computeTrendScore(v)
                }
            5 -> matching.filter { it.isLiveReplay }
            else -> matching
        }
    }

    val filteredUsers = remember(users, query, blockedIds) {
        val q = query.trim().lowercase().removePrefix("@")
        val eligible = users.filter { it.userId !in blockedIds }
        if (q.isEmpty()) eligible.take(10) else eligible.filter {
            it.username.lowercase().contains(q) || it.displayName.lowercase().contains(q)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.EXPLORE,
                            contentDescription = null,
                            size = 24.dp,
                            isSelected = true,
                            tintOverride = if (VyoraTheme.tokens.id == AppThemeCatalog.THEME_DEFAULT) VyoraTheme.tokens.secondary else null
                        )
                        Text(vString(R.string.explore_tab_label), fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            if (bannerAd != null && exploreReelSelectedVideoId == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    AdBannerCard(
                        ad = bannerAd,
                        onImpression = { viewModel.recordAdImpression(it) },
                        onClick = { viewModel.recordAdClick(it.id) }
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .animateContentSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.SEARCH,
                            contentDescription = null,
                            size = 22.dp,
                            tintOverride = if (VyoraTheme.tokens.id == AppThemeCatalog.THEME_DEFAULT) MaterialTheme.colorScheme.onSurfaceVariant else null
                        )
                    },
                    placeholder = { Text(vString(R.string.search_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discover_search_input")
                )
            }

            if (spotlightVideos.isNotEmpty() && query.isBlank()) {
                item {
                    ExploreMotionSpotlight(
                        videos = spotlightVideos,
                        isActive = (exploreReelSelectedVideoId == null) && !isInterstitialShowing,
                        onOpenReelAt = { index ->
                            exploreReelVideoIds = spotlightVideos.map { it.id }
                            exploreReelSelectedVideoId = spotlightVideos.getOrNull(index)?.id
                        }
                    )
                }
            }

            item {
                val categories = listOf(
                    0 to R.string.explore_category_all,
                    1 to R.string.explore_category_trending,
                    2 to R.string.explore_category_latest,
                    3 to R.string.explore_category_sounds,
                    4 to R.string.explore_category_interests,
                    5 to R.string.explore_category_live_replays
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("explore_categories_row")
                ) {
                    items(categories, key = { it.first }) { (catId, labelRes) ->
                        FilterChip(
                            selected = selectedCategory == catId,
                            onClick = { selectedCategory = catId },
                            label = { Text(vString(labelRes)) },
                            modifier = Modifier.testTag("explore_cat_chip_$catId")
                        )
                    }
                }
            }

            if (selectedCategory == 4) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            AssistChip(
                                onClick = { showInterestsSheet = true },
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(vString(R.string.interests_edit_btn)) },
                                modifier = Modifier.testTag("discover_edit_interests_btn")
                            )
                        }
                        items(userInterests) { interestId ->
                            AssistChip(
                                onClick = { showInterestsSheet = true },
                                label = { Text(InterestCatalog.resolveLabel(interestId, isArabic)) }
                            )
                        }
                    }
                }
            }

            if (hashtags.isNotEmpty()) {
                item {
                    Text(vString(R.string.trending_hashtags), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(hashtags, key = { it.id }) { tag ->
                            AssistChip(
                                onClick = { query = "#${tag.tag}" },
                                leadingIcon = { Icon(Icons.Filled.Tag, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("${tag.tag} (${tag.videosCount})") }
                            )
                        }
                    }
                }
            }

            if (combinedTrends.isNotEmpty()) {
                item {
                    Text(vString(R.string.trending_songs_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(combinedTrends.take(15).withIndex().toList(), key = { it.value.id }) { (idx, song) ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = VyoraTheme.tokens.primary.copy(alpha = 0.22f),
                                modifier = Modifier
                                    .width(190.dp)
                                    .clickable { onOpenSoundDetail(song.id, song.title, "") }
                                    .testTag("discover_trending_song_${song.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${idx + 1}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = VyoraTheme.tokens.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(song.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(song.artist, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (filteredUsers.isNotEmpty()) {
                item {
                    Text(vString(R.string.suggestions_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(filteredUsers, key = { it.userId }) { user ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .width(120.dp)
                                    .clickable { onOpenUserProfile(user.userId) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    val uid = user.resolvedUserId()
                                    VyoraAvatar(
                                        avatarUrl = user.avatarUrl,
                                        name = user.displayName,
                                        size = 52.dp,
                                        hasActiveStory = userHasActiveStories(activeStories, uid),
                                        onClick = { avatarChoiceTargetUser = user }
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = user.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (user.isVerified) {
                                            VerifiedBlueBadge(size = 14.dp)
                                        }
                                    }
                                    Text("@${user.username}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            if (sounds.isNotEmpty()) {
                item {
                    Text(vString(R.string.sounds_library), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(sounds, key = { it.id }) { sound ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .clickable { onOpenSoundDetail(sound.id, sound.title, "") }
                                    .testTag("discover_sound_${sound.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VyoraThemeIcon(
                                        kind = VyoraThemeIconKind.MUSIC,
                                        contentDescription = null,
                                        size = 24.dp,
                                        tintOverride = if (VyoraTheme.tokens.id == AppThemeCatalog.THEME_DEFAULT) VyoraTheme.tokens.secondary else null
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(sound.title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                        Text("${sound.usesCount} videos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (filteredVideos.isEmpty()) {
                item {
                    VyoraEmptyState(
                        iconKind = VyoraThemeIconKind.SEARCH,
                        title = vString(R.string.empty_feed_title),
                        subtitle = vString(R.string.search_hint)
                    )
                }
            } else {
                val chunked = filteredVideos.chunked(2)
                items(chunked, key = { row -> row.joinToString("_") { it.id } }) { rowVideos ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowVideos.forEach { video ->
                            DiscoverVideoTile(
                                video = video,
                                onClick = {
                                    exploreReelVideoIds = filteredVideos.map { it.id }
                                    exploreReelSelectedVideoId = video.id
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("discover_video_tile_${video.id}")
                            )
                        }
                        if (rowVideos.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showInterestsSheet) {
        InterestsPickerBottomSheet(
            initialSelection = userInterests,
            onSave = { selected ->
                viewModel.updateInterests(selected)
                showInterestsSheet = false
            },
            onDismiss = { showInterestsSheet = false }
        )
    }

    val selectedReelId = exploreReelSelectedVideoId
    if (selectedReelId != null) {
        val currentExploreVideos = remember(allVideos, exploreReelVideoIds) {
            val byId = allVideos.associateBy { it.id }
            exploreReelVideoIds.mapNotNull { byId[it] }.ifEmpty { allVideos }
        }
        if (currentExploreVideos.isNotEmpty()) {
            val resolvedStartIndex = currentExploreVideos.indexOfFirst { it.id == selectedReelId }
                .coerceAtLeast(0)
                .coerceIn(0, currentExploreVideos.lastIndex)
            key(selectedReelId) {
                ExploreReelOverlay(
                    videos = currentExploreVideos,
                    startIndex = resolvedStartIndex,
                    isInterstitialShowing = isInterstitialShowing,
                    viewModel = viewModel,
                    onOpenUserProfile = onOpenUserProfile,
                    onOpenSoundDetail = onOpenSoundDetail,
                    onOpenCreate = onOpenCreate,
                    onClose = { exploreReelSelectedVideoId = null }
                )
            }
        }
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

@OptIn(UnstableApi::class)
@Composable
private fun ExploreMotionSpotlight(
    videos: List<VideoPost>,
    isActive: Boolean,
    onOpenReelAt: (Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pagerState = rememberPagerState(pageCount = { videos.size })

    val previewPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
        }
    }
    var isSpotlightPlaying by remember { mutableStateOf(false) }

    KeepScreenOnEffect(enabled = isActive && isSpotlightPlaying)

    DisposableEffect(lifecycleOwner, previewPlayer) {
        val playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isSpotlightPlaying = isPlaying
            }
        }
        previewPlayer.addListener(playerListener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                previewPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            previewPlayer.removeListener(playerListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
            previewPlayer.release()
        }
    }

    LaunchedEffect(pagerState.settledPage, isActive, videos) {
        val focused = videos.getOrNull(pagerState.settledPage)
        if (!isActive || focused == null || focused.videoUrl.isBlank()) {
            previewPlayer.pause()
        } else {
            previewPlayer.setMediaItem(MediaItem.fromUri(focused.videoUrl))
            previewPlayer.prepare()
            previewPlayer.playWhenReady = true
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = vString(R.string.explore_spotlight_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 24.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .testTag("explore_motion_spotlight_pager")
        ) { pageIdx ->
            val video = videos[pageIdx]
            val pageOffset = ((pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction).absoluteValue
            val cardScale = (1f - (pageOffset * 0.1f)).coerceIn(0.88f, 1f)
            val cardAlpha = (1f - (pageOffset * 0.32f)).coerceIn(0.68f, 1f)
            val isSettledCard = (pagerState.settledPage == pageIdx) && isActive

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(VyoraTheme.tokens.primary.copy(alpha = 0.45f), VyoraTheme.tokens.background)))
                    .border(
                        width = if (isSettledCard) 1.5.dp else 1.dp,
                        color = if (isSettledCard) VyoraTheme.tokens.secondary else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable { onOpenReelAt(pageIdx) }
                    .testTag("explore_spotlight_card_${video.id}")
            ) {
                if (video.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.caption,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isSettledCard && video.videoUrl.isNotBlank()) {
                    AndroidView(
                        factory = { ctx ->
                            (LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as PlayerView).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                player = previewPlayer
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { view ->
                            if (view.player !== previewPlayer) {
                                view.player = previewPlayer
                            }
                        },
                        onRelease = { view -> view.player = null },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.82f))
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VyoraTheme.tokens.tertiary.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = vString(R.string.explore_trending_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = VyoraTheme.tokens.onTertiary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "@${video.creatorUsername.ifBlank { "creator" }}",
                        style = MaterialTheme.typography.labelLarge,
                        color = VyoraTheme.tokens.secondary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = video.caption.ifBlank { vString(R.string.explore_open_reel_hint) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatCompactCount(video.viewsCount)} • ${vString(R.string.explore_open_reel_hint)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExploreReelOverlay(
    videos: List<VideoPost>,
    startIndex: Int,
    isInterstitialShowing: Boolean,
    viewModel: VyoraAppViewModel,
    onOpenUserProfile: (String) -> Unit,
    onOpenSoundDetail: (String, String, String) -> Unit,
    onOpenCreate: () -> Unit,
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
    val activeStories by viewModel.activeStories.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()

    val playerPool = remember(context) { VyoraPlayerPool(context) }
    val imageLoader = remember(context) { context.imageLoader }
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { videos.size })
    var lastTrackedReelVideoId by remember { mutableStateOf("") }

    var commentTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var shareTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var reportTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var avatarChoiceTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var photoPreviewTargetVideo by remember { mutableStateOf<VideoPost?>(null) }
    var activeUserStories by remember { mutableStateOf<List<UserStory>>(emptyList()) }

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

    LaunchedEffect(pagerState.currentPage, videos, isInterstitialShowing) {
        val current = videos.getOrNull(pagerState.currentPage)
        if (current == null || isInterstitialShowing) {
            playerPool.pauseAll()
        } else {
            if (lastTrackedReelVideoId.isNotEmpty() && lastTrackedReelVideoId != current.id) {
                viewModel.onFeedVideoSwiped()
            }
            lastTrackedReelVideoId = current.id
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
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .navigationBarsPadding()
            .testTag("explore_reel_overlay")
    ) {
        VerticalPager(
            state = pagerState,
            key = { idx -> videos.getOrNull(idx)?.id ?: idx },
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { pageIndex ->
            val video = videos[pageIndex]
            val creatorHasStory = userHasActiveStories(activeStories, video.userId)
            VideoFeedItem(
                video = video,
                playerPool = playerPool,
                isFocused = (pagerState.currentPage == pageIndex) && !isInterstitialShowing,
                isOwnVideo = video.userId == viewModel.currentUserId,
                isFollowing = video.userId in followingIds,
                isBookmarked = video.id in bookmarkedIds,
                isLiked = video.id in likedVideoIds,
                isReposted = video.id in repostedIds,
                isCreatorVerified = video.userId in verifiedUserIds,
                hasCreatorActiveStory = creatorHasStory,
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
                onCreatorAvatarClick = { avatarChoiceTargetVideo = video },
                onOpenProfile = {
                    onClose()
                    onOpenUserProfile(video.userId)
                },
                onOpenSound = {
                    onClose()
                    onOpenSoundDetail(video.soundId, video.soundTitle, video.id)
                },
                onReport = { reportTargetVideo = video }
            )
        }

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
                    modifier = Modifier.testTag("close_explore_reel_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                Text(
                    text = "${vString(R.string.explore_tab_label)} • ${pagerState.currentPage + 1}/${videos.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = VyoraTheme.tokens.secondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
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

    if (avatarChoiceTargetVideo != null) {
        val target = avatarChoiceTargetVideo!!
        val userStories = storiesForUser(activeStories, target.userId)
        val matchedUser = activeUsers.firstOrNull { it.resolvedUserId() == target.userId }
        val display = matchedUser?.displayName?.ifBlank { matchedUser.username }
            ?: target.creatorUsername.ifBlank { "creator" }
        val avatarUrl = matchedUser?.avatarUrl?.ifBlank { target.creatorAvatarUrl } ?: target.creatorAvatarUrl
        UserAvatarChoiceSheet(
            displayName = display,
            username = matchedUser?.username ?: target.creatorUsername,
            avatarUrl = avatarUrl,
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
            onOpenProfile = {
                onClose()
                onOpenUserProfile(target.userId)
            },
            onDismiss = { avatarChoiceTargetVideo = null }
        )
    }

    if (photoPreviewTargetVideo != null) {
        val target = photoPreviewTargetVideo!!
        val matchedUser = activeUsers.firstOrNull { it.resolvedUserId() == target.userId }
        val display = matchedUser?.displayName?.ifBlank { matchedUser.username }
            ?: target.creatorUsername.ifBlank { "creator" }
        val avatarUrl = matchedUser?.avatarUrl?.ifBlank { target.creatorAvatarUrl } ?: target.creatorAvatarUrl
        ProfilePhotoPreviewDialog(
            displayName = display,
            username = matchedUser?.username ?: target.creatorUsername,
            avatarUrl = avatarUrl,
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
fun DiscoverVideoTile(video: VideoPost, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var entered by remember(video.id) { mutableStateOf(false) }
    LaunchedEffect(video.id) { entered = true }
    val scale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.94f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tile_scale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .aspectRatio(0.68f)
            .clip(MaterialTheme.shapes.medium)
            .background(
                Brush.linearGradient(listOf(VyoraTheme.tokens.primary.copy(alpha = 0.3f), VyoraTheme.tokens.surface))
            )
            .clickable { onClick() }
    ) {
        if (video.thumbnailUrl.isNotBlank()) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
        )
        if (video.isLiveReplay) {
            val replayBadge = if (video.replayExpiresAtMs > 0L) {
                val remDays = video.replayRemainingDaysCeil()
                "${vString(R.string.live_replay_badge)} • ${vString(R.string.live_replay_days_left_suffix, remDays)}"
            } else {
                vString(R.string.live_replay_badge)
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = VyoraTheme.tokens.tertiary.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = replayBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = VyoraTheme.tokens.onTertiary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Text(
                text = video.caption.ifBlank { "@${video.creatorUsername}" },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = VyoraTheme.tokens.secondary, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(formatCompactCount(video.viewsCount), style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundDetailScreen(
    soundId: String,
    soundTitle: String,
    sourceVideoId: String = "",
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onUseSound: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val sounds by viewModel.sounds.collectAsStateWithLifecycle()
    val trendingSongs by viewModel.trendingSongs.collectAsStateWithLifecycle()
    val cloudAudioTracks by viewModel.cloudAudioTracks.collectAsStateWithLifecycle()
    val feedState by viewModel.feedVideos.collectAsStateWithLifecycle()
    val soundExtractionProgress by viewModel.soundExtractionProgress.collectAsStateWithLifecycle()

    var explicitSourceVideo by remember(sourceVideoId) { mutableStateOf<VideoPost?>(null) }
    LaunchedEffect(sourceVideoId) {
        explicitSourceVideo = if (sourceVideoId.isNotBlank()) {
            viewModel.fetchVideoByIdCached(sourceVideoId)
        } else {
            null
        }
    }

    val resolvedSound = remember(sounds, trendingSongs, cloudAudioTracks, soundId, soundTitle, sourceVideoId) {
        FeedInteractionReducer.resolveSoundTrackForDetail(
            soundId = soundId,
            soundTitle = soundTitle,
            sourceVideoId = sourceVideoId,
            sounds = sounds,
            trendingSongs = trendingSongs,
            cloudTracks = cloudAudioTracks
        )
    }

    val combinedFeedAndSource = remember(feedState, explicitSourceVideo) {
        val list = (feedState as? UiState.Success)?.data ?: emptyList()
        val extra = explicitSourceVideo
        if (extra != null && list.none { it.id == extra.id }) listOf(extra) + list else list
    }

    val matchingVideos = remember(combinedFeedAndSource, soundId, soundTitle, sourceVideoId) {
        val cleanSoundId = soundId.trim()
        val cleanSourceId = sourceVideoId.trim()
        val cleanTitle = soundTitle.trim()
        when {
            cleanSoundId.isNotEmpty() -> combinedFeedAndSource.filter {
                it.soundId == cleanSoundId || (cleanSourceId.isNotEmpty() && it.id == cleanSourceId)
            }
            cleanSourceId.isNotEmpty() -> combinedFeedAndSource.filter {
                it.id == cleanSourceId || (
                    cleanTitle.isNotEmpty() &&
                        !cleanTitle.equals("Original Sound", ignoreCase = true) &&
                        it.soundTitle == cleanTitle
                    )
            }
            cleanTitle.isNotEmpty() -> combinedFeedAndSource.filter { it.soundTitle == cleanTitle }
            else -> emptyList()
        }
    }

    val targetExtractVideo = remember(sourceVideoId, combinedFeedAndSource, matchingVideos) {
        FeedInteractionReducer.resolveSoundDetailTargetVideo(
            sourceVideoId = sourceVideoId,
            allVideos = combinedFeedAndSource,
            matchingVideos = matchingVideos
        )
    }

    val previewAudioUrl = resolvedSound?.audioUrl.orEmpty()
    val audioPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    KeepScreenOnEffect(enabled = isPreviewPlaying && previewAudioUrl.isNotBlank())

    DisposableEffect(audioPlayer) {
        onDispose {
            audioPlayer.release()
        }
    }

    LaunchedEffect(previewAudioUrl) {
        isPreviewPlaying = false
        audioPlayer.stop()
        if (previewAudioUrl.isNotBlank()) {
            audioPlayer.setMediaItem(MediaItem.fromUri(previewAudioUrl))
            audioPlayer.prepare()
        }
    }

    val trendCount = maxOf(resolvedSound?.usesCount?.toInt() ?: 0, matchingVideos.size)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(resolvedSound?.title ?: soundTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(listOf(VyoraTheme.tokens.primary, VyoraTheme.tokens.secondary))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = VyoraTheme.tokens.onPrimary, modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(resolvedSound?.title ?: soundTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(resolvedSound?.artist ?: "VYORA Creator Audio", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = vString(R.string.sound_trend_badge, trendCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VyoraTheme.tokens.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            if (previewAudioUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        if (isPreviewPlaying) {
                                            audioPlayer.pause()
                                            isPreviewPlaying = false
                                        } else {
                                            audioPlayer.play()
                                            isPreviewPlaying = true
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("sound_preview_toggle_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isPreviewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isPreviewPlaying) vString(R.string.sound_preview_pause) else vString(R.string.sound_preview_play),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Button(
                                enabled = soundExtractionProgress == null,
                                onClick = {
                                    audioPlayer.pause()
                                    isPreviewPlaying = false
                                    if (resolvedSound != null && resolvedSound.audioUrl.isNotBlank()) {
                                        viewModel.setPreselectedStudioSound(resolvedSound)
                                        onUseSound()
                                    } else if (targetExtractVideo != null) {
                                        val desiredTitle = resolvedSound?.title?.ifBlank { soundTitle } ?: soundTitle
                                        viewModel.extractAndUseVideoSound(
                                            context = context,
                                            video = targetExtractVideo,
                                            customTitle = desiredTitle
                                        ) { extracted ->
                                            viewModel.setPreselectedStudioSound(extracted)
                                            onUseSound()
                                        }
                                    } else {
                                        onUseSound()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VyoraTheme.tokens.primary,
                                    contentColor = VyoraTheme.tokens.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .testTag("sound_join_trend_btn")
                            ) {
                                if (soundExtractionProgress != null) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = VyoraTheme.tokens.onPrimary, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(vString(R.string.extracting_sound_progress, soundExtractionProgress!!), color = VyoraTheme.tokens.onPrimary)
                                } else {
                                    Text(
                                        text = vString(R.string.sound_join_trend_btn),
                                        color = VyoraTheme.tokens.onPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val chunked = matchingVideos.chunked(2)
            items(chunked, key = { row -> row.joinToString("_") { it.id } }) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { video ->
                        DiscoverVideoTile(
                            video = video,
                            onClick = { onOpenUserProfile(video.userId) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
