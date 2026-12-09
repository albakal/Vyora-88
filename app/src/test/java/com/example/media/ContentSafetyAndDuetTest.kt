package com.example.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentSafetyAndDuetTest {

    @Test
    fun `computeAnatomicalRegions covers chest, groin, and buttocks for visible torso`() {
        val body = NormalizedPoseBody(
            leftShoulder = NormalizedPoseJoint(x = 0.62f, y = 0.28f, inFrameLikelihood = 0.95f),
            rightShoulder = NormalizedPoseJoint(x = 0.38f, y = 0.28f, inFrameLikelihood = 0.95f),
            leftHip = NormalizedPoseJoint(x = 0.58f, y = 0.58f, inFrameLikelihood = 0.92f),
            rightHip = NormalizedPoseJoint(x = 0.42f, y = 0.58f, inFrameLikelihood = 0.92f)
        )

        val regions = ContentSafetyPolicy.computeAnatomicalRegions(body)
        val kinds = regions.map { it.kind }.toSet()

        assertEquals(setOf(SafetyRegionKind.CHEST, SafetyRegionKind.GROIN, SafetyRegionKind.BUTTOCKS), kinds)
        val groin = regions.first { it.kind == SafetyRegionKind.GROIN }
        val buttocks = regions.first { it.kind == SafetyRegionKind.BUTTOCKS }
        assertTrue("Buttocks zone should cover fuller hip width than groin", buttocks.width > groin.width)
        assertTrue("Buttocks zone should extend slightly higher & lower around hips", buttocks.bottom >= groin.bottom)
    }

    @Test
    fun `evaluateRegions covers exposed skin but allows covered swimwear naturally`() {
        val body = NormalizedPoseBody(
            leftShoulder = NormalizedPoseJoint(0.6f, 0.25f, 0.9f),
            rightShoulder = NormalizedPoseJoint(0.4f, 0.25f, 0.9f),
            leftHip = NormalizedPoseJoint(0.58f, 0.56f, 0.9f),
            rightHip = NormalizedPoseJoint(0.42f, 0.56f, 0.9f)
        )
        val candidates = ContentSafetyPolicy.computeAnatomicalRegions(body)

        // Scenario A: Covered swimwear (distinct garment fabric present, low exposed skin inside zones)
        val swimwearEval = ContentSafetyPolicy.evaluateRegions(
            candidates = candidates,
            statsLookup = { RegionPixelStats(skinFraction = 0.22f, fabricFraction = 0.68f) },
            allowSwimwearMode = true
        )
        assertTrue("Swimwear should display naturally without shield overlay", swimwearEval.activeShields.isEmpty())
        assertEquals(3, swimwearEval.swimwearBypassCount)

        // Scenario B: Exposed sensitive skin inside anatomical zones -> shielded even when swimwear is allowed
        val exposedEval = ContentSafetyPolicy.evaluateRegions(
            candidates = candidates,
            statsLookup = { RegionPixelStats(skinFraction = 0.74f, fabricFraction = 0.08f) },
            allowSwimwearMode = true
        )
        assertEquals(3, exposedEval.activeShields.size)
        assertEquals(0, exposedEval.swimwearBypassCount)
    }

    @Test
    fun `mapTextureNormToViewportNorm preserves valid center-cropped region bounds`() {
        val chest = SafetyShieldRegion(SafetyRegionKind.CHEST, 0.35f, 0.30f, 0.65f, 0.48f)
        val mapped = ContentSafetyPolicy.mapTextureNormToViewportNorm(
            region = chest,
            textureWidth = 1080,
            textureHeight = 1920,
            viewportWidth = 1080,
            viewportHeight = 1920
        )
        assertNotNull(mapped)
        assertEquals(0.35f, mapped!!.left, 0.001f)
        assertEquals(0.65f, mapped.right, 0.001f)
    }

    @Test
    fun `duet layout math computes balanced side-by-side and top-bottom cells`() {
        val side = DuetLayoutMath.computeCellSpec(DuetLayoutMode.SIDE_BY_SIDE)
        assertEquals(360, side.cellWidth)
        assertEquals(1280, side.cellHeight)
        assertEquals(-0.5f, side.primaryAnchorX, 0.001f)
        assertEquals(0.5f, side.secondaryAnchorX, 0.001f)

        val topBottom = DuetLayoutMath.computeCellSpec(DuetLayoutMode.TOP_BOTTOM)
        assertEquals(720, topBottom.cellWidth)
        assertEquals(640, topBottom.cellHeight)
        assertEquals(0.5f, topBottom.primaryAnchorY, 0.001f)
        assertEquals(-0.5f, topBottom.secondaryAnchorY, 0.001f)
        assertFalse(DuetLayoutMode.fromKey("top_bottom") == DuetLayoutMode.SIDE_BY_SIDE)
    }
}
