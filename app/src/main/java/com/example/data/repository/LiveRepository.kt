package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AgencyCalculator
import com.example.data.model.GiftSplitCalculator
import com.example.data.model.LiveBattle
import com.example.data.model.LiveBattleInvite
import com.example.data.model.LiveComment
import com.example.data.model.LiveGift
import com.example.data.model.LiveGiftItem
import com.example.data.model.LiveStream
import com.example.data.model.UserProfile
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
import com.example.live.IceCandidatePayload
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

@IgnoreExtraProperties
data class LivePeerSignaling(
    @DocumentId val id: String = "",
    val broadcasterId: String = "",
    val viewerId: String = "",
    val viewerUsername: String = "",
    val status: String = "waiting",
    val sessionNonce: String = "",
    val offerSdp: String = "",
    val answerSdp: String = "",
    val hostCandidates: List<String> = emptyList(),
    val viewerCandidates: List<String> = emptyList()
) {
    fun resolvedBroadcasterId(defaultHostId: String): String =
        broadcasterId.ifBlank { defaultHostId }

    fun parsedHostCandidates(): List<IceCandidatePayload> = decodeIceList(hostCandidates)
    fun parsedViewerCandidates(): List<IceCandidatePayload> = decodeIceList(viewerCandidates)

    companion object {
        fun peerDocId(broadcasterId: String, receiverId: String): String =
            "${broadcasterId}__${receiverId}"

        fun encodeIce(c: IceCandidatePayload): String =
            "${c.sdpMid.replace("|", "_")}||${c.sdpMLineIndex}||${c.candidate}"

        fun decodeIceList(rawList: List<String>): List<IceCandidatePayload> =
            rawList.mapNotNull { line ->
                val parts = line.split("||", limit = 3)
                if (parts.size != 3) null
                else {
                    val mLine = parts[1].toIntOrNull() ?: return@mapNotNull null
                    IceCandidatePayload(sdpMid = parts[0], sdpMLineIndex = mLine, candidate = parts[2])
                }
            }
    }
}

class LiveRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val agencyRepo: AgencyRepository? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance(),
        agencyRepo = null
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun observeActiveStreams(): Flow<List<LiveStream>> =
        db.collection("live_streams")
            .whereEqualTo("isActive", true)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(LiveStream::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                    .filter { it.isPublicPlatformLive() }
                    .sortedByDescending { it.viewerCount }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "live_streams", auth)
                emit(emptyList())
            }

    fun observeStream(streamId: String): Flow<LiveStream?> =
        db.collection("live_streams").document(streamId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(LiveStream::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.GET, "live_streams/$streamId", auth)
                emit(null)
            }

    fun observeLiveComments(streamId: String): Flow<List<LiveComment>> =
        db.collection("live_streams").document(streamId).collection("comments")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(LiveComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "live_streams/$streamId/comments", auth)
                emit(emptyList())
            }

    fun observeLiveGifts(streamId: String): Flow<List<LiveGift>> =
        db.collection("live_streams").document(streamId).collection("gifts")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(LiveGift::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "live_streams/$streamId/gifts", auth)
                emit(emptyList())
            }

    fun observeOutboundPeers(streamId: String, broadcasterId: String): Flow<List<LivePeerSignaling>> =
        db.collection("live_streams").document(streamId).collection("peers")
            .whereEqualTo("broadcasterId", broadcasterId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(LivePeerSignaling::class.java)
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                emit(emptyList())
            }

    fun observeInboundPeers(streamId: String, receiverId: String): Flow<List<LivePeerSignaling>> =
        db.collection("live_streams").document(streamId).collection("peers")
            .whereEqualTo("viewerId", receiverId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(LivePeerSignaling::class.java)
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                emit(emptyList())
            }

    suspend fun ensureSpeakerReceiverSlot(
        streamId: String,
        broadcasterId: String,
        username: String,
        forceReset: Boolean = false
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        if (uid == broadcasterId || broadcasterId.isBlank() || streamId.isBlank()) return@runCatching
        val peerDocId = LivePeerSignaling.peerDocId(broadcasterId, uid)
        val docRef = db.collection("live_streams").document(streamId)
            .collection("peers").document(peerDocId)
        val existing = runCatching { docRef.get().await() }.getOrNull()
        if (existing != null && existing.exists()) {
            val shouldReset = com.example.live.LiveSignalingCoordinator.shouldResetExistingSlot(
                existingBroadcasterId = existing.getString("broadcasterId").orEmpty(),
                existingStatus = existing.getString("status").orEmpty(),
                existingOfferSdp = existing.getString("offerSdp").orEmpty(),
                existingAnswerSdp = existing.getString("answerSdp").orEmpty(),
                expectedBroadcasterId = broadcasterId,
                forceReset = forceReset
            )
            if (!shouldReset) return@runCatching
        }
        val newNonce = UUID.randomUUID().toString().replace("-", "").take(12)
        docRef.set(
            mapOf(
                "broadcasterId" to broadcasterId,
                "viewerId" to uid,
                "viewerUsername" to username.ifBlank { "viewer" }.take(50),
                "status" to "waiting",
                "sessionNonce" to newNonce,
                "offerSdp" to "",
                "answerSdp" to "",
                "hostCandidates" to emptyList<String>(),
                "viewerCandidates" to emptyList<String>(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }

    suspend fun publishHostOffer(
        streamId: String,
        peerDocId: String,
        offerSdp: String,
        sessionNonce: String = ""
    ): Result<Unit> = runCatching {
        requireUid()
        val docRef = db.collection("live_streams").document(streamId)
            .collection("peers").document(peerDocId)
        db.runTransaction { tx ->
            val snap = tx.get(docRef)
            if (!snap.exists()) return@runTransaction
            val currentNonce = snap.getString("sessionNonce").orEmpty()
            if (sessionNonce.isNotBlank() && currentNonce.isNotBlank() && currentNonce != sessionNonce) {
                return@runTransaction
            }
            tx.update(
                docRef,
                mapOf(
                    "offerSdp" to offerSdp.take(25000),
                    "status" to "offered",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }

    suspend fun publishViewerAnswer(
        streamId: String,
        peerDocId: String,
        answerSdp: String,
        sessionNonce: String = ""
    ): Result<Unit> = runCatching {
        requireUid()
        val docRef = db.collection("live_streams").document(streamId)
            .collection("peers").document(peerDocId)
        db.runTransaction { tx ->
            val snap = tx.get(docRef)
            if (!snap.exists()) return@runTransaction
            val currentNonce = snap.getString("sessionNonce").orEmpty()
            if (sessionNonce.isNotBlank() && currentNonce.isNotBlank() && currentNonce != sessionNonce) {
                return@runTransaction
            }
            tx.update(
                docRef,
                mapOf(
                    "answerSdp" to answerSdp.take(25000),
                    "status" to "connected",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }

    suspend fun appendIceCandidate(
        streamId: String,
        peerDocId: String,
        fromHost: Boolean,
        candidate: IceCandidatePayload
    ): Result<Unit> = runCatching {
        requireUid()
        val encoded = LivePeerSignaling.encodeIce(candidate).take(512)
        val field = if (fromHost) "hostCandidates" else "viewerCandidates"
        db.collection("live_streams").document(streamId)
            .collection("peers").document(peerDocId)
            .update(
                mapOf(
                    field to FieldValue.arrayUnion(encoded),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }

    suspend fun removePeerSlot(streamId: String, peerDocId: String) {
        runCatching {
            db.collection("live_streams").document(streamId)
                .collection("peers").document(peerDocId)
                .delete()
                .await()
        }
    }

    suspend fun removeAllInboundPeersForReceiver(streamId: String, receiverId: String) {
        runCatching {
            val snap = db.collection("live_streams").document(streamId)
                .collection("peers")
                .whereEqualTo("viewerId", receiverId)
                .get()
                .await()
            snap.documents.forEach { doc -> runCatching { doc.reference.delete().await() } }
        }
    }

    suspend fun removeAllOutboundPeersForBroadcaster(streamId: String, broadcasterId: String) {
        runCatching {
            val snap = db.collection("live_streams").document(streamId)
                .collection("peers")
                .whereEqualTo("broadcasterId", broadcasterId)
                .get()
                .await()
            snap.documents.forEach { doc -> runCatching { doc.reference.delete().await() } }
        }
    }

    suspend fun requestToJoinAsSpeaker(
        streamId: String,
        actor: UserProfile,
        audioOnly: Boolean = false
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val streamRef = db.collection("live_streams").document(streamId)
        val cleanName = actor.username.ifBlank { actor.displayName.ifBlank { "user_${uid.take(6)}" } }.take(50)
        db.runTransaction { tx ->
            val snap = tx.get(streamRef)
            require(snap.exists() && snap.getBoolean("isActive") == true) {
                "انتهى البث المباشر"
            }
            if (audioOnly) {
                val allowed = snap.getBoolean("allowAudioCallIns") ?: true
                require(allowed) { "المذيع أوقف استقبال المداخلات الصوتية حالياً" }
            }
            val hostId = snap.getString("hostId").orEmpty()
            @Suppress("UNCHECKED_CAST")
            val coHosts = (snap.get("coHostIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            require(uid != hostId && uid !in coHosts) {
                "أنت متحدث بالفعل في هذا البث"
            }
            require(coHosts.size < LiveStream.MAX_CO_HOSTS) {
                "البث مكتمل (الحد الأقصى ٤ متحدثين)"
            }
            @Suppress("UNCHECKED_CAST")
            val existingReqs = (snap.get("speakerRequestIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingAudioReqs = (snap.get("audioRequestIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingNames = (snap.get("speakerRequestNames") as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap()
                .orEmpty()
                .toMutableMap()

            val updatedReqs = (existingReqs + uid).distinct().take(50)
            val updatedAudioReqs = if (audioOnly) {
                (existingAudioReqs + uid).distinct().take(50)
            } else {
                existingAudioReqs.filterNot { it == uid }
            }
            existingNames[uid] = cleanName
            val boundedNames = updatedReqs.associateWith { existingNames[it] ?: "Guest" }
            tx.update(
                streamRef,
                mapOf(
                    "speakerRequestIds" to updatedReqs,
                    "speakerRequestNames" to boundedNames,
                    "audioRequestIds" to updatedAudioReqs
                )
            )
            hostId
        }.await().let { targetHostId ->
            if (targetHostId.isNotBlank()) {
                val msg = if (audioOnly) {
                    "طلب مداخلة صوتية في البث المباشر 🎙️"
                } else {
                    "طلب الانضمام كمتحدث في البث المباشر 🎥"
                }
                NotificationRepository.sendNotification(
                    db = db,
                    recipientId = targetHostId,
                    actor = actor,
                    type = "live_interaction",
                    targetId = streamId,
                    message = msg
                )
            }
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "live_streams/$streamId", auth)
    }

    suspend fun requestToJoinAsAudioCaller(streamId: String, actor: UserProfile): Result<Unit> =
        requestToJoinAsSpeaker(streamId = streamId, actor = actor, audioOnly = true)

    suspend fun setAudioCallInSettings(
        streamId: String,
        allowAudioCallIns: Boolean,
        hostAskingAudioInput: Boolean
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val streamRef = db.collection("live_streams").document(streamId)
        db.runTransaction { tx ->
            val snap = tx.get(streamRef)
            require(snap.exists() && snap.getString("hostId") == uid) {
                "Only host can manage audio call-ins"
            }
            tx.update(
                streamRef,
                mapOf(
                    "allowAudioCallIns" to allowAudioCallIns,
                    "hostAskingAudioInput" to (allowAudioCallIns && hostAskingAudioInput)
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "live_streams/$streamId", auth)
    }

    suspend fun cancelSpeakerRequest(streamId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val streamRef = db.collection("live_streams").document(streamId)
        db.runTransaction { tx ->
            val snap = tx.get(streamRef)
            if (!snap.exists()) return@runTransaction
            @Suppress("UNCHECKED_CAST")
            val existingReqs = (snap.get("speakerRequestIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingAudioReqs = (snap.get("audioRequestIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingNames = (snap.get("speakerRequestNames") as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap()
                .orEmpty()
            val updatedReqs = existingReqs.filterNot { it == uid }
            val updatedNames = existingNames.filterKeys { it != uid }
            tx.update(
                streamRef,
                mapOf(
                    "speakerRequestIds" to updatedReqs,
                    "speakerRequestNames" to updatedNames,
                    "audioRequestIds" to existingAudioReqs.filterNot { it == uid }
                )
            )
        }.await()
        Unit
    }

    suspend fun declineSpeakerRequest(streamId: String, targetUserId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val streamRef = db.collection("live_streams").document(streamId)
        db.runTransaction { tx ->
            val snap = tx.get(streamRef)
            require(snap.exists() && snap.getString("hostId") == uid) {
                "Only host can manage speaker requests"
            }
            @Suppress("UNCHECKED_CAST")
            val existingReqs = (snap.get("speakerRequestIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingAudioReqs = (snap.get("audioRequestIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingNames = (snap.get("speakerRequestNames") as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap()
                .orEmpty()
            tx.update(
                streamRef,
                mapOf(
                    "speakerRequestIds" to existingReqs.filterNot { it == targetUserId },
                    "speakerRequestNames" to existingNames.filterKeys { it != targetUserId },
                    "audioRequestIds" to existingAudioReqs.filterNot { it == targetUserId }
                )
            )
        }.await()
        Unit
    }

    suspend fun approveCoHost(
        streamId: String,
        targetUserId: String,
        targetUsername: String,
        targetAvatarUrl: String,
        hostActor: UserProfile?,
        audioOnly: Boolean? = null
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        require(targetUserId.isNotBlank() && targetUserId != uid)
        val cleanTargetName = targetUsername.trim().ifBlank { "guest_${targetUserId.take(5)}" }.take(50)
        val streamRef = db.collection("live_streams").document(streamId)
        var resolvedAudioOnly = audioOnly ?: false
        db.runTransaction { tx ->
            val snap = tx.get(streamRef)
            require(snap.exists() && snap.getString("hostId") == uid && snap.getBoolean("isActive") == true) {
                "Only active host can add co-hosts"
            }
            @Suppress("UNCHECKED_CAST")
            val kicked = (snap.get("kickedUserIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            require(targetUserId !in kicked) { "User is kicked from this stream" }

            @Suppress("UNCHECKED_CAST")
            val existingCoHosts = (snap.get("coHostIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            require(targetUserId in existingCoHosts || existingCoHosts.size < LiveStream.MAX_CO_HOSTS) {
                "MAX_SPEAKERS_REACHED"
            }
            @Suppress("UNCHECKED_CAST")
            val existingAudioSpeakers = (snap.get("audioOnlySpeakerIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingAudioReqs = (snap.get("audioRequestIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            resolvedAudioOnly = audioOnly ?: (targetUserId in existingAudioReqs)

            @Suppress("UNCHECKED_CAST")
            val existingNames = (snap.get("coHostNames") as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap()
                .orEmpty()
                .toMutableMap()
            @Suppress("UNCHECKED_CAST")
            val existingAvatars = (snap.get("coHostAvatars") as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap()
                .orEmpty()
                .toMutableMap()
            @Suppress("UNCHECKED_CAST")
            val existingReqs = (snap.get("speakerRequestIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingReqNames = (snap.get("speakerRequestNames") as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap()
                .orEmpty()

            val updatedCoHosts = (existingCoHosts + targetUserId).distinct().take(LiveStream.MAX_CO_HOSTS)
            val updatedAudioSpeakers = if (resolvedAudioOnly) {
                (existingAudioSpeakers + targetUserId).filter { it in updatedCoHosts }.distinct()
            } else {
                existingAudioSpeakers.filter { it in updatedCoHosts && it != targetUserId }
            }
            existingNames[targetUserId] = cleanTargetName
            existingAvatars[targetUserId] = targetAvatarUrl.take(2000)

            tx.update(
                streamRef,
                mapOf(
                    "coHostIds" to updatedCoHosts,
                    "coHostNames" to existingNames.filterKeys { it in updatedCoHosts },
                    "coHostAvatars" to existingAvatars.filterKeys { it in updatedCoHosts },
                    "audioOnlySpeakerIds" to updatedAudioSpeakers,
                    "speakerRequestIds" to existingReqs.filterNot { it == targetUserId },
                    "speakerRequestNames" to existingReqNames.filterKeys { it != targetUserId },
                    "audioRequestIds" to existingAudioReqs.filterNot { it == targetUserId }
                )
            )
        }.await()

        runCatching {
            val commentId = UUID.randomUUID().toString().replace("-", "")
            val joinText = if (resolvedAudioOnly) {
                "📞 انضم @$cleanTargetName في مداخلة صوتية!"
            } else {
                "🎙️ انضم @$cleanTargetName للبث كمشارك!"
            }
            streamRef.collection("comments").document(commentId).set(
                mapOf(
                    "streamId" to streamId,
                    "userId" to uid,
                    "username" to (hostActor?.username?.ifBlank { "Host" } ?: "Host").take(50),
                    "text" to joinText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "live_streams/$streamId", auth)
    }

    suspend fun removeCoHost(streamId: String, targetUserId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val streamRef = db.collection("live_streams").document(streamId)
        db.runTransaction { tx ->
            val snap = tx.get(streamRef)
            if (!snap.exists()) return@runTransaction
            val hostId = snap.getString("hostId").orEmpty()
            require(uid == hostId || uid == targetUserId) {
                "Not authorized to remove speaker"
            }
            @Suppress("UNCHECKED_CAST")
            val existingCoHosts = (snap.get("coHostIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingAudioSpeakers = (snap.get("audioOnlySpeakerIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingNames = (snap.get("coHostNames") as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap()
                .orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingAvatars = (snap.get("coHostAvatars") as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap()
                .orEmpty()

            tx.update(
                streamRef,
                mapOf(
                    "coHostIds" to existingCoHosts.filterNot { it == targetUserId },
                    "coHostNames" to existingNames.filterKeys { it != targetUserId },
                    "coHostAvatars" to existingAvatars.filterKeys { it != targetUserId },
                    "audioOnlySpeakerIds" to existingAudioSpeakers.filterNot { it == targetUserId }
                )
            )
        }.await()

        removeAllOutboundPeersForBroadcaster(streamId, targetUserId)
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "live_streams/$streamId", auth)
    }

    suspend fun startStream(
        host: UserProfile,
        title: String,
        channelId: String = ""
    ): Result<LiveStream> = runCatching {
        val uid = requireUid()
        val streamId = UUID.randomUUID().toString().replace("-", "")
        val channelName = "vyora_${uid.take(8)}_${streamId.take(8)}"
        val cleanChannelId = channelId.trim().take(128)
        val isChannelStream = cleanChannelId.isNotBlank()
        val resolvedUsername = host.username.ifBlank { "creator_${uid.take(6)}" }.take(50)
        val resolvedTitle = title.trim().ifBlank { "${host.displayName.ifBlank { resolvedUsername }} LIVE" }.take(150)

        // Ensure host wallet exists before starting so incoming viewer gifts never hit missing doc
        val walletRef = db.collection("wallets").document(uid)
        val walletSnap = runCatching { walletRef.get().await() }.getOrNull()
        if (walletSnap == null || !walletSnap.exists()) {
            runCatching {
                walletRef.set(
                    mapOf(
                        "userId" to uid,
                        "points" to 0L,
                        "balanceUsd" to 0.0,
                        "totalEarnedUsd" to 0.0,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        val streamRef = db.collection("live_streams").document(streamId)
        streamRef.set(
            mapOf(
                "hostId" to uid,
                "hostUsername" to resolvedUsername,
                "hostAvatarUrl" to host.avatarUrl.take(2000),
                "channelName" to channelName,
                "channelId" to cleanChannelId,
                "isChannelLive" to isChannelStream,
                "title" to resolvedTitle,
                "isActive" to true,
                "viewerCount" to 1L,
                "likesCount" to 0L,
                "giftsCount" to 0L,
                "giftsPointsTotal" to 0L,
                "kickedUserIds" to emptyList<String>(),
                "coHostIds" to emptyList<String>(),
                "coHostNames" to emptyMap<String, String>(),
                "coHostAvatars" to emptyMap<String, String>(),
                "speakerRequestIds" to emptyList<String>(),
                "speakerRequestNames" to emptyMap<String, String>(),
                "audioOnlySpeakerIds" to emptyList<String>(),
                "audioRequestIds" to emptyList<String>(),
                "allowAudioCallIns" to true,
                "hostAskingAudioInput" to false,
                "activePkStreamId" to "",
                "startedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        // Channel live broadcasts belong strictly inside that channel and never ping public platform Live followers
        if (!isChannelStream) {
            NotificationRepository.fanOutToFollowers(
                db = db,
                actor = host,
                type = "live",
                targetId = streamId,
                message = resolvedTitle
            )
        }

        val snap = streamRef.get().await()
        snap.toObject(LiveStream::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: LiveStream(
                id = streamId,
                hostId = uid,
                hostUsername = resolvedUsername,
                hostAvatarUrl = host.avatarUrl,
                channelName = channelName,
                channelId = cleanChannelId,
                isChannelLive = isChannelStream,
                title = resolvedTitle,
                isActive = true,
                viewerCount = 1L,
                likesCount = 0L,
                giftsCount = 0L,
                giftsPointsTotal = 0L,
                kickedUserIds = emptyList()
            )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.CREATE, "live_streams", auth)
    }

    suspend fun updateViewerCount(streamId: String, delta: Long): Result<Unit> = runCatching {
        requireUid()
        val step = if (delta >= 0L) 1L else -1L
        val streamRef = db.collection("live_streams").document(streamId)
        db.runTransaction { tx ->
            val snap = tx.get(streamRef)
            if (snap.exists() && snap.getBoolean("isActive") == true) {
                val cur = snap.getLong("viewerCount") ?: 0L
                val next = cur + step
                if (next >= 0L) {
                    tx.update(streamRef, mapOf("viewerCount" to next))
                }
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "live_streams/$streamId", auth)
    }

    suspend fun sendLiveLike(streamId: String): Result<Unit> = runCatching {
        requireUid()
        val streamRef = db.collection("live_streams").document(streamId)
        db.runTransaction { tx ->
            val snap = tx.get(streamRef)
            if (snap.exists() && snap.getBoolean("isActive") == true) {
                val cur = snap.getLong("likesCount") ?: 0L
                tx.update(streamRef, mapOf("likesCount" to cur + 1L))
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "live_streams/$streamId", auth)
    }

    suspend fun sendLiveComment(streamId: String, actor: UserProfile, text: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val trimmed = text.trim().take(300)
        require(trimmed.isNotEmpty())
        val commentId = UUID.randomUUID().toString().replace("-", "")
        db.collection("live_streams").document(streamId)
            .collection("comments").document(commentId)
            .set(
                mapOf(
                    "streamId" to streamId,
                    "userId" to uid,
                    "username" to actor.username.ifBlank { "creator" }.take(50),
                    "text" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.CREATE, "live_streams/$streamId/comments", auth)
    }

    suspend fun sendLiveGift(
        stream: LiveStream,
        sender: UserProfile,
        gift: LiveGiftItem,
        pointValueUsd: Double,
        hostSharePercent: Long = 75L,
        activeBattleStreamId: String = "",
        activeBattleId: String = "",
        battleTargetIsHost1: Boolean = true
    ): Result<LiveGift> = runCatching {
        val uid = requireUid()
        require(stream.hostId.isNotBlank() && stream.hostId != uid) {
            "لا يمكنك إرسال هدية لبثك الشخصي"
        }
        val streamRef = db.collection("live_streams").document(stream.id)
        val senderWalletRef = db.collection("wallets").document(uid)
        val hostWalletRef = db.collection("wallets").document(stream.hostId)
        val giftRecordId = UUID.randomUUID().toString().replace("-", "")
        val giftRef = streamRef.collection("gifts").document(giftRecordId)
        val senderTxRef = senderWalletRef.collection("transactions").document(UUID.randomUUID().toString().replace("-", ""))
        val hostTxRef = hostWalletRef.collection("transactions").document(UUID.randomUUID().toString().replace("-", ""))
        val appRevenueRef = db.collection("app_revenue").document(giftRecordId)

        val cleanBattleId = activeBattleId.trim()
        val resolvedBattleStreamId = activeBattleStreamId.trim().ifBlank { stream.id }
        val battleRef = if (cleanBattleId.isNotBlank()) {
            db.collection("live_streams").document(resolvedBattleStreamId)
                .collection("battles").document(cleanBattleId)
        } else {
            null
        }

        val split = GiftSplitCalculator.calculateSplit(
            pointsCost = gift.pointsCost,
            pointValueUsd = pointValueUsd,
            hostSharePercent = hostSharePercent
        )
        val cost = split.grossPoints
        val cleanSenderUsername = sender.username.ifBlank { "viewer_${uid.take(6)}" }.take(50)

        val agencyMemberRef = db.collection("agency_members").document(stream.hostId)
        val agencyLedgerRef = db.collection("agency_ledger").document(giftRecordId)

        db.runTransaction { tx ->
            val streamSnap = tx.get(streamRef)
            val senderWalletSnap = tx.get(senderWalletRef)
            val hostWalletSnap = tx.get(hostWalletRef)
            val memberSnap = tx.get(agencyMemberRef)
            val battleSnap = battleRef?.let { tx.get(it) }
            val linkedAgencyId = if (memberSnap.exists() && memberSnap.getString("status") == "active") {
                memberSnap.getString("agencyId").orEmpty()
            } else ""
            val agencyRef = if (linkedAgencyId.isNotBlank()) db.collection("agencies").document(linkedAgencyId) else null
            val agencySnap = agencyRef?.let { tx.get(it) }

            require(streamSnap.exists() && streamSnap.getBoolean("isActive") == true) {
                "انتهى البث المباشر"
            }

            val currentPoints = (senderWalletSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
            val currentBalanceUsd = (senderWalletSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
            require(senderWalletSnap.exists() && currentPoints >= cost) {
                "INSUFFICIENT_BALANCE:$currentPoints:$cost"
            }

            val curGiftsCount = streamSnap.getLong("giftsCount") ?: 0L
            val curGiftsPoints = streamSnap.getLong("giftsPointsTotal") ?: 0L
            val newSenderPoints = (currentPoints - cost).coerceAtLeast(0L)
            val newSenderUsd = Math.round(((currentBalanceUsd - split.grossAmountUsd).coerceAtLeast(0.0)) * 10000.0) / 10000.0

            val curHostPoints = (hostWalletSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
            val curHostUsd = (hostWalletSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
            val curHostTotalUsd = (hostWalletSnap.getDouble("totalEarnedUsd") ?: 0.0).coerceAtLeast(0.0)
            val newHostPoints = curHostPoints + split.hostPointsEarned
            val newHostUsd = Math.round((curHostUsd + split.hostAmountUsd) * 10000.0) / 10000.0
            val newHostTotalUsd = Math.round((curHostTotalUsd + split.hostAmountUsd) * 10000.0) / 10000.0

            tx.set(
                giftRef,
                mapOf(
                    "streamId" to stream.id,
                    "senderId" to uid,
                    "senderUsername" to cleanSenderUsername,
                    "senderAvatarUrl" to sender.avatarUrl.take(2000),
                    "hostId" to stream.hostId,
                    "giftId" to gift.id.take(60),
                    "giftName" to gift.nameAr.ifBlank { gift.nameEn }.take(80),
                    "giftEmoji" to gift.emoji.take(20),
                    "pointsCost" to cost,
                    "amountUsd" to split.grossAmountUsd,
                    "grossAmountUsd" to split.grossAmountUsd,
                    "hostSharePercent" to split.hostSharePercent,
                    "hostPointsEarned" to split.hostPointsEarned,
                    "hostAmountUsd" to split.hostAmountUsd,
                    "appSharePercent" to split.appSharePercent,
                    "appPointsEarned" to split.appPointsEarned,
                    "appAmountUsd" to split.appAmountUsd,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                senderWalletRef,
                mapOf(
                    "points" to newSenderPoints,
                    "balanceUsd" to newSenderUsd,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                senderTxRef,
                mapOf(
                    "userId" to uid,
                    "type" to "live_gift_sent",
                    "pointsDelta" to -cost,
                    "amountDelta" to -split.grossAmountUsd,
                    "description" to "إرسال هدية ${gift.emoji} ${gift.nameAr} إلى @${stream.hostUsername}".take(300),
                    "streamId" to stream.id,
                    "giftId" to giftRecordId,
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (hostWalletSnap.exists()) {
                tx.update(
                    hostWalletRef,
                    mapOf(
                        "points" to newHostPoints,
                        "balanceUsd" to newHostUsd,
                        "totalEarnedUsd" to newHostTotalUsd,
                        "lastGiftStreamId" to stream.id,
                        "lastGiftId" to giftRecordId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                tx.set(
                    hostWalletRef,
                    mapOf(
                        "userId" to stream.hostId,
                        "points" to split.hostPointsEarned,
                        "balanceUsd" to split.hostAmountUsd,
                        "totalEarnedUsd" to split.hostAmountUsd,
                        "lastGiftStreamId" to stream.id,
                        "lastGiftId" to giftRecordId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            tx.set(
                hostTxRef,
                mapOf(
                    "userId" to stream.hostId,
                    "type" to "live_gift_received",
                    "pointsDelta" to split.hostPointsEarned,
                    "amountDelta" to split.hostAmountUsd,
                    "description" to "هدية ${gift.emoji} ${gift.nameAr} من @$cleanSenderUsername (${split.hostSharePercent}%)".take(300),
                    "streamId" to stream.id,
                    "giftId" to giftRecordId,
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                appRevenueRef,
                mapOf(
                    "giftId" to giftRecordId,
                    "streamId" to stream.id,
                    "senderId" to uid,
                    "hostId" to stream.hostId,
                    "grossPoints" to cost,
                    "hostPoints" to split.hostPointsEarned,
                    "appPointsEarned" to split.appPointsEarned,
                    "appSharePercent" to split.appSharePercent,
                    "amountUsd" to split.appAmountUsd,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                streamRef,
                mapOf(
                    "giftsCount" to curGiftsCount + 1L,
                    "giftsPointsTotal" to curGiftsPoints + cost
                )
            )

            // Link gift directly to active PK Battle score in the exact same atomic transaction
            if (battleRef != null && battleSnap != null && battleSnap.exists() &&
                battleSnap.getString("status") == "active" && cost > 0L
            ) {
                val scoreField = if (battleTargetIsHost1) "score1" else "score2"
                val giftsField = if (battleTargetIsHost1) "giftsScore1" else "giftsScore2"
                val curBattleScore = battleSnap.getLong(scoreField) ?: 0L
                val curBattleGiftScore = battleSnap.getLong(giftsField) ?: 0L
                tx.update(
                    battleRef,
                    mapOf(
                        scoreField to curBattleScore + cost,
                        giftsField to curBattleGiftScore + cost,
                        "lastGiftId" to giftRecordId
                    )
                )
            }

            if (agencyRef != null && agencySnap != null && agencySnap.exists() && agencySnap.getString("status") == "active") {
                val commissionPercent = (agencySnap.getLong("commissionPercent") ?: 10L).coerceIn(0L, 50L)
                val commissionPts = AgencyCalculator.calculateCommissionPoints(cost, commissionPercent)
                val commissionUsd = AgencyCalculator.calculateUsd(commissionPts, pointValueUsd)
                val monthKey = AgencyCalculator.currentMonthKey()
                val managerUid = agencySnap.getString("managerUserId").orEmpty()
                val agencyName = agencySnap.getString("name").orEmpty().ifBlank { stream.hostUsername }

                val prevMemberMonth = memberSnap.getString("monthKey").orEmpty()
                val nextMemberMonthGifts = if (prevMemberMonth == monthKey) {
                    (memberSnap.getLong("monthGiftPoints") ?: 0L) + cost
                } else cost
                val nextMemberGiftsCount = (memberSnap.getLong("totalGiftsCount") ?: 0L) + 1L
                val nextMemberGiftPoints = (memberSnap.getLong("totalGiftPoints") ?: 0L) + cost
                val nextMemberHostEarnings = (memberSnap.getLong("hostEarningsPoints") ?: 0L) + split.hostPointsEarned
                val nextMemberCommission = (memberSnap.getLong("agencyCommissionPoints") ?: 0L) + commissionPts

                val prevAgencyMonth = agencySnap.getString("monthKey").orEmpty()
                val nextAgencyMonthGifts = if (prevAgencyMonth == monthKey) {
                    (agencySnap.getLong("monthGiftPoints") ?: 0L) + cost
                } else cost
                val nextAgencyGiftPoints = (agencySnap.getLong("totalGiftPoints") ?: 0L) + cost
                val nextAgencyCommission = (agencySnap.getLong("totalCommissionPoints") ?: 0L) + commissionPts
                val nextAgencyEarned = (agencySnap.getLong("totalEarnedPoints") ?: 0L) + commissionPts
                val nextAgencyBalance = (agencySnap.getLong("availableBalancePoints") ?: 0L) + commissionPts

                tx.update(
                    agencyMemberRef,
                    mapOf(
                        "monthKey" to monthKey,
                        "monthGiftPoints" to nextMemberMonthGifts,
                        "totalGiftsCount" to nextMemberGiftsCount,
                        "totalGiftPoints" to nextMemberGiftPoints,
                        "hostEarningsPoints" to nextMemberHostEarnings,
                        "agencyCommissionPoints" to nextMemberCommission,
                        "lastGiftStreamId" to stream.id,
                        "lastGiftId" to giftRecordId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    agencyRef,
                    mapOf(
                        "monthKey" to monthKey,
                        "monthGiftPoints" to nextAgencyMonthGifts,
                        "totalGiftPoints" to nextAgencyGiftPoints,
                        "totalCommissionPoints" to nextAgencyCommission,
                        "totalEarnedPoints" to nextAgencyEarned,
                        "availableBalancePoints" to nextAgencyBalance,
                        "lastGiftStreamId" to stream.id,
                        "lastGiftId" to giftRecordId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    agencyLedgerRef,
                    mapOf(
                        "agencyId" to linkedAgencyId,
                        "agencyName" to agencyName.take(100),
                        "managerUserId" to managerUid,
                        "type" to "commission",
                        "monthKey" to monthKey,
                        "hostUserId" to stream.hostId,
                        "hostUsername" to stream.hostUsername.take(50),
                        "senderId" to uid,
                        "streamId" to stream.id,
                        "giftId" to giftRecordId,
                        "grossPoints" to cost,
                        "ratePercent" to commissionPercent,
                        "pointsAmount" to commissionPts,
                        "amountUsd" to commissionUsd,
                        "description" to "عمولة هدية ${gift.emoji} (${commissionPercent}%) من بث @${stream.hostUsername}".take(400),
                        "status" to "credited",
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()

        NotificationRepository.sendNotification(
            db = db,
            recipientId = stream.hostId,
            actor = sender,
            type = "live_gift",
            targetId = stream.id,
            message = "أرسل هدية ${gift.emoji} ${gift.nameAr} (+${split.hostPointsEarned} نقطة)"
        )

        LiveGift(
            id = giftRecordId,
            streamId = stream.id,
            senderId = uid,
            senderUsername = cleanSenderUsername,
            senderAvatarUrl = sender.avatarUrl,
            hostId = stream.hostId,
            giftId = gift.id,
            giftName = gift.nameAr.ifBlank { gift.nameEn },
            giftEmoji = gift.emoji,
            pointsCost = cost,
            amountUsd = split.grossAmountUsd,
            grossAmountUsd = split.grossAmountUsd,
            hostSharePercent = split.hostSharePercent,
            hostPointsEarned = split.hostPointsEarned,
            hostAmountUsd = split.hostAmountUsd,
            appSharePercent = split.appSharePercent,
            appPointsEarned = split.appPointsEarned,
            appAmountUsd = split.appAmountUsd
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "live_streams/${stream.id}/gifts", auth)
    }

    suspend fun kickViewer(
        streamId: String,
        targetUserId: String,
        targetUsername: String,
        actor: UserProfile
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        require(targetUserId.isNotBlank() && targetUserId != uid) {
            "Cannot kick host"
        }
        val streamRef = db.collection("live_streams").document(streamId)
        db.runTransaction { tx ->
            val snap = tx.get(streamRef)
            require(snap.exists() && snap.getString("hostId") == uid) {
                "Only stream host can remove viewers"
            }
            @Suppress("UNCHECKED_CAST")
            val existingKicked = (snap.get("kickedUserIds") as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingCoHosts = (snap.get("coHostIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingCoNames = (snap.get("coHostNames") as? Map<*, *>)
                ?.entries?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }?.toMap().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingCoAvatars = (snap.get("coHostAvatars") as? Map<*, *>)
                ?.entries?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }?.toMap().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingReqs = (snap.get("speakerRequestIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            @Suppress("UNCHECKED_CAST")
            val existingReqNames = (snap.get("speakerRequestNames") as? Map<*, *>)
                ?.entries?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }?.toMap().orEmpty()

            val updatedKicked = (existingKicked + targetUserId).distinct().take(200)
            val curViewers = snap.getLong("viewerCount") ?: 1L
            val nextViewers = if (targetUserId !in existingKicked && curViewers > 1L) curViewers - 1L else curViewers
            tx.update(
                streamRef,
                mapOf(
                    "kickedUserIds" to updatedKicked,
                    "viewerCount" to nextViewers,
                    "coHostIds" to existingCoHosts.filterNot { it == targetUserId },
                    "coHostNames" to existingCoNames.filterKeys { it != targetUserId },
                    "coHostAvatars" to existingCoAvatars.filterKeys { it != targetUserId },
                    "speakerRequestIds" to existingReqs.filterNot { it == targetUserId },
                    "speakerRequestNames" to existingReqNames.filterKeys { it != targetUserId }
                )
            )
        }.await()

        removeAllInboundPeersForReceiver(streamId, targetUserId)
        removeAllOutboundPeersForBroadcaster(streamId, targetUserId)

        val cleanTarget = targetUsername.ifBlank { targetUserId.take(6) }.take(50)
        runCatching {
            val commentId = UUID.randomUUID().toString().replace("-", "")
            streamRef.collection("comments").document(commentId).set(
                mapOf(
                    "streamId" to streamId,
                    "userId" to uid,
                    "username" to actor.username.ifBlank { "Host" }.take(50),
                    "text" to "⛔ تم طرد @$cleanTarget من البث",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "live_streams/$streamId", auth)
    }

    suspend fun endStream(streamId: String): Result<Unit> = runCatching {
        requireUid()
        val streamRef = db.collection("live_streams").document(streamId)
        val snap = runCatching { streamRef.get().await() }.getOrNull()
        val wasActive = snap?.getBoolean("isActive") == true
        val hostId = snap?.getString("hostId").orEmpty()
        val startedAtMs = snap?.getTimestamp("startedAt")?.toDate()?.time ?: 0L

        streamRef.update(
            mapOf(
                "isActive" to false,
                "activePkStreamId" to "",
                "endedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        if (wasActive && hostId.isNotBlank() && startedAtMs > 0L) {
            val elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceIn(1L, 86_400L)
            runCatching { agencyRepo?.recordLiveSessionDurationForHost(hostId, elapsedSec) }
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "live_streams/$streamId", auth)
    }

    fun observeActiveBattle(streamId: String): Flow<LiveBattle?> =
        db.collection("live_streams").document(streamId).collection("battles")
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { doc ->
                        doc.toObject(LiveBattle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .filter { it.status == "active" || it.status == "result" }
                    .maxByOrNull { it.startedAtMs }
            }
            .catch { emit(null) }

    fun observeIncomingBattleInvites(userId: String): Flow<List<LiveBattleInvite>> =
        db.collection("live_battle_invites")
            .whereEqualTo("toUserId", userId)
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { doc ->
                        doc.toObject(LiveBattleInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .filter { it.status == "pending" }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { emit(emptyList()) }

    fun observeAcceptedSentBattleInvites(fromHostId: String): Flow<List<LiveBattleInvite>> =
        db.collection("live_battle_invites")
            .whereEqualTo("fromHostId", fromHostId)
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { doc ->
                        doc.toObject(LiveBattleInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .filter { it.status == "accepted" }
            }
            .catch { emit(emptyList()) }

    suspend fun sendBattleInvite(
        battleStreamId: String,
        fromHost: UserProfile,
        toUserId: String,
        toUsername: String,
        toAvatarUrl: String,
        toStreamId: String = "",
        durationSec: Long = LiveBattle.DEFAULT_DURATION_SEC
    ): Result<String> = runCatching {
        val uid = requireUid()
        require(toUserId.isNotBlank() && toUserId != uid) { "لا يمكنك دعوة نفسك لتحدي PK" }
        val inviteId = UUID.randomUUID().toString().replace("-", "")
        db.collection("live_battle_invites").document(inviteId)
            .set(
                mapOf(
                    "id" to inviteId,
                    "battleStreamId" to battleStreamId,
                    "fromHostId" to uid,
                    "fromHostUsername" to fromHost.username.ifBlank { "Host" }.take(50),
                    "fromHostAvatarUrl" to fromHost.avatarUrl.take(2000),
                    "toUserId" to toUserId,
                    "toUsername" to toUsername.ifBlank { "Challenger" }.take(50),
                    "toAvatarUrl" to toAvatarUrl.take(2000),
                    "toStreamId" to toStreamId,
                    "durationSec" to durationSec.coerceIn(30L, 600L),
                    "status" to "pending",
                    "battleId" to "",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        inviteId
    }

    suspend fun respondToBattleInvite(
        invite: LiveBattleInvite,
        accept: Boolean,
        myCurrentStreamId: String = ""
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val inviteRef = db.collection("live_battle_invites").document(invite.id)
        if (!accept) {
            inviteRef.update("status", "declined").await()
            return@runCatching
        }
        inviteRef.update("status", "accepted").await()
        val linkedStream = myCurrentStreamId.ifBlank { invite.toStreamId }
        if (linkedStream.isNotBlank() && linkedStream != invite.battleStreamId) {
            runCatching {
                db.collection("live_streams").document(linkedStream)
                    .update("activePkStreamId", invite.battleStreamId)
                    .await()
            }
        }
        Unit
    }

    suspend fun clearAcceptedBattleInvite(inviteId: String) {
        runCatching {
            db.collection("live_battle_invites").document(inviteId).delete().await()
        }
    }

    suspend fun startBattle(
        streamId: String,
        host1: UserProfile,
        host2Id: String,
        host2Username: String,
        host2AvatarUrl: String,
        durationSec: Long = LiveBattle.DEFAULT_DURATION_SEC,
        host2StreamId: String = ""
    ): Result<String> = runCatching {
        val uid = requireUid()
        require(host2Id.isNotBlank() && host2Id != uid) { "اختر منافساً صالحاً لبدء التحدي" }
        val cleanDuration = durationSec.coerceIn(30L, 600L)
        val battlesCol = db.collection("live_streams").document(streamId).collection("battles")

        // Close any leftover active/result battle on this stream first cleanly
        runCatching {
            val existingDocs = battlesCol.get().await()
            existingDocs.documents.forEach { d ->
                val st = d.getString("status").orEmpty()
                if (st == "active" || st == "result") {
                    runCatching {
                        d.reference.update(
                            mapOf(
                                "status" to "ended",
                                "remainingSec" to 0L
                            )
                        ).await()
                    }
                }
            }
        }

        val battleId = UUID.randomUUID().toString().replace("-", "")
        val battleRef = battlesCol.document(battleId)
        val nowMs = System.currentTimeMillis()
        battleRef.set(
            mapOf(
                "id" to battleId,
                "streamId" to streamId,
                "host1Id" to uid,
                "host1Username" to host1.username.ifBlank { "Host 1" }.take(50),
                "host1AvatarUrl" to host1.avatarUrl.take(2000),
                "host2Id" to host2Id,
                "host2Username" to host2Username.ifBlank { "Challenger" }.take(50),
                "host2AvatarUrl" to host2AvatarUrl.take(2000),
                "host2StreamId" to host2StreamId,
                "score1" to 0L,
                "score2" to 0L,
                "taps1" to 0L,
                "taps2" to 0L,
                "giftsScore1" to 0L,
                "giftsScore2" to 0L,
                "durationSec" to cleanDuration,
                "remainingSec" to cleanDuration,
                "status" to "active",
                "winnerId" to "",
                "lastGiftId" to "",
                "startedAtMs" to nowMs,
                "endedAtMs" to 0L,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        battleId
    }

    suspend fun sendTapBatch(
        streamId: String,
        battleId: String,
        isHost1: Boolean,
        tapCount: Long
    ): Result<Unit> = runCatching {
        requireUid()
        val count = tapCount.coerceIn(1L, 50L)
        val scoreField = if (isHost1) "score1" else "score2"
        val tapField = if (isHost1) "taps1" else "taps2"
        db.collection("live_streams").document(streamId)
            .collection("battles").document(battleId)
            .update(
                mapOf(
                    scoreField to FieldValue.increment(count),
                    tapField to FieldValue.increment(count)
                )
            )
            .await()
        Unit
    }

    suspend fun sendTap(streamId: String, battleId: String, isHost1: Boolean): Result<Unit> =
        sendTapBatch(streamId = streamId, battleId = battleId, isHost1 = isHost1, tapCount = 1L)

    suspend fun settleBattleResult(streamId: String, battle: LiveBattle): Result<Unit> = runCatching {
        val winnerId = battle.resolvedWinnerId()
        val nowMs = System.currentTimeMillis()
        val battleRef = db.collection("live_streams").document(streamId)
            .collection("battles").document(battle.id)

        battleRef.update(
            mapOf(
                "status" to "result",
                "remainingSec" to 0L,
                "winnerId" to winnerId,
                "endedAtMs" to nowMs
            )
        ).await()

        runCatching {
            db.collection("battle_history").document(battle.id).set(
                mapOf(
                    "id" to battle.id,
                    "streamId" to streamId,
                    "host1Id" to battle.host1Id,
                    "host1Username" to battle.host1Username,
                    "host2Id" to battle.host2Id,
                    "host2Username" to battle.host2Username,
                    "score1" to battle.score1,
                    "score2" to battle.score2,
                    "taps1" to battle.taps1,
                    "taps2" to battle.taps2,
                    "giftsScore1" to battle.giftsScore1,
                    "giftsScore2" to battle.giftsScore2,
                    "durationSec" to battle.durationSec,
                    "winnerId" to winnerId,
                    "startedAtMs" to battle.startedAtMs,
                    "endedAtMs" to nowMs,
                    "completedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }

    suspend fun endBattle(
        streamId: String,
        battleId: String,
        winnerId: String,
        host2StreamId: String = ""
    ): Result<Unit> = runCatching {
        val nowMs = System.currentTimeMillis()
        val battleRef = db.collection("live_streams").document(streamId)
            .collection("battles").document(battleId)
        val snap = runCatching { battleRef.get().await() }.getOrNull()
        val battleObj = snap?.toObject(LiveBattle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

        battleRef.update(
            mapOf(
                "status" to "ended",
                "remainingSec" to 0L,
                "winnerId" to winnerId,
                "endedAtMs" to nowMs
            )
        ).await()

        if (battleObj != null) {
            runCatching {
                db.collection("battle_history").document(battleId).set(
                    mapOf(
                        "id" to battleId,
                        "streamId" to streamId,
                        "host1Id" to battleObj.host1Id,
                        "host1Username" to battleObj.host1Username,
                        "host2Id" to battleObj.host2Id,
                        "host2Username" to battleObj.host2Username,
                        "score1" to battleObj.score1,
                        "score2" to battleObj.score2,
                        "taps1" to battleObj.taps1,
                        "taps2" to battleObj.taps2,
                        "giftsScore1" to battleObj.giftsScore1,
                        "giftsScore2" to battleObj.giftsScore2,
                        "durationSec" to battleObj.durationSec,
                        "winnerId" to winnerId,
                        "startedAtMs" to battleObj.startedAtMs,
                        "endedAtMs" to nowMs,
                        "completedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        val remoteStreamId = host2StreamId.ifBlank { battleObj?.host2StreamId.orEmpty() }
        if (remoteStreamId.isNotBlank() && remoteStreamId != streamId) {
            runCatching {
                db.collection("live_streams").document(remoteStreamId)
                    .update("activePkStreamId", "")
                    .await()
            }
        }
        Unit
    }
}
