package com.example

import com.example.data.model.VyoraPrivateChat
import com.example.data.model.VyoraRankConfig
import com.example.data.model.VyoraRankDefaults
import com.example.media.VyoraChatSoundPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VyoraChatRankAndSeparationTest {

    @Test
    fun rankNormalizationAndDefaultPermissionsFollowOneToTwentyScale() {
        assertEquals(1, VyoraRankDefaults.normalizeRank(0))
        assertEquals(1, VyoraRankDefaults.normalizeRank(-5))
        assertEquals(12, VyoraRankDefaults.normalizeRank(12))
        assertEquals(20, VyoraRankDefaults.normalizeRank(99))

        val defaults = VyoraRankDefaults.defaultConfigs()
        assertEquals(20, defaults.size)

        val rank5 = VyoraRankDefaults.resolvePermissions(5, defaults)
        assertFalse(rank5.canChangePseudonym)
        assertFalse(rank5.canChangeAvatar)
        assertTrue(rank5.canSendPrivateChat)

        val rank8 = VyoraRankDefaults.resolvePermissions(8, defaults)
        assertTrue(rank8.canChangePseudonym)
        assertFalse(rank8.canChangeAvatar)

        val rank10 = VyoraRankDefaults.resolvePermissions(10, defaults)
        assertTrue(rank10.canChangePseudonym)
        assertTrue(rank10.canChangeAvatar)
    }

    @Test
    fun adminRankConfigRoundtripPreservesCustomTitlesAndPermissions() {
        val custom = VyoraRankDefaults.defaultConfigs().map { cfg ->
            when (cfg.rank) {
                3 -> cfg.copy(titleAr = "مميز 3", canChangePseudonym = true)
                15 -> cfg.copy(canChangeAvatar = false, canEnterVipRooms = true)
                else -> cfg
            }
        }
        val payload = VyoraRankDefaults.toFirestorePayload(custom, updatedBy = "admin_1")
        val parsed = VyoraRankDefaults.parseFromFirestoreMap(payload)

        assertEquals(20, parsed.size)
        assertEquals("مميز 3", parsed.first { it.rank == 3 }.titleAr)
        assertTrue(parsed.first { it.rank == 3 }.canChangePseudonym)
        assertFalse(parsed.first { it.rank == 15 }.canChangeAvatar)
        assertEquals(3, VyoraRankDefaults.firstUnlockRankForPseudonym(parsed))
        assertEquals(10, VyoraRankDefaults.firstUnlockRankForAvatar(parsed))
    }

    @Test
    fun isolatedVyoraPrivateUnreadAndClearTimestampFilterCorrectly() {
        val chats = listOf(
            VyoraPrivateChat(
                id = "me_alice",
                participantIds = listOf("me", "alice"),
                unreadCounts = mapOf("me" to 3L, "alice" to 0L)
            ),
            VyoraPrivateChat(
                id = "me_bob",
                participantIds = listOf("me", "bob"),
                unreadCounts = mapOf("me" to 2L, "bob" to 1L)
            ),
            VyoraPrivateChat(
                id = "me_blocked",
                participantIds = listOf("me", "blocked_u"),
                unreadCounts = mapOf("me" to 9L)
            )
        )
        val unread = VyoraRankDefaults.computeVyoraPrivateUnreadCount(
            chats = chats,
            currentUserId = "me",
            blockedIds = setOf("blocked_u")
        )
        assertEquals(5, unread)

        assertTrue(VyoraRankDefaults.isMessageVisibleAfterClear(1000L, 0L))
        assertFalse(VyoraRankDefaults.isMessageVisibleAfterClear(1000L, 1000L))
        assertFalse(VyoraRankDefaults.isMessageVisibleAfterClear(900L, 1000L))
        assertTrue(VyoraRankDefaults.isMessageVisibleAfterClear(1001L, 1000L))
    }

    @Test
    fun vyoraChatTickCooldownAndDeduplicationPreventSpammingSound() {
        val played = setOf("msg_1", "msg_2")
        // Duplicate ID rejected even after cooldown
        assertFalse(
            VyoraChatSoundPlayer.shouldPlayTick(
                messageId = "msg_1",
                soundEnabled = true,
                nowMs = 5000L,
                lastTickAtMs = 1000L,
                alreadyPlayedIds = played
            )
        )
        // New message within 700ms cooldown rejected
        assertFalse(
            VyoraChatSoundPlayer.shouldPlayTick(
                messageId = "msg_3",
                soundEnabled = true,
                nowMs = 1400L,
                lastTickAtMs = 1000L,
                alreadyPlayedIds = played
            )
        )
        // Disabled setting rejected
        assertFalse(
            VyoraChatSoundPlayer.shouldPlayTick(
                messageId = "msg_3",
                soundEnabled = false,
                nowMs = 5000L,
                lastTickAtMs = 1000L,
                alreadyPlayedIds = played
            )
        )
        // New message after cooldown passes
        assertTrue(
            VyoraChatSoundPlayer.shouldPlayTick(
                messageId = "msg_3",
                soundEnabled = true,
                nowMs = 2000L,
                lastTickAtMs = 1000L,
                alreadyPlayedIds = played
            )
        )
    }

    @Test
    fun vyoraChatProfileAndCloudProfilePreserveCountryAndRank() {
        val cloudProfile = com.example.data.model.VyoraChatUserProfile(
            id = "u_123",
            userId = "u_123",
            name = "سارة",
            pseudonym = "زهرة فيورا",
            birthdate = "1998-05-12",
            age = 27,
            country = "مصر",
            rank = 14
        )
        assertEquals("مصر", cloudProfile.country)
        assertEquals(27, cloudProfile.age)
        assertEquals(14, cloudProfile.rank)
        assertEquals("u_123", cloudProfile.resolvedUserId())

        val localProfile = com.example.ui.messages.VyoraChatProfile(
            name = cloudProfile.name,
            pseudonym = cloudProfile.pseudonym,
            birthdate = cloudProfile.birthdate,
            age = cloudProfile.age,
            country = cloudProfile.country,
            isRegistered = true,
            vyoraRank = cloudProfile.rank
        )
        assertEquals("مصر", localProfile.country)
        assertEquals("زهرة فيورا", localProfile.pseudonym)
        assertTrue(localProfile.isRegistered)
    }
}
