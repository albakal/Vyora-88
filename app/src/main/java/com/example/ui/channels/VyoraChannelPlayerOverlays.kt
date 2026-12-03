package com.example.ui.channels

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AdCampaign
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelAdMediaType
import com.example.data.model.ChannelLogoPosition
import com.example.data.model.ChannelLogoSize
import com.example.data.model.ChannelNewsItem
import com.example.data.model.NewsTickerSpeed
import com.example.data.model.ResolvedBottomBannerAd
import com.example.data.model.VyoraChannel
import com.example.ui.components.AdBannerCard
import com.example.ui.components.StandaloneVideoPlayer
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun BoxScope.ChannelLogoWatermarkOverlay(
    logoUrl: String,
    logoPosition: ChannelLogoPosition,
    logoSize: ChannelLogoSize,
    channelName: String
) {
    if (logoUrl.isBlank()) return
    val alignment = when (logoPosition) {
        ChannelLogoPosition.TOP_START -> Alignment.TopStart
        ChannelLogoPosition.TOP_END -> Alignment.TopEnd
        ChannelLogoPosition.BOTTOM_START -> Alignment.BottomStart
        ChannelLogoPosition.BOTTOM_END -> Alignment.BottomEnd
    }
    val bottomExtraPadding = if (
        logoPosition == ChannelLogoPosition.BOTTOM_START ||
        logoPosition == ChannelLogoPosition.BOTTOM_END
    ) 38.dp else 10.dp

    val topEndOffset = if (logoPosition == ChannelLogoPosition.TOP_END) 58.dp else 10.dp

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.42f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.35f)),
        modifier = Modifier
            .zIndex(6f)
            .align(alignment)
            .padding(
                start = if (logoPosition == ChannelLogoPosition.TOP_START || logoPosition == ChannelLogoPosition.BOTTOM_START) 10.dp else 0.dp,
                end = topEndOffset,
                top = if (logoPosition == ChannelLogoPosition.TOP_START || logoPosition == ChannelLogoPosition.TOP_END) 10.dp else 0.dp,
                bottom = bottomExtraPadding
            )
            .testTag("vyora_tv_logo_watermark")
    ) {
        AsyncImage(
            model = logoUrl,
            contentDescription = channelName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .padding(4.dp)
                .size(logoSize.dpSize.dp)
                .clip(RoundedCornerShape(8.dp))
        )
    }
}

@Composable
fun BoxScope.ChannelNewsTickerBar(
    items: List<ChannelNewsItem>,
    speed: NewsTickerSpeed,
    tickerEnabled: Boolean,
    blockedByAdmin: Boolean
) {
    val tokens = VyoraTheme.tokens
    if (!tickerEnabled || blockedByAdmin || items.isEmpty()) return

    val combinedText = remember(items) {
        items.joinToString("   ✦   ") { it.text.trim() }
    }
    if (combinedText.isBlank()) return

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .zIndex(7f)
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(
                        tokens.primary.copy(alpha = 0.92f),
                        Color.Black.copy(alpha = 0.88f)
                    )
                )
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("vyora_tv_news_ticker_bar")
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = CrimsonError
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Newspaper,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = vString(R.string.vyora_tv_news_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = combinedText,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .basicMarquee(
                    iterations = Int.MAX_VALUE,
                    velocity = speed.pixelsPerSecond.dp
                )
        )
    }
}

fun buildEffectiveChannelNewsItems(
    channel: VyoraChannel,
    rawEligibleNews: List<ChannelNewsItem>,
    nowPlayingTitle: String? = null
): List<ChannelNewsItem> {
    if (rawEligibleNews.isNotEmpty()) return rawEligibleNews
    val fallbackHeadline = listOfNotNull(
        nowPlayingTitle?.takeIf { it.isNotBlank() }?.let { "يُعرض الآن: $it" },
        channel.pinnedNotificationText.takeIf { it.isNotBlank() },
        channel.upcomingBroadcastNote.takeIf { it.isNotBlank() },
        "${channel.name} — VYORA TV"
    ).distinct().joinToString("   ✦   ")
    return listOf(
        ChannelNewsItem(
            id = "fallback_${channel.id}",
            channelId = channel.id,
            text = fallbackHeadline,
            isActive = true,
            priority = 1L
        )
    )
}

@Composable
fun UnifiedBottomBannerAdBar(
    banner: ResolvedBottomBannerAd,
    compact: Boolean = false,
    onChannelImpression: (ChannelAd) -> Unit,
    onChannelClick: (ChannelAd) -> Unit,
    onPlatformImpression: (String) -> Unit,
    onPlatformClick: (AdCampaign) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("vyora_tv_unified_bottom_banner_bar")
    ) {
        when (banner) {
            is ResolvedBottomBannerAd.ChannelBanner -> {
                ChannelFixedBannerAdBar(
                    ad = banner.ad,
                    compact = compact,
                    onImpression = { onChannelImpression(banner.ad) },
                    onClick = { onChannelClick(banner.ad) }
                )
            }
            is ResolvedBottomBannerAd.PlatformBanner -> {
                AdBannerCard(
                    ad = banner.ad,
                    onImpression = onPlatformImpression,
                    onClick = onPlatformClick
                )
            }
        }
    }
}

