package com.example

import com.example.data.local.VideoDraft
import com.example.data.local.VideoDraftJson
import com.example.data.model.LiveStream
import com.example.data.repository.LivePeerSignaling
import com.example.media.FaceFilterPreset
import com.example.security.APPCHECK_CONFIG_EPOCH
import com.example.security.AppCheckProviderMode
import com.example.security.isValidAppCheckDebugUuid
import com.example.security.resolveAppCheckProviderMode
import com.example.ui.live.LiveSpeakerSplitLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DraftsAndMultiHostLiveTest {

    @Test
    fun videoDraftJson_roundtripsAndUpsertsAndFiltersByUser() {
        val d1 = VideoDraft(
            id = "dft_1",
            userId = "user_a",
            videoFilePath = "/tmp/d1.mp4",
            coverFilePath = "/tmp/d1_cover.jpg",
            caption = "Summer sunrise edit",
            soundId = "snd_9",
            soundTitle = "Chill Beat",
            soundArtist = "DJ Vyora",
            soundAudioUrl = "https://cdn.example.com/beat.mp3",
            filterName = FaceFilterPreset.COOL_SHADES.name,
            beautyIntensity = 0.85f,
            originalVolume = 0.6f,
            musicVolume = 0.9f,
            durationSec = 24L,
            updatedAtMs = 1_000L
        )
        val d2Other = VideoDraft(
            id = "dft_2",
            userId = "user_b",
            videoFilePath = "/tmp/d2.mp4",
            caption = "Other user draft",
            updatedAtMs = 2_000L
        )
        val d3 = VideoDraft(
            id = "dft_3",
            userId = "user_a",
            videoFilePath = "/tmp/d3.mp4",
            caption = "Latest take",
            updatedAtMs = 3_000L
        )

        val encoded = VideoDraftJson.toJsonArray(listOf(d1, d2Other, d3))
        val decoded = VideoDraftJson.fromJsonArray(encoded)
        assertEquals(3, decoded.size)
        // Sorted descending by updatedAtMs
        assertEquals("dft_3", decoded[0].id)

        val userADrafts = VideoDraftJson.filterForUser(decoded, "user_a")
        assertEquals(listOf("dft_3", "dft_1"), userADrafts.map { it.id })
        val restoredD1 = userADrafts.last()
        assertEquals("Summer sunrise edit", restoredD1.caption)
        assertEquals(FaceFilterPreset.COOL_SHADES, restoredD1.resolvedFilterPreset())
        assertEquals(0.85f, restoredD1.beautyIntensity, 0.001f)
        assertEquals(0.6f, restoredD1.originalVolume, 0.001f)
        assertEquals(0.9f, restoredD1.musicVolume, 0.001f)
        assertEquals(24L, restoredD1.durationSec)

        // Updating existing draft replaces it without duplication and bumps order
        val updatedD1 = d1.copy(
            caption = "Edited caption",
            updatedAtMs = 5_000L,
            duetSourceVideoId = "vid_creator_99",
            duetSourceUsername = "creator_star",
            duetLayout = "top_bottom",
            isDuetComposed = true
        )
        val upserted = VideoDraftJson.upsertDraft(userADrafts, updatedD1)
        assertEquals(2, upserted.size)
        assertEquals("dft_1", upserted.first().id)
        assertEquals("Edited caption", upserted.first().caption)

        val duetReEncoded = VideoDraftJson.toJsonArray(upserted)
        val duetDecoded = VideoDraftJson.fromJsonArray(duetReEncoded).first()
        assertEquals("vid_creator_99", duetDecoded.duetSourceVideoId)
        assertEquals("creator_star", duetDecoded.duetSourceUsername)
        assertEquals("top_bottom", duetDecoded.duetLayout)
        assertTrue(duetDecoded.isDuetComposed)
    }

    @Test
    fun liveSpeakerSplitLayout_computesRowsForZeroToFourSpeakers() {
        assertTrue(LiveSpeakerSplitLayout.computeRows(emptyList(), false).isEmpty())

        assertEquals(
            listOf(listOf("h")),
            LiveSpeakerSplitLayout.computeRows(listOf("h"), isLandscapeOrWide = false)
        )

        assertEquals(
            listOf(listOf("h"), listOf("g1")),
            LiveSpeakerSplitLayout.computeRows(listOf("h", "g1"), isLandscapeOrWide = false)
        )
        assertEquals(
            listOf(listOf("h", "g1")),
            LiveSpeakerSplitLayout.computeRows(listOf("h", "g1"), isLandscapeOrWide = true)
        )

        assertEquals(
            listOf(listOf("h"), listOf("g1", "g2")),
            LiveSpeakerSplitLayout.computeRows(listOf("h", "g1", "g2"), isLandscapeOrWide = false)
        )
        assertEquals(
            listOf(listOf("h", "g1", "g2")),
            LiveSpeakerSplitLayout.computeRows(listOf("h", "g1", "g2"), isLandscapeOrWide = true)
        )

        assertEquals(
            listOf(listOf("h", "g1"), listOf("g2", "g3")),
            LiveSpeakerSplitLayout.computeRows(listOf("h", "g1", "g2", "g3", "extra5"), isLandscapeOrWide = false)
        )
    }

    @Test
    fun liveStream_activeSpeakerIdsAndPeerDocIdRespectMaxFourSpeakers() {
        val stream = LiveStream(
            id = "room1",
            hostId = "host_uid",
            hostUsername = "vyora_host",
            coHostIds = listOf("g1", "g2", "g3", "g4"),
            coHostNames = mapOf("g1" to "guest1", "g2" to "guest2", "g3" to "guest3")
        )
        val active = stream.activeSpeakerIds()
        assertEquals(4, active.size)
        assertEquals(listOf("host_uid", "g1", "g2", "g3"), active)
        assertTrue(stream.isSpeaker("host_uid"))
        assertTrue(stream.isSpeaker("g2"))
        assertFalse(stream.isSpeaker("viewer_x"))
        assertEquals("vyora_host", stream.speakerUsername("host_uid"))
        assertEquals("guest2", stream.speakerUsername("g2"))

        assertEquals("g1__viewer_x", LivePeerSignaling.peerDocId("g1", "viewer_x"))
    }

    @Test
    fun appCheckHelper_validatesDebugUuidAndEpoch() {
        assertTrue(APPCHECK_CONFIG_EPOCH >= 4)
        assertTrue(isValidAppCheckDebugUuid("12345678-1234-5678-9abc-def012345678"))
        assertFalse(isValidAppCheckDebugUuid("not-a-uuid"))
        assertFalse(isValidAppCheckDebugUuid("   "))

        assertEquals(
            AppCheckProviderMode.DEBUG_FROM_TRUSTED_SAVED,
            resolveAppCheckProviderMode(
                isDebugBuild = true,
                intentDebugToken = null,
                hasTrustedSavedDebugToken = true
            )
        )
    }
}
