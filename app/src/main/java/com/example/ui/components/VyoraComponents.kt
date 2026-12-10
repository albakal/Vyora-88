package com.example.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Interests
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.InterestCatalog
import com.example.data.model.SoundTrack
import com.example.data.model.TrendingSong
import com.example.media.CloudSongCategory
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import kotlinx.coroutines.delay

@Composable
fun VyoraAvatar(
    avatarUrl: String,
    name: String,
    size: Dp = 44.dp,
    isLive: Boolean = false,
    hasActiveStory: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val tokens = VyoraTheme.tokens
    val ringColors = when {
        isLive -> listOf(tokens.tertiary, tokens.primary)
        hasActiveStory -> listOf(tokens.secondary, tokens.primary, tokens.tertiary)
        else -> listOf(tokens.primary, tokens.secondary)
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .border(
                width = if (isLive || hasActiveStory) 2.5.dp else 2.dp,
                brush = Brush.linearGradient(ringColors),
                shape = CircleShape
            )
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (avatarUrl.isNotBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = name.trim().take(1).uppercase().ifBlank { "V" },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun VerifiedBlueBadge(
    modifier: Modifier = Modifier,
    size: Dp = 16.dp
) {
    Icon(
        imageVector = Icons.Filled.Verified,
        contentDescription = vString(R.string.verified_badge_cd),
        tint = VerifiedBlue,
        modifier = modifier.size(size)
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InterestsPickerBottomSheet(
    initialSelection: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    isOnboarding: Boolean = false
) {
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    var selectedIds by remember(initialSelection) {
        mutableStateOf(initialSelection.toSet())
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = VyoraTheme.tokens.primary.copy(alpha = 0.2f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Interests,
                            contentDescription = null,
                            tint = VyoraTheme.tokens.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isOnboarding) vString(R.string.interests_onboarding_title) else vString(R.string.interests_picker_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = vString(R.string.interests_picker_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VyoraTheme.tokens.secondary.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = vString(R.string.interests_selected_count, selectedIds.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = VyoraTheme.tokens.secondary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("interests_chip_list"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InterestCatalog.topics.forEach { topic ->
                    val isSelected = topic.id in selectedIds
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedIds = if (isSelected) {
                                selectedIds - topic.id
                            } else if (selectedIds.size < 20) {
                                selectedIds + topic.id
                            } else {
                                selectedIds
                            }
                        },
                        leadingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        label = {
                            Text(
                                text = "${topic.emoji} ${topic.localizedLabel(isArabic)}",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("interest_chip_${topic.id}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isOnboarding) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("skip_interests_button")
                    ) {
                        Text(vString(R.string.interests_skip_btn))
                    }
                } else {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("skip_interests_button")
                    ) {
                        Text(vString(R.string.cancel_action))
                    }
                }
                Button(
                    onClick = { onSave(selectedIds.toList()) },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("save_interests_button")
                ) {
                    Text(vString(R.string.interests_save_btn))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
fun VyoraEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun VyoraEmptyState(
    iconKind: VyoraThemeIconKind,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                VyoraThemeIcon(
                    kind = iconKind,
                    contentDescription = null,
                    size = 38.dp,
                    isSelected = true,
                    tintOverride = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun ReportDialog(
    onDismiss: () -> Unit,
    onSubmit: (reason: String, details: String) -> Unit,
    onHideVideo: (() -> Unit)? = null,
    onBlockUser: (() -> Unit)? = null
) {
    val reasonIndecent = vString(R.string.report_reason_indecent)
    val reasonImpersonation = vString(R.string.report_reason_impersonation)
    val reasonBullying = vString(R.string.report_reason_bullying)
    val reasonProfanity = vString(R.string.report_reason_profanity)
    val reasonSpam = vString(R.string.report_reason_spam)
    val reasons = listOf(
        "indecent" to reasonIndecent,
        "impersonation" to reasonImpersonation,
        "bullying" to reasonBullying,
        "profanity" to reasonProfanity,
        "spam" to reasonSpam
    )
    var selectedReason by remember { mutableStateOf<String?>(null) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Report, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(vString(R.string.report_reason_required_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onHideVideo != null) {
                    OutlinedButton(
                        onClick = {
                            onHideVideo()
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.hide_video_opt))
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                if (onBlockUser != null) {
                    OutlinedButton(
                        onClick = {
                            onBlockUser()
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.block_user))
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = vString(R.string.report_reason_required_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selectedReason == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                reasons.forEach { (key, reasonLabel) ->
                    val isSelected = selectedReason == reasonLabel
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                                else Color.Transparent
                            )
                            .clickable { selectedReason = reasonLabel }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("report_reason_$key"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { selectedReason = reasonLabel }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = reasonLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Details (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = selectedReason ?: return@Button
                    onSubmit(chosen, details)
                },
                enabled = selectedReason != null,
                modifier = Modifier.testTag("report_submit_button")
            ) {
                Text(vString(R.string.send))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.dismiss))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPickerBottomSheet(
    sounds: List<SoundTrack>,
    trendingSongs: List<TrendingSong> = emptyList(),
    cloudSounds: List<SoundTrack> = emptyList(),
    selectedCategory: CloudSongCategory = CloudSongCategory.ALL,
    isLoadingCloud: Boolean = false,
    cloudError: String? = null,
    onSearchCloud: (String, CloudSongCategory) -> Unit = { _, _ -> },
    onSelectSound: (SoundTrack?) -> Unit,
    onCreateSound: (title: String, artist: String, audioUri: Uri?, durationSec: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Cloud Trending, 1 = Platform, 2 = My Audio
    var cloudQuery by remember { mutableStateOf("") }
    var activeCategory by remember(selectedCategory) { mutableStateOf(selectedCategory) }
    var previewingId by remember { mutableStateOf<String?>(null) }

    var newTitle by remember { mutableStateOf("") }
    var newArtist by remember { mutableStateOf("") }
    var pickedAudioUri by remember { mutableStateOf<Uri?>(null) }
    var pickedFileName by remember { mutableStateOf("") }

    val previewPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    KeepScreenOnEffect(enabled = previewingId != null)

    DisposableEffect(previewPlayer) {
        onDispose {
            previewPlayer.stop()
            previewPlayer.release()
        }
    }

    LaunchedEffect(cloudQuery, activeCategory) {
        delay(280L)
        onSearchCloud(cloudQuery, activeCategory)
    }

    val mergedTrendingSounds = remember(trendingSongs, cloudSounds, cloudQuery, activeCategory) {
        val q = cloudQuery.trim().lowercase()
        val curatedMatches = trendingSongs
            .filter { it.isActive && activeCategory.matchesGenre(it.genre) }
            .filter {
                q.isEmpty() ||
                    it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.genre.lowercase().contains(q)
            }
            .mapIndexed { idx, song ->
                val rank = if (song.trendRank > 0L) song.trendRank.toInt() else idx + 1
                Triple(song.toSoundTrack(), rank, true)
            }
        val cloudOffset = curatedMatches.size
        val liveCloudMatches = cloudSounds
            .filter { cloud -> curatedMatches.none { it.first.id == cloud.id } }
            .mapIndexed { idx, sound ->
                Triple(sound, cloudOffset + idx + 1, false)
            }
        curatedMatches + liveCloudMatches
    }

    val audioFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pickedAudioUri = uri
            pickedFileName = resolveDisplayFileName(context, uri)
            if (newTitle.isBlank()) {
                newTitle = pickedFileName.substringBeforeLast('.').take(40)
            }
        }
    }

    fun togglePreview(sound: SoundTrack) {
        if (sound.audioUrl.isBlank()) return
        if (previewingId == sound.id) {
            previewPlayer.pause()
            previewingId = null
        } else {
            previewPlayer.setMediaItem(MediaItem.fromUri(sound.audioUrl))
            previewPlayer.prepare()
            previewPlayer.playWhenReady = true
            previewingId = sound.id
        }
    }

    ModalBottomSheet(onDismissRequest = {
        previewPlayer.pause()
        onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = vString(R.string.trending_songs_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Original sound reset option
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        previewPlayer.pause()
                        onSelectSound(null)
                        onDismiss()
                    }
                    .testTag("select_original_sound_btn")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(vString(R.string.studio_original_sound), style = MaterialTheme.typography.titleMedium)
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(vString(R.string.trending_songs_tab), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(vString(R.string.audio_tab_platform), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(vString(R.string.audio_tab_upload_file), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }

            when (selectedTab) {
                0 -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldLive.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Cloud, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(18.dp))
                            Text(
                                text = vString(R.string.trending_songs_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldLive,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cloud_audio_categories_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(CloudSongCategory.entries) { cat ->
                            FilterChip(
                                selected = activeCategory == cat,
                                onClick = { activeCategory = cat },
                                label = { Text(vString(cat.labelResId), maxLines = 1) },
                                modifier = Modifier.testTag("audio_cat_chip_${cat.id}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = cloudQuery,
                        onValueChange = { cloudQuery = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        placeholder = { Text(vString(R.string.audio_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cloud_audio_search_input")
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                    ) {
                        when {
                            isLoadingCloud && mergedTrendingSounds.isEmpty() -> {
                                CircularProgressIndicator(
                                    color = VyoraTheme.tokens.secondary,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                            cloudError != null && mergedTrendingSounds.isEmpty() -> {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(cloudError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                                    OutlinedButton(onClick = { onSearchCloud(cloudQuery, activeCategory) }) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(vString(R.string.retry))
                                    }
                                }
                            }
                            mergedTrendingSounds.isEmpty() -> {
                                Text(
                                    text = vString(R.string.audio_no_results),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.Center),
                                    textAlign = TextAlign.Center
                                )
                            }
                            else -> {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(mergedTrendingSounds, key = { it.first.id }) { (sound, rank, _) ->
                                        SoundTrackRow(
                                            sound = sound,
                                            trendRank = rank,
                                            isPlaying = previewingId == sound.id,
                                            onTogglePlay = { togglePreview(sound) },
                                            onSelect = {
                                                previewPlayer.pause()
                                                onSelectSound(sound)
                                                onDismiss()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sounds, key = { it.id }) { sound ->
                            SoundTrackRow(
                                sound = sound,
                                isPlaying = previewingId == sound.id,
                                onTogglePlay = { togglePreview(sound) },
                                onSelect = {
                                    previewPlayer.pause()
                                    onSelectSound(sound)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
                2 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { audioFilePicker.launch("audio/*") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pick_audio_file_btn")
                        ) {
                            Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (pickedFileName.isNotBlank()) {
                                    vString(R.string.audio_file_selected, pickedFileName)
                                } else {
                                    vString(R.string.audio_pick_file_btn)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            label = { Text("Sound Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newArtist,
                            onValueChange = { newArtist = it },
                            label = { Text("Artist / Creator") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (newTitle.isNotBlank()) {
                                    onCreateSound(
                                        newTitle.trim(),
                                        newArtist.trim().ifBlank { "VYORA Studio" },
                                        pickedAudioUri,
                                        30L
                                    )
                                    newTitle = ""
                                    newArtist = ""
                                    pickedAudioUri = null
                                    pickedFileName = ""
                                    onDismiss()
                                }
                            },
                            enabled = newTitle.isNotBlank() && pickedAudioUri != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("upload_custom_sound_btn")
                        ) {
                            Text(vString(R.string.add_sound))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SoundTrackRow(
    sound: SoundTrack,
    trendRank: Int? = null,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onSelect: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .testTag("sound_track_${sound.id}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trendRank != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (trendRank <= 3) AmberGold.copy(alpha = 0.22f) else VyoraTheme.tokens.primary.copy(alpha = 0.18f),
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Text(
                        text = "#$trendRank",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (trendRank <= 3) AmberGold else VyoraTheme.tokens.secondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
            IconButton(
                onClick = onTogglePlay,
                enabled = sound.audioUrl.isNotBlank(),
                modifier = Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPlaying) VyoraTheme.tokens.tertiary.copy(alpha = 0.25f)
                            else VyoraTheme.tokens.primary.copy(alpha = 0.22f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = if (isPlaying) VyoraTheme.tokens.tertiary else VyoraTheme.tokens.primary
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sound.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subLine = buildString {
                    append(sound.artist)
                    append(" • ")
                    append("${sound.durationSec}s")
                    if (sound.category.isNotBlank()) {
                        append(" • ")
                        append(sound.category)
                    }
                }
                Text(
                    text = subLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (sound.usesCount > 0L) {
                Text(
                    text = "${sound.usesCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

private fun resolveDisplayFileName(context: android.content.Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "audio.mp3"
}
