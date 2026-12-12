package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AppNotification
import com.example.data.model.UserProfile
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class NotificationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance()
    )

    fun observeNotifications(userId: String): Flow<List<AppNotification>> =
        db.collection("notifications")
            .whereEqualTo("recipientId", userId)
            .limit(50)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "notifications", auth)
                emit(emptyList())
            }

    suspend fun markAsRead(notificationId: String): Result<Unit> = runCatching {
        db.collection("notifications").document(notificationId)
            .update(mapOf("isRead" to true))
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "notifications/$notificationId", auth)
    }

    suspend fun markAllRead(notifications: List<AppNotification>): Result<Unit> = runCatching {
        val unread = notifications.filter { !it.isRead && it.id.isNotBlank() }
        if (unread.isNotEmpty()) {
            val batch = db.batch()
            unread.forEach { item ->
                batch.update(
                    db.collection("notifications").document(item.id),
                    mapOf("isRead" to true)
                )
            }
            batch.commit().await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "notifications", auth)
    }

    suspend fun registerFcmToken(userId: String, token: String): Result<Unit> = runCatching {
        val cleanUid = userId.trim()
        val cleanToken = token.trim()
        require(cleanUid.isNotEmpty() && cleanToken.isNotEmpty()) { "Invalid FCM token registration parameters" }
        val docId = tokenDocId(cleanToken)
        db.collection("users").document(cleanUid)
            .collection("fcm_tokens").document(docId)
            .set(
                mapOf(
                    "userId" to cleanUid,
                    "token" to cleanToken.take(1024),
                    "platform" to "android",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "users/$userId/fcm_tokens", auth)
    }

    suspend fun unregisterFcmToken(userId: String, token: String): Result<Unit> = runCatching {
        val cleanUid = userId.trim()
        val cleanToken = token.trim()
        if (cleanUid.isEmpty() || cleanToken.isEmpty()) return@runCatching
        val docId = tokenDocId(cleanToken)
        db.collection("users").document(cleanUid)
            .collection("fcm_tokens").document(docId)
            .delete()
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "users/$userId/fcm_tokens", auth)
    }

    companion object {
        private const val MAX_EPOCH_MS = 9_999_999_999_999L

        fun tokenDocId(token: String): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(token.trim().toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(32)
        }

        /**
         * Reverse-timestamp ASCII document ID ensures lexicographical queries with .limit(50)
         * always return the newest notifications first without needing a composite index.
         */
        fun newNotificationId(nowMs: Long = System.currentTimeMillis()): String {
            val revTs = (MAX_EPOCH_MS - nowMs).coerceAtLeast(0L)
            val suffix = UUID.randomUUID().toString().replace("-", "").take(12)
            return "${revTs.toString().padStart(13, '0')}_$suffix"
        }

        suspend fun sendNotification(
            db: FirebaseFirestore,
            recipientId: String,
            actor: UserProfile,
            type: String,
            targetId: String,
            message: String
        ) {
            val cleanRecipient = recipientId.trim()
            val actorUid = actor.resolvedUserId()
            if (cleanRecipient.isEmpty() || actorUid.isEmpty() || cleanRecipient == actorUid) return
            runCatching {
                val notifId = newNotificationId()
                db.collection("notifications").document(notifId)
                    .set(
                        mapOf(
                            "recipientId" to cleanRecipient,
                            "actorId" to actorUid,
                            "actorUsername" to actor.username.ifBlank { actor.displayName.ifBlank { "user_${actorUid.take(6)}" } }.take(50),
                            "actorAvatarUrl" to actor.avatarUrl.take(2000),
                            "type" to type.take(40),
                            "targetId" to targetId.take(128),
                            "message" to message.take(400),
                            "isRead" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
        }

        suspend fun fanOutToFollowers(
            db: FirebaseFirestore,
            actor: UserProfile,
            type: String,
            targetId: String,
            message: String
        ) {
            val actorUid = actor.userId
            if (actorUid.isBlank()) return
            runCatching {
                val followerIds = linkedSetOf<String>()

                // Own followers subcollection (readable by owner per security rules)
                runCatching {
                    val followersSnap = db.collection("users").document(actorUid)
                        .collection("followers")
                        .limit(150)
                        .get()
                        .await()
                    followersSnap.documents.forEach { doc ->
                        val fId = doc.getString("userId")?.takeIf { it.isNotBlank() } ?: doc.id
                        if (fId.isNotBlank() && fId != actorUid) followerIds.add(fId)
                    }
                }

                // Also include accepted follow_requests targeting this creator if any exist
                runCatching {
                    val reqSnap = db.collection("follow_requests")
                        .whereEqualTo("targetId", actorUid)
                        .limit(100)
                        .get()
                        .await()
                    reqSnap.documents.forEach { doc ->
                        if (doc.getString("status") == "accepted") {
                            val reqId = doc.getString("requesterId").orEmpty()
                            if (reqId.isNotBlank() && reqId != actorUid) followerIds.add(reqId)
                        }
                    }
                }

                if (followerIds.isEmpty()) return@runCatching

                val nowMs = System.currentTimeMillis()
                val batch = db.batch()
                followerIds.take(200).forEach { recipientId ->
                    val notifRef = db.collection("notifications").document(newNotificationId(nowMs))
                    batch.set(
                        notifRef,
                        mapOf(
                            "recipientId" to recipientId,
                            "actorId" to actorUid,
                            "actorUsername" to actor.username.ifBlank { "creator_${actorUid.take(6)}" }.take(50),
                            "actorAvatarUrl" to actor.avatarUrl.take(2000),
                            "type" to type.take(40),
                            "targetId" to targetId.take(128),
                            "message" to message.take(400),
                            "isRead" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
        }
    }
}

