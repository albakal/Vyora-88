package com.example

import com.example.data.model.AdminSettings
import com.example.data.model.ChannelBroadcastMode
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelRevenueCalculator
import com.example.data.model.QuranRadioDefaults
import com.example.data.model.VyoraChannel
import com.example.data.model.VyoraNewsDefaults
import com.example.data.remote.FreeCinemaCatalogService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VyoraTvCinemaScheduleTest {

    @Test
    fun `curated free cinema library uses live https archive media and heals legacy urls`() {
        val service = FreeCinemaCatalogService()
        val catalog = service.curatedCatalog()

        assertTrue(catalog.size >= 12)
        assertTrue(catalog.any { it.mediaKind == "movie" })
        assertTrue(catalog.any { it.mediaKind == "series" })

        for (item in catalog) {
            assertTrue("Expected HTTPS mediaUrl for ${item.id}", item.mediaUrl.startsWith("https://"))
            assertTrue("Expected HTTPS posterUrl for ${item.id}", item.posterUrl.startsWith("https://"))
            assertTrue("Expected durationSec > 0 for ${item.id}", item.durationSec > 0L)
            assertTrue("Expected licenseAttribution for ${item.id}", item.licenseAttribution.isNotBlank())
        }

        val healedSintel = FreeCinemaCatalogService.resolveWorkingMediaUrl(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            "Sintel"
        )
        assertTrue(healedSintel.startsWith("https://archive.org/download/Sintel/"))

        val healedCharade = FreeCinemaCatalogService.resolveWorkingMediaUrl(
            "https://archive.org/download/Charade1963/Charade1963_512kb.mp4",
            "Charade"
        )
        assertTrue(healedCharade.startsWith("https://archive.org/download/la35ca-Cinema_35_-_Charade_1963/"))

        val healedPoster = FreeCinemaCatalogService.resolveWorkingPosterUrl(
            "https://upload.wikimedia.org/wikipedia/commons/thumb/3/3e/Sintel_poster.jpg"
        )
        assertEquals("https://archive.org/services/img/Sintel", healedPoster)
    }

    @Test
    fun `sequential schedule slots report zero conflicts while overlapping slots report exact overlap`() {
        val base = 1_800_000_000_000L
        val slot1 = ChannelMovie(
            id = "slot_1",
            channelId = "vyora_news",
            title = "Morning News Program",
            sourceType = ChannelMovieSourceType.PROGRAM.key,
            durationSec = 1800L,
            scheduledStartAtMs = base,
            scheduledEndAtMs = base + 1_800_000L,
            status = ChannelMovieStatus.SCHEDULED.key
        )
        val slot2BackToBack = ChannelMovie(
            id = "slot_2",
            channelId = "vyora_news",
            title = "Sintel Movie",
            sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            durationSec = 1800L,
            scheduledStartAtMs = base + 1_800_000L,
            scheduledEndAtMs = base + 3_600_000L,
            status = ChannelMovieStatus.SCHEDULED.key
        )
        val slot3Cancelled = ChannelMovie(
            id = "slot_3_cancelled",
            channelId = "vyora_news",
            title = "Cancelled Slot",
            durationSec = 1800L,
            scheduledStartAtMs = base + 300_000L,
            scheduledEndAtMs = base + 2_100_000L,
            status = ChannelMovieStatus.CANCELLED.key
        )

        val noOverlap = ChannelRevenueCalculator.detectScheduleConflicts(
            candidateStartMs = slot2BackToBack.scheduledStartAtMs,
            candidateEndMs = slot2BackToBack.effectiveEndAtMs(),
            excludeItemId = slot2BackToBack.id,
            existingItems = listOf(slot1, slot2BackToBack, slot3Cancelled)
        )
        assertTrue(noOverlap.isEmpty())

        // Overlapping by 15 minutes inside slot1
        val overlappingCandidateConflicts = ChannelRevenueCalculator.detectScheduleConflicts(
            candidateStartMs = base + 900_000L,
            candidateEndMs = base + 2_700_000L,
            excludeItemId = null,
            existingItems = listOf(slot1, slot2BackToBack, slot3Cancelled)
        )
        assertEquals(2, overlappingCandidateConflicts.size)
        assertEquals(15L, overlappingCandidateConflicts[0].overlapMinutes)
        assertEquals(15L, overlappingCandidateConflicts[1].overlapMinutes)

        val overlapItem = slot1.copy(
            id = "slot_overlap",
            scheduledStartAtMs = base + 600_000L,
            scheduledEndAtMs = base + 1_200_000L
        )
        val conflictsMap = ChannelRevenueCalculator.findConflictingItemsMap(listOf(slot1, slot2BackToBack, overlapItem))
        assertTrue(conflictsMap.containsKey("slot_1"))
        assertTrue(conflictsMap.containsKey("slot_overlap"))
        assertFalse(conflictsMap.containsKey("slot_2"))
    }

    @Test
    fun `active show transitions automatically across sequential slots and respects live override`() {
        val t0 = 1_800_000_000_000L
        val slotMovie = ChannelMovie(
            id = "m1",
            title = "Classic Feature",
            sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            mediaUrl = "https://archive.org/download/Sintel/sintel-2048-stereo_512kb.mp4",
            durationSec = 1200L,
            scheduledStartAtMs = t0,
            scheduledEndAtMs = t0 + 1_200_000L,
            status = ChannelMovieStatus.SCHEDULED.key
        )
        val slotLiveLink = ChannelMovie(
            id = "m2",
            title = "Live World Feed",
            sourceType = ChannelMovieSourceType.LIVE_STREAM_LINK.key,
            mediaUrl = "https://example.com/live/stream.m3u8",
            durationSec = 1800L,
            scheduledStartAtMs = t0 + 1_200_000L,
            scheduledEndAtMs = t0 + 3_000_000L,
            status = ChannelMovieStatus.SCHEDULED.key
        )
        val items = listOf(slotMovie, slotLiveLink)

        // Before start -> standby (null active, slotMovie next)
        val beforeResult = ChannelRevenueCalculator.resolveActiveMovie(items, ChannelBroadcastMode.AUTO_CINEMA.key, t0 - 30_000L)
        assertNull(beforeResult.first)
        assertEquals("m1", ChannelRevenueCalculator.resolveNextScheduledMovie(items, t0 - 30_000L)?.id)

        // During slotMovie -> synced VOD position matches elapsed offset
        val midMovieResult = ChannelRevenueCalculator.resolveActiveMovie(items, ChannelBroadcastMode.AUTO_CINEMA.key, t0 + 250_000L)
        assertEquals("m1", midMovieResult.first?.id)
        assertNotNull(midMovieResult.second)
        assertEquals(250_000L, midMovieResult.second!!.positionMs)
        assertEquals("m2", ChannelRevenueCalculator.resolveNextScheduledMovie(items, t0 + 250_000L)?.id)

        // Exact transition boundary -> automatically switches to slotLiveLink with position 0 (non-VOD seek)
        val transitionResult = ChannelRevenueCalculator.resolveActiveMovie(items, ChannelBroadcastMode.AUTO_CINEMA.key, t0 + 1_205_000L)
        assertEquals("m2", transitionResult.first?.id)
        assertEquals(0L, transitionResult.second!!.positionMs)

        // LIVE_OVERRIDE pauses cinema/schedule immediately
        val overrideResult = ChannelRevenueCalculator.resolveActiveMovie(items, ChannelBroadcastMode.LIVE_OVERRIDE.key, t0 + 250_000L)
        assertNull(overrideResult.first)
    }

    @Test
    fun `vyora news channel is resolved automatically alongside quran radio and creator channels`() {
        val creator = VyoraChannel(
            id = "ch_creator_1",
            name = "Cinema Club",
            ownerUserId = "owner_1",
            isActive = true,
            isVisible = true
        )
        val effective = QuranRadioDefaults.resolveEffectiveChannels(
            remoteChannels = listOf(creator),
            settings = AdminSettings(quranRadioEnabled = true)
        )
        val vyoraNews = effective.firstOrNull { it.id == VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID }
        assertNotNull(vyoraNews)
        assertTrue(vyoraNews!!.isFree)
        assertTrue(vyoraNews.isActive)
        assertTrue(vyoraNews.newsTickerEnabled)
        assertFalse(vyoraNews.isEncrypted)
        assertTrue(effective.any { it.id == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID })
        assertTrue(effective.any { it.id == "ch_creator_1" })
    }
}
