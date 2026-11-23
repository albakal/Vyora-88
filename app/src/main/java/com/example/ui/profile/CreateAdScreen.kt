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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AdCampaign
import com.example.data.model.AdTemplateCatalog
import com.example.data.remote.UploadStatus
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.AdBannerCard
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PulseMagenta
import com.example.ui.theme.vString

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateAdScreen(
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onNavigateToWalletTopUp: () -> Unit
) {
    val context = LocalContext.current
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val wallet by viewModel.wallet.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val myAds by viewModel.myAds.collectAsStateWithLifecycle()
    val isPublishing by viewModel.isPublishingAd.collectAsStateWithLifecycle()
    val uploadState by viewModel.adUploadState.collectAsStateWithLifecycle()

    var mediaType by remember { mutableStateOf("template_image") } // "template_image" | "video"
    var selectedTemplateId by remember { mutableStateOf(AdTemplateCatalog.templates.first().id) }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var ctaUrl by remember { mutableStateOf("") }
    var adType by remember { mutableStateOf("banner") } // "banner" | "interstitial"

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedVideoUri = uri
        }
    }

    val requiredPoints = if (adType == "interstitial") {
        adminSettings.interstitialAdPricePoints.coerceIn(1L, 100_000L)
    } else {
        adminSettings.bannerAdPricePoints.coerceIn(1L, 100_000L)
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
                    color = ElectricViolet.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = NeonCyan)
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

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = mediaType == "template_image",
                                onClick = { mediaType = "template_image" },
                                leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(vString(R.string.ad_source_template)) },
                                modifier = Modifier.testTag("ad_source_template_chip")
                            )
                            FilterChip(
                                selected = mediaType == "video",
                                onClick = { mediaType = "video" },
                                leadingIcon = { Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(vString(R.string.ad_source_video)) },
                                modifier = Modifier.testTag("ad_source_video_chip")
                            )
                        }

                        if (mediaType == "template_image") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(AdTemplateCatalog.templates, key = { it.id }) { tpl ->
                                    val isSelected = selectedTemplateId == tpl.id
                                    Column(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) NeonCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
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
                                                    tint = NeonCyan,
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
                        } else {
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
                                    Text("${vString(R.string.ad_type_banner)} • ${adminSettings.bannerAdPricePoints} pts")
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ad_type_banner_chip")
                            )
                            FilterChip(
                                selected = adType == "interstitial",
                                onClick = { adType = "interstitial" },
                                label = {
                                    Text("${vString(R.string.ad_type_interstitial)} • ${adminSettings.interstitialAdPricePoints} pts")
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ad_type_interstitial_chip")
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
                                color = NeonCyan
                            )
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else if (isPublishing) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        val canSubmitFields = title.isNotBlank() && details.isNotBlank() &&
                            (mediaType == "template_image" || selectedVideoUri != null)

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
                                        templateId = if (mediaType == "template_image") selectedTemplateId else "",
                                        ctaUrl = ctaUrl.trim(),
                                        onSuccess = {
                                            title = ""
                                            details = ""
                                            ctaUrl = ""
                                            selectedVideoUri = null
                                        },
                                        onInsufficientBalance = onNavigateToWalletTopUp
                                    )
                                }
                            },
                            enabled = !isPublishing && (!hasEnoughBalance || canSubmitFields),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (hasEnoughBalance) PulseMagenta else AmberGold,
                                contentColor = if (hasEnoughBalance) Color.White else Color.Black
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

            if (title.isNotBlank() || details.isNotBlank()) {
                item {
                    AdBannerCard(
                        ad = AdCampaign(
                            id = "preview",
                            username = "you",
                            title = title.ifBlank { vString(R.string.ad_title_label) },
                            details = details.ifBlank { vString(R.string.ad_details_label) },
                            mediaType = mediaType,
                            templateId = if (mediaType == "template_image") selectedTemplateId else "",
                            adType = adType,
                            ctaUrl = ctaUrl.trim()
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
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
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
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${ad.adType.uppercase()} • ${ad.status.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ad.status == "active") EmeraldLive else AmberGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = ad.details,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = vString(R.string.ad_stats_line, ad.impressionsCount.toInt(), ad.clicksCount.toInt()),
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonCyan
                            )
                            if (ad.status != "rejected") {
                                OutlinedButton(
                                    onClick = { viewModel.toggleMyAdStatus(ad) },
                                    modifier = Modifier.testTag("toggle_my_ad_${ad.id}")
                                ) {
                                    Text(
                                        if (ad.status == "active") vString(R.string.ad_pause_btn)
                                        else vString(R.string.ad_resume_btn)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
