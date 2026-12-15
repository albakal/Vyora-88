package com.example.live

import com.example.data.model.LiveBattle
import com.example.data.model.LiveStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseLiveMigrationTest {

    @Test
    fun liveBackendConfig_rejectsPlaceholdersAndNormalizesUrls() {
        assertNull(
            LiveBackendConfig.resolveEndpoints(
                rawSupabaseUrl = "YOUR_SUPABASE_LIVE_URL",
                rawSupabaseAnonKey = "anon_abc",
                rawLiveKitWsUrl = "wss://live.vyora.example/livekit"
            )
        )
        assertNull(
            LiveBackendConfig.resolveEndpoints(
                rawSupabaseUrl = "https://live.vyora.example",
                rawSupabaseAnonKey = "YOUR_ANON_KEY",
                rawLiveKitWsUrl = ""
            )
        )
        assertNull(
            LiveBackendConfig.resolveEndpoints(
                rawSupabaseUrl = "ftp://invalid-scheme.example",
                rawSupabaseAnonKey = "anon_valid_123",
                rawLiveKitWsUrl = ""
            )
        )

        val resolvedDerived = LiveBackendConfig.resolveEndpoints(
            rawSupabaseUrl = "https://live.vyora.example/",
            rawSupabaseAnonKey = "eyJhbGciOiJIUzI1NiJ9.test",
            rawLiveKitWsUrl = ""
        )
        assertNotNull(resolvedDerived)
        assertEquals("https://live.vyora.example", resolvedDerived!!.supabaseBaseUrl)
        assertEquals("https://live.vyora.example/rest/v1", resolvedDerived.restBaseUrl)
        assertEquals("https://live.vyora.example/functions/v1", resolvedDerived.functionsBaseUrl)
        assertEquals("wss://live.vyora.example/livekit", resolvedDerived.livekitWsUrl)
        assertEquals(
            "wss://live.vyora.example/realtime/v1/websocket?apikey=eyJhbGciOiJIUzI1NiJ9.test&vsn=1.0.0",
            resolvedDerived.realtimeWebSocketUrl()
        )

        val resolvedCustomLk = LiveBackendConfig.resolveEndpoints(
            rawSupabaseUrl = "https://live.vyora.example",
            rawSupabaseAnonKey = "sb_publishable_sample_key_12345",
            rawLiveKitWsUrl = "wss://sfu.vyora.example/"
        )
        assertEquals("wss://sfu.vyora.example", resolvedCustomLk?.livekitWsUrl)
        assertFalse(SupabaseLiveClient.isJwtToken("sb_publishable_sample_key_12345"))
        assertTrue(SupabaseLiveClient.isJwtToken("eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiYW5vbiJ9.sig"))
    }

    @Test
    fun supabaseTimestampAndLiveModels_preserveAllLiveFeatures() {
        val ts = SupabaseLiveClient.parseIsoTimestamp("2026-12-15T08:00:00Z")
        assertNotNull(ts)
        assertTrue(ts!!.seconds > 0L)
        assertNull(SupabaseLiveClient.parseIsoTimestamp("null"))
        assertNull(SupabaseLiveClient.parseIsoTimestamp(""))

        val publicStream = LiveStream(
            id = "stream_1",
            hostId = "host_u1",
            hostUsername = "amina_live",
            channelName = "vyora_host_stream_1",
            channelId = "",
            isChannelLive = false,
            title = "سهرة موسيقية مباشرة",
            isActive = true,
            viewerCount = 42L,
            coHostIds = listOf("co_u1", "audio_u2"),
            coHostNames = mapOf("co_u1" to "Omar", "audio_u2" to "Salma"),
            audioOnlySpeakerIds = listOf("audio_u2")
        )
        assertTrue(publicStream.isPublicPlatformLive())
        assertEquals(listOf("host_u1", "co_u1", "audio_u2"), publicStream.activeSpeakerIds())
        assertEquals("Omar", publicStream.speakerUsername("co_u1"))
        assertTrue(publicStream.isAudioOnlySpeaker("audio_u2"))
        assertFalse(publicStream.isAudioOnlySpeaker("co_u1"))

        val channelStream = publicStream.copy(isChannelLive = true, channelId = "ch_tv_1")
        assertFalse(channelStream.isPublicPlatformLive())

        val battle = LiveBattle(
            id = "b1",
            streamId = "stream_1",
            host1Id = "host_u1",
            host2Id = "host_u2",
            score1 = 1200L,
            score2 = 900L,
            durationSec = LiveBattle.DEFAULT_DURATION_SEC,
            status = "active"
        )
        assertEquals("host_u1", battle.resolvedWinnerId())

        val tokenSession = LiveKitTokenSession(
            token = "jwt_lk_token",
            roomName = "vyora_host_stream_1",
            role = "cohost_audio",
            canPublish = true,
            canPublishSources = listOf("microphone")
        )
        assertEquals("cohost_audio", tokenSession.role)
        assertTrue(tokenSession.canPublish)
        assertFalse("camera" in tokenSession.canPublishSources)
    }
}
