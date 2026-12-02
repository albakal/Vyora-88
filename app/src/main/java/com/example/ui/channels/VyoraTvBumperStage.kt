package com.example.ui.channels

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelProgram
import com.example.data.model.UpcomingBumperProgram
import com.example.data.model.VyoraChannel
import com.example.data.remote.FreeCinemaCatalogService
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlin.math.sin

const val CHANNEL_PLAYER_INLINE_ASPECT_RATIO = 16f / 10.8f

/**
 * Unified animated VYORA TV intermission bumper stage shown automatically between programs.
 * Displays the animated VYORA centerpiece followed by an animated list of upcoming programs
 * and broadcast times without showing any "ended program" text.
 */
@Composable
fun VyoraTvBumperStage(
    channelName: String,
    upcomingPrograms: List<UpcomingBumperProgram>,
    durationSec: Long,
    remainingSec: Long,
    progress: Float,
    isFullscreen: Boolean,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "vyora_tv_bumper")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bumper_orbit"
    )
    val pulsePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bumper_pulse"
    )
    val brandColorA by infinite.animateColor(
        initialValue = Color(0xFF00E5FF),
        targetValue = Color(0xFFFFD54F),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bumper_color_a"
    )
    val brandColorB by infinite.animateColor(
        initialValue = Color(0xFF7C4DFF),
        targetValue = Color(0xFF1DE9B6),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bumper_color_b"
    )
    val brandColorC by infinite.animateColor(
        initialValue = Color(0xFFFF4081),
        targetValue = Color(0xFF38BDF8),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bumper_color_c"
    )

    val pageSize = if (isFullscreen) 5 else 3
    val pages = remember(upcomingPrograms, pageSize) {
        if (upcomingPrograms.isEmpty()) emptyList() else upcomingPrograms.chunked(pageSize)
    }
    var pageIndex by remember(pages.size) { mutableIntStateOf(0) }
    LaunchedEffect(pages.size) {
        if (pages.size <= 1) return@LaunchedEffect
        while (true) {
            delay(3200L)
            pageIndex = (pageIndex + 1) % pages.size
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF162044),
                        Color(0xFF0A0F24),
                        Color(0xFF03050C)
                    )
                )
            )
            .testTag("vyora_tv_bumper_stage"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.34f
            val center = Offset(size.width / 2f, size.height * 0.34f)
            drawCircle(
                color = brandColorA.copy(alpha = 0.14f),
                radius = radius * (0.94f + 0.08f * sin(pulsePhase)),
                center = center,
                style = Stroke(width = 2.8.dp.toPx())
            )
            drawCircle(
                color = brandColorB.copy(alpha = 0.08f),
                radius = radius * 1.24f,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(brandColorA, brandColorB, brandColorC, brandColorA)),
                startAngle = orbitAngle,
                sweepAngle = 225f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 3.2.dp.toPx())
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 10.dp else 5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isFullscreen) 28.dp else 16.dp, vertical = 10.dp)
        ) {
            // Centered Animated VYORA Logo Identity
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "VYORA",
                    style = TextStyle(
                        brush = Brush.linearGradient(listOf(brandColorA, brandColorB, brandColorC)),
                        fontSize = if (isFullscreen) 40.sp else 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 4.sp
                    ),
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = brandColorA.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, brandColorA.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "TV",
                        color = brandColorA,
                        fontSize = if (isFullscreen) 15.sp else 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            if (channelName.isNotBlank()) {
                Text(
                    text = channelName,
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = if (isFullscreen) 14.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (pages.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, brandColorB.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(if (isFullscreen) 0.82f else 0.94f)
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = if (isFullscreen) 14.dp else 10.dp,
                            vertical = if (isFullscreen) 10.dp else 6.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 6.dp else 4.dp)
                    ) {
                        Text(
                            text = vString(R.string.vyora_tv_bumper_upcoming_header),
                            color = brandColorA,
                            fontSize = if (isFullscreen) 13.sp else 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val visiblePage = pages[pageIndex % pages.size]
                        AnimatedContent(
                            targetState = visiblePage,
                            transitionSpec = {
                                (fadeIn(tween(350)) + slideInVertically { it / 3 })
                                    .togetherWith(fadeOut(tween(250)) + slideOutVertically { -it / 3 })
                            },
                            label = "bumper_upcoming_page"
                        ) { pageItems ->
                            Column(verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 6.dp else 3.dp)) {
                                pageItems.forEach { item ->
                                    val poster = remember(item.posterUrl) {
                                        FreeCinemaCatalogService.resolveWorkingPosterUrl(item.posterUrl)
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (poster.startsWith("https://")) {
                                            AsyncImage(
                                                model = poster,
                                                contentDescription = item.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(if (isFullscreen) 28.dp else 18.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(if (isFullscreen) 8.dp else 6.dp)
                                                    .clip(CircleShape)
                                                    .background(brandColorC)
                                            )
                                        }
                                        val rowText = if (item.timeLabel.isNotBlank()) {
                                            "${item.title} — ${item.timeLabel}"
                                        } else {
                                            item.title
                                        }
                                        Text(
                                            text = rowText,
                                            color = Color.White,
                                            fontSize = if (isFullscreen) 14.sp else 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = if (isArabic) "انتظرونا في العرض القادم" else "Stay tuned for the upcoming show",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = if (isFullscreen) 17.sp else 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(if (isFullscreen) 200.dp else 130.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                            .height(4.dp)
                            .background(Brush.horizontalGradient(listOf(brandColorA, brandColorB, brandColorC)))
                    )
                }
                Text(
                    text = "${remainingSec.coerceAtLeast(1L)}s / ${durationSec}s",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = if (isFullscreen) 12.sp else 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Channel Air Card rendered whenever the channel is displaying its animated VYORA TV
 * inter-program bumper. Keeps the video frame uncluttered with all details neatly below.
 */
@Composable
fun ChannelBumperAirCard(
    channel: VyoraChannel,
    upcomingPrograms: List<UpcomingBumperProgram>,
    nextScheduledItem: ChannelMovie? = null,
    durationSec: Long,
    remainingSec: Long,
    progress: Float,
    isArabic: Boolean,
    overlayContent: @Composable BoxScope.() -> Unit = {},
    bottomOverlayContent: @Composable BoxScope.() -> Unit = {},
    fullscreenBottomBanner: @Composable () -> Unit = {}
) {
    val tokens = VyoraTheme.tokens
    var isFullscreen by remember { mutableStateOf(false) }

    KeepScreenOnEffect(enabled = true)

    val nextSummary = remember(nextScheduledItem?.id, upcomingPrograms.firstOrNull()?.id, isArabic) {
        when {
            nextScheduledItem != null -> {
                val timeStr = ChannelProgram.formatTimestampAsBroadcastTime(
                    nextScheduledItem.scheduledStartAtMs,
                    isArabic
                )
                "${nextScheduledItem.title} — $timeStr"
            }
            upcomingPrograms.isNotEmpty() -> {
                val first = upcomingPrograms.first()
                if (first.timeLabel.isNotBlank()) "${first.title} — ${first.timeLabel}" else first.title
            }
            else -> ""
        }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, tokens.primary.copy(alpha = 0.48f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("channel_bumper_air_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tv,
                        contentDescription = null,
                        tint = tokens.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = channel.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = vString(R.string.vyora_tv_bumper_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AmberGold.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = vString(R.string.vyora_tv_bumper_pill, durationSec.toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(CHANNEL_PLAYER_INLINE_ASPECT_RATIO)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                VyoraTvBumperStage(
                    channelName = channel.name,
                    upcomingPrograms = upcomingPrograms,
                    durationSec = durationSec,
                    remainingSec = remainingSec,
                    progress = progress,
                    isFullscreen = false,
                    isArabic = isArabic
                )
                overlayContent()
                bottomOverlayContent()
            }

            // Controls and broadcast next-show metadata live cleanly BELOW the video container
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = EmeraldLive,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (nextSummary.isNotBlank()) {
                            vString(R.string.vyora_tv_cinema_next_up, nextSummary)
                        } else {
                            vString(R.string.vyora_tv_bumper_subtitle)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.secondary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { isFullscreen = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("channel_bumper_fullscreen_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = vString(R.string.channels_ext_stream_fullscreen),
                        tint = tokens.primary
                    )
                }
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            KeepScreenOnEffect(enabled = true)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                VyoraTvBumperStage(
                    channelName = channel.name,
                    upcomingPrograms = upcomingPrograms,
                    durationSec = durationSec,
                    remainingSec = remainingSec,
                    progress = progress,
                    isFullscreen = true,
                    isArabic = isArabic
                )
                overlayContent()
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        bottomOverlayContent()
                    }
                    fullscreenBottomBanner()
                }
                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(48.dp)
                        .testTag("channel_bumper_close_fullscreen_btn")
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.65f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloseFullscreen,
                            contentDescription = vString(R.string.back),
                            tint = Color.White,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}
