package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.UserProfile
import com.example.data.model.VyoraChatPresence
import com.example.data.model.VyoraChatReport
import com.example.data.model.VyoraChatRoomDoc
import com.example.data.model.VyoraChatUserProfile
import com.example.data.model.VyoraPrivateChat
import com.example.data.model.VyoraPrivateMessage
import com.example.data.model.VyoraPublicRoomMessage
import com.example.data.model.VyoraRankConfig
import com.example.data.model.VyoraRankDefaults
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance()
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun observeConversations(userId: String): Flow<List<Conversation>> =
        db.collection("conversations")
            .whereArrayContains("participantIds", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "conversations", auth)
                emit(emptyList())
            }

    fun observeMessages(conversationId: String, currentUserId: String): Flow<List<ChatMessage>> =
        db.collection("conversations").document(conversationId).collection("messages")
            .whereArrayContains("participantIds", currentUserId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "conversations/$conversationId/messages", auth)
                emit(emptyList())
            }

    fun observePublicRoomMessages(roomId: String): Flow<List<VyoraPublicRoomMessage>> {
        val cleanRoomId = roomId.trim().ifBlank { "room_global" }
        return db.collection("vyora_chat_rooms").document(cleanRoomId).collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(200)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VyoraPublicRoomMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedBy {
                    it.createdAtMs.takeIf { ms -> ms > 0L }
                        ?: (it.createdAt?.toDate()?.time ?: 0L)
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "vyora_chat_rooms/$cleanRoomId/messages", auth)
                emit(emptyList())
            }
    }

    suspend fun sendPublicRoomMessage(
        roomId: String,
        senderName: String,
        senderAvatarUrl: String,
        text: String,
        replyToMessageId: String = "",
        replyToSenderName: String = "",
        replyToText: String = "",
        replyToType: String = "text",
        mentionedUserIds: List<String> = emptyList(),
        mentionedNames: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanRoomId = roomId.trim().ifBlank { "room_global" }.take(128)
        val cleanText = text.trim().take(2000)
        require(cleanText.isNotEmpty()) { "Message text cannot be empty." }
        val safeName = senderName.trim().ifBlank { "عضو فيورا" }.take(80)
        val safeAvatar = senderAvatarUrl.trim().take(2000).let {
            if (it.startsWith("https://")) it else ""
        }
        val cleanReplyId = replyToMessageId.trim().take(128)
        val cleanReplySender = replyToSenderName.trim().take(80)
        val cleanReplyText = replyToText.trim().take(300)
        val cleanReplyType = replyToType.trim().takeIf { it in listOf("", "text", "image", "video", "audio") } ?: "text"
        val cleanMentionIds = mentionedUserIds.map { it.trim().take(128) }.filter { it.isNotBlank() }.distinct().take(30)
        val cleanMentionNames = mentionedNames.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(30)

        val msgId = UUID.randomUUID().toString().replace("-", "")
        db.collection("vyora_chat_rooms").document(cleanRoomId)
            .collection("messages").document(msgId)
            .set(
                mapOf(
                    "roomId" to cleanRoomId,
                    "senderId" to uid,
                    "senderName" to safeName,
                    "senderAvatarUrl" to safeAvatar,
                    "type" to "text",
                    "text" to cleanText,
                    "replyToMessageId" to cleanReplyId,
                    "replyToSenderName" to cleanReplySender,
                    "replyToText" to cleanReplyText,
                    "replyToType" to cleanReplyType,
                    "mentionedUserIds" to cleanMentionIds,
                    "mentionedNames" to cleanMentionNames,
                    "likedBy" to emptyList<String>(),
                    "createdAtMs" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_chat_rooms/$roomId/messages", auth)
    }

    suspend fun editPublicRoomMessage(
        roomId: String,
        messageId: String,
        newText: String,
        allowedWindowMinutes: Long = 15L
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanRoomId = roomId.trim().ifBlank { "room_global" }.take(128)
        val cleanMsgId = messageId.trim().take(128)
        val cleanText = newText.trim().take(2000)
        require(cleanMsgId.isNotEmpty()) { "Invalid message id." }
        require(cleanText.isNotEmpty()) { "Message text cannot be empty." }

        val msgRef = db.collection("vyora_chat_rooms").document(cleanRoomId)
            .collection("messages").document(cleanMsgId)

        db.runTransaction { tx ->
            val snap = tx.get(msgRef)
            require(snap.exists()) { "Message does not exist." }
            val senderId = snap.getString("senderId").orEmpty()
            require(senderId == uid) { "You can only edit your own messages." }

            val createdAtMs = snap.getLong("createdAtMs")
                ?: (snap.getTimestamp("createdAt")?.toDate()?.time ?: 0L)
            val now = System.currentTimeMillis()
            val windowMs = allowedWindowMinutes.coerceIn(5L, 30L) * 60_000L
            if (createdAtMs > 0L) {
                val ageMs = now - createdAtMs
                require(ageMs <= windowMs) { "انتهت مهلة تعديل الرسالة" }
            }

            tx.update(
                msgRef,
                mapOf(
                    "text" to cleanText,
                    "isEdited" to true,
                    "editedAtMs" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_chat_rooms/$roomId/messages/$messageId", auth)
    }

    suspend fun togglePublicRoomMessageLike(
        roomId: String,
        messageId: String
    ): Result<Boolean> = runCatching {
        val uid = requireUid()
        val cleanRoomId = roomId.trim().ifBlank { "room_global" }.take(128)
        val cleanMsgId = messageId.trim().take(128)
        require(cleanMsgId.isNotEmpty()) { "Invalid message id." }
        val msgRef = db.collection("vyora_chat_rooms").document(cleanRoomId)
            .collection("messages").document(cleanMsgId)
        val nowLiked = db.runTransaction { tx ->
            val snap = tx.get(msgRef)
            require(snap.exists()) { "Message not found." }
            val existing = (snap.get("likedBy") as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotBlank() } }
                ?.distinct()
                .orEmpty()
            val willLike = uid !in existing
            val updated = if (willLike) existing + uid else existing.filterNot { it == uid }
            tx.update(msgRef, "likedBy", updated)
            willLike
        }.await()
        nowLiked
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_chat_rooms/$roomId/messages/$messageId", auth)
    }

    fun observeVyoraChatPresences(): Flow<List<VyoraChatPresence>> =
        db.collection("vyora_chat_presence")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VyoraChatPresence::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "vyora_chat_presence", auth)
                emit(emptyList())
            }

    suspend fun updateVyoraChatPresence(
        displayName: String,
        username: String,
        avatarUrl: String,
        isVerified: Boolean,
        inChat: Boolean,
        currentRoomId: String
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val safeName = displayName.trim().ifBlank { "عضو فيورا" }.take(80)
        val safeUsername = username.trim().take(60)
        val safeAvatar = avatarUrl.trim().take(2000).let {
            if (it.startsWith("https://")) it else ""
        }
        val safeRoomId = currentRoomId.trim().take(128)
        db.collection("vyora_chat_presence").document(uid)
            .set(
                mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "username" to safeUsername,
                    "avatarUrl" to safeAvatar,
                    "isVerified" to isVerified,
                    "inChat" to inChat,
                    "currentRoomId" to safeRoomId,
                    "lastActiveMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_chat_presence", auth)
    }

    suspend fun getOrCreateConversation(peerId: String): Result<String> = runCatching {
        val uid = requireUid()
        val cleanPeerId = peerId.trim()
        require(cleanPeerId.isNotEmpty() && cleanPeerId != uid) { "Invalid conversation recipient" }
        val sorted = listOf(uid, cleanPeerId).sorted()
        val convId = "${sorted[0]}_${sorted[1]}"
        val convRef = db.collection("conversations").document(convId)
        val snap = withTimeoutOrNull(2500L) {
            runCatching { convRef.get().await() }.getOrNull()
        }
        if (snap == null || !snap.exists()) {
            val createAttempt = withTimeoutOrNull(2500L) {
                runCatching {
                    convRef.set(
                        mapOf(
                            "participantIds" to sorted,
                            "lastMessage" to "",
                            "lastMessageType" to "text",
                            "lastSenderId" to uid,
                            "lastMessageAt" to FieldValue.serverTimestamp(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            val err = createAttempt?.exceptionOrNull()
            if (err is CancellationException) throw err
            if (err is FirebaseFirestoreException &&
                err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            ) {
                throw err
            }
        }
        convId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "conversations", auth)
    }

    suspend fun sendMessage(
        conversationId: String,
        participantIds: List<String>,
        actor: UserProfile,
        type: String,
        text: String = "",
        mediaUrl: String = "",
        audioDurationMs: Long = 0L
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val resolvedParticipants = participantIds.distinct().take(2).let {
            if (it.size == 2) it else listOf(uid, uid)
        }
        val cleanType = if (type in listOf("text", "image", "video", "audio")) type else "text"
        val cleanText = text.trim().take(2000)
        val cleanMedia = mediaUrl.trim().take(2000)
        val preview = when (cleanType) {
            "image" -> "[Photo]"
            "video" -> "[Video]"
            "audio" -> "[Voice Note]"
            else -> cleanText
        }.take(200)

        val convRef = db.collection("conversations").document(conversationId)
        val convSnap = convRef.get().await()
        if (!convSnap.exists()) {
            convRef.set(
                mapOf(
                    "participantIds" to resolvedParticipants,
                    "lastMessage" to preview,
                    "lastMessageType" to cleanType,
                    "lastSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        val msgId = UUID.randomUUID().toString().replace("-", "")
        val msgRef = convRef.collection("messages").document(msgId)
        val batch = db.batch()
        batch.set(
            msgRef,
            mapOf(
                "senderId" to uid,
                "participantIds" to resolvedParticipants,
                "type" to cleanType,
                "text" to cleanText,
                "mediaUrl" to cleanMedia,
                "audioDurationMs" to audioDurationMs.coerceIn(0L, 600000L),
                "readBy" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            convRef,
            mapOf(
                "lastMessage" to preview,
                "lastMessageType" to cleanType,
                "lastSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()

        val peerId = resolvedParticipants.firstOrNull { it != uid }.orEmpty()
        if (peerId.isNotBlank()) {
            runCatching {
                val notifId = NotificationRepository.newNotificationId()
                db.collection("notifications").document(notifId).set(
                    mapOf(
                        "recipientId" to peerId,
                        "actorId" to uid,
                        "actorUsername" to actor.username.take(50),
                        "actorAvatarUrl" to actor.avatarUrl.take(2000),
                        "type" to "message",
                        "targetId" to conversationId,
                        "message" to preview.ifBlank { "sent a message" },
                        "isRead" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "conversations/$conversationId/messages", auth)
    }

    suspend fun markMessageRead(conversationId: String, message: ChatMessage): Result<Unit> = runCatching {
        val uid = requireUid()
        if (uid !in message.readBy && message.senderId != uid) {
            val nextReadBy = (message.readBy + uid).distinct().take(2)
            db.collection("conversations").document(conversationId)
                .collection("messages").document(message.id)
                .update(mapOf("readBy" to nextReadBy))
                .await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "conversations/$conversationId/messages/${message.id}", auth)
    }

    suspend fun deleteConversationAndCollectMediaUrls(conversationId: String): Result<List<String>> = runCatching {
        val uid = requireUid()
        val cleanId = conversationId.trim()
        val convRef = db.collection("conversations").document(cleanId)
        val collectedMediaUrls = mutableListOf<String>()
        runCatching {
            val msgSnap = convRef.collection("messages")
                .whereArrayContains("participantIds", uid)
                .limit(500)
                .get()
                .await()
            msgSnap.documents.forEach { d ->
                d.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedMediaUrls.add(it) }
            }
            msgSnap.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }
        convRef.delete().await()
        collectedMediaUrls.distinct()
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "conversations/$conversationId", auth)
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> =
        deleteConversationAndCollectMediaUrls(conversationId).map { }

    // --- Cloud-Synced Vyora Chat Rooms ---

    fun observeVyoraChatRooms(): Flow<List<VyoraChatRoomDoc>> =
        db.collection("vyora_chat_rooms")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VyoraChatRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "vyora_chat_rooms", auth)
                emit(emptyList())
            }

    suspend fun createVyoraRoom(
        roomId: String,
        name: String,
        thumbnailUrl: String,
        type: String,
        minRank: Int = 1
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanId = roomId.trim().take(128)
        val cleanName = name.trim().take(80)
        require(cleanId.isNotEmpty() && cleanName.isNotEmpty()) { "Invalid room metadata" }
        val safeThumb = thumbnailUrl.trim().take(2000).let {
            if (it.startsWith("https://")) it else ""
        }
        val cleanType = if (type == "country") "country" else "public"
        db.collection("vyora_chat_rooms").document(cleanId)
            .set(
                mapOf(
                    "name" to cleanName,
                    "thumbnailUrl" to safeThumb,
                    "type" to cleanType,
                    "createdBy" to uid,
                    "minRank" to minRank.coerceIn(1, 20),
                    "isActive" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_chat_rooms", auth)
    }

    suspend fun deleteVyoraRoom(roomId: String): Result<Unit> = runCatching {
        requireUid()
        val cleanId = roomId.trim().take(128)
        db.collection("vyora_chat_rooms").document(cleanId).delete().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "vyora_chat_rooms/$roomId", auth)
    }

    suspend fun hideBuiltInVyoraRoom(roomId: String, name: String, type: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanId = roomId.trim().take(128)
        db.collection("vyora_chat_rooms").document(cleanId)
            .set(
                mapOf(
                    "name" to name.trim().ifBlank { cleanId }.take(80),
                    "thumbnailUrl" to "",
                    "type" to if (type == "country") "country" else "public",
                    "createdBy" to uid,
                    "minRank" to 1,
                    "isActive" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_chat_rooms/$roomId", auth)
    }

    // --- Vyora Ranks 1-20 & Chat User Profiles ---

    fun observeVyoraRankConfigs(): Flow<List<VyoraRankConfig>> =
        db.collection("admin_settings").document("vyora_ranks")
            .snapshots()
            .map { snap ->
                VyoraRankDefaults.parseFromFirestoreMap(snap.data)
            }
            .catch { err ->
                if (err is CancellationException) throw err
                emit(VyoraRankDefaults.defaultConfigs())
            }

    suspend fun adminSaveVyoraRankConfigs(configs: List<VyoraRankConfig>): Result<Unit> = runCatching {
        val uid = requireUid()
        val payload = VyoraRankDefaults.toFirestorePayload(configs, updatedBy = uid)
        db.collection("admin_settings").document("vyora_ranks")
            .set(payload)
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/vyora_ranks", auth)
    }

    suspend fun adminUpdateUserRank(targetUserId: String, rank: Int): Result<Unit> = runCatching {
        requireUid()
        val cleanTarget = targetUserId.trim()
        require(cleanTarget.isNotEmpty()) { "Invalid target userId" }
        val safeRank = VyoraRankDefaults.normalizeRank(rank)
        val batch = db.batch()
        val profileRef = db.collection("profiles").document(cleanTarget)
        batch.update(
            profileRef,
            mapOf(
                "vyoraRank" to safeRank,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        val chatProfileRef = db.collection("vyora_chat_profiles").document(cleanTarget)
        val chatSnap = runCatching { chatProfileRef.get().await() }.getOrNull()
        if (chatSnap != null && chatSnap.exists()) {
            batch.update(
                chatProfileRef,
                mapOf(
                    "rank" to safeRank,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "profiles/$targetUserId", auth)
    }

    fun observeVyoraChatProfiles(): Flow<List<VyoraChatUserProfile>> =
        db.collection("vyora_chat_profiles")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VyoraChatUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "vyora_chat_profiles", auth)
                emit(emptyList())
            }

    suspend fun upsertVyoraChatUserProfile(
        name: String,
        pseudonym: String,
        birthdate: String,
        age: Int,
        country: String,
        avatarUri: String,
        selectedRoomId: String
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val safeAvatar = avatarUri.trim().take(2000).let {
            if (it.startsWith("https://")) it else ""
        }
        db.collection("vyora_chat_profiles").document(uid)
            .set(
                mapOf(
                    "userId" to uid,
                    "name" to name.trim().ifBlank { "عضو فيورا" }.take(80),
                    "pseudonym" to pseudonym.trim().take(60),
                    "birthdate" to birthdate.trim().take(32),
                    "age" to age.coerceIn(0, 120),
                    "country" to country.trim().take(64),
                    "avatarUri" to safeAvatar,
                    "selectedRoomId" to selectedRoomId.trim().ifBlank { "room_global" }.take(128),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                com.google.firebase.firestore.SetOptions.merge()
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_chat_profiles/$auth", auth)
    }

    // --- Strictly Isolated Vyora Chat 1-on-1 Private Messaging (Separate from Platform Messages) ---

    fun observeVyoraPrivateChats(userId: String): Flow<List<VyoraPrivateChat>> {
        if (userId.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("vyora_private_chats")
            .whereArrayContains("participantIds", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VyoraPrivateChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.lastMessageAtMs }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "vyora_private_chats", auth)
                emit(emptyList())
            }
    }

    fun observeVyoraPrivateMessages(chatId: String, currentUserId: String): Flow<List<VyoraPrivateMessage>> {
        if (chatId.isBlank() || currentUserId.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("vyora_private_chats").document(chatId).collection("messages")
            .whereArrayContains("participantIds", currentUserId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VyoraPrivateMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAtMs }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "vyora_private_chats/$chatId/messages", auth)
                emit(emptyList())
            }
    }

    suspend fun openVyoraPrivateChatWith(
        peerId: String,
        selfName: String,
        selfAvatarUrl: String,
        peerName: String,
        peerAvatarUrl: String
    ): Result<String> = runCatching {
        val uid = requireUid()
        val cleanPeerId = peerId.trim()
        require(cleanPeerId.isNotEmpty() && cleanPeerId != uid) { "Invalid private chat peer" }
        val sorted = listOf(uid, cleanPeerId).sorted()
        val chatId = "${sorted[0]}_${sorted[1]}"
        val ref = db.collection("vyora_private_chats").document(chatId)
        val snap = runCatching { ref.get().await() }.getOrNull()
        val safeSelfAvatar = selfAvatarUrl.trim().take(2000).let { if (it.startsWith("https://")) it else "" }
        val safePeerAvatar = peerAvatarUrl.trim().take(2000).let { if (it.startsWith("https://")) it else "" }
        if (snap == null || !snap.exists()) {
            ref.set(
                mapOf(
                    "participantIds" to sorted,
                    "participantNames" to mapOf(
                        uid to selfName.trim().ifBlank { "عضو فيورا" }.take(80),
                        cleanPeerId to peerName.trim().ifBlank { "عضو فيورا" }.take(80)
                    ),
                    "participantAvatars" to mapOf(
                        uid to safeSelfAvatar,
                        cleanPeerId to safePeerAvatar
                    ),
                    "lastMessage" to "",
                    "lastMessageId" to "",
                    "lastMessageType" to "text",
                    "lastSenderId" to "",
                    "lastMessageAtMs" to 0L,
                    "unreadCounts" to mapOf(uid to 0L, cleanPeerId to 0L),
                    "clearedAtMsBy" to mapOf(uid to 0L, cleanPeerId to 0L),
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val prevNames = (snap.get("participantNames") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap().orEmpty().toMutableMap()
            val prevAvatars = (snap.get("participantAvatars") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap().orEmpty().toMutableMap()
            if (selfName.isNotBlank()) prevNames[uid] = selfName.trim().take(80)
            if (peerName.isNotBlank()) prevNames[cleanPeerId] = peerName.trim().take(80)
            if (safeSelfAvatar.isNotBlank()) prevAvatars[uid] = safeSelfAvatar
            if (safePeerAvatar.isNotBlank()) prevAvatars[cleanPeerId] = safePeerAvatar
            ref.update(
                mapOf(
                    "participantNames" to prevNames,
                    "participantAvatars" to prevAvatars,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        chatId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_private_chats", auth)
    }

    suspend fun sendVyoraPrivateMessage(
        chatId: String,
        participantIds: List<String>,
        senderName: String,
        senderAvatarUrl: String,
        type: String,
        text: String = "",
        mediaUrl: String = "",
        audioDurationMs: Long = 0L,
        replyToMessageId: String = "",
        replyToSenderName: String = "",
        replyToText: String = "",
        replyToType: String = "text",
        mentionedUserIds: List<String> = emptyList(),
        mentionedNames: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val resolvedParticipants = participantIds.distinct().take(2)
        require(resolvedParticipants.size == 2 && uid in resolvedParticipants) { "Invalid private chat participants" }
        val peerId = resolvedParticipants.first { it != uid }
        val cleanType = if (type in listOf("text", "image", "video", "audio")) type else "text"
        val cleanText = text.trim().take(2000)
        val cleanMedia = mediaUrl.trim().take(2000).let { if (it.startsWith("https://")) it else "" }
        val safeSenderName = senderName.trim().ifBlank { "عضو فيورا" }.take(80)
        val safeSenderAvatar = senderAvatarUrl.trim().take(2000).let { if (it.startsWith("https://")) it else "" }
        val cleanReplyId = replyToMessageId.trim().take(128)
        val cleanReplySender = replyToSenderName.trim().take(80)
        val cleanReplyText = replyToText.trim().take(300)
        val cleanReplyType = replyToType.trim().takeIf { it in listOf("", "text", "image", "video", "audio") } ?: "text"
        val cleanMentionIds = mentionedUserIds.map { it.trim().take(128) }.filter { it.isNotBlank() }.distinct().take(30)
        val cleanMentionNames = mentionedNames.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(30)
        val preview = when (cleanType) {
            "image" -> "📷 صورة"
            "video" -> "🎬 فيديو"
            "audio" -> "🎙️ رسالة صوتية"
            else -> cleanText
        }.take(200)

        val nowMs = System.currentTimeMillis()
        val msgId = UUID.randomUUID().toString().replace("-", "")
        val chatRef = db.collection("vyora_private_chats").document(chatId)
        val msgRef = chatRef.collection("messages").document(msgId)

        db.runTransaction { tx ->
            val chatSnap = tx.get(chatRef)
            val prevNames = (chatSnap.get("participantNames") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap().orEmpty().toMutableMap()
            val prevAvatars = (chatSnap.get("participantAvatars") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? String)?.let { vs -> ks to vs } } }
                ?.toMap().orEmpty().toMutableMap()
            val prevUnread = (chatSnap.get("unreadCounts") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? Number)?.toLong()?.let { vs -> ks to vs } } }
                ?.toMap().orEmpty().toMutableMap()

            prevNames[uid] = safeSenderName
            if (safeSenderAvatar.isNotBlank()) prevAvatars[uid] = safeSenderAvatar
            prevUnread[peerId] = ((prevUnread[peerId] ?: 0L).coerceAtLeast(0L) + 1L)
            prevUnread[uid] = 0L

            tx.set(
                msgRef,
                mapOf(
                    "chatId" to chatId,
                    "senderId" to uid,
                    "senderName" to safeSenderName,
                    "senderAvatarUrl" to safeSenderAvatar,
                    "participantIds" to resolvedParticipants,
                    "type" to cleanType,
                    "text" to cleanText,
                    "mediaUrl" to cleanMedia,
                    "audioDurationMs" to audioDurationMs.coerceIn(0L, 600000L),
                    "replyToMessageId" to cleanReplyId,
                    "replyToSenderName" to cleanReplySender,
                    "replyToText" to cleanReplyText,
                    "replyToType" to cleanReplyType,
                    "mentionedUserIds" to cleanMentionIds,
                    "mentionedNames" to cleanMentionNames,
                    "likedBy" to emptyList<String>(),
                    "createdAtMs" to nowMs,
                    "readBy" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (chatSnap.exists()) {
                tx.update(
                    chatRef,
                    mapOf(
                        "participantNames" to prevNames,
                        "participantAvatars" to prevAvatars,
                        "lastMessage" to preview,
                        "lastMessageId" to msgId,
                        "lastMessageType" to cleanType,
                        "lastSenderId" to uid,
                        "lastMessageAtMs" to nowMs,
                        "unreadCounts" to prevUnread,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                tx.set(
                    chatRef,
                    mapOf(
                        "participantIds" to resolvedParticipants,
                        "participantNames" to prevNames,
                        "participantAvatars" to prevAvatars,
                        "lastMessage" to preview,
                        "lastMessageId" to msgId,
                        "lastMessageType" to cleanType,
                        "lastSenderId" to uid,
                        "lastMessageAtMs" to nowMs,
                        "unreadCounts" to prevUnread,
                        "clearedAtMsBy" to mapOf(uid to 0L, peerId to 0L),
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_private_chats/$chatId/messages", auth)
    }

    suspend fun editVyoraPrivateMessage(
        chatId: String,
        messageId: String,
        newText: String,
        allowedWindowMinutes: Long = 15L
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanChatId = chatId.trim().take(128)
        val cleanMsgId = messageId.trim().take(128)
        val cleanText = newText.trim().take(2000)
        require(cleanChatId.isNotEmpty()) { "Invalid chat id." }
        require(cleanMsgId.isNotEmpty()) { "Invalid message id." }
        require(cleanText.isNotEmpty()) { "Message text cannot be empty." }

        val chatRef = db.collection("vyora_private_chats").document(cleanChatId)
        val msgRef = chatRef.collection("messages").document(cleanMsgId)

        db.runTransaction { tx ->
            val snap = tx.get(msgRef)
            require(snap.exists()) { "Message does not exist." }
            val senderId = snap.getString("senderId").orEmpty()
            require(senderId == uid) { "You can only edit your own messages." }

            val createdAtMs = snap.getLong("createdAtMs")
                ?: (snap.getTimestamp("createdAt")?.toDate()?.time ?: 0L)
            val now = System.currentTimeMillis()
            val windowMs = allowedWindowMinutes.coerceIn(5L, 30L) * 60_000L
            if (createdAtMs > 0L) {
                val ageMs = now - createdAtMs
                require(ageMs <= windowMs) { "انتهت مهلة تعديل الرسالة" }
            }

            tx.update(
                msgRef,
                mapOf(
                    "text" to cleanText,
                    "isEdited" to true,
                    "editedAtMs" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val chatSnap = tx.get(chatRef)
            if (chatSnap.exists() && chatSnap.getString("lastMessageId") == cleanMsgId) {
                tx.update(
                    chatRef,
                    mapOf(
                        "lastMessage" to cleanText.take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_private_chats/$chatId/messages/$messageId", auth)
    }

    suspend fun toggleVyoraPrivateMessageLike(
        chatId: String,
        messageId: String
    ): Result<Boolean> = runCatching {
        val uid = requireUid()
        val cleanChatId = chatId.trim().take(128)
        val cleanMsgId = messageId.trim().take(128)
        require(cleanChatId.isNotEmpty() && cleanMsgId.isNotEmpty()) { "Invalid private message id." }
        val msgRef = db.collection("vyora_private_chats").document(cleanChatId)
            .collection("messages").document(cleanMsgId)
        val nowLiked = db.runTransaction { tx ->
            val snap = tx.get(msgRef)
            require(snap.exists()) { "Private message not found." }
            val existing = (snap.get("likedBy") as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotBlank() } }
                ?.distinct()
                .orEmpty()
            val willLike = uid !in existing
            val updated = if (willLike) existing + uid else existing.filterNot { it == uid }
            tx.update(msgRef, "likedBy", updated)
            willLike
        }.await()
        nowLiked
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_private_chats/$chatId/messages/$messageId", auth)
    }

    suspend fun markVyoraPrivateChatRead(chatId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        if (chatId.isBlank()) return@runCatching
        val chatRef = db.collection("vyora_private_chats").document(chatId)
        db.runTransaction { tx ->
            val snap = tx.get(chatRef)
            if (!snap.exists()) return@runTransaction
            val prevUnread = (snap.get("unreadCounts") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? Number)?.toLong()?.let { vs -> ks to vs } } }
                ?.toMap().orEmpty().toMutableMap()
            if ((prevUnread[uid] ?: 0L) != 0L) {
                prevUnread[uid] = 0L
                tx.update(
                    chatRef,
                    mapOf(
                        "unreadCounts" to prevUnread,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
        Unit
    }

    suspend fun clearVyoraPrivateChatForMe(chatId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val nowMs = System.currentTimeMillis()
        val chatRef = db.collection("vyora_private_chats").document(chatId)
        db.runTransaction { tx ->
            val snap = tx.get(chatRef)
            require(snap.exists()) { "Chat not found" }
            val cleared = (snap.get("clearedAtMsBy") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? Number)?.toLong()?.let { vs -> ks to vs } } }
                ?.toMap().orEmpty().toMutableMap()
            val unread = (snap.get("unreadCounts") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> (k as? String)?.let { ks -> (v as? Number)?.toLong()?.let { vs -> ks to vs } } }
                ?.toMap().orEmpty().toMutableMap()
            cleared[uid] = nowMs
            unread[uid] = 0L
            tx.update(
                chatRef,
                mapOf(
                    "clearedAtMsBy" to cleared,
                    "unreadCounts" to unread,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_private_chats/$chatId", auth)
    }

    // --- Vyora Chat Moderation Reports ---

    suspend fun submitVyoraChatReport(
        reporterUsername: String,
        reportedUserId: String,
        reportedUsername: String,
        reason: String,
        details: String = "",
        chatId: String = ""
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanReported = reportedUserId.trim()
        require(cleanReported.isNotEmpty() && cleanReported != uid) { "Invalid report target" }
        val reportId = UUID.randomUUID().toString().replace("-", "")
        db.collection("vyora_chat_reports").document(reportId)
            .set(
                mapOf(
                    "reporterId" to uid,
                    "reporterUsername" to reporterUsername.trim().take(80),
                    "reportedUserId" to cleanReported.take(128),
                    "reportedUsername" to reportedUsername.trim().take(80),
                    "chatId" to chatId.trim().take(128),
                    "reason" to reason.trim().ifBlank { "سلوك غير لائق" }.take(200),
                    "details" to details.trim().take(500),
                    "status" to "pending",
                    "reviewedBy" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_chat_reports", auth)
    }

    fun observeVyoraChatReports(): Flow<List<VyoraChatReport>> =
        db.collection("vyora_chat_reports")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VyoraChatReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "vyora_chat_reports", auth)
                emit(emptyList())
            }

    suspend fun adminResolveVyoraChatReport(reportId: String, newStatus: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanStatus = if (newStatus == "dismissed") "dismissed" else "resolved"
        db.collection("vyora_chat_reports").document(reportId)
            .update(
                mapOf(
                    "status" to cleanStatus,
                    "reviewedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_chat_reports/$reportId", auth)
    }
}

