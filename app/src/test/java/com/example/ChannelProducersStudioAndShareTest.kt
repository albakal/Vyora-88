package com.example

import com.example.data.model.AdminSettings
import com.example.data.model.ChannelContentDraft
import com.example.data.model.ChannelProducer
import com.example.data.model.ChannelPurchaseDuration
import com.example.data.model.LiveStream
import com.example.data.model.StorageGovernancePolicy
import com.example.data.model.VideoPost
import com.example.data.model.VyoraChannel
import com.example.util.VideoShareLinkBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelProducersStudioAndShareTest {

    @Test
    fun channelProducer_permissionsLogic() {
        val readOnlyProducer = ChannelProducer(
            userId = "u1",
            canAddPrograms = false,
            canEditSchedule = false,
            canStartLive = false
        )
        assertFalse(readOnlyProducer.hasAnyPermission())
        assertFalse(readOnlyProducer.canAccessContentStudio())

        val editorProducer = ChannelProducer(
            userId = "u2",
            canAddPrograms = true,
            canEditSchedule = false,
            canStartLive = false
        )
        assertTrue(editorProducer.hasAnyPermission())
        assertTrue(editorProducer.canAccessContentStudio())

        val channel = VyoraChannel(
            id = "ch1",
            ownerUserId = "owner_uid",
            producerUids = listOf("u2")
        )
        assertTrue(channel.isActiveProducer("u2"))
        assertFalse(channel.isActiveProducer("u1"))
        assertFalse(channel.isActiveProducer("owner_uid"))
    }

    @Test
    fun contentDraft_retentionAndGovernance() {
        val nowMs = 1_700_000_000_000L
        val expiresAtMs = StorageGovernancePolicy.resolveContentDraftExpiresAtMs(nowMs)
        assertEquals(nowMs + (7 * 86_400_000L), expiresAtMs)

        val draft = ChannelContentDraft(
            id = "d1",
            channelId = "ch1",
            expiresAtMs = expiresAtMs,
            retentionDays = 7
        )
        assertFalse(draft.isExpired(nowMs))
        assertEquals(7, draft.remainingDays(nowMs))
        assertTrue(draft.isExpired(nowMs + (8 * 86_400_000L)))
    }

    @Test
    fun channelPurchaseDuration_monthsAndPricing() {
        val sixM = ChannelPurchaseDuration.fromMonths(6)
        assertEquals(ChannelPurchaseDuration.SIX_MONTHS, sixM)
        assertEquals(180, sixM.days)

        val twelveM = ChannelPurchaseDuration.fromMonths(12)
        assertEquals(ChannelPurchaseDuration.TWELVE_MONTHS, twelveM)
        assertEquals(365, twelveM.days)

        val settings = AdminSettings(
            defaultChannelPricePoints = 1000L,
            channelPrice6MonthsPoints = 600L,
            channelPrice12MonthsPoints = 1000L
        )
        assertEquals(600L, settings.resolveChannelPriceForDuration(sixM.months))
        assertEquals(1000L, settings.resolveChannelPriceForDuration(twelveM.months))
    }

    @Test
    fun adminSettings_appUpdatePrompt() {
        assertTrue(com.example.data.model.AppVersionComparator.isValidVersionFormat("2.5"))
        assertTrue(com.example.data.model.AppVersionComparator.isValidVersionFormat("v2.10.1"))
        assertFalse(com.example.data.model.AppVersionComparator.isValidVersionFormat("latest"))
        assertTrue(com.example.data.model.AppVersionComparator.isUpdateRequired("1.2", "2.5"))
        assertTrue(com.example.data.model.AppVersionComparator.isUpdateRequired("2.5", "2.10"))
        assertFalse(com.example.data.model.AppVersionComparator.isUpdateRequired("2.5", "2.5"))
        assertFalse(com.example.data.model.AppVersionComparator.isUpdateRequired("2.6", "2.5"))
        assertFalse(com.example.data.model.AppVersionComparator.isUpdateRequired("1.2", ""))

        val settings = AdminSettings(
            appUpdatePromptEnabled = true,
            appLatestVersion = "2.5",
            apkDownloadUrl = "https://example.com/vyora.apk"
        )
        assertTrue(settings.shouldPromptAppUpdate(dismissedThisLaunch = false, installedVersion = "1.2"))
        assertFalse(settings.shouldPromptAppUpdate(dismissedThisLaunch = true, installedVersion = "1.2"))
        assertFalse(settings.shouldPromptAppUpdate(dismissedThisLaunch = false, installedVersion = "2.5"))
        assertFalse(settings.shouldPromptAppUpdate(dismissedThisLaunch = false, installedVersion = "3.0"))

        // Changing download URL alone when installedVersion == appLatestVersion does not trigger prompt
        val newUrlSameVersion = settings.copy(apkDownloadUrl = "https://example.com/vyora-mirror.apk")
        assertFalse(newUrlSameVersion.shouldPromptAppUpdate(dismissedThisLaunch = false, installedVersion = "2.5"))
        assertEquals("https://example.com/vyora-mirror.apk", newUrlSameVersion.resolvedApkDownloadUrl())

        // Blank latestVersion or disabled prompt stays hidden
        assertFalse(settings.copy(appLatestVersion = "").shouldPromptAppUpdate(dismissedThisLaunch = false, installedVersion = "1.2"))
        assertFalse(settings.copy(appUpdatePromptEnabled = false).shouldPromptAppUpdate(dismissedThisLaunch = false, installedVersion = "1.2"))
    }

    @Test
    fun montageTemplateAndCredits_mandatoryIntroAndFields() {
        assertEquals(
            "omran Group للأنتاج الفنى تقدم",
            com.example.media.MontageCredits.MANDATORY_INTRO_OPENING
        )
        assertEquals(
            com.example.media.MontageStyleTemplate.FILM,
            com.example.media.MontageStyleTemplate.fromKey("film")
        )
        assertEquals(
            com.example.media.MontageStyleTemplate.SERIES,
            com.example.media.MontageStyleTemplate.fromKey("series")
        )
        assertEquals(
            com.example.media.MontageStyleTemplate.CLASSIC_CINEMA,
            com.example.media.MontageStyleTemplate.fromKey("classic_cinema")
        )

        val credits = com.example.media.MontageCredits(
            title = "الليلة الأخيرة",
            leadActor = "أحمد السقا",
            leadActress = "منى زكي",
            actors = listOf("أحمد فهمي", "كريم عبد العزيز", "نيللي كريم"),
            guests = "خالد الصاوي",
            honorGuests = "عادل إمام",
            director = "شريف عرفة",
            distributor = "شركة النصر للتوزيع",
            episodeLabel = "الحلقة الأولى"
        )
        val introLines = credits.buildIntroCreditLines()
        assertTrue(introLines.any { it.second == "أحمد السقا" })
        assertTrue(introLines.any { it.second == "منى زكي" })
        assertTrue(introLines.any { it.first == "تمثيل" && it.second == "أحمد فهمي" })
        assertTrue(introLines.any { it.first == "تمثيل" && it.second == "كريم عبد العزيز" })
        assertTrue(introLines.any { it.first == "تمثيل" && it.second == "نيللي كريم" })
        assertTrue(introLines.any { it.first == "الضيوف" && it.second == "خالد الصاوي" })
        assertTrue(introLines.any { it.first == "ضيوف الشرف" && it.second == "عادل إمام" })
        assertTrue(introLines.any { it.first == "المخرج" && it.second == "شريف عرفة" })
        assertTrue(introLines.any { it.first == "الموزع" && it.second == "شركة النصر للتوزيع" })

        val slides = credits.buildIntroSlides(com.example.media.MontageStyleTemplate.FILM)
        assertEquals(com.example.media.MontageCredits.MANDATORY_INTRO_OPENING, slides.first().primaryText)
        assertTrue(slides.any { it.secondaryText == "تمثيل" && it.primaryText == "أحمد فهمي" })
        assertTrue(slides.any { it.secondaryText == "تمثيل" && it.primaryText == "كريم عبد العزيز" })
        assertTrue(slides.any { it.secondaryText == "تمثيل" && it.primaryText == "نيللي كريم" })
        assertTrue(
            com.example.media.ChannelMontageRenderer.resolveIntroDurationMs(
                credits,
                com.example.media.MontageStyleTemplate.FILM
            ) > 4500L
        )

        val endSlate = credits.buildEndSlateLines()
        assertEquals(listOf("كنتم مع", "الليلة الأخيرة", "النهاية"), endSlate)
    }


    @Test
    fun liveStream_audioCallInHelpers() {
        val stream = LiveStream(
            id = "s1",
            hostId = "host1",
            allowAudioCallIns = true,
            hostAskingAudioInput = true,
            coHostIds = listOf("audio1", "video1"),
            audioOnlySpeakerIds = listOf("audio1"),
            audioRequestIds = listOf("audioReq1")
        )

        assertTrue(stream.isAudioOnlySpeaker("audio1"))
        assertFalse(stream.isAudioOnlySpeaker("video1"))
        assertTrue(stream.isAudioRequest("audioReq1"))
        assertFalse(stream.isAudioRequest("video1"))

        assertEquals(listOf("audio1"), stream.activeAudioCallInIds())
        assertEquals(3, stream.activeSpeakerIds().size) // host1, audio1, video1
        assertEquals(3, LiveStream.MAX_CO_HOSTS)
        assertEquals(4, LiveStream.MAX_LIVE_SPEAKERS)
    }

    @Test
    fun videoShareLinkBuilder_urlsAndDeepLinks() {
        val video = VideoPost(
            id = "vid_123",
            creatorUsername = "alice",
            caption = "Amazing Sunset in Cairo",
            videoUrl = "https://cdn.vyora.app/video.mp4",
            thumbnailUrl = "https://cdn.vyora.app/thumb.jpg"
        )
        val watchUrl = VideoShareLinkBuilder.buildWatchWebUrl(
            video = video,
            baseUrl = "https://vyora.workers.dev"
        )
        assertTrue(watchUrl.startsWith("https://vyora.workers.dev/watch?"))
        assertTrue(watchUrl.contains("vid=vid_123"))
        assertTrue(watchUrl.contains("u=alice"))

        val customSchemeUri = VideoShareLinkBuilder.buildCustomSchemeWatchUri(
            videoId = "vid_123",
            videoUrl = "https://cdn.vyora.app/video.mp4"
        )
        assertEquals("vyora://watch?vid=vid_123&v=https%3A%2F%2Fcdn.vyora.app%2Fvideo.mp4", customSchemeUri)

        val parsed = VideoShareLinkBuilder.extractWatchTargetFromUri("vyora://watch?vid=vid_123&v=https%3A%2F%2Fcdn.vyora.app%2Fvideo.mp4")
        assertNotNull(parsed)
        assertEquals("vid_123", parsed?.videoId)
        assertEquals("https://cdn.vyora.app/video.mp4", parsed?.videoUrl)

        val parsedWeb = VideoShareLinkBuilder.extractWatchTargetFromUri("https://vyora.workers.dev/watch?vid=vid_456&title=Test")
        assertNotNull(parsedWeb)
        assertEquals("vid_456", parsedWeb?.videoId)

        val invalid = VideoShareLinkBuilder.extractWatchTargetFromUri("https://google.com/search")
        assertNull(invalid)
    }
}
