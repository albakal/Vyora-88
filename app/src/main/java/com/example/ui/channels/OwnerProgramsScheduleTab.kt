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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.model.ChannelProgram
import com.example.data.model.ChannelTimelineResolver
import com.example.data.model.VyoraChannel
import com.example.data.remote.FreeCinemaCatalogService
import com.example.ui.VyoraAppViewModel
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerProgramsScheduleTab(
    channel: VyoraChannel,
    movies: List<ChannelMovie>,
    isArabic: Boolean,
    isBusy: Boolean,
    isUploading: Boolean,
    viewModel: VyoraAppViewModel
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens

    var editablePrograms by remember(channel.id, channel.programs) {
        mutableStateOf(
            channel.programs
                .sortedBy { it.sortOrder }
                .mapIndexed { idx, p ->
                    p.copy(
                        id = p.id.ifBlank { "prog_${idx}_${UUID.randomUUID().toString().take(6)}" },
                        sortOrder = idx
                    )
                }
        )
    }
    var bumperDurationSec by remember(channel.id, channel.bumperDurationSec) {
        mutableLongStateOf(channel.resolvedBumperDurationSec())
    }
    var customBumperText by remember(channel.id, channel.bumperDurationSec) {
        mutableStateOf(channel.resolvedBumperDurationSec().toString())
    }

    var editingProgram by remember { mutableStateOf<ChannelProgram?>(null) }
    var isAddingNew by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }

    val persistChanges: (List<ChannelProgram>, Long) -> Unit = { updatedList, bumperSec ->
        val normalized = updatedList.mapIndexed { idx, p -> p.copy(sortOrder = idx) }
        editablePrograms = normalized
        val safeBumper = bumperSec.coerceIn(3L, 60L)
        bumperDurationSec = safeBumper
        viewModel.saveChannelProgramsSchedule(
            channelId = channel.id,
            programs = normalized,
            bumperDurationSec = safeBumper
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("owner_programs_schedule_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Bumper Duration Card (5s / 10s / 15s / Custom)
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

        // Schedule Toolbar Card (+ Add Program, Sort by Time, Preview Schedule, Save)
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
                            onClick = {
                                isAddingNew = true
                                editingProgram = ChannelProgram(
                                    id = "prog_${UUID.randomUUID().toString().take(8)}",
                                    startTime = "20:00",
                                    endTime = "21:00",
                                    scheduleDays = "يومياً",
                                    recurringDays = listOf("daily"),
                                    durationMinutes = 60L,
                                    sortOrder = editablePrograms.size,
                                    isAutoEnabled = true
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = editablePrograms.size > 1,
                            onClick = {
                                val sorted = editablePrograms
                                    .sortedBy { it.parseStartMinutesOfDay() ?: Int.MAX_VALUE }
                                    .mapIndexed { idx, item -> item.copy(sortOrder = idx) }
                                editablePrograms = sorted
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
                            enabled = !isBusy,
                            onClick = {
                                val custom = customBumperText.toLongOrNull() ?: bumperDurationSec
                                persistChanges(editablePrograms, custom)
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

        if (editablePrograms.isEmpty()) {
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
            itemsIndexed(editablePrograms, key = { idx, p -> "${p.id}_$idx" }) { index, program ->
                val posterUrl = remember(program.posterUrl) {
                    FreeCinemaCatalogService.resolveWorkingPosterUrl(program.posterUrl)
                }
                val bumperTime = remember(program.startTime, program.startAtMs, isArabic) {
                    program.formattedBumperTimeLabel(isArabic)
                }
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = if (program.isAutoEnabled) {
                        BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.35f))
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_program_card_${program.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (posterUrl.startsWith("https://")) {
                            AsyncImage(
                                model = posterUrl,
                                contentDescription = program.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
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
                                text = program.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val timeSummary = listOfNotNull(
                                bumperTime.takeIf { it.isNotBlank() },
                                "${program.effectiveDurationMinutes()} د",
                                program.scheduleDays.ifBlank { null }
                            ).joinToString(" • ")
                            Text(
                                text = timeSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (program.description.isNotBlank()) {
                                Text(
                                    text = program.description,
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
                                    enabled = index > 0,
                                    onClick = {
                                        val mutable = editablePrograms.toMutableList()
                                        val tmp = mutable[index - 1]
                                        mutable[index - 1] = mutable[index]
                                        mutable[index] = tmp
                                        editablePrograms = mutable.mapIndexed { idx, p -> p.copy(sortOrder = idx) }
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
                                    enabled = index < editablePrograms.lastIndex,
                                    onClick = {
                                        val mutable = editablePrograms.toMutableList()
                                        val tmp = mutable[index + 1]
                                        mutable[index + 1] = mutable[index]
                                        mutable[index] = tmp
                                        editablePrograms = mutable.mapIndexed { idx, p -> p.copy(sortOrder = idx) }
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
                                    onClick = {
                                        isAddingNew = false
                                        editingProgram = program
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = null,
                                        tint = tokens.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val updated = editablePrograms.filterIndexed { i, _ -> i != index }
                                        persistChanges(updated, bumperDurationSec)
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = vString(R.string.delete),
                                        tint = MaterialTheme.colorScheme.error,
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

    // Program Add / Edit Dialog
    editingProgram?.let { draft ->
        ProgramScheduleItemEditorDialog(
            initialProgram = draft,
            isUploading = isUploading,
            viewModel = viewModel,
            onDismiss = { editingProgram = null },
            onSave = { saved ->
                val updated = if (isAddingNew) {
                    editablePrograms + saved
                } else {
                    editablePrograms.map { if (it.id == saved.id) saved else it }
                }
                editingProgram = null
                persistChanges(updated, bumperDurationSec)
            }
        )
    }

    // Live Animated Schedule & VYORA Bumper Preview Dialog ("معاينة الجدول")
    if (showPreviewDialog) {
        val previewChannel = remember(channel, editablePrograms, bumperDurationSec) {
            channel.copy(
                programs = editablePrograms,
                bumperDurationSec = bumperDurationSec
            )
        }
        val upcomingPreview = remember(previewChannel, movies, isArabic) {
            ChannelTimelineResolver.buildUpcomingProgramsForBumper(
                channel = previewChannel,
                movies = movies,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgramScheduleItemEditorDialog(
    initialProgram: ChannelProgram,
    isUploading: Boolean,
    viewModel: VyoraAppViewModel,
    onDismiss: () -> Unit,
    onSave: (ChannelProgram) -> Unit
) {
    val scope = rememberCoroutineScope()
    var title by remember(initialProgram.id) { mutableStateOf(initialProgram.title) }
    var description by remember(initialProgram.id) { mutableStateOf(initialProgram.description) }
    var posterUrl by remember(initialProgram.id) { mutableStateOf(initialProgram.posterUrl) }
    var startTime by remember(initialProgram.id) { mutableStateOf(initialProgram.startTime.ifBlank { "20:00" }) }
    var endTime by remember(initialProgram.id) { mutableStateOf(initialProgram.endTime.ifBlank { "21:00" }) }
    var durationStr by remember(initialProgram.id) { mutableStateOf(initialProgram.effectiveDurationMinutes().toString()) }
    var selectedDays by remember(initialProgram.id) {
        mutableStateOf(
            if (initialProgram.recurringDays.isNotEmpty()) initialProgram.recurringDays.toSet()
            else setOf("daily")
        )
    }
    var isAutoEnabled by remember(initialProgram.id) { mutableStateOf(initialProgram.isAutoEnabled) }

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
                text = vString(R.string.vyora_tv_add_program_btn),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it },
                        label = { Text(vString(R.string.vyora_tv_program_start_time_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("program_editor_start_input")
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text(vString(R.string.vyora_tv_program_end_time_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("program_editor_end_input")
                    )
                }
                OutlinedTextField(
                    value = durationStr,
                    onValueChange = { durationStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text(vString(R.string.vyora_tv_program_duration_min_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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

                Text(
                    text = vString(R.string.vyora_tv_program_days_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChannelProgram.WEEK_DAYS_AR.forEach { (key, label) ->
                        val isSelected = key in selectedDays
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedDays = if (key == "daily") {
                                    setOf("daily")
                                } else {
                                    val withoutDaily = selectedDays - "daily"
                                    val next = if (key in withoutDaily) withoutDaily - key else withoutDaily + key
                                    if (next.isEmpty()) setOf("daily") else next
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }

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
                        checked = isAutoEnabled,
                        onCheckedChange = { isAutoEnabled = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val daysList = selectedDays.toList()
                    val daysLabel = ChannelProgram.WEEK_DAYS_AR
                        .filter { it.first in daysList }
                        .joinToString("، ") { it.second }
                        .ifBlank { "يومياً" }
                    val candidate = initialProgram.copy(
                        title = title.trim(),
                        description = description.trim(),
                        posterUrl = posterUrl.trim(),
                        startTime = startTime.trim(),
                        endTime = endTime.trim(),
                        durationMinutes = (durationStr.toLongOrNull() ?: 60L).coerceIn(1L, 1440L),
                        scheduleDays = daysLabel,
                        recurringDays = daysList,
                        isAutoEnabled = isAutoEnabled
                    )
                    val computedDuration = candidate.effectiveDurationMinutes()
                    onSave(candidate.copy(durationMinutes = computedDuration))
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
