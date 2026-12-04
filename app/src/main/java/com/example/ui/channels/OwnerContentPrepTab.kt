package com.example.ui.channels

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ChannelContentDraft
import com.example.data.model.SoundTrack
import com.example.data.model.VyoraChannel
import com.example.media.SlideshowTransition
import com.example.media.VideoSegmentClip
import com.example.media.VideoSegmentEditor
import com.example.media.VideoSegmentMath
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.SoundPickerBottomSheet
import com.example.ui.studio.VideoSegmentEditorPanel
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun OwnerContentPrepTab(
    channel: VyoraChannel,
    drafts: List<ChannelContentDraft>,
    isArabic: Boolean,
    isUploading: Boolean,
    uploadProgress: Int,
    isBusy: Boolean,
    isAdminActor: Boolean,
    viewModel: VyoraAppViewModel
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val scope = rememberCoroutineScope()

    val sounds by viewModel.sounds.collectAsStateWithLifecycle()
    val trendingSongs by viewModel.trendingSongs.collectAsStateWithLifecycle()
    val cloudSounds by viewModel.cloudAudioTracks.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedAudioCategory.collectAsStateWithLifecycle()
    val isLoadingCloud by viewModel.isLoadingCloudAudio.collectAsStateWithLifecycle()
    val cloudError by viewModel.cloudAudioError.collectAsStateWithLifecycle()

    var projectTitle by remember(channel.id) { mutableStateOf("") }
    var draftType by remember(channel.id) { mutableStateOf("video_montage") }
    var sourceVideoUri by remember(channel.id) { mutableStateOf<Uri?>(null) }
    var sourcePhotoUris by remember(channel.id) { mutableStateOf<List<Uri>>(emptyList()) }
    var videoDurationMs by remember(channel.id) { mutableLongStateOf(0L) }
    var videoSegments by remember(channel.id) { mutableStateOf<List<VideoSegmentClip>>(emptyList()) }
    var currentPlayheadMs by remember(channel.id) { mutableLongStateOf(0L) }
    var isPreviewingSelected by remember { mutableStateOf(false) }
    var isExportingSegments by remember { mutableStateOf(false) }
    var segmentExportProgress by remember { mutableStateOf(0) }

    var selectedAudioSourceUri by remember(channel.id) { mutableStateOf("") }
    var selectedAudioTitle by remember(channel.id) { mutableStateOf("") }
    var originalVolume by remember(channel.id) { mutableFloatStateOf(1f) }
    var musicVolume by remember(channel.id) { mutableFloatStateOf(0.85f) }
    var secondsPerPhoto by remember(channel.id) { mutableFloatStateOf(2.8f) }
    var transition by remember(channel.id) { mutableStateOf(SlideshowTransition.CROSSFADE) }
    var showSoundPicker by remember { mutableStateOf(false) }
    var pendingPublishDraft by remember { mutableStateOf<ChannelContentDraft?>(null) }

    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val previewPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }
    KeepScreenOnEffect(enabled = sourceVideoUri != null)

    DisposableEffect(previewPlayer) {
        onDispose {
            previewPlayer.stop()
            previewPlayer.release()
        }
    }

    LaunchedEffect(sourceVideoUri) {
        val uri = sourceVideoUri
        if (uri == null) {
            previewPlayer.stop()
            previewPlayer.clearMediaItems()
            videoDurationMs = 0L
            videoSegments = emptyList()
            return@LaunchedEffect
        }
        val probedMs = withContext(Dispatchers.IO) {
            runCatching {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(context, uri)
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                } finally {
                    r.release()
                }
            }.getOrDefault(0L)
        }.coerceAtLeast(3_000L)
        videoDurationMs = probedMs
        videoSegments = VideoSegmentMath.initialSegment(probedMs)
        previewPlayer.setMediaItem(MediaItem.fromUri(uri))
        previewPlayer.prepare()
        previewPlayer.playWhenReady = false
    }

    LaunchedEffect(sourceVideoUri, isPreviewingSelected) {
        if (sourceVideoUri == null) return@LaunchedEffect
        while (true) {
            currentPlayheadMs = previewPlayer.currentPosition.coerceAtLeast(0L)
            if (isPreviewingSelected) {
                val selected = videoSegments.filter { it.isSelected }
                if (selected.isNotEmpty()) {
                    val inside = selected.firstOrNull { currentPlayheadMs in it.startMs..it.endMs }
                    if (inside == null) {
                        val next = selected.firstOrNull { it.startMs > currentPlayheadMs } ?: selected.first()
                        previewPlayer.seekTo(next.startMs)
                    }
                }
            }
            delay(180L)
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CaptureVideo()
    ) { success ->
        val captured = pendingCaptureUri
        if (success && captured != null) {
            sourcePhotoUris = emptyList()
            sourceVideoUri = captured
            draftType = "camera_capture"
            if (projectTitle.isBlank()) {
                projectTitle = "تسجيل استوديو ${channel.name}"
            }
        }
    }

    fun launchCameraRecording() {
        val dir = File(context.cacheDir, "studio_captures").apply { mkdirs() }
        val outFile = File(dir, "ch_rec_${System.currentTimeMillis()}.mp4")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        pendingCaptureUri = uri
        captureVideoLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraRecording()
        } else {
            viewModel.showToast(context.getString(R.string.permission_camera_audio))
        }
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            sourcePhotoUris = emptyList()
            sourceVideoUri = uri
            draftType = "video_montage"
        }
    }

    val pickPhotosLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            sourceVideoUri = null
            sourcePhotoUris = uris
            draftType = "photo_slideshow"
        }
    }

    val nowMs = System.currentTimeMillis()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = AmberGold.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.MovieCreation, contentDescription = null, tint = AmberGold)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = vString(R.string.content_prep_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = vString(R.string.content_prep_retention_notice),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !isUploading && !isExportingSegments,
                            onClick = {
                                val hasCam = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) launchCameraRecording()
                                else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CrimsonError,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("content_prep_record_video_btn")
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = vString(R.string.content_prep_record_video_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        OutlinedButton(
                            enabled = !isUploading && !isExportingSegments,
                            onClick = {
                                pickVideoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("content_prep_pick_video_btn")
                        ) {
                            Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = vString(R.string.content_prep_pick_video_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        OutlinedButton(
                            enabled = !isUploading && !isExportingSegments,
                            onClick = {
                                pickPhotosLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("content_prep_pick_photos_btn")
                        ) {
                            Icon(Icons.Filled.Collections, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = vString(R.string.content_prep_pick_photos_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    val activeVideoUri = sourceVideoUri
                    if (activeVideoUri != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        player = previewPlayer
                                        useController = true
                                    }
                                },
                                update = { v -> if (v.player !== previewPlayer) v.player = previewPlayer },
                                onRelease = { v -> v.player = null },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        if (videoDurationMs > 0L) {
                            VideoSegmentEditorPanel(
                                videoUri = activeVideoUri,
                                durationMs = videoDurationMs,
                                currentPositionMs = currentPlayheadMs,
                                segments = videoSegments,
                                isPreviewingSelected = isPreviewingSelected,
                                isExporting = isExportingSegments,
                                exportProgress = segmentExportProgress,
                                isBusy = isUploading,
                                onSegmentsChange = { updated ->
                                    isPreviewingSelected = false
                                    videoSegments = updated
                                },
                                onSeekTo = { target ->
                                    isPreviewingSelected = false
                                    previewPlayer.seekTo(target)
                                    currentPlayheadMs = target
                                },
                                onTogglePreviewSelected = { isPreviewingSelected = !isPreviewingSelected },
                                onApplySegments = {
                                    scope.launch {
                                        isExportingSegments = true
                                        segmentExportProgress = 0
                                        VideoSegmentEditor.exportSelectedSegments(
                                            context = context.applicationContext,
                                            sourceUri = activeVideoUri,
                                            segments = videoSegments,
                                            onProgress = { segmentExportProgress = it }
                                        ).onSuccess { trimmedFile ->
                                            sourceVideoUri = Uri.fromFile(trimmedFile)
                                        }.onFailure { err ->
                                            viewModel.showToast(err.localizedMessage ?: "تعذر قص الفيديو")
                                        }
                                        isExportingSegments = false
                                    }
                                },
                                onShowWarning = { viewModel.showToast(it) }
                            )
                        }
                    }

                    if (sourcePhotoUris.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sourcePhotoUris, key = { it.toString() }) { pUri ->
                                Box(modifier = Modifier.size(88.dp)) {
                                    AsyncImage(
                                        model = pUri,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    IconButton(
                                        onClick = { sourcePhotoUris = sourcePhotoUris - pUri },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(28.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f)
                                        ) {
                                            Icon(
                                                Icons.Filled.Close,
                                                contentDescription = vString(R.string.delete),
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(3.dp).size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = vString(R.string.content_prep_photo_sec_label, secondsPerPhoto),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = secondsPerPhoto,
                            onValueChange = { secondsPerPhoto = it },
                            valueRange = 1.5f..6.0f
                        )

                        Text(
                            text = vString(R.string.content_prep_transition_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(SlideshowTransition.entries, key = { it.id }) { t ->
                                FilterChip(
                                    selected = transition == t,
                                    onClick = { transition = t },
                                    label = { Text("${t.emoji} ${t.localizedLabel(isArabic)}") }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = projectTitle,
                        onValueChange = { projectTitle = it },
                        label = { Text(vString(R.string.content_prep_project_title_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("content_prep_title_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            enabled = !isUploading,
                            onClick = { showSoundPicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("content_prep_pick_audio_btn")
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = selectedAudioTitle.ifBlank { vString(R.string.content_prep_pick_audio_btn) },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (selectedAudioSourceUri.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    selectedAudioSourceUri = ""
                                    selectedAudioTitle = ""
                                }
                            ) {
                                Text(vString(R.string.content_prep_clear_audio_btn), color = CrimsonError)
                            }
                        }
                    }

                    if (selectedAudioSourceUri.isNotBlank()) {
                        if (sourceVideoUri != null) {
                            Text(
                                text = vString(R.string.content_prep_original_vol_label, (originalVolume * 100).toInt()),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Slider(value = originalVolume, onValueChange = { originalVolume = it })
                        }
                        Text(
                            text = vString(R.string.content_prep_music_vol_label, (musicVolume * 100).toInt()),
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(value = musicVolume, onValueChange = { musicVolume = it })
                    }

                    if (isUploading) {
                        LinearProgressIndicator(
                            progress = { (uploadProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = vString(R.string.content_prep_saving_label, uploadProgress),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        enabled = !isUploading && !isExportingSegments &&
                            projectTitle.isNotBlank() &&
                            (sourceVideoUri != null || sourcePhotoUris.isNotEmpty()),
                        onClick = {
                            viewModel.saveChannelPreparedContentDraft(
                                context = context,
                                channel = channel,
                                title = projectTitle,
                                draftType = draftType,
                                sourceVideoUri = sourceVideoUri,
                                sourcePhotoUris = sourcePhotoUris,
                                videoSegments = videoSegments,
                                videoDurationMs = videoDurationMs,
                                audioSourceUri = selectedAudioSourceUri,
                                audioTitle = selectedAudioTitle,
                                originalVolume = originalVolume,
                                musicVolume = musicVolume,
                                secondsPerPhoto = secondsPerPhoto,
                                transition = transition,
                                onDone = {
                                    projectTitle = ""
                                    sourceVideoUri = null
                                    sourcePhotoUris = emptyList()
                                    videoSegments = emptyList()
                                    selectedAudioSourceUri = ""
                                    selectedAudioTitle = ""
                                }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("content_prep_save_draft_btn")
                    ) {
                        Text(vString(R.string.content_prep_save_draft_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text(
                text = vString(R.string.content_prep_saved_list_title, drafts.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (drafts.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Text(
                        text = vString(R.string.content_prep_empty_list),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(drafts, key = { "draft_${it.id}" }) { draft ->
                val daysLeft = draft.remainingDays(nowMs)
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.testTag("content_prep_draft_card_${draft.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (draft.thumbnailUrl.startsWith("https://")) {
                                AsyncImage(
                                    model = draft.thumbnailUrl,
                                    contentDescription = draft.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = tokens.primary.copy(alpha = 0.16f),
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.MovieCreation, contentDescription = null, tint = tokens.secondary)
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = draft.title,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append("${draft.durationSec}s")
                                        if (draft.audioTitle.isNotBlank()) append(" • ♪ ${draft.audioTitle}")
                                        if (draft.createdByName.isNotBlank()) append(" • ${draft.createdByName}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (daysLeft <= 1) CrimsonError.copy(alpha = 0.16f) else AmberGold.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = vString(R.string.content_prep_days_left_badge, daysLeft),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (daysLeft <= 1) CrimsonError else AmberGold,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.deleteChannelContentDraft(channel.id, draft.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("content_prep_delete_${draft.id}")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete), tint = CrimsonError)
                            }
                        }

                        Button(
                            enabled = !isBusy,
                            onClick = { pendingPublishDraft = draft },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldLive,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("content_prep_publish_${draft.id}")
                        ) {
                            Icon(Icons.Filled.LiveTv, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.content_prep_publish_now_btn), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showSoundPicker) {
        SoundPickerBottomSheet(
            sounds = sounds,
            trendingSongs = trendingSongs,
            cloudSounds = cloudSounds,
            selectedCategory = selectedCategory,
            isLoadingCloud = isLoadingCloud,
            cloudError = cloudError,
            onSearchCloud = { query, cat -> viewModel.searchCloudAudioLibrary(query, cat) },
            onSelectSound = { chosen: SoundTrack? ->
                if (chosen == null) {
                    selectedAudioSourceUri = ""
                    selectedAudioTitle = ""
                } else {
                    selectedAudioSourceUri = chosen.audioUrl
                    selectedAudioTitle = chosen.title
                }
            },
            onCreateSound = { title, artist, uri, dur ->
                viewModel.createSoundTrack(context, title, artist, uri, dur) { created ->
                    selectedAudioSourceUri = created.audioUrl
                    selectedAudioTitle = created.title
                }
            },
            onDismiss = { showSoundPicker = false }
        )
    }

    pendingPublishDraft?.let { draft ->
        DraftPublishScheduleDialog(
            draft = draft,
            isAdminActor = isAdminActor,
            isBusy = isBusy,
            onDismiss = { pendingPublishDraft = null },
            onConfirm = { startAtMs, overrideConflicts ->
                viewModel.publishChannelContentDraftToChannel(
                    channel = channel,
                    draft = draft,
                    scheduledStartAtMs = startAtMs,
                    allowConflictOverride = overrideConflicts,
                    onDone = { pendingPublishDraft = null }
                )
            }
        )
    }
}

@Composable
private fun DraftPublishScheduleDialog(
    draft: ChannelContentDraft,
    isAdminActor: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (startAtMs: Long, allowConflictOverride: Boolean) -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    var chosenStartAtMs by remember { mutableLongStateOf(System.currentTimeMillis() + 25_000L) }
    var overrideConflicts by remember { mutableStateOf(false) }
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd • HH:mm", Locale.getDefault()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = vString(R.string.content_prep_schedule_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = draft.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.secondary,
                    fontWeight = FontWeight.SemiBold
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = tokens.secondary)
                        Text(
                            text = formatter.format(Date(chosenStartAtMs)),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = chosenStartAtMs - System.currentTimeMillis() < 60_000L,
                            onClick = { chosenStartAtMs = System.currentTimeMillis() + 20_000L },
                            label = { Text(vString(R.string.content_prep_air_now_btn)) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = { chosenStartAtMs = System.currentTimeMillis() + 15L * 60_000L },
                            label = { Text("+15m") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = { chosenStartAtMs = System.currentTimeMillis() + 60L * 60_000L },
                            label = { Text("+1h") }
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = chosenStartAtMs }
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                cal.set(Calendar.YEAR, y)
                                cal.set(Calendar.MONTH, m)
                                cal.set(Calendar.DAY_OF_MONTH, d)
                                TimePickerDialog(
                                    context,
                                    { _, h, min ->
                                        cal.set(Calendar.HOUR_OF_DAY, h)
                                        cal.set(Calendar.MINUTE, min)
                                        cal.set(Calendar.SECOND, 0)
                                        chosenStartAtMs = cal.timeInMillis
                                    },
                                    cal.get(Calendar.HOUR_OF_DAY),
                                    cal.get(Calendar.MINUTE),
                                    true
                                ).show()
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(formatter.format(Date(chosenStartAtMs)))
                }

                if (isAdminActor) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(vString(R.string.vyora_tv_admin_override_conflict), modifier = Modifier.weight(1f))
                        Switch(checked = overrideConflicts, onCheckedChange = { overrideConflicts = it })
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(vString(R.string.dismiss))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = !isBusy,
                        onClick = { onConfirm(chosenStartAtMs, overrideConflicts) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("content_prep_confirm_publish_btn")
                    ) {
                        Text(vString(R.string.content_prep_schedule_confirm_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
