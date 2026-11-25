package com.example

import com.example.data.model.AppNotification
import com.example.data.model.SupportMessage
import com.example.data.model.SupportTicket
import com.example.data.remote.SupportAiChatHelper
import com.example.media.BackgroundNotificationFilter
import com.example.security.AppCheckProviderMode
import com.example.security.resolveAppCheckProviderMode
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportAiAndNotificationTest {

    @Test
    fun prepareConversation_mergesConsecutiveSameRoles_andEndsWithModel() {
        val messages = listOf(
            SupportMessage(id = "m0", senderRole = "ai", text = "Welcome message", createdAt = Timestamp(100, 0)),
            SupportMessage(id = "m1", senderRole = "user", text = "First question", createdAt = Timestamp(200, 0)),
            SupportMessage(id = "m2", senderRole = "user", text = "Follow-up before AI", createdAt = Timestamp(210, 0)),
            SupportMessage(id = "m3", senderRole = "ai", text = "AI answer 1", createdAt = Timestamp(300, 0)),
            SupportMessage(id = "m4", senderRole = "user", text = "Trailing prior user turn", createdAt = Timestamp(400, 0)),
            SupportMessage(id = "m5", senderRole = "user", text = "Latest message", createdAt = Timestamp(500, 0))
        )

        val prepared = SupportAiChatHelper.prepareConversation(
            messages = messages,
            excludeMessageId = "m5",
            contextPrefix = "Ticket subject: Wallet\n",
            latestUserText = "Latest message"
        )

        assertEquals(2, prepared.historyTurns.size)
        assertEquals("user" to "First question\nFollow-up before AI", prepared.historyTurns[0])
        assertEquals("model" to "AI answer 1", prepared.historyTurns[1])
        assertTrue(prepared.outgoingMessage.contains("Previous user message: Trailing prior user turn"))
        assertTrue(prepared.outgoingMessage.endsWith("User message: Latest message"))
    }

    @Test
    fun prepareConversation_onlyUserHistory_foldsIntoSingleOutgoingMessage() {
        val messages = listOf(
            SupportMessage(id = "m1", senderRole = "user", text = "Previous unacknowledged", createdAt = Timestamp(100, 0)),
            SupportMessage(id = "m2", senderRole = "user", text = "New attempt", createdAt = Timestamp(200, 0))
        )

        val prepared = SupportAiChatHelper.prepareConversation(
            messages = messages,
            excludeMessageId = "m2",
            contextPrefix = "Ticket subject: Ads\n",
            latestUserText = "New attempt"
        )

        assertTrue(prepared.historyTurns.isEmpty())
        assertTrue(prepared.outgoingMessage.contains("Previous unacknowledged"))
        assertTrue(prepared.outgoingMessage.contains("New attempt"))
    }

    @Test
    fun backgroundFilter_deliversMissedUnreadAfterOfflineReconnect_andDeduplicatesRepeats() {
        val lastNotifiedMs = 1_700_000_000_000L
        val nowMs = lastNotifiedMs + 3_600_000L

        val oldEvicted = AppNotification(
            id = "n_old",
            type = "like",
            isRead = false,
            createdAt = Timestamp((lastNotifiedMs - 3_600_000L) / 1000L, 0)
        )
        val alreadyNotified = AppNotification(
            id = "n_seen",
            type = "message",
            isRead = false,
            createdAt = Timestamp((lastNotifiedMs + 10_000L) / 1000L, 0)
        )
        val alreadyRead = AppNotification(
            id = "n_read",
            type = "follow",
            isRead = true,
            createdAt = Timestamp((lastNotifiedMs + 20_000L) / 1000L, 0)
        )
        val missedWhileOffline = AppNotification(
            id = "n_new",
            type = "message",
            isRead = false,
            message = "Salam!",
            createdAt = Timestamp((lastNotifiedMs + 120_000L) / 1000L, 0)
        )

        val firstPass = BackgroundNotificationFilter.selectPendingNotifications(
            notifications = listOf(oldEvicted, alreadyNotified, alreadyRead, missedWhileOffline),
            supportTickets = emptyList(),
            alreadyNotifiedIds = setOf("n_seen"),
            lastNotifiedEpochMs = lastNotifiedMs,
            nowMs = nowMs
        )

        assertEquals(listOf("n_new"), firstPass.notificationsToShow.map { it.id })
        assertTrue("n_new" in firstPass.allScannedIds)

        val secondPass = BackgroundNotificationFilter.selectPendingNotifications(
            notifications = listOf(oldEvicted, alreadyNotified, alreadyRead, missedWhileOffline),
            supportTickets = emptyList(),
            alreadyNotifiedIds = setOf("n_seen") + firstPass.allScannedIds,
            lastNotifiedEpochMs = firstPass.latestEpochMs,
            nowMs = nowMs + 60_000L
        )

        assertTrue(secondPass.notificationsToShow.isEmpty())
    }

    @Test
    fun backgroundFilter_firstRunUses24hWindow_andSurfacesSupportReplies() {
        val nowMs = 1_700_100_000_000L
        val staleNotif = AppNotification(
            id = "n_stale",
            type = "like",
            isRead = false,
            createdAt = Timestamp((nowMs - BackgroundNotificationFilter.DEFAULT_INITIAL_LOOKBACK_MS - 60_000L) / 1000L, 0)
        )
        val recentNotif = AppNotification(
            id = "n_recent",
            type = "video",
            isRead = false,
            createdAt = Timestamp((nowMs - 300_000L) / 1000L, 0)
        )
        val userWaitingTicket = SupportTicket(
            id = "t_user",
            subject = "Pending",
            status = "open",
            lastSenderRole = "user",
            lastMessage = "Still waiting",
            updatedAt = Timestamp((nowMs - 60_000L) / 1000L, 0)
        )
        val modReplyTicket = SupportTicket(
            id = "t_mod",
            subject = "Wallet",
            status = "human_active",
            lastSenderRole = "moderator",
            lastMessage = "Approved your request",
            updatedAt = Timestamp((nowMs - 120_000L) / 1000L, 0)
        )
        val resolvedTicket = SupportTicket(
            id = "t_done",
            subject = "Closed",
            status = "resolved",
            lastSenderRole = "ai",
            lastMessage = "Done",
            updatedAt = Timestamp((nowMs - 120_000L) / 1000L, 0)
        )

        val selection = BackgroundNotificationFilter.selectPendingNotifications(
            notifications = listOf(staleNotif, recentNotif),
            supportTickets = listOf(userWaitingTicket, modReplyTicket, resolvedTicket),
            alreadyNotifiedIds = emptySet(),
            lastNotifiedEpochMs = 0L,
            nowMs = nowMs
        )

        assertEquals(listOf("n_recent"), selection.notificationsToShow.map { it.id })
        assertEquals(listOf("t_mod"), selection.supportRepliesToShow.map { it.id })
        assertFalse(selection.supportDedupeKeys.isEmpty())
    }

    @Test
    fun resolveAppCheckProviderMode_usesRecaptchaOnSideloadedDebugPhoneWithoutInjectedToken() {
        assertEquals(
            AppCheckProviderMode.RECAPTCHA,
            resolveAppCheckProviderMode(
                isDebugBuild = true,
                intentDebugToken = null,
                hasTrustedSavedDebugToken = false
            )
        )
        assertEquals(
            AppCheckProviderMode.DEBUG_FROM_INTENT,
            resolveAppCheckProviderMode(
                isDebugBuild = true,
                intentDebugToken = "test-harness-uuid",
                hasTrustedSavedDebugToken = false
            )
        )
        assertEquals(
            AppCheckProviderMode.DEBUG_FROM_TRUSTED_SAVED,
            resolveAppCheckProviderMode(
                isDebugBuild = true,
                intentDebugToken = null,
                hasTrustedSavedDebugToken = true
            )
        )
        assertEquals(
            AppCheckProviderMode.RECAPTCHA,
            resolveAppCheckProviderMode(
                isDebugBuild = false,
                intentDebugToken = "ignored-in-release",
                hasTrustedSavedDebugToken = true
            )
        )
    }
}