@Composable
fun ChannelFixedBannerAdBar(
    ad: ChannelAd,
    compact: Boolean = false,
    onImpression: () -> Unit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    LaunchedEffect(ad.id) {
        onImpression()
    }
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (compact) MaterialTheme.colorScheme.surface.copy(alpha = 0.94f) else tokens.primary.copy(alpha = 0.14f)
        ),
        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                onClick()
                if (ad.ctaUrl.startsWith("http")) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ad.ctaUrl)))
                    }
                }
            }
            .testTag("vyora_tv_banner_ad_${ad.id}")
    ) {
        Row(
            modifier = Modifier.padding(if (compact) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (ad.mediaUrl.startsWith("https://") && ad.resolvedMediaType() == ChannelAdMediaType.IMAGE) {
                AsyncImage(
                    model = ad.mediaUrl,
                    contentDescription = ad.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(if (compact) 40.dp else 54.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AmberGold.copy(alpha = 0.22f),
                    modifier = Modifier.size(if (compact) 38.dp else 46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (ad.resolvedMediaType() == ChannelAdMediaType.VIDEO) {
                                Icons.Filled.PlayCircle
                            } else {
                                Icons.Filled.Campaign
                            },
                            contentDescription = ad.title,
                            tint = AmberGold
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(shape = RoundedCornerShape(4.dp), color = AmberGold) {
                        Text(
                            text = vString(R.string.vyora_tv_sponsored_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = ad.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (ad.bodyText.isNotBlank()) {
                    Text(
                        text = ad.bodyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (ad.ctaUrl.startsWith("http")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = vString(R.string.vyora_tv_open_ad_link),
                    tint = tokens.secondary
                )
            }
        }
    }
}

@Composable
fun ChannelInterstitialAdDialog(
    ad: ChannelAd,
    onImpression: () -> Unit,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    var secondsLeft by remember(ad.id) { mutableIntStateOf(ad.displayDurationSec.toInt().coerceIn(3, 60)) }

    LaunchedEffect(ad.id) {
        onImpression()
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = { if (secondsLeft <= 2) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, AmberGold),
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .testTag("vyora_tv_interstitial_ad_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = RoundedCornerShape(8.dp), color = AmberGold) {
                        Text(
                            text = "${vString(R.string.vyora_tv_interstitial_badge)} • ${secondsLeft}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("vyora_tv_interstitial_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = vString(R.string.dismiss))
                    }
                }

                if (ad.mediaUrl.startsWith("https://") && ad.resolvedMediaType() == ChannelAdMediaType.IMAGE) {
                    AsyncImage(
                        model = ad.mediaUrl,
                        contentDescription = ad.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                } else if (ad.mediaUrl.startsWith("https://") && ad.resolvedMediaType() == ChannelAdMediaType.VIDEO) {
                    StandaloneVideoPlayer(
                        videoUrl = ad.mediaUrl,
                        useController = false,
                        loop = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(CHANNEL_PLAYER_INLINE_ASPECT_RATIO)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                Text(
                    text = ad.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (ad.bodyText.isNotBlank()) {
                    Text(
                        text = ad.bodyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (ad.ctaUrl.startsWith("http")) {
                        Button(
                            onClick = {
                                onClick()
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ad.ctaUrl)))
                                }
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primary,
                                contentColor = tokens.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("vyora_tv_interstitial_cta_btn")
                        ) {
                            Text(vString(R.string.vyora_tv_open_ad_link), fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(vString(R.string.vyora_tv_skip_ad))
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelEncryptionPaywallCard(
    channel: VyoraChannel,
    walletPoints: Long,
    pointValueUsd: Double,
    isBusy: Boolean,
    onSubscribe: () -> Unit,
    onTopUp: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    val price = channel.subscriptionPricePoints.coerceAtLeast(1L)
    val usd = price * pointValueUsd.coerceIn(0.0001, 1.0)
    val hasBalance = walletPoints >= price

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, AmberGold.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vyora_tv_encryption_paywall")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = AmberGold.copy(alpha = 0.18f),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = vString(R.string.vyora_tv_encrypted_channel_title),
                        tint = AmberGold,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Text(
                text = vString(R.string.vyora_tv_encrypted_channel_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = vString(
                    R.string.vyora_tv_encrypted_channel_desc,
                    price.toInt(),
                    channel.subscriptionDurationDays.toInt()
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = tokens.primary.copy(alpha = 0.14f)
            ) {
                Text(
                    text = String.format(Locale.US, "%d pts ($%.2f) • %d يوم", price, usd, channel.subscriptionDurationDays),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.secondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Button(
                enabled = !isBusy,
                onClick = if (hasBalance) onSubscribe else onTopUp,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasBalance) EmeraldLive else AmberGold,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("vyora_tv_subscribe_btn")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.dp)
                } else {
                    Text(
                        text = if (hasBalance) {
                            vString(R.string.vyora_tv_subscribe_now_btn, price.toInt())
                        } else {
                            vString(R.string.vyora_tv_topup_to_subscribe_btn)
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelLiveOverrideBanner(
    isLiveOverride: Boolean,
    isLiveStreamConnected: Boolean
) {
    if (!isLiveOverride) return
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = CrimsonError.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vyora_tv_live_override_banner")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Filled.LiveTv, contentDescription = null, tint = CrimsonError)
            Text(
                text = if (isLiveStreamConnected) {
                    vString(R.string.vyora_tv_live_override_active_msg)
                } else {
                    vString(R.string.vyora_tv_live_override_connecting_msg)
                },
                style = MaterialTheme.typography.bodySmall,
                color = CrimsonError,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ChannelPinnedAlertCard(channel: VyoraChannel) {
    val tokens = VyoraTheme.tokens
    if (channel.pinnedNotificationText.isBlank()) return
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = tokens.secondary.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tokens.secondary.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vyora_tv_pinned_alert_card")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = tokens.secondary
            )
            Text(
                text = channel.pinnedNotificationText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
