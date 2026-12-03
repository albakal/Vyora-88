package com.example

import com.example.data.model.ChannelAirSlotKind
import com.example.data.model.ChannelBroadcastMode
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelRevenueCalculator
import com.example.data.model.ChannelTimelineResolver
import com.example.data.model.GiftSplitCalculator
import com.example.data.model.LiveStream
import com.example.data.model.VyoraChannel
import com.example.data.remote.FreeCinemaCatalogService
import com.example.data.remote.LibraryCategoryGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VyoraTvProductionUpgradeTest {

    @Test
    fun `channel live streams are strictly isolated from public platform live streams`() {
        val publicStream = LiveStream(
            id = "pub_1",
            hostId = "u1",
            channelName = "vyora_u1",
            title = "Public Platform Live",
            isActive = true,
            channelId = "",
            isChannelLive = false
        )
        val channelLiveByFlag = LiveStream(
            id = "ch_s1",
            hostId = "u1",
            channelName = "vyora_ch1",
            title = "Channel Live Flag Only",
            isActive = true,
            channelId = "",
            isChannelLive = true
        )
        val channelLiveById = LiveStream(
            id = "ch_s2",
            hostId = "u1",
            channelName = "vyora_ch2",
            title = "Channel Live ID Only",
            isActive = true,
            channelId = "ch_vyora_news",
            isChannelLive = false
        )
        val channelLiveBoth = LiveStream(
            id = "ch_s3",
            hostId = "u1",
            channelName = "vyora_ch3",
            title = "Channel Live Full",
            isActive = true,
            channelId = "ch_cinema",
            isChannelLive = true
        )

        assertTrue(publicStream.isPublicPlatformLive())
        assertFalse(channelLiveByFlag.isPublicPlatformLive())
        assertFalse(channelLiveById.isPublicPlatformLive())
        assertFalse(channelLiveBoth.isPublicPlatformLive())

        val activeLobby = listOf(publicStream, channelLiveByFlag, channelLiveById, channelLiveBoth)
            .filter { it.isPublicPlatformLive() }
        assertEquals(listOf("pub_1"), activeLobby.map { it.id })
    }

    @Test
    fun `continuous rolling server clock resumes mid-movie for late viewers and loops seamlessly with bumpers`() {
        val t0 = 1_800_000_000_000L
        val movie1 = ChannelMovie(
            id = "mov_a",
            channelId = "ch_247",
            title = "Movie Alpha (2h)",
            sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            mediaUrl = "https://archive.org/download/Sintel/sintel-2048-stereo_512kb.mp4",
            durationSec = 7200L, // 2 hours
            scheduledStartAtMs = t0,
            scheduledEndAtMs = t0 + 7_200_000L,
            status = ChannelMovieStatus.SCHEDULED.key,
            sortOrder = 1L
        )
        val movie2 = ChannelMovie(
            id = "mov_b",
            channelId = "ch_247",
            title = "Movie Beta (1h)",
            sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            mediaUrl = "https://archive.org/download/BigBuckBunny_328/BigBuckBunny_512kb.mp4",
            durationSec = 3600L, // 1 hour
            scheduledStartAtMs = t0 + 7_210_000L,
            scheduledEndAtMs = t0 + 10_810_000L,
            status = ChannelMovieStatus.SCHEDULED.key,
            sortOrder = 2L
        )
        val channel = VyoraChannel(
            id = "ch_247",
            name = "VYORA 24/7",
            ownerUserId = "owner_1",
            broadcastMode = ChannelBroadcastMode.AUTO_CINEMA.key,
            bumperDurationSec = 10L
        )
        val schedule = listOf(movie1, movie2)

        // Total rolling cycle = (7200s + 10s) + (3600s + 10s) = 10,820 seconds
        val oneFullCycleMs = 10_820_000L

        // Viewer joins 1 hour (60m = 3,600,000ms) into second cycle -> must resume exact minute 60 of Movie Alpha
        val lateViewerRes = ChannelTimelineResolver.resolveChannelAirState(
            channel = channel,
            movies = schedule,
            nowMs = t0 + oneFullCycleMs + 3_600_000L,
            isArabic = true
        )
        assertEquals(ChannelAirSlotKind.SYNCED_MEDIA, lateViewerRes.kind)
        assertEquals("mov_a", lateViewerRes.activeItem?.id)
        assertNotNull(lateViewerRes.activeSync)
        assertTrue(lateViewerRes.activeSync!!.isContinuousRolling)
        assertEquals(3_600_000L, lateViewerRes.activeSync!!.positionMs)
        assertEquals("mov_b", lateViewerRes.nextScheduledItem?.id)

        // At 7,204,000ms into second cycle -> inside 10s VYORA bumper between Movie Alpha and Movie Beta
        val bumperRes = ChannelTimelineResolver.resolveChannelAirState(
            channel = channel,
            movies = schedule,
            nowMs = t0 + oneFullCycleMs + 7_204_000L,
            isArabic = true
        )
        assertEquals(ChannelAirSlotKind.BUMPER_INTERMISSION, bumperRes.kind)
        assertEquals("mov_b", bumperRes.nextScheduledItem?.id)
        assertTrue(bumperRes.bumperRemainingSec in 1L..10L)

        // When broadcaster goes LIVE then closes LIVE -> rolling schedule resumes immediately
        val liveRes = ChannelTimelineResolver.resolveChannelAirState(
            channel = channel.copy(
                isLive = true,
                activeLiveStreamId = "live_9",
                broadcastMode = ChannelBroadcastMode.LIVE_OVERRIDE.key
            ),
            movies = schedule,
            nowMs = t0 + oneFullCycleMs + 7_225_000L,
            isArabic = false
        )
        assertEquals(ChannelAirSlotKind.LIVE_TAKEOVER, liveRes.kind)

        val restoredAfterClose = ChannelTimelineResolver.resolveChannelAirState(
            channel = channel.copy(
                isLive = false,
                activeLiveStreamId = "",
                broadcastMode = ChannelBroadcastMode.AUTO_CINEMA.key
            ),
            movies = schedule,
            nowMs = t0 + oneFullCycleMs + 7_225_000L,
            isArabic = false
        )
        assertEquals(ChannelAirSlotKind.SYNCED_MEDIA, restoredAfterClose.kind)
        assertEquals("mov_b", restoredAfterClose.activeItem?.id)
        assertEquals(15_000L, restoredAfterClose.activeSync?.positionMs)
    }

    @Test
    fun `free cinema catalog includes all 4 legal categories and heals legacy broken urls`() {
        val service = FreeCinemaCatalogService()
        val catalog = service.curatedCatalog()

        LibraryCategoryGroup.entries.forEach { group ->
            val groupItems = catalog.filter {
                FreeCinemaCatalogService.matchesCategoryOrKindFilter(it, group.key)
            }
            assertTrue("Expected at least 2 items for category ${group.key}", groupItems.size >= 2)
            groupItems.forEach { item ->
                assertEquals(group.mediaKind, item.mediaKind)
                assertTrue(item.mediaUrl.startsWith("https://"))
                assertTrue(item.posterUrl.startsWith("https://"))
                assertFalse(item.mediaUrl.contains("commondatastorage.googleapis.com"))
                assertFalse(item.mediaUrl.endsWith("Charade1963_512kb.mp4"))
                assertFalse(item.mediaUrl.endsWith("night_of_the_living_dead_512kb.mp4"))
            }
        }

        // Legacy 403/404 healing checks
        val healedOldNotld = FreeCinemaCatalogService.resolveWorkingMediaUrl(
            "https://archive.org/download/night_of_the_living_dead/night_of_the_living_dead_512kb.mp4",
            "Night of the Living Dead"
        )
        assertEquals(
            "https://archive.org/download/TheLittleShopOfHorrors1960/The-Little-Shop-of-Horrors_512kb.mp4",
            healedOldNotld
        )

        val healedBigBuck = FreeCinemaCatalogService.resolveWorkingMediaUrl(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            "Big Buck Bunny"
        )
        assertEquals(
            "https://archive.org/download/BigBuckBunny_328/BigBuckBunny_512kb.mp4",
            healedBigBuck
        )
    }

    @Test
    fun `channel live and gift split calculations preserve full gross points without leakage`() {
        val liveSplit = GiftSplitCalculator.calculateSplit(
            pointsCost = 250L,
            pointValueUsd = 0.01,
            hostSharePercent = 75L
        )
        assertEquals(250L, liveSplit.grossPoints)
        assertEquals(liveSplit.grossPoints, liveSplit.hostPointsEarned + liveSplit.appPointsEarned)

        val channelSplit = ChannelRevenueCalculator.splitRevenue(
            grossPoints = 500L,
            ownerSharePercent = 70L,
            minSharePercent = 20L,
            maxSharePercent = 85L
        )
        assertEquals(350L, channelSplit.ownerPoints)
        assertEquals(150L, channelSplit.platformPoints)
        assertEquals(500L, channelSplit.ownerPoints + channelSplit.platformPoints)
    }
}
