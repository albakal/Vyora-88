package com.example

import com.example.data.model.BattleTapBatcher
import com.example.data.model.LiveBattle
import com.example.data.model.LiveStream
import com.example.data.model.formatVideoDurationMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PkBattleAndVideoControlsTest {

    @Test
    fun liveBattle_countdownAndAutoWinnerSettlementWorkAccurately() {
        val startedAt = 1_000_000L
        val activeBattle = LiveBattle(
            id = "b1",
            streamId = "stream_1",
            host1Id = "u1",
            host1Username = "ahmad",
            host2Id = "u2",
            host2Username = "omar",
            score1 = 350L,
            score2 = 240L,
            taps1 = 50L,
            taps2 = 40L,
            giftsScore1 = 300L,
            giftsScore2 = 200L,
            durationSec = 180L,
            remainingSec = 180L,
            status = "active",
            startedAtMs = startedAt
        )

        // Halfway through 180s battle -> 90s remaining
        assertEquals(90L, activeBattle.effectiveRemainingSec(startedAt + 90_000L))
        assertFalse(activeBattle.isTimeUp(startedAt + 90_000L))
        assertFalse(activeBattle.isEnded(startedAt + 90_000L))

        // At 180s elapsed -> 0s remaining, time is up, winner resolves to host1 ("u1")
        assertEquals(0L, activeBattle.effectiveRemainingSec(startedAt + 180_000L))
        assertTrue(activeBattle.isTimeUp(startedAt + 180_000L))
        assertTrue(activeBattle.isEnded(startedAt + 180_000L))
        assertEquals("u1", activeBattle.resolvedWinnerId())
        assertFalse(activeBattle.isDraw())

        // Host 2 ahead -> winner resolves to host2
        val host2Leading = activeBattle.copy(score2 = 500L)
        assertEquals("u2", host2Leading.resolvedWinnerId())
        assertFalse(host2Leading.isDraw())

        // Equal scores -> DRAW_WINNER_ID
        val tied = activeBattle.copy(score1 = 420L, score2 = 420L)
        assertEquals(LiveBattle.DRAW_WINNER_ID, tied.resolvedWinnerId())
        assertTrue(tied.isDraw())

        // Ended status always returns 0 remaining seconds
        val endedBattle = activeBattle.copy(status = "result", winnerId = "u1")
        assertEquals(0L, endedBattle.effectiveRemainingSec(startedAt + 5_000L))
        assertFalse(endedBattle.isTimeUp(startedAt + 5_000L))
        assertTrue(endedBattle.isEnded(startedAt + 5_000L))
    }

    @Test
    fun liveStream_resolvedBattleStreamIdPrefersSharedPkStream() {
        val soloOrStageStream = LiveStream(id = "s_local", hostId = "u1", activePkStreamId = "")
        assertEquals("s_local", soloOrStageStream.resolvedBattleStreamId())

        val linkedPkStream = LiveStream(id = "s_host2", hostId = "u2", activePkStreamId = "s_host1")
        assertEquals("s_host1", linkedPkStream.resolvedBattleStreamId())
    }

    @Test
    fun battleTapBatcher_debouncesDuplicateBounceAndDrainsBoundedAtomically() {
        val batcher = BattleTapBatcher(minTapGapMs = 35L, maxBatchSize = 50)

        // Rapid taps 10ms apart are debounced; >=35ms apart are accepted
        assertTrue(batcher.recordTap(isHost1 = true, nowMs = 1_000L))
        assertFalse(batcher.recordTap(isHost1 = true, nowMs = 1_010L)) // ignored duplicate bounce
        assertFalse(batcher.recordTap(isHost1 = false, nowMs = 1_025L)) // still <35ms since last tap
        assertTrue(batcher.recordTap(isHost1 = true, nowMs = 1_040L))
        assertTrue(batcher.recordTap(isHost1 = false, nowMs = 1_080L))

        assertEquals(2L, batcher.pendingTotal(isHost1 = true))
        assertEquals(1L, batcher.pendingTotal(isHost1 = false))

        // Atomically drains without double-counting on subsequent calls
        assertEquals(2L, batcher.drainBatch(isHost1 = true))
        assertEquals(0L, batcher.drainBatch(isHost1 = true))
        assertEquals(1L, batcher.drainBatch(isHost1 = false))
        assertEquals(0L, batcher.drainBatch(isHost1 = false))

        // Stress test: 75 valid taps get drained as bounded 50 + 25 chunks
        var now = 2_000L
        repeat(75) {
            now += 40L
            assertTrue(batcher.recordTap(isHost1 = true, nowMs = now))
        }
        assertEquals(75L, batcher.pendingTotal(isHost1 = true))
        assertEquals(50L, batcher.drainBatch(isHost1 = true))
        assertEquals(25L, batcher.drainBatch(isHost1 = true))
        assertEquals(0L, batcher.pendingTotal(isHost1 = true))

        batcher.recordTap(isHost1 = false, nowMs = now + 50L)
        batcher.reset()
        assertEquals(0L, batcher.pendingTotal(isHost1 = false))
    }

    @Test
    fun formatVideoDurationMs_formatsShortMediumAndHourTimestamps() {
        assertEquals("00:00", formatVideoDurationMs(0L))
        assertEquals("00:00", formatVideoDurationMs(-500L))
        assertEquals("00:45", formatVideoDurationMs(45_200L))
        assertEquals("03:05", formatVideoDurationMs(185_000L))
        assertEquals("1:02:05", formatVideoDurationMs(3_725_000L))
    }

    @Test
    fun liveLikeTapBatcher_isolatesStreamsDebouncesAndDrainsBounded() {
        val batcher = com.example.data.model.LiveLikeTapBatcher(minTapGapMs = 35L, maxBatchSize = 50)
        assertFalse(batcher.recordTap("", nowMs = 1_000L))

        assertTrue(batcher.recordTap("s1", nowMs = 1_000L))
        assertFalse(batcher.recordTap("s1", nowMs = 1_015L)) // debounced
        assertTrue(batcher.recordTap("s2", nowMs = 1_015L))  // independent stream
        assertTrue(batcher.recordTap("s1", nowMs = 1_050L))

        assertEquals(2L, batcher.pendingTotal("s1"))
        assertEquals(1L, batcher.pendingTotal("s2"))

        assertEquals(2L, batcher.drainBatch("s1"))
        assertEquals(0L, batcher.drainBatch("s1"))
        assertEquals(1L, batcher.drainBatch("s2"))

        var now = 2_000L
        repeat(65) {
            now += 40L
            assertTrue(batcher.recordTap("s1", nowMs = now))
        }
        assertEquals(65L, batcher.pendingTotal("s1"))
        assertEquals(50L, batcher.drainBatch("s1"))
        assertEquals(15L, batcher.drainBatch("s1"))
        assertEquals(0L, batcher.pendingTotal("s1"))
    }

    @Test
    fun formatCompactLiveLikes_formatsCompactCounts() {
        assertEquals("0", com.example.data.model.formatCompactLiveLikes(-5L))
        assertEquals("0", com.example.data.model.formatCompactLiveLikes(0L))
        assertEquals("999", com.example.data.model.formatCompactLiveLikes(999L))
        assertEquals("1K", com.example.data.model.formatCompactLiveLikes(1_000L))
        assertEquals("1.2K", com.example.data.model.formatCompactLiveLikes(1_250L))
        assertEquals("10K", com.example.data.model.formatCompactLiveLikes(10_050L))
        assertEquals("1.5M", com.example.data.model.formatCompactLiveLikes(1_520_000L))
    }
}
