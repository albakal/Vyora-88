package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.CommentReactionType
import com.example.data.model.HashtagItem
import com.example.data.model.SoundTrack
import com.example.data.model.TrendingSong
import com.example.data.model.UserProfile
import com.example.data.model.UserStory
import com.example.data.model.VideoComment
import com.example.data.model.VideoPost
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
import com.example.earn.EarnLogic
import com.example.ui.UiState
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class VideoRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance()
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun observeActiveVideosState(): Flow<UiState<List<VideoPost>>> =
        db.collection("videos")
            .whereEqualTo("status", "active")
            .limit(60)
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                val list = snap.documents.mapNotNull { doc ->
                    doc.toObject(VideoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                    .filter { !it.isReplayExpired(nowMs) }
                    .sortedWith(
                        compareByDescending<VideoPost> { v ->
                            val t = v.createdAt?.toDate()?.time ?: 0L
                            val ageHours = (nowMs - t).coerceAtLeast(0L) / (1000 * 60 * 60)
                            val freshnessBonus = if (ageHours < 48) (48 - ageHours) * 100000L else 0L
                            freshnessBonus + t
                        }.thenByDescending { it.viewsCount + it.likesCount * 3L }
                    )
                UiState.Success(list) as UiState<List<VideoPost>>
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "videos", auth)
                emit(UiState.Error(err.localizedMessage ?: "Failed to load feed"))
            }

    fun observeActiveVideos(): Flow<List<VideoPost>> =
        db.collection("videos")
            .whereEqualTo("status", "active")
            .limit(60)
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VideoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                    .filter { !it.isReplayExpired(nowMs) }
                    .sortedWith(
                        compareByDescending<VideoPost> { v ->
                            val t = v.createdAt?.toDate()?.time ?: 0L
                            val ageHours = (nowMs - t).coerceAtLeast(0L) / (1000 * 60 * 60)
                            val freshnessBonus = if (ageHours < 48) (48 - ageHours) * 100000L else 0L
                            freshnessBonus + t
                        }.thenByDescending { it.viewsCount + it.likesCount * 3L }
                    )
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "videos", auth)
                emit(emptyList())
            }

    fun observeUserVideos(userId: String): Flow<List<VideoPost>> =
        db.collection("videos")
            .whereEqualTo("status", "active")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VideoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                    .filter { !it.isReplayExpired(nowMs) }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "videos", auth)
                emit(emptyList())
            }

    fun observeBookmarkedIds(userId: String): Flow<Set<String>> =
        db.collection("users").document(userId).collection("bookmarks")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.getString("videoId")?.takeIf(String::isNotBlank) ?: it.id }.toSet()
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "users/$userId/bookmarks", auth)
                emit(emptySet())
            }

    fun observeRepostedIds(userId: String): Flow<Set<String>> =
        db.collection("users").document(userId).collection("reposts")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.getString("videoId")?.takeIf(String::isNotBlank) ?: it.id }.toSet()
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "users/$userId/reposts", auth)
                emit(emptySet())
            }

    fun observeUserRepostedVideos(userId: String): Flow<List<VideoPost>> =
        db.collection("users").document(userId).collection("reposts")
            .snapshots()
            .map { snap ->
                val ids = snap.documents
                    .sortedByDescending { it.getTimestamp("createdAt") ?: Timestamp(0, 0) }
                    .mapNotNull { it.getString("videoId")?.takeIf(String::isNotBlank) ?: it.id }
                    .distinct()
                    .take(60)
                if (ids.isEmpty()) emptyList() else fetchVideosByIds(ids.toSet())
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "users/$userId/reposts", auth)
                emit(emptyList())
            }

    fun observeComments(videoId: String): Flow<List<VideoComment>> =
        db.collection("videos").document(videoId).collection("comments")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VideoComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "videos/$videoId/comments", auth)
                emit(emptyList())
            }

    fun observeSounds(): Flow<List<SoundTrack>> =
        db.collection("sounds")
            .whereEqualTo("isLicensed", true)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(SoundTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.usesCount }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "sounds", auth)
                emit(emptyList())
            }

    fun observeTrendingSongs(includeInactive: Boolean = false): Flow<List<TrendingSong>> {
        val query = if (includeInactive) {
            db.collection("trending_songs")
        } else {
            db.collection("trending_songs").whereEqualTo("isActive", true)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(TrendingSong::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedWith(compareBy<TrendingSong> { it.trendRank }.thenByDescending { it.usesCount })
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "trending_songs", auth)
                emit(emptyList())
            }
    }

    suspend fun saveTrendingSong(
        songId: String = "",
        title: String,
        artist: String,
        audioUrl: String,
        coverUrl: String = "",
        genre: String = "Trending",
        durationSec: Long = 30L,
        trendRank: Long = 1L,
        isActive: Boolean = true,
        isFeatured: Boolean = true
    ): Result<String> = runCatching {
        val adminUid = requireUid()
        val cleanTitle = title.trim().take(150)
        val cleanArtist = artist.trim().take(120)
        val cleanUrl = audioUrl.trim().take(2000)
        require(cleanTitle.isNotEmpty() && cleanArtist.isNotEmpty() && cleanUrl.isNotEmpty()) {
            "Title, artist, and audio URL are required"
        }
        val docId = songId.trim().ifBlank { "trend_" + UUID.randomUUID().toString().replace("-", "").take(20) }
        val ref = db.collection("trending_songs").document(docId)
        val snap = runCatching { ref.get().await() }.getOrNull()
        val payload = hashMapOf<String, Any>(
            "title" to cleanTitle,
            "artist" to cleanArtist,
            "audioUrl" to cleanUrl,
            "coverUrl" to coverUrl.trim().take(2000),
            "genre" to genre.trim().ifBlank { "Trending" }.take(60),
            "durationSec" to durationSec.coerceIn(1L, 600L),
            "trendRank" to trendRank.coerceIn(1L, 10000L),
            "usesCount" to (snap?.getLong("usesCount") ?: 0L).coerceAtLeast(0L),
            "isActive" to isActive,
            "isFeatured" to isFeatured,
            "addedBy" to adminUid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (snap == null || !snap.exists()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
        } else {
            val existingCreated = snap.getTimestamp("createdAt")
            if (existingCreated != null) payload["createdAt"] = existingCreated
            else payload["createdAt"] = FieldValue.serverTimestamp()
        }
        ref.set(payload).await()
        docId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "trending_songs", auth)
    }

    suspend fun deleteTrendingSongAndSnapshot(songId: String): Result<TrendingSong?> = runCatching {
        requireUid()
        val ref = db.collection("trending_songs").document(songId.trim())
        val snap = runCatching { ref.get().await() }.getOrNull()
        val existing = snap?.toObject(TrendingSong::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ref.delete().await()
        existing
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "trending_songs/$songId", auth)
    }

    suspend fun deleteTrendingSong(songId: String): Result<Unit> =
        deleteTrendingSongAndSnapshot(songId).map { }

    fun observeHashtags(): Flow<List<HashtagItem>> =
        db.collection("hashtags")
            .whereGreaterThanOrEqualTo("videosCount", 0L)
            .limit(30)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(HashtagItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.videosCount }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "hashtags", auth)
                emit(emptyList())
            }

    suspend fun isVideoLikedByMe(videoId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return runCatching {
            val snap = db.collection("videos").document(videoId)
                .collection("likes").document(uid)
                .get()
                .await()
            snap.exists()
        }.getOrDefault(false)
    }

    suspend fun fetchLikedVideoIds(videoIds: List<String>): Set<String> {
        val uid = auth.currentUser?.uid ?: return emptySet()
        val distinctIds = videoIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(60)
        if (distinctIds.isEmpty()) return emptySet()
        return coroutineScope {
            distinctIds.map { vid ->
                async {
                    val exists = runCatching {
                        db.collection("videos").document(vid)
                            .collection("likes").document(uid)
                            .get()
                            .await()
                            .exists()
                    }.getOrDefault(false)
                    if (exists) vid else null
                }
            }.awaitAll().filterNotNullTo(HashSet())
        }
    }

    suspend fun fetchVideosByIds(ids: Set<String>): List<VideoPost> {
        if (ids.isEmpty()) return emptyList()
        val nowMs = System.currentTimeMillis()
        return ids.take(60).mapNotNull { id ->
            runCatching {
                val snap = db.collection("videos").document(id).get().await()
                if (!snap.exists()) null
                else snap.toObject(VideoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.takeIf { it.status == "active" && !it.isReplayExpired(nowMs) }
            }.getOrNull()
        }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
    }

    suspend fun fetchVideoByIdAnyStatus(videoId: String): Result<VideoPost?> = runCatching {
        requireUid()
        val snap = db.collection("videos").document(videoId.trim()).get().await()
        if (!snap.exists()) null
        else snap.toObject(VideoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.GET, "videos/$videoId", auth)
    }

    suspend fun publishVideo(
        creator: UserProfile,
        videoUrl: String,
        thumbnailUrl: String,
        caption: String,
        soundId: String,
        soundTitle: String,
        durationSec: Long,
        contentHash: String = "",
        fileSizeBytes: Long = 0L,
        isLiveReplay: Boolean = false,
        replayExpiresAtMs: Long = 0L,
        category: String = "",
        duetSourceVideoId: String = "",
        duetSourceUsername: String = "",
        duetLayout: String = ""
    ): Result<String> = runCatching {
        val uid = requireUid()
        val videoId = UUID.randomUUID().toString().replace("-", "")
        val hashtags = Regex("#([\\p{L}0-9_]+)")
            .findAll(caption)
            .map { it.groupValues[1].lowercase() }
            .distinct()
            .take(15)
            .toList()
        val resolvedCategory = category.trim().lowercase().ifBlank {
            com.example.data.model.InterestCatalog.inferCategory(caption, hashtags)
        }.take(40)

        val payload = buildMap<String, Any> {
            put("userId", uid)
            put("creatorUsername", creator.username.ifBlank { "creator_${uid.take(6)}" }.take(50))
            put("creatorAvatarUrl", creator.avatarUrl.take(2000))
            put("videoUrl", videoUrl.trim().take(2000))
            put("thumbnailUrl", thumbnailUrl.trim().take(2000))
            put("caption", caption.trim().take(500))
            put("hashtags", hashtags)
            put("category", resolvedCategory)
            put("soundId", soundId.trim().take(128))
            put("soundTitle", soundTitle.ifBlank { "Original Sound - ${creator.username}" }.take(150))
            put("durationSec", durationSec.coerceIn(1L, 300L))
            put("viewsCount", 0L)
            put("likesCount", 0L)
            put("commentsCount", 0L)
            put("sharesCount", 0L)
            put("bookmarksCount", 0L)
            put("repostsCount", 0L)
            if (duetSourceVideoId.isNotBlank()) {
                put("duetSourceVideoId", duetSourceVideoId.trim().take(128))
                put("duetSourceUsername", duetSourceUsername.trim().take(50))
                put("duetLayout", duetLayout.trim().ifBlank { "side_by_side" }.take(32))
            }
            put("status", "active")
            put("contentHash", contentHash.take(128))
            put("fileSizeBytes", fileSizeBytes.coerceAtLeast(0L))
            put("isLiveReplay", isLiveReplay)
            if (replayExpiresAtMs > 0L) {
                put("replayExpiresAtMs", replayExpiresAtMs)
            }
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }

        val videoRef = db.collection("videos").document(videoId)
        videoRef.set(payload).await()

        // Update trending hashtags using deterministic ASCII doc IDs (supports Arabic hashtags safely)
        hashtags.forEach { tag ->
            runCatching {
                val tagDocId = EarnLogic.stableSha256Id(tag)
                val tagRef = db.collection("hashtags").document(tagDocId)
                db.runTransaction { tx ->
                    val snap = tx.get(tagRef)
                    val cur = snap.getLong("videosCount") ?: 0L
                    tx.set(
                        tagRef,
                        mapOf(
                            "tag" to tag.take(64),
                            "videosCount" to cur + 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
            }
        }

        if (soundId.isNotBlank()) {
            runCatching {
                val soundRef = db.collection("sounds").document(soundId)
                db.runTransaction { tx ->
                    val sSnap = tx.get(soundRef)
                    if (sSnap.exists()) {
                        val uses = sSnap.getLong("usesCount") ?: 0L
                        tx.update(soundRef, mapOf("usesCount" to uses + 1L))
                    }
                }.await()
            }
            runCatching {
                val trendRef = db.collection("trending_songs").document(soundId)
                db.runTransaction { tx ->
                    val tSnap = tx.get(trendRef)
                    if (tSnap.exists() && tSnap.getBoolean("isActive") == true) {
                        val uses = tSnap.getLong("usesCount") ?: 0L
                        tx.update(
                            trendRef,
                            mapOf(
                                "usesCount" to uses + 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }
        }

        val verify = videoRef.get().await()
        require(verify.exists() && verify.getString("status") == "active") {
            "Video could not be verified on Firestore"
        }

        val notifPreview = caption.trim().take(100).ifBlank {
            if (isLiveReplay) "published a live replay" else "published a new video"
        }
        NotificationRepository.fanOutToFollowers(
            db = db,
            actor = creator,
            type = "video",
            targetId = videoId,
            message = notifPreview
        )

        videoId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.CREATE, "videos", auth)
    }

    suspend fun updateVideoCaption(videoId: String, caption: String): Result<Unit> = runCatching {
        requireUid()
        val hashtags = Regex("#([\\p{L}0-9_]+)")
            .findAll(caption)
            .map { it.groupValues[1].lowercase() }
            .distinct()
            .take(15)
            .toList()
        db.collection("videos").document(videoId)
            .update(
                mapOf(
                    "caption" to caption.trim().take(500),
                    "hashtags" to hashtags,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "videos/$videoId", auth)
    }

    suspend fun deleteVideo(videoId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        cascadeDeleteVideoDocument(db = db, videoId = videoId.trim(), actorUid = uid)
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "videos/$videoId", auth)
    }

    suspend fun toggleLike(video: VideoPost, actor: UserProfile): Result<Boolean> = runCatching {
        val uid = requireUid()
        val cleanVideoId = video.id.trim()
        require(cleanVideoId.isNotEmpty()) { "Invalid video ID" }
        val videoRef = db.collection("videos").document(cleanVideoId)
        val likeRef = videoRef.collection("likes").document(uid)

        val nowLiked = db.runTransaction { tx ->
            val vSnap = tx.get(videoRef)
            if (!vSnap.exists()) return@runTransaction false
            val lSnap = tx.get(likeRef)
            val curLikes = vSnap.getLong("likesCount") ?: 0L

            if (lSnap.exists()) {
                tx.delete(likeRef)
                if (curLikes > 0L) {
                    tx.update(
                        videoRef,
                        mapOf(
                            "likesCount" to curLikes - 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                false
            } else {
                tx.set(
                    likeRef,
                    mapOf(
                        "userId" to uid,
                        "videoId" to cleanVideoId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    videoRef,
                    mapOf(
                        "likesCount" to curLikes + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                true
            }
        }.await()

        // Update creator aggregate likesCount independently so a legacy creator doc never rolls back a video like
        val creatorId = video.userId.trim()
        if (creatorId.isNotEmpty()) {
            runCatching {
                val creatorProfileRef = db.collection("profiles").document(creatorId)
                db.runTransaction { tx ->
                    val cSnap = tx.get(creatorProfileRef)
                    if (!cSnap.exists()) return@runTransaction
                    val creatorLikes = cSnap.getLong("likesCount") ?: 0L
                    if (nowLiked) {
                        tx.update(
                            creatorProfileRef,
                            mapOf(
                                "likesCount" to creatorLikes + 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else if (creatorLikes > 0L) {
                        tx.update(
                            creatorProfileRef,
                            mapOf(
                                "likesCount" to creatorLikes - 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }
        }

        if (nowLiked && creatorId.isNotEmpty() && creatorId != uid) {
            sendVideoNotification(
                recipientId = creatorId,
                actor = actor,
                type = "like",
                targetId = cleanVideoId,
                message = "liked your video"
            )
        }
        nowLiked
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "videos/${video.id}/likes", auth)
    }

    suspend fun toggleBookmark(videoId: String): Result<Boolean> = runCatching {
        val uid = requireUid()
        val videoRef = db.collection("videos").document(videoId)
        val bookmarkRef = db.collection("users").document(uid).collection("bookmarks").document(videoId)

        db.runTransaction { tx ->
            val vSnap = tx.get(videoRef)
            val bSnap = tx.get(bookmarkRef)
            val curCount = vSnap.getLong("bookmarksCount") ?: 0L

            if (bSnap.exists()) {
                tx.delete(bookmarkRef)
                tx.update(
                    videoRef,
                    mapOf(
                        "bookmarksCount" to (curCount - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                false
            } else {
                tx.set(
                    bookmarkRef,
                    mapOf(
                        "userId" to uid,
                        "videoId" to videoId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    videoRef,
                    mapOf(
                        "bookmarksCount" to curCount + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                true
            }
        }.await()
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "users/${auth.currentUser?.uid}/bookmarks/$videoId", auth)
    }

    suspend fun toggleRepost(video: VideoPost, actor: UserProfile): Result<Boolean> = runCatching {
        val uid = requireUid()
        val cleanVideoId = video.id.trim()
        require(cleanVideoId.isNotEmpty()) { "Invalid video ID" }
        val videoRef = db.collection("videos").document(cleanVideoId)
        val repostRef = db.collection("users").document(uid).collection("reposts").document(cleanVideoId)

        val nowReposted = db.runTransaction { tx ->
            val vSnap = tx.get(videoRef)
            val rSnap = tx.get(repostRef)
            val curCount = (vSnap.getLong("repostsCount") ?: 0L).coerceAtLeast(0L)

            if (rSnap.exists()) {
                tx.delete(repostRef)
                if (vSnap.exists()) {
                    tx.update(
                        videoRef,
                        mapOf(
                            "repostsCount" to (curCount - 1L).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                false
            } else {
                tx.set(
                    repostRef,
                    mapOf(
                        "userId" to uid,
                        "videoId" to cleanVideoId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (vSnap.exists()) {
                    tx.update(
                        videoRef,
                        mapOf(
                            "repostsCount" to curCount + 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                true
            }
        }.await()

        if (nowReposted && video.userId.isNotBlank() && video.userId != uid) {
            sendVideoNotification(
                recipientId = video.userId,
                actor = actor,
                type = "repost",
                targetId = cleanVideoId,
                message = "reposted your video"
            )
        }
        nowReposted
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "users/${auth.currentUser?.uid}/reposts/${video.id}", auth)
    }

    suspend fun recordViewIfNew(videoId: String): Result<Unit> = runCatching {
        requireUid()
        val videoRef = db.collection("videos").document(videoId)
        db.runTransaction { tx ->
            val snap = tx.get(videoRef)
            if (snap.exists() && snap.getString("status") == "active") {
                val cur = snap.getLong("viewsCount") ?: 0L
                tx.update(
                    videoRef,
                    mapOf(
                        "viewsCount" to cur + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "videos/$videoId", auth)
    }

    suspend fun addComment(
        video: VideoPost,
        actor: UserProfile,
        text: String,
        parentCommentId: String = "",
        replyToUsername: String = ""
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val trimmed = text.trim().take(500)
        require(trimmed.isNotEmpty())
        val videoRef = db.collection("videos").document(video.id)
        val commentId = UUID.randomUUID().toString().replace("-", "")
        val commentRef = videoRef.collection("comments").document(commentId)

        db.runTransaction { tx ->
            val vSnap = tx.get(videoRef)
            val cur = vSnap.getLong("commentsCount") ?: 0L
            val payload = mutableMapOf<String, Any>(
                "videoId" to video.id,
                "userId" to uid,
                "username" to actor.username.ifBlank { "creator" }.take(50),
                "avatarUrl" to actor.avatarUrl.take(2000),
                "text" to trimmed,
                "likeCount" to 0L,
                "heartCount" to 0L,
                "angryCount" to 0L,
                "supportCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanParent = parentCommentId.trim().take(128)
            val cleanReplyTo = replyToUsername.trim().take(50)
            if (cleanParent.isNotEmpty()) {
                payload["parentCommentId"] = cleanParent
                if (cleanReplyTo.isNotEmpty()) {
                    payload["replyToUsername"] = cleanReplyTo
                }
            }
            tx.set(commentRef, payload)
            tx.update(
                videoRef,
                mapOf(
                    "commentsCount" to cur + 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        if (video.userId.isNotBlank() && video.userId != uid) {
            sendVideoNotification(
                recipientId = video.userId,
                actor = actor,
                type = "comment",
                targetId = video.id,
                message = "commented: ${trimmed.take(80)}"
            )
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "videos/${video.id}/comments", auth)
    }

    suspend fun fetchMyCommentReactions(
        videoId: String,
        commentIds: List<String>
    ): Map<String, CommentReactionType> {
        val uid = auth.currentUser?.uid ?: return emptyMap()
        val cleanVideoId = videoId.trim()
        val distinctIds = commentIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(60)
        if (cleanVideoId.isEmpty() || distinctIds.isEmpty()) return emptyMap()
        return coroutineScope {
            distinctIds.map { cid ->
                async {
                    val reaction = runCatching {
                        val snap = db.collection("videos").document(cleanVideoId)
                            .collection("comments").document(cid)
                            .collection("reactions").document(uid)
                            .get()
                            .await()
                        if (!snap.exists()) null
                        else CommentReactionType.fromKey(snap.getString("type"))
                    }.getOrNull()
                    if (reaction != null) cid to reaction else null
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }

    suspend fun toggleCommentReaction(
        videoId: String,
        comment: VideoComment,
        reaction: CommentReactionType,
        actor: UserProfile
    ): Result<CommentReactionType?> = runCatching {
        val uid = requireUid()
        val cleanVideoId = videoId.trim()
        val cleanCommentId = comment.id.trim()
        require(cleanVideoId.isNotEmpty() && cleanCommentId.isNotEmpty()) { "Invalid comment reference" }

        val commentRef = db.collection("videos").document(cleanVideoId)
            .collection("comments").document(cleanCommentId)
        val reactionRef = commentRef.collection("reactions").document(uid)

        val fieldFor = { type: CommentReactionType ->
            when (type) {
                CommentReactionType.LIKE -> "likeCount"
                CommentReactionType.HEART -> "heartCount"
                CommentReactionType.ANGRY -> "angryCount"
                CommentReactionType.SUPPORT -> "supportCount"
            }
        }

        val resultingReaction = db.runTransaction { tx ->
            val cSnap = tx.get(commentRef)
            require(cSnap.exists()) { "Comment no longer exists" }
            val rSnap = tx.get(reactionRef)
            val prevType = if (rSnap.exists()) CommentReactionType.fromKey(rSnap.getString("type")) else null

            val counts = mutableMapOf(
                CommentReactionType.LIKE to (cSnap.getLong("likeCount") ?: 0L).coerceAtLeast(0L),
                CommentReactionType.HEART to (cSnap.getLong("heartCount") ?: 0L).coerceAtLeast(0L),
                CommentReactionType.ANGRY to (cSnap.getLong("angryCount") ?: 0L).coerceAtLeast(0L),
                CommentReactionType.SUPPORT to (cSnap.getLong("supportCount") ?: 0L).coerceAtLeast(0L)
            )

            if (prevType != null) {
                counts[prevType] = ((counts[prevType] ?: 0L) - 1L).coerceAtLeast(0L)
            }

            val nextType = if (prevType == reaction) {
                tx.delete(reactionRef)
                null
            } else {
                counts[reaction] = (counts[reaction] ?: 0L) + 1L
                val reactionPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "videoId" to cleanVideoId,
                    "commentId" to cleanCommentId,
                    "type" to reaction.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!rSnap.exists()) {
                    reactionPayload["createdAt"] = FieldValue.serverTimestamp()
                } else {
                    val existingCreated = rSnap.getTimestamp("createdAt")
                    if (existingCreated != null) reactionPayload["createdAt"] = existingCreated
                }
                tx.set(reactionRef, reactionPayload)
                reaction
            }

            tx.update(
                commentRef,
                mapOf(
                    fieldFor(CommentReactionType.LIKE) to (counts[CommentReactionType.LIKE] ?: 0L),
                    fieldFor(CommentReactionType.HEART) to (counts[CommentReactionType.HEART] ?: 0L),
                    fieldFor(CommentReactionType.ANGRY) to (counts[CommentReactionType.ANGRY] ?: 0L),
                    fieldFor(CommentReactionType.SUPPORT) to (counts[CommentReactionType.SUPPORT] ?: 0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            nextType
        }.await()

        if (resultingReaction != null && comment.userId.isNotBlank() && comment.userId != uid) {
            sendVideoNotification(
                recipientId = comment.userId,
                actor = actor,
                type = "comment_reaction",
                targetId = cleanVideoId,
                message = "reacted ${resultingReaction.emoji} to your comment"
            )
        }
        resultingReaction
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "videos/$videoId/comments/${comment.id}/reactions", auth)
    }

    suspend fun recordShare(video: VideoPost, actor: UserProfile): Result<Unit> = runCatching {
        val uid = requireUid()
        val videoRef = db.collection("videos").document(video.id)
        db.runTransaction { tx ->
            val snap = tx.get(videoRef)
            if (snap.exists()) {
                val cur = snap.getLong("sharesCount") ?: 0L
                tx.update(
                    videoRef,
                    mapOf(
                        "sharesCount" to cur + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()

        if (video.userId.isNotBlank() && video.userId != uid) {
            sendVideoNotification(
                recipientId = video.userId,
                actor = actor,
                type = "share",
                targetId = video.id,
                message = "shared your video"
            )
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "videos/${video.id}", auth)
    }

    suspend fun findSoundForVideo(videoId: String): SoundTrack? = runCatching {
        requireUid()
        val cleanId = videoId.trim()
        if (cleanId.isBlank()) return@runCatching null
        val snap = db.collection("sounds")
            .whereEqualTo("sourceVideoId", cleanId)
            .limit(1)
            .get()
            .await()
        snap.documents.firstOrNull()
            ?.toObject(SoundTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "sounds", auth)
    }.getOrNull()

    suspend fun createSoundTrack(
        title: String,
        artist: String,
        audioUrl: String,
        durationSec: Long,
        isLicensed: Boolean,
        coverUrl: String = "",
        sourceVideoId: String = "",
        sourceCreatorUsername: String = "",
        initialUsesCount: Long = 0L
    ): Result<String> = runCatching {
        val uid = requireUid()
        val soundId = UUID.randomUUID().toString().replace("-", "")
        val payload = buildMap<String, Any> {
            put("title", title.trim().take(150))
            put("artist", artist.trim().take(120))
            put("audioUrl", audioUrl.trim().take(2000))
            put("coverUrl", coverUrl.trim().take(2000))
            if (sourceVideoId.isNotBlank()) put("sourceVideoId", sourceVideoId.trim().take(128))
            if (sourceCreatorUsername.isNotBlank()) put("sourceCreatorUsername", sourceCreatorUsername.trim().take(50))
            put("durationSec", durationSec.coerceIn(1L, 300L))
            put("isLicensed", isLicensed)
            put("creatorId", uid)
            put("usesCount", initialUsesCount.coerceAtLeast(0L))
            put("createdAt", FieldValue.serverTimestamp())
        }
        db.collection("sounds").document(soundId).set(payload).await()
        soundId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.CREATE, "sounds", auth)
    }

    private suspend fun sendVideoNotification(
        recipientId: String,
        actor: UserProfile,
        type: String,
        targetId: String,
        message: String
    ) {
        runCatching {
            val notifId = NotificationRepository.newNotificationId()
            db.collection("notifications").document(notifId).set(
                mapOf(
                    "recipientId" to recipientId,
                    "actorId" to actor.userId,
                    "actorUsername" to actor.username.take(50),
                    "actorAvatarUrl" to actor.avatarUrl.take(2000),
                    "type" to type,
                    "targetId" to targetId,
                    "message" to message.take(400),
                    "isRead" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observeActiveStories(): Flow<List<UserStory>> =
        db.collection("stories")
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.documents.mapNotNull { doc ->
                    doc.toObject(UserStory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                    .filter { (it.mediaUrl.isNotBlank() || it.sourceVideoId.isNotBlank()) && !it.isExpired(nowMs) }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "stories", auth)
                emit(emptyList())
            }

    suspend fun publishStory(
        actor: UserProfile,
        mediaUrl: String,
        thumbnailUrl: String = "",
        caption: String = "",
        sourceVideoId: String = "",
        durationSec: Long = 15L,
        mediaType: String = "video"
    ): Result<UserStory> = runCatching {
        val uid = requireUid()
        val cleanUrl = mediaUrl.trim().take(4000)
        require(cleanUrl.isNotBlank()) { "Story media URL is required" }
        val storyId = UUID.randomUUID().toString().replace("-", "")
        val nowMs = System.currentTimeMillis()
        val expiresAtMs = nowMs + UserStory.STORY_TTL_MS
        val cleanUsername = actor.username.ifBlank { actor.displayName.ifBlank { "creator_${uid.take(6)}" } }.take(50)
        val cleanMediaType = if (mediaType == "image") "image" else "video"
        val cleanDuration = durationSec.coerceIn(1L, 60L)

        val payload = mapOf(
            "userId" to uid,
            "username" to cleanUsername,
            "avatarUrl" to actor.avatarUrl.take(2000),
            "mediaUrl" to cleanUrl,
            "thumbnailUrl" to thumbnailUrl.trim().take(4000),
            "mediaType" to cleanMediaType,
            "caption" to caption.trim().take(500),
            "sourceVideoId" to sourceVideoId.trim().take(128),
            "durationSec" to cleanDuration,
            "expiresAtMs" to expiresAtMs,
            "viewerIds" to emptyList<String>(),
            "createdAt" to FieldValue.serverTimestamp()
        )
        db.collection("stories").document(storyId).set(payload).await()
        UserStory(
            id = storyId,
            userId = uid,
            username = cleanUsername,
            avatarUrl = actor.avatarUrl.take(2000),
            mediaUrl = cleanUrl,
            thumbnailUrl = thumbnailUrl.trim().take(4000),
            mediaType = cleanMediaType,
            caption = caption.trim().take(500),
            sourceVideoId = sourceVideoId.trim().take(128),
            durationSec = cleanDuration,
            expiresAtMs = expiresAtMs,
            viewerIds = emptyList()
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.CREATE, "stories", auth)
    }

    suspend fun markStoryViewed(storyId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        if (storyId.isBlank()) return@runCatching
        db.collection("stories").document(storyId)
            .update("viewerIds", FieldValue.arrayUnion(uid))
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "stories/$storyId", auth)
    }

    suspend fun deleteStory(storyId: String): Result<UserStory?> = runCatching {
        requireUid()
        val cleanId = storyId.trim()
        val ref = db.collection("stories").document(cleanId)
        val existing = runCatching { ref.get().await() }.getOrNull()
            ?.toObject(UserStory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ref.delete().await()
        existing
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "stories/$storyId", auth)
    }

    companion object {
        suspend fun cascadeDeleteVideoDocument(
            db: FirebaseFirestore,
            videoId: String,
            actorUid: String
        ): VideoPost? {
            val cleanId = videoId.trim()
            if (cleanId.isEmpty()) return null
            val videoRef = db.collection("videos").document(cleanId)
            val snap = runCatching { videoRef.get().await() }.getOrNull()
            val snapshotObj = snap?.toObject(VideoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            // 1. Cascade delete comments + nested reactions before removing parent video doc
            runCatching {
                val commentsSnap = videoRef.collection("comments").limit(500).get().await()
                for (commentDoc in commentsSnap.documents) {
                    runCatching {
                        val reactionsSnap = commentDoc.reference.collection("reactions").limit(500).get().await()
                        reactionsSnap.documents.chunked(400).forEach { chunk ->
                            val batch = db.batch()
                            chunk.forEach { batch.delete(it.reference) }
                            batch.commit().await()
                        }
                    }
                }
                commentsSnap.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            // 2. Cascade delete likes subcollection before removing parent video doc
            runCatching {
                val likesSnap = videoRef.collection("likes").limit(500).get().await()
                likesSnap.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            // 3. Remove actor's bookmark and repost for this video if present
            if (actorUid.isNotBlank()) {
                runCatching {
                    db.collection("users").document(actorUid)
                        .collection("bookmarks").document(cleanId)
                        .delete().await()
                }
                runCatching {
                    db.collection("users").document(actorUid)
                        .collection("reposts").document(cleanId)
                        .delete().await()
                }
            }

            // 4. Delete any stories sourced from this deleted video
            runCatching {
                val ownerUid = snapshotObj?.userId?.takeIf { it.isNotBlank() } ?: actorUid
                val storiesSnap = if (ownerUid.isNotBlank()) {
                    db.collection("stories")
                        .whereEqualTo("userId", ownerUid)
                        .whereEqualTo("sourceVideoId", cleanId)
                        .limit(20)
                        .get()
                        .await()
                } else {
                    db.collection("stories")
                        .whereEqualTo("sourceVideoId", cleanId)
                        .limit(20)
                        .get()
                        .await()
                }
                storiesSnap.documents.forEach { storyDoc ->
                    runCatching { storyDoc.reference.delete().await() }
                }
            }

            // 5. Permanently delete parent video document
            if (snap == null || snap.exists()) {
                videoRef.delete().await()
            }
            return snapshotObj
        }
    }
}

