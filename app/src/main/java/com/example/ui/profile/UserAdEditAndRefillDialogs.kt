package com.example.ui.profile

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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AdCampaign
import com.example.data.model.AdTemplateCatalog
import com.example.data.remote.UploadStatus
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyAdCampaignCard(
    ad: AdCampaign,
    onToggleStatus: () -> Unit,
    onEdit: () -> Unit,
    onTopUpBudget: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val nowMs = System.currentTimeMillis()
    val statusText = when {
        ad.status == "rejected" -> "REJECTED"
        ad.isBalanceDepleted() || ad.status == "depleted" -> vString(R.string.ad_status_depleted)
        ad.isExpired(nowMs) -> vString(R.string.ad_expired_label)
        else -> ad.status.uppercase()
    }
    val statusColor = when {
        ad.isEligibleToShow(nowMs) -> EmeraldLive
        ad.status == "rejected" || ad.status == "depleted" -> CrimsonError
        else -> AmberGold
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("my_ad_card_${ad.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ad.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${ad.adType.uppercase()} • $statusText",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
            }

            if (ad.mediaType == "image" && ad.mediaUrl.startsWith("https://")) {
                AsyncImage(
                    model = ad.mediaUrl,
                    contentDescription = ad.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }

            Text(
                text = ad.details,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            val budgetOrScheduleText = if (ad.budgetMode == "until_balance_depleted") {
                vString(R.string.ad_remaining_balance_line, ad.pointsRemaining.toInt(), ad.pointsCost.toInt()) +
                    " • ${ad.costPerImpression} pts/view"
            } else if (ad.expiresAtMs > 0L) {
                val remMs = (ad.expiresAtMs - nowMs)
                if (remMs <= 0L) {
                    vString(R.string.ad_expired_label)
                } else {
                    val daysLeft = ((remMs + 86_399_999L) / 86_400_000L).coerceAtLeast(1L)
                    if (daysLeft <= 1L) vString(R.string.ad_expires_soon)
                    else vString(R.string.ad_expires_in_days, daysLeft.toInt())
                }
            } else {
                vString(R.string.ad_mode_fixed_duration)
            }

            Text(
                text = budgetOrScheduleText,
                style = MaterialTheme.typography.labelMedium,
                color = AmberGold,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = vString(R.string.ad_stats_line, ad.impressionsCount.toInt(), ad.clicksCount.toInt()),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.secondary
            )

            val resolvedCta = ad.resolvedCtaUrl()
            if (resolvedCta.isNotBlank()) {
                Text(
                    text = vString(R.string.ad_cta_preview_label, resolvedCta),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (ad.status != "rejected") {
                    OutlinedButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("edit_my_ad_${ad.id}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(vString(R.string.ad_edit_btn))
                    }

                    if (ad.budgetMode == "until_balance_depleted") {
                        OutlinedButton(
                            onClick = onTopUpBudget,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("refill_my_ad_${ad.id}")
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(vString(R.string.ad_refill_btn))
                        }
                    }

                    if (!ad.isBalanceDepleted()) {
                        OutlinedButton(
                            onClick = onToggleStatus,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("toggle_my_ad_${ad.id}")
                        ) {
                            Text(
                                if (ad.status == "active") vString(R.string.ad_pause_btn)
                                else vString(R.string.ad_resume_btn)
                            )
                        }
                    }
                }

                TextButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("delete_my_ad_${ad.id}")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(vString(R.string.ad_delete_btn), color = CrimsonError)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserEditAdDialog(
    ad: AdCampaign,
    isPublishing: Boolean,
    uploadState: UploadStatus?,
    onDismiss: () -> Unit,
    onSave: (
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
        status: String
    ) -> Unit
) {
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tokens = VyoraTheme.tokens
    var title by remember(ad.id) { mutableStateOf(ad.title) }
    var details by remember(ad.id) { mutableStateOf(ad.details) }
    var ctaUrl by remember(ad.id) { mutableStateOf(ad.ctaUrl) }
    var mediaType by remember(ad.id) { mutableStateOf(ad.mediaType.ifBlank { "template_image" }) }
    var selectedTemplateId by remember(ad.id) {
        mutableStateOf(ad.templateId.ifBlank { AdTemplateCatalog.templates.first().id })
    }
    var selectedImageUri by remember(ad.id) { mutableStateOf<Uri?>(null) }
    var selectedVideoUri by remember(ad.id) { mutableStateOf<Uri?>(null) }
    var adType by remember(ad.id) { mutableStateOf(ad.adType.ifBlank { "banner" }) }
    var budgetMode by remember(ad.id) { mutableStateOf(ad.budgetMode.ifBlank { "fixed_duration" }) }
    var durationDaysText by remember(ad.id) {
        mutableStateOf((ad.durationDays.takeIf { it > 0 } ?: 7L).toString())
    }
    var status by remember(ad.id) {
        mutableStateOf(if (ad.status == "active" || ad.status == "paused") ad.status else "paused")
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedImageUri = uri
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedVideoUri = uri
    }

    val hasValidMedia = when (mediaType) {
        "image" -> selectedImageUri != null || (ad.mediaType == "image" && ad.mediaUrl.startsWith("https://"))
        "video" -> selectedVideoUri != null || (ad.mediaType == "video" && ad.mediaUrl.startsWith("https://"))
        else -> selectedTemplateId.isNotBlank()
    }

    AlertDialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        title = { Text(vString(R.string.ad_edit_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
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
                        .testTag("edit_ad_title_input")
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text(vString(R.string.ad_details_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_ad_details_input")
                )
                OutlinedTextField(
                    value = ctaUrl,
                    onValueChange = { ctaUrl = it },
                    label = { Text(vString(R.string.ad_cta_url_label)) },
                    supportingText = { Text(vString(R.string.ad_cta_url_helper)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_ad_cta_input")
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
                                        .width(108.dp)
                                        .height(64.dp)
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
                        val previewModel: Any? = selectedImageUri ?: ad.mediaUrl.takeIf { ad.mediaType == "image" && it.startsWith("https://") }
                        if (previewModel != null) {
                            AsyncImage(
                                model = previewModel,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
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
                    if (ad.budgetMode == "until_balance_depleted" || ad.pointsRemaining > 0L) {
                        FilterChip(
                            selected = budgetMode == "until_balance_depleted",
                            onClick = { budgetMode = "until_balance_depleted" },
                            label = { Text(vString(R.string.ad_mode_until_depleted)) }
                        )
                    }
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
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = status == "active",
                        onClick = { status = "active" },
                        label = { Text(vString(R.string.ad_resume_btn)) }
                    )
                    FilterChip(
                        selected = status == "paused",
                        onClick = { status = "paused" },
                        label = { Text(vString(R.string.ad_pause_btn)) }
                    )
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
                    onSave(
                        title,
                        details,
                        adType,
                        mediaType,
                        selectedVideoUri,
                        selectedImageUri,
                        ad.mediaUrl,
                        if (mediaType == "template_image") selectedTemplateId else "",
                        ctaUrl.trim(),
                        budgetMode,
                        safeDays,
                        status
                    )
                },
                enabled = !isPublishing && title.isNotBlank() && details.isNotBlank() && hasValidMedia,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_edit_ad_btn")
            ) {
                Text(vString(R.string.save_changes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPublishing) {
                Text(vString(R.string.cancel_action))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserTopUpAdBudgetDialog(
    ad: AdCampaign,
    walletPoints: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
    onGoChargeWallet: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val defaultAmount = minOf(maxOf(walletPoints, 50L), 100L)
    var amountText by remember(ad.id) { mutableStateOf(defaultAmount.toString()) }
    val requested = (amountText.toLongOrNull() ?: 0L).coerceAtLeast(0L)
    val hasEnough = requested >= 1L && walletPoints >= requested

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(vString(R.string.ad_refill_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = vString(R.string.ad_remaining_balance_line, ad.pointsRemaining.toInt(), ad.pointsCost.toInt()),
                    style = MaterialTheme.typography.labelLarge,
                    color = AmberGold
                )
                Text(
                    text = vString(R.string.live_gift_balance, walletPoints.toInt()),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.secondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(50L, 100L, 250L).forEach { preset ->
                        FilterChip(
                            selected = requested == preset,
                            onClick = { amountText = preset.toString() },
                            label = { Text("+$preset") }
                        )
                    }
                    if (walletPoints > 0L) {
                        FilterChip(
                            selected = requested == walletPoints,
                            onClick = { amountText = walletPoints.toString() },
                            label = { Text(vString(R.string.ad_use_full_wallet_btn, walletPoints.toInt())) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(vString(R.string.ad_budget_points_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (walletPoints < requested || walletPoints <= 0L) {
                        onGoChargeWallet()
                    } else {
                        onConfirm(requested)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasEnough) tokens.tertiary else AmberGold,
                    contentColor = if (hasEnough) tokens.onTertiary else Color.Black
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_refill_ad_btn")
            ) {
                Text(
                    if (hasEnough) vString(R.string.ad_refill_btn)
                    else vString(R.string.ad_charge_wallet_btn)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.cancel_action))
            }
        }
    )
}

@Composable
fun DeleteAdConfirmDialog(
    adTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(vString(R.string.ad_delete_confirm_title)) },
        text = { Text(vString(R.string.ad_delete_confirm_body, adTitle)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_delete_ad_btn")
            ) {
                Text(vString(R.string.ad_delete_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.cancel_action))
            }
        }
    )
}
