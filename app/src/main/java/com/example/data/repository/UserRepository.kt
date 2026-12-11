package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.FollowEdge
import com.example.data.model.FollowRequest
import com.example.data.model.FriendEdge
import com.example.data.model.FriendRequest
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AccountPermanentlyDeletedException :
    IllegalStateException("ACCOUNT_PERMANENTLY_DELETED")

class UserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    @Volatile
    private var mediaPurgeHandler: (suspend (ownerUid: String, urls: List<String>) -> Unit)? = null

    fun setMediaPurgeHandler(handler: suspend (ownerUid: String, urls: List<String>) -> Unit) {
        mediaPurgeHandler = handler
    }

    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance()
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    private fun normalizeProfile(profile: UserProfile?): UserProfile? =
        profile?.let { if (it.userId.isBlank() && it.id.isNotBlank()) it.copy(userId = it.id) else it }

    fun observeUser(userId: String): Flow<UserProfile?> =
        db.collection("profiles").document(userId.trim())
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else normalizeProfile(snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.GET, "profiles/$userId", auth)
                emit(null)
            }

    fun observeActiveUsers(): Flow<List<UserProfile>> =
        db.collection("profiles")
            .whereEqualTo("isBanned", false)
            .limit(60)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    normalizeProfile(doc.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
                }.filter { it.resolvedUserId().isNotEmpty() && !it.isHiddenFromPlatform() }
                    .sortedByDescending { it.followersCount }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "profiles", auth)
                emit(emptyList())
            }

    fun observeFollowingIds(userId: String): Flow<Set<String>> {
        val directFlow = db.collection("users").document(userId).collection("following")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.getString("userId")?.takeIf(String::isNotBlank) ?: it.id }.toSet()
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "users/$userId/following", auth)
                emit(emptySet())
            }

        val acceptedPrivateFlow = db.collection("follow_requests")
            .whereEqualTo("requesterId", userId)
            .snapshots()
            .map { snap ->
                snap.documents
                    .filter { it.getString("status") == "accepted" }
                    .mapNotNull { it.getString("targetId")?.takeIf(String::isNotBlank) }
                    .toSet()
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "follow_requests", auth)
                emit(emptySet())
            }

        return combine(directFlow, acceptedPrivateFlow) { direct, accepted -> direct + accepted }
    }

    fun observeFollowers(userId: String): Flow<List<FollowEdge>> =
        db.collection("users").document(userId).collection("followers")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(FollowEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "users/$userId/followers", auth)
                emit(emptyList())
            }

    fun observeFollowing(userId: String): Flow<List<FollowEdge>> =
        db.collection("users").document(userId).collection("following")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(FollowEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "users/$userId/following", auth)
                emit(emptyList())
            }

    fun observeBlockedIds(userId: String): Flow<Set<String>> =
        db.collection("users").document(userId).collection("blocked")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.getString("targetId")?.takeIf(String::isNotBlank) ?: it.id }.toSet()
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "users/$userId/blocked", auth)
                emit(emptySet())
            }

    fun observeIncomingFollowRequests(userId: String): Flow<List<FollowRequest>> =
        db.collection("follow_requests")
            .whereEqualTo("targetId", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(FollowRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.filter { it.status == "pending" }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "follow_requests", auth)
                emit(emptyList())
            }

    fun observeFriendIds(userId: String): Flow<Set<String>> {
        if (userId.isBlank()) return flowOf(emptySet())
        return db.collection("users").document(userId).collection("friends")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.getString("userId")?.takeIf(String::isNotBlank) ?: it.id }.toSet()
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "users/$userId/friends", auth)
                emit(emptySet())
            }
    }

    fun observeFriends(userId: String): Flow<List<FriendEdge>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return db.collection("users").document(userId).collection("friends")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(FriendEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "users/$userId/friends", auth)
                emit(emptyList())
            }
    }

    fun observeIncomingFriendRequests(userId: String): Flow<List<FriendRequest>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return db.collection("friend_requests")
            .whereEqualTo("targetId", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.filter { it.status == "pending" }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "friend_requests", auth)
                emit(emptyList())
            }
    }

    fun observeOutgoingFriendRequests(userId: String): Flow<List<FriendRequest>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return db.collection("friend_requests")
            .whereEqualTo("requesterId", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.filter { it.status == "pending" }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "friend_requests", auth)
                emit(emptyList())
            }
    }

    suspend fun getUser(userId: String): Result<UserProfile?> = runCatching {
        val cleanId = userId.trim()
        require(cleanId.isNotEmpty()) { "Invalid user ID" }
        val snap = db.collection("profiles").document(cleanId).get().await()
        if (!snap.exists()) null
        else normalizeProfile(snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.GET, "profiles/$userId", auth)
    }

    suspend fun ensureUserProfile(
        uid: String,
        email: String,
        displayName: String?,
        avatarUrl: String?
    ): Result<UserProfile> = runCatching {
        val profileRef = db.collection("profiles").document(uid)
        val privateRef = db.collection("users").document(uid).collection("private").document("info")
        val walletRef = db.collection("wallets").document(uid)

        val existingSnap = profileRef.get().await()
        val fallbackUsername = email.substringBefore("@")
            .lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .trim('_')
            .ifBlank { "creator_${uid.take(6)}" }
            .take(40)
        val resolvedDisplay = displayName?.trim()?.take(80)?.ifBlank { fallbackUsername } ?: fallbackUsername
        val resolvedAvatar = avatarUrl?.trim().orEmpty()

        if (!existingSnap.exists()) {
            val profileData = mapOf(
                "userId" to uid,
                "username" to fallbackUsername,
                "displayName" to resolvedDisplay,
                "bio" to "",
                "avatarUrl" to resolvedAvatar,
                "isPrivate" to false,
                "isBanned" to false,
                "isVerified" to false,
                "accountStatus" to UserProfile.STATUS_ACTIVE,
                "statusReason" to "",
                "deactivatedAtMs" to 0L,
                "deletionScheduledAtMs" to 0L,
                "followersCount" to 0L,
                "followingCount" to 0L,
                "likesCount" to 0L,
                "interests" to emptyList<String>(),
                "language" to "ar",
                "themeMode" to "dark",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            profileRef.set(profileData).await()
        } else {
            val currentStatus = existingSnap.getString("accountStatus") ?: UserProfile.STATUS_ACTIVE
            val scheduledDeleteAtMs = existingSnap.getLong("deletionScheduledAtMs") ?: 0L
            if (currentStatus == UserProfile.STATUS_PENDING_DELETION &&
                scheduledDeleteAtMs > 0L &&
                System.currentTimeMillis() >= scheduledDeleteAtMs
            ) {
                permanentlyDeleteUserData(uid)
                throw AccountPermanentlyDeletedException()
            }
            if (currentStatus == UserProfile.STATUS_DEACTIVATED ||
                currentStatus == UserProfile.STATUS_PENDING_DELETION
            ) {
                profileRef.update(
                    mapOf(
                        "accountStatus" to UserProfile.STATUS_ACTIVE,
                        "statusReason" to "",
                        "deactivatedAtMs" to 0L,
                        "deletionScheduledAtMs" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                setOwnVideosStatus(uid, fromStatus = "hidden_account", toStatus = "active")
            } else if (resolvedAvatar.isNotBlank() && existingSnap.getString("avatarUrl").isNullOrBlank()) {
                runCatching {
                    profileRef.update(
                        mapOf(
                            "avatarUrl" to resolvedAvatar,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        }

        val privateSnap = privateRef.get().await()
        if (!privateSnap.exists()) {
            privateRef.set(
                mapOf(
                    "userId" to uid,
                    "email" to email.trim().take(200),
                    "displayName" to resolvedDisplay,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else if (email.isNotBlank() && privateSnap.getString("email") != email) {
            runCatching {
                privateRef.update(
                    mapOf(
                        "email" to email.trim().take(200),
                        "displayName" to resolvedDisplay,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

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

        val finalSnap = profileRef.get().await()
        finalSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: UserProfile(
                id = uid,
                userId = uid,
                username = fallbackUsername,
                displayName = resolvedDisplay,
                avatarUrl = resolvedAvatar
            )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "profiles/$uid", auth)
    }

    suspend fun updateProfile(
        username: String,
        displayName: String,
        bio: String,
        avatarUrl: String,
        isPrivate: Boolean,
        interests: List<String>? = null
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanAvatar = avatarUrl.trim().take(2000)
        val cleanUsername = username.trim().lowercase().replace(Regex("[^a-z0-9_.]"), "_").ifBlank { "creator_${uid.take(6)}" }.take(50)
        val updates = mutableMapOf<String, Any>(
            "username" to cleanUsername,
            "displayName" to displayName.trim().take(80),
            "bio" to bio.trim().take(300),
            "avatarUrl" to cleanAvatar,
            "isPrivate" to isPrivate,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (interests != null) {
            updates["interests"] = interests.take(20)
        }
        db.collection("profiles").document(uid).update(updates).await()
        propagateAvatarToOwnVideos(uid, cleanAvatar)
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "profiles/${auth.currentUser?.uid}", auth)
    }

    suspend fun updateInterests(interests: List<String>): Result<Unit> = runCatching {
        val uid = requireUid()
        val sanitized = interests.map { it.trim().take(40) }.filter { it.isNotBlank() }.distinct().take(20)
        val profileRef = db.collection("profiles").document(uid)
        if (!profileRef.get().await().exists()) {
            val email = auth.currentUser?.email.orEmpty()
            ensureUserProfile(uid, email, auth.currentUser?.displayName, auth.currentUser?.photoUrl?.toString()).getOrThrow()
        }
        profileRef.update(
            mapOf(
                "interests" to sanitized,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "profiles/${auth.currentUser?.uid}", auth)
    }

    suspend fun updateAvatar(avatarUrl: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanUrl = avatarUrl.trim().take(2000)
        require(cleanUrl.isNotBlank()) { "رابط الصورة الشخصية غير صالح" }
        val profileRef = db.collection("profiles").document(uid)
        val snap = profileRef.get().await()
        if (!snap.exists()) {
            val email = auth.currentUser?.email.orEmpty()
            ensureUserProfile(uid, email, auth.currentUser?.displayName, cleanUrl).getOrThrow()
        }
        profileRef.update(
            mapOf(
                "avatarUrl" to cleanUrl,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        propagateAvatarToOwnVideos(uid, cleanUrl)
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "profiles/${auth.currentUser?.uid}", auth)
    }

    private suspend fun propagateAvatarToOwnVideos(uid: String, avatarUrl: String) {
        if (avatarUrl.isBlank()) return
        runCatching {
            val myVideos = db.collection("videos")
                .whereEqualTo("userId", uid)
                .limit(30)
                .get()
                .await()
            if (!myVideos.isEmpty) {
                val batch = db.batch()
                myVideos.documents.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "creatorAvatarUrl" to avatarUrl,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
        }
    }

    suspend fun updatePreferences(language: String, themeMode: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val lang = if (language in listOf("ar", "en")) language else "ar"
        val theme = if (themeMode in listOf("dark", "light", "system")) themeMode else "dark"
        db.collection("profiles").document(uid)
            .update(
                mapOf(
                    "language" to lang,
                    "themeMode" to theme,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "profiles/${auth.currentUser?.uid}", auth)
    }

    suspend fun followOrRequestUser(currentUser: UserProfile, targetUser: UserProfile): Result<String> = runCatching {
        val uid = requireUid()
        val targetId = targetUser.resolvedUserId()
        require(targetId.isNotEmpty()) { "Invalid user ID" }
        require(uid != targetId) { "Cannot follow yourself" }

        val targetProfileRef = db.collection("profiles").document(targetId)
        val liveTargetSnap = targetProfileRef.get().await()
        require(liveTargetSnap.exists()) { "User profile does not exist" }
        val targetIsPrivate = liveTargetSnap.getBoolean("isPrivate") ?: targetUser.isPrivate
        val resolvedTargetUsername = liveTargetSnap.getString("username")?.takeIf { it.isNotBlank() }
            ?: targetUser.username.ifBlank { "creator" }
        val resolvedTargetAvatar = liveTargetSnap.getString("avatarUrl")?.takeIf { it.isNotBlank() }
            ?: targetUser.avatarUrl

        if (targetIsPrivate) {
            val reqId = "${uid}_$targetId"
            db.collection("follow_requests").document(reqId).set(
                mapOf(
                    "requesterId" to uid,
                    "requesterUsername" to currentUser.username.ifBlank { "creator" }.take(50),
                    "requesterAvatarUrl" to currentUser.avatarUrl.take(2000),
                    "targetId" to targetId,
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendFollowNotification(
                recipientId = targetId,
                actor = currentUser,
                type = "follow_request",
                message = "sent you a follow request"
            )
            return@runCatching "requested"
        }

        val myProfileRef = db.collection("profiles").document(uid)
        val myFollowingRef = db.collection("users").document(uid).collection("following").document(targetId)
        val targetFollowerRef = db.collection("users").document(targetId).collection("followers").document(uid)

        val newlyFollowed = db.runTransaction { tx ->
            val existingEdge = tx.get(myFollowingRef)
            if (existingEdge.exists()) return@runTransaction false

            tx.set(
                myFollowingRef,
                mapOf(
                    "userId" to targetId,
                    "username" to resolvedTargetUsername.take(50),
                    "avatarUrl" to resolvedTargetAvatar.take(2000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                targetFollowerRef,
                mapOf(
                    "userId" to uid,
                    "username" to currentUser.username.ifBlank { "creator" }.take(50),
                    "avatarUrl" to currentUser.avatarUrl.take(2000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            true
        }.await()

        if (newlyFollowed) {
            runCatching {
                db.runTransaction { tx ->
                    val mySnap = tx.get(myProfileRef)
                    if (mySnap.exists()) {
                        val myFollowingCount = mySnap.getLong("followingCount") ?: 0L
                        tx.update(
                            myProfileRef,
                            mapOf(
                                "followingCount" to myFollowingCount + 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }
            runCatching {
                db.runTransaction { tx ->
                    val targetSnap = tx.get(targetProfileRef)
                    if (targetSnap.exists()) {
                        val targetFollowersCount = targetSnap.getLong("followersCount") ?: 0L
                        tx.update(
                            targetProfileRef,
                            mapOf(
                                "followersCount" to targetFollowersCount + 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }
            sendFollowNotification(
                recipientId = targetId,
                actor = currentUser,
                type = "follow",
                message = "started following you"
            )
        }
        "followed"
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "users/${auth.currentUser?.uid}/following", auth)
    }

    suspend fun unfollowUser(targetUserId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanTargetId = targetUserId.trim()
        require(cleanTargetId.isNotEmpty()) { "Invalid user ID" }
        val myProfileRef = db.collection("profiles").document(uid)
        val targetProfileRef = db.collection("profiles").document(cleanTargetId)
        val myFollowingRef = db.collection("users").document(uid).collection("following").document(cleanTargetId)
        val targetFollowerRef = db.collection("users").document(cleanTargetId).collection("followers").document(uid)

        val removed = db.runTransaction { tx ->
            val edge = tx.get(myFollowingRef)
            if (!edge.exists()) return@runTransaction false
            tx.delete(myFollowingRef)
            tx.delete(targetFollowerRef)
            true
        }.await()

        if (removed) {
            runCatching {
                db.runTransaction { tx ->
                    val mySnap = tx.get(myProfileRef)
                    val myFollowingCount = mySnap.getLong("followingCount") ?: 0L
                    if (mySnap.exists() && myFollowingCount > 0L) {
                        tx.update(
                            myProfileRef,
                            mapOf(
                                "followingCount" to myFollowingCount - 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }
            runCatching {
                db.runTransaction { tx ->
                    val targetSnap = tx.get(targetProfileRef)
                    val targetFollowersCount = targetSnap.getLong("followersCount") ?: 0L
                    if (targetSnap.exists() && targetFollowersCount > 0L) {
                        tx.update(
                            targetProfileRef,
                            mapOf(
                                "followersCount" to targetFollowersCount - 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }
        }

        // Also clean up accepted private follow request if present
        runCatching {
            val reqRef = db.collection("follow_requests").document("${uid}_$cleanTargetId")
            if (reqRef.get().await().exists()) {
                reqRef.delete().await()
            }
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "users/${auth.currentUser?.uid}/following/$targetUserId", auth)
    }

    suspend fun respondToFollowRequest(
        request: FollowRequest,
        currentUser: UserProfile,
        accept: Boolean
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val reqRef = db.collection("follow_requests").document(request.id)
        val myProfileRef = db.collection("profiles").document(uid)
        val followerRef = db.collection("users").document(uid).collection("followers").document(request.requesterId)

        db.runTransaction { tx ->
            val reqSnap = tx.get(reqRef)
            require(reqSnap.exists()) { "Follow request not found" }
            val mySnap = if (accept) tx.get(myProfileRef) else null
            val existingFollower = if (accept) tx.get(followerRef) else null

            tx.update(
                reqRef,
                mapOf(
                    "status" to if (accept) "accepted" else "rejected",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (accept && existingFollower != null && !existingFollower.exists()) {
                val curFollowers = mySnap?.getLong("followersCount") ?: 0L
                tx.set(
                    followerRef,
                    mapOf(
                        "userId" to request.requesterId,
                        "username" to request.requesterUsername.ifBlank { "creator" }.take(50),
                        "avatarUrl" to request.requesterAvatarUrl.take(2000),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    myProfileRef,
                    mapOf(
                        "followersCount" to curFollowers + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()

        if (accept) {
            sendFollowNotification(
                recipientId = request.requesterId,
                actor = currentUser,
                type = "follow",
                message = "accepted your follow request"
            )
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "follow_requests/${request.id}", auth)
    }

    suspend fun sendFriendRequest(currentUser: UserProfile, targetUser: UserProfile): Result<String> = runCatching {
        val uid = requireUid()
        val targetId = targetUser.resolvedUserId().trim()
        require(targetId.isNotEmpty()) { "Invalid user ID" }
        require(uid != targetId) { "Cannot add yourself as a friend" }

        val myFriendSnap = db.collection("users").document(uid).collection("friends").document(targetId).get().await()
        if (myFriendSnap.exists()) {
            return@runCatching "already_friends"
        }

        // If the target user already sent us a pending request, accept it automatically.
        val reverseReqId = "${targetId}_$uid"
        val reverseReqSnap = runCatching {
            db.collection("friend_requests").document(reverseReqId).get().await()
        }.getOrNull()
        if (reverseReqSnap != null && reverseReqSnap.exists() && reverseReqSnap.getString("status") == "pending") {
            val reverseReq = reverseReqSnap.toObject(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(id = reverseReqSnap.id)
                ?: FriendRequest(
                    id = reverseReqSnap.id,
                    requesterId = targetId,
                    requesterUsername = reverseReqSnap.getString("requesterUsername") ?: targetUser.username,
                    requesterDisplayName = reverseReqSnap.getString("requesterDisplayName") ?: targetUser.displayName,
                    requesterAvatarUrl = reverseReqSnap.getString("requesterAvatarUrl") ?: targetUser.avatarUrl,
                    targetId = uid,
                    status = "pending"
                )
            respondToFriendRequest(reverseReq, currentUser, accept = true).getOrThrow()
            return@runCatching "accepted"
        }

        val liveTargetSnap = db.collection("profiles").document(targetId).get().await()
        require(liveTargetSnap.exists()) { "User profile does not exist" }
        val resolvedTargetUsername = liveTargetSnap.getString("username")?.takeIf { it.isNotBlank() }
            ?: targetUser.username.ifBlank { "creator" }
        val resolvedTargetDisplay = liveTargetSnap.getString("displayName")?.takeIf { it.isNotBlank() }
            ?: targetUser.displayName.ifBlank { resolvedTargetUsername }
        val resolvedTargetAvatar = liveTargetSnap.getString("avatarUrl")?.takeIf { it.isNotBlank() }
            ?: targetUser.avatarUrl

        val reqId = "${uid}_$targetId"
        db.collection("friend_requests").document(reqId).set(
            mapOf(
                "requesterId" to uid,
                "requesterUsername" to currentUser.username.ifBlank { "creator" }.take(80),
                "requesterDisplayName" to currentUser.displayName.ifBlank { currentUser.username }.take(120),
                "requesterAvatarUrl" to currentUser.avatarUrl.take(2000),
                "targetId" to targetId,
                "targetUsername" to resolvedTargetUsername.take(80),
                "targetDisplayName" to resolvedTargetDisplay.take(120),
                "targetAvatarUrl" to resolvedTargetAvatar.take(2000),
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        sendFollowNotification(
            recipientId = targetId,
            actor = currentUser,
            type = "friend_request",
            message = "أرسل لك طلب صداقة"
        )
        "requested"
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "friend_requests", auth)
    }

    suspend fun cancelFriendRequest(targetUserId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanTargetId = targetUserId.trim()
        require(cleanTargetId.isNotEmpty()) { "Invalid user ID" }
        val reqRef = db.collection("friend_requests").document("${uid}_$cleanTargetId")
        val snap = reqRef.get().await()
        if (snap.exists()) {
            reqRef.delete().await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "friend_requests/${auth.currentUser?.uid}_$targetUserId", auth)
    }

    suspend fun respondToFriendRequest(
        request: FriendRequest,
        currentUser: UserProfile,
        accept: Boolean
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val requestId = request.id.ifBlank { "${request.requesterId}_$uid" }
        val reqRef = db.collection("friend_requests").document(requestId)
        val myFriendRef = db.collection("users").document(uid).collection("friends").document(request.requesterId)
        val theirFriendRef = db.collection("users").document(request.requesterId).collection("friends").document(uid)

        db.runTransaction { tx ->
            val reqSnap = tx.get(reqRef)
            require(reqSnap.exists()) { "Friend request not found" }
            val currentStatus = reqSnap.getString("status") ?: "pending"
            require(currentStatus == "pending") { "Friend request already handled" }
            val myFriendSnap = if (accept) tx.get(myFriendRef) else null
            val theirFriendSnap = if (accept) tx.get(theirFriendRef) else null

            tx.update(
                reqRef,
                mapOf(
                    "status" to if (accept) "accepted" else "rejected",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (accept) {
                val reqUsername = (reqSnap.getString("requesterUsername") ?: request.requesterUsername).ifBlank { "creator" }.take(80)
                val reqDisplay = (reqSnap.getString("requesterDisplayName") ?: request.requesterDisplayName).ifBlank { reqUsername }.take(120)
                val reqAvatar = (reqSnap.getString("requesterAvatarUrl") ?: request.requesterAvatarUrl).take(2000)

                if (myFriendSnap == null || !myFriendSnap.exists()) {
                    tx.set(
                        myFriendRef,
                        mapOf(
                            "userId" to request.requesterId,
                            "username" to reqUsername,
                            "displayName" to reqDisplay,
                            "avatarUrl" to reqAvatar,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (theirFriendSnap == null || !theirFriendSnap.exists()) {
                    tx.set(
                        theirFriendRef,
                        mapOf(
                            "userId" to uid,
                            "username" to currentUser.username.ifBlank { "creator" }.take(80),
                            "displayName" to currentUser.displayName.ifBlank { currentUser.username }.take(120),
                            "avatarUrl" to currentUser.avatarUrl.take(2000),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
        }.await()

        if (accept) {
            sendFollowNotification(
                recipientId = request.requesterId,
                actor = currentUser,
                type = "friend_accept",
                message = "قبل طلب صداقتك"
            )
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "friend_requests/${request.id}", auth)
    }

    suspend fun removeFriend(targetUserId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanTargetId = targetUserId.trim()
        require(cleanTargetId.isNotEmpty() && cleanTargetId != uid) { "Invalid user ID" }

        val batch = db.batch()
        batch.delete(db.collection("users").document(uid).collection("friends").document(cleanTargetId))
        batch.delete(db.collection("users").document(cleanTargetId).collection("friends").document(uid))
        batch.commit().await()

        listOf("${uid}_$cleanTargetId", "${cleanTargetId}_$uid").forEach { reqId ->
            runCatching {
                val reqRef = db.collection("friend_requests").document(reqId)
                if (reqRef.get().await().exists()) {
                    reqRef.delete().await()
                }
            }
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "users/${auth.currentUser?.uid}/friends/$targetUserId", auth)
    }

    suspend fun toggleBlockUser(targetUserId: String, currentlyBlocked: Boolean): Result<Unit> = runCatching {
        val uid = requireUid()
        val docRef = db.collection("users").document(uid).collection("blocked").document(targetUserId)
        if (currentlyBlocked) {
            docRef.delete().await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "targetId" to targetUserId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "users/${auth.currentUser?.uid}/blocked/$targetUserId", auth)
    }

    private suspend fun sendFollowNotification(
        recipientId: String,
        actor: UserProfile,
        type: String,
        message: String
    ) {
        if (recipientId.isBlank() || recipientId == actor.userId) return
        runCatching {
            val notifId = NotificationRepository.newNotificationId()
            db.collection("notifications").document(notifId).set(
                mapOf(
                    "recipientId" to recipientId,
                    "actorId" to actor.userId,
                    "actorUsername" to actor.username.take(50),
                    "actorAvatarUrl" to actor.avatarUrl.take(2000),
                    "type" to type,
                    "targetId" to actor.userId,
                    "message" to message,
                    "isRead" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun deactivateAccount(reason: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanReason = reason.trim().take(400)
        require(cleanReason.isNotEmpty()) { "Reason is required" }
        db.collection("profiles").document(uid).update(
            mapOf(
                "accountStatus" to UserProfile.STATUS_DEACTIVATED,
                "statusReason" to cleanReason,
                "deactivatedAtMs" to System.currentTimeMillis(),
                "deletionScheduledAtMs" to 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        setOwnVideosStatus(uid, fromStatus = "active", toStatus = "hidden_account")
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "profiles/${auth.currentUser?.uid}", auth)
    }

    suspend fun requestDeleteAccount7Days(reason: String): Result<Long> = runCatching {
        val uid = requireUid()
        val cleanReason = reason.trim().take(400)
        require(cleanReason.isNotEmpty()) { "Reason is required" }
        val scheduledAtMs = System.currentTimeMillis() + UserProfile.DELETION_GRACE_PERIOD_MS
        db.collection("profiles").document(uid).update(
            mapOf(
                "accountStatus" to UserProfile.STATUS_PENDING_DELETION,
                "statusReason" to cleanReason,
                "deactivatedAtMs" to System.currentTimeMillis(),
                "deletionScheduledAtMs" to scheduledAtMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        setOwnVideosStatus(uid, fromStatus = "active", toStatus = "hidden_account")
        scheduledAtMs
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "profiles/${auth.currentUser?.uid}", auth)
    }

    private suspend fun setOwnVideosStatus(uid: String, fromStatus: String, toStatus: String) {
        runCatching {
            val myVideos = db.collection("videos")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            val matching = myVideos.documents.filter { doc ->
                (doc.getString("status") ?: "active") == fromStatus
            }
            matching.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "status" to toStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
        }
    }

    private suspend fun permanentlyDeleteUserData(uid: String) {
        val collectedMediaUrls = mutableListOf<String>()
        runCatching {
            val profileSnap = db.collection("profiles").document(uid).get().await()
            profileSnap.getString("avatarUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let {
                collectedMediaUrls.add(it)
            }
        }
        runCatching {
            val myVideos = db.collection("videos")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            for (doc in myVideos.documents) {
                doc.getString("videoUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedMediaUrls.add(it) }
                doc.getString("thumbnailUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedMediaUrls.add(it) }
                runCatching {
                    VideoRepository.cascadeDeleteVideoDocument(db = db, videoId = doc.id, actorUid = uid)
                }
            }
        }
        runCatching {
            val myStories = db.collection("stories").whereEqualTo("userId", uid).limit(100).get().await()
            myStories.documents.forEach { d ->
                d.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedMediaUrls.add(it) }
                d.getString("thumbnailUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedMediaUrls.add(it) }
                runCatching { d.reference.delete().await() }
            }
        }
        runCatching {
            val myAds = db.collection("ad_campaigns").whereEqualTo("userId", uid).limit(100).get().await()
            myAds.documents.forEach { d ->
                d.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedMediaUrls.add(it) }
                runCatching { d.reference.delete().await() }
            }
        }
        runCatching { db.collection("wallets").document(uid).delete().await() }
        runCatching { db.collection("users").document(uid).collection("private").document("info").delete().await() }
        runCatching { db.collection("profiles").document(uid).delete().await() }
        val distinctUrls = collectedMediaUrls.distinct()
        if (distinctUrls.isNotEmpty()) {
            runCatching { mediaPurgeHandler?.invoke(uid, distinctUrls) }
        }
    }
}
