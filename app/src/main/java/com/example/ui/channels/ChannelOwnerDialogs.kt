package com.example.ui.channels

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelAdMediaType
import com.example.data.model.ChannelAdPlacement
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelNewsItem
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChannelMovieScheduleDialog(
    initialTitle: String,
    initialDescription: String,
    initialDurationSec: Long,
    initialStartMs: Long,
    isShortVideoOnly: Boolean,
    hasLocalVideoUri: Boolean,
    isUploading: Boolean,
    uploadProgress: Int,
    onDismiss: () -> Unit,
    onConfirm: (title: String, description: String, startAtMs: Long, sourceType: String, durationSec: Long) -> Unit
) {
    val tokens = VyoraTheme.tokens
    var title by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }
    var durationStr by remember { mutableStateOf(initialDurationSec.coerceAtLeast(60L).toString()) }
    var startAtMs by remember { mutableLongStateOf(initialStartMs.coerceAtLeast(System.currentTimeMillis())) }
    var sourceType by remember {
        mutableStateOf(
            if (isShortVideoOnly) ChannelMovieSourceType.SHORT_VIDEO.key
            else if (hasLocalVideoUri) ChannelMovieSourceType.CLOUD_UPLOADED.key
            else ChannelMovieSourceType.EXTERNAL_LICENSED.key
        )
    }

    val formattedTime = remember(startAtMs) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(startAtMs))
    }

    AlertDialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        title = {
            Text(
                text = if (isShortVideoOnly) "جدولة فيديو قصير (حتى 20 دقيقة)" else "جدولة عرض في السينما",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.height(380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("عنوان الفيلم أو الفيديو") },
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
                    } else {
                        OutlinedTextField(
                            value = durationStr,
                            onValueChange = { durationStr = it },
                            label = { Text("المدة بالثواني") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "موعد الانطلاق التلقائي: $formattedTime",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.secondary,
                        fontWeight = FontWeight.Bold
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        item {
                            OutlinedButton(
                                onClick = { startAtMs = System.currentTimeMillis() + 5_000L },
                                modifier = Modifier.height(48.dp)
                            ) { Text("الآن") }
                        }
                        item {
                            OutlinedButton(
                                onClick = { startAtMs = System.currentTimeMillis() + 15L * 60_000L },
                                modifier = Modifier.height(48.dp)
                            ) { Text("+15 دقيقة") }
                        }
                        item {
                            OutlinedButton(
                                onClick = { startAtMs = System.currentTimeMillis() + 60L * 60_000L },
                                modifier = Modifier.height(48.dp)
                            ) { Text("+1 ساعة") }
                        }
                        item {
                            OutlinedButton(
                                onClick = { startAtMs += 30L * 60_000L },
                                modifier = Modifier.height(48.dp)
                            ) { Text("+30 د") }
                        }
                        item {
                            OutlinedButton(
                                onClick = { startAtMs += 24L * 3600_000L },
                                modifier = Modifier.height(48.dp)
                            ) { Text("+يوم") }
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
                enabled = !isUploading && title.isNotBlank(),
                onClick = {
                    val dur = durationStr.toLongOrNull()?.coerceAtLeast(1L) ?: initialDurationSec.coerceAtLeast(60L)
                    onConfirm(title, description, startAtMs, sourceType, dur)
                },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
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
