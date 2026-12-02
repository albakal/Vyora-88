package com.example

import com.example.data.model.ChannelAirSlotKind
import com.example.data.model.ChannelBroadcastMode
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelProgram
import com.example.data.model.ChannelTimelineResolver
import com.example.data.model.VyoraChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class VyoraTvBumperAndTimelineTest {

    @Test
    fun `channel program parses arabic and 24h times and formats bumper time cleanly`() {
        val prog = ChannelProgram(
            id = "p_horror",
            title = "برنامج أفلام الرعب",
            startTime = "8:00 مساءً",
            endTime = "9:30 مساءً",
            recurringDays = listOf("daily")
        )
        assertEquals(20 * 60, prog.parseStartMinutesOfDay())
        assertEquals(21 * 60 + 30, prog.parseEndMinutesOfDay())
        assertEquals(90L, prog.effectiveDurationMinutes())

        val labelAr = prog.formattedBumperTimeLabel(isArabic = true)
        assertEquals("الساعة 8:00 مساءً", labelAr)

        val labelEn = prog.formattedBumperTimeLabel(isArabic = false)
        assertEquals("8:00 PM", labelEn)
    }

    @Test
    fun `timeline resolver plays configurable bumper between sequential shows and transitions seamlessly`() {
        val t0 = 1_800_000_000_000L
        val show1 = ChannelMovie(
            id = "s1",
            channelId = "ch_tv",
            title = "برنامج أفلام الرعب",
            sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            mediaUrl = "https://archive.org/download/Sintel/sintel-2048-stereo_512kb.mp4",
            durationSec = 1800L,
            scheduledStartAtMs = t0,
            scheduledEndAtMs = t0 + 1_800_000L,
            status = ChannelMovieStatus.SCHEDULED.key
        )
        val show2 = ChannelMovie(
            id = "s2",
            channelId = "ch_tv",
            title = "برنامج نجوم السينما",
            sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            mediaUrl = "https://archive.org/download/BigBuckBunny_328/BigBuckBunny_512kb.mp4",
            durationSec = 1800L,
            scheduledStartAtMs = t0 + 1_800_000L,
            scheduledEndAtMs = t0 + 3_600_000L,
            status = ChannelMovieStatus.SCHEDULED.key
        )
        val show3 = ChannelMovie(
            id = "s3",
            channelId = "ch_tv",
            title = "برنامج عالم الفن",
            sourceType = ChannelMovieSourceType.PROGRAM.key,
            mediaUrl = "",
            durationSec = 1800L,
            scheduledStartAtMs = t0 + 3_600_000L,
            scheduledEndAtMs = t0 + 5_400_000L,
            status = ChannelMovieStatus.SCHEDULED.key
        )

        val channel = VyoraChannel(
            id = "ch_tv",
            name = "VYORA Cinema",
            ownerUserId = "owner_1",
            broadcastMode = ChannelBroadcastMode.AUTO_CINEMA.key,
            bumperDurationSec = 15L
        )
        val schedule = listOf(show1, show2, show3)

        // During show1
        val duringShow1 = ChannelTimelineResolver.resolveChannelAirState(
            channel = channel,
            movies = schedule,
            nowMs = t0 + 600_000L,
            isArabic = true
        )
        assertEquals(ChannelAirSlotKind.SYNCED_MEDIA, duringShow1.kind)
        assertEquals("s1", duringShow1.activeItem?.id)

        // Immediately after show1 ends (inside 15s bumper window) -> triggers BUMPER_INTERMISSION
        val duringBumper = ChannelTimelineResolver.resolveChannelAirState(
            channel = channel,
            movies = schedule,
            nowMs = t0 + 1_805_000L,
            isArabic = true
        )
        assertEquals(ChannelAirSlotKind.BUMPER_INTERMISSION, duringBumper.kind)
        assertEquals(15L, duringBumper.bumperDurationSec)
        assertEquals(10L, duringBumper.bumperRemainingSec)
        assertTrue(duringBumper.upcomingForBumper.any { it.title == "برنامج نجوم السينما" })
        assertTrue(duringBumper.upcomingForBumper.any { it.title == "برنامج عالم الفن" })

        // After 15s bumper finishes -> seamlessly airs show2
        val afterBumper = ChannelTimelineResolver.resolveChannelAirState(
            channel = channel,
            movies = schedule,
            nowMs = t0 + 1_820_000L,
            isArabic = true
        )
        assertEquals(ChannelAirSlotKind.SYNCED_MEDIA, afterBumper.kind)
        assertEquals("s2", afterBumper.activeItem?.id)
        assertEquals(20_000L, afterBumper.activeSync?.positionMs)
    }

    @Test
    fun `live takeover interrupts broadcast and returns to current due show after live ends`() {
        val baseCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.NOVEMBER)
            set(Calendar.DAY_OF_MONTH, 15)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = baseCal.timeInMillis

        val morningShow = ChannelMovie(
            id = "mov_morning",
            channelId = "ch_tv",
            title = "Morning Documentary",
            sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            mediaUrl = "https://archive.org/download/Sintel/sintel-2048-stereo_512kb.mp4",
            durationSec = 3600L,
            scheduledStartAtMs = dayStart + 10 * 3_600_000L,
            scheduledEndAtMs = dayStart + 11 * 3_600_000L,
            status = ChannelMovieStatus.SCHEDULED.key
        )
        val eveningProgram = ChannelProgram(
            id = "prog_eve",
            title = "برنامج المساء المباشر",
            startTime = "20:00",
            endTime = "21:30",
            durationMinutes = 90L,
            recurringDays = listOf("daily"),
            isAutoEnabled = true
        )

        val liveChannel = VyoraChannel(
            id = "ch_tv",
            name = "VYORA Live TV",
            ownerUserId = "owner_1",
            isLive = true,
            activeLiveStreamId = "live_stream_99",
            broadcastMode = ChannelBroadcastMode.LIVE_OVERRIDE.key,
            programs = listOf(eveningProgram),
            bumperDurationSec = 10L
        )

        // At 10:30 while broadcaster is LIVE -> LIVE_TAKEOVER
        val atLiveMs = dayStart + 10 * 3_600_000L + 1_800_000L
        val liveRes = ChannelTimelineResolver.resolveChannelAirState(
            channel = liveChannel,
            movies = listOf(morningShow),
            nowMs = atLiveMs,
            isArabic = true
        )
        assertEquals(ChannelAirSlotKind.LIVE_TAKEOVER, liveRes.kind)

        // Broadcaster ends LIVE at 20:15 (morningShow already expired, eveningProgram is now on air)
        val returnedChannel = liveChannel.copy(
            isLive = false,
            activeLiveStreamId = "",
            broadcastMode = ChannelBroadcastMode.AUTO_CINEMA.key
        )
        val atEveningMs = dayStart + 20 * 3_600_000L + 900_000L
        val afterLiveRes = ChannelTimelineResolver.resolveChannelAirState(
            channel = returnedChannel,
            movies = listOf(morningShow),
            nowMs = atEveningMs,
            isArabic = true
        )
        // Automatically enters eveningProgram instead of replaying expired morningShow
        assertEquals(ChannelAirSlotKind.SCHEDULED_PROGRAM, afterLiveRes.kind)
        assertNotNull(afterLiveRes.activeItem)
        assertEquals("برنامج المساء المباشر", afterLiveRes.activeItem?.title)
    }

    @Test
    fun `bumper duration clamps safely between 3s and 60s`() {
        assertEquals(10L, VyoraChannel(bumperDurationSec = 0L).resolvedBumperDurationSec())
        assertEquals(3L, VyoraChannel(bumperDurationSec = 1L).resolvedBumperDurationSec())
        assertEquals(15L, VyoraChannel(bumperDurationSec = 15L).resolvedBumperDurationSec())
        assertEquals(60L, VyoraChannel(bumperDurationSec = 180L).resolvedBumperDurationSec())
    }
}
