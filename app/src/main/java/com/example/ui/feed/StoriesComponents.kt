package com.example.ui.feed

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.UserStory
import com.example.data.model.VideoPost
import com.example.media.DownloadedVideoResult
import com.example.media.VyoraMediaCache
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.delay

@Composable
fun StoriesStrip(
    stories: List<UserStory>,
    currentUserId: String,
    verifiedUserIds: Set<String>,
    onStoryClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (stories.isEmpty()) return

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("stories_strip"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(stories, key = { _, story -> story.id }) { index, story ->
            val isViewed = currentUserId in story.viewerIds
            val ringBrush = if (isViewed) {
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.22f)))
            } else {
                Brush.linearGradient(listOf(VyoraTheme.tokens.secondary, VyoraTheme.tokens.primary, VyoraTheme.tokens.tertiary))
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable { onStoryClick(index) }
                    .testTag("story_avatar_${story.id}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .border(2.5.dp, ringBrush, CircleShape)
                        .padding(4.dp)
                ) {
                    VyoraAvatar(
                        avatarUrl = story.avatarUrl,
                        name = story.username,
                        size = 48.dp
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "@${story.username}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = if (isViewed) 0.65f else 0.96f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (story.userId in verifiedUserIds) {
                        VerifiedBlueBadge(size = 11.dp)
                    }
                }
            }
        }
    }
}

enum class StoryPlaybackKind {
    VIDEO,
    IMAGE,
    EMPTY
}

private val STATIC_IMAGE_EXTENSIONS = setOf(
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif"
)

internal fun isLikelyStaticImageUrl(url: String): Boolean {
    val cleanPath = url.trim()
        .substringBefore('?')
        .substringBefore('#')
        .lowercase()
    if (cleanPath.isBlank()) return false
    val ext = cleanPath.substringAfterLast('.', "")
    return ext in STATIC_IMAGE_EXTENSIONS
}

internal fun resolveStoryPlaybackUrl(
    story: UserStory,
    sourceVideo: VideoPost? = null
): String {
    val rawMedia = story.mediaUrl.trim()
    val rawThumb = story.thumbnailUrl.trim()
    val fallbackVideo = sourceVideo?.videoUrl?.trim().orEmpty()
    val hasValidFallbackVideo = fallbackVideo.isNotBlank() && !isLikelyStaticImageUrl(fallbackVideo)

    return when {
        hasValidFallbackVideo && rawMedia.isBlank() -> fallbackVideo
        hasValidFallbackVideo && isLikelyStaticImageUrl(rawMedia) -> fallbackVideo
        hasValidFallbackVideo && rawThumb.isNotBlank() && rawMedia == rawThumb -> fallbackVideo
        rawMedia.isNotBlank() -> rawMedia
        else -> fallbackVideo
    }
}

internal fun resolveStoryPlaybackKind(
    story: UserStory,
    resolvedMediaUrl: String = story.mediaUrl.trim()
): StoryPlaybackKind {
    val cleanUrl = resolvedMediaUrl.trim()
    if (cleanUrl.isBlank()) {
        return if (story.thumbnailUrl.isNotBlank()) StoryPlaybackKind.IMAGE else StoryPlaybackKind.EMPTY
    }
    if (story.mediaType.equals("image", ignoreCase = true) || isLikelyStaticImageUrl(cleanUrl)) {
        return StoryPlaybackKind.IMAGE
    }
    return StoryPlaybackKind.VIDEO
}

