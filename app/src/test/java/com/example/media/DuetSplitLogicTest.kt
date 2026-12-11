package com.example.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuetSplitLogicTest {

    @Test
    fun normalize_mergesAdjacentPlayAndFreezeSegmentsAndClampsToTargetDuration() {
        val raw = listOf(
            DuetGuestTimelineEvent.Play(0L, 1_500L),
            DuetGuestTimelineEvent.Play(1_520L, 3_000L),
            DuetGuestTimelineEvent.Freeze(frameMs = 3_000L, durationMs = 1_200L),
            DuetGuestTimelineEvent.Freeze(frameMs = 3_050L, durationMs = 800L),
            DuetGuestTimelineEvent.Play(3_000L, 5_000L)
        )

        val normalized = DuetTimelinePlanner.normalize(
            rawEvents = raw,
            targetDurationMs = 7_000L,
            sourceDurationMs = 12_000L
        )

        assertEquals(3, normalized.size)
        val first = normalized[0] as DuetGuestTimelineEvent.Play
        assertEquals(0L, first.startMs)
        assertEquals(3_000L, first.endMs)

        val freeze = normalized[1] as DuetGuestTimelineEvent.Freeze
        assertEquals(3_000L, freeze.frameMs)
        assertEquals(2_000L, freeze.durationMs)

        val tail = normalized[2] as DuetGuestTimelineEvent.Play
        assertEquals(3_000L, tail.startMs)
        assertEquals(5_000L, tail.endMs)

        assertEquals(7_000L, normalized.sumOf { it.durationMs })
        assertTrue(DuetTimelinePlanner.hasFreezeOrCustomSeek(normalized))
    }

    @Test
    fun normalize_dropsTinyGlitchesAndExtendsFreezeWhenShort() {
        val raw = listOf(
            DuetGuestTimelineEvent.Play(0L, 2_000L),
            DuetGuestTimelineEvent.Freeze(frameMs = 2_000L, durationMs = 40L),
            DuetGuestTimelineEvent.Freeze(frameMs = 2_000L, durationMs = 1_000L)
        )

        val normalized = DuetTimelinePlanner.normalize(
            rawEvents = raw,
            targetDurationMs = 4_000L,
            sourceDurationMs = 10_000L
        )

        assertEquals(2, normalized.size)
        val freeze = normalized[1] as DuetGuestTimelineEvent.Freeze
        assertEquals(2_000L, freeze.durationMs)
        assertEquals(4_000L, normalized.sumOf { it.durationMs })
    }

    @Test
    fun hasFreezeOrCustomSeek_detectsStraightFromZeroSinglePlayAsSimple() {
        val simple = listOf(DuetGuestTimelineEvent.Play(0L, 5_000L))
        assertFalse(DuetTimelinePlanner.hasFreezeOrCustomSeek(simple))

        val customSeek = listOf(DuetGuestTimelineEvent.Play(2_400L, 7_400L))
        assertTrue(DuetTimelinePlanner.hasFreezeOrCustomSeek(customSeek))
    }
}
