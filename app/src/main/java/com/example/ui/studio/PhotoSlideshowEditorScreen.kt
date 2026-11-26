package com.example.ui.studio

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.SoundTrack
import com.example.media.PhotoSlideshowMaker
import com.example.media.SlideshowTransition
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PulseMagenta
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoSlideshowEditorScreen(
    photos: List<Uri>,
    selectedSound: SoundTrack?,
    onUpdatePhotos: (List<Uri>) -> Unit,
    onAddMorePhotos: () -> Unit,
    onOpenSounds: () -> Unit,
    onShowMessage: (String) -> Unit,
    onVideoCreated: (Uri, Long) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()

    var selectedTransition by remember { mutableStateOf(SlideshowTransition.CROSSFADE) }
    var secondsPerPhoto by remember { mutableFloatStateOf(2.5f) }
    var musicVolume by remember { mutableFloatStateOf(0.90f) }
    var isRendering by remember { mutableStateOf(false) }
    var renderProgress by remember { mutableIntStateOf(0) }
    var renderError by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = !isRendering) { onCancel() }

    val totalDurationMs = remember(photos.size, secondsPerPhoto) {
        PhotoSlideshowMaker.computeTotalDurationMs(photos.size, secondsPerPhoto).coerceAtLeast(1000L)
    }

    // Live slideshow preview clock synced to chosen secondsPerPhoto & transition
    var previewElapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(photos.size, secondsPerPhoto, isRendering) {
        if (photos.isEmpty() || isRendering) return@LaunchedEffect
        var lastTick = System.currentTimeMillis()
        while (isActive) {
            delay(33L)
            val now = System.currentTimeMillis()
            val dt = (now - lastTick).coerceIn(0L, 120L)
            lastTick = now
            previewElapsedMs = (previewElapsedMs + dt) % totalDurationMs
        }
    }

    // Preview background audio while editing slideshow
    val audioPreviewPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    LaunchedEffect(selectedSound?.audioUrl) {
        val url = selectedSound?.audioUrl.orEmpty()
        audioPreviewPlayer.stop()
        if (url.isNotBlank()) {
            audioPreviewPlayer.setMediaItem(MediaItem.fromUri(url))
            audioPreviewPlayer.prepare()
            audioPreviewPlayer.playWhenReady = true
        }
    }

    LaunchedEffect(musicVolume) {
        audioPreviewPlayer.volume = musicVolume
    }

    DisposableEffect(audioPreviewPlayer) {
        onDispose { audioPreviewPlayer.release() }
    }

    val slideState = remember(previewElapsedMs, photos.size, secondsPerPhoto) {
        PhotoSlideshowMaker.computeSlideFrameState(
            elapsedMs = previewElapsedMs,
            photoCount = photos.size,
            secondsPerPhoto = secondsPerPhoto
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.slideshow_editor_title)) },
                navigationIcon = {
                    IconButton(
                        enabled = !isRendering,
                        onClick = onCancel,
                        modifier = Modifier.testTag("slideshow_back_btn")
                    ) {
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Animated Portrait Preview Viewport
            val currentUri = photos.getOrNull(slideState.currentIndex)
            val nextUri = photos.getOrNull(slideState.nextIndex)
            val transT = slideState.transitionProgress
            val localP = slideState.slideLocalProgress
            val hasNext = nextUri != null && slideState.nextIndex != slideState.currentIndex && transT > 0.001f

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0C0C14))
                    .border(1.dp, ElectricViolet.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .testTag("slideshow_live_preview_box")
            ) {
                val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                if (currentUri != null) {
                    val currScale = when (selectedTransition) {
                        SlideshowTransition.ZOOM_IN -> 1f + localP * 0.14f + transT * 0.12f
                        SlideshowTransition.KEN_BURNS_PAN -> 1.12f + localP * 0.06f
                        else -> 1f
                    }
                    val currOffsetX = when (selectedTransition) {
                        SlideshowTransition.SLIDE_LEFT -> if (hasNext) -transT * widthPx else 0f
                        SlideshowTransition.KEN_BURNS_PAN -> {
                            val dir = if (slideState.currentIndex % 2 == 0) 1f else -1f
                            dir * (localP - 0.5f) * widthPx * 0.08f
                        }
                        else -> 0f
                    }
                    val currAlpha = if (selectedTransition == SlideshowTransition.FLASH_CUT && hasNext && transT >= 0.5f) 0f else 1f

                    AsyncImage(
                        model = currentUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = currScale
                                scaleY = currScale
                                translationX = currOffsetX
                                alpha = currAlpha
                            }
                    )
                }

                if (hasNext && nextUri != null) {
                    val nextScale = when (selectedTransition) {
                        SlideshowTransition.ZOOM_IN -> 1.18f - transT * 0.18f
                        SlideshowTransition.KEN_BURNS_PAN -> 1.12f
                        else -> 1f
                    }
                    val nextOffsetX = when (selectedTransition) {
                        SlideshowTransition.SLIDE_LEFT -> (1f - transT) * widthPx
                        else -> 0f
                    }
                    val nextAlpha = when (selectedTransition) {
                        SlideshowTransition.SLIDE_LEFT -> 1f
                        SlideshowTransition.FLASH_CUT -> if (transT >= 0.5f) 1f else 0f
                        else -> transT
                    }

                    AsyncImage(
                        model = nextUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = nextScale
                                scaleY = nextScale
                                translationX = nextOffsetX
                                alpha = nextAlpha
                            }
                    )
                }

                if (selectedTransition == SlideshowTransition.FLASH_CUT && hasNext) {
                    val flashAlpha = if (transT < 0.5f) transT / 0.5f else (1f - transT) / 0.5f
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = (flashAlpha * 0.9f).coerceIn(0f, 0.9f)))
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = vString(
                            R.string.slideshow_photos_count,
                            photos.size,
                            (totalDurationMs / 1000L).toInt()
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricViolet.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "${selectedTransition.emoji} ${selectedTransition.localizedLabel(isArabic)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Photo Strip with Reorder & Remove & Add More
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = vString(
                        R.string.slideshow_photos_count,
                        photos.size,
                        (totalDurationMs / 1000L).toInt()
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    enabled = !isRendering && photos.size < 12,
                    onClick = onAddMorePhotos,
                    modifier = Modifier.testTag("slideshow_add_more_photos_btn")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(vString(R.string.slideshow_add_more_photos))
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                itemsIndexed(photos, key = { idx, uri -> "$idx:${uri}" }) { idx, uri ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (slideState.currentIndex == idx) 2.dp else 1.dp,
                                    color = if (slideState.currentIndex == idx) NeonCyan else Color.White.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                        ) {
                            AsyncImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(22.dp)
                                    .clickable(enabled = !isRendering && photos.size > 2) {
                                        val updated = photos.toMutableList().apply { removeAt(idx) }
                                        onUpdatePhotos(updated)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                enabled = !isRendering && idx > 0,
                                onClick = {
                                    val updated = photos.toMutableList()
                                    val moved = updated.removeAt(idx)
                                    updated.add(idx - 1, moved)
                                    onUpdatePhotos(updated)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Move Earlier", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                enabled = !isRendering && idx < photos.lastIndex,
                                onClick = {
                                    val updated = photos.toMutableList()
                                    val moved = updated.removeAt(idx)
                                    updated.add(idx + 1, moved)
                                    onUpdatePhotos(updated)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Move Later", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Transition Effect Picker
            Text(
                text = vString(R.string.slideshow_transition_label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(SlideshowTransition.entries, key = { _, t -> t.id }) { _, transition ->
                    FilterChip(
                        selected = selectedTransition == transition,
                        enabled = !isRendering,
                        onClick = { selectedTransition = transition },
                        leadingIcon = { Text(transition.emoji) },
                        label = { Text(transition.localizedLabel(isArabic)) },
                        modifier = Modifier.testTag("slideshow_transition_${transition.id}")
                    )
                }
            }

            // Duration Per Photo Chips
            Text(
                text = vString(R.string.slideshow_duration_per_photo),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1.5f to "1.5s", 2.5f to "2.5s", 3.5f to "3.5s", 4.5f to "4.5s").forEach { (sec, label) ->
                    FilterChip(
                        selected = secondsPerPhoto == sec,
                        enabled = !isRendering,
                        onClick = { secondsPerPhoto = sec },
                        label = { Text(label) },
                        modifier = Modifier.testTag("slideshow_sec_${sec}")
                    )
                }
            }

            // Background Music Picker & Volume Slider
            Text(
                text = vString(R.string.slideshow_music_label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(
                enabled = !isRendering,
                onClick = onOpenSounds,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("slideshow_pick_music_btn")
            ) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = NeonCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = selectedSound?.title ?: vString(R.string.studio_select_sound),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (selectedSound?.audioUrl?.isNotBlank() == true) {
                Column {
                    Text(
                        text = vString(R.string.slideshow_music_volume, (musicVolume * 100f).roundToInt()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeonCyan
                    )
                    Slider(
                        value = musicVolume,
                        enabled = !isRendering,
                        onValueChange = { musicVolume = it },
                        valueRange = 0.05f..1f
                    )
                }
            }

            if (isRendering) {
                LinearProgressIndicator(
                    progress = { (renderProgress / 100f).coerceIn(0f, 1f) },
                    color = NeonCyan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Text(
                    text = vString(R.string.slideshow_rendering_progress, renderProgress),
                    style = MaterialTheme.typography.labelLarge,
                    color = NeonCyan
                )
            }

            if (!renderError.isNullOrBlank()) {
                Text(
                    text = renderError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Button(
                enabled = !isRendering && photos.size >= 2,
                onClick = {
                    if (photos.size < 2) {
                        onShowMessage(context.getString(R.string.slideshow_pick_min_error))
                        return@Button
                    }
                    isRendering = true
                    renderProgress = 2
                    renderError = null
                    audioPreviewPlayer.pause()
                    scope.launch {
                        val result = PhotoSlideshowMaker.generateSlideshowVideo(
                            context = context,
                            photoUris = photos,
                            secondsPerPhoto = secondsPerPhoto,
                            transition = selectedTransition,
                            audioUrl = selectedSound?.audioUrl.orEmpty(),
                            musicVolume = musicVolume,
                            onProgress = { pct -> renderProgress = pct }
                        )
                        isRendering = false
                        result.onSuccess { outputUri ->
                            onShowMessage(context.getString(R.string.slideshow_render_success))
                            val durSec = (totalDurationMs / 1000L).coerceIn(1L, 300L)
                            onVideoCreated(outputUri, durSec)
                        }.onFailure { err ->
                            renderError = context.getString(
                                R.string.slideshow_render_failed,
                                err.localizedMessage ?: "error"
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PulseMagenta),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("slideshow_generate_video_btn")
            ) {
                Icon(Icons.Filled.MovieCreation, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(vString(R.string.slideshow_create_video_btn), color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
