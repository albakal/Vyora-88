package com.example.ui.studio

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.VideoDraft
import com.example.data.model.SoundTrack
import com.example.data.model.VideoPost
import com.example.data.remote.UploadStatus
import com.example.media.DuetGuestTimelineEvent
import com.example.media.DuetLayoutMode
import com.example.media.FaceFilterPreset
import com.example.media.FaceFilterProcessor
import com.example.media.NormalizedFaceLandmarks
import com.example.media.VideoSegmentClip
import com.example.media.VideoSegmentEditor
import com.example.media.VideoSegmentMath
import com.example.media.ViewportScaleMode
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.FaceFilterBar
import com.example.ui.components.FaceFilterOverlayCanvas
import com.example.ui.components.InteractiveGameOverlayCanvas
import com.example.ui.components.InteractiveGameSelectorBar
import com.example.ui.components.InteractiveGameType
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.SoundPickerBottomSheet
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateStudioScreen(
    viewModel: VyoraAppViewModel,
    onClose: () -> Unit,
    onGoLive: () -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val lifecycleOwner = LocalLifecycleOwner.current
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val sounds by viewModel.sounds.collectAsStateWithLifecycle()
    val trendingSongs by viewModel.trendingSongs.collectAsStateWithLifecycle()
    val cloudSounds by viewModel.cloudAudioTracks.collectAsStateWithLifecycle()
    val isLoadingCloud by viewModel.isLoadingCloudAudio.collectAsStateWithLifecycle()
    val cloudError by viewModel.cloudAudioError.collectAsStateWithLifecycle()
    val uploadState by viewModel.uploadState.collectAsStateWithLifecycle()
    val videoPrepLabel by viewModel.videoPrepLabel.collectAsStateWithLifecycle()
    val preselectedSound by viewModel.preselectedStudioSound.collectAsStateWithLifecycle()
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    val pendingDraft by viewModel.pendingDraftToEdit.collectAsStateWithLifecycle()
    val isSavingDraft by viewModel.isSavingDraft.collectAsStateWithLifecycle()

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermissions = result[Manifest.permission.CAMERA] == true &&
            result[Manifest.permission.RECORD_AUDIO] == true
    }

    val studioState by viewModel.studioEditorState.collectAsStateWithLifecycle()
    val selectedVideoUri = studioState.selectedVideoUri
    val selectedCoverUri = studioState.selectedCoverUri
    val selectedSlideshowPhotos = studioState.selectedSlideshowPhotos
    val selectedSound = studioState.selectedSound
    val selectedFilter = studioState.selectedFilter
    val beautyIntensity = studioState.beautyIntensity
    val selectedDurationSec = studioState.durationSec
    val editingDraftId = studioState.editingDraftId
    val duetSource = studioState.duetSourceVideo
    val duetLayout = studioState.duetLayoutMode

    var showSoundPicker by remember { mutableStateOf(false) }
    var showDraftsSheet by remember { mutableStateOf(false) }
    var showFilterBar by remember { mutableStateOf(true) }
    var activeGame by remember { mutableStateOf(InteractiveGameType.NONE) }
    var showGameBar by remember { mutableStateOf(false) }
    var detectedFaces by remember { mutableStateOf<List<NormalizedFaceLandmarks>>(emptyList()) }

    fun loadDraftIntoEditor(draft: VideoDraft) {
        viewModel.loadDraftIntoStudio(draft)
    }

    LaunchedEffect(preselectedSound) {
        val incoming = preselectedSound
        if (incoming != null) {
            viewModel.setStudioSound(incoming)
            viewModel.consumePreselectedStudioSound()
        }
    }

    LaunchedEffect(pendingDraft) {
        val draft = pendingDraft
        if (draft != null) {
            loadDraftIntoEditor(draft)
            viewModel.consumePendingDraftToEdit()
        }
    }

    var maxDurationSec by remember { mutableLongStateOf(15L) }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var isFrontCamera by remember { mutableStateOf(true) }
    var isRecording by remember { mutableStateOf(false) }
    var isStartingRecording by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var showExitDuetConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(duetSource?.id, duetSource?.durationSec) {
        if (duetSource != null) {
            maxDurationSec = duetSource.durationSec.coerceIn(15L, 180L)
        }
    }

    KeepScreenOnEffect(enabled = isRecording && !isPaused)
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }

    val currentFilterState by rememberUpdatedState(selectedFilter)
    val currentGameState by rememberUpdatedState(activeGame)
    val currentFrontState by rememberUpdatedState(isFrontCamera)
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    // Dedicated music player synchronized with studio camera recording
    val recordingMusicPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    // Dedicated player for the guest/creator pane in Split-Screen Duet (independent play/pause)
    val duetPreviewPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }
    var isGuestPlaying by remember(duetSource?.id) { mutableStateOf(false) }
    var guestPlayerState by remember(duetSource?.id) { mutableIntStateOf(Player.STATE_IDLE) }

    // Independent timeline tracker recording guest play/freeze intervals strictly while camera records
    val duetTimelineEvents = remember(duetSource?.id) { mutableListOf<DuetGuestTimelineEvent>() }
    var segStartWallMs by remember(duetSource?.id) { mutableLongStateOf(0L) }
    var segStartGuestMs by remember(duetSource?.id) { mutableLongStateOf(0L) }
    var segWasPlaying by remember(duetSource?.id) { mutableStateOf(false) }
    var lastObservedGuestMs by remember(duetSource?.id) { mutableLongStateOf(0L) }
    var segmentOpen by remember(duetSource?.id) { mutableStateOf(false) }

    fun openTimelineSegment(nowWallMs: Long) {
        val pos = duetPreviewPlayer.currentPosition.coerceAtLeast(0L)
        segStartWallMs = nowWallMs
        segStartGuestMs = pos
        lastObservedGuestMs = pos
        segWasPlaying = duetPreviewPlayer.playWhenReady
        segmentOpen = true
    }

    fun flushTimelineSegment(nowWallMs: Long) {
        if (!segmentOpen) return
        val curGuest = duetPreviewPlayer.currentPosition.coerceAtLeast(0L)
        val wallElapsed = (nowWallMs - segStartWallMs).coerceAtLeast(0L)
        if (wallElapsed >= 80L) {
            if (segWasPlaying) {
                val endPos = curGuest.coerceAtLeast(segStartGuestMs)
                duetTimelineEvents.add(DuetGuestTimelineEvent.Play(segStartGuestMs, endPos))
            } else {
                duetTimelineEvents.add(DuetGuestTimelineEvent.Freeze(frameMs = segStartGuestMs, durationMs = wallElapsed))
            }
        }
        segmentOpen = false
    }

    DisposableEffect(duetPreviewPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                guestPlayerState = playbackState
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                isGuestPlaying = playWhenReady
            }
        }
        duetPreviewPlayer.addListener(listener)
        onDispose {
            duetPreviewPlayer.removeListener(listener)
        }
    }

    LaunchedEffect(duetSource?.id, isRecording, isPaused) {
        while (duetSource != null && isRecording && !isPaused) {
            delay(150L)
            if (segmentOpen && segWasPlaying) {
                val cur = duetPreviewPlayer.currentPosition.coerceAtLeast(0L)
                if (cur + 400L < lastObservedGuestMs) {
                    val approxDur = duetPreviewPlayer.duration.takeIf { it > 0L } ?: lastObservedGuestMs
                    duetTimelineEvents.add(
                        DuetGuestTimelineEvent.Play(
                            startMs = segStartGuestMs,
                            endMs = approxDur.coerceAtLeast(segStartGuestMs)
                        )
                    )
                    segStartWallMs = System.currentTimeMillis()
                    segStartGuestMs = cur
                }
                lastObservedGuestMs = cur
            }
        }
    }

    LaunchedEffect(duetSource?.id, duetSource?.videoUrl) {
        val url = duetSource?.videoUrl.orEmpty()
        duetPreviewPlayer.stop()
        if (url.isNotBlank()) {
            duetPreviewPlayer.setMediaItem(MediaItem.fromUri(url))
            duetPreviewPlayer.prepare()
            duetPreviewPlayer.playWhenReady = false
        }
    }

    LaunchedEffect(selectedSound?.audioUrl) {
        val url = selectedSound?.audioUrl.orEmpty()
        recordingMusicPlayer.stop()
        if (url.isNotBlank()) {
            recordingMusicPlayer.setMediaItem(MediaItem.fromUri(url))
            recordingMusicPlayer.prepare()
            recordingMusicPlayer.playWhenReady = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            FaceFilterProcessor.resetSmoothing()
            recordingMusicPlayer.release()
            duetPreviewPlayer.release()
            analysisExecutor.shutdown()
        }
    }

    val galleryVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setStudioVideoUri(uri)
        }
    }

    val multiPhotoSlideshowPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val merged = (selectedSlideshowPhotos + uris).distinct().take(12)
            if (merged.size < 2) {
                viewModel.showToast(context.getString(R.string.slideshow_pick_min_error))
            } else {
                viewModel.setStudioSlideshowPhotos(merged)
            }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setStudioCoverUri(uri)
        }
    }

    // Countdown timer while recording
    LaunchedEffect(isRecording, isPaused, maxDurationSec) {
        while (isRecording && !isPaused) {
            delay(1000L)
            elapsedSec += 1L
            if (elapsedSec >= maxDurationSec) {
                runCatching { activeRecording?.stop() }
                isRecording = false
                isPaused = false
            }
        }
    }

    LaunchedEffect(selectedVideoUri) {
        val uri = selectedVideoUri ?: return@LaunchedEffect
        recordingMusicPlayer.pause()
        duetPreviewPlayer.pause()
        val probedMs = VideoSegmentEditor.extractDurationMs(context, uri)
        if (probedMs > 0L) {
            viewModel.initStudioSegments(probedMs)
        }
        val probedSec = (probedMs / 1000L).coerceIn(1L, 300L)
        val resolvedDur = if (probedMs > 0L) {
            probedSec
        } else if (editingDraftId != null) {
            selectedDurationSec.coerceIn(1L, 300L)
        } else {
            elapsedSec.coerceIn(5L, 300L)
        }
        viewModel.setStudioDurationSec(resolvedDur)
    }

    BackHandler(enabled = duetSource != null && (studioState.isComposingDuet || selectedVideoUri == null)) {
        if (!isRecording && !isStartingRecording && !studioState.isComposingDuet) {
            showExitDuetConfirm = true
        }
    }

    if (studioState.isComposingDuet || (studioState.duetComposeError != null && selectedVideoUri == null)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(28.dp)
                .testTag("duet_composing_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = tokens.secondary.copy(alpha = 0.2f),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Splitscreen,
                            contentDescription = null,
                            tint = tokens.secondary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Text(
                    text = vString(R.string.duet_preparing_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = vString(R.string.duet_preparing_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
                if (studioState.isComposingDuet) {
                    LinearProgressIndicator(
                        progress = { (studioState.duetComposeProgress / 100f).coerceIn(0.02f, 1f) },
                        color = tokens.secondary,
                        trackColor = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = vString(R.string.duet_rendering_progress, studioState.duetComposeProgress),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.secondary,
                        fontWeight = FontWeight.Bold
                    )
                } else if (studioState.duetComposeError != null) {
                    Text(
                        text = vString(R.string.duet_prepare_failed, studioState.duetComposeError.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.retakeDuetRecording()
                                elapsedSec = 0L
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("duet_error_retake_btn")
                        ) {
                            Text(vString(R.string.duet_retake_btn))
                        }
                        Button(
                            onClick = { viewModel.retryDuetCompose(context) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("duet_error_retry_btn")
                        ) {
                            Text(vString(R.string.retry))
                        }
                    }
                }
            }
        }
    } else if (selectedSlideshowPhotos.size >= 2 && selectedVideoUri == null) {
        PhotoSlideshowEditorScreen(
            photos = selectedSlideshowPhotos,
            selectedSound = selectedSound,
            selectedTransition = studioState.slideshowTransition,
            secondsPerPhoto = studioState.secondsPerPhoto,
            musicVolume = studioState.slideshowMusicVolume,
            isRendering = studioState.isRenderingSlideshow,
            renderProgress = studioState.slideshowRenderProgress,
            renderError = studioState.slideshowRenderError,
            onSelectTransition = { viewModel.setSlideshowTransition(it) },
            onSelectSecondsPerPhoto = { viewModel.setSlideshowSecondsPerPhoto(it) },
            onMusicVolumeChange = { viewModel.setSlideshowMusicVolume(it) },
            onUpdatePhotos = { updated -> viewModel.setStudioSlideshowPhotos(updated) },
            onAddMorePhotos = {
                multiPhotoSlideshowPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onOpenSounds = { showSoundPicker = true },
            onGenerateVideo = { viewModel.generateSlideshowFromPhotos(context) },
            onCancel = {
                viewModel.setStudioSlideshowPhotos(emptyList())
            }
        )
    } else if (selectedVideoUri != null) {
        VideoPublishEditor(
            videoUri = selectedVideoUri,
            coverUri = selectedCoverUri,
            selectedSound = selectedSound,
            selectedFilter = selectedFilter,
            beautyIntensity = beautyIntensity,
            caption = studioState.caption,
            videoVolume = studioState.originalVolume,
            musicVolume = studioState.musicVolume,
            videoDurationMs = studioState.videoDurationMs,
            videoSegments = studioState.videoSegments,
            isExportingSegments = studioState.isExportingSegments,
            segmentExportProgress = studioState.segmentExportProgress,
            uploadState = uploadState,
            videoPrepLabel = videoPrepLabel,
            isEditingDraft = editingDraftId != null,
            isSavingDraft = isSavingDraft,
            duetSource = duetSource,
            duetLayoutMode = duetLayout,
            canSwitchDuetLayout = duetSource != null && !studioState.isDraftPreComposed && studioState.duetRawRecordedUri != null,
            onSelectDuetLayout = { mode -> viewModel.setStudioDuetLayout(mode, context) },
            onCaptionChange = { viewModel.setStudioCaption(it) },
            onVideoVolumeChange = { viewModel.setStudioOriginalVolume(it) },
            onMusicVolumeChange = { viewModel.setStudioMusicVolume(it) },
            onSelectFilter = { viewModel.setStudioFilter(it) },
            onBeautyIntensityChange = { viewModel.setStudioBeautyIntensity(it) },
            onSegmentsChange = { viewModel.updateStudioSegments(it) },
            onApplySegments = { viewModel.applyEditedSegmentsToStudio(context) },
            onShowWarning = { msg -> viewModel.showToast(msg) },
            onPickCover = {
                coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onOpenSounds = { showSoundPicker = true },
            onDiscard = {
                if (uploadState is UploadStatus.Progress || studioState.isExportingSegments || studioState.isComposingDuet) {
                    viewModel.showToast(context.getString(R.string.upload_in_progress_notice))
                    return@VideoPublishEditor
                }
                if (duetSource != null && !studioState.isDraftPreComposed) {
                    viewModel.retakeDuetRecording()
                    elapsedSec = 0L
                } else {
                    viewModel.resetStudioEditor()
                    elapsedSec = 0L
                    if (studioState.isDraftPreComposed) {
                        onClose()
                    }
                }
            },
            onSaveDraft = { caption, origVol, musicVol ->
                viewModel.saveVideoDraft(
                    context = context,
                    existingDraftId = editingDraftId,
                    videoUri = selectedVideoUri,
                    customCoverUri = selectedCoverUri,
                    caption = caption,
                    sound = selectedSound,
                    durationSec = selectedDurationSec,
                    originalVolume = origVol,
                    musicVolume = musicVol,
                    filterPreset = selectedFilter,
                    beautyIntensity = beautyIntensity,
                    onSaved = {
                        onClose()
                    }
                )
            },
            onPublish = { caption, origVol, musicVol ->
                viewModel.uploadAndPublishVideo(
                    context = context,
                    videoUri = selectedVideoUri,
                    customCoverUri = selectedCoverUri,
                    caption = caption,
                    soundId = selectedSound?.id.orEmpty(),
                    soundTitle = selectedSound?.title ?: context.getString(R.string.studio_original_sound),
                    durationSec = selectedDurationSec,
                    soundUrl = selectedSound?.audioUrl.orEmpty(),
                    originalVolume = origVol,
                    musicVolume = musicVol,
                    filterPreset = selectedFilter,
                    beautyIntensity = beautyIntensity,
                    sourceDraftId = editingDraftId,
                    onPublished = {
                        onClose()
                    }
                )
            }
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (!hasPermissions) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    VyoraThemeIcon(
                        kind = VyoraThemeIconKind.CAMERA,
                        contentDescription = null,
                        size = 64.dp,
                        isSelected = true,
                        tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.primary else null
                    )
                    Text(
                        text = vString(R.string.permission_camera_audio),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Button(
                        onClick = {
                            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        },
                        modifier = Modifier.testTag("grant_camera_permissions_btn")
                    ) {
                        Text(vString(R.string.grant_permissions))
                    }
                    OutlinedButton(onClick = {
                        galleryVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }) {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.VIDEO_CLIP,
                            contentDescription = null,
                            size = 20.dp,
                            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) Color.White else null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.studio_pick_gallery))
                    }
                    OutlinedButton(
                        onClick = {
                            multiPhotoSlideshowPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("studio_photos_to_video_fallback_btn")
                    ) {
                        Icon(Icons.Filled.MovieCreation, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.studio_photos_to_video))
                    }
                    if (drafts.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showDraftsSheet = true },
                            modifier = Modifier.testTag("studio_open_drafts_fallback_btn")
                        ) {
                            VyoraThemeIcon(
                                kind = VyoraThemeIconKind.BOOKMARK,
                                contentDescription = null,
                                size = 20.dp,
                                tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.secondary else null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(vString(R.string.drafts_open_sheet_btn, drafts.size))
                        }
                    }
                }
            } else {
                val previewView = remember {
                    PreviewView(context).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }

                LaunchedEffect(isFrontCamera) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    cameraProviderFuture.addListener({
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val recorder = Recorder.Builder()
                                .setQualitySelector(QualitySelector.from(Quality.HD))
                                .build()
                            val vc = VideoCapture.withOutput(recorder)
                            videoCapture = vc

                            val imageAnalysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            val mainExec = ContextCompat.getMainExecutor(context)
                            imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                val activePreset = currentFilterState
                                val needsFaces = activePreset != FaceFilterPreset.NONE ||
                                    currentGameState == InteractiveGameType.STAR_CATCHER
                                if (!needsFaces) {
                                    imageProxy.close()
                                } else {
                                    FaceFilterProcessor.analyzeImageProxy(
                                        imageProxy = imageProxy,
                                        isFrontCamera = currentFrontState
                                    ) { faces ->
                                        mainExec.execute { detectedFaces = faces }
                                    }
                                }
                            }

                            val selector = if (isFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, vc, imageAnalysis)
                        } catch (_: Exception) {
                            // Camera unavailable in virtualized container; gallery picker still available
                        }
                    }, ContextCompat.getMainExecutor(context))
                }

                if (duetSource != null) {
                    val appLayoutDir = LocalLayoutDirection.current
                    val cameraPane: @Composable (Modifier) -> Unit = { paneModifier ->
                        CompositionLocalProvider(LocalLayoutDirection provides appLayoutDir) {
                            Box(
                                modifier = paneModifier
                                    .clipToBounds()
                                    .background(Color(0xFF0A0A10))
                                    .testTag("duet_user_camera_pane")
                            ) {
                                AndroidView(
                                    factory = { previewView },
                                    modifier = Modifier.fillMaxSize()
                                )
                                FaceFilterOverlayCanvas(
                                    preset = selectedFilter,
                                    faces = detectedFaces,
                                    scaleMode = ViewportScaleMode.FILL_CENTER,
                                    beautyIntensity = beautyIntensity,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = 10.dp, bottom = 10.dp)
                                ) {
                                    Text(
                                        text = if (isRecording && isPaused) {
                                            vString(R.string.duet_cam_paused_badge)
                                        } else {
                                            vString(R.string.duet_you_label)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isRecording && isPaused) tokens.tertiary else Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                    @Suppress("UnsafeOptInUsageError")
                    val creatorPane: @Composable (Modifier) -> Unit = { paneModifier ->
                        CompositionLocalProvider(LocalLayoutDirection provides appLayoutDir) {
                            Box(
                                modifier = paneModifier
                                    .clipToBounds()
                                    .background(Color.Black)
                                    .testTag("duet_creator_video_pane")
                            ) {
                                if (duetSource.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = duetSource.thumbnailUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                AndroidView(
                                    factory = { ctx ->
                                        (LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as PlayerView).apply {
                                            useController = false
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                            setKeepContentOnPlayerReset(true)
                                            player = duetPreviewPlayer
                                            layoutParams = FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                        }
                                    },
                                    update = { view ->
                                        if (view.player !== duetPreviewPlayer) {
                                            view.player = duetPreviewPlayer
                                        }
                                    },
                                    onRelease = { view -> view.player = null },
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (guestPlayerState == Player.STATE_BUFFERING && !isGuestPlaying) {
                                    CircularProgressIndicator(
                                        color = tokens.secondary,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .align(Alignment.Center)
                                    )
                                }
                                // Creator label & paused state indicator
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.Black.copy(alpha = 0.68f),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = if (isRecording && !isGuestPlaying) {
                                            "@${duetSource.creatorUsername} • ${vString(R.string.duet_guest_paused_badge)}"
                                        } else {
                                            "@${duetSource.creatorUsername}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isRecording && !isGuestPlaying) tokens.secondary else Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                // Independent Play/Pause & Restart controls for the selected/guest video ONLY
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 8.dp, bottom = 8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(22.dp),
                                        color = Color.Black.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .clickable {
                                                val now = System.currentTimeMillis()
                                                if (isRecording && !isPaused) {
                                                    flushTimelineSegment(now)
                                                }
                                                duetPreviewPlayer.seekTo(0L)
                                                if (!isGuestPlaying) {
                                                    duetPreviewPlayer.playWhenReady = true
                                                }
                                                if (isRecording && !isPaused) {
                                                    openTimelineSegment(now)
                                                }
                                            }
                                            .testTag("duet_guest_restart_btn")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Replay,
                                                contentDescription = vString(R.string.duet_guest_restart),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(22.dp),
                                        color = if (isGuestPlaying) {
                                            tokens.primary.copy(alpha = 0.88f)
                                        } else {
                                            tokens.secondary.copy(alpha = 0.92f)
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clickable {
                                                val now = System.currentTimeMillis()
                                                if (isRecording && !isPaused) {
                                                    flushTimelineSegment(now)
                                                }
                                                val nextPlay = !duetPreviewPlayer.playWhenReady
                                                duetPreviewPlayer.playWhenReady = nextPlay
                                                isGuestPlaying = nextPlay
                                                if (isRecording && !isPaused) {
                                                    openTimelineSegment(now)
                                                }
                                            }
                                            .testTag("duet_guest_play_pause_btn")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isGuestPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = vString(
                                                    if (isGuestPlaying) R.string.duet_guest_pause else R.string.duet_guest_play
                                                ),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = vString(
                                                    if (isGuestPlaying) R.string.duet_guest_pause else R.string.duet_guest_play
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Position video split inside the stage between Top Banner and Bottom Controls so panes remain sharp & unobstructed
                    val splitTopPad = if (!isRecording) 152.dp else 128.dp
                    val splitBottomPad = if (isRecording) 118.dp else 218.dp
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = splitTopPad, bottom = splitBottomPad)
                            .clipToBounds()
                            .testTag("duet_split_stage")
                    ) {
                        if (duetLayout == DuetLayoutMode.SIDE_BY_SIDE) {
                            // Force LTR inside Row so Left=Camera (-0.5f) and Right=Guest (+0.5f) always match exported MP4
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    cameraPane(Modifier.weight(1f).fillMaxSize())
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .fillMaxSize()
                                            .background(Color.White.copy(alpha = 0.65f))
                                    )
                                    creatorPane(Modifier.weight(1f).fillMaxSize())
                                }
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                cameraPane(Modifier.weight(1f).fillMaxSize())
                                Box(
                                    modifier = Modifier
                                        .height(2.dp)
                                        .fillMaxWidth()
                                        .background(Color.White.copy(alpha = 0.65f))
                                )
                                creatorPane(Modifier.weight(1f).fillMaxSize())
                            }
                        }
                    }
                } else {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Real-time ML Kit tracked face filter overlay aligned cleanly to PreviewView FILL_CENTER
                    FaceFilterOverlayCanvas(
                        preset = selectedFilter,
                        faces = detectedFaces,
                        scaleMode = ViewportScaleMode.FILL_CENTER,
                        beautyIntensity = beautyIntensity,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Interactive AR / Mini-Games overlay (between Top Bar & Bottom Controls)
                if (activeGame != InteractiveGameType.NONE) {
                    InteractiveGameOverlayCanvas(
                        activeGame = activeGame,
                        faces = detectedFaces,
                        onDismissGame = { activeGame = InteractiveGameType.NONE },
                        onChallengePicked = { challenge ->
                            viewModel.showToast("🎯 $challenge")
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 74.dp, bottom = 210.dp)
                    )
                }

                // Top Bar: Close (locked confirmation during Duet), Sound Pill, Games Toggle, Filter Toggle, Flip Camera
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (duetSource != null) {
                                if (!isRecording && !isStartingRecording) {
                                    showExitDuetConfirm = true
                                }
                            } else {
                                onClose()
                            }
                        },
                        modifier = Modifier.testTag("studio_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(horizontal = 6.dp)
                            .clickable { showSoundPicker = true }
                            .testTag("studio_sound_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VyoraThemeIcon(
                                kind = VyoraThemeIconKind.MUSIC,
                                contentDescription = null,
                                size = 18.dp,
                                tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.secondary else null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (selectedSound != null) {
                                    vString(R.string.studio_preselected_sound_notice, selectedSound!!.title)
                                } else {
                                    vString(R.string.studio_select_sound)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                showGameBar = !showGameBar
                                if (showGameBar) showFilterBar = false
                            },
                            modifier = Modifier.testTag("studio_toggle_games_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SportsEsports,
                                contentDescription = vString(R.string.games_bar_title),
                                tint = if (activeGame != InteractiveGameType.NONE || showGameBar) tokens.secondary else Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                showFilterBar = !showFilterBar
                                if (showFilterBar) showGameBar = false
                            },
                            modifier = Modifier.testTag("studio_toggle_filters_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FaceRetouchingNatural,
                                contentDescription = vString(R.string.filters_title),
                                tint = if (selectedFilter != FaceFilterPreset.NONE) tokens.secondary else Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                if (!isRecording && !isStartingRecording) {
                                    FaceFilterProcessor.resetSmoothing()
                                    detectedFaces = emptyList()
                                    isFrontCamera = !isFrontCamera
                                } else {
                                    viewModel.showToast(context.getString(R.string.recording_flip_blocked))
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Cameraswitch, contentDescription = vString(R.string.studio_flip_camera), tint = Color.White)
                        }
                    }
                }

                // Active Filter + Duet Status Strip + Recording Timer Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 68.dp, start = 16.dp, end = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (duetSource != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.78f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_duet_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Splitscreen,
                                            contentDescription = null,
                                            tint = tokens.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = vString(R.string.duet_banner_subtitle, duetSource.creatorUsername),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = tokens.secondary.copy(alpha = 0.22f)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Lock,
                                                contentDescription = null,
                                                tint = tokens.secondary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = vString(R.string.duet_locked_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.secondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                if (!isRecording) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = duetLayout == DuetLayoutMode.SIDE_BY_SIDE,
                                            onClick = { viewModel.setStudioDuetLayout(DuetLayoutMode.SIDE_BY_SIDE) },
                                            label = { Text(vString(R.string.duet_layout_side_by_side)) },
                                            modifier = Modifier.testTag("duet_layout_side_by_side")
                                        )
                                        FilterChip(
                                            selected = duetLayout == DuetLayoutMode.TOP_BOTTOM,
                                            onClick = { viewModel.setStudioDuetLayout(DuetLayoutMode.TOP_BOTTOM) },
                                            label = { Text(vString(R.string.duet_layout_top_bottom)) },
                                            modifier = Modifier.testTag("duet_layout_top_bottom")
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    if (selectedFilter != FaceFilterPreset.NONE) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.primary.copy(alpha = 0.82f)
                        ) {
                            Text(
                                text = vString(R.string.face_filter_hint, selectedFilter.localizedLabel(isArabic)),
                                color = tokens.onPrimary,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    if (isRecording) {
                        LinearProgressIndicator(
                            progress = { (elapsedSec.toFloat() / maxDurationSec.toFloat()).coerceIn(0f, 1f) },
                            color = tokens.tertiary,
                            trackColor = Color.White.copy(alpha = 0.3f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${elapsedSec}s / ${maxDurationSec}s",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                // Bottom Controls + Face Filter Strip
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.52f))
                        .padding(vertical = 12.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(visible = showGameBar) {
                        InteractiveGameSelectorBar(
                            selectedGame = activeGame,
                            onSelectGame = { picked ->
                                activeGame = picked
                                if (picked == InteractiveGameType.NONE) {
                                    showGameBar = false
                                }
                            }
                        )
                    }

                    AnimatedVisibility(visible = showFilterBar && (!isRecording || duetSource == null)) {
                        FaceFilterBar(
                            selectedPreset = selectedFilter,
                            onSelectPreset = {
                                viewModel.setStudioFilter(it)
                                if (it == FaceFilterPreset.NONE) {
                                    detectedFaces = emptyList()
                                    FaceFilterProcessor.resetSmoothing()
                                }
                            },
                            beautyIntensity = beautyIntensity,
                            onBeautyIntensityChange = { viewModel.setStudioBeautyIntensity(it) }
                        )
                    }

                    if (!isRecording) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val duetMatchedSec = duetSource?.durationSec?.coerceIn(15L, 180L)
                            val standardDurations = listOf(15L, 60L, 180L)
                            val durationChoices = buildList {
                                addAll(standardDurations)
                                if (duetMatchedSec != null && duetMatchedSec !in standardDurations) {
                                    add(duetMatchedSec)
                                }
                            }.sorted()
                            durationChoices.forEach { sec ->
                                val label = when (sec) {
                                    15L -> vString(R.string.studio_duration_15)
                                    60L -> vString(R.string.studio_duration_60)
                                    180L -> vString(R.string.studio_duration_180)
                                    else -> "${sec}s"
                                }
                                FilterChip(
                                    selected = maxDurationSec == sec,
                                    onClick = { maxDurationSec = sec },
                                    label = { Text(label) }
                                )
                            }
                            if (drafts.isNotEmpty() && duetSource == null) {
                                FilterChip(
                                    selected = false,
                                    onClick = { showDraftsSheet = true },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Bookmarks,
                                            contentDescription = null,
                                            tint = tokens.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(vString(R.string.drafts_open_sheet_btn, drafts.size)) },
                                    modifier = Modifier.testTag("studio_open_drafts_btn")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (duetSource == null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable {
                                        galleryVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                    }
                                    .testTag("pick_gallery_video_btn")
                            ) {
                                VyoraThemeIcon(
                                    kind = VyoraThemeIconKind.VIDEO_CLIP,
                                    contentDescription = null,
                                    size = 28.dp,
                                    tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) Color.White else null
                                )
                                Text(vString(R.string.studio_pick_gallery), style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }

                        if (!isRecording) {
                            Surface(
                                shape = CircleShape,
                                color = if (isStartingRecording) tokens.tertiary.copy(alpha = 0.55f) else tokens.tertiary,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clickable(enabled = !isStartingRecording) {
                                        if (isStartingRecording || isRecording || activeRecording != null) return@clickable
                                        val vc = videoCapture ?: run {
                                            viewModel.showToast(context.getString(R.string.camera_initializing_hint))
                                            return@clickable
                                        }
                                        isStartingRecording = true
                                        try {
                                            val name = "VYORA_${System.currentTimeMillis()}.mp4"
                                            val cv = ContentValues().apply {
                                                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                                                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/VYORA")
                                                }
                                            }
                                            val outputOptions = MediaStoreOutputOptions.Builder(
                                                context.contentResolver,
                                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                            ).setContentValues(cv).build()

                                            val hasAudioPerm = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED

                                            @SuppressLint("MissingPermission")
                                            val pendingRec = vc.output.prepareRecording(context, outputOptions).apply {
                                                if (hasAudioPerm) withAudioEnabled()
                                            }
                                            val rec = pendingRec.start(ContextCompat.getMainExecutor(context)) { event ->
                                                when (event) {
                                                    is VideoRecordEvent.Start -> {
                                                        isStartingRecording = false
                                                        isRecording = true
                                                        isPaused = false
                                                        elapsedSec = 0L
                                                        duetTimelineEvents.clear()
                                                        if (duetSource?.videoUrl?.isNotBlank() == true) {
                                                            runCatching {
                                                                duetPreviewPlayer.seekTo(0L)
                                                                duetPreviewPlayer.playWhenReady = true
                                                                isGuestPlaying = true
                                                                openTimelineSegment(System.currentTimeMillis())
                                                            }
                                                        }
                                                        if (selectedSound?.audioUrl?.isNotBlank() == true) {
                                                            runCatching {
                                                                recordingMusicPlayer.seekTo(0L)
                                                                recordingMusicPlayer.playWhenReady = true
                                                            }
                                                        }
                                                    }
                                                    is VideoRecordEvent.Finalize -> {
                                                        val now = System.currentTimeMillis()
                                                        if (duetSource != null && segmentOpen) {
                                                            flushTimelineSegment(now)
                                                        }
                                                        val timelineSnapshot = duetTimelineEvents.toList()
                                                        isStartingRecording = false
                                                        isRecording = false
                                                        isPaused = false
                                                        activeRecording = null
                                                        runCatching {
                                                            duetPreviewPlayer.pause()
                                                            duetPreviewPlayer.seekTo(0L)
                                                            isGuestPlaying = false
                                                            recordingMusicPlayer.pause()
                                                            recordingMusicPlayer.seekTo(0L)
                                                        }
                                                        if (!event.hasError()) {
                                                            if (duetSource != null) {
                                                                viewModel.prepareDuetRecordedVideo(
                                                                    context = context,
                                                                    recordedUri = event.outputResults.outputUri,
                                                                    guestTimeline = timelineSnapshot
                                                                )
                                                            } else {
                                                                viewModel.setStudioVideoUri(event.outputResults.outputUri)
                                                            }
                                                        } else {
                                                            viewModel.showToast(
                                                                context.getString(R.string.recording_failed_error, event.error)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            activeRecording = rec
                                        } catch (t: Throwable) {
                                            isStartingRecording = false
                                            isRecording = false
                                            isPaused = false
                                            activeRecording = null
                                            viewModel.showToast(
                                                t.localizedMessage ?: context.getString(R.string.recording_start_error)
                                            )
                                        }
                                    }
                                    .testTag("start_record_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.FiberManualRecord, contentDescription = "Record", tint = tokens.onTertiary, modifier = Modifier.size(36.dp))
                                }
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(26.dp),
                                    color = if (isPaused) tokens.secondary else tokens.primary,
                                    modifier = Modifier
                                        .height(52.dp)
                                        .clickable {
                                            runCatching {
                                                val now = System.currentTimeMillis()
                                                if (isPaused) {
                                                    activeRecording?.resume()
                                                    // Keep guest video state strictly independent from camera resume unless in solo sound mode
                                                    if (selectedSound?.audioUrl?.isNotBlank() == true) {
                                                        recordingMusicPlayer.playWhenReady = true
                                                    }
                                                    isPaused = false
                                                    if (duetSource != null) {
                                                        openTimelineSegment(now)
                                                    }
                                                } else {
                                                    if (duetSource != null) {
                                                        flushTimelineSegment(now)
                                                    }
                                                    activeRecording?.pause()
                                                    recordingMusicPlayer.pause()
                                                    isPaused = true
                                                }
                                            }
                                        }
                                        .testTag("duet_camera_pause_resume_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                            contentDescription = null,
                                            tint = Color.White
                                        )
                                        if (duetSource != null) {
                                            Text(
                                                text = vString(
                                                    if (isPaused) R.string.duet_cam_resume else R.string.duet_cam_pause
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = tokens.tertiary,
                                    modifier = Modifier
                                        .height(56.dp)
                                        .clickable { runCatching { activeRecording?.stop() } }
                                        .testTag("stop_record_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 18.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Stop,
                                            contentDescription = vString(R.string.studio_stop_rec),
                                            tint = tokens.onTertiary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        if (duetSource != null) {
                                            Text(
                                                text = vString(R.string.duet_finish_btn),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = tokens.onTertiary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (duetSource == null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable {
                                        multiPhotoSlideshowPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("studio_photos_to_video_btn")
                            ) {
                                Icon(Icons.Filled.MovieCreation, contentDescription = null, tint = tokens.secondary, modifier = Modifier.size(28.dp))
                                Text(vString(R.string.studio_photos_to_video), style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable { onGoLive() }
                                    .testTag("studio_go_live_btn")
                            ) {
                                VyoraThemeIcon(
                                    kind = VyoraThemeIconKind.LIVE,
                                    contentDescription = null,
                                    size = 28.dp,
                                    isSelected = true,
                                    tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.tertiary else null
                                )
                                Text(vString(R.string.tab_live), style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                    }
                }
            }

            if (!hasPermissions) {
                IconButton(
                    onClick = {
                        if (duetSource != null) showExitDuetConfirm = true else onClose()
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }

    if (showDraftsSheet) {
        ModalBottomSheet(onDismissRequest = { showDraftsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Bookmarks, contentDescription = null, tint = tokens.secondary)
                    Text(
                        text = vString(R.string.drafts_open_sheet_btn, drafts.size),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (drafts.isEmpty()) {
                    Text(
                        text = vString(R.string.drafts_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(drafts, key = { it.id }) { draft ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showDraftsSheet = false
                                        loadDraftIntoEditor(draft)
                                    }
                                    .testTag("studio_draft_item_${draft.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = File(draft.coverFilePath.ifBlank { draft.videoFilePath }),
                                        contentDescription = draft.caption.ifBlank { vString(R.string.drafts_untitled) },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.Black)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = draft.caption.ifBlank { vString(R.string.drafts_untitled) },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "${draft.durationSec}s" + if (draft.soundTitle.isNotBlank()) " · ${draft.soundTitle}" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.secondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteVideoDraft(draft.id) },
                                        modifier = Modifier.testTag("studio_delete_draft_${draft.id}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete_video), tint = tokens.tertiary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExitDuetConfirm) {
        AlertDialog(
            onDismissRequest = { showExitDuetConfirm = false },
            title = { Text(vString(R.string.duet_exit_confirm_title), fontWeight = FontWeight.Bold) },
            text = { Text(vString(R.string.duet_exit_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitDuetConfirm = false
                        viewModel.resetStudioEditor()
                        onClose()
                    },
                    modifier = Modifier.testTag("confirm_exit_duet_btn")
                ) {
                    Text(vString(R.string.duet_cancel_btn), color = tokens.tertiary)
                }
            },
            dismissButton = {
                Button(
                    onClick = { showExitDuetConfirm = false },
                    modifier = Modifier.testTag("stay_in_duet_btn")
                ) {
                    Text(vString(R.string.duet_exit_stay_btn))
                }
            }
        )
    }

    if (showSoundPicker) {
        val selectedCategory by viewModel.selectedAudioCategory.collectAsStateWithLifecycle()
        SoundPickerBottomSheet(
            sounds = sounds,
            trendingSongs = trendingSongs,
            cloudSounds = cloudSounds,
            selectedCategory = selectedCategory,
            isLoadingCloud = isLoadingCloud,
            cloudError = cloudError,
            onSearchCloud = { query, cat -> viewModel.searchCloudAudioLibrary(query, cat) },
            onSelectSound = { viewModel.setStudioSound(it) },
            onCreateSound = { title, artist, uri, dur ->
                viewModel.createSoundTrack(context, title, artist, uri, dur) { created ->
                    viewModel.setStudioSound(created)
                }
            },
            onDismiss = { showSoundPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPublishEditor(
    videoUri: Uri,
    coverUri: Uri?,
    selectedSound: SoundTrack?,
    selectedFilter: FaceFilterPreset,
    beautyIntensity: Float,
    caption: String,
    videoVolume: Float,
    musicVolume: Float,
    videoDurationMs: Long,
    videoSegments: List<VideoSegmentClip>,
    isExportingSegments: Boolean,
    segmentExportProgress: Int,
    uploadState: UploadStatus?,
    videoPrepLabel: String? = null,
    isEditingDraft: Boolean = false,
    isSavingDraft: Boolean = false,
    duetSource: VideoPost? = null,
    duetLayoutMode: DuetLayoutMode = DuetLayoutMode.SIDE_BY_SIDE,
    canSwitchDuetLayout: Boolean = false,
    onSelectDuetLayout: (DuetLayoutMode) -> Unit = {},
    onCaptionChange: (String) -> Unit,
    onVideoVolumeChange: (Float) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onSelectFilter: (FaceFilterPreset) -> Unit,
    onBeautyIntensityChange: (Float) -> Unit,
    onSegmentsChange: (List<VideoSegmentClip>) -> Unit,
    onApplySegments: () -> Unit,
    onShowWarning: (String) -> Unit,
    onPickCover: () -> Unit,
    onOpenSounds: () -> Unit,
    onDiscard: () -> Unit,
    onSaveDraft: (caption: String, originalVol: Float, musicVol: Float) -> Unit,
    onPublish: (caption: String, originalVol: Float, musicVol: Float) -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    var editorDetectedFaces by remember { mutableStateOf<List<NormalizedFaceLandmarks>>(emptyList()) }
    var isPreviewingSelected by remember(videoUri) { mutableStateOf(false) }
    var wasPreviewingSelected by remember(videoUri) { mutableStateOf(false) }
    var currentPlayheadMs by remember(videoUri) { mutableLongStateOf(0L) }

    val previewPlayer = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }
    var isPreviewPlaying by remember(videoUri) { mutableStateOf(false) }

    KeepScreenOnEffect(enabled = isPreviewPlaying)

    val musicPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    LaunchedEffect(previewPlayer, videoUri) {
        while (true) {
            currentPlayheadMs = previewPlayer.currentPosition.coerceAtLeast(0L)
            isPreviewPlaying = previewPlayer.isPlaying
            delay(120L)
        }
    }

    LaunchedEffect(isPreviewingSelected, videoSegments, videoUri) {
        if (isPreviewingSelected) {
            wasPreviewingSelected = true
            val clippedItems = VideoSegmentMath.selectedSegmentsInOrder(videoSegments).map { seg ->
                MediaItem.Builder()
                    .setUri(videoUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(seg.startMs.coerceAtLeast(0L))
                            .setEndPositionMs(
                                seg.endMs.coerceAtLeast(seg.startMs + VideoSegmentMath.MIN_SEGMENT_DURATION_MS)
                            )
                            .build()
                    )
                    .build()
            }
            if (clippedItems.isNotEmpty()) {
                previewPlayer.setMediaItems(clippedItems, true)
                previewPlayer.repeatMode = Player.REPEAT_MODE_ALL
                previewPlayer.prepare()
                previewPlayer.playWhenReady = true
            }
        } else if (wasPreviewingSelected) {
            wasPreviewingSelected = false
            previewPlayer.setMediaItem(MediaItem.fromUri(videoUri))
            previewPlayer.repeatMode = Player.REPEAT_MODE_ONE
            previewPlayer.prepare()
            previewPlayer.playWhenReady = true
        }
    }

    LaunchedEffect(selectedSound?.audioUrl) {
        val url = selectedSound?.audioUrl.orEmpty()
        musicPlayer.stop()
        if (url.isNotBlank()) {
            musicPlayer.setMediaItem(MediaItem.fromUri(url))
            musicPlayer.prepare()
            musicPlayer.playWhenReady = true
        }
    }

    LaunchedEffect(videoUri, selectedFilter) {
        if (selectedFilter == FaceFilterPreset.NONE) {
            editorDetectedFaces = emptyList()
            return@LaunchedEffect
        }
        val faces = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, videoUri)
                    val bmp = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                    if (bmp != null) {
                        FaceFilterProcessor.detectFacesInBitmap(bmp).also { bmp.recycle() }
                    } else {
                        emptyList()
                    }
                } finally {
                    retriever.release()
                }
            }.getOrDefault(emptyList())
        }
        editorDetectedFaces = faces
    }

    LaunchedEffect(videoVolume) {
        previewPlayer.volume = videoVolume
    }

    LaunchedEffect(musicVolume) {
        musicPlayer.volume = musicVolume
    }

    DisposableEffect(previewPlayer, musicPlayer) {
        onDispose {
            previewPlayer.release()
            musicPlayer.release()
        }
    }

    val isBusy = uploadState is UploadStatus.Progress || isSavingDraft || isExportingSegments

    BackHandler(enabled = duetSource != null) {
        if (!isBusy) {
            onDiscard()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.studio_publish)) },
                navigationIcon = {
                    IconButton(onClick = onDiscard) {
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (duetSource != null) {
                val isArabicUi = LocalLayoutDirection.current == LayoutDirection.Rtl
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.secondary.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_duet_info_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Splitscreen, contentDescription = null, tint = tokens.secondary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = vString(R.string.duet_banner_subtitle, duetSource.creatorUsername),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (canSwitchDuetLayout) {
                                Text(
                                    text = vString(R.string.duet_retake_btn),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { onDiscard() }
                                        .testTag("editor_retake_duet_btn")
                                )
                            } else {
                                Text(
                                    text = duetLayoutMode.localizedLabel(isArabicUi),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.secondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (canSwitchDuetLayout) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = duetLayoutMode == DuetLayoutMode.SIDE_BY_SIDE,
                                    onClick = { onSelectDuetLayout(DuetLayoutMode.SIDE_BY_SIDE) },
                                    label = { Text(vString(R.string.duet_layout_side_by_side)) },
                                    modifier = Modifier.testTag("editor_duet_side_by_side")
                                )
                                FilterChip(
                                    selected = duetLayoutMode == DuetLayoutMode.TOP_BOTTOM,
                                    onClick = { onSelectDuetLayout(DuetLayoutMode.TOP_BOTTOM) },
                                    label = { Text(vString(R.string.duet_layout_top_bottom)) },
                                    modifier = Modifier.testTag("editor_duet_top_bottom")
                                )
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as PlayerView).apply {
                            useController = true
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
                FaceFilterOverlayCanvas(
                    preset = selectedFilter,
                    faces = editorDetectedFaces,
                    scaleMode = ViewportScaleMode.FIT_CENTER,
                    beautyIntensity = beautyIntensity,
                    modifier = Modifier.fillMaxSize()
                )
            }

            VideoSegmentEditorPanel(
                videoUri = videoUri,
                durationMs = videoDurationMs,
                currentPositionMs = currentPlayheadMs,
                segments = videoSegments,
                isPreviewingSelected = isPreviewingSelected,
                isExporting = isExportingSegments,
                exportProgress = segmentExportProgress,
                isBusy = uploadState is UploadStatus.Progress || isSavingDraft,
                onSegmentsChange = { updated ->
                    isPreviewingSelected = false
                    onSegmentsChange(updated)
                },
                onSeekTo = { targetMs ->
                    if (isPreviewingSelected) {
                        isPreviewingSelected = false
                    }
                    previewPlayer.seekTo(targetMs)
                    currentPlayheadMs = targetMs
                },
                onTogglePreviewSelected = {
                    isPreviewingSelected = !isPreviewingSelected
                },
                onApplySegments = {
                    isPreviewingSelected = false
                    onApplySegments()
                },
                onShowWarning = onShowWarning
            )

            // Allow switching or removing face filters on gallery or recorded video before upload
            FaceFilterBar(
                selectedPreset = selectedFilter,
                onSelectPreset = onSelectFilter,
                beautyIntensity = beautyIntensity,
                onBeautyIntensityChange = onBeautyIntensityChange
            )

            OutlinedTextField(
                value = caption,
                onValueChange = onCaptionChange,
                label = { Text(vString(R.string.studio_caption_hint)) },
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_caption_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onPickCover,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(vString(R.string.studio_pick_cover), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenSounds,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_select_sound_btn")
                ) {
                    VyoraThemeIcon(
                        kind = VyoraThemeIconKind.MUSIC,
                        contentDescription = null,
                        size = 18.dp,
                        tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) MaterialTheme.colorScheme.primary else null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(selectedSound?.title ?: vString(R.string.studio_select_sound), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (coverUri != null) {
                AsyncImage(
                    model = coverUri,
                    contentDescription = "Selected Cover",
                    modifier = Modifier
                        .size(84.dp)
                        .clip(MaterialTheme.shapes.small)
                )
            }

            Column {
                Text(
                    text = vString(R.string.audio_original_volume, (videoVolume * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(value = videoVolume, onValueChange = onVideoVolumeChange)
            }

            if (selectedSound?.audioUrl?.isNotBlank() == true) {
                Column {
                    Text(
                        text = vString(R.string.audio_music_volume, (musicVolume * 100).toInt()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.secondary
                    )
                    Slider(value = musicVolume, onValueChange = onMusicVolumeChange)
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tokens.secondary.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_video_compression_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = tokens.secondary, modifier = Modifier.size(18.dp))
                    Text(
                        text = videoPrepLabel ?: vString(R.string.video_compression_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.secondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            when (uploadState) {
                is UploadStatus.Progress -> {
                    LinearProgressIndicator(
                        progress = { uploadState.percent / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = videoPrepLabel ?: vString(R.string.studio_uploading, uploadState.percent),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                is UploadStatus.Failed -> {
                    Text(uploadState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                else -> {}
            }

            OutlinedButton(
                onClick = { onSaveDraft(caption, videoVolume, musicVolume) },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_draft_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = vString(if (isEditingDraft) R.string.drafts_update_btn else R.string.drafts_save_btn),
                    style = MaterialTheme.typography.titleSmall
                )
            }

            Button(
                onClick = { onPublish(caption, videoVolume, musicVolume) },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("publish_video_button")
            ) {
                Text(vString(R.string.studio_publish), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
