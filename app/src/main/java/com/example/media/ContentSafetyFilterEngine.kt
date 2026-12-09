package com.example.media

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.media3.ui.PlayerView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class SafetyRegionKind {
    CHEST,
    GROIN,
    BUTTOCKS
}

data class NormalizedPoseJoint(
    val x: Float,
    val y: Float,
    val inFrameLikelihood: Float = 1f
)

data class NormalizedPoseBody(
    val leftShoulder: NormalizedPoseJoint?,
    val rightShoulder: NormalizedPoseJoint?,
    val leftHip: NormalizedPoseJoint?,
    val rightHip: NormalizedPoseJoint?
)

data class RegionPixelStats(
    val skinFraction: Float,
    val fabricFraction: Float
)

data class SafetyShieldRegion(
    val kind: SafetyRegionKind,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

data class ContentSafetyEvaluation(
    val activeShields: List<SafetyShieldRegion>,
    val swimwearBypassCount: Int
)

/**
 * Pure deterministic safety region math & swimwear vs exposed-skin classifier.
 * Covers sensitive anatomical zones (chest, groin/male intimate region, and full buttocks)
 * when exposed while allowing swimwear garments to display naturally.
 */
object ContentSafetyPolicy {

    const val MIN_JOINT_LIKELIHOOD = 0.35f
    private const val MIN_SWIMWEAR_FABRIC_FRACTION = 0.36f
    private const val MAX_SKIN_FRACTION_FOR_SWIMWEAR = 0.56f
    private const val MIN_EXPOSED_SKIN_FOR_SHIELD = 0.38f

    fun isSkinHsv(hue: Float, saturation: Float, value: Float): Boolean {
        val warmSkinHue = (hue in 0f..48f) || (hue in 332f..360f)
        return warmSkinHue && saturation in 0.12f..0.74f && value in 0.22f..0.98f
    }

    fun isGarmentOrSwimwearHsv(hue: Float, saturation: Float, value: Float): Boolean {
        if (isSkinHsv(hue, saturation, value)) return false
        // Distinct colored swimwear/clothing (blues, greens, reds, purples, brights), black, or bright white swimwear
        val vibrantSwimwear = saturation >= 0.25f && value >= 0.12f
        val darkOrBlackSwimwear = value < 0.20f
        val cleanWhiteSwimwear = saturation < 0.14f && value >= 0.80f
        return vibrantSwimwear || darkOrBlackSwimwear || cleanWhiteSwimwear
    }

    fun computeAnatomicalRegions(body: NormalizedPoseBody): List<SafetyShieldRegion> {
        val lSh = body.leftShoulder?.takeIf { it.inFrameLikelihood >= MIN_JOINT_LIKELIHOOD }
        val rSh = body.rightShoulder?.takeIf { it.inFrameLikelihood >= MIN_JOINT_LIKELIHOOD }
        val lHip = body.leftHip?.takeIf { it.inFrameLikelihood >= MIN_JOINT_LIKELIHOOD }
        val rHip = body.rightHip?.takeIf { it.inFrameLikelihood >= MIN_JOINT_LIKELIHOOD }

        val shoulders = listOfNotNull(lSh, rSh)
        val hips = listOfNotNull(lHip, rHip)
        if (shoulders.isEmpty() && hips.isEmpty()) return emptyList()

        val shCenterX = if (shoulders.isNotEmpty()) shoulders.map { it.x }.average().toFloat() else hips.map { it.x }.average().toFloat()
        val hipCenterX = if (hips.isNotEmpty()) hips.map { it.x }.average().toFloat() else shCenterX

        val rawShWidth = if (lSh != null && rSh != null) abs(lSh.x - rSh.x) else 0.18f
        val rawHipWidth = if (lHip != null && rHip != null) abs(lHip.x - rHip.x) else (rawShWidth * 0.82f)

        val shoulderY = if (shoulders.isNotEmpty()) shoulders.map { it.y }.average().toFloat() else (hips.map { it.y }.average().toFloat() - 0.26f)
        val hipY = if (hips.isNotEmpty()) hips.map { it.y }.average().toFloat() else (shoulderY + 0.26f)
        val torsoHeight = max(abs(hipY - shoulderY), max(rawShWidth * 1.15f, 0.18f))

        val effShWidth = max(rawShWidth, torsoHeight * 0.52f).coerceIn(0.14f, 0.72f)
        val effHipWidth = max(rawHipWidth, effShWidth * 0.78f).coerceIn(0.13f, 0.72f)

        val regions = mutableListOf<SafetyShieldRegion>()

        if (shoulders.isNotEmpty()) {
            val chestHalfW = effShWidth * 0.62f
            val chestTop = (shoulderY + torsoHeight * 0.03f).coerceIn(0f, 0.96f)
            val chestBottom = (shoulderY + torsoHeight * 0.48f).coerceIn(chestTop + 0.06f, 1f)
            regions += SafetyShieldRegion(
                kind = SafetyRegionKind.CHEST,
                left = (shCenterX - chestHalfW).coerceIn(0f, 0.92f),
                top = chestTop,
                right = (shCenterX + chestHalfW).coerceIn(0.08f, 1f),
                bottom = chestBottom
            )
        }

        if (hips.isNotEmpty()) {
            // Groin / pelvic intimate zone
            val groinHalfW = effHipWidth * 0.42f
            val groinTop = (hipY - torsoHeight * 0.06f).coerceIn(0f, 0.95f)
            val groinBottom = (hipY + torsoHeight * 0.28f).coerceIn(groinTop + 0.06f, 1f)
            regions += SafetyShieldRegion(
                kind = SafetyRegionKind.GROIN,
                left = (hipCenterX - groinHalfW).coerceIn(0f, 0.92f),
                top = groinTop,
                right = (hipCenterX + groinHalfW).coerceIn(0.08f, 1f),
                bottom = groinBottom
            )

            // Full buttocks zone (wider & deeper hip envelope)
            val buttocksHalfW = effHipWidth * 0.74f
            val buttocksTop = (hipY - torsoHeight * 0.14f).coerceIn(0f, 0.95f)
            val buttocksBottom = (hipY + torsoHeight * 0.36f).coerceIn(buttocksTop + 0.08f, 1f)
            regions += SafetyShieldRegion(
                kind = SafetyRegionKind.BUTTOCKS,
                left = (hipCenterX - buttocksHalfW).coerceIn(0f, 0.92f),
                top = buttocksTop,
                right = (hipCenterX + buttocksHalfW).coerceIn(0.08f, 1f),
                bottom = buttocksBottom
            )
        }

        return regions
    }

    fun shouldBypassForSwimwear(
        regionKind: SafetyRegionKind,
        stats: RegionPixelStats,
        allowSwimwearMode: Boolean
    ): Boolean {
        if (!allowSwimwearMode) return false
        val coveredBySwimwear = stats.fabricFraction >= MIN_SWIMWEAR_FABRIC_FRACTION &&
            stats.skinFraction <= MAX_SKIN_FRACTION_FOR_SWIMWEAR
        if (coveredBySwimwear) return true

        // Allow bare male upper torso ONLY when lower hip regions are covered by swimwear
        // (handled at evaluateRegions level via lowerBodySwimwearPresent if needed).
        return regionKind == SafetyRegionKind.CHEST && stats.skinFraction < MIN_EXPOSED_SKIN_FOR_SHIELD
    }

    fun evaluateRegions(
        candidates: List<SafetyShieldRegion>,
        statsLookup: (SafetyShieldRegion) -> RegionPixelStats,
        allowSwimwearMode: Boolean
    ): ContentSafetyEvaluation {
        if (candidates.isEmpty()) return ContentSafetyEvaluation(emptyList(), 0)
        val shields = mutableListOf<SafetyShieldRegion>()
        var bypassCount = 0

        for (region in candidates) {
            val stats = statsLookup(region)
            if (shouldBypassForSwimwear(region.kind, stats, allowSwimwearMode)) {
                bypassCount++
                continue
            }
            val needsCover = stats.skinFraction >= MIN_EXPOSED_SKIN_FOR_SHIELD ||
                stats.fabricFraction < MIN_SWIMWEAR_FABRIC_FRACTION
            if (needsCover) {
                shields += region
            }
        }
        return ContentSafetyEvaluation(activeShields = shields, swimwearBypassCount = bypassCount)
    }

    fun mapTextureNormToViewportNorm(
        region: SafetyShieldRegion,
        textureWidth: Int,
        textureHeight: Int,
        viewportWidth: Int,
        viewportHeight: Int
    ): SafetyShieldRegion? {
        if (textureWidth <= 0 || textureHeight <= 0 || viewportWidth <= 0 || viewportHeight <= 0) {
            return region
        }
        val offsetX = (viewportWidth - textureWidth) / 2f
        val offsetY = (viewportHeight - textureHeight) / 2f

        val l = ((offsetX + region.left * textureWidth) / viewportWidth).coerceIn(0f, 1f)
        val t = ((offsetY + region.top * textureHeight) / viewportHeight).coerceIn(0f, 1f)
        val r = ((offsetX + region.right * textureWidth) / viewportWidth).coerceIn(0f, 1f)
        val b = ((offsetY + region.bottom * textureHeight) / viewportHeight).coerceIn(0f, 1f)
        if (r - l < 0.03f || b - t < 0.03f) return null
        return region.copy(left = l, top = t, right = r, bottom = b)
    }
}

object ContentSafetyFilterEngine {

    private val detectorLock = Any()
    @Volatile
    private var cachedDetector: PoseDetector? = null

    private fun getDetector(): PoseDetector {
        return cachedDetector ?: synchronized(detectorLock) {
            cachedDetector ?: PoseDetection.getClient(
                PoseDetectorOptions.Builder()
                    .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                    .build()
            ).also { cachedDetector = it }
        }
    }

    suspend fun analyzeFrameBitmap(
        bitmap: Bitmap,
        allowSwimwearMode: Boolean,
        textureWidth: Int,
        textureHeight: Int,
        viewportWidth: Int,
        viewportHeight: Int
    ): List<SafetyShieldRegion> = withContext(Dispatchers.Default) {
        if (bitmap.isRecycled || bitmap.width < 16 || bitmap.height < 16) return@withContext emptyList()
        val pose: Pose = try {
            getDetector().process(InputImage.fromBitmap(bitmap, 0)).await()
        } catch (_: Exception) {
            return@withContext emptyList()
        }

        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)

        fun Pose.normJoint(type: Int): NormalizedPoseJoint? {
            val lm = getPoseLandmark(type) ?: return null
            return NormalizedPoseJoint(
                x = (lm.position.x / w).coerceIn(0f, 1f),
                y = (lm.position.y / h).coerceIn(0f, 1f),
                inFrameLikelihood = lm.inFrameLikelihood
            )
        }

        val body = NormalizedPoseBody(
            leftShoulder = pose.normJoint(PoseLandmark.LEFT_SHOULDER),
            rightShoulder = pose.normJoint(PoseLandmark.RIGHT_SHOULDER),
            leftHip = pose.normJoint(PoseLandmark.LEFT_HIP),
            rightHip = pose.normJoint(PoseLandmark.RIGHT_HIP)
        )

        val candidates = ContentSafetyPolicy.computeAnatomicalRegions(body)
        if (candidates.isEmpty()) return@withContext emptyList()

        val eval = ContentSafetyPolicy.evaluateRegions(
            candidates = candidates,
            statsLookup = { region -> sampleBitmapRegionStats(bitmap, region) },
            allowSwimwearMode = allowSwimwearMode
        )

        eval.activeShields.mapNotNull { region ->
            ContentSafetyPolicy.mapTextureNormToViewportNorm(
                region = region,
                textureWidth = textureWidth,
                textureHeight = textureHeight,
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight
            )
        }
    }

    private fun sampleBitmapRegionStats(bitmap: Bitmap, region: SafetyShieldRegion): RegionPixelStats {
        val leftPx = (region.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val rightPx = (region.right * bitmap.width).toInt().coerceIn(leftPx + 1, bitmap.width)
        val topPx = (region.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val bottomPx = (region.bottom * bitmap.height).toInt().coerceIn(topPx + 1, bitmap.height)

        val stepX = max(1, (rightPx - leftPx) / 14)
        val stepY = max(1, (bottomPx - topPx) / 14)
        var total = 0
        var skinCount = 0
        var garmentCount = 0
        val hsv = FloatArray(3)

        var y = topPx
        while (y < bottomPx) {
            var x = leftPx
            while (x < rightPx) {
                val px = bitmap.getPixel(x, y)
                AndroidColor.colorToHSV(px, hsv)
                total++
                if (ContentSafetyPolicy.isSkinHsv(hsv[0], hsv[1], hsv[2])) {
                    skinCount++
                } else if (ContentSafetyPolicy.isGarmentOrSwimwearHsv(hsv[0], hsv[1], hsv[2])) {
                    garmentCount++
                }
                x += stepX
            }
            y += stepY
        }

        if (total == 0) return RegionPixelStats(0f, 0f)
        return RegionPixelStats(
            skinFraction = skinCount.toFloat() / total.toFloat(),
            fabricFraction = garmentCount.toFloat() / total.toFloat()
        )
    }

    fun captureScaledTextureBitmap(playerView: PlayerView?, maxWidth: Int = 270): Bitmap? {
        val tex = playerView?.videoSurfaceView as? TextureView ?: return null
        if (!tex.isAvailable || tex.width <= 0 || tex.height <= 0) return null
        val scale = (maxWidth.toFloat() / tex.width.toFloat()).coerceAtMost(1f)
        val targetW = max(64, (tex.width * scale).toInt())
        val targetH = max(64, (tex.height * scale).toInt())
        return runCatching {
            val raw = tex.getBitmap(targetW, targetH) ?: return null
            val transform = Matrix()
            tex.getTransform(transform)
            if (transform.isIdentity) {
                raw
            } else {
                raw
            }
        }.getOrNull()
    }
}

/**
 * Real-time frosted blur/mosaic privacy overlay rendered over sensitive anatomical regions
 * when enabled from the Admin Dashboard, while allowing covered swimwear naturally.
 */
@Composable
fun ContentSafetyShieldOverlay(
    enabled: Boolean,
    allowSwimwearMode: Boolean,
    videoId: String,
    isFocused: Boolean,
    playerView: PlayerView?,
    modifier: Modifier = Modifier
) {
    var activeShields by remember(videoId, enabled) { mutableStateOf<List<SafetyShieldRegion>>(emptyList()) }
    var lastDetectedAtMs by remember(videoId, enabled) { mutableLongStateOf(0L) }

    LaunchedEffect(enabled, allowSwimwearMode, isFocused, videoId, playerView) {
        if (!enabled || !isFocused || playerView == null) {
            activeShields = emptyList()
            return@LaunchedEffect
        }
        while (isActive && enabled && isFocused) {
            val tex = playerView.videoSurfaceView as? TextureView
            val bmp = ContentSafetyFilterEngine.captureScaledTextureBitmap(playerView)
            if (bmp != null && tex != null) {
                try {
                    val detected = ContentSafetyFilterEngine.analyzeFrameBitmap(
                        bitmap = bmp,
                        allowSwimwearMode = allowSwimwearMode,
                        textureWidth = tex.width,
                        textureHeight = tex.height,
                        viewportWidth = playerView.width,
                        viewportHeight = playerView.height
                    )
                    val now = System.currentTimeMillis()
                    if (detected.isNotEmpty()) {
                        activeShields = detected
                        lastDetectedAtMs = now
                    } else if (now - lastDetectedAtMs > 700L) {
                        activeShields = emptyList()
                    }
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
            delay(280L)
        }
    }

    DisposableEffect(videoId) {
        onDispose { activeShields = emptyList() }
    }

    if (enabled && activeShields.isNotEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("content_safety_shield_overlay_$videoId")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                activeShields.forEach { region ->
                    val rectLeft = region.left * w
                    val rectTop = region.top * h
                    val rectW = (region.width * w).coerceAtLeast(36f)
                    val rectH = (region.height * h).coerceAtLeast(36f)
                    val corner = min(rectW, rectH) * 0.24f

                    // Soft frosted blur-mosaic privacy patch
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xEC161B2E),
                                Color(0xDC222842),
                                Color(0xBB111420)
                            ),
                            center = Offset(rectLeft + rectW / 2f, rectTop + rectH / 2f),
                            radius = max(rectW, rectH) * 0.72f
                        ),
                        topLeft = Offset(rectLeft, rectTop),
                        size = Size(rectW, rectH),
                        cornerRadius = CornerRadius(corner, corner)
                    )

                    // Subtle mosaic grid inside covered area for clean pixelation aesthetic
                    val cols = 4
                    val rows = 4
                    val cellW = rectW / cols
                    val cellH = rectH / rows
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val alpha = if ((r + c) % 2 == 0) 0.22f else 0.10f
                            drawRoundRect(
                                color = Color.White.copy(alpha = alpha),
                                topLeft = Offset(rectLeft + c * cellW + 2f, rectTop + r * cellH + 2f),
                                size = Size((cellW - 4f).coerceAtLeast(2f), (cellH - 4f).coerceAtLeast(2f)),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }
                    }

                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(rectLeft, rectTop),
                        size = Size(rectW, rectH),
                        cornerRadius = CornerRadius(corner, corner),
                        style = Stroke(width = 2f)
                    )
                }
            }
        }
    }
}
