package com.example

import com.example.media.FaceFilterPreset
import com.example.media.FaceFilterProcessor
import com.example.media.LruPlayerPoolPolicy
import com.example.media.NormalizedFaceLandmarks
import com.example.media.PhotoSlideshowMaker
import com.example.media.SlideshowTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StudioSlideshowAndPlayerTest {

    @Before
    fun resetArState() {
        FaceFilterProcessor.resetSmoothing()
    }

    @Test
    fun playerPoolPolicy_evictsLeastRecentlyUsedAndNeverEvictsPinned() {
        val policy = LruPlayerPoolPolicy<String>(maxCapacity = 2)
        assertTrue(policy.put("v1", "p1").isEmpty())
        assertTrue(policy.put("v2", "p2").isEmpty())

        // Pin v1 so scrolling/prepping v3 must evict v2 instead of active v1
        policy.setPinned("v1")
        val evicted = policy.put("v3", "p3")

        assertEquals(1, evicted.size)
        assertEquals("v2", evicted.first().first)
        assertEquals("p1", policy.get("v1"))
        assertNull(policy.get("v2"))
        assertEquals("p3", policy.get("v3"))
    }

    @Test
    fun playerPoolPolicy_unpinnedEvictsOldestAccessed() {
        val policy = LruPlayerPoolPolicy<String>(maxCapacity = 2)
        policy.put("v1", "p1")
        policy.put("v2", "p2")
        // Touch v1 so v2 becomes LRU
        assertEquals("p1", policy.get("v1"))

        val evicted = policy.put("v3", "p3")
        assertEquals("v2", evicted.single().first)
        assertTrue(policy.contains("v1"))
        assertTrue(policy.contains("v3"))
        assertFalse(policy.contains("v2"))
    }

    @Test
    fun slideshowMaker_timelineComputesExactDurationAndTransitions() {
        assertEquals(0L, PhotoSlideshowMaker.computeTotalDurationMs(0, 2.5f))
        assertEquals(10_000L, PhotoSlideshowMaker.computeTotalDurationMs(4, 2.5f))
        assertEquals(5, SlideshowTransition.entries.size)

        // Start of slide 0 -> no transition yet
        val s0 = PhotoSlideshowMaker.computeSlideFrameState(elapsedMs = 300L, photoCount = 3, secondsPerPhoto = 2.0f)
        assertEquals(0, s0.currentIndex)
        assertEquals(1, s0.nextIndex)
        assertEquals(0f, s0.transitionProgress, 0.001f)

        // Near end of slide 0 (1850ms of 2000ms) -> inside transition window toward slide 1
        val s0End = PhotoSlideshowMaker.computeSlideFrameState(elapsedMs = 1850L, photoCount = 3, secondsPerPhoto = 2.0f)
        assertEquals(0, s0End.currentIndex)
        assertEquals(1, s0End.nextIndex)
        assertTrue("Expected positive transition progress, got ${s0End.transitionProgress}", s0End.transitionProgress > 0.5f)

        // Last slide -> clamps safely with nextIndex == currentIndex and 0 transition
        val sLast = PhotoSlideshowMaker.computeSlideFrameState(elapsedMs = 5900L, photoCount = 3, secondsPerPhoto = 2.0f)
        assertEquals(2, sLast.currentIndex)
        assertEquals(2, sLast.nextIndex)
        assertEquals(0f, sLast.transitionProgress, 0.001f)
    }

    @Test
    fun faceFilterProcessor_computes3DPerspectiveAndSmoothsContours() {
        val straight = FaceFilterProcessor.computePerspectiveTransform(yawDegrees = 0f, pitchDegrees = 0f, eyeDist = 100f)
        assertEquals(1.0f, straight.yawScaleX, 0.001f)
        assertEquals(0f, straight.yawShiftX, 0.001f)
        assertEquals(0f, straight.pitchShiftY, 0.001f)

        val turned = FaceFilterProcessor.computePerspectiveTransform(yawDegrees = 35f, pitchDegrees = -15f, eyeDist = 100f)
        assertTrue(turned.yawScaleX < 0.9f && turned.yawScaleX > 0.7f)
        assertTrue(turned.yawShiftX > 10f)
        assertTrue(turned.pitchShiftY > 3f)

        val frame1 = NormalizedFaceLandmarks(
            centerX = 0.5f, centerY = 0.5f, width = 0.4f, height = 0.5f,
            leftEyeX = 0.4f, leftEyeY = 0.42f, rightEyeX = 0.6f, rightEyeY = 0.42f,
            noseX = 0.5f, noseY = 0.52f, mouthX = 0.5f, mouthY = 0.64f,
            trackingId = 77,
            yawDegrees = 0f,
            smileProb = 0.1f,
            faceOvalContour = listOf(0.3f to 0.3f, 0.7f to 0.3f)
        )
        val frame2 = frame1.copy(
            yawDegrees = 20f,
            smileProb = 0.9f,
            faceOvalContour = listOf(0.4f to 0.4f, 0.8f to 0.4f)
        )

        FaceFilterProcessor.smoothFaces(listOf(frame1), nowMs = 1000L)
        val smoothed = FaceFilterProcessor.smoothFaces(listOf(frame2), nowMs = 1040L).single()

        assertTrue(smoothed.yawDegrees > 0f && smoothed.yawDegrees < 20f)
        assertTrue(smoothed.smileProb > 0.1f && smoothed.smileProb < 0.9f)
        assertEquals(2, smoothed.faceOvalContour.size)
        assertTrue(FaceFilterPreset.entries.any { it == FaceFilterPreset.CYBER_MESH })
        assertTrue(FaceFilterPreset.entries.any { it == FaceFilterPreset.BUTTERFLY_AURA })
        assertTrue(FaceFilterPreset.entries.any { it == FaceFilterPreset.FIRE_DRAGON })
    }
}
