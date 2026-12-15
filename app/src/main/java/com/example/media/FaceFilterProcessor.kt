package com.example.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.tasks.await
import livekit.org.webrtc.JavaI420Buffer
import livekit.org.webrtc.VideoFrame
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class FaceFilterCategory {
    NONE,
    BEAUTY,
    FUNNY
}

enum class ViewportScaleMode {
    /** Matches CameraX PreviewView & WebRTC SurfaceViewRenderer aspect-fill center crop. */
    FILL_CENTER,
    /** Matches ExoPlayer PlayerView RESIZE_MODE_FIT letterboxing. */
    FIT_CENTER,
    /** Maps normalized coordinates directly 1:1 to exact bitmap dimensions. */
    EXACT_FRAME
}

enum class FaceFilterPreset(
    val id: String,
    val category: FaceFilterCategory,
    val labelAr: String,
    val labelEn: String,
    val badgeEmoji: String
) {
    NONE("none", FaceFilterCategory.NONE, "طبيعي", "Natural", "✨"),
    NATURAL_GLOW("natural_glow", FaceFilterCategory.BEAUTY, "توهج ناعم", "Soft Glow", "🌟"),
    PORCELAIN("porcelain", FaceFilterCategory.BEAUTY, "إشراقة نقية", "Porcelain", "💎"),
    GOLDEN_WARMTH("golden_warmth", FaceFilterCategory.BEAUTY, "دفء ذهبي", "Golden", "☀️"),
    ROSY_GLOW("rosy_glow", FaceFilterCategory.BEAUTY, "خدود وردية", "Rosy Glow", "🌸"),
    COOL_SHADES("cool_shades", FaceFilterCategory.FUNNY, "نظارة شمس", "Shades", "😎"),
    BUNNY_EARS("bunny_ears", FaceFilterCategory.FUNNY, "أرنب لطيف", "Bunny", "🐰"),
    ROYAL_CROWN("royal_crown", FaceFilterCategory.FUNNY, "تاج ملكي", "Crown", "👑"),
    CLOWN_NOSE("clown_nose", FaceFilterCategory.FUNNY, "مهرج", "Clown", "🤡"),
    HEART_EYES("heart_eyes", FaceFilterCategory.FUNNY, "عيون قلوب", "Hearts", "😍"),
    CAT_WHISKERS("cat_whiskers", FaceFilterCategory.FUNNY, "قطة مرحة", "Kitty", "🐱"),
    NEON_VISOR("neon_visor", FaceFilterCategory.FUNNY, "نظارة نيون", "Cyber", "🕶️"),
    CYBER_MESH("cyber_mesh", FaceFilterCategory.FUNNY, "شبكة ثلاثية", "3D Mesh", "💠"),
    BUTTERFLY_AURA("butterfly_aura", FaceFilterCategory.FUNNY, "فراشات متحركة", "Butterflies", "🦋"),
    FIRE_DRAGON("fire_dragon", FaceFilterCategory.FUNNY, "هالة النار", "Fire Aura", "🔥");

    fun localizedLabel(isArabic: Boolean): String = if (isArabic) labelAr else labelEn
}

data class NormalizedFaceLandmarks(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val leftEyeX: Float,
    val leftEyeY: Float,
    val rightEyeX: Float,
    val rightEyeY: Float,
    val noseX: Float,
    val noseY: Float,
    val mouthX: Float,
    val mouthY: Float,
    val rollDegrees: Float = 0f,
    val leftCheekX: Float = (centerX - width * 0.24f).coerceIn(0f, 1f),
    val leftCheekY: Float = ((noseY + mouthY) * 0.5f).coerceIn(0f, 1f),
    val rightCheekX: Float = (centerX + width * 0.24f).coerceIn(0f, 1f),
    val rightCheekY: Float = ((noseY + mouthY) * 0.5f).coerceIn(0f, 1f),
    val trackingId: Int? = null,
    val sourceAspectRatio: Float = 0.75f,
    val yawDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val smileProb: Float = 0f,
    val leftEyeOpenProb: Float = 1f,
    val rightEyeOpenProb: Float = 1f,
    val mouthOpenRatio: Float = 0f,
    val faceOvalContour: List<Pair<Float, Float>> = emptyList(),
    val leftBrowContour: List<Pair<Float, Float>> = emptyList(),
    val rightBrowContour: List<Pair<Float, Float>> = emptyList(),
    val noseBridgeContour: List<Pair<Float, Float>> = emptyList(),
    val lipsContour: List<Pair<Float, Float>> = emptyList()
)

data class MappedFacePixels(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val leftEyeX: Float,
    val leftEyeY: Float,
    val rightEyeX: Float,
    val rightEyeY: Float,
    val noseX: Float,
    val noseY: Float,
    val mouthX: Float,
    val mouthY: Float,
    val leftCheekX: Float,
    val leftCheekY: Float,
    val rightCheekX: Float,
    val rightCheekY: Float,
    val eyeDist: Float,
    val rollDegrees: Float,
    val yawDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val smileProb: Float = 0f,
    val leftEyeOpenProb: Float = 1f,
    val rightEyeOpenProb: Float = 1f,
    val mouthOpenRatio: Float = 0f,
    val faceOvalContour: List<Pair<Float, Float>> = emptyList(),
    val leftBrowContour: List<Pair<Float, Float>> = emptyList(),
    val rightBrowContour: List<Pair<Float, Float>> = emptyList(),
    val noseBridgeContour: List<Pair<Float, Float>> = emptyList(),
    val lipsContour: List<Pair<Float, Float>> = emptyList()
)

data class FacePerspectiveTransform(
    val yawScaleX: Float,
    val yawShiftX: Float,
    val pitchShiftY: Float
)

object FaceFilterProcessor {

    private const val TRACK_STALE_MS = 450L

    private val detectorLock = Any()
    @Volatile
    private var cachedDetector: FaceDetector? = null

    private data class SmoothedTrackEntry(
        val landmarks: NormalizedFaceLandmarks,
        val updatedAtMs: Long
    )

    private val trackLock = Any()
    private val trackState = HashMap<Int, SmoothedTrackEntry>()

