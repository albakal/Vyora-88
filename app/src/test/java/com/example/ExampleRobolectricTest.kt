package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AdCampaign
import com.example.data.model.AdminSettings
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelAdMediaType
import com.example.data.model.ChannelAdPlacement
import com.example.data.model.ChannelBroadcastMode
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelNewsItem
import com.example.data.model.ChannelProgram
import com.example.data.model.ChannelRevenueCalculator
import com.example.data.model.ChannelSubscription
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.LiveStream
import com.example.data.model.QuranRadioDefaults
import com.example.data.model.UserProfile
import com.example.data.model.VideoPost
import com.example.data.model.VyoraChannel
import com.example.data.model.Wallet
import com.example.earn.EarnLogic
import com.example.media.ApkExportHelper
import com.example.media.VideoSegmentMath
import com.example.media.formatCompactCount
import com.example.ui.feed.storiesForUser
import com.example.ui.feed.userHasActiveStories
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.SeasonalMotif
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.resolveSeasonalMotifForTheme
import com.example.ui.theme.themePreviewIconKinds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun `video segment math supports splitting trimming and scattered selection`() {
        val initial = VideoSegmentMath.initialSegment(12_000L)
        assertEquals(1, initial.size)
        assertFalse(VideoSegmentMath.needsSegmentExport(initial, 12_000L))
        assertEquals("01:05.3", VideoSegmentMath.formatTimestampMs(65_300L))

        val split3 = VideoSegmentMath.splitEqually(12_000L, 3)
        assertEquals(3, split3.size)
        assertEquals(0L, split3[0].startMs)
        assertEquals(4_000L, split3[0].endMs)
        assertEquals(8_000L, split3[2].startMs)
        assertEquals(12_000L, split3[2].endMs)
        assertFalse(VideoSegmentMath.needsSegmentExport(split3, 12_000L))

        val splitPlayhead = VideoSegmentMath.splitSegmentAt(split3, 2_000L, 12_000L)
        assertEquals(4, splitPlayhead.size)

        // Deselect second part -> scattered selection (Part 1 + Part 3 + Part 4)
        val scattered = VideoSegmentMath.toggleSelection(splitPlayhead, splitPlayhead[1].id)
        assertEquals(3, VideoSegmentMath.selectedSegmentsInOrder(scattered).size)
        assertEquals(10_000L, VideoSegmentMath.totalSelectedDurationMs(scattered))
        assertTrue(VideoSegmentMath.needsSegmentExport(scattered, 12_000L))

        // Cannot deselect the very last remaining selected segment
        var single = VideoSegmentMath.toggleSelection(split3, split3[1].id)
        single = VideoSegmentMath.toggleSelection(single, split3[2].id)
        val afterBlockedDeselect = VideoSegmentMath.toggleSelection(single, split3[0].id)
        assertEquals(1, afterBlockedDeselect.count { it.isSelected })

        // Trimming clamps properly and respects minimum segment duration
        val trimmed = VideoSegmentMath.updateTrim(
            segments = initial,
            segmentId = initial[0].id,
            newStartMs = 1_500L,
            newEndMs = 9_500L,
            maxDurationMs = 12_000L
        )
        assertEquals(8_000L, VideoSegmentMath.totalSelectedDurationMs(trimmed))
        assertTrue(VideoSegmentMath.needsSegmentExport(trimmed, 12_000L))
    }

    @Test
    fun `seasonal vector icons map every icon kind across all 7 seasonal themes and stories filter per user`() {
        VyoraThemeIconKind.entries.forEach { kind ->
            assertNull(resolveSeasonalMotifForTheme(AppThemeCatalog.THEME_DEFAULT, kind))
        }

        val seasonalThemes = AppThemeCatalog.presets
            .map { it.id }
            .filter { it != AppThemeCatalog.THEME_DEFAULT }
        assertEquals(7, seasonalThemes.size)

        seasonalThemes.forEach { themeId ->
            VyoraThemeIconKind.entries.forEach { kind ->
                assertNotNull("Missing motif for $themeId / $kind", resolveSeasonalMotifForTheme(themeId, kind))
            }
        }

        AppThemeCatalog.presets.forEach { preset ->
            assertTrue(themePreviewIconKinds(preset.id).size >= 4)
        }

        // Authentic thematic checks
        assertEquals(SeasonalMotif.RAMADAN_BOY, resolveSeasonalMotifForTheme(AppThemeCatalog.THEME_RAMADAN, VyoraThemeIconKind.FRIENDS))
        assertEquals(SeasonalMotif.RAMADAN_PUPPET, resolveSeasonalMotifForTheme(AppThemeCatalog.THEME_RAMADAN, VyoraThemeIconKind.MESSAGES))
        assertEquals(SeasonalMotif.EID_SHEEP, resolveSeasonalMotifForTheme(AppThemeCatalog.THEME_EID_ADHA, VyoraThemeIconKind.FRIENDS))
        assertEquals(SeasonalMotif.HALLOWEEN_PUMPKIN, resolveSeasonalMotifForTheme(AppThemeCatalog.THEME_HALLOWEEN, VyoraThemeIconKind.HOME))
        assertEquals(SeasonalMotif.XMAS_TREE, resolveSeasonalMotifForTheme(AppThemeCatalog.THEME_CHRISTMAS, VyoraThemeIconKind.HOME))
        assertEquals(SeasonalMotif.OCT6_EAGLE_SHIELD, resolveSeasonalMotifForTheme(AppThemeCatalog.THEME_OCTOBER_6, VyoraThemeIconKind.HOME))

        // Per-user stories filtering
        val now = 1_700_000_000_000L
        val stories = listOf(
            com.example.data.model.UserStory(id = "s1", userId = "u1", expiresAtMs = now + 60_000L),
            com.example.data.model.UserStory(id = "s2", userId = "u1", expiresAtMs = now - 1_000L),
            com.example.data.model.UserStory(id = "s3", userId = "u2", expiresAtMs = now + 60_000L)
        )
        val u1Stories = storiesForUser(stories, "u1", nowMs = now)
        assertEquals(listOf("s1"), u1Stories.map { it.id })
        assertTrue(userHasActiveStories(stories, "u1", nowMs = now))
        assertFalse(userHasActiveStories(stories, "u3", nowMs = now))

        // Localized EN + AR strings for avatar choice menu and segment editor
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(ctx.getString(R.string.avatar_choice_view_photo).isBlank())
        assertFalse(ctx.getString(R.string.studio_segment_editor_title).isBlank())
        assertFalse(ctx.getString(R.string.studio_segment_apply_btn).isBlank())

        val arLocale = Locale.forLanguageTag("ar")
        val arConfig = Configuration(ctx.resources.configuration).apply {
            setLocale(arLocale)
            setLayoutDirection(arLocale)
        }
        val arRes = ctx.createConfigurationContext(arConfig).resources
        assertTrue(arRes.getString(R.string.avatar_choice_view_photo).contains("الصورة"))
        assertTrue(arRes.getString(R.string.avatar_choice_view_story, 2).contains("قصة"))
        assertTrue(arRes.getString(R.string.studio_segment_editor_title).contains("تقطيع"))
        assertTrue(arRes.getString(R.string.admin_themes_icons_preview).contains("الأيقونات"))
    }

    @Test
    fun `vyora channels quran radio stays free 24_7 and effective viewer counts merge active live streams`() {
        val defaultSettings = AdminSettings(id = "global")
        assertTrue(defaultSettings.quranRadioEnabled)
        assertTrue(defaultSettings.channelPurchaseEnabled)
        assertEquals(QuranRadioDefaults.DEFAULT_STREAM_URL, defaultSettings.quranRadioStreamUrl)

        val quranChannel = QuranRadioDefaults.buildChannel(defaultSettings)
        assertEquals(QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID, quranChannel.id)
        assertTrue(quranChannel.isQuranRadio)
        assertTrue(quranChannel.isFree)
        assertFalse(quranChannel.canBePurchased())
        assertTrue(quranChannel.ownerUserId.isBlank())
        assertTrue(quranChannel.isLive)

        val creatorChannel = VyoraChannel(
            id = "ch-1",
            name = "قناة النجوم",
            category = ChannelCategory.BROADCASTER.key,
            ownerUserId = "creator-1",
            isLive = true,
            activeLiveStreamId = "stream-99",
            viewerCount = 12L
        )
        assertTrue(creatorChannel.canBePurchased())
        val activeStreams = listOf(
            LiveStream(id = "stream-99", hostId = "creator-1", viewerCount = 47L, isActive = true)
        )
        assertEquals(47L, creatorChannel.effectiveViewerCount(activeStreams))

        val disabledQuranSettings = defaultSettings.copy(quranRadioEnabled = false)
        val publicChannels = QuranRadioDefaults.resolveEffectiveChannels(
            remoteChannels = listOf(creatorChannel),
            settings = disabledQuranSettings,
            includeHiddenForAdmin = false
        )
        assertFalse(publicChannels.any { it.isQuranRadio })
        assertEquals(listOf("vyora_news", "ch-1"), publicChannels.map { it.id })

        val adminChannels = QuranRadioDefaults.resolveEffectiveChannels(
            remoteChannels = listOf(creatorChannel),
            settings = disabledQuranSettings,
            includeHiddenForAdmin = true
        )
        assertTrue(adminChannels.any { it.isQuranRadio })

        val program = ChannelProgram(
            id = "p1",
            title = "المساء",
            scheduleDays = "يوميًا",
            startTime = "20:00",
            endTime = "22:00"
        )
        assertEquals("20:00 - 22:00", program.formattedTimeRange())

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(ctx.getString(R.string.vyora_channels_entry_btn).isBlank())
        assertFalse(ctx.getString(R.string.channels_buy_button).isBlank())
        assertFalse(ctx.getString(R.string.admin_channels_tab).isBlank())

        val arLocale = Locale.forLanguageTag("ar")
        val arConfig = Configuration(ctx.resources.configuration).apply {
            setLocale(arLocale)
            setLayoutDirection(arLocale)
        }
        val arRes = ctx.createConfigurationContext(arConfig).resources
        assertEquals("VYORA TV", ctx.getString(R.string.vyora_channels_entry_btn))
        assertEquals("VYORA TV", arRes.getString(R.string.vyora_channels_entry_btn))
        assertEquals("VYORA TV", arRes.getString(R.string.admin_channels_tab))
        assertTrue(arRes.getString(R.string.channels_buy_button).contains("شراء قناة"))
        assertTrue(arRes.getString(R.string.channels_quran_free_badge).contains("مجانية"))
    }

    @Test
    fun `external internet live streams for foreign movies and sports enforce https and quran radio isolation`() {
        val selectableTypes = ExternalStreamContentType.selectableForLinking()
        assertTrue(selectableTypes.contains(ExternalStreamContentType.FOREIGN_MOVIES))
        assertTrue(selectableTypes.contains(ExternalStreamContentType.SPORTS))
        assertFalse(selectableTypes.contains(ExternalStreamContentType.NONE))

        val moviesChannel = VyoraChannel(
            id = "ch-movies",
            name = "Cinema Box",
            category = ChannelCategory.FOREIGN_MOVIES.key,
            externalStreamEnabled = true,
            externalStreamType = ExternalStreamContentType.FOREIGN_MOVIES.key,
            externalStreamLabel = "Action HD",
            streamUrl = "https://stream.example.com/movies/live.m3u8"
        )
        assertTrue(moviesChannel.hasActiveExternalStream())
        assertTrue(moviesChannel.isPlayableLive())
        assertTrue(moviesChannel.isMoviesChannel())
        assertFalse(moviesChannel.isSportsChannel())
        assertEquals(ExternalStreamContentType.FOREIGN_MOVIES, moviesChannel.resolvedExternalStreamType())

        val sportsChannel = VyoraChannel(
            id = "ch-sports",
            name = "Arena Live",
            category = ChannelCategory.BROADCASTER.key,
            externalStreamEnabled = true,
            externalStreamType = ExternalStreamContentType.SPORTS.key,
            externalStreamLabel = "Match Day 1",
            streamUrl = "https://cdn.example.com/sports/feed.mpd"
        )
        assertTrue(sportsChannel.hasActiveExternalStream())
        assertTrue(sportsChannel.isPlayableLive())
        assertTrue(sportsChannel.isSportsChannel())
        assertFalse(sportsChannel.isMoviesChannel())

        // Insecure http:// URL must be rejected
        val insecureChannel = moviesChannel.copy(streamUrl = "http://insecure.example.com/live.m3u8")
        assertFalse(insecureChannel.hasActiveExternalStream())
        assertFalse(insecureChannel.isPlayableLive())

        // Holy Quran Radio cannot ever switch to external movies/sports stream mode
        val tamperedQuran = QuranRadioDefaults.buildChannel(AdminSettings(id = "global")).copy(
            externalStreamEnabled = true,
            externalStreamType = ExternalStreamContentType.FOREIGN_MOVIES.key
        )
        assertFalse(tamperedQuran.hasActiveExternalStream())
        assertTrue(tamperedQuran.isPlayableLive())

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(ctx.getString(R.string.channels_filter_movies).isBlank())
        assertFalse(ctx.getString(R.string.channels_filter_sports).isBlank())
        assertFalse(ctx.getString(R.string.channels_manage_channel_btn).isBlank())
        assertFalse(ctx.getString(R.string.channels_ext_stream_section).isBlank())

        val arLocale = Locale.forLanguageTag("ar")
        val arConfig = Configuration(ctx.resources.configuration).apply {
            setLocale(arLocale)
            setLayoutDirection(arLocale)
        }
        val arRes = ctx.createConfigurationContext(arConfig).resources
        assertEquals("أفلام وسينما", arRes.getString(R.string.channels_filter_movies))
        assertEquals("قنوات رياضية", arRes.getString(R.string.channels_filter_sports))
        assertEquals("لوحة تحكم القناة", arRes.getString(R.string.channels_manage_channel_btn))
        assertTrue(arRes.getString(R.string.channels_ext_stream_invalid_url).contains("https://"))
    }

    @Test
    fun `vyora tv cinema clock sync short video limit revenue split ads news ticker and encryption work`() {
        val nowMs = 1_750_000_100_000L

        // 1. Cinema server-clock playback sync
        val activeMovie = ChannelMovie(
            id = "mov-1",
            channelId = "ch-tv",
            title = "Scheduled Feature",
            mediaUrl = "https://cdn.example.com/movie.mp4",
            sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            durationSec = 3600L,
            scheduledStartAtMs = nowMs - 45_000L,
            scheduledEndAtMs = nowMs + 3_555_000L,
            status = ChannelMovieStatus.SCHEDULED.key
        )
        val (resolvedMovie, resolvedSync) = ChannelRevenueCalculator.resolveActiveMovie(
            movies = listOf(activeMovie),
            broadcastMode = ChannelBroadcastMode.AUTO_CINEMA.key,
            nowMs = nowMs
        )
        assertNotNull(resolvedMovie)
        assertNotNull(resolvedSync)
        assertEquals("mov-1", resolvedMovie?.id)
        assertTrue(resolvedSync!!.isActive)
        assertEquals(45_000L, resolvedSync.positionMs)

        // Live override pauses cinema resolution immediately
        val (overrideMovie, overrideSync) = ChannelRevenueCalculator.resolveActiveMovie(
            movies = listOf(activeMovie),
            broadcastMode = ChannelBroadcastMode.LIVE_OVERRIDE.key,
            nowMs = nowMs
        )
        assertNull(overrideMovie)
        assertNull(overrideSync)

        // Stopped for live or cancelled movies must never play
        val stoppedMovie = activeMovie.copy(status = ChannelMovieStatus.STOPPED_FOR_LIVE.key)
        assertFalse(stoppedMovie.computeSyncPlaybackState(nowMs).isActive)
        val cancelledMovie = activeMovie.copy(status = ChannelMovieStatus.CANCELLED.key)
        assertFalse(cancelledMovie.computeSyncPlaybackState(nowMs).isActive)

        // 2. Short video <= 20 min (1200s) enforcement
        assertTrue(ChannelRevenueCalculator.isValidShortVideoDuration(ChannelMovieSourceType.SHORT_VIDEO.key, 1L))
        assertTrue(ChannelRevenueCalculator.isValidShortVideoDuration(ChannelMovieSourceType.SHORT_VIDEO.key, 1200L))
        assertFalse(ChannelRevenueCalculator.isValidShortVideoDuration(ChannelMovieSourceType.SHORT_VIDEO.key, 1201L))
        assertFalse(ChannelRevenueCalculator.isValidShortVideoDuration(ChannelMovieSourceType.SHORT_VIDEO.key, 0L))
        assertTrue(ChannelRevenueCalculator.isValidShortVideoDuration(ChannelMovieSourceType.CLOUD_UPLOADED.key, 5400L))

        // 3. Revenue split clamping and sum invariant
        val split = ChannelRevenueCalculator.splitRevenue(
            grossPoints = 500L,
            ownerSharePercent = 95L,
            minSharePercent = 40L,
            maxSharePercent = 80L
        )
        assertEquals(80L, split.ownerSharePercent)
        assertEquals(400L, split.ownerPoints)
        assertEquals(100L, split.platformPoints)
        assertEquals(split.grossPoints, split.ownerPoints + split.platformPoints)

        // 4. Subscription expiry extends active sub or starts from now if expired
        val dayMs = 86_400_000L
        val extended = ChannelRevenueCalculator.computeSubscriptionExpiry(
            existingExpiresAtMs = nowMs + 5 * dayMs,
            durationDays = 30L,
            nowMs = nowMs
        )
        assertEquals(nowMs + 35 * dayMs, extended)
        val renewedAfterExpiry = ChannelRevenueCalculator.computeSubscriptionExpiry(
            existingExpiresAtMs = nowMs - 2 * dayMs,
            durationDays = 30L,
            nowMs = nowMs
        )
        assertEquals(nowMs + 30 * dayMs, renewedAfterExpiry)
        assertTrue(ChannelSubscription(id = "s1", expiresAtMs = nowMs + 1000L, isActive = true).isCurrentlyActive(nowMs))
        assertFalse(ChannelSubscription(id = "s2", expiresAtMs = nowMs - 1000L, isActive = true).isCurrentlyActive(nowMs))

        // 5. Per-channel Ad and News Ticker eligibility
        val activeAd = ChannelAd(
            id = "ad-1",
            channelId = "ch-tv",
            title = "Sponsor",
            mediaType = ChannelAdMediaType.IMAGE.key,
            placement = ChannelAdPlacement.INTERSTITIAL.key,
            startAtMs = nowMs - 10_000L,
            endAtMs = nowMs + 10_000L,
            isActive = true,
            impressionsCount = 200L,
            clicksCount = 15L
        )
        assertTrue(activeAd.isEligibleAt(nowMs))
        assertEquals(7.5, activeAd.ctrPercent(), 0.01)
        assertFalse(activeAd.copy(endAtMs = nowMs - 1L).isEligibleAt(nowMs))

        val news = ChannelNewsItem(
            id = "n1",
            channelId = "ch-tv",
            text = "Breaking TV news",
            startAtMs = nowMs - 5_000L,
            endAtMs = nowMs + 5_000L,
            isActive = true
        )
        assertTrue(news.isEligibleAt(nowMs))
        assertFalse(news.copy(isActive = false).isEligibleAt(nowMs))

        // 6. Quran Radio stays free, unencrypted, and never externally redirected
        val quran = QuranRadioDefaults.buildChannel(AdminSettings(id = "global")).copy(
            isEncrypted = true,
            externalStreamEnabled = true
        )
        val builtQuran = QuranRadioDefaults.buildChannel(AdminSettings(id = "global"), quran)
        assertFalse(builtQuran.isEncrypted)
        assertTrue(builtQuran.isFree)
        assertFalse(builtQuran.hasActiveExternalStream())
    }

    @Test
    fun `followers sheet comment emoji reactions and comment flag moderation localize properly`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val arLocale = Locale.forLanguageTag("ar")
        val arConfig = Configuration(ctx.resources.configuration).apply {
            setLocale(arLocale)
            setLayoutDirection(arLocale)
        }
        val arRes = ctx.createConfigurationContext(arConfig).resources

        // All 4 reaction labels and emojis present
        assertEquals(
            listOf("like", "heart", "angry", "support"),
            com.example.data.model.CommentReactionType.entries.map { it.key }
        )
        assertEquals("لايك", arRes.getString(R.string.comment_reaction_like))
        assertEquals("قلب", arRes.getString(R.string.comment_reaction_heart))
        assertEquals("أغضبني", arRes.getString(R.string.comment_reaction_angry))
        assertEquals("أدعمه", arRes.getString(R.string.comment_reaction_support))

        // Followers exact count & sheet labels
        assertTrue(arRes.getString(R.string.profile_exact_followers_count, "1,250").contains("1,250"))
        assertFalse(ctx.getString(R.string.profile_followers_sheet_title).isBlank())
        assertFalse(ctx.getString(R.string.profile_followers_private_notice).isBlank())

        // Admin comment moderation strings
        assertFalse(arRes.getString(R.string.admin_reported_comment_badge).isBlank())
        assertFalse(arRes.getString(R.string.admin_delete_reported_comment).isBlank())
        assertFalse(ctx.getString(R.string.admin_delete_reported_comment).isBlank())
        assertFalse(arRes.getString(R.string.admin_comment_deleted_toast).isBlank())
    }
}

