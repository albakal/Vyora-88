package com.example.live

import com.example.data.repository.LivePeerSignaling

/**
 * Pure, side-effect-free reconciliation helper for multi-viewer / multi-speaker WebRTC signaling.
 * Used by both LiveRoomScreen and ChannelEmbeddedLivePlayerCard to prevent stale PeerConnection lockouts,
 * handle concurrent viewers cleanly, and garbage-collect departed viewer slots.
 */
object LiveSignalingCoordinator {

    data class OutboundPeerDiff(
        val departedPeerIds: Set<String>,
        val peersNeedingOffer: List<LivePeerSignaling>,
        val peersWithAnswer: List<LivePeerSignaling>,
        val peersWithViewerIce: List<LivePeerSignaling>
    )

    data class InboundPeerDiff(
        val obsoletePeerIds: Set<String>,
        val staleSpeakersToClean: Set<String>,
        val peersNeedingAnswer: List<LivePeerSignaling>,
        val peersWithHostIce: List<LivePeerSignaling>
    )

    fun reconcileOutboundPeers(
        myUid: String,
        activeOutboundPeerIds: Set<String>,
        snapshotPeers: List<LivePeerSignaling>
    ): OutboundPeerDiff {
        val currentSnapshotDocIds = LinkedHashSet<String>(snapshotPeers.size)
        val needOffer = mutableListOf<LivePeerSignaling>()
        val hasAnswer = mutableListOf<LivePeerSignaling>()
        val hasIce = mutableListOf<LivePeerSignaling>()

        snapshotPeers.forEach { peer ->
            val peerDocId = peer.id.ifBlank { LivePeerSignaling.peerDocId(myUid, peer.viewerId) }
            if (peer.viewerId.isNotBlank() && peer.viewerId != myUid && peerDocId.isNotBlank()) {
                currentSnapshotDocIds.add(peerDocId)
                if (peer.status == "waiting" && peer.offerSdp.isBlank()) {
                    needOffer.add(peer.copy(id = peerDocId))
                }
                if (peer.answerSdp.isNotBlank()) {
                    hasAnswer.add(peer.copy(id = peerDocId))
                }
                if (peer.viewerCandidates.isNotEmpty()) {
                    hasIce.add(peer.copy(id = peerDocId))
                }
            }
        }

        val departed = activeOutboundPeerIds.filterTo(LinkedHashSet()) { it !in currentSnapshotDocIds }
        return OutboundPeerDiff(
            departedPeerIds = departed,
            peersNeedingOffer = needOffer,
            peersWithAnswer = hasAnswer,
            peersWithViewerIce = hasIce
        )
    }

    fun reconcileInboundPeers(
        myUid: String,
        defaultHostId: String,
        currentSpeakers: List<String>,
        activeRemoteVideoSpeakerIds: Set<String>,
        snapshotPeers: List<LivePeerSignaling>
    ): InboundPeerDiff {
        val obsoletePeers = LinkedHashSet<String>()
        val needAnswer = mutableListOf<LivePeerSignaling>()
        val hasHostIce = mutableListOf<LivePeerSignaling>()

        snapshotPeers.forEach { peer ->
            val spkId = peer.resolvedBroadcasterId(defaultHostId)
            val peerDocId = peer.id.ifBlank { LivePeerSignaling.peerDocId(spkId, myUid) }
            if (spkId.isNotBlank() && spkId != myUid && peerDocId.isNotBlank()) {
                if (currentSpeakers.isNotEmpty() && spkId !in currentSpeakers) {
                    obsoletePeers.add(peerDocId)
                } else {
                    if (peer.offerSdp.isNotBlank() && peer.answerSdp.isBlank()) {
                        needAnswer.add(peer.copy(id = peerDocId, broadcasterId = spkId))
                    }
                    if (peer.hostCandidates.isNotEmpty()) {
                        hasHostIce.add(peer.copy(id = peerDocId, broadcasterId = spkId))
                    }
                }
            }
        }

        val staleSpeakers = if (currentSpeakers.isNotEmpty()) {
            activeRemoteVideoSpeakerIds.filterTo(LinkedHashSet()) { it !in currentSpeakers }
        } else {
            emptySet()
        }

        return InboundPeerDiff(
            obsoletePeerIds = obsoletePeers,
            staleSpeakersToClean = staleSpeakers,
            peersNeedingAnswer = needAnswer,
            peersWithHostIce = hasHostIce
        )
    }

    fun shouldResetExistingSlot(
        existingBroadcasterId: String,
        existingStatus: String,
        existingOfferSdp: String,
        existingAnswerSdp: String,
        expectedBroadcasterId: String,
        forceReset: Boolean
    ): Boolean {
        if (forceReset) return true
        if (existingBroadcasterId != expectedBroadcasterId) return true
        // If a previous session already progressed past waiting/offered with an answer or completed state,
        // a newly mounted screen/session must reset the slot cleanly rather than reusing dead SDP.
        if (existingAnswerSdp.isNotBlank() || existingStatus == "connected" || existingStatus == "failed") {
            return true
        }
        // If an offer is already present when a brand-new screen joins, reset so the host issues a fresh offer
        // matching this newly created PeerConnection.
        if (existingStatus != "waiting" || existingOfferSdp.isNotBlank()) {
            return true
        }
        return false
    }
}
