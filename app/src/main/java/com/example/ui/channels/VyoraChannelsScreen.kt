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
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.VyoraChannel
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraLiveBadge
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString

import com.example.data.model.ChannelAdResolver
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.ResolvedBottomBannerAd
import com.example.data.model.VyoraNewsDefaults
import com.example.ui.components.AdBannerCard
import kotlinx.coroutines.delay

private enum class ChannelListFilter {
    ALL, LIVE, MOVIES, SPORTS, QURAN, MINE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VyoraChannelsScreen(
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onOpenChannelDetail: (String) -> Unit,
    onOpenBuyChannel: () -> Unit,
    onOpenOwnerDashboard: (String) -> Unit = {}
) {
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val verifiedUserIds by viewModel.verifiedUserIds.collectAsStateWithLifecycle()
    val settings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val activeAds by viewModel.activeAds.collectAsStateWithLifecycle()
    val serverOffsetMs by viewModel.serverClockOffsetMs.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(ChannelListFilter.ALL) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.refreshServerClock()
    }
    var nowMs by remember(serverOffsetMs) {
        androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis() + serverOffsetMs)
    }
    androidx.compose.runtime.LaunchedEffect(serverOffsetMs) {
        while (true) {
            nowMs = System.currentTimeMillis() + serverOffsetMs
            delay(10_000L)
        }
    }
    val platformBanners = remember(activeAds, settings.adsEnabled, nowMs / 10_000L) {
        ChannelAdResolver.buildEligibleBottomBannerRotation(
            channelId = "",
            channelAds = emptyList(),
            platformAds = activeAds,
            allowChannelAds = false,
            allowPlatformAds = settings.adsEnabled,
            nowMs = nowMs
        )
    }
    var bannerIndex by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(platformBanners) {
        if (platformBanners.isEmpty()) return@LaunchedEffect
        while (true) {
            val current = platformBanners[bannerIndex % platformBanners.size]
            delay(current.rotationDurationSec * 1000L)
            bannerIndex = (bannerIndex + 1) % platformBanners.size
        }
    }

    val filteredChannels = remember(channels, filter, viewModel.currentUserId) {
        when (filter) {
            ChannelListFilter.ALL -> channels
            ChannelListFilter.LIVE -> channels.filter { it.isPlayableLive() }
            ChannelListFilter.MOVIES -> channels.filter { it.isMoviesChannel() }
            ChannelListFilter.SPORTS -> channels.filter { it.isSportsChannel() }
            ChannelListFilter.QURAN -> channels.filter { it.isQuranRadio }
            ChannelListFilter.MINE -> channels.filter {
                it.ownerUserId == viewModel.currentUserId || it.isActiveProducer(viewModel.currentUserId)
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (platformBanners.isNotEmpty()) {
                val activeBanner = platformBanners[bannerIndex % platformBanners.size]
                if (activeBanner is ResolvedBottomBannerAd.PlatformBanner) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("vyora_channels_bottom_banner_container")
                    ) {
                        AdBannerCard(
                            ad = activeBanner.ad,
                            onImpression = { viewModel.recordAdImpression(it) },
                            onClick = { viewModel.recordAdClick(it.id) }
                        )
                    }
                }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = vString(R.string.vyora_channels_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = vString(R.string.vyora_channels_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("vyora_channels_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = vString(R.string.back)
                        )
                    }
                },
                actions = {
                    if (settings.channelPurchaseEnabled) {
                        Button(
                            onClick = onOpenBuyChannel,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primary,
                                contentColor = tokens.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .height(48.dp)
                                .testTag("channels_buy_channel_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddBusiness,
                                contentDescription = vString(R.string.channels_buy_btn),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = vString(R.string.channels_buy_btn),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
            ) {
                if (settings.channelPurchaseEnabled) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = tokens.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clickable(onClick = onOpenBuyChannel)
                            .testTag("channels_buy_banner_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LiveTv,
                                contentDescription = null,
                                tint = tokens.secondary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = vString(R.string.channels_buy_screen_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${settings.defaultChannelPricePoints} pts • " +
                                        String.format(
                                            java.util.Locale.US,
                                            "%.0f EGP",
                                            settings.egpForPoints(settings.defaultChannelPricePoints)
                                        ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.secondary
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = tokens.primary
                            ) {
                                Text(
                                    text = vString(R.string.channels_buy_btn),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = filter == ChannelListFilter.ALL,
                            onClick = { filter = ChannelListFilter.ALL },
                            label = { Text(vString(R.string.channels_filter_all)) },
                            modifier = Modifier.testTag("channels_filter_all")
                        )
                    }
                    item {
                        FilterChip(
                            selected = filter == ChannelListFilter.LIVE,
                            onClick = { filter = ChannelListFilter.LIVE },
                            label = { Text(vString(R.string.channels_filter_live)) },
                            modifier = Modifier.testTag("channels_filter_live")
                        )
                    }
                    item {
                        FilterChip(
                            selected = filter == ChannelListFilter.MOVIES,
                            onClick = { filter = ChannelListFilter.MOVIES },
                            label = { Text(vString(R.string.channels_filter_movies)) },
                            modifier = Modifier.testTag("channels_filter_movies")
                        )
                    }
                    item {
                        FilterChip(
                            selected = filter == ChannelListFilter.SPORTS,
                            onClick = { filter = ChannelListFilter.SPORTS },
                            label = { Text(vString(R.string.channels_filter_sports)) },
                            modifier = Modifier.testTag("channels_filter_sports")
                        )
                    }
                    item {
                        FilterChip(
                            selected = filter == ChannelListFilter.QURAN,
                            onClick = { filter = ChannelListFilter.QURAN },
                            label = { Text(vString(R.string.channels_filter_quran)) },
                            modifier = Modifier.testTag("channels_filter_quran")
                        )
                    }
                    item {
                        FilterChip(
                            selected = filter == ChannelListFilter.MINE,
                            onClick = { filter = ChannelListFilter.MINE },
                            label = { Text(vString(R.string.channels_filter_mine)) },
                            modifier = Modifier.testTag("channels_filter_mine")
                        )
                    }
                }

                if (filteredChannels.isEmpty()) {
                    VyoraEmptyState(
                        iconKind = VyoraThemeIconKind.LIVE,
                        title = vString(R.string.vyora_channels_title),
                        subtitle = vString(R.string.channels_waiting_subtitle),
                        actionLabel = if (settings.channelPurchaseEnabled) vString(R.string.channels_buy_btn) else null,
                        onAction = if (settings.channelPurchaseEnabled) onOpenBuyChannel else null,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredChannels, key = { it.id }) { channel ->
                            VyoraChannelCard(
                                channel = channel,
                                isArabic = isArabic,
                                isOwner = !channel.isQuranRadio && (
                                    channel.ownerUserId == viewModel.currentUserId ||
                                        channel.isActiveProducer(viewModel.currentUserId)
                                    ),
                                isOwnerVerified = channel.ownerUserId in verifiedUserIds,
                                onClick = { onOpenChannelDetail(channel.id) },
                                onOpenDashboard = { onOpenOwnerDashboard(channel.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VyoraChannelCard(
    channel: VyoraChannel,
    isArabic: Boolean,
    isOwner: Boolean,
    isOwnerVerified: Boolean,
    onClick: () -> Unit,
    onOpenDashboard: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val isQuran = channel.isQuranRadio
    val isVyoraNews = channel.id == VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID
    val categoryLabel = channel.resolvedCategory().label(isArabic)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isQuran) {
                EmeraldLive.copy(alpha = 0.14f)
            } else if (isVyoraNews) {
                tokens.primary.copy(alpha = 0.10f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = if (isQuran) {
            BorderStroke(1.2.dp, EmeraldLive.copy(alpha = 0.55f))
        } else if (isVyoraNews) {
            BorderStroke(1.2.dp, tokens.primary.copy(alpha = 0.6f))
        } else if (channel.isLive) {
            BorderStroke(1.dp, tokens.tertiary.copy(alpha = 0.5f))
        } else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("vyora_channel_card_${channel.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isQuran) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = EmeraldLive.copy(alpha = 0.22f),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Radio,
                                contentDescription = channel.name,
                                tint = EmeraldLive,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                } else if (channel.logoUrl.startsWith("https://")) {
                    AsyncImage(
                        model = channel.logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    VyoraAvatar(
                        avatarUrl = channel.avatarUrl,
                        name = channel.name,
                        size = 56.dp,
                        isLive = channel.isLive
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = channel.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!isQuran && channel.isEncrypted) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AmberGold.copy(alpha = 0.2f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = vString(R.string.vyora_tv_encrypted_badge),
                                        tint = AmberGold,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "${channel.subscriptionPricePoints}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isQuran) {
                                EmeraldLive.copy(alpha = 0.2f)
                            } else {
                                tokens.primary.copy(alpha = 0.16f)
                            }
                        ) {
                            Text(
                                text = categoryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isQuran) EmeraldLive else tokens.secondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }

                        if (isVyoraNews) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = tokens.secondary.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = vString(R.string.vyora_tv_official_free_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.secondary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (!isQuran && channel.ownerUsername.isNotBlank()) {
                            Text(
                                text = "@${channel.ownerUsername}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isOwnerVerified) {
                                VerifiedBlueBadge(size = 14.dp)
                            }
                        }
                    }
                }

                if (isQuran) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldLive
                    ) {
                        Text(
                            text = vString(R.string.channels_free_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (channel.isLive || channel.hasActiveExternalStream()) {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        VyoraLiveBadge(label = vString(R.string.channels_live_badge))
                        if (channel.hasActiveExternalStream()) {
                            val extLabel = when (channel.resolvedExternalStreamType()) {
                                ExternalStreamContentType.FOREIGN_MOVIES -> vString(R.string.channels_filter_movies)
                                ExternalStreamContentType.SPORTS -> vString(R.string.channels_filter_sports)
                                else -> vString(R.string.channels_ext_stream_linked_badge)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = tokens.secondary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = extLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.secondary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = null,
                                tint = tokens.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = vString(R.string.channels_viewers_count, channel.viewerCount.toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = vString(R.string.channels_offline_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (channel.description.isNotBlank()) {
                Text(
                    text = channel.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hoursText = if (isQuran) {
                    vString(R.string.channels_quran_free_note)
                } else {
                    channel.operatingHours.ifBlank { vString(R.string.channels_waiting_subtitle) }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = hoursText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isQuran && channel.giftsCount > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "🎁 ${vString(R.string.channels_gifts_stats, channel.giftsCount.toInt(), channel.giftsPointsTotal.toInt())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGold,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (isOwner) {
                androidx.compose.material3.OutlinedButton(
                    onClick = onOpenDashboard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("channel_card_owner_panel_${channel.id}")
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(vString(R.string.vyora_tv_open_owner_panel), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
