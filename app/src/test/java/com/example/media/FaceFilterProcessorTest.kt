package com.example.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FaceFilterProcessorTest {

    @Before
    fun setUp() {
        FaceFilterProcessor.resetSmoothing()
    }

    @Test
    fun `mapSourceFaceToViewport aligns 3x4 camera source cleanly inside 9x20 FILL_CENTER preview`() {
        val face = NormalizedFaceLandmarks(
            centerX = 0.50f,
            centerY = 0.50f,
            width = 0.40f,
            height = 0.30f,
            leftEyeX = 0.40f,
            leftEyeY = 0.45f,
            rightEyeX = 0.60f,
            rightEyeY = 0.45f,
            noseX = 0.50f,
            noseY = 0.52f,
            mouthX = 0.50f,
            mouthY = 0.60f,
            rollDegrees = 0f,
            sourceAspectRatio = 0.75f
        )

        val viewportW = 1080f
        val viewportH = 2400f
        val mapped = FaceFilterProcessor.mapSourceFaceToViewport(
            face = face,
            viewportWidth = viewportW,
            viewportHeight = viewportH,
            scaleMode = ViewportScaleMode.FILL_CENTER
        )

        // With 3:4 source inside 9:20 viewport, height fits (2400), source scaled width = 1800,
        // offsetX = (1080 - 1800) / 2 = -360. So eyeX=0.40 -> -360 + 0.40*1800 = 360px, eyeX=0.60 -> 720px!
        assertEquals(540f, mapped.centerX, 0.5f)
        assertEquals(1200f, mapped.centerY, 0.5f)
        assertEquals(360f, mapped.leftEyeX, 0.5f)
        assertEquals(720f, mapped.rightEyeX, 0.5f)
        assertEquals(360f, mapped.eyeDist, 0.5f)
        assertEquals(0f, mapped.rollDegrees, 0.1f)
    }

    @Test
    fun `mapSourceFaceToViewport computes accurate pixel roll from tilted eye pair`() {
        val face = NormalizedFaceLandmarks(
            centerX = 0.50f,
            centerY = 0.50f,
            width = 0.40f,
            height = 0.40f,
            leftEyeX = 0.40f,
            leftEyeY = 0.45f,
            rightEyeX = 0.60f,
            rightEyeY = 0.55f,
            noseX = 0.50f,
            noseY = 0.55f,
            mouthX = 0.50f,
            mouthY = 0.65f,
            rollDegrees = 0f,
            sourceAspectRatio = 1.0f
        )

        val mapped = FaceFilterProcessor.mapSourceFaceToViewport(
            face = face,
            viewportWidth = 1000f,
            viewportHeight = 1000f,
            scaleMode = ViewportScaleMode.EXACT_FRAME
        )

        // dx = 200, dy = +100 -> atan2(100, 200) ~= +26.56 deg
        assertTrue(mapped.rollDegrees in 25.0f..28.0f)
    }

    @Test
    fun `smoothFaces dampens minor detection jitter for steady landmark lock`() {
        val base = FaceFilterProcessor.defaultPortraitFace()
        FaceFilterProcessor.smoothFaces(listOf(base.copy(trackingId = 7)), nowMs = 1000L)

        val jittered = base.copy(
            trackingId = 7,
            leftEyeX = base.leftEyeX + 0.01f,
            leftEyeY = base.leftEyeY - 0.01f
        )
        val smoothed = FaceFilterProcessor.smoothFaces(listOf(jittered), nowMs = 1050L).first()

        // Should move toward target smoothly rather than jumping the full delta
        assertTrue(smoothed.leftEyeX > base.leftEyeX)
        assertTrue(smoothed.leftEyeX < jittered.leftEyeX)
        assertTrue(smoothed.leftEyeY < base.leftEyeY)
        assertTrue(smoothed.leftEyeY > jittered.leftEyeY)
    }

    @Test
    fun `buildBeautyColorMatrix scales warmth cleanly with intensity`() {
        val low = FaceFilterProcessor.buildBeautyColorMatrix(FaceFilterPreset.GOLDEN_WARMTH, 0.2f).array
        val high = FaceFilterProcessor.buildBeautyColorMatrix(FaceFilterPreset.GOLDEN_WARMTH, 0.9f).array
        // Red translation/offset increases smoothly as intensity increases
        assertTrue(high[4] > low[4])
    }
}
