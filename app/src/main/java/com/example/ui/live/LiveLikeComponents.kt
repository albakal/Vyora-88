package com.example.ui.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.formatCompactLiveLikes
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Immutable
data class FloatingLikeHeart(
    val id: Long,
    val originFractionX: Float,
    val originFractionY: Float,
    val driftFractionX: Float,
    val riseFractionY: Float,
    val swayAmplitudeDp: Float,
    val tint: Color,
    val emoji: String,
    val baseScale: Float,
    val durationMs: Int
)

private val DefaultHeartPalette = listOf(
    Color(0xFFFF2E63),
    Color(0xFFFF6B8B),
    Color(0xFFF43F5E),
    Color(0xFFFB7185),
    Color(0xFFF59E0B),
    Color(0xFFA855F7)
)

private val HeartGlyphPool = listOf("❤️", "💖", "💗", "💓", "✨")

@Stable
class LiveLikeBurstController {
    val hearts = mutableStateListOf<FloatingLikeHeart>()
    var comboCount by mutableIntStateOf(0)
        private set
    var tapPulseTick by mutableIntStateOf(0)
        private set

    private var nextId = 1L
    private var lastTapAtMs = 0L

    fun triggerTap(
        originFractionX: Float = 0.86f,
        originFractionY: Float = 0.84f,
        palette: List<Color> = DefaultHeartPalette,
        nowMs: Long = System.currentTimeMillis()
    ) {
        comboCount = if (nowMs - lastTapAtMs <= 1_400L) comboCount + 1 else 1
        lastTapAtMs = nowMs
        tapPulseTick++

        val activePalette = if (palette.isNotEmpty()) palette else DefaultHeartPalette
        val burstCount = if (comboCount >= 10 && comboCount % 5 == 0) 2 else 1
        repeat(burstCount) { idx ->
            if (hearts.size >= 26) {
                hearts.removeAt(0)
            }
            val jitterX = (Random.nextFloat() - 0.5f) * 0.08f
            val jitterY = (Random.nextFloat() - 0.5f) * 0.04f
            hearts.add(
                FloatingLikeHeart(
                    id = nextId++,
                    originFractionX = (originFractionX + jitterX).coerceIn(0.08f, 0.92f),
                    originFractionY = (originFractionY + jitterY).coerceIn(0.18f, 0.92f),
                    driftFractionX = (Random.nextFloat() - 0.5f) * 0.14f,
                    riseFractionY = 0.34f + Random.nextFloat() * 0.20f,
                    swayAmplitudeDp = 10f + Random.nextFloat() * 14f,
                    tint = activePalette.random(),
                    emoji = if (idx > 0 || comboCount % 7 == 0) HeartGlyphPool.random() else "❤️",
                    baseScale = 0.90f + Random.nextFloat() * 0.45f,
                    durationMs = 950 + Random.nextInt(380)
                )
            )
        }
    }

    fun triggerRemoteLikeEcho(palette: List<Color> = DefaultHeartPalette) {
        val now = System.currentTimeMillis()
        if (now - lastTapAtMs < 350L) return
        val activePalette = if (palette.isNotEmpty()) palette else DefaultHeartPalette
        if (hearts.size >= 26) {
            hearts.removeAt(0)
        }
        hearts.add(
            FloatingLikeHeart(
                id = nextId++,
                originFractionX = 0.84f + (Random.nextFloat() - 0.5f) * 0.08f,
                originFractionY = 0.82f + (Random.nextFloat() - 0.5f) * 0.04f,
                driftFractionX = (Random.nextFloat() - 0.5f) * 0.14f,
                riseFractionY = 0.34f + Random.nextFloat() * 0.18f,
                swayAmplitudeDp = 10f + Random.nextFloat() * 14f,
                tint = activePalette.random(),
                emoji = if (Random.nextInt(4) == 0) HeartGlyphPool.random() else "❤️",
                baseScale = 0.88f + Random.nextFloat() * 0.36f,
                durationMs = 1000 + Random.nextInt(320)
            )
        )
    }

    fun removeHeart(id: Long) {
        hearts.removeAll { it.id == id }
    }

    fun decayComboIfIdle(nowMs: Long = System.currentTimeMillis()) {
        if (comboCount > 0 && nowMs - lastTapAtMs > 1_500L) {
            comboCount = 0
        }
    }
}

