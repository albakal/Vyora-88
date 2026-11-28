package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AdCampaign
import com.example.data.model.AdTemplateCatalog
import com.example.data.model.AdminSettings
import com.example.data.remote.UploadStatus
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminCreateOrEditAdDialog(
    initialAd: AdCampaign?,
    settings: AdminSettings,
    isPublishing: Boolean,
    uploadState: UploadStatus?,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        details: String,
        adType: String,
        mediaType: String,
        videoUri: Uri?,
        imageUri: Uri?,
        existingMediaUrl: String,
        templateId: String,
        ctaUrl: String,
        budgetMode: String,
        durationDays: Long,
        pointsRemaining: Long,
        costPerImpression: Long,
        status: String
    ) -> Unit
) {
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tokens = VyoraTheme.tokens
    val isEditing = initialAd != null

    var title by remember(initialAd?.id) { mutableStateOf(initialAd?.title.orEmpty()) }
    var details by remember(initialAd?.id) { mutableStateOf(initialAd?.details.orEmpty()) }
    var ctaUrl by remember(initialAd?.id) { mutableStateOf(initialAd?.ctaUrl.orEmpty()) }
    var adType by remember(initialAd?.id) { mutableStateOf(initialAd?.adType?.ifBlank { "interstitial" } ?: "interstitial") }
    var mediaType by remember(initialAd?.id) { mutableStateOf(initialAd?.mediaType?.ifBlank { "template_image" } ?: "template_image") }
    var selectedTemplateId by remember(initialAd?.id) {
        mutableStateOf(initialAd?.templateId?.ifBlank { AdTemplateCatalog.templates.first().id } ?: AdTemplateCatalog.templates.first().id)
    }
    var selectedImageUri by remember(initialAd?.id) { mutableStateOf<Uri?>(null) }
    var selectedVideoUri by remember(initialAd?.id) { mutableStateOf<Uri?>(null) }
    var budgetMode by remember(initialAd?.id) { mutableStateOf(initialAd?.budgetMode?.ifBlank { "fixed_duration" } ?: "fixed_duration") }
    var durationDaysText by remember(initialAd?.id) { mutableStateOf((initialAd?.durationDays?.takeIf { it > 0L } ?: 7L).toString()) }
    var pointsRemainingText by remember(initialAd?.id) { mutableStateOf((initialAd?.pointsRemaining?.takeIf { it > 0L } ?: 500L).toString()) }
    var cpiText by remember(initialAd?.id) {
        val defaultCpi = if (adType == "interstitial") settings.interstitialImpressionCostPoints else settings.bannerImpressionCostPoints
        mutableStateOf((initialAd?.costPerImpression ?: defaultCpi).coerceAtLeast(1L).toString())
    }
    var status by remember(initialAd?.id) { mutableStateOf(initialAd?.status?.ifBlank { "active" } ?: "active") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedImageUri = uri
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedVideoUri = uri
    }

    val existingUrl = initialAd?.mediaUrl.orEmpty()
    val hasValidMedia = when (mediaType) {
        "image" -> selectedImageUri != null || (initialAd?.mediaType == "image" && existingUrl.startsWith("https://"))
        "video" -> selectedVideoUri != null || (initialAd?.mediaType == "video" && existingUrl.startsWith("https://"))
        else -> selectedTemplateId.isNotBlank()
    }

    AlertDialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        title = {
            Text(
                if (isEditing) vString(R.string.ad_admin_edit_dialog_title)
                else vString(R.string.ad_admin_create_btn)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(vString(R.string.ad_title_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ad_title_input")
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text(vString(R.string.ad_details_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ad_details_input")
                )
                OutlinedTextField(
                    value = ctaUrl,
                    onValueChange = { ctaUrl = it },
                    label = { Text(vString(R.string.ad_cta_url_label)) },
                    supportingText = { Text(vString(R.string.ad_cta_url_helper)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ad_cta_input")
                )

                Text(vString(R.string.ad_media_source_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = mediaType == "template_image",
                        onClick = { mediaType = "template_image" },
                        leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(vString(R.string.ad_source_template)) }
                    )
                    FilterChip(
                        selected = mediaType == "image",
                        onClick = { mediaType = "image" },
                        leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(vString(R.string.ad_source_image)) }
                    )
                    FilterChip(
                        selected = mediaType == "video",
                        onClick = { mediaType = "video" },
                        leadingIcon = { Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(vString(R.string.ad_source_video)) }
                    )
                }

                when (mediaType) {
                    "template_image" -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AdTemplateCatalog.templates, key = { it.id }) { tpl ->
                                val picked = selectedTemplateId == tpl.id
                                Box(
                                    modifier = Modifier
                                        .width(104.dp)
                                        .height(62.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (picked) 2.dp else 1.dp,
                                            color = if (picked) tokens.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { selectedTemplateId = tpl.id }
                                ) {
                                    Image(
                                        painter = painterResource(id = tpl.drawableResId),
                                        contentDescription = tpl.localizedTitle(isArabic),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (picked) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = tokens.secondary,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    "image" -> {
                        val previewModel: Any? = selectedImageUri ?: existingUrl.takeIf { initialAd?.mediaType == "image" && it.startsWith("https://") }
                        if (previewModel != null) {
                            AsyncImage(
                                model = previewModel,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(96.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                        OutlinedButton(
                            onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.ad_pick_image_btn))
                        }
                    }
                    "video" -> {
                        OutlinedButton(
                            onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.VideoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.ad_pick_video_btn))
                        }
                        if (selectedVideoUri != null) {
                            Text(vString(R.string.ad_video_selected_label), color = EmeraldLive, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Text(vString(R.string.ad_placement_type_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = adType == "banner",
                        onClick = { adType = "banner" },
                        label = { Text(vString(R.string.ad_type_banner)) }
                    )
                    FilterChip(
                        selected = adType == "interstitial",
                        onClick = { adType = "interstitial" },
                        label = { Text(vString(R.string.ad_type_interstitial)) }
                    )
                }

                Text(vString(R.string.ad_budget_mode_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = budgetMode == "fixed_duration",
                        onClick = { budgetMode = "fixed_duration" },
                        label = { Text(vString(R.string.ad_mode_fixed_duration)) }
                    )
                    FilterChip(
                        selected = budgetMode == "until_balance_depleted",
                        onClick = { budgetMode = "until_balance_depleted" },
                        label = { Text(vString(R.string.ad_mode_until_depleted)) }
                    )
                }

                if (budgetMode == "fixed_duration") {
                    OutlinedTextField(
                        value = durationDaysText,
                        onValueChange = { durationDaysText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(vString(R.string.ad_duration_days_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = pointsRemainingText,
                            onValueChange = { pointsRemainingText = it.filter { ch -> ch.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_remaining_pts_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = cpiText,
                            onValueChange = { cpiText = it.filter { ch -> ch.isDigit() } },
                            label = { Text(vString(R.string.ad_admin_cpi_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (isEditing) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("active", "paused", "depleted", "rejected").forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st.uppercase()) }
                            )
                        }
                    }
                }

                if (uploadState is UploadStatus.Progress) {
                    LinearProgressIndicator(
                        progress = { (uploadState.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (isPublishing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeDays = (durationDaysText.toLongOrNull() ?: 7L).coerceIn(1L, 365L)
                    val safeRem = (pointsRemainingText.toLongOrNull() ?: 500L).coerceIn(1L, 1_000_000L)
                    val safeCpi = (cpiText.toLongOrNull() ?: 1L).coerceIn(1L, 1000L)
                    onConfirm(
                        title,
                        details,
                        adType,
                        mediaType,
                        selectedVideoUri,
                        selectedImageUri,
                        existingUrl,
                        if (mediaType == "template_image") selectedTemplateId else "",
                        ctaUrl.trim(),
                        budgetMode,
                        safeDays,
                        safeRem,
                        safeCpi,
                        status
                    )
                },
                enabled = !isPublishing && title.isNotBlank() && details.isNotBlank() && hasValidMedia,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.secondary, contentColor = tokens.onSecondary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_save_ad_dialog_btn")
            ) {
                Text(vString(R.string.save_changes), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPublishing) {
                Text(vString(R.string.cancel_action))
            }
        }
    )
}
