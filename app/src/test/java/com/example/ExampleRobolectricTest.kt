package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AdCampaign
import com.example.data.model.AdminSettings
import com.example.data.model.UserProfile
import com.example.data.model.VideoPost
import com.example.data.model.Wallet
import com.example.earn.EarnLogic
import com.example.media.ApkExportHelper
import com.example.media.formatCompactCount
import com.example.ui.theme.AppThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("VYORA", appName)
        assertTrue(context.getString(R.string.firebase_ledger_title).contains("Firebase"))
        assertTrue(context.getString(R.string.firebase_auth_ready).contains("Firebase"))
        assertTrue(context.getString(R.string.sign_in_google).contains("Google"))
        assertTrue(context.getString(R.string.save_apk_button).contains("APK"))
        assertFalse(context.getString(R.string.firestore_database_id).isBlank())
    }

    @Test
    fun `arabic localization includes firebase auth ledger and apk strings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val arLocale = Locale.forLanguageTag("ar")
        val config = Configuration(context.resources.configuration).apply {
            setLocale(arLocale)
            setLayoutDirection(arLocale)
        }
        val arRes = context.createConfigurationContext(config).resources
        assertTrue(arRes.getString(R.string.firebase_ledger_title).contains("Firebase"))
        assertTrue(arRes.getString(R.string.firebase_auth_ready).contains("Firebase"))
        assertTrue(arRes.getString(R.string.sign_in_google).contains("جوجل"))
        assertTrue(arRes.getString(R.string.save_apk_button).contains("APK"))
    }

    @Test
    fun `apk export filename and compact counts use stable format`() {
        assertTrue(ApkExportHelper.defaultApkFileName().endsWith(".apk"))
        assertEquals("1.5M", formatCompactCount(1_500_000L))
        assertEquals("2.3K", formatCompactCount(2_300L))
        assertEquals("999", formatCompactCount(999L))
    }

    @Test
    fun `firestore models instantiate with expected defaults`() {
        val profile = UserProfile(userId = "usr-123", username = "vyora_star", followersCount = 42L)
        assertEquals("usr-123", profile.userId)
        assertEquals("vyora_star", profile.username)
        assertEquals(42L, profile.followersCount)
        assertFalse(profile.isPrivate)
        assertFalse(profile.isBanned)

        val video = VideoPost(
            id = "vid-99",
            userId = "usr-123",
            creatorUsername = "vyora_star",
            videoUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/video.mp4",
            viewsCount = 500L,
            likesCount = 25L
        )
        assertEquals("vid-99", video.id)
        assertEquals("active", video.status)
        assertEquals(500L, video.viewsCount)
        assertEquals(25L, video.likesCount)

        val wallet = Wallet(userId = "usr-123", points = 1200L, balanceUsd = 12.0)
        assertEquals(1200L, wallet.points)
        assertEquals(12.0, wallet.balanceUsd, 0.001)

        val settings = AdminSettings(id = "global")
        assertTrue(settings.watchWheelEnabled)
        assertEquals(30L, settings.watchWheelCycleSec)
        assertEquals(AdminSettings.DEFAULT_THEME_ID, settings.activeThemeId)
    }

    @Test
    fun `referral invite uri builder and extractor support https and custom scheme links`() {
        val defaultHttpsLink = EarnLogic.buildReferralInviteUri("vy12ab34")
        assertEquals(
            "https://github.com/albakal/Vyora-88/releases/download/Vyora_APK/VYORA.apk?vyora_ref=VY12AB34",
            defaultHttpsLink
        )
        assertEquals("VY12AB34", EarnLogic.extractReferralCodeFromUri(android.net.Uri.parse(defaultHttpsLink)))

        val customDownloadLink = EarnLogic.buildReferralInviteUri(
            code = "vy56cd78",
            fallbackDownloadUrl = "https://cdn.example.com/downloads/VYORA.apk"
        )
        assertEquals("https://cdn.example.com/downloads/VYORA.apk?vyora_ref=VY56CD78", customDownloadLink)
        assertEquals("VY56CD78", EarnLogic.extractReferralCodeFromUri(android.net.Uri.parse(customDownloadLink)))
        assertEquals("VY56CD78", EarnLogic.extractReferralCodeInput("Share link: $customDownloadLink"))
        assertEquals("VY56CD78", EarnLogic.extractReferralCodeInput("  vy56cd78 "))

        val schemeLink = EarnLogic.buildCustomSchemeInviteUri("vy998877")
        assertEquals("vyora://invite?ref=VY998877", schemeLink)
        assertEquals("VY998877", EarnLogic.extractReferralCodeFromUri(android.net.Uri.parse(schemeLink)))

        assertEquals("VY12AB34", EarnLogic.extractReferralCodeFromUri(android.net.Uri.parse("https://vyora.app/invite?ref=VY12AB34")))
        assertEquals("", EarnLogic.extractReferralCodeFromUri(android.net.Uri.parse("https://other.site/invite?ref=VY12AB34")))

        val workerInvite = EarnLogic.buildReferralInviteUri("vy12ab34", "https://vyora-b2-signer.example.workers.dev")
        assertEquals("https://vyora-b2-signer.example.workers.dev/invite?ref=VY12AB34", workerInvite)
        assertEquals("VY12AB34", EarnLogic.extractReferralCodeFromUri(android.net.Uri.parse(workerInvite)))
        assertEquals("VY778899", EarnLogic.extractReferralCodeFromClipboardText("vyora-invite:vy778899"))
        assertEquals("", EarnLogic.extractReferralCodeFromClipboardText("hello world"))

        val defaultSettings = AdminSettings(id = "global")
        assertEquals(AdminSettings.DEFAULT_APK_DOWNLOAD_URL, defaultSettings.resolvedApkDownloadUrl())
        val customSettings = AdminSettings(id = "global", apkDownloadUrl = "https://cdn.example.com/VYORA-v2.apk")
        assertEquals("https://cdn.example.com/VYORA-v2.apk", customSettings.resolvedApkDownloadUrl())
        val invalidSettings = AdminSettings(id = "global", apkDownloadUrl = "http://insecure.example.com/VYORA.apk")
        assertEquals(AdminSettings.DEFAULT_APK_DOWNLOAD_URL, invalidSettings.resolvedApkDownloadUrl())
    }

    @Test
    fun `comment reply fields live signaling ice codec and vyora watermark bitmap work properly`() {
        val reply = com.example.data.model.VideoComment(
            id = "c2",
            videoId = "v1",
            userId = "u2",
            username = "ali",
            text = "Nice!",
            parentCommentId = "c1",
            replyToUsername = "sara"
        )
        assertEquals("c1", reply.parentCommentId)
        assertEquals("sara", reply.replyToUsername)

        val ice = com.example.live.IceCandidatePayload(
            sdpMid = "0",
            sdpMLineIndex = 1,
            candidate = "candidate:123 1 udp 2122260223 10.0.0.1 50000 typ host"
        )
        val encoded = com.example.data.repository.LivePeerSignaling.encodeIce(ice)
        val decoded = com.example.data.repository.LivePeerSignaling.decodeIceList(listOf(encoded))
        assertEquals(1, decoded.size)
        assertEquals("0", decoded.first().sdpMid)
        assertEquals(1, decoded.first().sdpMLineIndex)
        assertEquals(ice.candidate, decoded.first().candidate)

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = com.example.media.VideoWatermarkDownloader.createVyoraWatermarkBitmap(ctx, "creator_1")
        assertTrue(bitmap.width > 100)
        assertTrue(bitmap.height > 40)
        bitmap.recycle()
    }

    @Test
    fun `user story ttl live split matrix studio rotation state and localized strings work`() {
        val now = 1_700_000_000_000L
        val activeStory = com.example.data.model.UserStory(
            id = "st-1",
            userId = "u1",
            username = "creator",
            expiresAtMs = now + com.example.data.model.UserStory.STORY_TTL_MS
        )
        assertFalse(activeStory.isExpired(now))
        assertTrue(activeStory.isExpired(now + com.example.data.model.UserStory.STORY_TTL_MS + 1L))

        val studioState = com.example.ui.StudioEditorUiState()
        assertEquals(0.72f, studioState.beautyIntensity, 0.001f)
        assertEquals(2.5f, studioState.secondsPerPhoto, 0.001f)
        assertFalse(studioState.isRenderingSlideshow)

        val portrait4 = com.example.ui.live.LiveSpeakerSplitLayout.computeRows(listOf("h", "c1", "c2", "c3"), isLandscapeOrWide = false)
        assertEquals(listOf(listOf("h", "c1"), listOf("c2", "c3")), portrait4)
        val portrait3 = com.example.ui.live.LiveSpeakerSplitLayout.computeRows(listOf("h", "c1", "c2"), isLandscapeOrWide = false)
        assertEquals(listOf(listOf("h"), listOf("c1", "c2")), portrait3)

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val tempBad = java.io.File(ctx.cacheDir, "tiny_bad.mp4").apply { writeBytes(ByteArray(32)) }
        assertFalse(com.example.media.VideoWatermarkDownloader.isValidExportedVideoFile(tempBad))
        tempBad.delete()

        assertFalse(ctx.getString(R.string.post_download_share_title).isBlank())
        assertFalse(ctx.getString(R.string.share_to_vyora_story).isBlank())
        assertFalse(ctx.getString(R.string.share_via_whatsapp).isBlank())
        assertFalse(ctx.getString(R.string.share_to_facebook_story).isBlank())

        val arLocale = Locale.forLanguageTag("ar")
        val arConfig = Configuration(ctx.resources.configuration).apply {
            setLocale(arLocale)
            setLayoutDirection(arLocale)
        }
        val arRes = ctx.createConfigurationContext(arConfig).resources
        assertTrue(arRes.getString(R.string.live_join_request_popup_title).contains("طلب"))
        assertTrue(arRes.getString(R.string.upload_in_progress_notice).contains("رفع"))
        assertTrue(arRes.getString(R.string.post_download_share_subtitle).contains("VIORA"))
    }

    @Test
    fun `theme catalog includes all 8 themes with distinct tokens and fallback`() {
        val expectedIds = listOf(
            "vyora_default",
            "ramadan",
            "eid_fitr",
            "eid_adha",
            "mawlid",
            "halloween",
            "christmas",
            "october_6"
        )
        assertEquals(expectedIds, AppThemeCatalog.presets.map { it.id })

        AppThemeCatalog.presets.forEach { preset ->
            assertFalse(preset.localizedName(isArabic = true).isBlank())
            assertFalse(preset.localizedName(isArabic = false).isBlank())
            assertFalse(preset.localizedDescription(isArabic = true).isBlank())
            assertFalse(preset.localizedDescription(isArabic = false).isBlank())
            assertFalse(preset.badgeEmoji.isBlank())
            assertEquals(preset.id, preset.darkTokens.themeId)
            assertEquals(preset.id, preset.lightTokens.themeId)
            assertTrue(preset.darkTokens.isDark)
            assertFalse(preset.lightTokens.isDark)
        }

        val defaultTokens = AppThemeCatalog.findById("vyora_default").darkTokens
        val ramadanTokens = AppThemeCatalog.findById("  RAMADAN ").darkTokens
        assertEquals("ramadan", ramadanTokens.themeId)
        assertNotEquals(defaultTokens.primary, ramadanTokens.primary)
        assertNotEquals(defaultTokens.background, ramadanTokens.background)

        assertEquals("vyora_default", AppThemeCatalog.findById("unknown_theme").id)
        assertEquals("vyora_default", AppThemeCatalog.findById(null).id)
    }

    @Test
    fun `ad campaign cta url normalization and localized strings work`() {
        assertEquals("https://vyora.app/dl", AdCampaign.normalizeCtaUrl("https://vyora.app/dl"))
        assertEquals("http://vyora.app/dl", AdCampaign.normalizeCtaUrl("http://vyora.app/dl"))
        assertEquals("https://vyora.app/dl", AdCampaign.normalizeCtaUrl("  vyora.app/dl  "))
        assertEquals("", AdCampaign.normalizeCtaUrl("javascript:alert(1)"))
        assertEquals("", AdCampaign.normalizeCtaUrl("file:///etc/passwd"))
        assertEquals("", AdCampaign.normalizeCtaUrl("intent://scan"))
        assertEquals("", AdCampaign.normalizeCtaUrl("   "))

        val ad = AdCampaign(id = "ad-1", ctaUrl = "play.google.com/store/apps/details?id=com.example")
        assertEquals("https://play.google.com/store/apps/details?id=com.example", ad.resolvedCtaUrl())

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Download Now", ctx.getString(R.string.ad_download_now_btn))
        assertEquals("Themes", ctx.getString(R.string.admin_themes_tab))

        val arLocale = Locale.forLanguageTag("ar")
        val arConfig = Configuration(ctx.resources.configuration).apply {
            setLocale(arLocale)
            setLayoutDirection(arLocale)
        }
        val arRes = ctx.createConfigurationContext(arConfig).resources
        assertEquals("تنزيل الآن", arRes.getString(R.string.ad_download_now_btn))
        assertEquals("السمات", arRes.getString(R.string.admin_themes_tab))
    }

    @Test
    fun `merged manifest opts out of deprecated adservices permissions while keeping admob app id`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val pm = ctx.packageManager
        val pkgInfo = pm.getPackageInfo(
            ctx.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse(perms.contains("android.permission.ACCESS_ADSERVICES_ATTRIBUTION"))
        assertFalse(perms.contains("android.permission.ACCESS_ADSERVICES_AD_ID"))
        assertFalse(perms.contains("android.permission.ACCESS_ADSERVICES_TOPICS"))

        val appInfo = pm.getApplicationInfo(
            ctx.packageName,
            android.content.pm.PackageManager.GET_META_DATA
        )
        assertEquals(
            com.example.ads.AdMobManager.ADMOB_APP_ID,
            appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID")
        )
    }
}
