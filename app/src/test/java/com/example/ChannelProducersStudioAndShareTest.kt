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
        val settings = AdminSettings(
            appUpdatePromptEnabled = true,
            appUpdateForceMandatory = false,
            apkDownloadUrl = "https://example.com/vyora-v2.apk"
        )
        assertTrue(
            settings.shouldPromptAppUpdate(
                dismissedThisLaunch = false,
                currentDeviceDownloadUrl = "https://example.com/vyora-v1.apk"
            )
        )
        assertFalse(
            settings.shouldPromptAppUpdate(
                dismissedThisLaunch = true,
                currentDeviceDownloadUrl = "https://example.com/vyora-v1.apk"
            )
        )
        assertFalse(
            settings.shouldPromptAppUpdate(
                dismissedThisLaunch = false,
                currentDeviceDownloadUrl = "https://example.com/vyora-v2.apk"
            )
        )

        // Changing dashboard download URL triggers prompt even when app version didn't change
        val mirroredUrl = settings.copy(apkDownloadUrl = "https://example.com/vyora-mirror.apk")
        assertTrue(
            mirroredUrl.shouldPromptAppUpdate(
                dismissedThisLaunch = false,
                currentDeviceDownloadUrl = "https://example.com/vyora-v2.apk"
            )
        )
        assertEquals("https://example.com/vyora-mirror.apk", mirroredUrl.resolvedApkDownloadUrl())

        // Blank dashboard URL or disabled prompt stays hidden
        assertFalse(
            settings.copy(apkDownloadUrl = "")
                .shouldPromptAppUpdate(
                    dismissedThisLaunch = false,
                    currentDeviceDownloadUrl = "https://example.com/vyora-v1.apk"
                )
        )
        assertFalse(
            settings.copy(appUpdatePromptEnabled = false)
                .shouldPromptAppUpdate(
                    dismissedThisLaunch = false,
                    currentDeviceDownloadUrl = "https://example.com/vyora-v1.apk"
                )
        )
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

        // When no worker is configured, buildShareMessage MUST NOT point to unreachable vyora.app
        val cloudinaryVideo = VideoPost(
            id = "vid_cloud_1",
            creatorUsername = "sara",
            caption = "My Travel Vlog",
            videoUrl = "https://res.cloudinary.com/demo/video/upload/v1/travel.mp4",
            thumbnailUrl = "https://res.cloudinary.com/demo/image/upload/v1/thumb.jpg"
        )
        val noWorkerShare = VideoShareLinkBuilder.buildShareMessage(
            video = cloudinaryVideo,
            settings = AdminSettings()
        )
        assertFalse("Share message must never contain unreachable vyora.app", noWorkerShare.contains("vyora.app"))
        assertTrue(noWorkerShare.contains("https://res.cloudinary.com/demo/video/upload/v1/travel.mp4"))
        assertTrue(noWorkerShare.contains(AdminSettings.DEFAULT_APK_DOWNLOAD_URL))

        // When worker URL contains an extra path, origin normalization strips path so /watch doesn't 404
        val workerSubpathShare = VideoShareLinkBuilder.buildShareMessage(
            video = cloudinaryVideo,
            settings = AdminSettings(r2SignerBaseUrl = "https://vyora-b2.workers.dev/v1/signer/")
        )
        assertTrue(workerSubpathShare.contains("https://vyora-b2.workers.dev/watch?"))
        assertFalse(workerSubpathShare.contains("/v1/signer/watch"))

        // Active worker_s3 storage pool is discovered even if AdminSettings.r2SignerBaseUrl is blank
        val poolWorkerShare = VideoShareLinkBuilder.buildShareMessage(
            video = cloudinaryVideo,
            settings = AdminSettings(),
            storagePools = listOf(
                com.example.data.model.CloudStoragePool(
                    id = "pool_w1",
                    provider = "worker_s3",
                    status = "active",
                    endpointUrl = "https://media-edge.vyora.workers.dev/api"
                )
            )
        )
        assertTrue(poolWorkerShare.contains("https://media-edge.vyora.workers.dev/watch?"))

        // Custom domain watch link is also parsed properly by extractWatchTargetFromUri
        val customDomainWatch = VideoShareLinkBuilder.extractWatchTargetFromUri(
            "https://media.example.com/watch?vid=vid_777&v=https%3A%2F%2Fcdn.example.com%2Fv.mp4"
        )
        assertNotNull(customDomainWatch)
        assertEquals("vid_777", customDomainWatch?.videoId)

        // When /watch probe indicates worker endpoint returns 401/unavailable, share link skips /watch cleanly
        val fallbackDirectShare = VideoShareLinkBuilder.buildShareMessage(
            video = cloudinaryVideo,
            settings = AdminSettings(r2SignerBaseUrl = "https://omranyehya210.workers.dev"),
            useWorkerWatchRoute = false
        )
        assertFalse("Must skip /watch when probe marks worker route unavailable", fallbackDirectShare.contains("/watch"))
        assertTrue(fallbackDirectShare.contains("https://res.cloudinary.com/demo/video/upload/v1/travel.mp4"))
        assertTrue(fallbackDirectShare.contains(AdminSettings.DEFAULT_APK_DOWNLOAD_URL))
    }

    @Test
    fun vyoraOutroAudioChunk_synthesizesNonSilentChimeWithSmoothFadeOut() {
        val sampleRate = 44_100
        val totalSamples = sampleRate * 2L
        val samplesPerFrame = 1024
        val midChunk = ByteArray(samplesPerFrame * 2)
        com.example.media.VideoWatermarkDownloader.fillVyoraOutroAudioChunk(
            buffer = midChunk,
            samplesPerFrame = samplesPerFrame,
            startSampleIndex = sampleRate / 2L,
            totalSamples = totalSamples,
            sampleRate = sampleRate
        )

        var maxAbsSample = 0
        for (i in 0 until samplesPerFrame) {
            val lo = midChunk[i * 2].toInt() and 0xFF
            val hi = midChunk[i * 2 + 1].toInt()
            val sample = (hi shl 8) or lo
            val absVal = kotlin.math.abs(sample)
            if (absVal > maxAbsSample) maxAbsSample = absVal
        }
        assertTrue("Expected non-silent VYORA outro music waveform", maxAbsSample > 500)

        val endChunk = ByteArray(samplesPerFrame * 2)
        com.example.media.VideoWatermarkDownloader.fillVyoraOutroAudioChunk(
            buffer = endChunk,
            samplesPerFrame = samplesPerFrame,
            startSampleIndex = totalSamples - samplesPerFrame,
            totalSamples = totalSamples,
            sampleRate = sampleRate
        )
        val lastLo = endChunk[(samplesPerFrame - 1) * 2].toInt() and 0xFF
        val lastHi = endChunk[(samplesPerFrame - 1) * 2 + 1].toInt()
        val lastSample = (lastHi shl 8) or lastLo
        assertTrue("Expected outro tail to fade smoothly near zero", kotlin.math.abs(lastSample) < 500)
    }

    @Test
    fun channelShareLinkBuilder_autoGenerationAndDeepLinks() {
        val enSlug = com.example.util.ChannelShareLinkBuilder.generateChannelSlug("Vyora Sports HD", "ch_abc123456")
        assertEquals("vyora-sports-hd-123456", enSlug)

        val arSlug = com.example.util.ChannelShareLinkBuilder.generateChannelSlug("قناة النجوم", "ch_9876543210")
        assertEquals("tv-543210", arSlug)
        assertEquals("quran-radio", com.example.util.ChannelShareLinkBuilder.generateChannelSlug("Quran", com.example.data.model.QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID))

        val ch = VyoraChannel(
            id = "ch_abc123456",
            name = "Vyora Sports HD",
            description = "Live Sports 24/7",
            category = "sports",
            smartSlug = enSlug
        )

        val workerSettings = AdminSettings(r2SignerBaseUrl = "https://vyora-b2.workers.dev/v1/signer")
        val directUrl = com.example.util.ChannelShareLinkBuilder.resolveDirectChannelLink(
            channel = ch,
            settings = workerSettings
        )
        assertTrue(directUrl.startsWith("https://vyora-b2.workers.dev/channel/vyora-sports-hd-123456?"))
        assertTrue(directUrl.contains("cid=ch_abc123456"))

        val parsedFromWeb = com.example.util.ChannelShareLinkBuilder.extractChannelTargetFromUri(directUrl)
        assertNotNull(parsedFromWeb)
        assertEquals("ch_abc123456", parsedFromWeb?.channelId)
        assertEquals("vyora-sports-hd-123456", parsedFromWeb?.slug)

        val customUri = com.example.util.ChannelShareLinkBuilder.buildCustomSchemeChannelUri("ch_abc123456", enSlug)
        assertEquals("vyora://channel?cid=ch_abc123456&slug=vyora-sports-hd-123456", customUri)
        val parsedCustom = com.example.util.ChannelShareLinkBuilder.extractChannelTargetFromUri(customUri)
        assertEquals("ch_abc123456", parsedCustom?.channelId)

        val noWorkerFallback = com.example.util.ChannelShareLinkBuilder.resolveDirectChannelLink(
            channel = ch,
            settings = AdminSettings()
        )
        assertTrue(noWorkerFallback.startsWith(AdminSettings.DEFAULT_APK_DOWNLOAD_URL))
        assertTrue(noWorkerFallback.contains("vyora_ch=ch_abc123456"))
        val parsedFallback = com.example.util.ChannelShareLinkBuilder.extractChannelTargetFromUri(noWorkerFallback)
        assertEquals("ch_abc123456", parsedFallback?.channelId)

        val clipParsed = com.example.util.ChannelShareLinkBuilder.extractChannelIdFromClipboardText("vyora-channel:ch_abc123456")
        assertEquals("ch_abc123456", clipParsed?.channelId)

        val shareMsg = com.example.util.ChannelShareLinkBuilder.buildShareMessage(
            channel = ch,
            settings = workerSettings,
            isArabic = true
        )
        assertTrue(shareMsg.contains("Vyora Sports HD"))
        assertTrue(shareMsg.contains(directUrl))

        val channelsDirWeb = com.example.util.ChannelShareLinkBuilder.extractChannelTargetFromUri(
            "https://omranyehya210.workers.dev/channels"
        )
        assertNotNull(channelsDirWeb)
        assertTrue(channelsDirWeb?.openChannelsDirectory == true)

        val tvDirScheme = com.example.util.ChannelShareLinkBuilder.extractChannelTargetFromUri(
            "vyora://channels"
        )
        assertNotNull(tvDirScheme)
        assertTrue(tvDirScheme?.openChannelsDirectory == true)

        val tvSlugLink = com.example.util.ChannelShareLinkBuilder.extractChannelTargetFromUri(
            "https://omranyehya210.workers.dev/TV/vyora-news?cid=ch_news_official"
        )
        assertNotNull(tvSlugLink)
        assertEquals("ch_news_official", tvSlugLink?.channelId)
        assertEquals("vyora-news", tvSlugLink?.slug)
        assertFalse(tvSlugLink?.openChannelsDirectory ?: true)

        val rootQueryChannel = com.example.util.ChannelShareLinkBuilder.extractChannelTargetFromUri(
            "https://omranyehya210.workers.dev/?cid=ch_root_77&slug=root-tv"
        )
        assertNotNull(rootQueryChannel)
        assertEquals("ch_root_77", rootQueryChannel?.channelId)
    }

    @Test
    fun chatRoomShareLinkBuilder_workerAndFallbackLinksWithout404() {
        val workerSettings = AdminSettings(r2SignerBaseUrl = "https://vyora-b2.workers.dev/v1/signer/")
        val origin = com.example.util.ChatRoomShareLinkBuilder.resolveRoomOrigin(workerSettings)
        assertEquals("https://vyora-b2.workers.dev", origin)

        val workerRoomUrl = com.example.util.ChatRoomShareLinkBuilder.buildRoomDirectLink(
            roomId = "room_egypt",
            roomName = "غرفة مصر",
            baseUrl = origin
        )
        assertTrue(workerRoomUrl.startsWith("https://vyora-b2.workers.dev/chat/room/room_egypt?name="))
        assertFalse("Room link must never point to dead vyora.app domain", workerRoomUrl.contains("vyora.app"))
        assertEquals("room_egypt", com.example.util.ChatRoomShareLinkBuilder.extractRoomIdFromUri(workerRoomUrl))

        val noWorkerFallback = com.example.util.ChatRoomShareLinkBuilder.buildRoomDirectLink(
            roomId = "room_gulf",
            roomName = "غرفة الخليج",
            baseUrl = ""
        )
        assertTrue(noWorkerFallback.startsWith(AdminSettings.DEFAULT_APK_DOWNLOAD_URL))
        assertTrue(noWorkerFallback.contains("vyora_room=room_gulf"))
        assertFalse("Fallback link must never point to 404 vyora.app", noWorkerFallback.contains("vyora.app"))
        assertEquals("room_gulf", com.example.util.ChatRoomShareLinkBuilder.extractRoomIdFromUri(noWorkerFallback))

        val schemeParsed = com.example.util.ChatRoomShareLinkBuilder.extractRoomIdFromUri("vyora://chat/room/room_vip")
        assertEquals("room_vip", schemeParsed)

        val shareMsg = com.example.util.ChatRoomShareLinkBuilder.buildRoomShareMessage(
            roomId = "room_egypt",
            roomName = "غرفة مصر",
            directLink = workerRoomUrl
        )
        assertEquals("room_egypt", com.example.util.ChatRoomShareLinkBuilder.extractRoomIdFromClipboardText(shareMsg))

        val clipTokenParsed = com.example.util.ChatRoomShareLinkBuilder.extractRoomIdFromClipboardText("vyora-chatroom:room_vip_2")
        assertEquals("room_vip_2", clipTokenParsed)

        val fallbackMsg = com.example.util.ChatRoomShareLinkBuilder.buildRoomShareMessage(
            roomId = "room_gulf",
            roomName = "غرفة الخليج",
            directLink = noWorkerFallback
        )
        assertEquals("room_gulf", com.example.util.ChatRoomShareLinkBuilder.extractRoomIdFromClipboardText(fallbackMsg))
    }
}
