package com.example

import com.example.data.model.AdminSettings
import com.example.data.model.AppNotification
import com.example.data.model.SupportTicket
import com.example.data.remote.SupportLibraryDefaults
import com.example.data.remote.SupportLibraryMatcher
import com.example.data.remote.WhatsappPrivacyHelper
import com.example.media.BackgroundNotificationFilter
import com.example.security.APPCHECK_CONFIG_EPOCH
import com.example.security.AppCheckProviderMode
import com.example.security.FIREBASE_APPCHECK_DUMMY_TOKEN
import com.example.security.formatAppCheckFailureMessage
import com.example.security.formatAppCheckServerRejectionMessage
import com.example.security.isAppCheckTokenError
import com.example.security.isUsableAppCheckToken
import com.example.security.resolveAppCheckProviderMode
import com.example.security.shouldResetAppCheckCache
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SupportAiAndNotificationTest {

    @Test
    fun supportLibraryMatcher_matchesArabicAndEnglishInquiries_andFlagsOutOfLibraryForWhatsapp() {
        val arabicMatch = SupportLibraryMatcher.matchInquiry(
            query = "كيف اشحن رصيد المحفظة والنقاط عبر فودافون كاش؟",
            faqs = SupportLibraryDefaults.items
        )
        assertNotNull(arabicMatch.matchedFaq)
        assertEquals("faq_wallet_topup", arabicMatch.matchedFaq?.id)
        assertFalse(arabicMatch.whatsappHandoffSuggested)
        assertTrue(arabicMatch.score >= 0.28)

        val englishMatch = SupportLibraryMatcher.matchInquiry(
            query = "How do I join an agency and track commissions?",
            faqs = SupportLibraryDefaults.items
        )
        assertNotNull(englishMatch.matchedFaq)
        assertEquals("faq_agencies", englishMatch.matchedFaq?.id)
        assertFalse(englishMatch.whatsappHandoffSuggested)

        val outOfLibrary = SupportLibraryMatcher.matchInquiry(
            query = "لدي مشكلة تعاقدية مخصصة مع شركة إعلانات خارجية وأحتاج مراجعة العقد المرفق",
            faqs = SupportLibraryDefaults.items
        )
        assertNull(outOfLibrary.matchedFaq)
        assertTrue(outOfLibrary.whatsappHandoffSuggested)
    }

    @Test
    fun whatsappPrivacyHelper_masksRawPhoneNumber_andPrefersWorkerProxyRoute() {
        val rawPhone = "+20 100 123 4567"
        val masked = WhatsappPrivacyHelper.maskTargetLabel(rawPhone)
        assertTrue(masked.contains("67"))
        assertFalse(masked.contains("10012345"))

        val obfuscated = WhatsappPrivacyHelper.obfuscateToken(rawPhone)
        assertTrue(obfuscated.startsWith("vw1:"))
        assertFalse(obfuscated.contains("201001234567"))
        val decoded = WhatsappPrivacyHelper.decodeObfuscatedTarget(obfuscated)
        assertEquals("phone", decoded?.type)
        assertEquals("201001234567", decoded?.normalizedValue)

        val workerSettings = AdminSettings(
            id = "global",
            whatsappHandoffEnabled = true,
            whatsappWorkerConfigured = true,
            paymentGatewayWorkerBaseUrl = "https://vyora-worker.example.workers.dev",
            whatsappProtectedRouteToken = obfuscated
        )
        val proxyUrl = WhatsappPrivacyHelper.buildProtectedHandoffUrl(
            settings = workerSettings,
            ticketId = "tkt_123",
            username = "creator_ar",
            topic = "استفسار خارج المكتبة"
        )
        assertNotNull(proxyUrl)
        assertTrue(proxyUrl!!.startsWith("https://vyora-worker.example.workers.dev/v1/support/whatsapp"))
        assertFalse(proxyUrl.contains("201001234567"))

        val messageLink = "https://wa.me/message/ABC123XYZ"
        assertEquals("WhatsApp Official Channel ✓", WhatsappPrivacyHelper.maskTargetLabel(messageLink))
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
    fun backgroundFilter_firstRunUses24hWindow_andSurfacesLibraryAndModeratorReplies() {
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
        val libraryReplyTicket = SupportTicket(
            id = "t_lib",
            subject = "Top up",
            status = "library_replied",
            lastSenderRole = "library",
            lastMessage = "Matched community reply",
            updatedAt = Timestamp((nowMs - 90_000L) / 1000L, 0)
        )
        val resolvedTicket = SupportTicket(
            id = "t_done",
            subject = "Closed",
            status = "resolved",
            lastSenderRole = "library",
            lastMessage = "Done",
            updatedAt = Timestamp((nowMs - 120_000L) / 1000L, 0)
        )

        val selection = BackgroundNotificationFilter.selectPendingNotifications(
            notifications = listOf(staleNotif, recentNotif),
            supportTickets = listOf(userWaitingTicket, modReplyTicket, libraryReplyTicket, resolvedTicket),
            alreadyNotifiedIds = emptySet(),
            lastNotifiedEpochMs = 0L,
            nowMs = nowMs
        )

        assertEquals(listOf("n_recent"), selection.notificationsToShow.map { it.id })
        assertEquals(setOf("t_mod", "t_lib"), selection.supportRepliesToShow.map { it.id }.toSet())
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

    @Test
    fun appCheckCacheReset_detectsProviderEpochSiteKeyAndVersionChanges() {
        assertFalse(
            shouldResetAppCheckCache(
                storedEpoch = APPCHECK_CONFIG_EPOCH,
                storedMode = AppCheckProviderMode.RECAPTCHA.name,
                storedSiteKey = "site-123",
                storedVersionCode = 3,
                currentEpoch = APPCHECK_CONFIG_EPOCH,
                currentMode = AppCheckProviderMode.RECAPTCHA,
                currentSiteKey = "site-123",
                currentVersionCode = 3,
                hasNewIntentToken = false
            )
        )
        assertTrue(
            shouldResetAppCheckCache(
                storedEpoch = 2,
                storedMode = AppCheckProviderMode.RECAPTCHA.name,
                storedSiteKey = "site-123",
                storedVersionCode = 3,
                currentEpoch = APPCHECK_CONFIG_EPOCH,
                currentMode = AppCheckProviderMode.RECAPTCHA,
                currentSiteKey = "site-123",
                currentVersionCode = 3,
                hasNewIntentToken = false
            )
        )
        assertTrue(
            shouldResetAppCheckCache(
                storedEpoch = APPCHECK_CONFIG_EPOCH,
                storedMode = AppCheckProviderMode.DEBUG_FROM_INTENT.name,
                storedSiteKey = "",
                storedVersionCode = 2,
                currentEpoch = APPCHECK_CONFIG_EPOCH,
                currentMode = AppCheckProviderMode.RECAPTCHA,
                currentSiteKey = "site-123",
                currentVersionCode = 3,
                hasNewIntentToken = false
            )
        )
    }

    @Test
    fun appCheckTokenValidation_rejectsDummyPlaceholderAndIdentifiesErrors() {
        assertFalse(isUsableAppCheckToken(null))
        assertFalse(isUsableAppCheckToken("   "))
        assertFalse(isUsableAppCheckToken(FIREBASE_APPCHECK_DUMMY_TOKEN))
        assertTrue(isUsableAppCheckToken("eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.valid_token_payload"))

        assertTrue(isAppCheckTokenError("Firebase App Check token is invalid."))
        assertTrue(isAppCheckTokenError("Recaptcha client initialization failed"))
        assertFalse(isAppCheckTokenError("SocketTimeoutException"))

        assertTrue(formatAppCheckFailureMessage(IllegalStateException("403")).contains("403"))
        assertTrue(formatAppCheckServerRejectionMessage("Firebase App Check token is invalid").contains("App Check"))
    }
}
