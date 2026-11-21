package com.example.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.tasks.await
import org.webrtc.JavaI420Buffer
import org.webrtc.VideoFrame
import java.nio.ByteBuffer
import kotlin.math.PI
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
    NEON_VISOR("neon_visor", FaceFilterCategory.FUNNY, "نظارة نيون", "Cyber", "🕶️");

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
    val rollDegrees: Float = 0f
)

object FaceFilterProcessor {

    private val detectorLock = Any()
    @Volatile
    private var cachedDetector: FaceDetector? = null

    private fun getDetector(): FaceDetector {
        cachedDetector?.let { return it }
        synchronized(detectorLock) {
            cachedDetector?.let { return it }
            val opts = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.14f)
                .build()
            return FaceDetection.getClient(opts).also { cachedDetector = it }
        }
    }

    fun normalizeMlKitFaces(
        faces: List<Face>,
        imageWidth: Int,
        imageHeight: Int,
        mirrorX: Boolean = false
    ): List<NormalizedFaceLandmarks> {
        if (imageWidth <= 0 || imageHeight <= 0) return emptyList()
        val w = imageWidth.toFloat()
        val h = imageHeight.toFloat()
        return faces.map { face ->
            val b = face.boundingBox
            val rawCx = b.exactCenterX() / w
            val cx = if (mirrorX) 1f - rawCx else rawCx
            val cy = b.exactCenterY() / h
            val fw = (b.width() / w).coerceIn(0.12f, 0.95f)
            val fh = (b.height() / h).coerceIn(0.14f, 0.95f)

            val rawLeftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
            val rawRightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
            val rawNose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
            val rawMouth = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position

            fun normX(px: Float, fallback: Float): Float {
                val nx = (px / w).coerceIn(0f, 1f)
                return if (mirrorX) 1f - nx else nx
            }

            fun normY(py: Float): Float = (py / h).coerceIn(0f, 1f)

            val lEyeX = rawLeftEye?.let { normX(it.x, cx - fw * 0.2f) } ?: (cx - fw * 0.2f)
            val lEyeY = rawLeftEye?.let { normY(it.y) } ?: (cy - fh * 0.14f)
            val rEyeX = rawRightEye?.let { normX(it.x, cx + fw * 0.2f) } ?: (cx + fw * 0.2f)
            val rEyeY = rawRightEye?.let { normY(it.y) } ?: (cy - fh * 0.14f)

            val leftMostX = min(lEyeX, rEyeX)
            val leftMostY = if (lEyeX <= rEyeX) lEyeY else rEyeY
            val rightMostX = max(lEyeX, rEyeX)
            val rightMostY = if (lEyeX <= rEyeX) rEyeY else lEyeY

            val roll = if (mirrorX) face.headEulerAngleZ else -face.headEulerAngleZ

            NormalizedFaceLandmarks(
                centerX = cx.coerceIn(0f, 1f),
                centerY = cy.coerceIn(0f, 1f),
                width = fw,
                height = fh,
                leftEyeX = leftMostX,
                leftEyeY = leftMostY,
                rightEyeX = rightMostX,
                rightEyeY = rightMostY,
                noseX = rawNose?.let { normX(it.x, cx) } ?: cx,
                noseY = rawNose?.let { normY(it.y) } ?: (cy + fh * 0.04f),
                mouthX = rawMouth?.let { normX(it.x, cx) } ?: cx,
                mouthY = rawMouth?.let { normY(it.y) } ?: (cy + fh * 0.25f),
                rollDegrees = roll
            )
        }
    }

    suspend fun detectFacesInBitmap(bitmap: Bitmap, mirrorX: Boolean = false): List<NormalizedFaceLandmarks> {
        return runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            val faces = getDetector().process(image).await()
            normalizeMlKitFaces(faces, bitmap.width, bitmap.height, mirrorX = mirrorX)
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
                onResult(normalizeMlKitFaces(faces, rotatedW, rotatedH, mirrorX = isFrontCamera))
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
                onResult(normalizeMlKitFaces(faces, copy.width, copy.height, mirrorX = mirrorX))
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
        faces: List<NormalizedFaceLandmarks>
    ) {
        if (preset == FaceFilterPreset.NONE || width <= 0f || height <= 0f) return

        when (preset.category) {
            FaceFilterCategory.NONE -> return
            FaceFilterCategory.BEAUTY -> drawBeautyFilter(canvas, width, height, preset, faces)
            FaceFilterCategory.FUNNY -> {
                val targets = faces.ifEmpty {
                    listOf(defaultPortraitFace())
                }
                targets.forEach { face ->
                    drawFunnyAccessory(canvas, width, height, preset, face)
                }
            }
        }
    }

    fun defaultPortraitFace(): NormalizedFaceLandmarks = NormalizedFaceLandmarks(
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
        rollDegrees = 0f
    )

    private fun drawBeautyFilter(
        canvas: Canvas,
        width: Float,
        height: Float,
        preset: FaceFilterPreset,
        faces: List<NormalizedFaceLandmarks>
    ) {
        val veilColor = when (preset) {
            FaceFilterPreset.NATURAL_GLOW -> Color.argb(34, 255, 240, 224)
            FaceFilterPreset.PORCELAIN -> Color.argb(46, 238, 246, 255)
            FaceFilterPreset.GOLDEN_WARMTH -> Color.argb(44, 255, 210, 140)
            FaceFilterPreset.ROSY_GLOW -> Color.argb(38, 255, 192, 220)
            else -> Color.TRANSPARENT
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = veilColor }
        canvas.drawRect(0f, 0f, width, height, paint)

        // Luminous face-center glow + soft cheek highlight on detected faces
        faces.forEach { face ->
            val cx = face.centerX * width
            val cy = face.centerY * height
            val radius = max(face.width * width, face.height * height) * 0.65f
            val glowColor = when (preset) {
                FaceFilterPreset.PORCELAIN -> Color.argb(58, 255, 255, 255)
                FaceFilterPreset.GOLDEN_WARMTH -> Color.argb(54, 255, 232, 175)
                FaceFilterPreset.ROSY_GLOW -> Color.argb(48, 255, 215, 235)
                else -> Color.argb(48, 255, 248, 240)
            }
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, radius,
                    intArrayOf(glowColor, Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, radius, glowPaint)

            if (preset == FaceFilterPreset.ROSY_GLOW) {
                val cheekRadius = face.width * width * 0.16f
                val cheekY = (face.noseY * height + face.mouthY * height) * 0.48f
                val leftCheekX = face.leftEyeX * width - cheekRadius * 0.25f
                val rightCheekX = face.rightEyeX * width + cheekRadius * 0.25f
                listOf(leftCheekX, rightCheekX).forEach { rx ->
                    val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            rx, cheekY, cheekRadius,
                            intArrayOf(Color.argb(95, 255, 92, 148), Color.TRANSPARENT),
                            floatArrayOf(0f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(rx, cheekY, cheekRadius, blushPaint)
                }
            }
        }
    }

    private fun drawFunnyAccessory(
        canvas: Canvas,
        width: Float,
        height: Float,
        preset: FaceFilterPreset,
        face: NormalizedFaceLandmarks
    ) {
        val lx = face.leftEyeX * width
        val ly = face.leftEyeY * height
        val rx = face.rightEyeX * width
        val ry = face.rightEyeY * height
        val eyesMidX = (lx + rx) * 0.5f
        val eyesMidY = (ly + ry) * 0.5f
        val eyeDist = hypot((rx - lx).toDouble(), (ry - ly).toDouble()).toFloat()
            .coerceAtLeast(face.width * width * 0.34f)
        val faceW = (face.width * width).coerceAtLeast(eyeDist * 2.1f)
        val faceH = (face.height * height).coerceAtLeast(faceW * 1.15f)
        val nosePxX = face.noseX * width
        val nosePxY = face.noseY * height

        canvas.save()
        canvas.rotate(face.rollDegrees, eyesMidX, eyesMidY)

        when (preset) {
            FaceFilterPreset.COOL_SHADES -> {
                val lensW = eyeDist * 0.88f
                val lensH = lensW * 0.60f
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(18, 18, 28)
                    style = Paint.Style.FILL
                }
                val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(34, 211, 238)
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, faceW * 0.022f)
                }
                val leftRect = RectF(eyesMidX - eyeDist * 0.5f - lensW * 0.5f, eyesMidY - lensH * 0.5f, eyesMidX - eyeDist * 0.5f + lensW * 0.5f, eyesMidY + lensH * 0.5f)
                val rightRect = RectF(eyesMidX + eyeDist * 0.5f - lensW * 0.5f, eyesMidY - lensH * 0.5f, eyesMidX + eyeDist * 0.5f + lensW * 0.5f, eyesMidY + lensH * 0.5f)

                canvas.drawRoundRect(leftRect, lensH * 0.28f, lensH * 0.28f, framePaint)
                canvas.drawRoundRect(rightRect, lensH * 0.28f, lensH * 0.28f, framePaint)
                canvas.drawRoundRect(leftRect, lensH * 0.28f, lensH * 0.28f, rimPaint)
                canvas.drawRoundRect(rightRect, lensH * 0.28f, lensH * 0.28f, rimPaint)
                // Bridge
                canvas.drawLine(leftRect.right, eyesMidY - lensH * 0.1f, rightRect.left, eyesMidY - lensH * 0.1f, rimPaint)
                // Gloss reflections
                val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 255, 255, 255)
                    strokeWidth = max(3f, lensH * 0.12f)
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(leftRect.left + lensW * 0.18f, leftRect.top + lensH * 0.22f, leftRect.left + lensW * 0.42f, leftRect.bottom - lensH * 0.22f, sheenPaint)
                canvas.drawLine(rightRect.left + lensW * 0.18f, rightRect.top + lensH * 0.22f, rightRect.left + lensW * 0.42f, rightRect.bottom - lensH * 0.22f, sheenPaint)
            }

            FaceFilterPreset.NEON_VISOR -> {
                val visorW = eyeDist * 2.15f
                val visorH = eyeDist * 0.62f
                val rect = RectF(eyesMidX - visorW * 0.5f, eyesMidY - visorH * 0.5f, eyesMidX + visorW * 0.5f, eyesMidY + visorH * 0.5f)
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        intArrayOf(Color.argb(200, 124, 58, 237), Color.argb(190, 34, 211, 238), Color.argb(200, 236, 72, 153)),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                val glowBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(103, 232, 249)
                    style = Paint.Style.STROKE
                    strokeWidth = max(5f, faceW * 0.028f)
                }
                canvas.drawRoundRect(rect, visorH * 0.42f, visorH * 0.42f, fillPaint)
                canvas.drawRoundRect(rect, visorH * 0.42f, visorH * 0.42f, glowBorder)
            }

            FaceFilterPreset.ROYAL_CROWN -> {
                val crownW = faceW * 0.84f
                val crownH = crownW * 0.52f
                val baseY = eyesMidY - faceH * 0.40f
                val crownPath = Path().apply {
                    moveTo(eyesMidX - crownW * 0.45f, baseY)
                    lineTo(eyesMidX - crownW * 0.50f, baseY - crownH * 0.78f)
                    lineTo(eyesMidX - crownW * 0.22f, baseY - crownH * 0.36f)
                    lineTo(eyesMidX, baseY - crownH)
                    lineTo(eyesMidX + crownW * 0.22f, baseY - crownH * 0.36f)
                    lineTo(eyesMidX + crownW * 0.50f, baseY - crownH * 0.78f)
                    lineTo(eyesMidX + crownW * 0.45f, baseY)
                    close()
                }
                val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        eyesMidX - crownW * 0.5f, baseY - crownH, eyesMidX + crownW * 0.5f, baseY,
                        intArrayOf(Color.rgb(255, 224, 102), Color.rgb(245, 158, 11), Color.rgb(253, 230, 138)),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(180, 83, 9)
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, faceW * 0.018f)
                }
                canvas.drawPath(crownPath, goldPaint)
                canvas.drawPath(crownPath, outlinePaint)

                // Crown jewels
                val gemR = crownW * 0.055f
                val gemPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                gemPaint.color = Color.rgb(236, 72, 153)
                canvas.drawCircle(eyesMidX, baseY - crownH * 0.35f, gemR, gemPaint)
                gemPaint.color = Color.rgb(34, 211, 238)
                canvas.drawCircle(eyesMidX - crownW * 0.26f, baseY - crownH * 0.24f, gemR * 0.85f, gemPaint)
                canvas.drawCircle(eyesMidX + crownW * 0.26f, baseY - crownH * 0.24f, gemR * 0.85f, gemPaint)
            }

            FaceFilterPreset.BUNNY_EARS -> {
                val earW = faceW * 0.24f
                val earH = faceH * 0.62f
                val topY = eyesMidY - faceH * 0.38f
                val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(250, 248, 255) }
                val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 145, 195) }

                listOf(-1f to -12f, 1f to 12f).forEach { (side, tilt) ->
                    val ex = eyesMidX + side * faceW * 0.24f
                    canvas.save()
                    canvas.rotate(tilt, ex, topY)
                    val outerRect = RectF(ex - earW * 0.5f, topY - earH, ex + earW * 0.5f, topY + earW * 0.2f)
                    val innerRect = RectF(ex - earW * 0.28f, topY - earH * 0.82f, ex + earW * 0.28f, topY)
                    canvas.drawOval(outerRect, outerPaint)
                    canvas.drawOval(innerRect, innerPaint)
                    canvas.restore()
                }
                // Cute pink bunny nose
                val bunnyNose = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 118, 175) }
                canvas.drawOval(
                    RectF(nosePxX - faceW * 0.08f, nosePxY - faceW * 0.05f, nosePxX + faceW * 0.08f, nosePxY + faceW * 0.05f),
                    bunnyNose
                )
            }

            FaceFilterPreset.CLOWN_NOSE -> {
                val noseR = faceW * 0.145f
                val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        nosePxX - noseR * 0.28f, nosePxY - noseR * 0.28f, noseR * 1.1f,
                        intArrayOf(Color.rgb(255, 120, 120), Color.rgb(220, 20, 40), Color.rgb(140, 0, 18)),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(nosePxX, nosePxY, noseR, nosePaint)
                // Rosy clown cheeks
                val cheekPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(135, 255, 70, 110) }
                val cheekR = faceW * 0.11f
                canvas.drawCircle(eyesMidX - faceW * 0.29f, nosePxY + faceH * 0.08f, cheekR, cheekPaint)
                canvas.drawCircle(eyesMidX + faceW * 0.29f, nosePxY + faceH * 0.08f, cheekR, cheekPaint)
            }

            FaceFilterPreset.HEART_EYES -> {
                val heartSize = eyeDist * 0.56f
                val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, eyesMidY - heartSize, 0f, eyesMidY + heartSize,
                        intArrayOf(Color.rgb(255, 75, 145), Color.rgb(225, 29, 72)),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                listOf(eyesMidX - eyeDist * 0.5f, eyesMidX + eyeDist * 0.5f).forEach { ex ->
                    drawHeart(canvas, ex, eyesMidY, heartSize, heartPaint)
                }
            }

            FaceFilterPreset.CAT_WHISKERS -> {
                val earS = faceW * 0.28f
                val foreheadY = eyesMidY - faceH * 0.36f
                val catPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 34, 48) }
                val catInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(244, 114, 182) }
                listOf(-1f, 1f).forEach { side ->
                    val baseX = eyesMidX + side * faceW * 0.30f
                    val outerEar = Path().apply {
                        moveTo(baseX - earS * 0.5f, foreheadY + earS * 0.2f)
                        lineTo(baseX + side * earS * 0.2f, foreheadY - earS * 0.9f)
                        lineTo(baseX + earS * 0.5f, foreheadY + earS * 0.2f)
                        close()
                    }
                    val innerEar = Path().apply {
                        moveTo(baseX - earS * 0.26f, foreheadY + earS * 0.08f)
                        lineTo(baseX + side * earS * 0.14f, foreheadY - earS * 0.54f)
                        lineTo(baseX + earS * 0.26f, foreheadY + earS * 0.08f)
                        close()
                    }
                    canvas.drawPath(outerEar, catPaint)
                    canvas.drawPath(innerEar, catInner)
                }
                // Whiskers
                val whiskerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = max(3.5f, faceW * 0.015f)
                    strokeCap = Paint.Cap.ROUND
                }
                val noseW = faceW * 0.075f
                val nosePath = Path().apply {
                    moveTo(nosePxX - noseW, nosePxY - noseW * 0.5f)
                    lineTo(nosePxX + noseW, nosePxY - noseW * 0.5f)
                    lineTo(nosePxX, nosePxY + noseW * 0.7f)
                    close()
                }
                canvas.drawPath(nosePath, catInner)
                listOf(-1f, 1f).forEach { side ->
                    for (i in -1..1) {
                        val startX = nosePxX + side * faceW * 0.16f
                        val startY = nosePxY + i * faceH * 0.04f
                        val endX = nosePxX + side * faceW * 0.52f
                        val endY = nosePxY + i * faceH * 0.11f
                        canvas.drawLine(startX, startY, endX, endY, whiskerPaint)
                    }
                }
            }
            else -> Unit
        }
        canvas.restore()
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
     * Applies active filter preset to an incoming WebRTC VideoFrame on the host capture path,
     * so BOTH the host preview AND all live viewers (plus the recorded live replay) receive
     * the exact filtered video stream!
     */
    fun applyPresetToWebRtcFrame(
        frame: VideoFrame,
        preset: FaceFilterPreset,
        cachedFaces: List<NormalizedFaceLandmarks>,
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

            // Trigger throttled ML Kit landmark detection for FUNNY/BEAUTY face tracking
            requestFaceDetect(rotatedBitmap)

            val canvas = Canvas(rotatedBitmap)
            drawFilterOnCanvas(
                canvas = canvas,
                width = rotatedBitmap.width.toFloat(),
                height = rotatedBitmap.height.toFloat(),
                preset = preset,
                faces = cachedFaces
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
