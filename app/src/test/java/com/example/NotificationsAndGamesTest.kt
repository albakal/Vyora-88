package com.example

import com.example.data.model.LiveStream
import com.example.data.repository.NotificationRepository
import com.example.media.LocalNotificationHelper
import com.example.ui.components.InteractiveGameLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationsAndGamesTest {

    @Test
    fun notificationIds_sortNewestFirstLexicographicallyAndMatchFirestoreIdRegex() {
        val olderId = NotificationRepository.newNotificationId(1_700_000_000_000L)
        val newerId = NotificationRepository.newNotificationId(1_700_000_500_000L)

        val validIdRegex = Regex("^[a-zA-Z0-9_\\-]+$")
        assertTrue(validIdRegex.matches(olderId))
        assertTrue(validIdRegex.matches(newerId))
        assertTrue(
            "Newer notification ID should sort before older ID so .limit(50) keeps newest alerts",
            newerId < olderId
        )
    }

    @Test
    fun starCatcherLogic_awardsComboPointsAndResetsOnBomb() {
        val (d1, c1) = InteractiveGameLogic.resolveStarCatcherDelta(isBomb = false, isGem = false, currentCombo = 0)
        assertEquals(10, d1)
        assertEquals(1, c1)

        val (d2, c2) = InteractiveGameLogic.resolveStarCatcherDelta(isBomb = false, isGem = true, currentCombo = c1)
        assertEquals(27, d2)
        assertEquals(2, c2)

        val (bombDelta, bombCombo) = InteractiveGameLogic.resolveStarCatcherDelta(isBomb = true, isGem = false, currentCombo = c2)
        assertEquals(-15, bombDelta)
        assertEquals(0, bombCombo)
    }

    @Test
    fun challengeWheelAndNeonPopLogic_workDeterministically() {
        val idx0 = InteractiveGameLogic.selectChallengeIndex(0f, 8)
        assertTrue(idx0 in 0 until 8)
        assertEquals(InteractiveGameLogic.challengesAr.size, InteractiveGameLogic.challengesEn.size)

        val (popDelta, popCombo) = InteractiveGameLogic.resolveNeonPopDelta(isBonusOrb = true, currentCombo = 2)
        assertEquals(31, popDelta)
        assertEquals(3, popCombo)
    }

    @Test
    fun liveStreamModel_andNotificationConstants_areProperlyDefined() {
        val stream = LiveStream(id = "s1", hostId = "h1", kickedUserIds = listOf("u2"))
        assertEquals(listOf("u2"), stream.kickedUserIds)
        assertEquals("extra_notif_type", LocalNotificationHelper.EXTRA_NOTIF_TYPE)
        assertEquals("extra_target_id", LocalNotificationHelper.EXTRA_TARGET_ID)
        assertEquals("extra_actor_id", LocalNotificationHelper.EXTRA_ACTOR_ID)
    }
}
