package com.example.ui.components

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AdCampaign
import com.example.earn.EarnLogic
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PulseMagenta
import com.example.ui.theme.vString

@OptIn(UnstableApi::class)
@Composable
fun StandaloneVideoPlayer(
    videoUrl: String,
    useController: Boolean = true,
    loop: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cleanUrl = videoUrl.trim()
    var reloadNonce by remember { mutableIntStateOf(0) }
    var isBuffering by remember(cleanUrl, reloadNonce) { mutableStateOf(cleanUrl.isNotBlank()) }
    var playbackError by remember(cleanUrl, reloadNonce) {
        mutableStateOf(if (cleanUrl.isBlank()) "Video URL unavailable" else null)
    }

    val player = remember(cleanUrl, reloadNonce) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("VYORA-Android/1.0")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(18_000)
        val mediaSourceFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(context.applicationContext, httpFactory)
        )
        ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                volume = 1.0f
                if (cleanUrl.isNotBlank()) {
                    setMediaItem(MediaItem.fromUri(Uri.parse(cleanUrl)))
                    prepare()
                    playWhenReady = true
                }
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING, Player.STATE_IDLE -> {
                        if (playbackError == null && cleanUrl.isNotBlank()) isBuffering = true
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                        playbackError = null
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                isBuffering = false
                playbackError = null
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playbackError = error.localizedMessage ?: "Playback failed"
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            runCatching { player.stop() }
            player.release()
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (cleanUrl.isNotBlank()) {
            AndroidView(
                factory = { ctx ->
                    val inflated = runCatching {
                        LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as? PlayerView
                    }.getOrNull()
                    (inflated ?: PlayerView(ctx)).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        this.player = player
                        this.useController = useController
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        controllerShowTimeoutMs = 2500
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    view.useController = useController
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isBuffering && playbackError == null && cleanUrl.isNotBlank()) {
            CircularProgressIndicator(color = NeonCyan)
        }

        if (playbackError != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = CrimsonError,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = vString(R.string.video_playback_error_retry),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                Button(
                    onClick = { reloadNonce += 1 },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(vString(R.string.video_playback_retry_btn), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AdBannerCard(
    ad: AdCampaign,
    onImpression: (String) -> Unit,
    onClick: (AdCampaign) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val template = ad.resolvedTemplate()

    LaunchedEffect(ad.id) {
        onImpression(ad.id)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                onClick(ad)
                if (ad.ctaUrl.startsWith("https://")) {
                    EarnLogic.openExternalUrl(context, ad.ctaUrl)
                }
            }
            .testTag("fixed_banner_ad_${ad.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
        ) {
            if (ad.mediaType == "image" && (ad.mediaUrl.startsWith("https://") || (ad.id == "preview" && ad.mediaUrl.isNotBlank()))) {
                AsyncImage(
                    model = ad.mediaUrl,
                    contentDescription = ad.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (template != null) {
                Image(
                    painter = painterResource(id = template.drawableResId),
                    contentDescription = ad.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(ElectricViolet, PulseMagenta)))
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xD90A0A14),
                                Color(0x990A0A14),
                                Color(0x440A0A14)
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = AmberGold
                        ) {
                            Text(
                                text = vString(R.string.sponsored_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (ad.username.isNotBlank()) {
                            Text(
                                text = "@${ad.username}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = ad.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = ad.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (ad.mediaType == "video") {
                    Icon(
                        imageVector = Icons.Filled.PlayCircle,
                        contentDescription = vString(R.string.ad_source_video),
                        tint = NeonCyan,
                        modifier = Modifier.size(34.dp)
                    )
                } else if (ad.ctaUrl.startsWith("https://")) {
                    Surface(
                        shape = CircleShape,
                        color = NeonCyan,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = vString(R.string.ad_learn_more_btn),
                                tint = Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.Campaign,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun InterstitialAdDialog(
    ad: AdCampaign,
    onImpression: (String) -> Unit,
    onAdClick: (AdCampaign) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val template = ad.resolvedTemplate()

    LaunchedEffect(ad.id) {
        onImpression(ad.id)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF07070D))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (ad.mediaType == "video" && (ad.mediaUrl.startsWith("https://") || (ad.id == "preview" && ad.mediaUrl.isNotBlank()))) {
                StandaloneVideoPlayer(
                    videoUrl = ad.mediaUrl,
                    useController = false,
                    loop = true,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (ad.mediaType == "image" && (ad.mediaUrl.startsWith("https://") || (ad.id == "preview" && ad.mediaUrl.isNotBlank()))) {
                AsyncImage(
                    model = ad.mediaUrl,
                    contentDescription = ad.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (template != null) {
                Image(
                    painter = painterResource(id = template.drawableResId),
                    contentDescription = ad.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(ElectricViolet, Color(0xFF10101D), PulseMagenta)))
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0x88000000),
                                Color.Transparent,
                                Color(0xE606060D)
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AmberGold
                ) {
                    Text(
                        text = vString(R.string.sponsored_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA000000))
                        .testTag("interstitial_ad_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = vString(R.string.ad_close_btn),
                        tint = Color.White
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (ad.username.isNotBlank()) {
                    Text(
                        text = "@${ad.username}",
                        style = MaterialTheme.typography.labelLarge,
                        color = NeonCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = ad.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = ad.details,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.92f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (ad.ctaUrl.startsWith("https://")) {
                        Button(
                            onClick = {
                                onAdClick(ad)
                                EarnLogic.openExternalUrl(context, ad.ctaUrl)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("interstitial_ad_cta_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.ad_learn_more_btn), fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.2f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("interstitial_ad_dismiss_btn")
                    ) {
                        Text(vString(R.string.ad_close_btn), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