    private fun getDetector(): FaceDetector {
        cachedDetector?.let { return it }
        synchronized(detectorLock) {
            cachedDetector?.let { return it }
            val opts = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.14f)
                .enableTracking()
                .build()
            return FaceDetection.getClient(opts).also { cachedDetector = it }
        }
    }

    fun computePerspectiveTransform(
        yawDegrees: Float,
        pitchDegrees: Float,
        eyeDist: Float
    ): FacePerspectiveTransform {
        val yawRad = yawDegrees.coerceIn(-50f, 50f) * (PI / 180.0)
        val pitchRad = pitchDegrees.coerceIn(-40f, 40f) * (PI / 180.0)
        return FacePerspectiveTransform(
            yawScaleX = cos(yawRad).toFloat().coerceIn(0.45f, 1.0f),
            yawShiftX = (sin(yawRad) * eyeDist * 0.24f).toFloat(),
            pitchShiftY = (-sin(pitchRad) * eyeDist * 0.22f).toFloat()
        )
    }

    fun resetSmoothing() {
        synchronized(trackLock) {
            trackState.clear()
        }
    }

    fun normalizeMlKitFaces(
        faces: List<Face>,
        imageWidth: Int,
        imageHeight: Int,
        mirrorX: Boolean = false,
        enableTemporalSmoothing: Boolean = false
    ): List<NormalizedFaceLandmarks> {
        if (imageWidth <= 0 || imageHeight <= 0) return emptyList()
        val w = imageWidth.toFloat()
        val h = imageHeight.toFloat()
        val srcAspect = (w / h).coerceIn(0.3f, 3.0f)

        val rawList = faces.mapIndexed { index, face ->
            val b = face.boundingBox
            val rawCx = b.exactCenterX() / w
            val cx = (if (mirrorX) 1f - rawCx else rawCx).coerceIn(0f, 1f)
            val cy = (b.exactCenterY() / h).coerceIn(0f, 1f)
            val fw = (b.width() / w).coerceIn(0.10f, 0.95f)
            val fh = (b.height() / h).coerceIn(0.12f, 0.95f)

            val rawLeftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
            val rawRightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
            val rawNose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
            val rawMouth = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position
            val rawLeftCheek = face.getLandmark(FaceLandmark.LEFT_CHEEK)?.position
            val rawRightCheek = face.getLandmark(FaceLandmark.RIGHT_CHEEK)?.position

            fun normX(px: Float): Float {
                val nx = (px / w).coerceIn(0f, 1f)
                return if (mirrorX) 1f - nx else nx
            }

            fun normY(py: Float): Float = (py / h).coerceIn(0f, 1f)

            val lEyeX = rawLeftEye?.let { normX(it.x) } ?: (cx - fw * 0.20f).coerceIn(0f, 1f)
            val lEyeY = rawLeftEye?.let { normY(it.y) } ?: (cy - fh * 0.14f).coerceIn(0f, 1f)
            val rEyeX = rawRightEye?.let { normX(it.x) } ?: (cx + fw * 0.20f).coerceIn(0f, 1f)
            val rEyeY = rawRightEye?.let { normY(it.y) } ?: (cy - fh * 0.14f).coerceIn(0f, 1f)

            // Ensure leftMostX <= rightMostX in screen orientation so roll direction is consistent
            val leftMostX = min(lEyeX, rEyeX)
            val leftMostY = if (lEyeX <= rEyeX) lEyeY else rEyeY
            val rightMostX = max(lEyeX, rEyeX)
            val rightMostY = if (lEyeX <= rEyeX) rEyeY else lEyeY

            val noseX = rawNose?.let { normX(it.x) } ?: cx
            val noseY = rawNose?.let { normY(it.y) } ?: (cy + fh * 0.04f).coerceIn(0f, 1f)
            val mouthX = rawMouth?.let { normX(it.x) } ?: cx
            val mouthY = rawMouth?.let { normY(it.y) } ?: (cy + fh * 0.26f).coerceIn(0f, 1f)

            val defaultCheekY = ((noseY + mouthY) * 0.48f).coerceIn(0f, 1f)
            val c1X = rawLeftCheek?.let { normX(it.x) } ?: (cx - fw * 0.23f).coerceIn(0f, 1f)
            val c1Y = rawLeftCheek?.let { normY(it.y) } ?: defaultCheekY
            val c2X = rawRightCheek?.let { normX(it.x) } ?: (cx + fw * 0.23f).coerceIn(0f, 1f)
            val c2Y = rawRightCheek?.let { normY(it.y) } ?: defaultCheekY

            val leftCheekX = min(c1X, c2X)
            val leftCheekY = if (c1X <= c2X) c1Y else c2Y
            val rightCheekX = max(c1X, c2X)
            val rightCheekY = if (c1X <= c2X) c2Y else c1Y

            // Compute exact aspect-corrected 2D roll angle directly from screen eye vector
            val dxPx = (rightMostX - leftMostX) * w
            val dyPx = (rightMostY - leftMostY) * h
            val computedRoll = if (dxPx > 2f) {
                (atan2(dyPx.toDouble(), dxPx.toDouble()) * 180.0 / PI).toFloat()
            } else {
                if (mirrorX) face.headEulerAngleZ else -face.headEulerAngleZ
            }

            // Extract 133-point ML Kit contours & expressions (0-key, completely offline!)
            fun mapContour(contourType: Int): List<Pair<Float, Float>> {
                val pts = face.getContour(contourType)?.points ?: return emptyList()
                return pts.map { pt -> normX(pt.x) to normY(pt.y) }
            }

            val faceOval = mapContour(FaceContour.FACE)
            val leftBrow = mapContour(FaceContour.LEFT_EYEBROW_TOP)
            val rightBrow = mapContour(FaceContour.RIGHT_EYEBROW_TOP)
            val noseBridge = mapContour(FaceContour.NOSE_BRIDGE)
            val upperLip = mapContour(FaceContour.UPPER_LIP_TOP)
            val lowerLip = mapContour(FaceContour.LOWER_LIP_BOTTOM)
            val lipsLoop = if (upperLip.isNotEmpty() && lowerLip.isNotEmpty()) {
                upperLip + lowerLip.reversed()
            } else {
                emptyList()
            }

            val upperInnerLip = face.getContour(FaceContour.UPPER_LIP_BOTTOM)?.points
            val lowerInnerLip = face.getContour(FaceContour.LOWER_LIP_TOP)?.points
            val mouthGapRatio = if (!upperInnerLip.isNullOrEmpty() && !lowerInnerLip.isNullOrEmpty()) {
                val topY = upperInnerLip[upperInnerLip.size / 2].y
                val botY = lowerInnerLip[lowerInnerLip.size / 2].y
                (abs(botY - topY) / max(1f, b.height().toFloat())).coerceIn(0f, 0.45f)
            } else {
                0f
            }

            val yawDeg = (if (mirrorX) -face.headEulerAngleY else face.headEulerAngleY).coerceIn(-55f, 55f)
            val pitchDeg = face.headEulerAngleX.coerceIn(-45f, 45f)
            val smile = (face.smilingProbability ?: 0f).coerceIn(0f, 1f)
            val lOpen = (face.leftEyeOpenProbability ?: 1f).coerceIn(0f, 1f)
            val rOpen = (face.rightEyeOpenProbability ?: 1f).coerceIn(0f, 1f)

            NormalizedFaceLandmarks(
                centerX = cx,
                centerY = cy,
                width = fw,
                height = fh,
                leftEyeX = leftMostX,
                leftEyeY = leftMostY,
                rightEyeX = rightMostX,
                rightEyeY = rightMostY,
                noseX = noseX,
                noseY = noseY,
                mouthX = mouthX,
                mouthY = mouthY,
                rollDegrees = computedRoll.coerceIn(-60f, 60f),
                leftCheekX = leftCheekX,
                leftCheekY = leftCheekY,
                rightCheekX = rightCheekX,
                rightCheekY = rightCheekY,
                trackingId = face.trackingId ?: (10_000 + index),
                sourceAspectRatio = srcAspect,
                yawDegrees = yawDeg,
                pitchDegrees = pitchDeg,
                smileProb = smile,
                leftEyeOpenProb = if (mirrorX) rOpen else lOpen,
                rightEyeOpenProb = if (mirrorX) lOpen else rOpen,
                mouthOpenRatio = mouthGapRatio,
                faceOvalContour = faceOval,
                leftBrowContour = if (mirrorX) rightBrow else leftBrow,
                rightBrowContour = if (mirrorX) leftBrow else rightBrow,
                noseBridgeContour = noseBridge,
                lipsContour = lipsLoop
            )
        }

        return if (enableTemporalSmoothing) smoothFaces(rawList) else rawList
    }

    /**
     * Adaptive Exponential Moving Average (EMA) smoothing per tracked face ID.
     * Eliminates detection flicker when stationary while staying responsive during fast head turns.
     */
    fun smoothFaces(
        faces: List<NormalizedFaceLandmarks>,
        nowMs: Long = System.currentTimeMillis()
    ): List<NormalizedFaceLandmarks> {
        synchronized(trackLock) {
            trackState.entries.removeIf { nowMs - it.value.updatedAtMs > TRACK_STALE_MS }
            if (faces.isEmpty()) return emptyList()

            return faces.mapIndexed { idx, curr ->
                val key = curr.trackingId ?: (10_000 + idx)
                val prev = trackState[key]?.landmarks
                val next = if (prev == null || abs(curr.sourceAspectRatio - prev.sourceAspectRatio) > 0.08f) {
                    curr
                } else {
                    val delta = max(
                        hypot((curr.centerX - prev.centerX).toDouble(), (curr.centerY - prev.centerY).toDouble()).toFloat(),
                        abs(curr.width - prev.width)
                    )
                    // Deadband + adaptive alpha: silky when steady, snappy on big movements
                    val alpha = when {
                        delta < 0.004f -> 0.24f
                        delta < 0.018f -> 0.44f
                        else -> 0.72f
                    }
                    fun lerp(a: Float, b: Float): Float = a + (b - a) * alpha
                    fun smoothContour(
                        prevPts: List<Pair<Float, Float>>,
                        currPts: List<Pair<Float, Float>>
                    ): List<Pair<Float, Float>> {
                        if (currPts.isEmpty()) return emptyList()
                        if (prevPts.size != currPts.size) return currPts
                        return currPts.indices.map { i ->
                            lerp(prevPts[i].first, currPts[i].first) to lerp(prevPts[i].second, currPts[i].second)
                        }
                    }

                    NormalizedFaceLandmarks(
                        centerX = lerp(prev.centerX, curr.centerX),
                        centerY = lerp(prev.centerY, curr.centerY),
                        width = lerp(prev.width, curr.width),
                        height = lerp(prev.height, curr.height),
                        leftEyeX = lerp(prev.leftEyeX, curr.leftEyeX),
                        leftEyeY = lerp(prev.leftEyeY, curr.leftEyeY),
                        rightEyeX = lerp(prev.rightEyeX, curr.rightEyeX),
                        rightEyeY = lerp(prev.rightEyeY, curr.rightEyeY),
                        noseX = lerp(prev.noseX, curr.noseX),
                        noseY = lerp(prev.noseY, curr.noseY),
                        mouthX = lerp(prev.mouthX, curr.mouthX),
                        mouthY = lerp(prev.mouthY, curr.mouthY),
                        rollDegrees = lerp(prev.rollDegrees, curr.rollDegrees),
                        leftCheekX = lerp(prev.leftCheekX, curr.leftCheekX),
                        leftCheekY = lerp(prev.leftCheekY, curr.leftCheekY),
                        rightCheekX = lerp(prev.rightCheekX, curr.rightCheekX),
                        rightCheekY = lerp(prev.rightCheekY, curr.rightCheekY),
                        trackingId = curr.trackingId,
                        sourceAspectRatio = curr.sourceAspectRatio,
                        yawDegrees = lerp(prev.yawDegrees, curr.yawDegrees),
                        pitchDegrees = lerp(prev.pitchDegrees, curr.pitchDegrees),
                        smileProb = lerp(prev.smileProb, curr.smileProb),
                        leftEyeOpenProb = lerp(prev.leftEyeOpenProb, curr.leftEyeOpenProb),
                        rightEyeOpenProb = lerp(prev.rightEyeOpenProb, curr.rightEyeOpenProb),
                        mouthOpenRatio = lerp(prev.mouthOpenRatio, curr.mouthOpenRatio),
                        faceOvalContour = smoothContour(prev.faceOvalContour, curr.faceOvalContour),
                        leftBrowContour = smoothContour(prev.leftBrowContour, curr.leftBrowContour),
                        rightBrowContour = smoothContour(prev.rightBrowContour, curr.rightBrowContour),
                        noseBridgeContour = smoothContour(prev.noseBridgeContour, curr.noseBridgeContour),
                        lipsContour = smoothContour(prev.lipsContour, curr.lipsContour)
                    )
                }
                trackState[key] = SmoothedTrackEntry(next, nowMs)
                next
            }
        }
    }

    /**
     * Maps normalized source-frame coordinates [0..1] into the visible viewport pixel box
     * respecting CameraX PreviewView FILL_CENTER cropping or PlayerView FIT_CENTER letterboxing.
     */
    fun mapSourceFaceToViewport(
        face: NormalizedFaceLandmarks,
        viewportWidth: Float,
        viewportHeight: Float,
        scaleMode: ViewportScaleMode
    ): MappedFacePixels {
        val contentWidth: Float
        val contentHeight: Float
        val offsetX: Float
        val offsetY: Float

        if (scaleMode == ViewportScaleMode.EXACT_FRAME || viewportWidth <= 0f || viewportHeight <= 0f) {
            contentWidth = viewportWidth
            contentHeight = viewportHeight
            offsetX = 0f
            offsetY = 0f
        } else {
            val srcAspect = face.sourceAspectRatio.coerceIn(0.3f, 3.0f)
            val viewAspect = viewportWidth / viewportHeight
            when (scaleMode) {
                ViewportScaleMode.FILL_CENTER -> {
                    if (srcAspect > viewAspect) {
                        // Source is wider than viewport: height fits, width crops equally on left/right
                        contentHeight = viewportHeight
                        contentWidth = viewportHeight * srcAspect
                    } else {
                        // Source is taller than viewport: width fits, height crops top/bottom
                        contentWidth = viewportWidth
                        contentHeight = viewportWidth / srcAspect
                    }
                }
                ViewportScaleMode.FIT_CENTER -> {
                    if (srcAspect > viewAspect) {
                        contentWidth = viewportWidth
                        contentHeight = viewportWidth / srcAspect
                    } else {
                        contentHeight = viewportHeight
                        contentWidth = viewportHeight * srcAspect
                    }
                }
                ViewportScaleMode.EXACT_FRAME -> {
                    contentWidth = viewportWidth
                    contentHeight = viewportHeight
                }
            }
            offsetX = (viewportWidth - contentWidth) * 0.5f
            offsetY = (viewportHeight - contentHeight) * 0.5f
        }

        fun mx(nx: Float): Float = offsetX + nx * contentWidth
        fun my(ny: Float): Float = offsetY + ny * contentHeight

        val lx = mx(face.leftEyeX)
        val ly = my(face.leftEyeY)
        val rx = mx(face.rightEyeX)
        val ry = my(face.rightEyeY)
        val fw = (face.width * contentWidth).coerceAtLeast(36f)
        val fh = (face.height * contentHeight).coerceAtLeast(42f)
        val rawEyeDist = hypot((rx - lx).toDouble(), (ry - ly).toDouble()).toFloat()
        val eyeDist = rawEyeDist.coerceAtLeast(fw * 0.36f)

        val pixelRoll = if (rx - lx > 4f) {
            (atan2((ry - ly).toDouble(), (rx - lx).toDouble()) * 180.0 / PI).toFloat()
        } else {
            face.rollDegrees
        }

        fun mapContourPixels(pts: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
            if (pts.isEmpty()) return emptyList()
            return pts.map { (nx, ny) -> mx(nx) to my(ny) }
        }

        return MappedFacePixels(
            centerX = mx(face.centerX),
            centerY = my(face.centerY),
            width = fw,
            height = fh,
            leftEyeX = lx,
            leftEyeY = ly,
            rightEyeX = rx,
            rightEyeY = ry,
            noseX = mx(face.noseX),
            noseY = my(face.noseY),
            mouthX = mx(face.mouthX),
            mouthY = my(face.mouthY),
            leftCheekX = mx(face.leftCheekX),
            leftCheekY = my(face.leftCheekY),
            rightCheekX = mx(face.rightCheekX),
            rightCheekY = my(face.rightCheekY),
            eyeDist = eyeDist,
            rollDegrees = pixelRoll.coerceIn(-60f, 60f),
            yawDegrees = face.yawDegrees,
            pitchDegrees = face.pitchDegrees,
            smileProb = face.smileProb,
            leftEyeOpenProb = face.leftEyeOpenProb,
            rightEyeOpenProb = face.rightEyeOpenProb,
            mouthOpenRatio = face.mouthOpenRatio,
            faceOvalContour = mapContourPixels(face.faceOvalContour),
            leftBrowContour = mapContourPixels(face.leftBrowContour),
            rightBrowContour = mapContourPixels(face.rightBrowContour),
            noseBridgeContour = mapContourPixels(face.noseBridgeContour),
            lipsContour = mapContourPixels(face.lipsContour)
        )
    }

    suspend fun detectFacesInBitmap(bitmap: Bitmap, mirrorX: Boolean = false): List<NormalizedFaceLandmarks> {
        return runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            val faces = getDetector().process(image).await()
            normalizeMlKitFaces(
                faces = faces,
                imageWidth = bitmap.width,
                imageHeight = bitmap.height,
                mirrorX = mirrorX,
                enableTemporalSmoothing = false
            )
        }.getOrDefault(emptyList())
    }

    @OptIn(ExperimentalGetImage::class)
    fun analyzeImageProxy(
        imageProxy: ImageProxy,
        isFrontCamera: Boolean,
        onResult: (List<NormalizedFaceLandmarks>) -> Unit
    ) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val rotation = imageProxy.imageInfo.rotationDegrees
        val rotatedW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
        val rotatedH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)

        getDetector().process(inputImage)
            .addOnSuccessListener { faces ->
                onResult(
                    normalizeMlKitFaces(
                        faces = faces,
                        imageWidth = rotatedW,
                        imageHeight = rotatedH,
                        mirrorX = isFrontCamera,
                        enableTemporalSmoothing = true
                    )
                )
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    fun detectFacesAsyncFromBitmap(
        bitmap: Bitmap,
        mirrorX: Boolean = false,
        onResult: (List<NormalizedFaceLandmarks>) -> Unit
    ) {
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        val inputImage = InputImage.fromBitmap(copy, 0)
        getDetector().process(inputImage)
            .addOnSuccessListener { faces ->
                onResult(
                    normalizeMlKitFaces(
                        faces = faces,
                        imageWidth = copy.width,
                        imageHeight = copy.height,
                        mirrorX = mirrorX,
                        enableTemporalSmoothing = true
                    )
                )
            }
            .addOnCompleteListener {
                copy.recycle()
            }
    }

    fun drawFilterOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        preset: FaceFilterPreset,
        faces: List<NormalizedFaceLandmarks>,
        scaleMode: ViewportScaleMode = ViewportScaleMode.FILL_CENTER,
        beautyIntensity: Float = 0.72f,
        animTimeSec: Float = 0f
    ) {
        if (preset == FaceFilterPreset.NONE || width <= 0f || height <= 0f) return
        val intensity = beautyIntensity.coerceIn(0f, 1f)

        when (preset.category) {
            FaceFilterCategory.NONE -> return
            FaceFilterCategory.BEAUTY -> {
                val mappedFaces = faces.map { mapSourceFaceToViewport(it, width, height, scaleMode) }
                drawCalibratedBeautyFilter(canvas, width, height, preset, mappedFaces, intensity)
            }
            FaceFilterCategory.FUNNY -> {
                val rawTargets = faces.ifEmpty {
                    listOf(defaultPortraitFace(sourceAspectRatio = (width / height).coerceIn(0.4f, 1.8f)))
                }
                rawTargets.forEach { face ->
                    val mapped = mapSourceFaceToViewport(face, width, height, scaleMode)
                    drawCalibratedAccessory(canvas, preset, mapped, animTimeSec)
                }
            }
        }
    }

    fun defaultPortraitFace(sourceAspectRatio: Float = 0.75f): NormalizedFaceLandmarks =
        NormalizedFaceLandmarks(
            centerX = 0.50f,
            centerY = 0.44f,
            width = 0.42f,
            height = 0.34f,
            leftEyeX = 0.41f,
            leftEyeY = 0.39f,
            rightEyeX = 0.59f,
            rightEyeY = 0.39f,
            noseX = 0.50f,
            noseY = 0.46f,
            mouthX = 0.50f,
            mouthY = 0.54f,
            rollDegrees = 0f,
            leftCheekX = 0.39f,
            leftCheekY = 0.49f,
            rightCheekX = 0.61f,
            rightCheekY = 0.49f,
            sourceAspectRatio = sourceAspectRatio
        )

    /**
     * Generates a photographic ColorMatrix tailored to each Beauty preset & intensity.
     * Used on bitmap/WebRTC frames so highlights, contrast, skin warmth & clarity blend cohesively.
     */
    fun buildBeautyColorMatrix(preset: FaceFilterPreset, intensity: Float): ColorMatrix {
        val k = intensity.coerceIn(0f, 1f)
        val matrix = ColorMatrix()
        when (preset) {
            FaceFilterPreset.NATURAL_GLOW -> {
                // Balanced brightness lift + healthy natural contrast
                val lift = 8f * k
                val contrast = 1f + 0.04f * k
                val t = 128f * (1f - contrast) + lift
                matrix.set(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, t + 4f * k,
                        0f, contrast, 0f, 0f, t + 2f * k,
                        0f, 0f, contrast, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            FaceFilterPreset.PORCELAIN -> {
                // Cool luminous highlights & subtle de-saturation for clean studio skin tone
                val sat = ColorMatrix().apply { setSaturation(1f - 0.14f * k) }
                val cool = ColorMatrix(
                    floatArrayOf(
                        1.02f, 0f, 0f, 0f, 10f * k,
                        0f, 1.03f, 0f, 0f, 12f * k,
                        0f, 0f, 1.06f, 0f, 16f * k,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                matrix.postConcat(sat)
                matrix.postConcat(cool)
            }
            FaceFilterPreset.GOLDEN_WARMTH -> {
                // Sun-kissed golden hour warmth without muddy orange cast
                val sat = ColorMatrix().apply { setSaturation(1f + 0.10f * k) }
                val warm = ColorMatrix(
                    floatArrayOf(
                        1.05f, 0f, 0f, 0f, 12f * k,
                        0f, 1.02f, 0f, 0f, 7f * k,
                        0f, 0f, 0.96f, 0f, -2f * k,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                matrix.postConcat(sat)
                matrix.postConcat(warm)
            }
            FaceFilterPreset.ROSY_GLOW -> {
                // Delicate rose undertone & soft radiant shadows
                val sat = ColorMatrix().apply { setSaturation(1f + 0.08f * k) }
                val rose = ColorMatrix(
                    floatArrayOf(
                        1.04f, 0f, 0f, 0f, 11f * k,
                        0f, 1.00f, 0f, 0f, 5f * k,
                        0f, 0f, 1.03f, 0f, 9f * k,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                matrix.postConcat(sat)
                matrix.postConcat(rose)
            }
            else -> Unit
        }
        return matrix
    }

    private fun applyBeautyGradeToBitmap(bitmap: Bitmap, preset: FaceFilterPreset, intensity: Float) {
        if (preset.category != FaceFilterCategory.BEAUTY || intensity <= 0.01f) return
        val graded = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildBeautyColorMatrix(preset, intensity))
        }
        canvas.drawBitmap(graded, 0f, 0f, paint)
        graded.recycle()
    }

    /**
     * Cohesive, realistic multi-layered beauty grading:
     * 1) Smooth edge-to-edge photographic tone harmony (no flat rectangular mask or detached halos)
     * 2) Elliptical face-oval soft luminance feathered smoothly to zero at jaw/forehead perimeter
     * 3) Cheek-landmark-anchored warmth/blush tilted with head roll + subtle specular eye catchlight
     */
    private fun drawCalibratedBeautyFilter(
        canvas: Canvas,
        width: Float,
        height: Float,
        preset: FaceFilterPreset,
        faces: List<MappedFacePixels>,
        intensity: Float
    ) {
        if (intensity <= 0.01f) return

        // 1) Cohesive ambient full-frame tone harmony + gentle portrait vignette
        val topTint: Int
        val centerTint: Int
        val edgeTint: Int
        val ovalCoreTint: Int
        val ovalMidTint: Int
        when (preset) {
            FaceFilterPreset.NATURAL_GLOW -> {
                topTint = Color.argb((18 * intensity).toInt(), 255, 244, 232)
                centerTint = Color.argb((24 * intensity).toInt(), 255, 238, 222)
                edgeTint = Color.argb((16 * intensity).toInt(), 245, 222, 200)
                ovalCoreTint = Color.argb((34 * intensity).toInt(), 255, 246, 236)
                ovalMidTint = Color.argb((16 * intensity).toInt(), 255, 235, 218)
            }
            FaceFilterPreset.PORCELAIN -> {
                topTint = Color.argb((24 * intensity).toInt(), 236, 245, 255)
                centerTint = Color.argb((26 * intensity).toInt(), 244, 249, 255)
                edgeTint = Color.argb((20 * intensity).toInt(), 218, 232, 252)
                ovalCoreTint = Color.argb((40 * intensity).toInt(), 250, 252, 255)
                ovalMidTint = Color.argb((18 * intensity).toInt(), 236, 244, 255)
            }
            FaceFilterPreset.GOLDEN_WARMTH -> {
                topTint = Color.argb((26 * intensity).toInt(), 255, 218, 158)
                centerTint = Color.argb((22 * intensity).toInt(), 255, 226, 174)
                edgeTint = Color.argb((22 * intensity).toInt(), 240, 178, 110)
                ovalCoreTint = Color.argb((36 * intensity).toInt(), 255, 234, 192)
                ovalMidTint = Color.argb((18 * intensity).toInt(), 255, 208, 148)
            }
            FaceFilterPreset.ROSY_GLOW -> {
                topTint = Color.argb((22 * intensity).toInt(), 255, 212, 230)
                centerTint = Color.argb((20 * intensity).toInt(), 255, 226, 238)
                edgeTint = Color.argb((20 * intensity).toInt(), 242, 182, 212)
                ovalCoreTint = Color.argb((32 * intensity).toInt(), 255, 234, 242)
                ovalMidTint = Color.argb((16 * intensity).toInt(), 255, 204, 224)
            }
            else -> return
        }

        val frameHarmonyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(topTint, centerTint, edgeTint),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }
        canvas.drawRect(0f, 0f, width, height, frameHarmonyPaint)

        // 2) Seamless feathered skin-radiance oval mapped to each tracked face
        faces.forEach { face ->
            val rx = max(face.width * 0.48f, face.eyeDist * 1.15f)
            val ry = max(face.height * 0.56f, face.eyeDist * 1.48f)
            val faceCenterX = (face.leftEyeX + face.rightEyeX) * 0.5f
            val faceCenterY = (face.centerY * 0.55f + face.noseY * 0.45f)

            canvas.save()
            canvas.rotate(face.rollDegrees, faceCenterX, faceCenterY)
            canvas.scale(1f, ry / max(1f, rx), faceCenterX, faceCenterY)
            val ovalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    faceCenterX, faceCenterY, rx,
                    intArrayOf(ovalCoreTint, ovalMidTint, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            }
            canvas.drawCircle(faceCenterX, faceCenterY, rx, ovalPaint)
            canvas.restore()

            // Natural zygomatic cheek flush anchored to real cheek landmarks
            val cheekColor = when (preset) {
                FaceFilterPreset.ROSY_GLOW -> Color.rgb(248, 118, 160)
                FaceFilterPreset.GOLDEN_WARMTH -> Color.rgb(245, 148, 102)
                FaceFilterPreset.NATURAL_GLOW -> Color.rgb(246, 148, 152)
                FaceFilterPreset.PORCELAIN -> Color.rgb(242, 162, 186)
                else -> Color.rgb(246, 148, 152)
            }
            val cheekAlphaCenter = when (preset) {
                FaceFilterPreset.ROSY_GLOW -> (58 * intensity).toInt()
                FaceFilterPreset.GOLDEN_WARMTH -> (38 * intensity).toInt()
                else -> (30 * intensity).toInt()
            }
            val cheekRx = face.eyeDist * 0.42f
            val cheekRy = face.eyeDist * 0.28f

            listOf(
                face.leftCheekX to face.leftCheekY,
                face.rightCheekX to face.rightCheekY
            ).forEach { (cx, cy) ->
                canvas.save()
                canvas.rotate(face.rollDegrees, cx, cy)
                canvas.scale(1f, cheekRy / max(1f, cheekRx), cx, cy)
                val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, cheekRx,
                        intArrayOf(
                            Color.argb(cheekAlphaCenter, Color.red(cheekColor), Color.green(cheekColor), Color.blue(cheekColor)),
                            Color.argb((cheekAlphaCenter * 0.35f).toInt(), Color.red(cheekColor), Color.green(cheekColor), Color.blue(cheekColor)),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(cx, cy, cheekRx, blushPaint)
                canvas.restore()
            }

            // Subtle natural eye catchlight glint (keeps eyes lively without harsh artifacts)
            val sparkleR = face.eyeDist * 0.055f
            val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((75 * intensity).toInt(), 255, 255, 255)
            }
            canvas.drawCircle(face.leftEyeX - sparkleR * 0.5f, face.leftEyeY - sparkleR * 0.5f, sparkleR, sparklePaint)
            canvas.drawCircle(face.rightEyeX - sparkleR * 0.5f, face.rightEyeY - sparkleR * 0.5f, sparkleR, sparklePaint)
        }
    }

    private fun drawCalibratedAccessory(
        canvas: Canvas,
        preset: FaceFilterPreset,
        face: MappedFacePixels,
        animTimeSec: Float = 0f
    ) {
        val lx = face.leftEyeX
        val ly = face.leftEyeY
        val rx = face.rightEyeX
        val ry = face.rightEyeY
        val eyesMidX = (lx + rx) * 0.5f
        val eyesMidY = (ly + ry) * 0.5f
        val eyeDist = face.eyeDist
        val faceW = max(face.width, eyeDist * 2.1f)
        val faceH = max(face.height, faceW * 1.15f)
        val persp = computePerspectiveTransform(face.yawDegrees, face.pitchDegrees, eyeDist)

        // Transform nose & cheeks into the eye-aligned rotated coordinate frame so head tilts stay locked!
        val angleRad = -face.rollDegrees * (PI / 180.0)
        val cosA = kotlin.math.cos(angleRad).toFloat()
        val sinA = sin(angleRad).toFloat()
        fun toEyeLocal(px: Float, py: Float): Pair<Float, Float> {
            val dx = px - eyesMidX
            val dy = py - eyesMidY
            return (eyesMidX + dx * cosA - dy * sinA) to (eyesMidY + dx * sinA + dy * cosA)
        }

        val (localNoseX, localNoseY) = toEyeLocal(face.noseX, face.noseY)
        val (localMouthX, localMouthY) = toEyeLocal(face.mouthX, face.mouthY)
        val (localLeftCheekX, localLeftCheekY) = toEyeLocal(face.leftCheekX, face.leftCheekY)
        val (localRightCheekX, localRightCheekY) = toEyeLocal(face.rightCheekX, face.rightCheekY)

        // Real-time 133-point contour overlay presets render directly in viewport space before eye-local rotation
        if (preset == FaceFilterPreset.CYBER_MESH) {
            drawCyberMeshOverlay(canvas, face, animTimeSec)
            return
        }

        canvas.save()
        canvas.rotate(face.rollDegrees, eyesMidX, eyesMidY)

        when (preset) {
            FaceFilterPreset.COOL_SHADES -> {
                val lensW = eyeDist * 0.94f * persp.yawScaleX
                val lensH = eyeDist * 0.94f * 0.62f
                val anchorX = eyesMidX + persp.yawShiftX * 0.55f
                val frameCenterY = eyesMidY + lensH * 0.04f + persp.pitchShiftY * 0.35f
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        anchorX, frameCenterY - lensH * 0.5f,
                        anchorX, frameCenterY + lensH * 0.5f,
                        intArrayOf(Color.rgb(24, 24, 38), Color.rgb(12, 12, 20)),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(34, 211, 238)
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, eyeDist * 0.052f)
                }
                val halfEyeSep = eyeDist * 0.51f * persp.yawScaleX
                val leftCenterX = anchorX - halfEyeSep
                val rightCenterX = anchorX + halfEyeSep
                val leftRect = RectF(leftCenterX - lensW * 0.5f, frameCenterY - lensH * 0.5f, leftCenterX + lensW * 0.5f, frameCenterY + lensH * 0.5f)
                val rightRect = RectF(rightCenterX - lensW * 0.5f, frameCenterY - lensH * 0.5f, rightCenterX + lensW * 0.5f, frameCenterY + lensH * 0.5f)

                canvas.drawLine(leftRect.left - eyeDist * 0.20f, frameCenterY - lensH * 0.22f, leftRect.left, frameCenterY - lensH * 0.14f, rimPaint)
                canvas.drawLine(rightRect.right, frameCenterY - lensH * 0.14f, rightRect.right + eyeDist * 0.20f, frameCenterY - lensH * 0.22f, rimPaint)

                canvas.drawRoundRect(leftRect, lensH * 0.30f, lensH * 0.30f, framePaint)
                canvas.drawRoundRect(rightRect, lensH * 0.30f, lensH * 0.30f, framePaint)
                canvas.drawRoundRect(leftRect, lensH * 0.30f, lensH * 0.30f, rimPaint)
                canvas.drawRoundRect(rightRect, lensH * 0.30f, lensH * 0.30f, rimPaint)

                val bridgePath = Path().apply {
                    moveTo(leftRect.right, frameCenterY - lensH * 0.12f)
                    quadTo(anchorX, frameCenterY - lensH * 0.24f, rightRect.left, frameCenterY - lensH * 0.12f)
                }
                canvas.drawPath(bridgePath, rimPaint)

                // Animated moving sunlight reflection sweep across sunglasses
                val sweep = ((animTimeSec * 0.55f) % 1f)
                val sheenOffset = (sweep - 0.5f) * lensW * 0.45f
                val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(148, 255, 255, 255)
                    strokeWidth = max(3f, lensH * 0.11f)
                    strokeCap = Paint.Cap.ROUND
                }
                listOf(leftRect, rightRect).forEach { r ->
                    val x1 = (r.centerX() - lensW * 0.16f + sheenOffset).coerceIn(r.left + lensW * 0.12f, r.right - lensW * 0.2f)
                    val x2 = (x1 + lensW * 0.22f).coerceAtMost(r.right - lensW * 0.10f)
                    canvas.drawLine(x1, r.top + lensH * 0.22f, x2, r.bottom - lensH * 0.22f, sheenPaint)
                }
            }

            FaceFilterPreset.NEON_VISOR -> {
                val visorW = eyeDist * 2.24f * persp.yawScaleX
                val visorH = eyeDist * 0.66f
                val anchorX = eyesMidX + persp.yawShiftX * 0.6f
                val anchorY = eyesMidY + persp.pitchShiftY * 0.35f
                val rect = RectF(anchorX - visorW * 0.5f, anchorY - visorH * 0.48f, anchorX + visorW * 0.5f, anchorY + visorH * 0.52f)
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        intArrayOf(Color.argb(205, 124, 58, 237), Color.argb(185, 34, 211, 238), Color.argb(205, 236, 72, 153)),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                val glowBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(103, 232, 249)
                    style = Paint.Style.STROKE
                    strokeWidth = max(5f, eyeDist * 0.062f)
                }
                canvas.drawRoundRect(rect, visorH * 0.42f, visorH * 0.42f, fillPaint)
                canvas.drawRoundRect(rect, visorH * 0.42f, visorH * 0.42f, glowBorder)

                // Animated horizontal cyber HUD laser beam sweeping vertically inside visor
                val scanFrac = 0.5f + 0.38f * sin(animTimeSec * 4.2f)
                val scanY = rect.top + rect.height() * scanFrac
                val scanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(230, 103, 232, 249)
                    strokeWidth = max(2.5f, eyeDist * 0.035f)
                }
                canvas.drawLine(rect.left + visorW * 0.08f, scanY, rect.right - visorW * 0.08f, scanY, scanPaint)
            }

            FaceFilterPreset.ROYAL_CROWN -> {
                val crownW = eyeDist * 1.92f * persp.yawScaleX
                val crownH = eyeDist * 1.92f * 0.52f
                val anchorX = eyesMidX + persp.yawShiftX * 0.85f
                val baseY = eyesMidY - max(faceH * 0.42f, eyeDist * 1.15f) + persp.pitchShiftY * 0.7f
                val crownPath = Path().apply {
                    moveTo(anchorX - crownW * 0.45f, baseY)
                    lineTo(anchorX - crownW * 0.50f, baseY - crownH * 0.78f)
                    lineTo(anchorX - crownW * 0.22f, baseY - crownH * 0.36f)
                    lineTo(anchorX, baseY - crownH)
                    lineTo(anchorX + crownW * 0.22f, baseY - crownH * 0.36f)
                    lineTo(anchorX + crownW * 0.50f, baseY - crownH * 0.78f)
                    lineTo(anchorX + crownW * 0.45f, baseY)
                    close()
                }
                val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        anchorX - crownW * 0.5f, baseY - crownH, anchorX + crownW * 0.5f, baseY,
                        intArrayOf(Color.rgb(255, 224, 102), Color.rgb(245, 158, 11), Color.rgb(253, 230, 138)),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(180, 83, 9)
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, eyeDist * 0.042f)
                }
                canvas.drawPath(crownPath, goldPaint)
                canvas.drawPath(crownPath, outlinePaint)

                val gemR = max(6f, eyeDist * 0.10f)
                val gemPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                gemPaint.color = Color.rgb(236, 72, 153)
                canvas.drawCircle(anchorX, baseY - crownH * 0.35f, gemR, gemPaint)
                gemPaint.color = Color.rgb(34, 211, 238)
                canvas.drawCircle(anchorX - crownW * 0.26f, baseY - crownH * 0.24f, gemR * 0.85f, gemPaint)
                canvas.drawCircle(anchorX + crownW * 0.26f, baseY - crownH * 0.24f, gemR * 0.85f, gemPaint)

                // Twinkling animated sparkles above crown peaks (intensifies on smile)
                val sparkleBoost = 1f + face.smileProb * 0.55f
                val twinkle1 = (0.5f + 0.5f * sin(animTimeSec * 5.2f)) * sparkleBoost
                val twinkle2 = (0.5f + 0.5f * cos(animTimeSec * 4.1f)) * sparkleBoost
                drawSparkle(canvas, anchorX, baseY - crownH * 1.15f, gemR * 1.25f * twinkle1, Color.rgb(255, 250, 190))
                drawSparkle(canvas, anchorX - crownW * 0.45f, baseY - crownH * 0.92f, gemR * 0.95f * twinkle2, Color.rgb(103, 232, 249))
                drawSparkle(canvas, anchorX + crownW * 0.45f, baseY - crownH * 0.92f, gemR * 0.95f * twinkle1, Color.rgb(244, 114, 182))
            }

            FaceFilterPreset.BUNNY_EARS -> {
                val earW = eyeDist * 0.56f * persp.yawScaleX
                val earH = eyeDist * 1.56f
                val anchorX = eyesMidX + persp.yawShiftX * 0.8f
                val topY = eyesMidY - max(faceH * 0.38f, eyeDist * 1.06f) + persp.pitchShiftY * 0.6f
                val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(250, 248, 255) }
                val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 145, 195) }

                // Dynamic springy ear wiggle animation
                val wiggle = sin(animTimeSec * 4.5f) * 6.5f + face.smileProb * 5f
                listOf(-1f to (-11f - wiggle), 1f to (11f + wiggle)).forEach { (side, tilt) ->
                    val ex = anchorX + side * eyeDist * 0.56f * persp.yawScaleX
                    canvas.save()
                    canvas.rotate(tilt, ex, topY)
                    val outerRect = RectF(ex - earW * 0.5f, topY - earH, ex + earW * 0.5f, topY + earW * 0.2f)
                    val innerRect = RectF(ex - earW * 0.28f, topY - earH * 0.82f, ex + earW * 0.28f, topY)
                    canvas.drawOval(outerRect, outerPaint)
                    canvas.drawOval(innerRect, innerPaint)
                    canvas.restore()
                }
                val pulseNose = 1f + 0.08f * sin(animTimeSec * 6f) + face.smileProb * 0.14f
                val bunnyNose = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 118, 175) }
                val noseAnchorY = localNoseY - eyeDist * 0.06f
                canvas.drawOval(
                    RectF(
                        localNoseX - eyeDist * 0.19f * pulseNose,
                        noseAnchorY - eyeDist * 0.12f * pulseNose,
                        localNoseX + eyeDist * 0.19f * pulseNose,
                        noseAnchorY + eyeDist * 0.12f * pulseNose
                    ),
                    bunnyNose
                )
            }

            FaceFilterPreset.CLOWN_NOSE -> {
                val bounce = 1f + 0.06f * sin(animTimeSec * 5f) + face.smileProb * 0.24f
                val noseR = eyeDist * 0.36f * bounce
                val noseAnchorY = localNoseY - noseR * 0.22f
                val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        localNoseX - noseR * 0.28f, noseAnchorY - noseR * 0.28f, noseR * 1.15f,
                        intArrayOf(Color.rgb(255, 130, 130), Color.rgb(225, 20, 42), Color.rgb(140, 0, 18)),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(localNoseX, noseAnchorY, noseR, nosePaint)

                val cheekR = eyeDist * 0.28f * (1f + face.smileProb * 0.15f)
                listOf(localLeftCheekX to localLeftCheekY, localRightCheekX to localRightCheekY).forEach { (cx, cy) ->
                    val cheekPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            cx, cy, cheekR,
                            intArrayOf(Color.argb(145, 255, 70, 110), Color.TRANSPARENT),
                            floatArrayOf(0.25f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(cx, cy, cheekR, cheekPaint)
                }
            }

            FaceFilterPreset.HEART_EYES -> {
                // Real-time heartbeat pulse + floating hearts burst when smiling!
                val pulse = 1f + 0.14f * sin(animTimeSec * 6.4f) + face.smileProb * 0.16f
                val heartSize = eyeDist * 0.58f * pulse
                val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, eyesMidY - heartSize, 0f, eyesMidY + heartSize,
                        intArrayOf(Color.rgb(255, 82, 152), Color.rgb(225, 29, 72)),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(145, 255, 255, 255)
                }
                val anchorX = eyesMidX + persp.yawShiftX * 0.35f
                val halfSep = eyeDist * 0.5f * persp.yawScaleX
                listOf(anchorX - halfSep, anchorX + halfSep).forEach { ex ->
                    drawHeart(canvas, ex, eyesMidY, heartSize, heartPaint)
                    canvas.drawCircle(ex - heartSize * 0.16f, eyesMidY - heartSize * 0.15f, heartSize * 0.08f, highlightPaint)
                    if (face.smileProb > 0.45f) {
                        val floatProgress = (animTimeSec * 1.1f) % 1f
                        val floatY = eyesMidY - heartSize * (0.7f + floatProgress * 1.4f)
                        val floatAlpha = ((1f - floatProgress) * 210f).toInt().coerceIn(0, 210)
                        val miniPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb(floatAlpha, 255, 105, 180)
                        }
                        drawHeart(canvas, ex + sin(animTimeSec * 5f + ex) * eyeDist * 0.1f, floatY, heartSize * 0.42f, miniPaint)
                    }
                }
            }

            FaceFilterPreset.CAT_WHISKERS -> {
                val earS = eyeDist * 0.66f
                val anchorX = eyesMidX + persp.yawShiftX * 0.8f
                val foreheadY = eyesMidY - max(faceH * 0.36f, eyeDist * 1.00f) + persp.pitchShiftY * 0.6f
                val catPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 34, 48) }
                val catInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(244, 114, 182) }
                val earTwitch = sin(animTimeSec * 3.8f) * 3.5f
                listOf(-1f, 1f).forEach { side ->
                    val baseX = anchorX + side * eyeDist * 0.72f * persp.yawScaleX
                    canvas.save()
                    canvas.rotate(side * earTwitch, baseX, foreheadY)
                    val outerEar = Path().apply {
                        moveTo(baseX - earS * 0.5f * persp.yawScaleX, foreheadY + earS * 0.2f)
                        lineTo(baseX + side * earS * 0.2f, foreheadY - earS * 0.9f)
                        lineTo(baseX + earS * 0.5f * persp.yawScaleX, foreheadY + earS * 0.2f)
                        close()
                    }
                    val innerEar = Path().apply {
                        moveTo(baseX - earS * 0.26f * persp.yawScaleX, foreheadY + earS * 0.08f)
                        lineTo(baseX + side * earS * 0.14f, foreheadY - earS * 0.54f)
                        lineTo(baseX + earS * 0.26f * persp.yawScaleX, foreheadY + earS * 0.08f)
                        close()
                    }
                    canvas.drawPath(outerEar, catPaint)
                    canvas.drawPath(innerEar, catInner)
                    canvas.restore()
                }
                val whiskerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = max(3.5f, eyeDist * 0.036f)
                    strokeCap = Paint.Cap.ROUND
                }
                val noseW = eyeDist * 0.17f
                val noseAnchorY = localNoseY - eyeDist * 0.05f
                val nosePath = Path().apply {
                    moveTo(localNoseX - noseW, noseAnchorY - noseW * 0.45f)
                    lineTo(localNoseX + noseW, noseAnchorY - noseW * 0.45f)
                    lineTo(localNoseX, noseAnchorY + noseW * 0.70f)
                    close()
                }
                canvas.drawPath(nosePath, catInner)

                val whiskerWave = sin(animTimeSec * 5.2f) * eyeDist * 0.055f
                listOf(-1f to localLeftCheekX, 1f to localRightCheekX).forEach { (side, cheekX) ->
                    val startBaseX = (localNoseX + cheekX) * 0.5f + side * eyeDist * 0.08f
                    val startBaseY = (noseAnchorY + localLeftCheekY) * 0.5f
                    for (i in -1..1) {
                        val sy = startBaseY + i * eyeDist * 0.12f
                        val ex = cheekX + side * eyeDist * 0.56f
                        val ey = startBaseY + i * eyeDist * 0.24f + whiskerWave * (i + 2) * 0.4f
                        canvas.drawLine(startBaseX, sy, ex, ey, whiskerPaint)
                    }
                }
            }

            FaceFilterPreset.BUTTERFLY_AURA -> {
                val orbitX = eyesMidX + persp.yawShiftX * 0.6f
                val orbitY = eyesMidY - eyeDist * 0.45f + persp.pitchShiftY * 0.4f
                val count = if (face.smileProb > 0.45f) 5 else 3
                val flap = 0.42f + 0.58f * abs(cos(animTimeSec * 9.0f))
                for (i in 0 until count) {
                    val angle = animTimeSec * 1.8f + i * (2f * PI.toFloat() / count)
                    val bx = orbitX + cos(angle) * eyeDist * 1.18f * persp.yawScaleX
                    val by = orbitY + sin(angle) * eyeDist * 0.55f - i * eyeDist * 0.12f
                    val bSize = eyeDist * (0.26f + 0.05f * sin(angle * 2f))
                    val primary = if (i % 2 == 0) Color.rgb(34, 211, 238) else Color.rgb(244, 114, 182)
                    val accent = if (i % 2 == 0) Color.rgb(168, 85, 247) else Color.rgb(250, 204, 21)
                    drawButterfly(canvas, bx, by, bSize, flap, primary, accent)
                }
                // Shimmering cheek stardust sparkles
                listOf(localLeftCheekX to localLeftCheekY, localRightCheekX to localRightCheekY).forEachIndexed { idx, (cx, cy) ->
                    val tw = 0.6f + 0.4f * sin(animTimeSec * 6f + idx * 1.7f)
                    drawSparkle(canvas, cx, cy, eyeDist * 0.14f * tw, Color.rgb(103, 232, 249))
                    drawSparkle(canvas, cx + eyeDist * 0.12f, cy - eyeDist * 0.08f, eyeDist * 0.09f * tw, Color.rgb(244, 114, 182))
                }
            }

            FaceFilterPreset.FIRE_DRAGON -> {
                val crownX = eyesMidX + persp.yawShiftX * 0.8f
                val crownY = eyesMidY - max(faceH * 0.36f, eyeDist * 0.98f) + persp.pitchShiftY * 0.6f
                // Animated flickering flame crown above head
                for (i in -3..3) {
                    val fx = crownX + i * eyeDist * 0.25f * persp.yawScaleX
                    val flicker = 0.82f + 0.28f * sin(animTimeSec * 11f + i * 1.4f)
                    val fh = eyeDist * (0.72f - abs(i) * 0.09f) * flicker
                    val fw = eyeDist * 0.24f
                    val outerFlame = Path().apply {
                        moveTo(fx - fw, crownY)
                        quadTo(fx - fw * 0.4f, crownY - fh * 0.65f, fx + sin(animTimeSec * 9f + i) * fw * 0.25f, crownY - fh)
                        quadTo(fx + fw * 0.4f, crownY - fh * 0.65f, fx + fw, crownY)
                        close()
                    }
                    val flamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            fx, crownY, fx, crownY - fh,
                            intArrayOf(Color.argb(235, 239, 68, 68), Color.argb(245, 249, 115, 22), Color.argb(255, 253, 224, 71)),
                            null,
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawPath(outerFlame, flamePaint)
                }

                // Glowing fiery eyes / cheek embers
                val emberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        localLeftCheekX, localLeftCheekY, eyeDist * 0.28f,
                        intArrayOf(Color.argb(140, 249, 115, 22), Color.TRANSPARENT),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(localLeftCheekX, localLeftCheekY, eyeDist * 0.28f, emberPaint)
                val emberRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        localRightCheekX, localRightCheekY, eyeDist * 0.28f,
                        intArrayOf(Color.argb(140, 249, 115, 22), Color.TRANSPARENT),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(localRightCheekX, localRightCheekY, eyeDist * 0.28f, emberRight)

                // Interactive Mouth-Open Fire Breath Burst!
                if (face.mouthOpenRatio > 0.055f || face.smileProb > 0.72f) {
                    val power = max(face.mouthOpenRatio * 5.5f, face.smileProb).coerceIn(0.45f, 1.35f)
                    for (b in 0..5) {
                        val prog = ((animTimeSec * 2.8f + b * 0.16f) % 1f)
                        val px = localMouthX + sin(animTimeSec * 12f + b) * eyeDist * 0.18f * prog
                        val py = localMouthY + eyeDist * (0.15f + prog * 0.95f * power)
                        val pr = eyeDist * 0.20f * (1f - prog * 0.45f) * power
                        val pAlpha = ((1f - prog) * 225f).toInt().coerceIn(0, 225)
                        val breathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = if (prog < 0.45f) Color.argb(pAlpha, 253, 224, 71) else Color.argb(pAlpha, 239, 68, 68)
                        }
                        canvas.drawCircle(px, py, pr, breathPaint)
                    }
                }
            }
            else -> Unit
        }
        canvas.restore()
    }

    private fun drawCyberMeshOverlay(
        canvas: Canvas,
        face: MappedFacePixels,
        animTimeSec: Float
    ) {
        val pulse = 0.68f + 0.32f * sin(animTimeSec * 5f)
        val glowAlpha = ((175 + face.smileProb * 75f) * pulse).toInt().coerceIn(110, 255)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(glowAlpha, 34, 211, 238)
            style = Paint.Style.STROKE
            strokeWidth = max(2.2f, face.eyeDist * 0.025f)
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(glowAlpha, 236, 72, 153)
            style = Paint.Style.STROKE
            strokeWidth = max(2.0f, face.eyeDist * 0.022f)
        }
        val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 167, 243, 208)
        }

        fun drawContourPolyline(pts: List<Pair<Float, Float>>, closed: Boolean, paint: Paint) {
            if (pts.size < 2) return
            val path = Path().apply {
                moveTo(pts.first().first, pts.first().second)
                for (i in 1 until pts.size) {
                    lineTo(pts[i].first, pts[i].second)
                }
                if (closed) close()
            }
            canvas.drawPath(path, paint)
            pts.forEachIndexed { idx, (px, py) ->
                if (idx % 2 == 0) {
                    canvas.drawCircle(px, py, max(2.5f, face.eyeDist * 0.026f), nodePaint)
                }
            }
        }

        if (face.faceOvalContour.size >= 6) {
            drawContourPolyline(face.faceOvalContour, closed = true, paint = linePaint)
            drawContourPolyline(face.leftBrowContour, closed = false, paint = accentPaint)
            drawContourPolyline(face.rightBrowContour, closed = false, paint = accentPaint)
            drawContourPolyline(face.noseBridgeContour, closed = false, paint = linePaint)
            drawContourPolyline(face.lipsContour, closed = true, paint = accentPaint)
        } else {
            // Geometric wireframe fallback for synthetic/non-contour bitmaps
            val rx = face.width * 0.45f
            val ry = face.height * 0.52f
            canvas.save()
            canvas.rotate(face.rollDegrees, face.centerX, face.centerY)
            canvas.drawOval(RectF(face.centerX - rx, face.centerY - ry, face.centerX + rx, face.centerY + ry), linePaint)
            canvas.drawLine(face.leftEyeX, face.leftEyeY, face.rightEyeX, face.rightEyeY, accentPaint)
            canvas.drawLine(face.leftEyeX, face.leftEyeY, face.noseX, face.noseY, linePaint)
            canvas.drawLine(face.rightEyeX, face.rightEyeY, face.noseX, face.noseY, linePaint)
            canvas.drawLine(face.noseX, face.noseY, face.mouthX, face.mouthY, accentPaint)
            canvas.restore()
        }

        // Animated HUD scanner sweep line bounded across face height
        val scanY = (face.centerY - face.height * 0.5f) + (((animTimeSec * 0.65f) % 1f) * face.height)
        val scanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 103, 232, 249)
            strokeWidth = max(2.5f, face.eyeDist * 0.03f)
        }
        canvas.drawLine(face.centerX - face.width * 0.46f, scanY, face.centerX + face.width * 0.46f, scanY, scanPaint)
    }

    private fun drawButterfly(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        flapScale: Float,
        primaryColor: Int,
        accentColor: Int
    ) {
        val wingW = size * flapScale.coerceIn(0.25f, 1.0f)
        val wingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor }
        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        listOf(-1f, 1f).forEach { side ->
            val topWing = RectF(
                cx + (if (side < 0) -wingW * 1.45f else 0f),
                cy - size * 0.95f,
                cx + (if (side < 0) 0f else wingW * 1.45f),
                cy + size * 0.1f
            )
            val botWing = RectF(
                cx + (if (side < 0) -wingW * 1.05f else 0f),
                cy,
                cx + (if (side < 0) 0f else wingW * 1.05f),
                cy + size * 0.78f
            )
            canvas.drawOval(topWing, wingPaint)
            canvas.drawOval(botWing, innerPaint)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = max(2.5f, size * 0.15f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx, cy - size * 0.55f, cx, cy + size * 0.55f, bodyPaint)
    }

    private fun drawSparkle(canvas: Canvas, cx: Float, cy: Float, radius: Float, colorInt: Int) {
        if (radius <= 1f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt }
        val star = Path().apply {
            moveTo(cx, cy - radius)
            lineTo(cx + radius * 0.24f, cy - radius * 0.24f)
            lineTo(cx + radius, cy)
            lineTo(cx + radius * 0.24f, cy + radius * 0.24f)
            lineTo(cx, cy + radius)
            lineTo(cx - radius * 0.24f, cy + radius * 0.24f)
            lineTo(cx - radius, cy)
            lineTo(cx - radius * 0.24f, cy - radius * 0.24f)
            close()
        }
        canvas.drawPath(star, p)
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, size: Float, paint: Paint) {
        val r = size * 0.5f
        val path = Path().apply {
            moveTo(cx, cy + r * 0.85f)
            cubicTo(cx - r * 1.4f, cy + r * 0.1f, cx - r * 1.15f, cy - r * 0.95f, cx, cy - r * 0.35f)
            cubicTo(cx + r * 1.15f, cy - r * 0.95f, cx + r * 1.4f, cy + r * 0.1f, cx, cy + r * 0.85f)
            close()
        }
        canvas.drawPath(path, paint)
    }

    /**
     * Applies active filter preset + calibrated ColorMatrix beauty grade to an incoming WebRTC VideoFrame,
     * so BOTH the host preview AND all live viewers receive cohesive, properly locked AR effects.
     */
    fun applyPresetToWebRtcFrame(
        frame: VideoFrame,
        preset: FaceFilterPreset,
        cachedFaces: List<NormalizedFaceLandmarks>,
        beautyIntensity: Float = 0.72f,
        requestFaceDetect: (Bitmap) -> Unit
    ): VideoFrame {
        if (preset == FaceFilterPreset.NONE) return frame
        val i420 = frame.buffer.toI420() ?: return frame
        return try {
            val rawBitmap = i420ToBitmap(i420)
            val rotatedBitmap = if (frame.rotation != 0) {
                val m = Matrix().apply { postRotate(frame.rotation.toFloat()) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, m, true).also {
                    rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            requestFaceDetect(rotatedBitmap)

            if (preset.category == FaceFilterCategory.BEAUTY) {
                applyBeautyGradeToBitmap(rotatedBitmap, preset, beautyIntensity)
            }

            val canvas = Canvas(rotatedBitmap)
            val animSec = ((frame.timestampNs / 1_000_000_000.0) % 120.0).toFloat()
            drawFilterOnCanvas(
                canvas = canvas,
                width = rotatedBitmap.width.toFloat(),
                height = rotatedBitmap.height.toFloat(),
                preset = preset,
                faces = cachedFaces,
                scaleMode = ViewportScaleMode.EXACT_FRAME,
                beautyIntensity = beautyIntensity,
                animTimeSec = animSec
            )

            val outI420 = bitmapToI420Buffer(rotatedBitmap)
            rotatedBitmap.recycle()
            VideoFrame(outI420, 0, frame.timestampNs)
        } catch (_: Exception) {
            frame
        } finally {
            i420.release()
        }
    }

    fun detectFacesFromWebRtcFrame(
        frame: VideoFrame,
        mirrorX: Boolean = false,
        onFaces: (List<NormalizedFaceLandmarks>) -> Unit
    ) {
        val i420 = frame.buffer.toI420() ?: return
        try {
            val rawBitmap = i420ToBitmap(i420)
            val rotatedBitmap = if (frame.rotation != 0) {
                val m = Matrix().apply { postRotate(frame.rotation.toFloat()) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, m, true).also {
                    rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }
            detectFacesAsyncFromBitmap(rotatedBitmap, mirrorX = mirrorX) { faces ->
                rotatedBitmap.recycle()
                onFaces(faces)
            }
        } catch (_: Exception) {
            onFaces(emptyList())
        } finally {
            i420.release()
        }
    }

    private fun i420ToBitmap(buffer: VideoFrame.I420Buffer): Bitmap {
        val width = buffer.width
        val height = buffer.height
        val yBuf = buffer.dataY
        val uBuf = buffer.dataU
        val vBuf = buffer.dataV
        val yStride = buffer.strideY
        val uStride = buffer.strideU
        val vStride = buffer.strideV

        val pixels = IntArray(width * height)
        for (j in 0 until height) {
            val yRow = j * yStride
            val uvRow = j ushr 1
            val uRow = uvRow * uStride
            val vRow = uvRow * vStride
            for (i in 0 until width) {
                val yVal = (yBuf.get(yRow + i).toInt() and 0xFF) - 16
                val uvCol = i ushr 1
                val uVal = (uBuf.get(uRow + uvCol).toInt() and 0xFF) - 128
                val vVal = (vBuf.get(vRow + uvCol).toInt() and 0xFF) - 128

                val y1192 = 1192 * max(0, yVal)
                val r = (y1192 + 1634 * vVal) shr 10
                val g = (y1192 - 833 * vVal - 400 * uVal) shr 10
                val b = (y1192 + 2066 * uVal) shr 10

                pixels[j * width + i] = Color.rgb(
                    r.coerceIn(0, 255),
                    g.coerceIn(0, 255),
                    b.coerceIn(0, 255)
                )
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun bitmapToI420Buffer(bitmap: Bitmap): JavaI420Buffer {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val out = JavaI420Buffer.allocate(width, height)
        val yBuf: ByteBuffer = out.dataY
        val uBuf: ByteBuffer = out.dataU
        val vBuf: ByteBuffer = out.dataV
        val yStride = out.strideY
        val uStride = out.strideU
        val vStride = out.strideV

        for (j in 0 until height) {
            val yRowOffset = j * yStride
            val uvRow = j ushr 1
            val uRowOffset = uvRow * uStride
            val vRowOffset = uvRow * vStride
            val isEvenRow = (j and 1) == 0
            for (i in 0 until width) {
                val c = pixels[j * width + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yBuf.put(yRowOffset + i, y.coerceIn(0, 255).toByte())

                if (isEvenRow && (i and 1) == 0) {
                    val uvCol = i ushr 1
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    uBuf.put(uRowOffset + uvCol, u.coerceIn(0, 255).toByte())
                    vBuf.put(vRowOffset + uvCol, v.coerceIn(0, 255).toByte())
                }
            }
        }
        return out
    }
}
