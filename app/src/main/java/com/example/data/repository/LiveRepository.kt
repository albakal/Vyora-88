package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.LiveBattle
import com.example.data.model.LiveBattleInvite
import com.example.data.model.LiveComment
import com.example.data.model.LiveGift
import com.example.data.model.LiveGiftItem
import com.example.data.model.LiveStream
import com.example.data.model.UserProfile
import com.example.live.IceCandidatePayload
import com.example.live.LiveKitTokenSession
import com.example.live.SupabaseLiveClient
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Pure value class retained for deterministic unit tests and compatibility.
 * Live media transport now runs directly over LiveKit SFU + Supabase Realtime.
 */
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

/**
 * Live Streaming Repository backed exclusively by self-hosted Supabase (PostgreSQL + Realtime)
 * and LiveKit SFU Edge Bridge (`live-token`, `live-actions`, `live-gift`).
 *
 * Firebase `users`, `videos`, `wallets`, `agencies`, `channels`, and `notifications` remain
 * completely untouched on Firestore and are bridged server-side only where wallet/agency
 * settlement or notifications require them.
 */
class LiveRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val agencyRepo: AgencyRepository? = null,
    private val supabaseClient: SupabaseLiveClient = SupabaseLiveClient()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance(),
        agencyRepo = null,
        supabaseClient = SupabaseLiveClient()
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    private suspend fun requireFirebaseIdToken(): String {
        val user = auth.currentUser ?: throw IllegalStateException("User must be signed in.")
        val tokenResult = user.getIdToken(false).await()
        return tokenResult.token ?: throw IllegalStateException("Missing Firebase ID token.")
    }

    fun observeActiveStreams(): Flow<List<LiveStream>> = callbackFlow {
        val listener = db.collection("live_streams")
            .whereEqualTo("isActive", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("LiveRepository", "Firestore observeActiveStreams error: ${error.message}")
                    return@addSnapshotListener
                }
                val streams = snapshot?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(LiveStream::class.java)?.copy(id = doc.id)
                    }.getOrNull()
                }?.filter { it.isActive && it.isPublicPlatformLive() }
                    ?.sortedByDescending { it.viewerCount }
                    ?: emptyList()
                trySend(streams)
            }
        awaitClose { listener.remove() }
    }.catch { err ->
        if (err is CancellationException) throw err
        emit(emptyList())
    }

    fun observeLiveStreamsAdmin(limit: Int = 50): Flow<List<LiveStream>> = callbackFlow {
        val listener = db.collection("live_streams")
            .limit(limit.toLong())
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("LiveRepository", "Firestore observeLiveStreamsAdmin error: ${error.message}")
                    return@addSnapshotListener
                }
                val streams = snapshot?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(LiveStream::class.java)?.copy(id = doc.id)
                    }.getOrNull()
                }?.sortedByDescending { it.viewerCount }
                    ?: emptyList()
                trySend(streams)
            }
        awaitClose { listener.remove() }
    }.catch { err ->
        if (err is CancellationException) throw err
        emit(emptyList())
    }

    fun observeStream(streamId: String): Flow<LiveStream?> {
        if (streamId.isBlank()) return flowOf(null)
        return callbackFlow {
            val listener = db.collection("live_streams").document(streamId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w("LiveRepository", "Firestore observeStream error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null || !snapshot.exists()) {
                        trySend(null)
                        return@addSnapshotListener
                    }
                    val stream = runCatching {
                        snapshot.toObject(LiveStream::class.java)?.copy(id = snapshot.id)
                    }.getOrNull()
                    trySend(stream)
                }
            awaitClose { listener.remove() }
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(null)
        }
    }

    suspend fun fetchStreamOnce(streamId: String): LiveStream? {
        if (streamId.isBlank()) return null
        return runCatching {
            val snap = db.collection("live_streams").document(streamId).get().await()
            if (snap.exists()) {
                snap.toObject(LiveStream::class.java)?.copy(id = snap.id)
            } else {
                supabaseClient.fetchStream(streamId)
            }
        }.getOrNull()
    }

    fun observeLiveComments(streamId: String): Flow<List<LiveComment>> {
        if (streamId.isBlank()) return flowOf(emptyList())
        return callbackFlow {
            val listener = db.collection("live_streams").document(streamId)
                .collection("comments")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(100)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w("LiveRepository", "Firestore observeLiveComments error: ${error.message}")
                        return@addSnapshotListener
                    }
                    val comments = snapshot?.documents?.mapNotNull { doc ->
                        runCatching { doc.toObject(LiveComment::class.java)?.copy(id = doc.id) }.getOrNull()
                    } ?: emptyList()
                    trySend(comments)
                }
            awaitClose { listener.remove() }
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
    }

    fun observeLiveGifts(streamId: String): Flow<List<LiveGift>> {
        if (streamId.isBlank()) return flowOf(emptyList())
        return callbackFlow {
            val listener = db.collection("live_streams").document(streamId)
                .collection("gifts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w("LiveRepository", "Firestore observeLiveGifts error: ${error.message}")
                        return@addSnapshotListener
                    }
                    val gifts = snapshot?.documents?.mapNotNull { doc ->
                        runCatching { doc.toObject(LiveGift::class.java)?.copy(id = doc.id) }.getOrNull()
                    } ?: emptyList()
                    trySend(gifts)
                }
            awaitClose { listener.remove() }
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
    }

    suspend fun fetchLiveKitToken(streamId: String, username: String = ""): Result<LiveKitTokenSession> =
        runCatching {
            val cleanId = streamId.trim()
            require(cleanId.isNotBlank()) { "Stream ID is required" }
            val firebaseToken = requireFirebaseIdToken()
            val cleanUsername = username.trim().take(50)
            val payload = JSONObject().apply {
                put("streamId", cleanId)
                put("username", cleanUsername)
            }

            val resp = try {
                supabaseClient.postFunction(
                    functionName = "live-token",
                    firebaseIdToken = firebaseToken,
                    payload = payload
                )
            } catch (firstErr: Exception) {
                val errText = firstErr.message.orEmpty()
                val shouldAttemptHostResync = errText.contains("STREAM_NOT_FOUND", ignoreCase = true) ||
                    errText.contains("403", ignoreCase = true) ||
                    errText.contains("404", ignoreCase = true)
                val currentUid = auth.currentUser?.uid.orEmpty()
                val firestoreStream = if (shouldAttemptHostResync && currentUid.isNotBlank()) {
                    runCatching {
                        val snap = db.collection("live_streams").document(cleanId).get().await()
                        snap.toObject(LiveStream::class.java)?.copy(id = snap.id)
                    }.getOrNull()
                } else {
                    null
                }

                if (firestoreStream != null && firestoreStream.isActive && firestoreStream.hostId == currentUid) {
                    runCatching {
                        supabaseClient.postFunction(
                            functionName = "live-actions",
                            firebaseIdToken = firebaseToken,
                            payload = JSONObject().apply {
                                put("action", "start_stream")
                                put("streamId", cleanId)
                                put("channelId", firestoreStream.channelId.trim().take(128))
                                put("channelName", firestoreStream.channelName.trim().take(120))
                                put(
                                    "hostUsername",
                                    firestoreStream.hostUsername.ifBlank { cleanUsername.ifBlank { "creator_${currentUid.take(6)}" } }.take(50)
                                )
                                put("hostAvatarUrl", firestoreStream.hostAvatarUrl.take(2000))
                                put("title", firestoreStream.title.ifBlank { "LIVE" }.take(150))
                            }
                        )
                    }
                    supabaseClient.postFunction(
                        functionName = "live-token",
                        firebaseIdToken = firebaseToken,
                        payload = payload
                    )
                } else {
                    throw firstErr
                }
            }

            val parsed = SupabaseLiveClient.parseLiveKitTokenSession(resp)
            require(parsed.token.isNotBlank()) { "Empty LiveKit token returned" }
            parsed
        }

    suspend fun requestToJoinAsSpeaker(
        streamId: String,
        actor: UserProfile,
        audioOnly: Boolean = false
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val idToken = requireFirebaseIdToken()
        val cleanName = actor.username.ifBlank { actor.displayName.ifBlank { "user_${uid.take(6)}" } }.take(50)
        runCatching {
            val updates = mutableMapOf<String, Any>(
                "speakerRequestIds" to FieldValue.arrayUnion(uid),
                "speakerRequestNames.$uid" to cleanName
            )
            if (audioOnly) {
                updates["audioRequestIds"] = FieldValue.arrayUnion(uid)
            }
            db.collection("live_streams").document(streamId).update(updates).await()
        }
        val resp = runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "request_speaker")
                    put("streamId", streamId)
                    put("audioOnly", audioOnly)
                    put("username", cleanName)
                }
            )
        }.getOrNull()
        val targetHostId = resp?.optString("hostId").orEmpty().ifBlank {
            runCatching { db.collection("live_streams").document(streamId).get().await().getString("hostId") }.getOrNull().orEmpty()
        }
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
        Unit
    }

    suspend fun requestToJoinAsAudioCaller(streamId: String, actor: UserProfile): Result<Unit> =
        requestToJoinAsSpeaker(streamId = streamId, actor = actor, audioOnly = true)

    suspend fun setAudioCallInSettings(
        streamId: String,
        allowAudioCallIns: Boolean,
        hostAskingAudioInput: Boolean
    ): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        runCatching {
            db.collection("live_streams").document(streamId).update(
                mapOf(
                    "allowAudioCallIns" to allowAudioCallIns,
                    "hostAskingAudioInput" to (allowAudioCallIns && hostAskingAudioInput)
                )
            ).await()
        }
        runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "set_audio_callin_settings")
                    put("streamId", streamId)
                    put("allowAudioCallIns", allowAudioCallIns)
                    put("hostAskingAudioInput", allowAudioCallIns && hostAskingAudioInput)
                }
            )
        }
        Unit
    }

    suspend fun cancelSpeakerRequest(streamId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val idToken = requireFirebaseIdToken()
        runCatching {
            db.collection("live_streams").document(streamId).update(
                mapOf(
                    "speakerRequestIds" to FieldValue.arrayRemove(uid),
                    "audioRequestIds" to FieldValue.arrayRemove(uid)
                )
            ).await()
        }
        runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "cancel_speaker_request")
                    put("streamId", streamId)
                }
            )
        }
        Unit
    }

    suspend fun declineSpeakerRequest(streamId: String, targetUserId: String): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        runCatching {
            db.collection("live_streams").document(streamId).update(
                mapOf(
                    "speakerRequestIds" to FieldValue.arrayRemove(targetUserId),
                    "audioRequestIds" to FieldValue.arrayRemove(targetUserId)
                )
            ).await()
        }
        runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "decline_speaker_request")
                    put("streamId", streamId)
                    put("targetUserId", targetUserId)
                }
            )
        }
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
        val idToken = requireFirebaseIdToken()
        val cleanTargetName = targetUsername.trim().ifBlank { "guest_${targetUserId.take(5)}" }.take(50)
        runCatching {
            val updates = mutableMapOf<String, Any>(
                "coHostIds" to FieldValue.arrayUnion(targetUserId),
                "coHostNames.$targetUserId" to cleanTargetName,
                "coHostAvatars.$targetUserId" to targetAvatarUrl.take(2000),
                "speakerRequestIds" to FieldValue.arrayRemove(targetUserId),
                "audioRequestIds" to FieldValue.arrayRemove(targetUserId)
            )
            if (audioOnly == true) {
                updates["audioOnlySpeakerIds"] = FieldValue.arrayUnion(targetUserId)
            }
            db.collection("live_streams").document(streamId).update(updates).await()
        }
        runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "approve_cohost")
                    put("streamId", streamId)
                    put("targetUserId", targetUserId)
                    put("targetUsername", cleanTargetName)
                    put("targetAvatarUrl", targetAvatarUrl.take(2000))
                    put("hostUsername", (hostActor?.username?.ifBlank { "Host" } ?: "Host").take(50))
                    if (audioOnly != null) {
                        put("audioOnly", audioOnly)
                    }
                }
            )
        }
        Unit
    }

    suspend fun removeCoHost(streamId: String, targetUserId: String): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        runCatching {
            db.collection("live_streams").document(streamId).update(
                mapOf(
                    "coHostIds" to FieldValue.arrayRemove(targetUserId),
                    "audioOnlySpeakerIds" to FieldValue.arrayRemove(targetUserId)
                )
            ).await()
        }
        runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "remove_cohost")
                    put("streamId", streamId)
                    put("targetUserId", targetUserId)
                }
            )
        }
        Unit
    }

    suspend fun startStream(
        host: UserProfile,
        title: String,
        channelId: String = ""
    ): Result<LiveStream> = runCatching {
        val uid = requireUid()
        val idToken = requireFirebaseIdToken()
        val streamId = UUID.randomUUID().toString().replace("-", "")
        val channelName = "vyora_${uid.take(8)}_${streamId.take(8)}"
        val cleanChannelId = channelId.trim().take(128)
        val isChannelStream = cleanChannelId.isNotBlank()
        val resolvedUsername = host.username.ifBlank { "creator_${uid.take(6)}" }.take(50)
        val resolvedTitle = title.trim().ifBlank { "${host.displayName.ifBlank { resolvedUsername }} LIVE" }.take(150)

        // Ensure host wallet exists on Firebase before starting so incoming viewer gifts never hit missing doc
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

        val streamMap = mutableMapOf<String, Any>(
            "hostId" to uid,
            "hostUsername" to resolvedUsername,
            "hostAvatarUrl" to host.avatarUrl.take(2000),
            "channelName" to channelName,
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
            "startedAt" to FieldValue.serverTimestamp()
        )
        if (isChannelStream) {
            streamMap["channelId"] = cleanChannelId
            streamMap["isChannelLive"] = true
        } else {
            streamMap["isChannelLive"] = false
        }

        // Write directly to Firestore so all users discover active broadcasts immediately (<100ms)
        db.collection("live_streams").document(streamId).set(streamMap).await()

        val resp = runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "start_stream")
                    put("streamId", streamId)
                    put("channelId", cleanChannelId)
                    put("channelName", channelName)
                    put("hostUsername", resolvedUsername)
                    put("hostAvatarUrl", host.avatarUrl.take(2000))
                    put("title", resolvedTitle)
                }
            )
        }.getOrNull()

        // Channel live broadcasts belong strictly inside that channel and never ping public platform Live followers
        if (!isChannelStream) {
            runCatching {
                NotificationRepository.fanOutToFollowers(
                    db = db,
                    actor = host,
                    type = "live",
                    targetId = streamId,
                    message = resolvedTitle
                )
            }
        }

        resp?.optJSONObject("stream")?.let { SupabaseLiveClient.parseLiveStream(it) }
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
    }

    suspend fun updateViewerCount(streamId: String, delta: Long): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        runCatching {
            val streamRef = db.collection("live_streams").document(streamId)
            if (delta >= 0L) {
                streamRef.update("viewerCount", FieldValue.increment(1L)).await()
            } else {
                db.runTransaction { tx ->
                    val snap = tx.get(streamRef)
                    val cur = snap.getLong("viewerCount") ?: 0L
                    if (cur > 0L) {
                        tx.update(streamRef, "viewerCount", cur - 1L)
                    }
                }.await()
            }
        }
        runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "update_viewer_count")
                    put("streamId", streamId)
                    put("delta", if (delta >= 0L) 1L else -1L)
                }
            )
        }
        Unit
    }

    suspend fun sendLiveLike(streamId: String, count: Long = 1L): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        val safeCount = count.coerceIn(1L, 50L)
        db.collection("live_streams").document(streamId)
            .update("likesCount", FieldValue.increment(safeCount)).await()
        runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "send_like")
                    put("streamId", streamId)
                    put("count", safeCount)
                }
            )
        }
        Unit
    }

    suspend fun sendLiveComment(streamId: String, actor: UserProfile, text: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val idToken = requireFirebaseIdToken()
        val trimmed = text.trim().take(300)
        require(trimmed.isNotEmpty())
        val commentId = UUID.randomUUID().toString().replace("-", "")
        val commentMap = mapOf(
            "streamId" to streamId,
            "userId" to uid,
            "username" to actor.username.ifBlank { "creator" }.take(50),
            "text" to trimmed,
            "createdAt" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection("live_streams").document(streamId)
                .collection("comments").document(commentId)
                .set(commentMap).await()
        }
        runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "send_comment")
                    put("streamId", streamId)
                    put("username", actor.username.ifBlank { "creator" }.take(50))
                    put("text", trimmed)
                }
            )
        }
        Unit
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
        val idToken = requireFirebaseIdToken()
        val cleanSenderUsername = sender.username.ifBlank { "viewer_${uid.take(6)}" }.take(50)

        val resp = runCatching {
            supabaseClient.postFunction(
                functionName = "live-gift",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("streamId", stream.id)
                    put("giftId", gift.id.take(60))
                    put("giftName", gift.nameAr.ifBlank { gift.nameEn }.take(80))
                    put("giftEmoji", gift.emoji.take(20))
                    put("senderUsername", cleanSenderUsername)
                    put("senderAvatarUrl", sender.avatarUrl.take(2000))
                    put("pointsCost", gift.pointsCost)
                    put("pointValueUsd", pointValueUsd)
                    put("hostSharePercent", hostSharePercent)
                    put("activeBattleStreamId", activeBattleStreamId.trim())
                    put("activeBattleId", activeBattleId.trim())
                    put("battleTargetIsHost1", battleTargetIsHost1)
                }
            )
        }.getOrNull()

        val parsedGift = resp?.optJSONObject("gift")?.let { SupabaseLiveClient.parseLiveGift(it) }
            ?: run {
                val hostPts = (gift.pointsCost * hostSharePercent / 100L).coerceAtLeast(1L)
                val appPts = (gift.pointsCost - hostPts).coerceAtLeast(0L)
                val giftDocId = UUID.randomUUID().toString().replace("-", "")
                val streamRef = db.collection("live_streams").document(stream.id)
                val senderWalletRef = db.collection("wallets").document(uid)
                val giftRef = streamRef.collection("gifts").document(giftDocId)
                val giftMap = mapOf(
                    "streamId" to stream.id,
                    "hostId" to stream.hostId,
                    "giftId" to gift.id,
                    "giftName" to gift.nameAr.ifBlank { gift.nameEn },
                    "giftEmoji" to gift.emoji,
                    "senderId" to uid,
                    "senderUsername" to cleanSenderUsername,
                    "senderAvatarUrl" to sender.avatarUrl.take(2000),
                    "pointsCost" to gift.pointsCost,
                    "hostPointsEarned" to hostPts,
                    "appPointsEarned" to appPts,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.runTransaction { tx ->
                    val walletSnap = tx.get(senderWalletRef)
                    val curPts = walletSnap.getLong("points") ?: 0L
                    if (curPts < gift.pointsCost) {
                        throw IllegalStateException("رصيد النقاط غير كافٍ لإرسال هذه الهدية")
                    }
                    tx.update(senderWalletRef, "points", curPts - gift.pointsCost)
                    tx.set(giftRef, giftMap)
                    tx.update(
                        streamRef,
                        mapOf(
                            "giftsCount" to FieldValue.increment(1L),
                            "giftsPointsTotal" to FieldValue.increment(gift.pointsCost)
                        )
                    )
                }.await()
                LiveGift(
                    id = giftDocId,
                    streamId = stream.id,
                    senderId = uid,
                    senderUsername = cleanSenderUsername,
                    senderAvatarUrl = sender.avatarUrl,
                    hostId = stream.hostId,
                    giftId = gift.id,
                    giftName = gift.nameAr.ifBlank { gift.nameEn },
                    giftEmoji = gift.emoji,
                    pointsCost = gift.pointsCost,
                    amountUsd = gift.pointsCost * pointValueUsd,
                    grossAmountUsd = gift.pointsCost * pointValueUsd,
                    hostSharePercent = hostSharePercent,
                    hostPointsEarned = hostPts,
                    hostAmountUsd = hostPts * pointValueUsd,
                    appSharePercent = 100L - hostSharePercent,
                    appPointsEarned = appPts,
                    appAmountUsd = appPts * pointValueUsd
                )
            }

        runCatching {
            NotificationRepository.sendNotification(
                db = db,
                recipientId = stream.hostId,
                actor = sender,
                type = "live_gift",
                targetId = stream.id,
                message = "أرسل هدية ${gift.emoji} ${gift.nameAr} (+${parsedGift.hostPointsEarned} نقطة)"
            )
        }

        parsedGift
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
        val idToken = requireFirebaseIdToken()
        runCatching {
            db.collection("live_streams").document(streamId)
                .update("kickedUserIds", FieldValue.arrayUnion(targetUserId)).await()
        }
        runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "kick_viewer")
                    put("streamId", streamId)
                    put("targetUserId", targetUserId)
                    put("targetUsername", targetUsername.ifBlank { targetUserId.take(6) }.take(50))
                    put("actorUsername", actor.username.ifBlank { "Host" }.take(50))
                }
            )
        }
        Unit
    }

    suspend fun endStream(streamId: String): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        val streamRef = db.collection("live_streams").document(streamId)
        val snap = runCatching { streamRef.get().await() }.getOrNull()
        val fsWasActive = snap?.getBoolean("isActive") == true
        val fsHostId = snap?.getString("hostId").orEmpty()
        val fsStartedSec = snap?.getTimestamp("startedAt")?.seconds ?: 0L
        val fsElapsedSec = if (fsStartedSec > 0L) (System.currentTimeMillis() / 1000L - fsStartedSec).coerceAtLeast(0L) else 0L

        runCatching {
            streamRef.update(
                mapOf(
                    "isActive" to false,
                    "endedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        val resp = runCatching {
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "end_stream")
                    put("streamId", streamId)
                }
            )
        }.getOrNull()
        val wasActive = resp?.optBoolean("wasActive", false) == true || fsWasActive
        val hostId = resp?.optString("hostId").orEmpty().ifBlank { fsHostId }
        val elapsedSec = (resp?.optLong("elapsedSec", 0L) ?: 0L).takeIf { it > 0L } ?: fsElapsedSec
        if (wasActive && hostId.isNotBlank() && elapsedSec > 0L) {
            runCatching { agencyRepo?.recordLiveSessionDurationForHost(hostId, elapsedSec) }
        }
        Unit
    }

    fun observeActiveBattle(streamId: String): Flow<LiveBattle?> {
        if (streamId.isBlank()) return flowOf(null)
        return supabaseClient.observeRealtimeTable(
            table = "live_battles",
            filter = "stream_id=eq.$streamId",
            pollFallbackMs = 3_000L
        ) {
            supabaseClient.fetchActiveBattle(streamId)
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(null)
        }
    }

    fun observeIncomingBattleInvites(userId: String): Flow<List<LiveBattleInvite>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return supabaseClient.observeRealtimeTable(
            table = "live_battle_invites",
            filter = "to_user_id=eq.$userId",
            pollFallbackMs = 5_000L
        ) {
            supabaseClient.fetchIncomingBattleInvites(userId)
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
    }

    fun observeAcceptedSentBattleInvites(fromHostId: String): Flow<List<LiveBattleInvite>> {
        if (fromHostId.isBlank()) return flowOf(emptyList())
        return supabaseClient.observeRealtimeTable(
            table = "live_battle_invites",
            filter = "from_host_id=eq.$fromHostId",
            pollFallbackMs = 5_000L
        ) {
            supabaseClient.fetchAcceptedSentBattleInvites(fromHostId)
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
    }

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
        val idToken = requireFirebaseIdToken()
        val resp = supabaseClient.postFunction(
            functionName = "live-actions",
            firebaseIdToken = idToken,
            payload = JSONObject().apply {
                put("action", "send_battle_invite")
                put("battleStreamId", battleStreamId)
                put("fromHostUsername", fromHost.username.ifBlank { "Host" }.take(50))
                put("fromHostAvatarUrl", fromHost.avatarUrl.take(2000))
                put("toUserId", toUserId)
                put("toUsername", toUsername.ifBlank { "Challenger" }.take(50))
                put("toAvatarUrl", toAvatarUrl.take(2000))
                put("toStreamId", toStreamId)
                put("durationSec", durationSec.coerceIn(30L, 600L))
            }
        )
        resp.optString("inviteId")
    }

    suspend fun respondToBattleInvite(
        invite: LiveBattleInvite,
        accept: Boolean,
        myCurrentStreamId: String = ""
    ): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        supabaseClient.postFunction(
            functionName = "live-actions",
            firebaseIdToken = idToken,
            payload = JSONObject().apply {
                put("action", "respond_battle_invite")
                put("inviteId", invite.id)
                put("accept", accept)
                put("linkedStreamId", myCurrentStreamId.ifBlank { invite.toStreamId })
            }
        )
        Unit
    }

    suspend fun clearAcceptedBattleInvite(inviteId: String) {
        runCatching {
            val idToken = requireFirebaseIdToken()
            supabaseClient.postFunction(
                functionName = "live-actions",
                firebaseIdToken = idToken,
                payload = JSONObject().apply {
                    put("action", "clear_accepted_battle_invite")
                    put("inviteId", inviteId)
                }
            )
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
        val idToken = requireFirebaseIdToken()
        val resp = supabaseClient.postFunction(
            functionName = "live-actions",
            firebaseIdToken = idToken,
            payload = JSONObject().apply {
                put("action", "start_battle")
                put("streamId", streamId)
                put("host1Username", host1.username.ifBlank { "Host 1" }.take(50))
                put("host1AvatarUrl", host1.avatarUrl.take(2000))
                put("host2Id", host2Id)
                put("host2Username", host2Username.ifBlank { "Challenger" }.take(50))
                put("host2AvatarUrl", host2AvatarUrl.take(2000))
                put("host2StreamId", host2StreamId)
                put("durationSec", durationSec.coerceIn(30L, 600L))
            }
        )
        resp.optString("battleId")
    }

    suspend fun sendTapBatch(
        streamId: String,
        battleId: String,
        isHost1: Boolean,
        tapCount: Long
    ): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        supabaseClient.postFunction(
            functionName = "live-actions",
            firebaseIdToken = idToken,
            payload = JSONObject().apply {
                put("action", "send_tap_batch")
                put("streamId", streamId)
                put("battleId", battleId)
                put("isHost1", isHost1)
                put("tapCount", tapCount.coerceIn(1L, 50L))
            }
        )
        Unit
    }

    suspend fun sendTap(streamId: String, battleId: String, isHost1: Boolean): Result<Unit> =
        sendTapBatch(streamId = streamId, battleId = battleId, isHost1 = isHost1, tapCount = 1L)

    suspend fun settleBattleResult(streamId: String, battle: LiveBattle): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        supabaseClient.postFunction(
            functionName = "live-actions",
            firebaseIdToken = idToken,
            payload = JSONObject().apply {
                put("action", "settle_battle_result")
                put("streamId", streamId)
                put("battleId", battle.id)
                put("winnerId", battle.resolvedWinnerId())
            }
        )
        Unit
    }

    suspend fun endBattle(
        streamId: String,
        battleId: String,
        winnerId: String,
        host2StreamId: String = ""
    ): Result<Unit> = runCatching {
        val idToken = requireFirebaseIdToken()
        supabaseClient.postFunction(
            functionName = "live-actions",
            firebaseIdToken = idToken,
            payload = JSONObject().apply {
                put("action", "end_battle")
                put("streamId", streamId)
                put("battleId", battleId)
                put("winnerId", winnerId)
                put("host2StreamId", host2StreamId)
            }
        )
        Unit
    }
}
