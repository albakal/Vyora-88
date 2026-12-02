package com.example.ui.channels

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelAdMediaType
import com.example.data.model.ChannelAdPlacement
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelNewsItem
import com.example.data.model.ChannelRevenueCalculator
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ChannelScheduleConfirmPayload(
    val title: String,
    val description: String,
    val startAtMs: Long,
    val endAtMs: Long,
    val sourceType: String,
    val durationSec: Long,
    val mediaUrl: String,
    val backupMediaUrl: String,
    val mediaKind: String,
    val allowConflictOverride: Boolean
)

@Composable
fun ChannelMovieScheduleDialog(
    initialTitle: String,
    initialDescription: String,
    initialDurationSec: Long,
    initialStartMs: Long,
    initialEndMs: Long = 0L,
    initialSourceType: String? = null,
    initialMediaUrl: String = "",
    initialBackupMediaUrl: String = "",
    initialMediaKind: String = "movie",
    editingItemId: String? = null,
    existingSchedule: List<ChannelMovie> = emptyList(),
    isAdminActor: Boolean = false,
    allowTypeSelection: Boolean = false,
    isShortVideoOnly: Boolean,
    hasLocalVideoUri: Boolean,
    isUploading: Boolean,
    uploadProgress: Int,
    onDismiss: () -> Unit,
    onConfirm: (ChannelScheduleConfirmPayload) -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl

    var sourceType by remember {
        mutableStateOf(
            when {
                !initialSourceType.isNullOrBlank() -> initialSourceType
                isShortVideoOnly -> ChannelMovieSourceType.SHORT_VIDEO.key
                hasLocalVideoUri -> ChannelMovieSourceType.CLOUD_UPLOADED.key
                else -> ChannelMovieSourceType.EXTERNAL_LICENSED.key
            }
        )
    }
    var title by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }
    var mediaUrl by remember { mutableStateOf(initialMediaUrl) }
    var backupMediaUrl by remember { mutableStateOf(initialBackupMediaUrl) }
    var mediaKind by remember { mutableStateOf(initialMediaKind) }

    val safeInitStart = initialStartMs.coerceAtLeast(System.currentTimeMillis() + 60_000L)
    var startAtMs by remember { mutableLongStateOf(safeInitStart) }
    val defaultDurSec = initialDurationSec.coerceAtLeast(300L)
    var durationStr by remember { mutableStateOf(defaultDurSec.toString()) }
    var endAtMs by remember {
        mutableLongStateOf(
            if (initialEndMs > safeInitStart) initialEndMs else safeInitStart + defaultDurSec * 1000L
        )
    }
    var adminOverrideChecked by remember { mutableStateOf(false) }

    val resolvedType = ChannelMovieSourceType.fromKey(sourceType)
    val usesExplicitEnd = resolvedType.allowsExplicitEndTime() && !hasLocalVideoUri
    val computedDurationSec = if (usesExplicitEnd) {
        ((endAtMs - startAtMs) / 1000L).coerceAtLeast(0L)
    } else {
        durationStr.toLongOrNull()?.coerceAtLeast(1L) ?: defaultDurSec
    }
    val effectiveEndMs = if (usesExplicitEnd) endAtMs else startAtMs + computedDurationSec * 1000L

    val conflicts = remember(startAtMs, effectiveEndMs, editingItemId, existingSchedule) {
        ChannelRevenueCalculator.detectScheduleConflicts(
            candidateStartMs = startAtMs,
            candidateEndMs = effectiveEndMs,
            excludeItemId = editingItemId,
            existingItems = existingSchedule
        )
    }

    val cleanMedia = mediaUrl.trim()
    val cleanBackup = backupMediaUrl.trim()
    val urlNeedsHttps = resolvedType.requiresMediaUrl() || cleanMedia.isNotBlank()
    val mediaUrlInvalid = !hasLocalVideoUri && urlNeedsHttps && !cleanMedia.startsWith("https://")
    val backupUrlInvalid = cleanBackup.isNotBlank() && !cleanBackup.startsWith("https://")
    val timeRangeInvalid = effectiveEndMs <= startAtMs || computedDurationSec < 60L

    val dateTimeFormatter = remember { SimpleDateFormat("yyyy-MM-dd • HH:mm", Locale.getDefault()) }
    val timeOnlyFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    fun pickDateTime(currentMs: Long, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMs }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val pickedCal = Calendar.getInstance().apply {
                    timeInMillis = currentMs
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                }
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        pickedCal.set(Calendar.HOUR_OF_DAY, hour)
                        pickedCal.set(Calendar.MINUTE, minute)
                        pickedCal.set(Calendar.SECOND, 0)
                        pickedCal.set(Calendar.MILLISECOND, 0)
                        onPicked(pickedCal.timeInMillis)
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
    }

    val canSave = !isUploading &&
        title.isNotBlank() &&
        !mediaUrlInvalid &&
        !backupUrlInvalid &&
        !timeRangeInvalid &&
        (conflicts.isEmpty() || (isAdminActor && adminOverrideChecked))

    AlertDialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        title = {
            Text(
                text = when {
                    isShortVideoOnly -> "جدولة فيديو قصير (حتى 20 دقيقة)"
                    resolvedType == ChannelMovieSourceType.LIVE_STREAM_LINK -> vString(R.string.vyora_tv_schedule_live_link_title)
                    resolvedType == ChannelMovieSourceType.PROGRAM -> vString(R.string.vyora_tv_schedule_program_title)
                    resolvedType == ChannelMovieSourceType.LIVE_INAPP -> vString(R.string.vyora_tv_schedule_inapp_live_title)
                    else -> "جدولة عرض في القناة"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.height(440.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    if (allowTypeSelection && !hasLocalVideoUri) {
                        Text("نوع المحتوى المجدول", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        val selectableTypes = listOf(
                            ChannelMovieSourceType.LIVE_STREAM_LINK,
                            ChannelMovieSourceType.PROGRAM,
                            ChannelMovieSourceType.LIVE_INAPP
                        ) + if (cleanMedia.isNotBlank() && resolvedType == ChannelMovieSourceType.EXTERNAL_LICENSED) {
                            listOf(ChannelMovieSourceType.EXTERNAL_LICENSED)
                        } else emptyList()
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)) {
                            items(selectableTypes, key = { it.key }) { t ->
                                FilterChip(
                                    selected = sourceType == t.key,
                                    onClick = {
                                        sourceType = t.key
                                        mediaKind = when (t) {
                                            ChannelMovieSourceType.PROGRAM -> "program"
                                            ChannelMovieSourceType.LIVE_STREAM_LINK,
                                            ChannelMovieSourceType.LIVE_INAPP -> "live"
                                            else -> "movie"
                                        }
                                    },
                                    label = { Text(t.label(isArabic)) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = {
                            Text(
                                if (resolvedType == ChannelMovieSourceType.PROGRAM) "اسم البرنامج التلفزيوني"
                                else if (resolvedType == ChannelMovieSourceType.LIVE_STREAM_LINK) "اسم قناة / رابط البث المباشر"
                                else "عنوان الفيلم أو العرض"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("movie_schedule_title_input")
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("وصف مختصر (اختياري)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (hasLocalVideoUri) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("تصنيف الفيديو المرفوع", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = sourceType == ChannelMovieSourceType.SHORT_VIDEO.key,
                                    onClick = { sourceType = ChannelMovieSourceType.SHORT_VIDEO.key },
                                    label = { Text("فيديو قصير (<= 20 د)") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = sourceType == ChannelMovieSourceType.CLOUD_UPLOADED.key,
                                    onClick = { sourceType = ChannelMovieSourceType.CLOUD_UPLOADED.key },
                                    label = { Text("فيلم كامل") }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.secondary.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("channel_temp_video_retention_notice")
                        ) {
                            Text(
                                text = vString(R.string.vyora_tv_temp_video_retention_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else if (resolvedType == ChannelMovieSourceType.LIVE_STREAM_LINK ||
                        resolvedType == ChannelMovieSourceType.PROGRAM
                    ) {
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = mediaUrl,
                            onValueChange = { mediaUrl = it },
                            label = {
                                Text(
                                    if (resolvedType == ChannelMovieSourceType.PROGRAM) {
                                        "رابط فيديو/بث البرنامج (اختياري HTTPS)"
                                    } else {
                                        "رابط البث المباشر (HTTPS .m3u8 / .mp4)"
                                    }
                                )
                            },
                            placeholder = { Text("https://example.com/live/stream.m3u8") },
                            isError = mediaUrlInvalid,
                            supportingText = {
                                if (mediaUrlInvalid) {
                                    Text(vString(R.string.channels_ext_stream_invalid_url), color = CrimsonError)
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("schedule_dialog_media_url_input")
                        )
                        OutlinedTextField(
                            value = backupMediaUrl,
                            onValueChange = { backupMediaUrl = it },
                            label = { Text("رابط بث احتياطي (اختياري HTTPS)") },
                            isError = backupUrlInvalid,
                            supportingText = {
                                if (backupUrlInvalid) {
                                    Text(vString(R.string.channels_ext_stream_invalid_url), color = CrimsonError)
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (!usesExplicitEnd && resolvedType == ChannelMovieSourceType.EXTERNAL_LICENSED) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "مدة العرض المحسوبة: ${computedDurationSec / 60} دقيقة",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.secondary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("تحديد موعد البداية", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        onClick = {
                            pickDateTime(startAtMs) { newStart ->
                                val prevDur = (effectiveEndMs - startAtMs).coerceAtLeast(300_000L)
                                startAtMs = newStart
                                if (usesExplicitEnd) {
                                    endAtMs = newStart + prevDur
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("schedule_pick_start_datetime_btn")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("البداية: ${dateTimeFormatter.format(Date(startAtMs))}", fontWeight = FontWeight.SemiBold)
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        item {
                            OutlinedButton(
                                onClick = {
                                    val oldDur = (effectiveEndMs - startAtMs).coerceAtLeast(600_000L)
                                    startAtMs = System.currentTimeMillis() + 5_000L
                                    if (usesExplicitEnd) endAtMs = startAtMs + oldDur
                                },
                                modifier = Modifier.height(44.dp)
                            ) { Text("الآن") }
                        }
                        item {
                            OutlinedButton(
                                onClick = {
                                    val oldDur = (effectiveEndMs - startAtMs).coerceAtLeast(600_000L)
                                    startAtMs = System.currentTimeMillis() + 15L * 60_000L
                                    if (usesExplicitEnd) endAtMs = startAtMs + oldDur
                                },
                                modifier = Modifier.height(44.dp)
                            ) { Text("+15 دقيقة") }
                        }
                        item {
                            OutlinedButton(
                                onClick = {
                                    val oldDur = (effectiveEndMs - startAtMs).coerceAtLeast(600_000L)
                                    startAtMs = System.currentTimeMillis() + 60L * 60_000L
                                    if (usesExplicitEnd) endAtMs = startAtMs + oldDur
                                },
                                modifier = Modifier.height(44.dp)
                            ) { Text("+1 ساعة") }
                        }
                        item {
                            OutlinedButton(
                                onClick = {
                                    val nextAfterLast = existingSchedule
                                        .filter { it.id != editingItemId }
                                        .maxOfOrNull { it.effectiveEndAtMs() }
                                        ?.coerceAtLeast(System.currentTimeMillis() + 10_000L)
                                        ?: (System.currentTimeMillis() + 60_000L)
                                    val oldDur = (effectiveEndMs - startAtMs).coerceAtLeast(600_000L)
                                    startAtMs = nextAfterLast + 1_000L
                                    if (usesExplicitEnd) endAtMs = startAtMs + oldDur
                                },
                                modifier = Modifier.height(44.dp)
                            ) { Text("بعد آخر عرض") }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    if (usesExplicitEnd) {
                        Text("تحديد موعد النهاية", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        OutlinedButton(
                            onClick = {
                                pickDateTime(endAtMs.coerceAtLeast(startAtMs + 60_000L)) { pickedEnd ->
                                    endAtMs = pickedEnd
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("schedule_pick_end_datetime_btn")
                        ) {
                            Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "النهاية: ${dateTimeFormatter.format(Date(endAtMs))} (${computedDurationSec / 60} د)",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            listOf(15L to "15 د", 30L to "30 د", 60L to "1 ساعة", 120L to "ساعتان", 180L to "3 ساعات").forEach { (mins, lbl) ->
                                item {
                                    OutlinedButton(
                                        onClick = { endAtMs = startAtMs + mins * 60_000L },
                                        modifier = Modifier.height(44.dp)
                                    ) { Text(lbl) }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.primary.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "الانتهاء المتوقع تلقائياً: ${dateTimeFormatter.format(Date(effectiveEndMs))} • المدة ${computedDurationSec / 60} د",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.secondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (timeRangeInvalid) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "يجب أن يكون وقت النهاية بعد البداية بدقيقة واحدة على الأقل.",
                            color = CrimsonError,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (conflicts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = CrimsonError.copy(alpha = 0.14f)),
                            border = BorderStroke(1.2.dp, CrimsonError),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("schedule_conflict_alert_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = vString(R.string.vyora_tv_schedule_conflict_title, conflicts.size),
                                        color = CrimsonError,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                conflicts.forEach { conf ->
                                    val cRange = "${timeOnlyFormatter.format(Date(conf.existingItem.scheduledStartAtMs))}→${timeOnlyFormatter.format(Date(conf.existingItem.effectiveEndAtMs()))}"
                                    Text(
                                        text = "• ${conf.existingItem.title} ($cRange) — تداخل ${conf.overlapMinutes} دقيقة",
                                        color = CrimsonError,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (isAdminActor) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = vString(R.string.vyora_tv_admin_override_conflict),
                                            color = CrimsonError,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(
                                            checked = adminOverrideChecked,
                                            onCheckedChange = { adminOverrideChecked = it }
                                        )
                                    }
                                } else {
                                    Text(
                                        text = vString(R.string.vyora_tv_conflict_resolve_hint),
                                        color = CrimsonError,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }

                    if (isUploading) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (uploadProgress.coerceIn(0, 100) / 100f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "جاري الرفع السحابي: $uploadProgress%",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.secondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    onConfirm(
                        ChannelScheduleConfirmPayload(
                            title = title.trim(),
                            description = description.trim(),
                            startAtMs = startAtMs,
                            endAtMs = effectiveEndMs,
                            sourceType = sourceType,
                            durationSec = computedDurationSec,
                            mediaUrl = cleanMedia,
                            backupMediaUrl = cleanBackup,
                            mediaKind = mediaKind,
                            allowConflictOverride = isAdminActor && adminOverrideChecked
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (conflicts.isEmpty()) EmeraldLive else CrimsonError,
                    contentColor = Color.White
                ),
                modifier = Modifier.height(48.dp).testTag("movie_schedule_confirm_btn")
            ) {
                Text(if (hasLocalVideoUri) "رفع وجدولة" else "حفظ الجدولة")
            }
        },
        dismissButton = {
            TextButton(enabled = !isUploading, onClick = onDismiss) {
                Text(vString(R.string.dismiss))
            }
        }
    )
}

@Composable
fun ChannelAdEditorDialog(
    initial: ChannelAd?,
    settings: AdminSettings,
    isArabic: Boolean,
    isUploading: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        bodyText: String,
        mediaType: String,
        mediaUri: Uri?,
        existingMediaUrl: String,
        placement: String,
        ctaUrl: String,
        startAtMs: Long,
        endAtMs: Long,
        displayDurationSec: Long,
        maxRepeats: Long,
        repeatIntervalSec: Long,
        isActive: Boolean,
        ownerSharePercent: Long
    ) -> Unit
) {
    val tokens = VyoraTheme.tokens
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var bodyText by remember { mutableStateOf(initial?.bodyText.orEmpty()) }
    var mediaType by remember { mutableStateOf(initial?.mediaType ?: ChannelAdMediaType.TEXT.key) }
    var pickedMediaUri by remember { mutableStateOf<Uri?>(null) }
    var existingMediaUrl by remember { mutableStateOf(initial?.mediaUrl.orEmpty()) }
    var placement by remember { mutableStateOf(initial?.placement ?: ChannelAdPlacement.BANNER.key) }
    var ctaUrl by remember { mutableStateOf(initial?.ctaUrl.orEmpty()) }
    var durationHours by remember { mutableStateOf("24") }
    var displaySecStr by remember { mutableStateOf((initial?.displayDurationSec ?: 10L).toString()) }
    var maxRepeatsStr by remember { mutableStateOf((initial?.maxRepeats ?: 3L).toString()) }
    var intervalSecStr by remember { mutableStateOf((initial?.repeatIntervalSec ?: 180L).toString()) }
    val minShare = settings.channelAdMinSharePercent.coerceIn(0L, 100L)
    val maxShare = settings.channelAdMaxSharePercent.coerceIn(minShare, 100L)
    var ownerShareStr by remember {
        mutableStateOf((initial?.ownerSharePercent ?: settings.channelAdDefaultSharePercent).coerceIn(minShare, maxShare).toString())
    }
    var isActive by remember { mutableStateOf(initial?.isActive ?: true) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pickedMediaUri = uri
            mediaType = ChannelAdMediaType.IMAGE.key
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pickedMediaUri = uri
            mediaType = ChannelAdMediaType.VIDEO.key
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        title = {
            Text(
                text = if (initial == null) "إنشاء إعلان خاص بالقناة" else "تعديل إعلان القناة",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("عنوان الإعلان") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ad_editor_title_input")
                    )
                    OutlinedTextField(
                        value = bodyText,
                        onValueChange = { bodyText = it },
                        label = { Text("نص الإعلان") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ctaUrl,
                        onValueChange = { ctaUrl = it },
                        label = { Text("رابط عند الضغط (https://... اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("مكان العرض (داخل هذه القناة فقط)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ChannelAdPlacement.entries, key = { it.key }) { pl ->
                            FilterChip(
                                selected = placement == pl.key,
                                onClick = { placement = pl.key },
                                label = { Text(pl.label(isArabic)) }
                            )
                        }
                    }

                    Text("نوع وسائط الإعلان", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ChannelAdMediaType.entries, key = { it.key }) { mt ->
                            FilterChip(
                                selected = mediaType == mt.key,
                                onClick = { mediaType = mt.key },
                                label = { Text(mt.label(isArabic)) }
                            )
                        }
                    }

                    if (mediaType != ChannelAdMediaType.TEXT.key) {
                        OutlinedButton(
                            onClick = {
                                val mediaKind = if (mediaType == ChannelAdMediaType.VIDEO.key) {
                                    ActivityResultContracts.PickVisualMedia.VideoOnly
                                } else {
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                }
                                if (mediaType == ChannelAdMediaType.VIDEO.key) {
                                    videoPicker.launch(PickVisualMediaRequest(mediaKind))
                                } else {
                                    imagePicker.launch(PickVisualMediaRequest(mediaKind))
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                when {
                                    pickedMediaUri != null -> "تم اختيار الملف ✓"
                                    existingMediaUrl.isNotBlank() -> "تغيير وسائط الإعلان"
                                    else -> "اختيار صورة / فيديو للإعلان"
                                }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = displaySecStr,
                            onValueChange = { displaySecStr = it },
                            label = { Text("مدة الظهور (ث)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxRepeatsStr,
                            onValueChange = { maxRepeatsStr = it },
                            label = { Text("أقصى تكرار") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = intervalSecStr,
                            onValueChange = { intervalSecStr = it },
                            label = { Text("فاصل التكرار (ث)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = durationHours,
                            onValueChange = { durationHours = it },
                            label = { Text("صلاحية الحملة (ساعات)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = ownerShareStr,
                        onValueChange = { ownerShareStr = it },
                        label = { Text("نسبة أرباحك % (الحد المسموح: $minShare%–$maxShare%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("الإعلان نشط حالياً")
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isUploading && title.isNotBlank(),
                onClick = {
                    val now = System.currentTimeMillis()
                    val hours = durationHours.toLongOrNull()?.coerceIn(1L, 8760L) ?: 24L
                    val dispSec = displaySecStr.toLongOrNull()?.coerceIn(3L, 60L) ?: 10L
                    val maxRep = maxRepeatsStr.toLongOrNull()?.coerceIn(1L, 50L) ?: 3L
                    val intSec = intervalSecStr.toLongOrNull()?.coerceIn(15L, 7200L) ?: 180L
                    val share = ownerShareStr.toLongOrNull()?.coerceIn(minShare, maxShare) ?: minShare
                    onSave(
                        title,
                        bodyText,
                        mediaType,
                        pickedMediaUri,
                        existingMediaUrl,
                        placement,
                        ctaUrl,
                        initial?.startAtMs?.takeIf { it > 0L } ?: now,
                        now + hours * 3600_000L,
                        dispSec,
                        maxRep,
                        intSec,
                        isActive,
                        share
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                modifier = Modifier.height(48.dp).testTag("ad_editor_save_btn")
            ) {
                Text(if (isUploading) "جاري الرفع…" else vString(R.string.save))
            }
        },
        dismissButton = {
            TextButton(enabled = !isUploading, onClick = onDismiss) {
                Text(vString(R.string.dismiss))
            }
        }
    )
}

@Composable
fun ChannelNewsEditorDialog(
    initial: ChannelNewsItem?,
    onDismiss: () -> Unit,
    onSave: (text: String, durationHours: Long, priority: Long, isActive: Boolean) -> Unit
) {
    val tokens = VyoraTheme.tokens
    var text by remember { mutableStateOf(initial?.text.orEmpty()) }
    var hoursStr by remember { mutableStateOf("24") }
    var priorityStr by remember { mutableStateOf((initial?.priority ?: 10L).toString()) }
    var isActive by remember { mutableStateOf(initial?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "إضافة خبر لشريط القناة" else "تعديل الخبر", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("نص الخبر العاجل") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("news_editor_text_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hoursStr,
                        onValueChange = { hoursStr = it },
                        label = { Text("المدة (ساعات)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = priorityStr,
                        onValueChange = { priorityStr = it },
                        label = { Text("الأولوية (1-100)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("مفعّل في الشريط")
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = text.trim().length >= 2,
                onClick = {
                    val hrs = hoursStr.toLongOrNull()?.coerceIn(1L, 8760L) ?: 24L
                    val pri = priorityStr.toLongOrNull()?.coerceIn(1L, 100L) ?: 10L
                    onSave(text, hrs, pri, isActive)
                },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                modifier = Modifier.height(48.dp).testTag("news_editor_save_btn")
            ) {
                Text(vString(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(vString(R.string.dismiss)) }
        }
    )
}
