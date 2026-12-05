package com.example.ui.channels

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Save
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
import com.example.media.MontageCredits
import com.example.media.MontageRenderResult
import com.example.media.MontageSceneInput
import com.example.media.MontageStyleTemplate
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.SoundPickerBottomSheet
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun OwnerMontageTab(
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

    val isRendering by viewModel.isMontageRendering.collectAsStateWithLifecycle()
    val renderProgress by viewModel.montageRenderProgress.collectAsStateWithLifecycle()
    val assembledResult by viewModel.assembledMontageResult.collectAsStateWithLifecycle()

    var scenes by remember(channel.id) { mutableStateOf<List<MontageSceneInput>>(emptyList()) }
    var selectedTemplate by remember(channel.id) { mutableStateOf(MontageStyleTemplate.FILM) }

    var workTitle by remember(channel.id) { mutableStateOf("") }
    var episodeLabel by remember(channel.id) { mutableStateOf("") }
    var leadActor by remember(channel.id) { mutableStateOf("") }
    var leadActress by remember(channel.id) { mutableStateOf("") }
    var actorDraftInput by remember(channel.id) { mutableStateOf("") }
    var actorsList by remember(channel.id) { mutableStateOf<List<String>>(emptyList()) }
    var guests by remember(channel.id) { mutableStateOf("") }
    var honorGuests by remember(channel.id) { mutableStateOf("") }
    var director by remember(channel.id) { mutableStateOf("") }
    var distributor by remember(channel.id) { mutableStateOf("") }

    var soundTargetSceneId by remember { mutableStateOf<String?>(null) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBroadcastDraft by remember { mutableStateOf<ChannelContentDraft?>(null) }
    var pendingBroadcastMontage by remember { mutableStateOf<MontageRenderResult?>(null) }

    val previewPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }
    KeepScreenOnEffect(enabled = assembledResult != null || isRendering)

    DisposableEffect(previewPlayer) {
        onDispose {
            previewPlayer.stop()
            previewPlayer.release()
        }
    }

    LaunchedEffect(assembledResult?.outputFile?.absolutePath) {
        val file = assembledResult?.outputFile
        if (file != null && file.exists()) {
            previewPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            previewPlayer.prepare()
            previewPlayer.playWhenReady = false
        } else {
            previewPlayer.stop()
            previewPlayer.clearMediaItems()
        }
    }

    suspend fun probeVideoDurationSec(uri: Uri): Long = withContext(Dispatchers.IO) {
        runCatching {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                (ms / 1000L).coerceAtLeast(1L)
            } finally {
                r.release()
            }
        }.getOrDefault(5L)
    }

    val captureSceneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CaptureVideo()
    ) { success ->
        val captured = pendingCaptureUri
        if (success && captured != null) {
            scope.launch {
                val durSec = probeVideoDurationSec(captured)
                val nextIndex = scenes.size + 1
                scenes = scenes + MontageSceneInput(
                    id = "cam_${UUID.randomUUID()}",
                    title = if (isArabic) "شط مصور $nextIndex" else "Shot $nextIndex",
                    mediaUri = captured.toString(),
                    durationSec = durSec
                )
            }
        }
    }

    fun launchCameraForScene() {
        runCatching {
            val dir = File(context.cacheDir, "montage_captures").apply { mkdirs() }
            val outFile = File(dir, "shot_${System.currentTimeMillis()}.mp4")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            pendingCaptureUri = uri
            captureSceneLauncher.launch(uri)
        }.onFailure { err ->
            viewModel.showToast(err.localizedMessage ?: "تعذر فتح الكاميرا للتصوير")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraForScene()
        } else {
            viewModel.showToast(context.getString(R.string.permission_camera_audio))
        }
    }

    val pickClipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val durSec = probeVideoDurationSec(uri)
                val nextIndex = scenes.size + 1
                scenes = scenes + MontageSceneInput(
                    id = "clip_${UUID.randomUUID()}",
                    title = if (isArabic) "لقطة مرفوعة $nextIndex" else "Clip $nextIndex",
                    mediaUri = uri.toString(),
                    durationSec = durSec
                )
            }
        }
    }

    val nowMs = System.currentTimeMillis()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Studio Overview
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.primary.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = vString(R.string.montage_studio_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.secondary
                    )
                    Text(
                        text = vString(R.string.montage_studio_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Direct Capture / Upload Shot Buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !isRendering && !isUploading,
                    onClick = {
                        val hasCam = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCam) launchCameraForScene()
                        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("montage_capture_scene_btn")
                ) {
                    Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = vString(R.string.montage_capture_scene_btn),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    enabled = !isRendering && !isUploading,
                    onClick = {
                        pickClipLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("montage_pick_scene_btn")
                ) {
                    Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = vString(R.string.montage_pick_scene_btn),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Section 1: Available Saved Projects & Clips (former Saved Projects moved here)
        item {
            Text(
                text = vString(R.string.montage_pool_title, drafts.size),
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
                        text = vString(R.string.montage_pool_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(drafts, key = { "montage_pool_${it.id}" }) { draft ->
                val daysLeft = draft.remainingDays(nowMs)
                val isAssembled = draft.draftType == "assembled_montage"
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (isAssembled) AmberGold.copy(alpha = 0.55f) else tokens.primary.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.testTag("montage_draft_card_${draft.id}")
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
                                        if (isAssembled) append(" • ${context.getString(R.string.montage_badge_assembled)}")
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
                                    .testTag("montage_delete_draft_${draft.id}")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete), tint = CrimsonError)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                enabled = !isRendering && !isUploading,
                                onClick = {
                                    scenes = scenes + MontageSceneInput(
                                        id = "draft_${draft.id}_${UUID.randomUUID().toString().take(6)}",
                                        title = draft.title,
                                        mediaUri = draft.mediaUrl,
                                        durationSec = draft.durationSec
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("montage_add_draft_scene_${draft.id}")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = vString(R.string.montage_add_scene_btn),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                enabled = !isBusy && !isRendering,
                                onClick = { viewModel.saveDraftToPhone(context, draft) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("montage_save_draft_phone_${draft.id}")
                            ) {
                                Icon(
                                    Icons.Filled.Download,
                                    contentDescription = vString(R.string.montage_save_phone_short_btn),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Button(
                                enabled = !isBusy && !isRendering,
                                onClick = { pendingBroadcastDraft = draft },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldLive,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("montage_publish_draft_${draft.id}")
                            ) {
                                Icon(
                                    Icons.Filled.LiveTv,
                                    contentDescription = vString(R.string.content_prep_publish_now_btn),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Selected Scenes Timeline + Independent Soundtrack Per Scene
        item {
            Text(
                text = vString(R.string.montage_timeline_title, scenes.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (scenes.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    )
                ) {
                    Text(
                        text = vString(R.string.montage_timeline_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            itemsIndexed(scenes, key = { _, item -> item.id }) { idx, scene ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, tokens.secondary.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("montage_timeline_scene_${idx}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = tokens.secondary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tokens.secondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = vString(R.string.montage_scene_label, idx + 1, scene.title),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (scene.soundtrackTitle.isNotBlank()) {
                                        "${scene.durationSec}s • ${vString(R.string.montage_scene_music_selected, scene.soundtrackTitle)}"
                                    } else {
                                        "${scene.durationSec}s"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                enabled = idx > 0 && !isRendering,
                                onClick = {
                                    if (idx > 0) {
                                        val mutable = scenes.toMutableList()
                                        val item = mutable.removeAt(idx)
                                        mutable.add(idx - 1, item)
                                        scenes = mutable
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                            }
                            IconButton(
                                enabled = idx < scenes.lastIndex && !isRendering,
                                onClick = {
                                    if (idx < scenes.lastIndex) {
                                        val mutable = scenes.toMutableList()
                                        val item = mutable.removeAt(idx)
                                        mutable.add(idx + 1, item)
                                        scenes = mutable
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                            }
                            IconButton(
                                enabled = !isRendering,
                                onClick = { scenes = scenes.filterNot { it.id == scene.id } },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = vString(R.string.delete), tint = CrimsonError)
                            }
                        }

                        // Per-scene soundtrack selection BEFORE merging
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                enabled = !isRendering,
                                onClick = { soundTargetSceneId = scene.id },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("montage_scene_sound_btn_${idx}")
                            ) {
                                Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = scene.soundtrackTitle.ifBlank { vString(R.string.montage_scene_pick_music_btn) },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (scene.soundtrackUrl.isNotBlank()) {
                                IconButton(
                                    enabled = !isRendering,
                                    onClick = {
                                        scenes = scenes.map {
                                            if (it.id == scene.id) it.copy(soundtrackUrl = "", soundtrackTitle = "") else it
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = vString(R.string.content_prep_clear_audio_btn),
                                        tint = CrimsonError
                                    )
                                }
                            }
                        }

                        if (scene.soundtrackUrl.isNotBlank()) {
                            Text(
                                text = vString(R.string.montage_scene_orig_vol, (scene.originalVolume * 100).toInt()),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Slider(
                                enabled = !isRendering,
                                value = scene.originalVolume,
                                onValueChange = { vol ->
                                    scenes = scenes.map { if (it.id == scene.id) it.copy(originalVolume = vol) else it }
                                },
                                valueRange = 0f..1f
                            )
                            Text(
                                text = vString(R.string.montage_scene_music_vol, (scene.musicVolume * 100).toInt()),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Slider(
                                enabled = !isRendering,
                                value = scene.musicVolume,
                                onValueChange = { vol ->
                                    scenes = scenes.map { if (it.id == scene.id) it.copy(musicVolume = vol) else it }
                                },
                                valueRange = 0f..1f
                            )
                        }
                    }
                }
            }
        }

        // Section 3: Visual Template Choice (Film / Series / Classic Cinema)
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = vString(R.string.montage_template_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(MontageStyleTemplate.entries.toList(), key = { it.key }) { tmpl ->
                            FilterChip(
                                selected = selectedTemplate == tmpl,
                                onClick = { if (!isRendering) selectedTemplate = tmpl },
                                label = { Text("${tmpl.emoji} ${tmpl.localizedLabel(isArabic)}") },
                                modifier = Modifier.testTag("montage_template_chip_${tmpl.key}")
                            )
                        }
                    }

                    Text(
                        text = when (selectedTemplate) {
                            MontageStyleTemplate.FILM -> vString(R.string.montage_template_film_desc)
                            MontageStyleTemplate.SERIES -> vString(R.string.montage_template_series_desc)
                            MontageStyleTemplate.CLASSIC_CINEMA -> vString(R.string.montage_template_classic_desc)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.secondary
                    )
                }
            }
        }

        // Section 4: Mandatory Intro ("omran Group للأنتاج الفنى تقدم") & Full Cast / Crew Credits
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = vString(R.string.montage_credits_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("montage_mandatory_intro_preview")
                    ) {
                        Text(
                            text = vString(R.string.montage_mandatory_intro_badge),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = AmberGold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    OutlinedTextField(
                        value = workTitle,
                        onValueChange = { workTitle = it },
                        label = { Text(vString(R.string.montage_field_title)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("montage_field_title")
                    )

                    if (selectedTemplate == MontageStyleTemplate.SERIES) {
                        OutlinedTextField(
                            value = episodeLabel,
                            onValueChange = { episodeLabel = it },
                            label = { Text(vString(R.string.montage_field_episode)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("montage_field_episode")
                        )
                    }

                    OutlinedTextField(
                        value = leadActor,
                        onValueChange = { leadActor = it },
                        label = { Text(vString(R.string.montage_field_actor)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("montage_field_actor")
                    )

                    OutlinedTextField(
                        value = leadActress,
                        onValueChange = { leadActress = it },
                        label = { Text(vString(R.string.montage_field_actress)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("montage_field_actress")
                    )

                    // Multi-artist Actors section (sequential appearance during Opening Intro)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.secondary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, tokens.secondary.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = vString(R.string.montage_field_actors_title, actorsList.size),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = tokens.secondary
                            )
                            Text(
                                text = vString(R.string.montage_actors_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = actorDraftInput,
                                    onValueChange = { actorDraftInput = it },
                                    label = { Text(vString(R.string.montage_field_actor_input_label)) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("montage_field_actors_input")
                                )
                                Button(
                                    enabled = !isRendering && actorDraftInput.trim().isNotBlank(),
                                    onClick = {
                                        val entries = actorDraftInput
                                            .split(",", "،", "\n")
                                            .map { it.trim() }
                                            .filter { it.isNotBlank() }
                                        if (entries.isNotEmpty()) {
                                            actorsList = (actorsList + entries).distinct()
                                            actorDraftInput = ""
                                        }
                                    },
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("montage_add_actor_btn")
                                ) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = vString(R.string.montage_add_actor_btn),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(vString(R.string.montage_add_actor_btn), fontWeight = FontWeight.Bold)
                                }
                            }

                            actorsList.forEachIndexed { actorIdx, actorName ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("montage_actor_chip_$actorIdx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "${actorIdx + 1}. $actorName",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            enabled = actorIdx > 0 && !isRendering,
                                            onClick = {
                                                val mutable = actorsList.toMutableList()
                                                val item = mutable.removeAt(actorIdx)
                                                mutable.add(actorIdx - 1, item)
                                                actorsList = mutable
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Move actor up")
                                        }
                                        IconButton(
                                            enabled = actorIdx < actorsList.lastIndex && !isRendering,
                                            onClick = {
                                                val mutable = actorsList.toMutableList()
                                                val item = mutable.removeAt(actorIdx)
                                                mutable.add(actorIdx + 1, item)
                                                actorsList = mutable
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Move actor down")
                                        }
                                        IconButton(
                                            enabled = !isRendering,
                                            onClick = { actorsList = actorsList.filterIndexed { i, _ -> i != actorIdx } },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Close,
                                                contentDescription = vString(R.string.delete),
                                                tint = CrimsonError
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = guests,
                        onValueChange = { guests = it },
                        label = { Text(vString(R.string.montage_field_guests)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("montage_field_guests")
                    )

                    OutlinedTextField(
                        value = honorGuests,
                        onValueChange = { honorGuests = it },
                        label = { Text(vString(R.string.montage_field_honor_guests)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("montage_field_honor_guests")
                    )

                    OutlinedTextField(
                        value = director,
                        onValueChange = { director = it },
                        label = { Text(vString(R.string.montage_field_director)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("montage_field_director")
                    )

                    OutlinedTextField(
                        value = distributor,
                        onValueChange = { distributor = it },
                        label = { Text(vString(R.string.montage_field_distributor)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("montage_field_distributor")
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldLive.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.32f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = vString(
                                R.string.montage_outro_notice_badge,
                                workTitle.trim().ifBlank { vString(R.string.montage_field_title) }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldLive,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    if (isRendering) {
                        LinearProgressIndicator(
                            progress = { (renderProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = vString(R.string.montage_rendering_progress, renderProgress),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        enabled = !isRendering && !isUploading && scenes.isNotEmpty() && workTitle.isNotBlank(),
                        onClick = {
                            val pendingTypedActors = actorDraftInput
                                .split(",", "،", "\n")
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                            val finalActors = (actorsList + pendingTypedActors).distinct()
                            viewModel.assembleChannelMontage(
                                context = context,
                                scenes = scenes,
                                template = selectedTemplate,
                                credits = MontageCredits(
                                    title = workTitle,
                                    leadActor = leadActor,
                                    leadActress = leadActress,
                                    actors = finalActors,
                                    guests = guests,
                                    honorGuests = honorGuests,
                                    director = director,
                                    distributor = distributor,
                                    episodeLabel = episodeLabel
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("montage_assemble_btn")
                    ) {
                        Text(
                            text = vString(R.string.montage_assemble_btn),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Section 5: Rendered Full Movie Preview + 3 Post-Assembly Actions
        assembledResult?.let { result ->
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, EmeraldLive.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("montage_output_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = vString(R.string.montage_output_ready_title, result.durationSec.toInt()),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldLive
                            )
                            IconButton(
                                enabled = !isUploading,
                                onClick = { viewModel.clearAssembledMontage() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = vString(R.string.dismiss))
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        useController = true
                                        player = previewPlayer
                                    }
                                },
                                update = { pv ->
                                    if (pv.player !== previewPlayer) pv.player = previewPlayer
                                },
                                modifier = Modifier.fillMaxSize()
                            )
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

                        // Action 1: Upload to Channel Broadcast Schedule
                        Button(
                            enabled = !isUploading && !isBusy,
                            onClick = { pendingBroadcastMontage = result },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldLive,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("montage_publish_broadcast_btn")
                        ) {
                            Icon(Icons.Filled.LiveTv, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.montage_action_publish_broadcast), fontWeight = FontWeight.Bold)
                        }

                        // Action 2: Save on Phone
                        OutlinedButton(
                            enabled = !isUploading && !isBusy,
                            onClick = { viewModel.saveAssembledMontageToPhone(context, result) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("montage_save_phone_btn")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.montage_action_save_phone), fontWeight = FontWeight.Bold)
                        }

                        // Action 3: Keep in Montage Section for 7 Days Before Auto-Deletion
                        Button(
                            enabled = !isUploading && !isBusy,
                            onClick = {
                                viewModel.keepAssembledMontageAsDraft(
                                    context = context,
                                    channel = channel,
                                    result = result,
                                    onDone = { viewModel.clearAssembledMontage() }
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberGold.copy(alpha = 0.22f),
                                contentColor = AmberGold
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("montage_keep_draft_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.montage_action_keep_draft), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Per-Scene Soundtrack Picker
    soundTargetSceneId?.let { targetSceneId ->
        SoundPickerBottomSheet(
            sounds = sounds,
            trendingSongs = trendingSongs,
            cloudSounds = cloudSounds,
            selectedCategory = selectedCategory,
            isLoadingCloud = isLoadingCloud,
            cloudError = cloudError,
            onSearchCloud = { query, cat -> viewModel.searchCloudAudioLibrary(query, cat) },
            onSelectSound = { chosen: SoundTrack? ->
                scenes = scenes.map { sc ->
                    if (sc.id == targetSceneId) {
                        if (chosen == null) {
                            sc.copy(soundtrackUrl = "", soundtrackTitle = "")
                        } else {
                            sc.copy(soundtrackUrl = chosen.audioUrl, soundtrackTitle = chosen.title)
                        }
                    } else sc
                }
            },
            onCreateSound = { title, artist, uri, dur ->
                viewModel.createSoundTrack(context, title, artist, uri, dur) { created ->
                    scenes = scenes.map { sc ->
                        if (sc.id == targetSceneId) {
                            sc.copy(soundtrackUrl = created.audioUrl, soundtrackTitle = created.title)
                        } else sc
                    }
                }
            },
            onDismiss = { soundTargetSceneId = null }
        )
    }

    // Broadcast Schedule Dialog for Saved Pool Drafts
    pendingBroadcastDraft?.let { draft ->
        MontageScheduleDialog(
            itemTitle = draft.title,
            isAdminActor = isAdminActor,
            isBusy = isBusy || isUploading,
            onDismiss = { pendingBroadcastDraft = null },
            onConfirm = { startAtMs, overrideConflicts ->
                viewModel.publishChannelContentDraftToChannel(
                    channel = channel,
                    draft = draft,
                    scheduledStartAtMs = startAtMs,
                    allowConflictOverride = overrideConflicts,
                    onDone = { pendingBroadcastDraft = null }
                )
            }
        )
    }

    // Broadcast Schedule Dialog for Newly Assembled Montage Movie
    pendingBroadcastMontage?.let { result ->
        MontageScheduleDialog(
            itemTitle = result.credits.resolvedTitle(),
            isAdminActor = isAdminActor,
            isBusy = isBusy || isUploading,
            onDismiss = { pendingBroadcastMontage = null },
            onConfirm = { startAtMs, overrideConflicts ->
                pendingBroadcastMontage = null
                viewModel.publishAssembledMontageToBroadcast(
                    context = context,
                    channel = channel,
                    result = result,
                    scheduledStartAtMs = startAtMs,
                    allowConflictOverride = overrideConflicts,
                    onDone = { viewModel.clearAssembledMontage() }
                )
            }
        )
    }
}

@Composable
private fun MontageScheduleDialog(
    itemTitle: String,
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
                    text = itemTitle,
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
                            .testTag("montage_confirm_publish_btn")
                    ) {
                        Text(vString(R.string.content_prep_schedule_confirm_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
