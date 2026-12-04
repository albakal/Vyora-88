package com.example.ui.channels

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelPurchaseDuration
import com.example.data.model.PendingChannelPurchaseDraft
import com.example.ui.VyoraAppViewModel
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuyChannelScreen(
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onProceedToPaymentMethods: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val settings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val packages by viewModel.channelPackages.collectAsStateWithLifecycle()

    var selectedPkgId by remember(packages) { mutableStateOf(packages.firstOrNull()?.id.orEmpty()) }
    val selectedPackage = remember(packages, selectedPkgId) {
        packages.firstOrNull { it.id == selectedPkgId } ?: packages.firstOrNull()
    }

    var selectedDuration by remember { mutableStateOf(ChannelPurchaseDuration.TWELVE_MONTHS) }
    var channelName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ChannelCategory.BROADCASTER.key) }
    var operatingHours by remember { mutableStateOf("يومياً 6:00 م - 12:00 ص") }

    val resolvedPricePoints = settings.resolveChannelPriceForDuration(
        months = selectedDuration.months,
        packageBasePrice = selectedPackage?.pricePoints
    )
    val priceUsd = resolvedPricePoints * settings.pointValueUsd.coerceIn(0.0001, 1.0)
    val priceEgp = settings.egpForPoints(resolvedPricePoints)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.channels_buy_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("buy_channel_back_btn")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = vString(R.string.back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = EmeraldLive.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.Radio, contentDescription = null, tint = EmeraldLive)
                            Text(
                                text = vString(R.string.channels_quran_free_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldLive,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (!settings.channelPurchaseEnabled) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Text(
                                text = vString(R.string.channels_purchase_disabled),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                // Package selector
                if (packages.isNotEmpty()) {
                    item {
                        Text(
                            text = vString(R.string.admin_channels_packages_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(packages, key = { it.id }) { pkg ->
                        val isSelected = selectedPackage?.id == pkg.id
                        val pkgEgp = settings.egpForPoints(pkg.pricePoints)
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) tokens.primary.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) tokens.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPkgId = pkg.id }
                                .testTag("channel_pkg_${pkg.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isArabic) pkg.nameAr else pkg.nameEn.ifBlank { pkg.nameAr },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(shape = RoundedCornerShape(10.dp), color = tokens.primary) {
                                        Text(
                                            text = String.format(Locale.US, "%d pts • %.0f EGP", pkg.pricePoints, pkgEgp),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = tokens.onPrimary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                val desc = if (isArabic) pkg.descriptionAr else pkg.descriptionEn.ifBlank { pkg.descriptionAr }
                                if (desc.isNotBlank()) {
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Duration Plan Selector (6 Months vs 1 Year)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = vString(R.string.channel_duration_section_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ChannelPurchaseDuration.entries.forEach { plan ->
                                val isPlanSelected = selectedDuration == plan
                                val planPts = settings.resolveChannelPriceForDuration(
                                    months = plan.months,
                                    packageBasePrice = selectedPackage?.pricePoints
                                )
                                val planUsd = planPts * settings.pointValueUsd.coerceIn(0.0001, 1.0)
                                val planEgp = settings.egpForPoints(planPts)
                                val titleRes = if (plan == ChannelPurchaseDuration.SIX_MONTHS) {
                                    R.string.channel_duration_6m_title
                                } else {
                                    R.string.channel_duration_12m_title
                                }
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isPlanSelected) tokens.primary.copy(alpha = 0.14f)
                                        else MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(
                                        width = if (isPlanSelected) 1.75.dp else 1.dp,
                                        color = if (isPlanSelected) tokens.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedDuration = plan }
                                        .testTag("channel_duration_${plan.months}m_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = vString(titleRes),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (isPlanSelected) {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = null,
                                                    tint = tokens.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = String.format(Locale.US, "%d pts", planPts),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isPlanSelected) tokens.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = String.format(Locale.US, "$%.2f • %.0f EGP", planUsd, planEgp),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Features, Services, & Benefits
                item {
                    val combinedFeatures = buildList {
                        selectedPackage?.features?.let { addAll(it) }
                        selectedPackage?.services?.let { addAll(it) }
                        selectedPackage?.benefits?.let { addAll(it) }
                        addAll(settings.defaultChannelFeatures)
                    }.distinct()
                    if (combinedFeatures.isNotEmpty()) {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Verified, contentDescription = null, tint = tokens.secondary)
                                    Text(
                                        text = vString(R.string.channels_buy_features_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                combinedFeatures.forEach { feat ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldLive,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(text = feat, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                if (settings.channelPaymentNotes.isNotBlank()) {
                                    Text(
                                        text = settings.channelPaymentNotes,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.secondary
                                    )
                                }
                            }
                        }
                    }
                }

                // Channel creation form
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = channelName,
                                onValueChange = { channelName = it },
                                label = { Text(vString(R.string.channels_buy_name_label)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("buy_channel_name_input")
                            )
                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                label = { Text(vString(R.string.channels_buy_desc_label)) },
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("buy_channel_desc_input")
                            )
                            Text(
                                text = vString(R.string.channels_buy_category_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ChannelCategory.selectableForCreators(), key = { it.key }) { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat.key,
                                        onClick = { selectedCategory = cat.key },
                                        label = { Text(cat.label(isArabic)) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = operatingHours,
                                onValueChange = { operatingHours = it },
                                label = { Text(vString(R.string.channels_buy_hours_label)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("buy_channel_hours_input")
                            )

                            Button(
                                enabled = settings.channelPurchaseEnabled && channelName.isNotBlank(),
                                onClick = {
                                    val pkgName = if (isArabic) {
                                        selectedPackage?.nameAr.orEmpty()
                                    } else {
                                        selectedPackage?.nameEn?.ifBlank { selectedPackage.nameAr }.orEmpty()
                                    }
                                    viewModel.setPendingChannelPurchase(
                                        PendingChannelPurchaseDraft(
                                            channelName = channelName.trim(),
                                            description = description.trim(),
                                            category = selectedCategory,
                                            operatingHours = operatingHours.trim(),
                                            packageId = selectedPackage?.id ?: "standard_channel",
                                            packageTitle = pkgName,
                                            pricePoints = resolvedPricePoints,
                                            durationMonths = selectedDuration.months,
                                            durationDays = selectedDuration.days
                                        )
                                    )
                                    onProceedToPaymentMethods()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primary,
                                    contentColor = tokens.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("buy_channel_proceed_payment_btn")
                            ) {
                                Icon(Icons.Filled.Payment, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${vString(R.string.channels_buy_proceed_btn)} (${resolvedPricePoints} pts • ${String.format(Locale.US, "$%.2f / %.0f EGP", priceUsd, priceEgp)})",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
