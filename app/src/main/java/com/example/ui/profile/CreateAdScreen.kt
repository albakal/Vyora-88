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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AdCampaign
import com.example.data.model.AdTemplateCatalog
import com.example.data.remote.UploadStatus
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.AdBannerCard
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateAdScreen(
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onNavigateToWalletTopUp: () -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val wallet by viewModel.wallet.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val myAds by viewModel.myAds.collectAsStateWithLifecycle()
    val isPublishing by viewModel.isPublishingAd.collectAsStateWithLifecycle()
    val uploadState by viewModel.adUploadState.collectAsStateWithLifecycle()

    var mediaType by remember { mutableStateOf("template_image") } // "template_image" | "image" | "video"
    var selectedTemplateId by remember { mutableStateOf(AdTemplateCatalog.templates.first().id) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var ctaUrl by remember { mutableStateOf("") }
    var adType by remember { mutableStateOf("banner") } // "banner" | "interstitial"
    var budgetMode by remember { mutableStateOf("fixed_duration") } // "fixed_duration" | "until_balance_depleted"
    var durationDaysText by remember { mutableStateOf("1") }
    var budgetPointsText by remember { mutableStateOf("100") }

    var editingAd by remember { mutableStateOf<AdCampaign?>(null) }
    var refillingAd by remember { mutableStateOf<AdCampaign?>(null) }
    var deletingAd by remember { mutableStateOf<AdCampaign?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedImageUri = uri
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedVideoUri = uri
    }

    val baseDailyPrice = if (adType == "interstitial") {
        adminSettings.interstitialAdPricePoints.coerceIn(1L, 100_000L)
    } else {
        adminSettings.bannerAdPricePoints.coerceIn(1L, 100_000L)
    }
    val cpi = if (adType == "interstitial") {
        adminSettings.interstitialImpressionCostPoints.coerceIn(1L, 1000L)
    } else {
        adminSettings.bannerImpressionCostPoints.coerceIn(1L, 1000L)
    }
    val safeDays = (durationDaysText.toLongOrNull() ?: 1L).coerceIn(1L, 365L)
    val safeBudgetPoints = (budgetPointsText.toLongOrNull() ?: cpi).coerceIn(cpi, 1_000_000L)
    val requiredPoints = if (budgetMode == "until_balance_depleted") {
        safeBudgetPoints
    } else {
        (baseDailyPrice * safeDays).coerceIn(1L, 1_000_000L)
    }

    val currentPoints = (wallet?.points ?: 0L).coerceAtLeast(0L)
    val currentUsd = wallet?.balanceUsd ?: 0.0
    val hasEnoughBalance = currentPoints >= requiredPoints

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.create_ad_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("create_ad_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (!adminSettings.adsEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                VyoraEmptyState(
                    icon = Icons.Filled.Campaign,
                    title = vString(R.string.create_ad_screen_title),
                    subtitle = vString(R.string.settings_ads_disabled)
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = tokens.primary.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = tokens.secondary)
                        Text(
                            text = vString(R.string.ad_wallet_balance_label, currentPoints.toInt(), currentUsd),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = vString(R.string.ad_media_source_label),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = mediaType == "template_image",
                                onClick = { mediaType = "template_image" },
                                leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(vString(R.string.ad_source_template)) },
                                modifier = Modifier.testTag("ad_source_template_chip")
                            )
                            FilterChip(
                                selected = mediaType == "image",
                                onClick = { mediaType = "image" },
                                leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(vString(R.string.ad_source_image)) },
                                modifier = Modifier.testTag("ad_source_image_chip")
                            )
                            FilterChip(
                                selected = mediaType == "video",
                                onClick = { mediaType = "video" },
                                leadingIcon = { Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(vString(R.string.ad_source_video)) },
                                modifier = Modifier.testTag("ad_source_video_chip")
                            )
                        }

                        when (mediaType) {
                            "template_image" -> {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(AdTemplateCatalog.templates, key = { it.id }) { tpl ->
                                        val isSelected = selectedTemplateId == tpl.id
                                        Column(
                                            modifier = Modifier
                                                .width(156.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .border(
                                                    width = if (isSelected) 2.5.dp else 1.dp,
                                                    color = if (isSelected) tokens.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .clickable { selectedTemplateId = tpl.id }
                                                .testTag("ad_template_card_${tpl.id}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(86.dp)
                                            ) {
                                                Image(
                                                    painter = painterResource(id = tpl.drawableResId),
                                                    contentDescription = tpl.localizedTitle(isArabic),
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = null,
                                                        tint = tokens.secondary,
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(6.dp)
                                                            .size(22.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = tpl.localizedTitle(isArabic),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            "image" -> {
                                if (selectedImageUri != null) {
                                    AsyncImage(
                                        model = selectedImageUri,
                                        contentDescription = vString(R.string.ad_image_selected_label),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        imagePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("ad_pick_image_btn")
                                ) {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(vString(R.string.ad_pick_image_btn))
                                }
                                if (selectedImageUri != null) {
                                    Text(
                                        text = vString(R.string.ad_image_selected_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldLive,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            "video" -> {
                                OutlinedButton(
                                    onClick = {
                                        videoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("ad_pick_video_btn")
                                ) {
                                    Icon(Icons.Filled.VideoLibrary, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(vString(R.string.ad_pick_video_btn))
                                }
                                if (selectedVideoUri != null) {
                                    Text(
                                        text = vString(R.string.ad_video_selected_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldLive,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text(vString(R.string.ad_title_label)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ad_title_input")
                        )

                        OutlinedTextField(
                            value = details,
                            onValueChange = { details = it },
                            label = { Text(vString(R.string.ad_details_label)) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ad_details_input")
                        )

                        OutlinedTextField(
                            value = ctaUrl,
                            onValueChange = { ctaUrl = it },
                            label = { Text(vString(R.string.ad_cta_url_label)) },
                            supportingText = { Text(vString(R.string.ad_cta_url_helper)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ad_cta_url_input")
                        )

                        Text(
                            text = vString(R.string.ad_placement_type_label),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = adType == "banner",
                                onClick = { adType = "banner" },
                                label = {
                                    Text("${vString(R.string.ad_type_banner)} • ${adminSettings.bannerAdPricePoints} pts/d")
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("ad_type_banner_chip")
                            )
                            FilterChip(
                                selected = adType == "interstitial",
                                onClick = { adType = "interstitial" },
                                label = {
                                    Text("${vString(R.string.ad_type_interstitial)} • ${adminSettings.interstitialAdPricePoints} pts/d")
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("ad_type_interstitial_chip")
                            )
                        }

                        Text(
                            text = vString(R.string.ad_budget_mode_label),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = budgetMode == "fixed_duration",
                                onClick = { budgetMode = "fixed_duration" },
                                label = { Text(vString(R.string.ad_mode_fixed_duration)) },
                                modifier = Modifier.testTag("ad_mode_fixed_chip")
                            )
                            FilterChip(
                                selected = budgetMode == "until_balance_depleted",
                                onClick = { budgetMode = "until_balance_depleted" },
                                label = { Text(vString(R.string.ad_mode_until_depleted)) },
                                modifier = Modifier.testTag("ad_mode_depleted_chip")
                            )
                        }

                        if (budgetMode == "fixed_duration") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(1L, 3L, 7L, 14L, 30L).forEach { days ->
                                    FilterChip(
                                        selected = durationDaysText == days.toString(),
                                        onClick = { durationDaysText = days.toString() },
                                        label = { Text("${days}d") },
                                        modifier = Modifier.testTag("ad_duration_${days}d_chip")
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = durationDaysText,
                                onValueChange = { durationDaysText = it.filter { ch -> ch.isDigit() } },
                                label = { Text(vString(R.string.ad_duration_days_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ad_duration_days_input")
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(50L, 100L, 250L, 500L).forEach { preset ->
                                    FilterChip(
                                        selected = budgetPointsText == preset.toString(),
                                        onClick = { budgetPointsText = preset.toString() },
                                        label = { Text("$preset pts") }
                                    )
                                }
                                if (currentPoints >= cpi) {
                                    FilterChip(
                                        selected = budgetPointsText == currentPoints.toString(),
                                        onClick = { budgetPointsText = currentPoints.toString() },
                                        label = { Text(vString(R.string.ad_use_full_wallet_btn, currentPoints.toInt())) },
                                        modifier = Modifier.testTag("ad_use_full_wallet_chip")
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = budgetPointsText,
                                onValueChange = { budgetPointsText = it.filter { ch -> ch.isDigit() } },
                                label = { Text(vString(R.string.ad_budget_points_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ad_budget_points_input")
                            )
                            val estViews = (safeBudgetPoints / cpi).coerceAtLeast(1L)
                            Text(
                                text = vString(R.string.ad_per_view_cost_info, cpi.toInt(), estViews.toInt()),
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.secondary
                            )
                        }

                        Text(
                            text = vString(R.string.ad_cost_summary, requiredPoints.toInt()),
                            style = MaterialTheme.typography.titleSmall,
                            color = AmberGold,
                            fontWeight = FontWeight.Bold
                        )

                        if (uploadState is UploadStatus.Progress) {
                            val pct = (uploadState as UploadStatus.Progress).percent
                            Text(
                                text = "${vString(R.string.ad_uploading_label)} $pct%",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.secondary
                            )
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else if (isPublishing) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        val hasValidMedia = when (mediaType) {
                            "image" -> selectedImageUri != null
                            "video" -> selectedVideoUri != null
                            else -> true
                        }
                        val canSubmitFields = title.isNotBlank() && details.isNotBlank() && hasValidMedia

                        Button(
                            onClick = {
                                if (!hasEnoughBalance) {
                                    onNavigateToWalletTopUp()
                                } else {
                                    viewModel.publishUserAd(
                                        context = context,
                                        title = title,
                                        details = details,
                                        adType = adType,
                                        mediaType = mediaType,
                                        videoUri = selectedVideoUri,
                                        imageUri = selectedImageUri,
                                        templateId = if (mediaType == "template_image") selectedTemplateId else "",
                                        ctaUrl = ctaUrl.trim(),
                                        budgetMode = budgetMode,
                                        durationDays = safeDays,
                                        allocatedBudgetPoints = safeBudgetPoints,
                                        onSuccess = {
                                            title = ""
                                            details = ""
                                            ctaUrl = ""
                                            selectedVideoUri = null
                                            selectedImageUri = null
                                        },
                                        onInsufficientBalance = onNavigateToWalletTopUp
                                    )
                                }
                            },
                            enabled = !isPublishing && (!hasEnoughBalance || canSubmitFields),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (hasEnoughBalance) tokens.tertiary else AmberGold,
                                contentColor = if (hasEnoughBalance) tokens.onTertiary else Color.Black
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ad_publish_or_charge_btn")
                        ) {
                            Text(
                                text = if (hasEnoughBalance) {
                                    vString(R.string.publish_ad_pay_btn, requiredPoints.toInt())
                                } else {
                                    vString(R.string.ad_charge_wallet_btn)
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (title.isNotBlank() || details.isNotBlank() || selectedImageUri != null || ctaUrl.isNotBlank()) {
                item {
                    AdBannerCard(
                        ad = AdCampaign(
                            id = "preview",
                            username = "you",
                            title = title.ifBlank { vString(R.string.ad_title_label) },
                            details = details.ifBlank { vString(R.string.ad_details_label) },
                            mediaType = mediaType,
                            mediaUrl = if (mediaType == "image") selectedImageUri?.toString().orEmpty() else "",
                            templateId = if (mediaType == "template_image") selectedTemplateId else "",
                            adType = adType,
                            ctaUrl = AdCampaign.normalizeCtaUrl(ctaUrl)
                        ),
                        onImpression = {},
                        onClick = {}
                    )
                }
            }

            item {
                Text(
                    text = vString(R.string.ad_my_campaigns_title, myAds.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(myAds, key = { it.id }) { ad ->
                MyAdCampaignCard(
                    ad = ad,
                    onToggleStatus = { viewModel.toggleMyAdStatus(ad) },
                    onEdit = { editingAd = ad },
                    onTopUpBudget = { refillingAd = ad },
                    onDelete = { deletingAd = ad }
                )
            }
        }
    }

    editingAd?.let { adToEdit ->
        UserEditAdDialog(
            ad = adToEdit,
            isPublishing = isPublishing,
            uploadState = uploadState,
            onDismiss = { editingAd = null },
            onSave = { nextTitle, nextDetails, nextType, nextMediaType, nextVideoUri, nextImageUri, existingUrl, tplId, nextCta, nextMode, nextDays, nextStatus ->
                viewModel.editUserAd(
                    context = context,
                    ad = adToEdit,
                    title = nextTitle,
                    details = nextDetails,
                    adType = nextType,
                    mediaType = nextMediaType,
                    videoUri = nextVideoUri,
                    imageUri = nextImageUri,
                    existingMediaUrl = existingUrl,
                    templateId = tplId,
                    ctaUrl = nextCta,
                    budgetMode = nextMode,
                    durationDays = nextDays,
                    status = nextStatus,
                    onSuccess = { editingAd = null }
                )
            }
        )
    }

    refillingAd?.let { adToRefill ->
        UserTopUpAdBudgetDialog(
            ad = adToRefill,
            walletPoints = currentPoints,
            onDismiss = { refillingAd = null },
            onConfirm = { addPts ->
                viewModel.topUpUserAdBudget(
                    ad = adToRefill,
                    additionalPoints = addPts,
                    onSuccess = { refillingAd = null },
                    onInsufficientBalance = {
                        refillingAd = null
                        onNavigateToWalletTopUp()
                    }
                )
            },
            onGoChargeWallet = {
                refillingAd = null
                onNavigateToWalletTopUp()
            }
        )
    }

    deletingAd?.let { adToDelete ->
        DeleteAdConfirmDialog(
            adTitle = adToDelete.title,
            onDismiss = { deletingAd = null },
            onConfirm = {
                viewModel.deleteAdCampaign(adToDelete.id)
                deletingAd = null
            }
        )
    }
}
