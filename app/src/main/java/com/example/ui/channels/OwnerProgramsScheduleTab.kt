package com.example.ui.channels

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelProgram
import com.example.data.model.ChannelTimelineResolver
import com.example.data.model.VyoraChannel
import com.example.data.remote.FreeCinemaCatalogService
import com.example.ui.VyoraAppViewModel
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerProgramsScheduleTab(
    channel: VyoraChannel,
    movies: List<ChannelMovie>,
    isArabic: Boolean,
    isBusy: Boolean,
    isUploading: Boolean,
    viewModel: VyoraAppViewModel,
    canAddPrograms: Boolean = true,
    canEditSchedule: Boolean = true
) {
    val tokens = VyoraTheme.tokens

    val unifiedBaseItems = remember(channel.id, channel.programs, movies) {
        val persistedSorted = movies.sortedWith(
            compareBy<ChannelMovie> { if (it.sortOrder > 0L) it.sortOrder else Long.MAX_VALUE }
                .thenBy { it.scheduledStartAtMs }
                .thenBy { it.id }
        )
        val now = System.currentTimeMillis()
        val persistedIds = persistedSorted.map { it.id }.toSet()
        val persistedTitles = persistedSorted.map { it.title.trim().lowercase() }.toSet()
        val legacyPrograms = channel.programs
            .filter { p ->
                p.title.isNotBlank() &&
                    p.id !in persistedIds &&
                    p.title.trim().lowercase() !in persistedTitles
            }
            .sortedBy { it.sortOrder }
            .mapIndexed { idx, p ->
                val resolvedStart = p.startAtMs.takeIf { it > 0L } ?: (now + idx * 3_600_000L)
                val durSec = p.effectiveDurationMinutes() * 60L
                val resolvedEnd = p.endAtMs.takeIf { it > resolvedStart } ?: (resolvedStart + durSec * 1000L)
                ChannelMovie(
                    id = if (p.id.startsWith("prog_")) p.id else "prog_${p.id.ifBlank { idx.toString() }}",
                    channelId = channel.id,
                    ownerUserId = channel.ownerUserId,
                    title = p.title,
                    description = p.description,
                    posterUrl = p.posterUrl,
                    mediaUrl = "",
                    mediaKind = "program",
                    sourceType = ChannelMovieSourceType.PROGRAM.key,
                    durationSec = durSec,
                    scheduledStartAtMs = resolvedStart,
                    scheduledEndAtMs = resolvedEnd,
                    status = if (p.isAutoEnabled) ChannelMovieStatus.SCHEDULED.key else ChannelMovieStatus.CANCELLED.key,
                    sortOrder = (persistedSorted.size + idx + 1).toLong()
                )
            }
        (persistedSorted + legacyPrograms).mapIndexed { idx, item ->
            item.copy(sortOrder = (idx + 1).toLong())
        }
    }

    var editableItems by remember(channel.id, unifiedBaseItems) {
        mutableStateOf(unifiedBaseItems)
    }
    var bumperDurationSec by remember(channel.id, channel.bumperDurationSec) {
        mutableLongStateOf(channel.resolvedBumperDurationSec())
    }
    var customBumperText by remember(channel.id, channel.bumperDurationSec) {
        mutableStateOf(channel.resolvedBumperDurationSec().toString())
    }
    var autoRecalculateSequential by remember(channel.id) { mutableStateOf(true) }

    var editingItem by remember { mutableStateOf<ChannelMovie?>(null) }
    var isAddingNew by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }

    val persistUnified: (List<ChannelMovie>, Long, Boolean) -> Unit = { updatedList, bumperSec, recalc ->
        val normalized = updatedList.mapIndexed { idx, m -> m.copy(sortOrder = (idx + 1).toLong()) }
        editableItems = normalized
        val safeBumper = bumperSec.coerceIn(3L, 60L)
        bumperDurationSec = safeBumper
        val anchor = normalized.firstOrNull()?.scheduledStartAtMs?.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        viewModel.saveUnifiedChannelSchedule(
            channel = channel,
            orderedMovies = normalized,
            bumperDurationSec = safeBumper,
            recalculateSequentialTimes = recalc,
            anchorStartAtMs = anchor
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("owner_programs_schedule_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Bumper Duration Card (5s / 10s / 15s / 20s / Custom)
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tv,
                            contentDescription = null,
                            tint = tokens.secondary
                        )
                        Text(
                            text = vString(R.string.vyora_tv_bumper_duration_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = vString(R.string.vyora_tv_bumper_duration_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5L, 10L, 15L, 20L).forEach { sec ->
                            FilterChip(
                                selected = bumperDurationSec == sec,
                                onClick = {
                                    bumperDurationSec = sec
                                    customBumperText = sec.toString()
                                },
                                label = { Text("$sec s", fontWeight = FontWeight.Bold) },
                                modifier = Modifier.testTag("bumper_preset_${sec}s")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customBumperText,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() }.take(2)
                            customBumperText = filtered
                            filtered.toLongOrNull()?.let { parsed ->
                                bumperDurationSec = parsed.coerceIn(3L, 60L)
                            }
                        },
                        label = { Text(vString(R.string.vyora_tv_bumper_custom_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bumper_custom_duration_input")
                    )
                }
            }
        }

        // Unified Schedule Toolbar Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = vString(R.string.vyora_tv_programs_header_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = vString(R.string.vyora_tv_programs_header_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = canAddPrograms,
                            onClick = {
                                isAddingNew = true
                                val lastEnd = editableItems.maxOfOrNull { it.effectiveEndAtMs() }
                                    ?.takeIf { it > 0L }
                                    ?: System.currentTimeMillis()
                                val nextStart = lastEnd + (bumperDurationSec * 1000L)
                                editingItem = ChannelMovie(
                                    id = "",
                                    channelId = channel.id,
                                    ownerUserId = channel.ownerUserId,
                                    title = "",
                                    description = "",
                                    posterUrl = "",
                                    mediaUrl = "",
                                    mediaKind = "program",
                                    sourceType = ChannelMovieSourceType.PROGRAM.key,
                                    durationSec = 3600L,
                                    scheduledStartAtMs = nextStart,
                                    scheduledEndAtMs = nextStart + 3_600_000L,
                                    status = ChannelMovieStatus.SCHEDULED.key,
                                    sortOrder = (editableItems.size + 1).toLong()
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldLive,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("owner_add_program_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = vString(R.string.vyora_tv_add_program_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = { showPreviewDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("owner_preview_schedule_btn")
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = vString(R.string.vyora_tv_preview_schedule_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = vString(R.string.vyora_tv_recalculate_sequential_toggle),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = autoRecalculateSequential,
                            onCheckedChange = { autoRecalculateSequential = it },
                            modifier = Modifier.testTag("owner_recalc_sequential_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = canEditSchedule && editableItems.size > 1,
                            onClick = {
                                val sorted = editableItems
                                    .sortedBy { it.scheduledStartAtMs }
                                    .mapIndexed { idx, item -> item.copy(sortOrder = (idx + 1).toLong()) }
                                editableItems = sorted
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("owner_sort_programs_btn")
                        ) {
                            Icon(Icons.Filled.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = vString(R.string.vyora_tv_sort_programs_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            enabled = !isBusy && (canEditSchedule || canAddPrograms),
                            onClick = {
                                val custom = customBumperText.toLongOrNull() ?: bumperDurationSec
                                persistUnified(editableItems, custom, autoRecalculateSequential)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primary,
                                contentColor = tokens.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("owner_save_programs_schedule_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = vString(R.string.vyora_tv_save_programs_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (editableItems.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = vString(R.string.vyora_tv_programs_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            itemsIndexed(editableItems, key = { idx, m -> "${m.id.ifBlank { "new" }}_$idx" }) { index, item ->
                val posterUrl = remember(item.posterUrl) {
                    FreeCinemaCatalogService.resolveWorkingPosterUrl(item.posterUrl)
                }
                val isEnabled = item.resolvedStatus() != ChannelMovieStatus.CANCELLED
                val dateFmt = remember(item.scheduledStartAtMs) {
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(item.scheduledStartAtMs))
                }
                val timeRange = remember(item.scheduledStartAtMs, item.scheduledEndAtMs, item.durationSec) {
                    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                    "${fmt.format(Date(item.scheduledStartAtMs))} → ${fmt.format(Date(item.effectiveEndAtMs()))}"
                }
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = if (isEnabled) {
                        BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.35f))
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_program_card_${item.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (posterUrl.startsWith("https://")) {
                            AsyncImage(
                                model = posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = tokens.secondary
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "${index + 1}. ${item.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$dateFmt • $timeRange (${item.effectiveDurationSec() / 60} د)",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.resolvedSourceType().label(isArabic)} • ${item.resolvedStatus().label(isArabic)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (!isEnabled) CrimsonError else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.description.isNotBlank()) {
                                Text(
                                    text = item.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row {
                                IconButton(
                                    enabled = canEditSchedule && index > 0,
                                    onClick = {
                                        val mutable = editableItems.toMutableList()
                                        val tmp = mutable[index - 1]
                                        mutable[index - 1] = mutable[index]
                                        mutable[index] = tmp
                                        editableItems = mutable.mapIndexed { idx, m -> m.copy(sortOrder = (idx + 1).toLong()) }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.ArrowUpward,
                                        contentDescription = vString(R.string.vyora_tv_move_up),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    enabled = canEditSchedule && index < editableItems.lastIndex,
                                    onClick = {
                                        val mutable = editableItems.toMutableList()
                                        val tmp = mutable[index + 1]
                                        mutable[index + 1] = mutable[index]
                                        mutable[index] = tmp
                                        editableItems = mutable.mapIndexed { idx, m -> m.copy(sortOrder = (idx + 1).toLong()) }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.ArrowDownward,
                                        contentDescription = vString(R.string.vyora_tv_move_down),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Row {
                                IconButton(
                                    enabled = canEditSchedule,
                                    onClick = {
                                        isAddingNew = false
                                        editingItem = item
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = vString(R.string.vyora_tv_program_edit_title),
                                        tint = tokens.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    enabled = canEditSchedule,
                                    onClick = {
                                        if (item.id.isNotBlank() && !item.id.startsWith("prog_")) {
                                            viewModel.cancelOrDeleteChannelMovie(channel.id, item.id, deletePermanently = true)
                                        }
                                        val remaining = editableItems.filterIndexed { i, _ -> i != index }
                                        editableItems = remaining.mapIndexed { idx, m -> m.copy(sortOrder = (idx + 1).toLong()) }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = vString(R.string.delete),
                                        tint = CrimsonError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { draft ->
        UnifiedScheduleItemEditorDialog(
            initialItem = draft,
            isAddingNew = isAddingNew,
            isUploading = isUploading,
            viewModel = viewModel,
            onDismiss = { editingItem = null },
            onSave = { saved ->
                editingItem = null
                if (isAddingNew) {
                    val assignedId = "mov_" + UUID.randomUUID().toString().replace("-", "").take(16)
                    val newList = editableItems + saved.copy(id = assignedId)
                    persistUnified(newList, bumperDurationSec, autoRecalculateSequential)
                } else {
                    val updatedList = editableItems.map { if (it.id == saved.id) saved else it }
                    persistUnified(updatedList, bumperDurationSec, autoRecalculateSequential)
                }
            }
        )
    }

    // Live Animated Schedule & VYORA Bumper Preview Dialog
    if (showPreviewDialog) {
        val previewChannel = remember(channel, bumperDurationSec) {
            channel.copy(bumperDurationSec = bumperDurationSec)
        }
        val upcomingPreview = remember(previewChannel, editableItems, isArabic) {
            ChannelTimelineResolver.buildUpcomingProgramsForBumper(
                channel = previewChannel,
                movies = editableItems,
                nowMs = System.currentTimeMillis(),
                isArabic = isArabic,
                maxItems = 8
            )
        }
        var simElapsedMs by remember(bumperDurationSec) { mutableLongStateOf(0L) }
        var simProgress by remember(bumperDurationSec) { mutableFloatStateOf(0f) }
        LaunchedEffect(bumperDurationSec) {
            val totalMs = (bumperDurationSec * 1000L).coerceAtLeast(3000L)
            while (true) {
                delay(100L)
                simElapsedMs = (simElapsedMs + 100L) % totalMs
                simProgress = (simElapsedMs.toFloat() / totalMs.toFloat()).coerceIn(0.05f, 1f)
            }
        }
        val simRemaining = ((bumperDurationSec * 1000L - simElapsedMs + 999L) / 1000L).coerceIn(1L, bumperDurationSec)

        Dialog(
            onDismissRequest = { showPreviewDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .padding(16.dp)
                    .testTag("owner_schedule_preview_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = vString(R.string.vyora_tv_preview_dialog_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showPreviewDialog = false },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = vString(R.string.back))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(CHANNEL_PLAYER_INLINE_ASPECT_RATIO)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black)
                    ) {
                        VyoraTvBumperStage(
                            channelName = channel.name,
                            upcomingPrograms = upcomingPreview,
                            durationSec = bumperDurationSec,
                            remainingSec = simRemaining,
                            progress = simProgress,
                            isFullscreen = false,
                            isArabic = isArabic
                        )
                    }

                    Button(
                        onClick = { showPreviewDialog = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(vString(R.string.back), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedScheduleItemEditorDialog(
    initialItem: ChannelMovie,
    isAddingNew: Boolean,
    isUploading: Boolean,
    viewModel: VyoraAppViewModel,
    onDismiss: () -> Unit,
    onSave: (ChannelMovie) -> Unit
) {
    val scope = rememberCoroutineScope()
    val fullFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    var title by remember(initialItem.id) { mutableStateOf(initialItem.title) }
    var description by remember(initialItem.id) { mutableStateOf(initialItem.description) }
    var posterUrl by remember(initialItem.id) { mutableStateOf(initialItem.posterUrl) }
    var mediaUrl by remember(initialItem.id) { mutableStateOf(initialItem.mediaUrl) }
    var startDateTimeStr by remember(initialItem.id) {
        mutableStateOf(
            fullFmt.format(
                Date(initialItem.scheduledStartAtMs.takeIf { it > 0L } ?: System.currentTimeMillis())
            )
        )
    }
    var endDateTimeStr by remember(initialItem.id) {
        mutableStateOf(
            fullFmt.format(
                Date(initialItem.effectiveEndAtMs().takeIf { it > 0L } ?: (System.currentTimeMillis() + 3_600_000L))
            )
        )
    }
    var durationMinStr by remember(initialItem.id) {
        mutableStateOf(((initialItem.effectiveDurationSec() / 60L).coerceAtLeast(1L)).toString())
    }
    var isEnabled by remember(initialItem.id) {
        mutableStateOf(initialItem.resolvedStatus() != ChannelMovieStatus.CANCELLED)
    }

    val posterPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = viewModel.uploadProgramPosterImage(uri)
                res.onSuccess { uploadedUrl -> posterUrl = uploadedUrl }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = vString(
                    if (isAddingNew) R.string.vyora_tv_add_program_btn else R.string.vyora_tv_program_edit_title
                ),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(vString(R.string.vyora_tv_program_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("program_editor_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(vString(R.string.vyora_tv_program_desc_label)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = startDateTimeStr,
                    onValueChange = { startDateTimeStr = it },
                    label = { Text(vString(R.string.vyora_tv_program_start_time_label)) },
                    placeholder = { Text("yyyy-MM-dd HH:mm") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("program_editor_start_input")
                )
                OutlinedTextField(
                    value = endDateTimeStr,
                    onValueChange = { endDateTimeStr = it },
                    label = { Text(vString(R.string.vyora_tv_program_end_time_label)) },
                    placeholder = { Text("yyyy-MM-dd HH:mm") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("program_editor_end_input")
                )
                OutlinedTextField(
                    value = durationMinStr,
                    onValueChange = { durationMinStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text(vString(R.string.vyora_tv_program_duration_min_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mediaUrl,
                    onValueChange = { mediaUrl = it },
                    label = { Text(vString(R.string.vyora_tv_program_media_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        enabled = !isUploading,
                        onClick = {
                            posterPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(vString(R.string.vyora_tv_program_poster_upload_btn))
                    }
                    if (posterUrl.startsWith("https://")) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }
                OutlinedTextField(
                    value = posterUrl,
                    onValueChange = { posterUrl = it },
                    label = { Text(vString(R.string.vyora_tv_program_poster_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = vString(R.string.vyora_tv_program_auto_enable_toggle),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { isEnabled = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val parsedStart = runCatching { fullFmt.parse(startDateTimeStr.trim())?.time }.getOrNull()
                        ?: initialItem.scheduledStartAtMs.takeIf { it > 0L }
                        ?: System.currentTimeMillis()
                    val parsedEndRaw = runCatching { fullFmt.parse(endDateTimeStr.trim())?.time }.getOrNull()
                    val fallbackDurSec = ((durationMinStr.toLongOrNull() ?: 60L).coerceIn(1L, 1440L)) * 60L
                    val finalEnd = if (parsedEndRaw != null && parsedEndRaw > parsedStart) {
                        parsedEndRaw
                    } else {
                        parsedStart + (fallbackDurSec * 1000L)
                    }
                    val finalDurSec = ((finalEnd - parsedStart) / 1000L).coerceAtLeast(60L)
                    val cleanMedia = mediaUrl.trim()
                    val resolvedSource = when {
                        cleanMedia.isNotBlank() && initialItem.sourceType == ChannelMovieSourceType.PROGRAM.key ->
                            ChannelMovieSourceType.LIVE_STREAM_LINK.key
                        else -> initialItem.sourceType.ifBlank { ChannelMovieSourceType.PROGRAM.key }
                    }
                    onSave(
                        initialItem.copy(
                            title = title.trim(),
                            description = description.trim(),
                            posterUrl = posterUrl.trim(),
                            mediaUrl = cleanMedia,
                            sourceType = resolvedSource,
                            durationSec = finalDurSec,
                            scheduledStartAtMs = parsedStart,
                            scheduledEndAtMs = finalEnd,
                            status = if (isEnabled) ChannelMovieStatus.SCHEDULED.key else ChannelMovieStatus.CANCELLED.key
                        )
                    )
                },
                modifier = Modifier.testTag("program_editor_save_btn")
            ) {
                Text(vString(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.back))
            }
        }
    )
}
