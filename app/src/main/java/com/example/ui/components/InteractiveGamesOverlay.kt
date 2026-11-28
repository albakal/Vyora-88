package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.media.NormalizedFaceLandmarks
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class InteractiveGameType(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val badgeEmoji: String
) {
    NONE("none", "إيقاف", "Off", "⏹️"),
    STAR_CATCHER("star_catcher", "صائد النجوم", "Star Catcher", "🌟"),
    CHALLENGE_WHEEL("challenge_wheel", "عجلة التحدي", "Challenge Wheel", "🎯"),
    NEON_POP("neon_pop", "تحدي السرعة", "Neon Blitz", "⚡");

    fun localizedLabel(isArabic: Boolean): String = if (isArabic) labelAr else labelEn
}

object InteractiveGameLogic {
    val challengesAr = listOf(
        "غنِّ جملة من أغنيتك المفضلة 🎤",
        "تحدي عدم الرمش 10 ثوانٍ 👀",
        "قدّم رقصة سريعة الآن 💃",
        "اضحك بصوت عالٍ لمدة 5 ثوانٍ 😂",
        "ارسم قلباً بيديك للكاميرا 🫶",
        "أرسل تحية خاصة للمتابعين 👋",
        "تحدّث بالحركة البطيئة 10 ثوانٍ 🐢",
        "قل كلمة شكر لأول شخص علّق 🌟"
    )

    val challengesEn = listOf(
        "Sing a line from your favorite song 🎤",
        "Don't blink for 10 seconds 👀",
        "Do a quick 5-second dance 💃",
        "Give your biggest smile for 5s 😄",
        "Make a heart with your hands 🫶",
        "Shout out a loyal follower 👋",
        "Talk in slow motion for 10s 🐢",
        "Thank the first commenter 🌟"
    )

    fun resolveStarCatcherDelta(isBomb: Boolean, isGem: Boolean, currentCombo: Int): Pair<Int, Int> {
        if (isBomb) return -15 to 0
        val base = if (isGem) 25 else 10
        val bonus = (currentCombo.coerceAtMost(8)) * 2
        return (base + bonus) to (currentCombo + 1)
    }

    fun resolveNeonPopDelta(isBonusOrb: Boolean, currentCombo: Int): Pair<Int, Int> {
        val base = if (isBonusOrb) 25 else 10
        val bonus = (currentCombo.coerceAtMost(6)) * 3
        return (base + bonus) to (currentCombo + 1)
    }

    fun selectChallengeIndex(totalRotationDeg: Float, count: Int): Int {
        if (count <= 0) return 0
        val normalized = ((totalRotationDeg % 360f) + 360f) % 360f
        val sliceDeg = 360f / count.toFloat()
        // Pointer sits at top (270 deg in standard Android Canvas coordinates)
        val pointerAngle = ((270f - normalized) % 360f + 360f) % 360f
        return (pointerAngle / sliceDeg).toInt().coerceIn(0, count - 1)
    }
}

