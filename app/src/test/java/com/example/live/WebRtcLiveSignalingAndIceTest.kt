package com.example.live

import com.example.data.model.LiveStream
import com.example.data.repository.LivePeerSignaling
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebRtcLiveSignalingAndIceTest {

    @Test
    fun iceConfig_includesStunAndPublicTurnAcrossUdpTcpTls() {
        val descriptors = WebRtcIceConfig.resolveIceServerDescriptors(
            customTurnUrls = "",
            customTurnUsername = "",
            customTurnCredential = ""
        )
        val allUrls = descriptors.flatMap { it.urls }
        assertTrue(allUrls.any { it.startsWith("stun:stun.l.google.com:19302") })
        assertTrue(allUrls.any { it.startsWith("turn:openrelay.metered.ca:80") })
        assertTrue(allUrls.any { it.contains("transport=tcp") })
        assertTrue(allUrls.any { it.startsWith("turns:") })

        val turnWithCreds = descriptors.last()
        assertTrue(turnWithCreds.username.isNotBlank())
        assertTrue(turnWithCreds.credential.isNotBlank())
    }

    @Test
    fun iceConfig_ignoresPlaceholdersAndParsesCustomDedicatedTurnFirst() {
        assertNull(WebRtcIceConfig.parseCustomTurnSpec("YOUR_TURN_URL", "YOUR_USER", "YOUR_PASS"))
        assertNull(WebRtcIceConfig.parseCustomTurnSpec("", "", ""))

        val descriptors = WebRtcIceConfig.resolveIceServerDescriptors(
            customTurnUrls = "turn:turn.vyora.app:3478?transport=udp, turns:turn.vyora.app:5349?transport=tcp",
            customTurnUsername = "vyora_relay",
            customTurnCredential = "secret_pass_99"
        )
        assertNotNull(descriptors.firstOrNull())
        val custom = descriptors.first()
        assertEquals(
            listOf("turn:turn.vyora.app:3478?transport=udp", "turns:turn.vyora.app:5349?transport=tcp"),
            custom.urls
        )
        assertEquals("vyora_relay", custom.username)
        assertEquals("secret_pass_99", custom.credential)
    }

    @Test
    fun multiViewerSignaling_handlesConcurrentViewersDeparturesAndRejoins() {
        val hostUid = "host_1"
        val viewer1 = "viewer_a"
        val viewer2 = "viewer_b"
        val viewer3 = "viewer_c"

        val doc1 = LivePeerSignaling.peerDocId(hostUid, viewer1)
        val doc2 = LivePeerSignaling.peerDocId(hostUid, viewer2)
        val doc3 = LivePeerSignaling.peerDocId(hostUid, viewer3)

        // Two viewers waiting + one viewer answered with ICE candidates
        val outboundSnapshot = listOf(
            LivePeerSignaling(
                id = doc1,
                broadcasterId = hostUid,
                viewerId = viewer1,
                sessionNonce = "n1",
                status = "waiting",
                offerSdp = ""
            ),
            LivePeerSignaling(
                id = doc2,
                broadcasterId = hostUid,
                viewerId = viewer2,
                sessionNonce = "n2",
                status = "connected",
                offerSdp = "offer-v2",
                answerSdp = "answer-v2",
                viewerCandidates = listOf("0||0||candidate:1 1 udp 123 1.2.3.4 4000 typ srflx")
            ),
            LivePeerSignaling(
                id = doc3,
                broadcasterId = hostUid,
                viewerId = viewer3,
                sessionNonce = "n3",
                status = "waiting",
                offerSdp = ""
            )
        )

        // Viewer4 was previously connected on outboundPeerIds, now departed from Firestore
        val doc4Departed = LivePeerSignaling.peerDocId(hostUid, "viewer_departed")
        val outboundDiff = LiveSignalingCoordinator.reconcileOutboundPeers(
            myUid = hostUid,
            activeOutboundPeerIds = setOf(doc2, doc4Departed),
            snapshotPeers = outboundSnapshot
        )
        assertEquals(setOf(doc4Departed), outboundDiff.departedPeerIds)
        assertEquals(setOf(doc1, doc3), outboundDiff.peersNeedingOffer.map { it.id }.toSet())
        assertEquals(listOf(doc2), outboundDiff.peersWithAnswer.map { it.id })
        assertEquals(listOf(doc2), outboundDiff.peersWithViewerIce.map { it.id })

        // Viewer rejoin / stale offered slot detection guarantees fresh handshake instead of lockout
        assertTrue(
            LiveSignalingCoordinator.shouldResetExistingSlot(
                existingBroadcasterId = hostUid,
                existingStatus = "connected",
                existingOfferSdp = "old-offer",
                existingAnswerSdp = "old-answer",
                expectedBroadcasterId = hostUid,
                forceReset = false
            )
        )
        assertTrue(
            LiveSignalingCoordinator.shouldResetExistingSlot(
                existingBroadcasterId = hostUid,
                existingStatus = "offered",
                existingOfferSdp = "stale-offer",
                existingAnswerSdp = "",
                expectedBroadcasterId = hostUid,
                forceReset = false
            )
        )
        assertFalse(
            LiveSignalingCoordinator.shouldResetExistingSlot(
                existingBroadcasterId = hostUid,
                existingStatus = "waiting",
                existingOfferSdp = "",
                existingAnswerSdp = "",
                expectedBroadcasterId = hostUid,
                forceReset = false
            )
        )
        assertTrue(
            LiveSignalingCoordinator.shouldResetExistingSlot(
                existingBroadcasterId = hostUid,
                existingStatus = "waiting",
                existingOfferSdp = "",
                existingAnswerSdp = "",
                expectedBroadcasterId = hostUid,
                forceReset = true
            )
        )
    }

    @Test
    fun inboundSignaling_routesMultiSpeakerStreamsAndCleansRemovedCoHost() {
        val viewerUid = "viewer_vyora_tv"
        val hostUid = "channel_producer_2"
        val coHostUid = "cohost_9"
        val removedCoHostUid = "cohost_removed"

        val stream = LiveStream(
            id = "tv_stream_1",
            hostId = hostUid,
            coHostIds = listOf(coHostUid),
            isChannelLive = true
        )
        val activeSpeakers = stream.activeSpeakerIds()

        val inboundPeers = listOf(
            LivePeerSignaling(
                id = LivePeerSignaling.peerDocId(hostUid, viewerUid),
                broadcasterId = hostUid,
                viewerId = viewerUid,
                sessionNonce = "sn_host",
                status = "offered",
                offerSdp = "host-offer-sdp",
                hostCandidates = listOf("0||0||candidate:2 1 udp 123 10.0.0.2 5000 typ relay")
            ),
            LivePeerSignaling(
                id = LivePeerSignaling.peerDocId(coHostUid, viewerUid),
                broadcasterId = coHostUid,
                viewerId = viewerUid,
                sessionNonce = "sn_co",
                status = "offered",
                offerSdp = "cohost-offer-sdp"
            ),
            LivePeerSignaling(
                id = LivePeerSignaling.peerDocId(removedCoHostUid, viewerUid),
                broadcasterId = removedCoHostUid,
                viewerId = viewerUid,
                sessionNonce = "sn_old",
                status = "connected",
                offerSdp = "old",
                answerSdp = "old"
            )
        )

        val diff = LiveSignalingCoordinator.reconcileInboundPeers(
            myUid = viewerUid,
            defaultHostId = hostUid,
            currentSpeakers = activeSpeakers,
            activeRemoteVideoSpeakerIds = setOf(hostUid, removedCoHostUid),
            snapshotPeers = inboundPeers
        )
        assertEquals(setOf(LivePeerSignaling.peerDocId(removedCoHostUid, viewerUid)), diff.obsoletePeerIds)
        assertEquals(setOf(removedCoHostUid), diff.staleSpeakersToClean)
        assertEquals(2, diff.peersNeedingAnswer.size)
        assertEquals(1, diff.peersWithHostIce.size)
        assertEquals("sn_host", diff.peersNeedingAnswer.first().sessionNonce)
    }

    @Test
    fun preferVp8Codec_prioritizesVp8PayloadTypeInVideoMLine() {
        val sampleSdp = """
            v=0
            o=- 12345 2 IN IP4 127.0.0.1
            s=-
            t=0 0
            m=video 9 UDP/TLS/RTP/SAVPF 96 97 98 100
            c=IN IP4 0.0.0.0
            a=rtpmap:96 H264/90000
            a=rtpmap:97 H264/90000
            a=rtpmap:98 VP8/90000
            a=rtpmap:100 rtx/90000
        """.trimIndent().replace("\n", "\r\n")

        val modified = WebRtcLiveManager.preferVp8Codec(sampleSdp)
        assertTrue(modified.contains("m=video 9 UDP/TLS/RTP/SAVPF 98 96 97 100"))

        // Blank or non-video SDP returns input safely
        assertEquals("", WebRtcLiveManager.preferVp8Codec(""))
        assertEquals("v=0\r\nm=audio 9 UDP 111", WebRtcLiveManager.preferVp8Codec("v=0\r\nm=audio 9 UDP 111"))
    }
}
