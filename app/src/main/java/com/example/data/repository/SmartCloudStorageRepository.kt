package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.ActiveReferenceSnapshot
import com.example.data.model.ChannelContentDraft
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.CloudAssetStatus
import com.example.data.model.CloudFileClassification
import com.example.data.model.CloudMediaAsset
import com.example.data.model.CloudStoragePool
import com.example.data.model.StorageCleanupLog
import com.example.data.model.StorageGovernancePolicy
import com.example.data.model.VideoPost
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
import com.example.data.remote.ReusableCloudAsset
import com.example.data.remote.StorageMediaRepository
import com.example.media.VyoraVideoCompressor
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

class SmartCloudStorageRepository(
    private val appContext: Context,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val storageRepo: StorageMediaRepository = StorageMediaRepository(appContext),
    private val walletAdminRepo: WalletAdminRepository = WalletAdminRepository(db, auth)
) {
    constructor(
        context: Context,
        storageRepo: StorageMediaRepository = StorageMediaRepository(context.applicationContext),
        walletAdminRepo: WalletAdminRepository = WalletAdminRepository(context.applicationContext)
    ) : this(
        appContext = context.applicationContext,
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance(),
        storageRepo = storageRepo,
        walletAdminRepo = walletAdminRepo
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun observeAssets(isAdmin: Boolean, ownerUid: String): Flow<List<CloudMediaAsset>> {
        val cleanUid = ownerUid.trim()
        if (!isAdmin && cleanUid.isEmpty()) return flowOf(emptyList())
        val query = if (isAdmin) {
            db.collection("cloud_media_assets").limit(250)
        } else {
            db.collection("cloud_media_assets").whereEqualTo("ownerUserId", cleanUid).limit(150)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(CloudMediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.updatedAtMs.takeIf { u -> u > 0L } ?: it.createdAtMs }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "cloud_media_assets", auth)
                emit(emptyList())
            }
    }

    fun observeCleanupLogs(isAdmin: Boolean, ownerUid: String): Flow<List<StorageCleanupLog>> {
        val cleanUid = ownerUid.trim()
        if (!isAdmin && cleanUid.isEmpty()) return flowOf(emptyList())
        val query = if (isAdmin) {
            db.collection("storage_cleanup_logs").limit(30)
        } else {
            db.collection("storage_cleanup_logs").whereEqualTo("triggeredByUid", cleanUid).limit(20)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(StorageCleanupLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.completedAtMs.takeIf { c -> c > 0L } ?: it.startedAtMs }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "storage_cleanup_logs", auth)
                emit(emptyList())
            }
    }

    suspend fun findReusableAssetByHash(
        contentHash: String,
        fileSizeBytes: Long,
        ownerUid: String
    ): ReusableCloudAsset? {
        val cleanHash = contentHash.trim()
        val uid = ownerUid.trim().ifBlank { auth.currentUser?.uid.orEmpty() }
        if (cleanHash.isBlank() || uid.isBlank()) return null
        return runCatching {
            val snap = db.collection("cloud_media_assets")
                .whereEqualTo("ownerUserId", uid)
                .whereEqualTo("contentHash", cleanHash)
                .limit(10)
                .get()
                .await()
            val match = snap.documents.mapNotNull { doc ->
                doc.toObject(CloudMediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.firstOrNull { candidate ->
                candidate.resolvedStatus() == CloudAssetStatus.ACTIVE &&
                    candidate.mediaUrl.startsWith("https://") &&
                    (fileSizeBytes <= 0L || candidate.compressedBytes <= 0L || candidate.compressedBytes == fileSizeBytes)
            } ?: return@runCatching null

            ReusableCloudAsset(
                assetId = match.id,
                mediaUrl = match.mediaUrl,
                thumbnailUrl = match.thumbnailUrl,
                objectKey = match.objectKey,
                thumbnailObjectKey = match.thumbnailObjectKey,
                poolId = match.poolId,
                provider = match.provider,
                fileSizeBytes = match.effectiveStoredBytes()
            )
        }.getOrNull()
    }

    suspend fun incrementDedupHit(assetId: String) {
        val cleanId = assetId.trim()
        if (cleanId.isEmpty()) return
        runCatching {
            db.collection("cloud_media_assets").document(cleanId)
                .update(
                    mapOf(
                        "deduplicatedHits" to FieldValue.increment(1L),
                        "updatedAtMs" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        }
    }

    suspend fun registerUploadedAsset(
        classification: CloudFileClassification,
        mediaUrl: String,
        thumbnailUrl: String = "",
        objectKey: String = "",
        thumbnailObjectKey: String = "",
        provider: String = "",
        poolId: String = "",
        contentHash: String = "",
        originalBytes: Long = 0L,
        compressedBytes: Long = 0L,
        mimeType: String = "video/mp4",
        linkedEntityType: String = "",
        linkedEntityId: String = "",
        linkedChannelId: String = "",
        retainUntilMs: Long = 0L,
        expiresAtMs: Long = 0L
    ): Result<String> = runCatching {
        val uid = requireUid()
        val nowMs = System.currentTimeMillis()
        val assetId = "ast_" + UUID.randomUUID().toString().replace("-", "").take(20)
        val effectiveCompressed = compressedBytes.coerceAtLeast(0L)
        val effectiveOriginal = originalBytes.coerceAtLeast(effectiveCompressed)
        val saved = (effectiveOriginal - effectiveCompressed).coerceAtLeast(0L)

        val asset = CloudMediaAsset(
            id = assetId,
            ownerUserId = uid,
            classification = classification.key,
            status = CloudAssetStatus.ACTIVE.key,
            mediaUrl = mediaUrl,
            thumbnailUrl = thumbnailUrl,
            objectKey = objectKey,
            thumbnailObjectKey = thumbnailObjectKey,
            provider = provider,
            poolId = poolId,
            contentHash = contentHash,
            originalBytes = effectiveOriginal,
            compressedBytes = effectiveCompressed,
            savedBytes = saved,
            deduplicatedHits = 0L,
            mimeType = mimeType,
            linkedEntityType = linkedEntityType,
            linkedEntityId = linkedEntityId,
            linkedChannelId = linkedChannelId,
            playbackVerifiedSuccess = false,
            playbackRetryCount = 0L,
            lastPlaybackError = "",
            airedCompletedAtMs = 0L,
            retainUntilMs = retainUntilMs,
            expiresAtMs = expiresAtMs,
            isProtectedFlag = classification.isProtectedFromAutoDeletion(),
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
        val payload = asset.toFirestoreMap().apply {
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        db.collection("cloud_media_assets").document(assetId).set(payload).await()
        assetId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "cloud_media_assets", auth)
    }

    suspend fun markChannelMoviePlaybackCompleted(
        channelId: String,
        movieId: String
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanCh = channelId.trim()
        val cleanMov = movieId.trim()
        if (cleanCh.isEmpty() || cleanMov.isEmpty()) return@runCatching
        val nowMs = System.currentTimeMillis()
        val movieRef = db.collection("vyora_channels").document(cleanCh)
            .collection("movies").document(cleanMov)
        val snap = runCatching { movieRef.get().await() }.getOrNull() ?: return@runCatching
        val movie = snap.toObject(ChannelMovie::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: return@runCatching

        // Only update completion if actor owns the channel or is admin (viewer devices rely on server timestamps/24h cap)
        val chOwner = movie.ownerUserId
        if (chOwner == uid) {
            runCatching {
                movieRef.update(
                    mapOf(
                        "status" to ChannelMovieStatus.COMPLETED.key,
                        "playbackVerifiedSuccess" to true,
                        "playbackCompletedAtMs" to nowMs,
                        "lastPlaybackError" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        // Check linked temporary channel video asset
        val sourceType = movie.resolvedSourceType()
        if (sourceType.isCloudUploadType()) {
            val assetSnap = runCatching {
                if (movie.assetId.isNotBlank()) {
                    val d = db.collection("cloud_media_assets").document(movie.assetId).get().await()
                    if (d.exists()) listOf(d) else emptyList()
                } else {
                    db.collection("cloud_media_assets")
                        .whereEqualTo("linkedEntityType", "channel_movie")
                        .whereEqualTo("linkedEntityId", cleanMov)
                        .limit(5)
                        .get()
                        .await()
                        .documents
                }
            }.getOrDefault(emptyList())

            for (doc in assetSnap) {
                val asset = doc.toObject(CloudMediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: continue
                if (asset.ownerUserId == uid && asset.resolvedClassification() == CloudFileClassification.CHANNEL_SCHEDULE_TEMP) {
                    runCatching {
                        doc.reference.update(
                            mapOf(
                                "playbackVerifiedSuccess" to true,
                                "airedCompletedAtMs" to nowMs,
                                "lastPlaybackError" to "",
                                "updatedAtMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    // Attempt immediate safe post-airing cleanup if zero active references remain
                    val updatedAsset = asset.copy(
                        playbackVerifiedSuccess = true,
                        airedCompletedAtMs = nowMs,
                        lastPlaybackError = ""
                    )
                    val refs = buildActiveReferenceSnapshot(isAdmin = false, ownerUid = uid)
                    val decision = StorageGovernancePolicy.evaluateDeletionEligibility(
                        asset = updatedAsset,
                        nowMs = nowMs,
                        activeRefs = refs,
                        linkedMovie = movie.copy(
                            status = ChannelMovieStatus.COMPLETED.key,
                            playbackVerifiedSuccess = true,
                            playbackCompletedAtMs = nowMs,
                            lastPlaybackError = ""
                        )
                    )
                    if (decision.shouldDelete) {
                        val pools = loadPoolsSnapshot()
                        storageRepo.updateStoragePools(pools, autoFailover = true)
                        purgeSingleAssetPhysically(updatedAsset, nowMs, errorSamples = mutableListOf())
                    }
                }
            }
        }
        Unit
    }

    suspend fun recordChannelMoviePlaybackFailure(
        channelId: String,
        movieId: String,
        errorDetail: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        val cleanCh = channelId.trim()
        val cleanMov = movieId.trim()
        if (cleanCh.isEmpty() || cleanMov.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        val cleanErr = errorDetail.trim().take(280).ifBlank { "playback_error" }

        runCatching {
            val movieRef = db.collection("vyora_channels").document(cleanCh)
                .collection("movies").document(cleanMov)
            val snap = movieRef.get().await()
            val movie = snap.toObject(ChannelMovie::class.java)
            if (movie != null && movie.ownerUserId == uid && !movie.playbackVerifiedSuccess) {
                movieRef.update(
                    mapOf(
                        "playbackRetryCount" to FieldValue.increment(1L),
                        "lastPlaybackError" to cleanErr,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                if (movie.assetId.isNotBlank()) {
                    db.collection("cloud_media_assets").document(movie.assetId)
                        .update(
                            mapOf(
                                "playbackRetryCount" to FieldValue.increment(1L),
                                "lastPlaybackError" to cleanErr,
                                "updatedAtMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
        }
    }

    suspend fun discardLiveStreamRecording(
        streamId: String,
        localReplayFile: File?
    ): Result<Unit> = runCatching {
        runCatching { localReplayFile?.delete() }
        val uid = auth.currentUser?.uid ?: return@runCatching
        val nowMs = System.currentTimeMillis()
        val pools = loadPoolsSnapshot()
        storageRepo.updateStoragePools(pools, autoFailover = true)
        val snap = runCatching {
            db.collection("cloud_media_assets")
                .whereEqualTo("ownerUserId", uid)
                .whereEqualTo("linkedEntityId", streamId.trim())
                .limit(10)
                .get()
                .await()
        }.getOrNull()
        snap?.documents?.forEach { doc ->
            val asset = doc.toObject(CloudMediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return@forEach
            if (!asset.resolvedClassification().isProtectedFromAutoDeletion()) {
                purgeSingleAssetPhysically(asset, nowMs, errorSamples = mutableListOf())
            }
        }
        Unit
    }

    suspend fun trashOrDeleteRemovedVideo(video: VideoPost, isAdminActor: Boolean = false) {
        val uid = auth.currentUser?.uid ?: return
        val nowMs = System.currentTimeMillis()
        val pools = loadPoolsSnapshot()
        storageRepo.updateStoragePools(pools, autoFailover = true)

        val ownerToQuery = video.userId.ifBlank { uid }
        val candidates = runCatching {
            val byEntity = db.collection("cloud_media_assets")
                .whereEqualTo("ownerUserId", ownerToQuery)
                .whereEqualTo("linkedEntityId", video.id)
                .limit(10)
                .get()
                .await()
                .documents
                .mapNotNull { it.toObject(CloudMediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            if (byEntity.isNotEmpty() || video.videoUrl.isBlank()) {
                byEntity
            } else {
                db.collection("cloud_media_assets")
                    .whereEqualTo("ownerUserId", ownerToQuery)
                    .whereEqualTo("mediaUrl", video.videoUrl.trim())
                    .limit(10)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toObject(CloudMediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            }
        }.getOrDefault(emptyList())

        val targetList = if (candidates.isNotEmpty()) {
            candidates.map {
                it.copy(
                    thumbnailUrl = it.thumbnailUrl.ifBlank { video.thumbnailUrl },
                    classification = CloudFileClassification.DELETABLE_TRASH.key,
                    status = CloudAssetStatus.TRASHED.key,
                    isProtectedFlag = false
                )
            }
        } else {
            listOf(
                CloudMediaAsset(
                    id = "ast_del_${video.id.take(16)}",
                    ownerUserId = ownerToQuery,
                    classification = CloudFileClassification.DELETABLE_TRASH.key,
                    status = CloudAssetStatus.TRASHED.key,
                    mediaUrl = video.videoUrl,
                    thumbnailUrl = video.thumbnailUrl,
                    compressedBytes = video.fileSizeBytes,
                    originalBytes = video.fileSizeBytes,
                    linkedEntityType = "video_deleted",
                    linkedEntityId = video.id,
                    isProtectedFlag = false,
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs
                )
            )
        }

        val refs = buildActiveReferenceSnapshot(isAdmin = isAdminActor, ownerUid = ownerToQuery)
        var purgedPrimaryUrl = false
        for (targetAsset in targetList) {
            if (!StorageGovernancePolicy.isUrlActivelyProtected(targetAsset.mediaUrl, refs)) {
                val res = purgeSingleAssetPhysically(targetAsset, nowMs, errorSamples = mutableListOf())
                if (res.deleted && targetAsset.mediaUrl.isNotBlank()) purgedPrimaryUrl = true
            }
        }
        if (!purgedPrimaryUrl && video.thumbnailUrl.isNotBlank() && !StorageGovernancePolicy.isUrlActivelyProtected(video.thumbnailUrl, refs)) {
            purgeMediaUrlsImmediately(
                urls = listOf(video.thumbnailUrl),
                ownerUid = ownerToQuery,
                isAdminActor = isAdminActor
            )
        }
    }

    suspend fun trashOrDeleteRemovedChannelMovie(movie: ChannelMovie, isAdminActor: Boolean = false) {
        val uid = auth.currentUser?.uid ?: return
        val nowMs = System.currentTimeMillis()
        val pools = loadPoolsSnapshot()
        storageRepo.updateStoragePools(pools, autoFailover = true)

        val ownerUid = movie.ownerUserId.ifBlank { uid }
        val refs = buildActiveReferenceSnapshot(isAdmin = isAdminActor, ownerUid = ownerUid)

        if (!movie.resolvedSourceType().isCloudUploadType()) {
            // Still purge custom uploaded posters stored in Cloudinary / managed pools!
            val poster = movie.posterUrl.trim()
            if (isManagedCloudUrl(poster, pools) && !StorageGovernancePolicy.isUrlActivelyProtected(poster, refs)) {
                purgeMediaUrlsImmediately(listOf(poster), ownerUid = ownerUid, isAdminActor = isAdminActor)
            }
            return
        }

        val byIdDoc = if (movie.assetId.isNotBlank()) {
            runCatching { db.collection("cloud_media_assets").document(movie.assetId).get().await() }.getOrNull()
        } else null
        val asset = byIdDoc?.toObject(CloudMediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: CloudMediaAsset(
                id = "ast_movdel_${movie.id.take(16)}",
                ownerUserId = ownerUid,
                classification = CloudFileClassification.DELETABLE_TRASH.key,
                status = CloudAssetStatus.TRASHED.key,
                mediaUrl = movie.mediaUrl,
                thumbnailUrl = movie.posterUrl,
                linkedEntityType = "channel_movie",
                linkedEntityId = movie.id,
                linkedChannelId = movie.channelId,
                isProtectedFlag = false,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )

        val effectiveAsset = asset.copy(
            mediaUrl = asset.mediaUrl.ifBlank { movie.mediaUrl },
            thumbnailUrl = asset.thumbnailUrl.ifBlank { movie.posterUrl },
            classification = CloudFileClassification.DELETABLE_TRASH.key,
            status = CloudAssetStatus.TRASHED.key,
            isProtectedFlag = false
        )
        if (!StorageGovernancePolicy.isUrlActivelyProtected(effectiveAsset.mediaUrl, refs)) {
            purgeSingleAssetPhysically(effectiveAsset, nowMs, errorSamples = mutableListOf())
        } else if (isManagedCloudUrl(effectiveAsset.thumbnailUrl, pools) &&
            !StorageGovernancePolicy.isUrlActivelyProtected(effectiveAsset.thumbnailUrl, refs)
        ) {
            purgeMediaUrlsImmediately(listOf(effectiveAsset.thumbnailUrl), ownerUid = ownerUid, isAdminActor = isAdminActor)
        }
    }

    /**
     * Immediately destroys one or more managed media URLs (Cloudinary public_id, Supabase, Worker S3)
     * plus any matching non-permanent cloud_media_assets Firestore records, skipping any URL still
     * referenced by another active entity unless skipReferenceCheck is true.
     */
    suspend fun purgeMediaUrlsImmediately(
        urls: List<String>,
        ownerUid: String = auth.currentUser?.uid.orEmpty(),
        isAdminActor: Boolean = false,
        skipReferenceCheck: Boolean = false
    ) {
        val currentUid = auth.currentUser?.uid ?: return
        val cleanUrls = urls.map { it.trim() }.filter { it.startsWith("https://") }.distinct()
        if (cleanUrls.isEmpty()) return

        val nowMs = System.currentTimeMillis()
        val pools = loadPoolsSnapshot()
        storageRepo.updateStoragePools(pools, autoFailover = true)

        val targetOwner = ownerUid.trim().ifBlank { currentUid }
        val refs = if (skipReferenceCheck) {
            ActiveReferenceSnapshot()
        } else {
            buildActiveReferenceSnapshot(isAdmin = isAdminActor, ownerUid = targetOwner)
        }

        val managedUrls = cleanUrls.filter { url ->
            isManagedCloudUrl(url, pools) && (skipReferenceCheck || !StorageGovernancePolicy.isUrlActivelyProtected(url, refs))
        }
        if (managedUrls.isEmpty()) return

        val ownedAssets = runCatching {
            val snap = if (isAdminActor) {
                db.collection("cloud_media_assets").limit(250).get().await()
            } else {
                db.collection("cloud_media_assets").whereEqualTo("ownerUserId", targetOwner).limit(150).get().await()
            }
            snap.documents.mapNotNull { it.toObject(CloudMediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }.getOrDefault(emptyList())

        for (url in managedUrls) {
            val matchedAssets = ownedAssets.filter { it.mediaUrl.trim() == url || it.thumbnailUrl.trim() == url }
            if (matchedAssets.isNotEmpty()) {
                for (matched in matchedAssets) {
                    if (matched.resolvedClassification() == CloudFileClassification.PERMANENT_CORE) {
                        // Direct remote object destroy when user explicitly removed/replaced a logo or avatar
                        storageRepo.deleteCloudObject(
                            url = url,
                            objectKey = if (matched.mediaUrl.trim() == url) matched.objectKey else matched.thumbnailObjectKey,
                            providerHint = matched.provider,
                            poolId = matched.poolId
                        )
                    } else {
                        val trashAsset = matched.copy(
                            classification = CloudFileClassification.DELETABLE_TRASH.key,
                            status = CloudAssetStatus.TRASHED.key,
                            isProtectedFlag = false,
                            mediaUrl = if (matched.mediaUrl.trim() == url) url else matched.mediaUrl,
                            thumbnailUrl = if (matched.thumbnailUrl.trim() == url) url else ""
                        )
                        purgeSingleAssetPhysically(trashAsset, nowMs, errorSamples = mutableListOf())
                    }
                }
            } else {
                val parsedRef = StorageMediaRepository.parseCloudinaryUrl(url)
                if (parsedRef == null || !parsedRef.isDerivedTransformation) {
                    storageRepo.deleteCloudObject(
                        url = url,
                        objectKey = parsedRef?.publicId.orEmpty(),
                        providerHint = if (url.contains("res.cloudinary.com")) "cloudinary" else ""
                    )
                }
            }
        }
    }

    suspend fun executeCleanupCycle(
        context: Context = appContext,
        triggeredBy: String = "workmanager_24h",
        isAdminScan: Boolean = false
    ): StorageCleanupLog {
        val startedAtMs = System.currentTimeMillis()
        val uid = auth.currentUser?.uid.orEmpty()
        var localCacheFreed = VyoraVideoCompressor.purgeStaleLocalTempFiles(context.applicationContext, nowMs = startedAtMs)

        if (uid.isBlank()) {
            return StorageCleanupLog(
                triggeredBy = triggeredBy,
                startedAtMs = startedAtMs,
                completedAtMs = System.currentTimeMillis(),
                localCacheFreedBytes = localCacheFreed
            )
        }

        val pools = loadPoolsSnapshot()
        storageRepo.updateStoragePools(pools, autoFailover = true)

        val refs = buildActiveReferenceSnapshot(isAdmin = isAdminScan, ownerUid = uid)
        val allAssets = loadCandidateAssets(isAdmin = isAdminScan, ownerUid = uid)
        val liveReplaysMap = loadExpiredLiveReplayVideos(isAdmin = isAdminScan, ownerUid = uid, nowMs = startedAtMs)
        val channelMoviesMap = loadChannelMoviesForAssets(allAssets, isAdmin = isAdminScan, ownerUid = uid)

        var skippedProtected = 0L
        val eligibleQueue = mutableListOf<CloudMediaAsset>()

        for (asset in allAssets) {
            val linkedVideo = liveReplaysMap[asset.linkedEntityId]
            val linkedMovie = channelMoviesMap[asset.linkedEntityId]
            val decision = StorageGovernancePolicy.evaluateDeletionEligibility(
                asset = asset,
                nowMs = startedAtMs,
                activeRefs = refs,
                linkedMovie = linkedMovie,
                linkedVideo = linkedVideo
            )
            if (decision.shouldDelete) {
                eligibleQueue.add(asset)
            } else if (
                decision.reason == "protected_tier" ||
                decision.reason == "published_regular_video_protected" ||
                decision.reason == "active_reference_present"
            ) {
                skippedProtected++
            }
        }

        // Also sweep any expired 7-day LIVE_REPLAY video docs that don't yet have a CloudMediaAsset record
        val trackedVideoIds = allAssets.map { it.linkedEntityId }.toSet()
        for ((vidId, replayVideo) in liveReplaysMap) {
            if (vidId !in trackedVideoIds && replayVideo.isReplayExpired(startedAtMs)) {
                eligibleQueue.add(
                    CloudMediaAsset(
                        id = "ast_rep_$vidId",
                        ownerUserId = replayVideo.userId,
                        classification = CloudFileClassification.LIVE_RECORDING.key,
                        status = CloudAssetStatus.ACTIVE.key,
                        mediaUrl = replayVideo.videoUrl,
                        thumbnailUrl = replayVideo.thumbnailUrl,
                        compressedBytes = replayVideo.fileSizeBytes,
                        originalBytes = replayVideo.fileSizeBytes,
                        linkedEntityType = "live_replay",
                        linkedEntityId = vidId,
                        expiresAtMs = replayVideo.replayExpiresAtMs,
                        retainUntilMs = replayVideo.replayExpiresAtMs,
                        isProtectedFlag = false,
                        createdAtMs = replayVideo.createdAt?.toDate()?.time ?: (startedAtMs - StorageGovernancePolicy.LIVE_RECORDING_RETENTION_MS),
                        updatedAtMs = startedAtMs
                    )
                )
            }
        }

        // Also sweep any expired 7-day channel content_drafts across owned/admin channels
        val expiredDrafts = loadExpiredChannelContentDrafts(isAdmin = isAdminScan, ownerUid = uid, nowMs = startedAtMs)
        for (draft in expiredDrafts) {
            if (draft.id !in trackedVideoIds && draft.mediaUrl.startsWith("https://")) {
                eligibleQueue.add(
                    CloudMediaAsset(
                        id = if (draft.assetId.isNotBlank()) draft.assetId else "ast_cdft_${draft.id.take(16)}",
                        ownerUserId = draft.ownerUserId.ifBlank { draft.createdByUid },
                        classification = CloudFileClassification.CHANNEL_CONTENT_DRAFT_7D.key,
                        status = CloudAssetStatus.ACTIVE.key,
                        mediaUrl = draft.mediaUrl,
                        thumbnailUrl = draft.thumbnailUrl,
                        linkedEntityType = "channel_content_draft",
                        linkedEntityId = draft.id,
                        linkedChannelId = draft.channelId,
                        expiresAtMs = draft.expiresAtMs,
                        retainUntilMs = draft.expiresAtMs,
                        isProtectedFlag = false,
                        createdAtMs = draft.createdAt?.toDate()?.time
                            ?: (startedAtMs - StorageGovernancePolicy.CHANNEL_CONTENT_DRAFT_RETENTION_MS),
                        updatedAtMs = startedAtMs
                    )
                )
            }
        }

        val orderedQueue = StorageGovernancePolicy.prioritizeCleanupQueue(eligibleQueue)

        var deletedCount = 0L
        var failedCount = 0L
        var freedBytes = 0L
        var trashPurged = 0L
        var channelTempPurged = 0L
        var liveExpiredPurged = 0L
        var tempOrphansPurged = 0L
        val errorSamples = mutableListOf<String>()

        for (asset in orderedQueue) {
            val res = purgeSingleAssetPhysically(asset, startedAtMs, errorSamples)
            if (res.deleted) {
                deletedCount++
                freedBytes += res.bytesFreed
                when (asset.resolvedClassification()) {
                    CloudFileClassification.DELETABLE_TRASH -> trashPurged++
                    CloudFileClassification.CHANNEL_SCHEDULE_TEMP -> channelTempPurged++
                    CloudFileClassification.LIVE_RECORDING -> liveExpiredPurged++
                    CloudFileClassification.TEMPORARY_PROCESSING -> tempOrphansPurged++
                    else -> Unit
                }
                // Remove expired live replay doc so it no longer appears in feeds
                if (asset.linkedEntityType == "live_replay" && asset.linkedEntityId.isNotBlank()) {
                    runCatching {
                        db.collection("videos").document(asset.linkedEntityId).delete().await()
                    }
                }
                // Remove expired temp channel movie record once its cloud binary is purged cleanly
                if (asset.linkedEntityType == "channel_movie" &&
                    asset.linkedChannelId.isNotBlank() &&
                    asset.linkedEntityId.isNotBlank()
                ) {
                    runCatching {
                        db.collection("vyora_channels").document(asset.linkedChannelId)
                            .collection("movies").document(asset.linkedEntityId)
                            .delete().await()
                    }
                }
                // Remove expired 7-day channel content prep draft once its cloud binary is purged cleanly
                if (asset.linkedEntityType == "channel_content_draft" &&
                    asset.linkedChannelId.isNotBlank() &&
                    asset.linkedEntityId.isNotBlank()
                ) {
                    runCatching {
                        db.collection("vyora_channels").document(asset.linkedChannelId)
                            .collection("content_drafts").document(asset.linkedEntityId)
                            .delete().await()
                    }
                }
            } else {
                failedCount++
            }
        }

        // Purge local cache one more time cleanly
        localCacheFreed += VyoraVideoCompressor.purgeStaleLocalTempFiles(context.applicationContext, maxAgeMs = 1L, nowMs = System.currentTimeMillis())

        val completedAtMs = System.currentTimeMillis()
        val logId = "cln_" + UUID.randomUUID().toString().replace("-", "").take(18)
        val log = StorageCleanupLog(
            id = logId,
            triggeredBy = triggeredBy,
            startedAtMs = startedAtMs,
            completedAtMs = completedAtMs,
            scannedCount = (allAssets.size + liveReplaysMap.size).toLong(),
            deletedCount = deletedCount,
            freedBytes = freedBytes,
            failedCount = failedCount,
            skippedProtectedCount = skippedProtected,
            trashPurgedCount = trashPurged,
            channelTempPurgedCount = channelTempPurged,
            liveExpiredPurgedCount = liveExpiredPurged,
            tempOrphansPurgedCount = tempOrphansPurged,
            localCacheFreedBytes = localCacheFreed,
            errorSamples = errorSamples.take(5)
        )

        runCatching {
            val payload = hashMapOf<String, Any>(
                "triggeredBy" to log.triggeredBy,
                "triggeredByUid" to uid,
                "startedAtMs" to log.startedAtMs,
                "completedAtMs" to log.completedAtMs,
                "scannedCount" to log.scannedCount,
                "deletedCount" to log.deletedCount,
                "freedBytes" to log.freedBytes,
                "failedCount" to log.failedCount,
                "skippedProtectedCount" to log.skippedProtectedCount,
                "trashPurgedCount" to log.trashPurgedCount,
                "channelTempPurgedCount" to log.channelTempPurgedCount,
                "liveExpiredPurgedCount" to log.liveExpiredPurgedCount,
                "tempOrphansPurgedCount" to log.tempOrphansPurgedCount,
                "localCacheFreedBytes" to log.localCacheFreedBytes,
                "errorSamples" to log.errorSamples,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("storage_cleanup_logs").document(logId).set(payload).await()
        }
        return log
    }

    private data class SinglePurgeResult(val deleted: Boolean, val bytesFreed: Long = 0L)

    private suspend fun purgeSingleAssetPhysically(
        asset: CloudMediaAsset,
        nowMs: Long,
        errorSamples: MutableList<String>
    ): SinglePurgeResult {
        if (asset.isProtectedFlag || asset.resolvedClassification().isProtectedFromAutoDeletion()) {
            return SinglePurgeResult(deleted = false)
        }

        val mediaDel = if (asset.mediaUrl.isNotBlank() || asset.objectKey.isNotBlank()) {
            storageRepo.deleteCloudObject(
                url = asset.mediaUrl,
                objectKey = asset.objectKey,
                providerHint = asset.provider,
                poolId = asset.poolId
            )
        } else {
            com.example.data.remote.CloudDeleteResult(deleted = true)
        }

        val mediaCloudRef = if (asset.mediaUrl.startsWith("https://")) {
            StorageMediaRepository.parseCloudinaryUrl(asset.mediaUrl)
        } else null
        val thumbCloudRef = if (asset.thumbnailUrl.startsWith("https://")) {
            StorageMediaRepository.parseCloudinaryUrl(asset.thumbnailUrl)
        } else null
        val isDerivedThumbOfDeletedVideo = thumbCloudRef != null &&
            thumbCloudRef.isDerivedTransformation &&
            mediaCloudRef != null &&
            thumbCloudRef.publicId == mediaCloudRef.publicId

        if (mediaDel.deleted &&
            !isDerivedThumbOfDeletedVideo &&
            (asset.thumbnailUrl.isNotBlank() || asset.thumbnailObjectKey.isNotBlank()) &&
            asset.thumbnailUrl.trim() != asset.mediaUrl.trim()
        ) {
            runCatching {
                storageRepo.deleteCloudObject(
                    url = asset.thumbnailUrl,
                    objectKey = asset.thumbnailObjectKey,
                    providerHint = asset.provider,
                    poolId = asset.poolId
                )
            }
        }

        return if (mediaDel.deleted) {
            val freed = asset.effectiveStoredBytes()
            if (asset.poolId.isNotBlank() && freed > 0L) {
                walletAdminRepo.reportPoolStorageReclaimed(
                    poolId = asset.poolId,
                    bytesFreed = freed,
                    filesFreed = 1L
                )
            }
            if (asset.id.isNotBlank() &&
                !asset.id.startsWith("ast_rep_") &&
                !asset.id.startsWith("ast_cdft_") &&
                !asset.id.startsWith("ast_del_") &&
                !asset.id.startsWith("ast_movdel_") &&
                !asset.id.startsWith("ast_url_")
            ) {
                val docRef = db.collection("cloud_media_assets").document(asset.id)
                val deletedFromDb = runCatching {
                    docRef.delete().await()
                    true
                }.getOrDefault(false)
                if (!deletedFromDb) {
                    runCatching {
                        docRef.update(
                            mapOf(
                                "status" to CloudAssetStatus.DELETED.key,
                                "deletedAtMs" to nowMs,
                                "lastDeleteError" to "",
                                "updatedAtMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            SinglePurgeResult(deleted = true, bytesFreed = freed)
        } else {
            val attempts = asset.deleteAttempts + 1L
            val nextRetry = StorageGovernancePolicy.computeNextRetryAtMs(nowMs, attempts)
            val errMsg = mediaDel.errorMessage.take(260)
            if (errMsg.isNotBlank()) errorSamples.add(errMsg)
            if (asset.id.isNotBlank() &&
                !asset.id.startsWith("ast_rep_") &&
                !asset.id.startsWith("ast_cdft_") &&
                !asset.id.startsWith("ast_del_") &&
                !asset.id.startsWith("ast_movdel_") &&
                !asset.id.startsWith("ast_url_")
            ) {
                runCatching {
                    db.collection("cloud_media_assets").document(asset.id)
                        .update(
                            mapOf(
                                "status" to CloudAssetStatus.DELETE_FAILED.key,
                                "deleteAttempts" to attempts,
                                "nextDeleteRetryAtMs" to nextRetry,
                                "lastDeleteError" to errMsg,
                                "updatedAtMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
            SinglePurgeResult(deleted = false)
        }
    }

    private suspend fun loadPoolsSnapshot(): List<CloudStoragePool> = runCatching {
        db.collection("storage_pools").get().await().documents.mapNotNull {
            it.toObject(CloudStoragePool::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }.getOrDefault(emptyList())

    private suspend fun loadCandidateAssets(isAdmin: Boolean, ownerUid: String): List<CloudMediaAsset> = runCatching {
        val snap = if (isAdmin) {
            db.collection("cloud_media_assets").limit(300).get().await()
        } else {
            db.collection("cloud_media_assets").whereEqualTo("ownerUserId", ownerUid).limit(150).get().await()
        }
        snap.documents.mapNotNull {
            it.toObject(CloudMediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }.getOrDefault(emptyList())

    private suspend fun loadExpiredLiveReplayVideos(
        isAdmin: Boolean,
        ownerUid: String,
        nowMs: Long
    ): Map<String, VideoPost> = runCatching {
        val snap = if (isAdmin) {
            db.collection("videos").whereEqualTo("status", "active").limit(150).get().await()
        } else {
            db.collection("videos").whereEqualTo("userId", ownerUid).limit(100).get().await()
        }
        snap.documents.mapNotNull { doc ->
            doc.toObject(VideoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.filter { it.isLiveReplay && it.replayExpiresAtMs in 1L..nowMs }
            .associateBy { it.id }
    }.getOrDefault(emptyMap())

    private suspend fun loadChannelMoviesForAssets(
        assets: List<CloudMediaAsset>,
        isAdmin: Boolean,
        ownerUid: String
    ): Map<String, ChannelMovie> = runCatching {
        val channelIds = assets
            .filter { it.linkedEntityType == "channel_movie" && it.linkedChannelId.isNotBlank() && (isAdmin || it.ownerUserId == ownerUid) }
            .map { it.linkedChannelId }
            .distinct()
            .take(15)
        val out = HashMap<String, ChannelMovie>()
        for (chId in channelIds) {
            runCatching {
                val movSnap = db.collection("vyora_channels").document(chId).collection("movies").limit(50).get().await()
                movSnap.documents.forEach { d ->
                    d.toObject(ChannelMovie::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.let { mov ->
                        out[mov.id] = mov
                    }
                }
            }
        }
        out
    }.getOrDefault(emptyMap())

    private suspend fun buildActiveReferenceSnapshot(isAdmin: Boolean, ownerUid: String): ActiveReferenceSnapshot {
        val protectedUrls = HashSet<String>()
        val activeVideoUrls = HashSet<String>()
        val activeChannelUrls = HashSet<String>()

        runCatching {
            val vidsSnap = if (isAdmin) {
                db.collection("videos").whereEqualTo("status", "active").limit(120).get().await()
            } else {
                db.collection("videos").whereEqualTo("userId", ownerUid).limit(100).get().await()
            }
            val nowMs = System.currentTimeMillis()
            vidsSnap.documents.mapNotNull { it.toObject(VideoPost::class.java) }.forEach { v ->
                if (!v.isLiveReplay || !v.isReplayExpired(nowMs)) {
                    if (v.videoUrl.isNotBlank()) activeVideoUrls.add(v.videoUrl.trim())
                    if (v.thumbnailUrl.isNotBlank()) protectedUrls.add(v.thumbnailUrl.trim())
                }
            }
        }

        runCatching {
            val chSnap = if (isAdmin) {
                db.collection("vyora_channels").limit(80).get().await()
            } else {
                db.collection("vyora_channels").whereEqualTo("ownerUserId", ownerUid).limit(30).get().await()
            }
            chSnap.documents.forEach { d ->
                listOf("avatarUrl", "coverUrl", "logoUrl", "streamUrl").forEach { key ->
                    d.getString(key)?.trim()?.takeIf { it.startsWith("https://") }?.let { protectedUrls.add(it) }
                }
                runCatching {
                    d.reference.collection("movies").limit(40).get().await().documents.forEach { mov ->
                        mov.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { activeChannelUrls.add(it) }
                        mov.getString("posterUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { protectedUrls.add(it) }
                    }
                }
                runCatching {
                    d.reference.collection("ads").limit(30).get().await().documents.forEach { adDoc ->
                        adDoc.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { protectedUrls.add(it) }
                    }
                }
                val nowDraftMs = System.currentTimeMillis()
                runCatching {
                    d.reference.collection("content_drafts").limit(30).get().await().documents.forEach { draftDoc ->
                        val exp = draftDoc.getLong("expiresAtMs") ?: 0L
                        if (exp <= 0L || exp > nowDraftMs) {
                            draftDoc.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { activeChannelUrls.add(it) }
                            draftDoc.getString("thumbnailUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { protectedUrls.add(it) }
                        }
                    }
                }
            }
        }

        runCatching {
            val storiesSnap = if (isAdmin) {
                db.collection("stories").limit(60).get().await()
            } else {
                db.collection("stories").whereEqualTo("userId", ownerUid).limit(40).get().await()
            }
            val nowMs = System.currentTimeMillis()
            storiesSnap.documents.forEach { s ->
                val exp = s.getLong("expiresAtMs") ?: 0L
                if (exp <= 0L || exp > nowMs) {
                    s.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { protectedUrls.add(it) }
                    s.getString("thumbnailUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { protectedUrls.add(it) }
                }
            }
        }

        runCatching {
            val adsSnap = if (isAdmin) {
                db.collection("ad_campaigns").limit(60).get().await()
            } else {
                db.collection("ad_campaigns").whereEqualTo("userId", ownerUid).limit(40).get().await()
            }
            adsSnap.documents.forEach { adDoc ->
                adDoc.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { protectedUrls.add(it) }
            }
        }

        runCatching {
            if (ownerUid.isNotBlank()) {
                val prof = db.collection("profiles").document(ownerUid).get().await()
                prof.getString("avatarUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { protectedUrls.add(it) }
            }
        }

        return ActiveReferenceSnapshot(
            protectedUrls = protectedUrls,
            activeVideoUrls = activeVideoUrls,
            activeChannelAssetUrls = activeChannelUrls
        )
    }

    private fun isManagedCloudUrl(url: String, pools: List<CloudStoragePool>): Boolean {
        val clean = url.trim()
        if (!clean.startsWith("https://")) return false
        if (clean.contains("res.cloudinary.com/")) return true
        if (clean.contains("/storage/v1/object/")) return true
        return pools.any { p ->
            val ep = p.endpointUrl.trim().trimEnd('/')
            ep.startsWith("https://") && clean.startsWith(ep)
        }
    }

    private suspend fun loadExpiredChannelContentDrafts(
        isAdmin: Boolean,
        ownerUid: String,
        nowMs: Long
    ): List<ChannelContentDraft> = runCatching {
        val chSnap = if (isAdmin) {
            db.collection("vyora_channels").limit(40).get().await()
        } else {
            db.collection("vyora_channels").whereEqualTo("ownerUserId", ownerUid).limit(20).get().await()
        }
        val out = ArrayList<ChannelContentDraft>()
        for (chDoc in chSnap.documents) {
            runCatching {
                val draftsSnap = chDoc.reference.collection("content_drafts").limit(40).get().await()
                draftsSnap.documents.forEach { d ->
                    val draft = d.toObject(ChannelContentDraft::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (draft != null && draft.isExpired(nowMs)) {
                        out.add(draft)
                    }
                }
            }
        }
        out
    }.getOrDefault(emptyList())

    companion object {
        private const val TAG = "SmartCloudStorageRepo"
    }
}