@Composable
fun InteractiveGameSelectorBar(
    selectedGame: InteractiveGameType,
    onSelectGame: (InteractiveGameType) -> Unit,
    modifier: Modifier = Modifier
) {
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tokens = VyoraTheme.tokens
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Black.copy(alpha = 0.72f),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, tokens.secondary.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = vString(R.string.games_bar_title),
                    color = tokens.secondary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                if (selectedGame != InteractiveGameType.NONE) {
                    Text(
                        text = selectedGame.localizedLabel(isArabic),
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(InteractiveGameType.entries, key = { it.id }) { game ->
                    val isSelected = selectedGame == game
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) tokens.primary.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) tokens.secondary else Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectGame(game) }
                            .testTag("game_item_${game.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = game.badgeEmoji, fontSize = 18.sp)
                            Text(
                                text = game.localizedLabel(isArabic),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveGameOverlayCanvas(
    activeGame: InteractiveGameType,
    faces: List<NormalizedFaceLandmarks>,
    onDismissGame: () -> Unit,
    onChallengePicked: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (activeGame == InteractiveGameType.NONE) return
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl

    Box(modifier = modifier) {
        when (activeGame) {
            InteractiveGameType.STAR_CATCHER -> StarCatcherGameLayer(
                faces = faces,
                isArabic = isArabic,
                onDismissGame = onDismissGame
            )
            InteractiveGameType.CHALLENGE_WHEEL -> ChallengeWheelGameLayer(
                isArabic = isArabic,
                onDismissGame = onDismissGame,
                onChallengePicked = onChallengePicked
            )
            InteractiveGameType.NEON_POP -> NeonPopGameLayer(
                isArabic = isArabic,
                onDismissGame = onDismissGame
            )
            InteractiveGameType.NONE -> Unit
        }
    }
}

private data class FallingStarItem(
    val id: Int,
    val xFrac: Float,
    var yFrac: Float,
    val speedPerSec: Float,
    val isBomb: Boolean,
    val isGem: Boolean
)

@Composable
private fun StarCatcherGameLayer(
    faces: List<NormalizedFaceLandmarks>,
    isArabic: Boolean,
    onDismissGame: () -> Unit
) {
    var score by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(0) }
    var timeLeftSec by remember { mutableIntStateOf(30) }
    var roundId by remember { mutableIntStateOf(0) }
    var catcherX by remember { mutableFloatStateOf(0.5f) }
    val items = remember { mutableStateListOf<FallingStarItem>() }
    val latestFaces by rememberUpdatedState(faces)
    var nextItemId by remember { mutableIntStateOf(1) }

    LaunchedEffect(roundId) {
        score = 0
        combo = 0
        timeLeftSec = 30
        items.clear()
        while (timeLeftSec > 0) {
            delay(1000L)
            timeLeftSec -= 1
        }
    }

    LaunchedEffect(roundId, timeLeftSec > 0) {
        if (timeLeftSec <= 0) return@LaunchedEffect
        var lastNanos = 0L
        var spawnAccum = 0f
        while (timeLeftSec > 0) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.06f)
                lastNanos = frameNanos

                val trackedNose = latestFaces.firstOrNull()?.noseX
                if (trackedNose != null) {
                    catcherX += (trackedNose.coerceIn(0.1f, 0.9f) - catcherX) * (dt * 10f).coerceAtMost(1f)
                }

                spawnAccum += dt
                if (spawnAccum >= 0.62f && items.size < 10) {
                    spawnAccum = 0f
                    val roll = Random.nextFloat()
                    val bomb = roll < 0.20f
                    val gem = !bomb && roll < 0.42f
                    items.add(
                        FallingStarItem(
                            id = nextItemId++,
                            xFrac = Random.nextFloat().coerceIn(0.12f, 0.88f),
                            yFrac = 0.04f,
                            speedPerSec = 0.34f + Random.nextFloat() * 0.22f,
                            isBomb = bomb,
                            isGem = gem
                        )
                    )
                }

                val iter = items.listIterator()
                while (iter.hasNext()) {
                    val item = iter.next()
                    val ny = item.yFrac + item.speedPerSec * dt
                    val hitCatcher = ny in 0.78f..0.90f && kotlin.math.abs(item.xFrac - catcherX) < 0.12f
                    if (hitCatcher) {
                        val (delta, nextCombo) = InteractiveGameLogic.resolveStarCatcherDelta(
                            isBomb = item.isBomb,
                            isGem = item.isGem,
                            currentCombo = combo
                        )
                        score = (score + delta).coerceAtLeast(0)
                        combo = nextCombo
                        iter.remove()
                    } else if (ny > 0.98f) {
                        iter.remove()
                    } else {
                        iter.set(item.copy(yFrac = ny))
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        catcherX = (change.position.x / size.width.toFloat()).coerceIn(0.08f, 0.92f)
                    }
                }
            }
    ) {
        // HUD Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier.border(1.dp, VyoraTheme.tokens.secondary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🌟 $score", color = AmberGold, fontWeight = FontWeight.Bold)
                    if (combo >= 2) {
                        Text("x$combo", color = VyoraTheme.tokens.tertiary, fontWeight = FontWeight.Bold)
                    }
                    Text("⏱ ${timeLeftSec}s", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VyoraTheme.tokens.primary.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = if (faces.isNotEmpty()) {
                            vString(R.string.game_head_tracking_on)
                        } else {
                            vString(R.string.game_drag_to_play)
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(
                    onClick = onDismissGame,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .testTag("game_close_overlay_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Game", tint = Color.White)
                }
            }
        }

        // Falling game objects + glowing catcher
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val w = maxWidth
            val h = maxHeight

            items.forEach { item ->
                Text(
                    text = when {
                        item.isBomb -> "💣"
                        item.isGem -> "💎"
                        else -> "🌟"
                    },
                    fontSize = 28.sp,
                    modifier = Modifier
                        .padding(
                            start = (w * item.xFrac - 18.dp).coerceAtLeast(0.dp),
                            top = (h * item.yFrac - 18.dp).coerceAtLeast(0.dp)
                        )
                )
            }

            // Catcher basket
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = VyoraTheme.tokens.primary.copy(alpha = 0.86f),
                modifier = Modifier
                    .padding(
                        start = (w * catcherX - 44.dp).coerceIn(4.dp, (w - 92.dp).coerceAtLeast(4.dp)),
                        top = (h * 0.82f)
                    )
                    .size(width = 88.dp, height = 38.dp)
                    .border(2.dp, VyoraTheme.tokens.secondary, RoundedCornerShape(18.dp))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(text = "🧺 ✨", fontSize = 18.sp)
                }
            }
        }

        if (timeLeftSec <= 0) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = VyoraTheme.tokens.overlayBarBg,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .border(1.5.dp, VyoraTheme.tokens.secondary, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isArabic) "انتهى التحدي! 🎉" else "Round Complete! 🎉",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = vString(R.string.game_final_score, score),
                        color = AmberGold,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = { roundId += 1 },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VyoraTheme.tokens.tertiary,
                            contentColor = VyoraTheme.tokens.onTertiary
                        ),
                        modifier = Modifier.testTag("game_star_restart_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(vString(R.string.game_play_again))
                    }
                }
            }
        }
    }
}