internal fun enrichStoriesWithVideos(
    stories: List<UserStory>,
    videosById: Map<String, VideoPost>
): List<UserStory> {
    if (stories.isEmpty()) return stories
    return stories.mapNotNull { story ->
        val sourceVideo = if (story.sourceVideoId.isNotBlank()) videosById[story.sourceVideoId] else null
        val resolvedUrl = resolveStoryPlaybackUrl(story, sourceVideo)
        val hasAnyVisual = resolvedUrl.isNotBlank() || story.thumbnailUrl.isNotBlank()
        if (!hasAnyVisual) {
            null
        } else if (resolvedUrl != story.mediaUrl.trim() && resolvedUrl.isNotBlank()) {
            story.copy(
                mediaUrl = resolvedUrl,
                mediaType = if (isLikelyStaticImageUrl(resolvedUrl)) "image" else "video",
                thumbnailUrl = story.thumbnailUrl.ifBlank { sourceVideo?.thumbnailUrl.orEmpty() },
                durationSec = if (story.durationSec > 0L) story.durationSec else (sourceVideo?.durationSec ?: 15L)
            )
        } else {
            story
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun StoryViewerDialog(
    stories: List<UserStory>,
    initialIndex: Int,
    verifiedUserIds: Set<String>,
    onMarkViewed: (String) -> Unit,
    canDeleteStory: (UserStory) -> Boolean = { false },
    onDeleteStory: ((UserStory) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    if (stories.isEmpty()) return
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    var currentIndex by remember(stories) { mutableIntStateOf(initialIndex.coerceIn(0, stories.lastIndex)) }
    val currentStory = stories.getOrNull(currentIndex) ?: return

    val playbackUrl = remember(currentStory.id, currentStory.mediaUrl, currentStory.thumbnailUrl, currentStory.mediaType) {
        resolveStoryPlaybackUrl(currentStory)
    }
    val playbackKind = remember(currentStory.id, playbackUrl, currentStory.mediaType, currentStory.thumbnailUrl) {
        resolveStoryPlaybackKind(currentStory, playbackUrl)
    }
    val fallbackImageUrl = remember(currentStory.id, currentStory.thumbnailUrl, playbackUrl) {
        currentStory.thumbnailUrl.trim().ifBlank {
            if (playbackKind == StoryPlaybackKind.IMAGE) playbackUrl else ""
        }
    }

    var isVideoFrameVisible by remember(currentStory.id) { mutableStateOf(false) }
    var isStoryVideoPlaying by remember(currentStory.id) { mutableStateOf(false) }
    var isBuffering by remember(currentStory.id) { mutableStateOf(playbackKind == StoryPlaybackKind.VIDEO) }
    var hasPlaybackError by remember(currentStory.id) { mutableStateOf(false) }
    var retryAttempts by remember(currentStory.id) { mutableIntStateOf(0) }
    var retryNonce by remember(currentStory.id) { mutableIntStateOf(0) }
    var isHoldPaused by remember(currentStory.id) { mutableStateOf(false) }
    var elapsedProgress by remember(currentStory.id) { mutableFloatStateOf(0f) }
    var showDeleteConfirm by remember(currentStory.id) { mutableStateOf(false) }

    val exoPlayer = remember(appContext) {
        val cache = VyoraMediaCache.getCache(appContext)
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("VYORA-Android/1.2")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(6_000)
            .setReadTimeoutMs(12_000)
        val upstreamFactory = DefaultDataSource.Factory(appContext, httpFactory)
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_000, 15_000, 200, 500)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val renderersFactory = DefaultRenderersFactory(appContext)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
            .setLoadControl(loadControl)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_OFF
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearVideoSurface()
                exoPlayer.release()
            }
        }
    }

    DisposableEffect(exoPlayer, currentStory.id, playbackUrl, playbackKind, retryNonce) {
        onMarkViewed(currentStory.id)
        isVideoFrameVisible = false
        isStoryVideoPlaying = false
        hasPlaybackError = false
        isHoldPaused = false
        elapsedProgress = 0f
        isBuffering = (playbackKind == StoryPlaybackKind.VIDEO && playbackUrl.isNotBlank())

        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isVideoFrameVisible = true
                isBuffering = false
                hasPlaybackError = false
                retryAttempts = 0
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isStoryVideoPlaying = isPlaying
                if (isPlaying) {
                    isVideoFrameVisible = true
                    isBuffering = false
                    hasPlaybackError = false
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0 && exoPlayer.playbackState == Player.STATE_READY) {
                    isVideoFrameVisible = true
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        if (playbackKind == StoryPlaybackKind.VIDEO) {
                            isBuffering = true
                        }
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                        hasPlaybackError = false
                        if (exoPlayer.videoSize.width > 0) {
                            isVideoFrameVisible = true
                        }
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                        if (currentIndex < stories.lastIndex) {
                            currentIndex += 1
                        } else {
                            onDismiss()
                        }
                    }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (playbackUrl.isNotBlank()) {
                    VyoraMediaCache.evictVideoUrl(appContext, playbackUrl)
                }
                if (retryAttempts < 1 && playbackKind == StoryPlaybackKind.VIDEO && playbackUrl.isNotBlank()) {
                    retryAttempts += 1
                    isVideoFrameVisible = false
                    isBuffering = true
                    hasPlaybackError = false
                    exoPlayer.stop()
                    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(playbackUrl)))
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = !isHoldPaused
                } else {
                    isBuffering = false
                    isStoryVideoPlaying = false
                    hasPlaybackError = true
                }
            }
        }

        // Attach listener BEFORE preparing so onRenderedFirstFrame / STATE_READY cannot be missed
        exoPlayer.addListener(listener)
        if (playbackKind == StoryPlaybackKind.VIDEO && playbackUrl.isNotBlank()) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(playbackUrl)))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        } else {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }

        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    LaunchedEffect(exoPlayer, isHoldPaused, playbackKind, hasPlaybackError) {
        if (playbackKind == StoryPlaybackKind.VIDEO && !hasPlaybackError) {
            exoPlayer.playWhenReady = !isHoldPaused
        }
    }

    LaunchedEffect(currentStory.id, playbackKind, hasPlaybackError, isHoldPaused) {
        if (playbackKind == StoryPlaybackKind.VIDEO) {
            while (true) {
                delay(80L)
                if (!hasPlaybackError) {
                    val dur = exoPlayer.duration
                    val pos = exoPlayer.currentPosition
                    if (dur > 0L && dur != C.TIME_UNSET) {
                        elapsedProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    }
                }
            }
        } else {
            val totalMs = (currentStory.durationSec.coerceIn(5L, 45L)) * 1000L
            val stepMs = 80L
            var acc = 0L
            while (acc < totalMs) {
                delay(stepMs)
                if (!isHoldPaused) {
                    acc += stepMs
                    elapsedProgress = (acc.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                }
            }
            if (currentIndex < stories.lastIndex) currentIndex += 1 else onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        KeepScreenOnEffect(enabled = playbackKind != StoryPlaybackKind.VIDEO || isStoryVideoPlaying || isBuffering)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("story_viewer_dialog")
                .pointerInput(currentIndex, stories.size, playbackKind) {
                    detectTapGestures(
                        onPress = {
                            try {
                                tryAwaitRelease()
                            } finally {
                                if (isHoldPaused) {
                                    isHoldPaused = false
                                }
                            }
                        },
                        onLongPress = {
                            isHoldPaused = true
                        },
                        onTap = { offset ->
                            if (offset.x < size.width * 0.35f) {
                                if (currentIndex > 0) {
                                    currentIndex -= 1
                                } else if (playbackKind == StoryPlaybackKind.VIDEO) {
                                    exoPlayer.seekTo(0L)
                                }
                            } else {
                                if (currentIndex < stories.lastIndex) currentIndex += 1 else onDismiss()
                            }
                        }
                    )
                }
        ) {
            // Backdrop thumbnail ONLY while video first frame hasn't drawn yet, or for image stories / errors.
            // Placed BEHIND PlayerView so a static image can NEVER obscure live decoded video frames.
            if (fallbackImageUrl.isNotBlank() && (playbackKind != StoryPlaybackKind.VIDEO || hasPlaybackError || !isVideoFrameVisible)) {
                AsyncImage(
                    model = fallbackImageUrl,
                    contentDescription = currentStory.caption,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (playbackKind == StoryPlaybackKind.VIDEO && !hasPlaybackError && playbackUrl.isNotBlank()) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as PlayerView).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            setKeepContentOnPlayerReset(false)
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                    },
                    onRelease = { view -> view.player = null },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("story_video_player_view")
                )
            }

            if (playbackKind == StoryPlaybackKind.VIDEO && isBuffering && !hasPlaybackError) {
                CircularProgressIndicator(
                    color = VyoraTheme.tokens.secondary,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .testTag("story_video_buffering_indicator")
                )
            }

            if (playbackKind == StoryPlaybackKind.VIDEO && hasPlaybackError) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = vString(R.string.story_video_load_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                retryAttempts = 0
                                hasPlaybackError = false
                                retryNonce += 1
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VyoraTheme.tokens.secondary,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("retry_story_video_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.story_video_retry), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Top gradient + segmented progress + user row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stories.forEachIndexed { idx, _ ->
                        val segProgress = when {
                            idx < currentIndex -> 1f
                            idx == currentIndex -> elapsedProgress
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { segProgress },
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = VyoraTheme.tokens.secondary,
                            trackColor = Color.White.copy(alpha = 0.28f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VyoraAvatar(
                        avatarUrl = currentStory.avatarUrl,
                        name = currentStory.username,
                        size = 38.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "@${currentStory.username}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            if (currentStory.userId in verifiedUserIds) {
                                VerifiedBlueBadge(size = 14.dp)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = null,
                                tint = VyoraTheme.tokens.secondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = vString(R.string.story_views_count, currentStory.viewerIds.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                    if (onDeleteStory != null && canDeleteStory(currentStory)) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_story_viewer_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = vString(R.string.story_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_story_viewer_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = vString(R.string.dismiss),
                            tint = Color.White
                        )
                    }
                }
            }

            if (currentStory.caption.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 22.dp)
                ) {
                    Text(
                        text = currentStory.caption,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (showDeleteConfirm && onDeleteStory != null) {
                AlertDialog(
                    onDismissRequest = { showDeleteConfirm = false },
                    title = { Text(vString(R.string.story_delete)) },
                    text = { Text(vString(R.string.story_delete_confirm)) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showDeleteConfirm = false
                                onDeleteStory(currentStory)
                                onDismiss()
                            },
                            modifier = Modifier.testTag("confirm_delete_story_btn")
                        ) {
                            Text(
                                text = vString(R.string.story_delete),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeleteConfirm = false }) {
                            Text(vString(R.string.dismiss))
                        }
                    }
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDownloadShareSheet(
    result: DownloadedVideoResult,
    isPublishingStory: Boolean,
    onShareToVyoraStory: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onShareFacebookStory: () -> Unit,
    onShareMoreApps: () -> Unit,
    onOpenSavedVideo: () -> Unit,
    onStartDuet: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("post_download_share_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldLive.copy(alpha = 0.16f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldLive,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vString(R.string.post_download_share_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = vString(R.string.post_download_share_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = vString(R.string.dismiss))
                }
            }

            PostDownloadOptionRow(
                icon = Icons.Filled.AutoStories,
                accentColor = VyoraTheme.tokens.tertiary,
                title = vString(R.string.share_to_vyora_story),
                subtitle = vString(R.string.share_to_vyora_story_desc),
                isLoading = isPublishingStory,
                enabled = !isPublishingStory,
                testTag = "post_dl_share_story_btn",
                onClick = onShareToVyoraStory
            )

            PostDownloadOptionRow(
                icon = Icons.AutoMirrored.Filled.Chat,
                accentColor = Color(0xFF25D366),
                title = vString(R.string.share_via_whatsapp),
                subtitle = vString(R.string.share_via_whatsapp_desc),
                testTag = "post_dl_share_whatsapp_btn",
                onClick = onShareWhatsApp
            )

            PostDownloadOptionRow(
                icon = Icons.Filled.Public,
                accentColor = Color(0xFF1877F2),
                title = vString(R.string.share_to_facebook_story),
                subtitle = vString(R.string.share_to_facebook_story_desc),
                testTag = "post_dl_share_fb_story_btn",
                onClick = onShareFacebookStory
            )

            PostDownloadOptionRow(
                icon = Icons.Filled.Share,
                accentColor = VyoraTheme.tokens.secondary,
                title = vString(R.string.share_system_and_downloads),
                subtitle = vString(R.string.share_system_and_downloads_desc),
                testTag = "post_dl_share_more_btn",
                onClick = onShareMoreApps
            )

            if (onStartDuet != null) {
                PostDownloadOptionRow(
                    icon = Icons.Filled.Splitscreen,
                    accentColor = VyoraTheme.tokens.secondary,
                    title = vString(R.string.duet_action_label),
                    subtitle = vString(R.string.duet_action_subtitle),
                    testTag = "post_dl_share_duet_btn",
                    onClick = onStartDuet
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onOpenSavedVideo,
                    modifier = Modifier.testTag("post_dl_open_saved_btn")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(vString(R.string.open_saved_video))
                }
                TextButton(onClick = onDismiss) {
                    Text(vString(R.string.dismiss))
                }
            }
        }
    }
}

@Composable
private fun PostDownloadOptionRow(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.16f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = accentColor
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Filled.DownloadDone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

fun shareMp4ViaWhatsApp(
    context: Context,
    result: DownloadedVideoResult,
    onMissingApp: (String) -> Unit
) {
    val captionText = buildString {
        if (result.sourceVideo.caption.isNotBlank()) {
            append(result.sourceVideo.caption.trim()).append("\n")
        }
        append("VIORA – فيورا")
    }
    val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
    for (pkg in packages) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            `package` = pkg
            putExtra(Intent.EXTRA_STREAM, result.shareContentUri)
            putExtra(Intent.EXTRA_TEXT, captionText)
            clipData = ClipData.newRawUri("VYORA Video", result.shareContentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            return
        }
    }
    onMissingApp(context.getString(R.string.story_whatsapp_not_installed))
}

fun shareMp4ToFacebookStory(
    context: Context,
    result: DownloadedVideoResult,
    onMissingApp: (String) -> Unit
) {
    val storyIntent = Intent("com.facebook.stories.ADD_TO_STORY").apply {
        setDataAndType(result.shareContentUri, "video/mp4")
        putExtra("com.facebook.platform.extra.APPLICATION_ID", context.packageName)
        clipData = ClipData.newRawUri("VYORA Story", result.shareContentUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val resolvedStory = storyIntent.resolveActivity(context.packageManager)
    if (resolvedStory != null) {
        context.grantUriPermission(
            resolvedStory.packageName,
            result.shareContentUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
        context.startActivity(storyIntent)
        return
    }
    val fbPackages = listOf("com.facebook.katana", "com.facebook.lite")
    for (pkg in fbPackages) {
        val fallbackSend = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            `package` = pkg
            putExtra(Intent.EXTRA_STREAM, result.shareContentUri)
            clipData = ClipData.newRawUri("VYORA Video", result.shareContentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (fallbackSend.resolveActivity(context.packageManager) != null) {
            context.startActivity(fallbackSend)
            return
        }
    }
    onMissingApp(context.getString(R.string.story_facebook_not_installed))
}

fun shareMp4ViaSystemChooser(
    context: Context,
    result: DownloadedVideoResult
) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, result.shareContentUri)
        putExtra(
            Intent.EXTRA_TEXT,
            result.sourceVideo.caption.ifBlank { "VIORA – فيورا" }
        )
        clipData = ClipData.newRawUri("VYORA Video", result.shareContentUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(shareIntent, context.getString(R.string.share_system_and_downloads))
    )
}

fun openSavedVideoInGallery(
    context: Context,
    result: DownloadedVideoResult
) {
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(result.galleryUri, "video/mp4")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(viewIntent)
    }.onFailure {
        val fallback = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(result.shareContentUri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(fallback) }
    }
}

fun storiesForUser(
    stories: List<UserStory>,
    userId: String,
    nowMs: Long = System.currentTimeMillis()
): List<UserStory> {
    if (userId.isBlank()) return emptyList()
    return stories.filter { it.userId == userId && !it.isExpired(nowMs) }
}

fun userHasActiveStories(
    stories: List<UserStory>,
    userId: String,
    nowMs: Long = System.currentTimeMillis()
): Boolean {
    return storiesForUser(stories, userId, nowMs).isNotEmpty()
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserAvatarChoiceSheet(
    displayName: String,
    username: String,
    avatarUrl: String,
    isVerified: Boolean,
    userStories: List<UserStory>,
    showOpenProfileOption: Boolean,
    onViewPhoto: () -> Unit,
    onViewStory: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasStories = userStories.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("avatar_choice_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VyoraAvatar(
                    avatarUrl = avatarUrl,
                    name = displayName.ifBlank { username },
                    size = 52.dp,
                    hasActiveStory = hasStories
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = displayName.ifBlank { "@$username" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isVerified) {
                            VerifiedBlueBadge(size = 16.dp)
                        }
                    }
                    Text(
                        text = if (username.isNotBlank()) "@$username" else vString(R.string.avatar_choice_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AvatarChoiceOptionRow(
                icon = Icons.Filled.AccountCircle,
                title = vString(R.string.avatar_choice_view_photo),
                subtitle = vString(R.string.profile_photo_preview_title),
                accentColor = tokens.primary,
                onClick = {
                    onDismiss()
                    onViewPhoto()
                },
                testTag = "avatar_choice_view_photo_btn"
            )

            AvatarChoiceOptionRow(
                icon = Icons.Filled.AutoStories,
                title = if (hasStories) {
                    vString(R.string.avatar_choice_view_story, userStories.size)
                } else {
                    vString(R.string.avatar_choice_view_story, 0)
                },
                subtitle = if (hasStories) {
                    vString(R.string.stories_section_title)
                } else {
                    vString(R.string.avatar_choice_no_story)
                },
                accentColor = if (hasStories) tokens.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = {
                    onDismiss()
                    onViewStory()
                },
                testTag = "avatar_choice_view_story_btn"
            )

            if (showOpenProfileOption) {
                AvatarChoiceOptionRow(
                    icon = Icons.Filled.Person,
                    title = vString(R.string.avatar_choice_open_profile),
                    subtitle = if (username.isNotBlank()) "@$username" else displayName,
                    accentColor = tokens.secondary,
                    onClick = {
                        onDismiss()
                        onOpenProfile()
                    },
                    testTag = "avatar_choice_open_profile_btn"
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun AvatarChoiceOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.16f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ProfilePhotoPreviewDialog(
    displayName: String,
    username: String,
    avatarUrl: String,
    isVerified: Boolean,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable { onDismiss() }
                .testTag("profile_photo_preview_dialog")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = displayName.ifBlank { "@$username" },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            if (isVerified) {
                                VerifiedBlueBadge(size = 16.dp)
                            }
                        }
                        if (username.isNotBlank()) {
                            Text(
                                text = "@$username",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("profile_photo_preview_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = Color.White
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                if (avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = displayName.ifBlank { username },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(280.dp)
                            .clip(CircleShape)
                            .border(
                                width = 3.dp,
                                brush = Brush.linearGradient(
                                    listOf(VyoraTheme.tokens.primary, VyoraTheme.tokens.secondary)
                                ),
                                shape = CircleShape
                            )
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(220.dp)
                            .border(
                                width = 3.dp,
                                brush = Brush.linearGradient(
                                    listOf(VyoraTheme.tokens.primary, VyoraTheme.tokens.secondary)
                                ),
                                shape = CircleShape
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = (displayName.ifBlank { username }).take(1).uppercase().ifBlank { "V" },
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = vString(R.string.profile_photo_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