@Composable
fun LiveFloatingHeartsOverlay(
    controller: LiveLikeBurstController,
    showComboAtBottomEnd: Boolean = true,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(controller.tapPulseTick) {
        if (controller.comboCount > 0) {
            delay(1_550L)
            controller.decayComboIfIdle()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        controller.hearts.forEach { heart ->
            androidx.compose.runtime.key(heart.id) {
                FloatingHeartParticle(
                    heart = heart,
                    containerWidthPx = widthPx,
                    containerHeightPx = heightPx,
                    onFinished = { controller.removeHeart(heart.id) }
                )
            }
        }

        if (showComboAtBottomEnd) {
            AnimatedVisibility(
                visible = controller.comboCount >= 2,
                enter = scaleIn(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                ) + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 104.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFFF2E63).copy(alpha = 0.90f),
                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("live_like_combo_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "×${controller.comboCount}",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingHeartParticle(
    heart: FloatingLikeHeart,
    containerWidthPx: Float,
    containerHeightPx: Float,
    onFinished: () -> Unit
) {
    val progress = remember(heart.id) { Animatable(0f) }
    val popScale = remember(heart.id) { Animatable(0.35f) }

    LaunchedEffect(heart.id) {
        launch {
            popScale.animateTo(
                targetValue = heart.baseScale,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = heart.durationMs, easing = LinearOutSlowInEasing)
        )
        onFinished()
    }

    val p = progress.value
    val fadeAlpha = when {
        p < 0.14f -> (p / 0.14f).coerceIn(0f, 1f)
        p > 0.68f -> (1f - FastOutLinearInEasing.transform(((p - 0.68f) / 0.32f).coerceIn(0f, 1f)))
        else -> 1f
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val swayPx = with(density) { heart.swayAmplitudeDp.dp.toPx() } * sin(p * 2.5f * PI.toFloat())
    val xPx = containerWidthPx * (heart.originFractionX + heart.driftFractionX * p) + swayPx
    val yPx = containerHeightPx * (heart.originFractionY - heart.riseFractionY * p)

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (xPx - 18f).roundToInt(),
                    y = (yPx - 18f).roundToInt()
                )
            }
            .scale(popScale.value)
            .alpha(fadeAlpha)
    ) {
        if (heart.emoji == "❤️") {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = heart.tint,
                modifier = Modifier.size(30.dp)
            )
        } else {
            Text(
                text = heart.emoji,
                fontSize = 24.sp
            )
        }
    }
}

@Composable
fun LiveLikesCounterPill(
    likesCount: Long,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var prevCount by remember { mutableLongStateOf(likesCount) }
    var pulseTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(likesCount) {
        if (likesCount > prevCount) {
            pulseTrigger++
        }
        prevCount = likesCount
    }

    var popUp by remember { mutableStateOf(false) }
    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger > 0) {
            popUp = true
            delay(90L)
            popUp = false
        }
    }
    val heartScale by animateFloatAsState(
        targetValue = if (popUp) 1.28f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "likes_heart_bounce"
    )

    val formattedCount = formatCompactLiveLikes(likesCount)
    val baseModifier = if (onClick != null) {
        modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else {
        modifier
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFF2E63).copy(alpha = 0.24f),
        border = BorderStroke(1.dp, Color(0xFFFF5C8A).copy(alpha = 0.55f)),
        modifier = baseModifier
            .testTag("live_likes_count_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = vString(R.string.live_likes_count_label, formattedCount),
                tint = Color(0xFFFF4D79),
                modifier = Modifier
                    .size(14.dp)
                    .scale(heartScale)
            )
            Text(
                text = formattedCount,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun LiveLikeTapActionButton(
    likesCount: Long,
    onTapLike: () -> Unit,
    modifier: Modifier = Modifier,
    testTagName: String = "live_like_tap_btn"
) {
    val tokens = VyoraTheme.tokens
    var bounce by remember { mutableStateOf(false) }
    var tapNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(tapNonce) {
        if (tapNonce > 0) {
            bounce = true
            delay(95L)
            bounce = false
        }
    }

    val buttonScale by animateFloatAsState(
        targetValue = if (bounce) 1.18f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "like_tap_btn_scale"
    )

    val formatted = formatCompactLiveLikes(likesCount)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        if (likesCount > 0L) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFF2E63),
                modifier = Modifier.padding(bottom = 2.dp)
            ) {
                Text(
                    text = formatted,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .scale(buttonScale)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFFF2E63), tokens.tertiary)
                    )
                )
                .clickable(
                    onClickLabel = vString(R.string.live_tap_like_cd),
                    onClick = {
                        tapNonce++
                        onTapLike()
                    }
                )
                .testTag(testTagName)
        ) {
            VyoraThemeIcon(
                kind = VyoraThemeIconKind.LIKE,
                contentDescription = vString(R.string.live_tap_like_cd),
                size = 24.dp,
                isSelected = true,
                tintOverride = Color.White
            )
        }
    }
}