@Composable
private fun ChallengeWheelGameLayer(
    isArabic: Boolean,
    onDismissGame: () -> Unit,
    onChallengePicked: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val challenges = remember(isArabic) {
        if (isArabic) InteractiveGameLogic.challengesAr else InteractiveGameLogic.challengesEn
    }
    val rotationAnim = remember { Animatable(0f) }
    var isSpinning by remember { mutableStateOf(false) }
    var pickedChallenge by remember { mutableStateOf<String?>(null) }

    val tokens = VyoraTheme.tokens
    val sliceColors = remember(tokens) {
        listOf(
            tokens.primary,
            tokens.tertiary,
            Color(0xFF0EA5E9),
            Color(0xFFF59E0B),
            EmeraldLive,
            Color(0xFFEC4899),
            Color(0xFF6366F1),
            tokens.secondary
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        IconButton(
            onClick = onDismissGame,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.7f))
                .testTag("game_close_overlay_btn")
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Close Game", tint = Color.White)
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(210.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val count = challenges.size
                    val sweep = 360f / count.toFloat()
                    val radius = size.minDimension * 0.46f
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    val arcSize = Size(radius * 2f, radius * 2f)
                    val rot = rotationAnim.value

                    for (i in 0 until count) {
                        drawArc(
                            color = sliceColors[i % sliceColors.size].copy(alpha = 0.88f),
                            startAngle = rot + i * sweep,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = topLeft,
                            size = arcSize
                        )
                        drawArc(
                            color = Color.White.copy(alpha = 0.55f),
                            startAngle = rot + i * sweep,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 3f)
                        )
                    }
                    drawCircle(color = Color.White, radius = radius, style = Stroke(width = 6f))
                    // Pointer at top
                    drawCircle(
                        color = AmberGold,
                        radius = 12f,
                        center = Offset(center.x, center.y - radius - 4f)
                    )
                }

                Button(
                    onClick = {
                        if (isSpinning) return@Button
                        isSpinning = true
                        pickedChallenge = null
                        scope.launch {
                            val spinDelta = 1080f + Random.nextFloat() * 720f
                            val target = rotationAnim.value + spinDelta
                            rotationAnim.animateTo(
                                targetValue = target,
                                animationSpec = tween(durationMillis = 2600, easing = FastOutSlowInEasing)
                            )
                            val idx = InteractiveGameLogic.selectChallengeIndex(target, challenges.size)
                            val chosen = challenges[idx]
                            pickedChallenge = chosen
                            onChallengePicked(chosen)
                            isSpinning = false
                        }
                    },
                    enabled = !isSpinning,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.surface),
                    modifier = Modifier
                        .size(72.dp)
                        .border(2.dp, tokens.secondary, CircleShape)
                        .testTag("game_spin_wheel_btn")
                ) {
                    Text(
                        text = if (isSpinning) "..." else "SPIN",
                        color = tokens.secondary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (pickedChallenge != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = tokens.overlayBarBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, AmberGold, RoundedCornerShape(18.dp))
                ) {
                    Text(
                        text = "🎯 ${pickedChallenge.orEmpty()}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = vString(R.string.game_wheel_hint),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

private data class NeonTargetOrb(
    val id: Int,
    val xFrac: Float,
    val yFrac: Float,
    val isBonus: Boolean
)

@Composable
private fun NeonPopGameLayer(
    isArabic: Boolean,
    onDismissGame: () -> Unit
) {
    var score by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(0) }
    var timeLeftSec by remember { mutableIntStateOf(20) }
    var roundId by remember { mutableIntStateOf(0) }
    var nextId by remember { mutableIntStateOf(1) }
    val orbs = remember { mutableStateListOf<NeonTargetOrb>() }

    LaunchedEffect(roundId) {
        score = 0
        combo = 0
        timeLeftSec = 20
        orbs.clear()
        repeat(3) {
            orbs.add(
                NeonTargetOrb(
                    id = nextId++,
                    xFrac = Random.nextFloat().coerceIn(0.16f, 0.84f),
                    yFrac = Random.nextFloat().coerceIn(0.24f, 0.72f),
                    isBonus = Random.nextFloat() < 0.25f
                )
            )
        }
        while (timeLeftSec > 0) {
            delay(1000L)
            timeLeftSec -= 1
            if (timeLeftSec > 0 && orbs.size < 4) {
                orbs.add(
                    NeonTargetOrb(
                        id = nextId++,
                        xFrac = Random.nextFloat().coerceIn(0.16f, 0.84f),
                        yFrac = Random.nextFloat().coerceIn(0.24f, 0.72f),
                        isBonus = Random.nextFloat() < 0.28f
                    )
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier.border(1.dp, VyoraTheme.tokens.tertiary.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⚡ $score", color = VyoraTheme.tokens.secondary, fontWeight = FontWeight.Bold)
                    if (combo >= 2) {
                        Text("x$combo", color = AmberGold, fontWeight = FontWeight.Bold)
                    }
                    Text("⏱ ${timeLeftSec}s", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            IconButton(
                onClick = onDismissGame,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .testTag("game_close_overlay_btn")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close Game", tint = Color.White)
            }
        }

        if (timeLeftSec > 0) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val w = maxWidth
                val h = maxHeight
                orbs.forEach { orb ->
                    val orbColor = if (orb.isBonus) AmberGold else VyoraTheme.tokens.secondary
                    Box(
                        modifier = Modifier
                            .padding(
                                start = (w * orb.xFrac - 30.dp).coerceAtLeast(8.dp),
                                top = (h * orb.yFrac - 30.dp).coerceAtLeast(54.dp)
                            )
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(orbColor.copy(alpha = 0.95f), VyoraTheme.tokens.primary.copy(alpha = 0.72f))
                                )
                            )
                            .border(2.dp, Color.White, CircleShape)
                            .clickable {
                                orbs.removeAll { it.id == orb.id }
                                val (delta, nextCombo) = InteractiveGameLogic.resolveNeonPopDelta(
                                    isBonusOrb = orb.isBonus,
                                    currentCombo = combo
                                )
                                score += delta
                                combo = nextCombo
                                orbs.add(
                                    NeonTargetOrb(
                                        id = nextId++,
                                        xFrac = Random.nextFloat().coerceIn(0.16f, 0.84f),
                                        yFrac = Random.nextFloat().coerceIn(0.24f, 0.72f),
                                        isBonus = Random.nextFloat() < 0.25f
                                    )
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (orb.isBonus) "+25" else "⚡",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = VyoraTheme.tokens.overlayBarBg,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .border(1.5.dp, VyoraTheme.tokens.tertiary, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isArabic) "تحدي السرعة ⚡" else "Neon Blitz ⚡",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = vString(R.string.game_final_score, score),
                        color = VyoraTheme.tokens.secondary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = { roundId += 1 },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VyoraTheme.tokens.primary,
                            contentColor = VyoraTheme.tokens.onPrimary
                        ),
                        modifier = Modifier.testTag("game_neon_restart_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(vString(R.string.game_play_again))
                    }
                }
            }
        }
    }
}
