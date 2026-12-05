package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CloudFileClassification(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    PERMANENT_CORE("permanent_core", "بيانات ووسائط أساسية دائمة", "Permanent Core Media"),
    PUBLISHED_CONTENT("published_content", "محتوى منشور محمي", "Protected Published Content"),
    CHANNEL_SCHEDULE_TEMP("channel_schedule_temp", "فيديو قناة مؤقت (حد أقصى 48س)", "Temp Channel Video (<=48h)"),
    CHANNEL_CONTENT_DRAFT_7D("channel_content_draft_7d", "مسودة تجهيز محتوى القناة (7 أيام)", "Channel Content Draft (7d)"),
    LIVE_RECORDING("live_recording", "تسجيل بث مباشر (7 أيام)", "Live Replay Recording (7d)"),
    TEMPORARY_PROCESSING("temporary_processing", "ملفات معالجة ورفع مؤقتة", "Temp Upload / Processing"),
    DELETABLE_TRASH("deletable_trash", "سلة مهملات قابلة للحذف", "Deletable Trash Queue");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    fun isProtectedFromAutoDeletion(): Boolean =
        this == PERMANENT_CORE || this == PUBLISHED_CONTENT

    fun cleanupPriorityRank(): Int = when (this) {
        DELETABLE_TRASH -> 1
        TEMPORARY_PROCESSING -> 2
        CHANNEL_SCHEDULE_TEMP -> 3
        CHANNEL_CONTENT_DRAFT_7D -> 4
        LIVE_RECORDING -> 5
        PUBLISHED_CONTENT -> 100
        PERMANENT_CORE -> 101
    }

    companion object {
        fun fromKey(raw: String?): CloudFileClassification =
            entries.firstOrNull { it.key.equals(raw?.trim().orEmpty(), ignoreCase = true) }
                ?: PUBLISHED_CONTENT
    }
}

enum class CloudAssetStatus(val key: String) {
    ACTIVE("active"),
    PENDING_DELETE("pending_delete"),
    TRASHED("trashed"),
    DELETED("deleted"),
    DELETE_FAILED("delete_failed");

    companion object {
        fun fromKey(raw: String?): CloudAssetStatus =
            entries.firstOrNull { it.key.equals(raw?.trim().orEmpty(), ignoreCase = true) } ?: ACTIVE
    }
}

@IgnoreExtraProperties
data class CloudMediaAsset(
    @DocumentId val id: String = "",
    val ownerUserId: String = "",
    val classification: String = CloudFileClassification.PUBLISHED_CONTENT.key,
    val status: String = CloudAssetStatus.ACTIVE.key,
    val mediaUrl: String = "",
    val thumbnailUrl: String = "",
    val objectKey: String = "",
    val thumbnailObjectKey: String = "",
    val provider: String = "",
    val poolId: String = "",
    val contentHash: String = "",
    val originalBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val savedBytes: Long = 0L,
    val deduplicatedHits: Long = 0L,
    val mimeType: String = "video/mp4",
    val linkedEntityType: String = "", // "video", "channel_movie", "live_replay", "avatar", "channel_logo", "ad", "chat"
    val linkedEntityId: String = "",
    val linkedChannelId: String = "",
    val playbackVerifiedSuccess: Boolean = false,
    val playbackRetryCount: Long = 0L,
    val lastPlaybackError: String = "",
    val airedCompletedAtMs: Long = 0L,
    val retainUntilMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val deletedAtMs: Long = 0L,
    val deleteAttempts: Long = 0L,
    val nextDeleteRetryAtMs: Long = 0L,
    val lastDeleteError: String = "",
    val isProtectedFlag: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedClassification(): CloudFileClassification =
        CloudFileClassification.fromKey(classification)

    fun resolvedStatus(): CloudAssetStatus =
        CloudAssetStatus.fromKey(status)

    fun effectiveStoredBytes(): Long =
        compressedBytes.coerceAtLeast(0L).takeIf { it > 0L } ?: originalBytes.coerceAtLeast(0L)

    fun toFirestoreMap(): HashMap<String, Any> = hashMapOf(
        "ownerUserId" to ownerUserId.trim().take(128),
        "classification" to resolvedClassification().key,
        "status" to resolvedStatus().key,
        "mediaUrl" to mediaUrl.trim().take(2000),
        "thumbnailUrl" to thumbnailUrl.trim().take(2000),
        "objectKey" to objectKey.trim().take(500),
        "thumbnailObjectKey" to thumbnailObjectKey.trim().take(500),
        "provider" to provider.trim().take(40),
        "poolId" to poolId.trim().take(128),
        "contentHash" to contentHash.trim().take(128),
        "originalBytes" to originalBytes.coerceAtLeast(0L),
        "compressedBytes" to compressedBytes.coerceAtLeast(0L),
        "savedBytes" to savedBytes.coerceAtLeast(0L),
        "deduplicatedHits" to deduplicatedHits.coerceAtLeast(0L),
        "mimeType" to mimeType.trim().take(80),
        "linkedEntityType" to linkedEntityType.trim().take(64),
        "linkedEntityId" to linkedEntityId.trim().take(128),
        "linkedChannelId" to linkedChannelId.trim().take(128),
        "playbackVerifiedSuccess" to playbackVerifiedSuccess,
        "playbackRetryCount" to playbackRetryCount.coerceAtLeast(0L),
        "lastPlaybackError" to lastPlaybackError.trim().take(300),
        "airedCompletedAtMs" to airedCompletedAtMs.coerceAtLeast(0L),
        "retainUntilMs" to retainUntilMs.coerceAtLeast(0L),
        "expiresAtMs" to expiresAtMs.coerceAtLeast(0L),
        "deletedAtMs" to deletedAtMs.coerceAtLeast(0L),
        "deleteAttempts" to deleteAttempts.coerceAtLeast(0L),
        "nextDeleteRetryAtMs" to nextDeleteRetryAtMs.coerceAtLeast(0L),
        "lastDeleteError" to lastDeleteError.trim().take(300),
        "isProtectedFlag" to (isProtectedFlag || resolvedClassification().isProtectedFromAutoDeletion()),
        "createdAtMs" to createdAtMs.coerceAtLeast(0L),
        "updatedAtMs" to updatedAtMs.coerceAtLeast(0L)
    )
}

@IgnoreExtraProperties
data class StorageCleanupLog(
    @DocumentId val id: String = "",
    val triggeredBy: String = "workmanager_24h",
    val startedAtMs: Long = 0L,
    val completedAtMs: Long = 0L,
    val scannedCount: Long = 0L,
    val deletedCount: Long = 0L,
    val freedBytes: Long = 0L,
    val failedCount: Long = 0L,
    val skippedProtectedCount: Long = 0L,
    val trashPurgedCount: Long = 0L,
    val channelTempPurgedCount: Long = 0L,
    val liveExpiredPurgedCount: Long = 0L,
    val tempOrphansPurgedCount: Long = 0L,
    val localCacheFreedBytes: Long = 0L,
    val errorSamples: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class StorageOperationLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val eventType: String = "upload_success", // "upload_success" | "upload_failed" | "failover_switch" | "threshold_alert" | "primary_restored" | "session_resumed" | "health_check" | "remote_delete" | "dedup_hit"
    val severity: String = "info", // "info" | "warning" | "error"
    val poolId: String = "",
    val poolLabel: String = "",
    val provider: String = "",
    val targetPoolId: String = "",
    val targetProvider: String = "",
    val category: String = "",
    val visibility: String = "public",
    val fileId: String = "",
    val sessionId: String = "",
    val objectKey: String = "",
    val mediaUrl: String = "",
    val fileSizeBytes: Long = 0L,
    val httpCode: Int = 0,
    val message: String = "",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toFirestoreMap(): HashMap<String, Any> = hashMapOf(
        "actorUid" to actorUid.trim().take(128),
        "eventType" to eventType.trim().take(48),
        "severity" to severity.trim().take(24),
        "poolId" to poolId.trim().take(128),
        "poolLabel" to poolLabel.trim().take(120),
        "provider" to provider.trim().take(40),
        "targetPoolId" to targetPoolId.trim().take(128),
        "targetProvider" to targetProvider.trim().take(40),
        "category" to category.trim().take(40),
        "visibility" to visibility.trim().take(24),
        "fileId" to fileId.trim().take(128),
        "sessionId" to sessionId.trim().take(128),
        "objectKey" to objectKey.trim().take(500),
        "mediaUrl" to mediaUrl.trim().take(2000),
        "fileSizeBytes" to fileSizeBytes.coerceAtLeast(0L),
        "httpCode" to httpCode,
        "message" to message.trim().take(500),
        "createdAtMs" to createdAtMs.coerceAtLeast(0L)
    )
}

data class BackupRemoteFileItem(
    val fileId: String = "",
    val filename: String = "",
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val category: String = "",
    val visibility: String = "public",
    val ownerId: String = "",
    val cdnUrl: String = "",
    val createdAtRaw: String = ""
)

data class BackupStorageHealthSnapshot(
    val poolId: String = "",
    val baseUrl: String = "",
    val reachable: Boolean = false,
    val httpStatus: Int = 0,
    val latencyMs: Long = 0L,
    val capacityBytes: Long? = null,
    val usedBytes: Long? = null,
    val remainingBytes: Long? = null,
    val filesCount: Int? = null,
    val error: String = "",
    val checkedAtMs: Long = System.currentTimeMillis()
)

data class ActiveReferenceSnapshot(
    val protectedUrls: Set<String> = emptySet(),
    val activeVideoUrls: Set<String> = emptySet(),
    val activeChannelAssetUrls: Set<String> = emptySet()
)

data class DeletionEligibilityDecision(
    val shouldDelete: Boolean,
    val reason: String,
    val priorityRank: Int = Int.MAX_VALUE
)

data class StorageTierBreakdown(
    val classification: CloudFileClassification,
    val count: Int,
    val totalBytes: Long
)

data class StorageHealthSummary(
    val totalCapacityBytes: Long = 0L,
    val totalUsedBytes: Long = 0L,
    val remainingBytes: Long = 0L,
    val usagePercent: Double = 0.0,
    val activeAssetsCount: Int = 0,
    val compressionSavedBytes: Long = 0L,
    val deduplicationSavedBytes: Long = 0L,
    val totalSavedBytes: Long = 0L,
    val expiringWithin12hCount: Int = 0,
    val pendingRetryDeletesCount: Int = 0,
    val breakdownByTier: List<StorageTierBreakdown> = emptyList(),
    val lastCleanupLog: StorageCleanupLog? = null
)

object StorageGovernancePolicy {
    const val CHANNEL_SCHEDULE_MAX_RETENTION_MS: Long = 2L * 24L * 60L * 60L * 1000L // 48h
    const val CHANNEL_CONTENT_DRAFT_RETENTION_MS: Long = 7L * 24L * 60L * 60L * 1000L // 7 days
    const val LIVE_RECORDING_RETENTION_MS: Long = 7L * 24L * 60L * 60L * 1000L // 7 days
    const val CLEANUP_INTERVAL_HOURS: Long = 24L
    const val TEMP_ORPHAN_AGE_MS: Long = 60L * 60L * 1000L // 60 minutes
    const val BASE_RETRY_BACKOFF_MS: Long = 15L * 60L * 1000L // 15 minutes
    const val MAX_RETRY_BACKOFF_MS: Long = 24L * 60L * 60L * 1000L // 24 hours
    const val MAX_DELETION_RETRIES: Int = 5

    fun resolveChannelTempRetainUntilMs(uploadedAtMs: Long, scheduledEndAtMs: Long): Long {
        val safeUpload = uploadedAtMs.coerceAtLeast(0L)
        val hardCapMs = safeUpload + CHANNEL_SCHEDULE_MAX_RETENTION_MS
        return if (scheduledEndAtMs > safeUpload) {
            minOf(hardCapMs, scheduledEndAtMs)
        } else {
            hardCapMs
        }
    }

    fun resolveContentDraftExpiresAtMs(createdAtMs: Long): Long =
        createdAtMs.coerceAtLeast(0L) + CHANNEL_CONTENT_DRAFT_RETENTION_MS

    fun resolveLiveRecordingExpiresAtMs(endedAtMs: Long): Long =
        endedAtMs.coerceAtLeast(0L) + LIVE_RECORDING_RETENTION_MS

    fun isUrlActivelyProtected(url: String, refs: ActiveReferenceSnapshot): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        return clean in refs.protectedUrls ||
            clean in refs.activeVideoUrls ||
            clean in refs.activeChannelAssetUrls
    }

    fun computeNextRetryAtMs(nowMs: Long, retryCount: Long): Long {
        val shift = retryCount.coerceIn(0L, 6L).toInt()
        val delayMs = (BASE_RETRY_BACKOFF_MS * (1L shl shift)).coerceAtMost(MAX_RETRY_BACKOFF_MS)
        return nowMs + delayMs
    }

    fun evaluateDeletionEligibility(
        asset: CloudMediaAsset,
        nowMs: Long,
        activeRefs: ActiveReferenceSnapshot = ActiveReferenceSnapshot(),
        linkedMovie: ChannelMovie? = null,
        linkedVideo: VideoPost? = null
    ): DeletionEligibilityDecision {
        val status = asset.resolvedStatus()
        if (status == CloudAssetStatus.DELETED) {
            return DeletionEligibilityDecision(false, "already_deleted")
        }

        val tier = asset.resolvedClassification()

        // Rule 5 (Core Protection): Never auto-delete permanent core or published user videos/assets
        if (asset.isProtectedFlag || tier.isProtectedFromAutoDeletion()) {
            return DeletionEligibilityDecision(false, "protected_tier")
        }

        // Extra defense-in-depth if linked video is a regular (non-replay) published video
        if (linkedVideo != null && !linkedVideo.isLiveReplay && linkedVideo.status == "active") {
            return DeletionEligibilityDecision(false, "published_regular_video_protected")
        }

        // Rule 6 (Reference Safety): Never delete a URL still actively referenced by protected entities
        if (isUrlActivelyProtected(asset.mediaUrl, activeRefs)) {
            return DeletionEligibilityDecision(false, "active_reference_present")
        }

        // Respect retry backoff when a transient cloud failure happened recently
        if (status == CloudAssetStatus.DELETE_FAILED) {
            if (asset.deleteAttempts >= MAX_DELETION_RETRIES && asset.nextDeleteRetryAtMs > nowMs) {
                return DeletionEligibilityDecision(false, "retry_limit_wait")
            }
            if (asset.nextDeleteRetryAtMs > nowMs) {
                return DeletionEligibilityDecision(false, "retry_backoff_pending")
            }
        }

        val rank = tier.cleanupPriorityRank()

        return when (tier) {
            CloudFileClassification.DELETABLE_TRASH -> {
                DeletionEligibilityDecision(true, "trash_queue_purge", rank)
            }
            CloudFileClassification.TEMPORARY_PROCESSING -> {
                val created = asset.createdAtMs.takeIf { it > 0L } ?: asset.updatedAtMs
                if (created > 0L && (nowMs - created) >= TEMP_ORPHAN_AGE_MS) {
                    DeletionEligibilityDecision(true, "temp_orphan_expired", rank)
                } else {
                    DeletionEligibilityDecision(false, "temp_still_fresh")
                }
            }
            CloudFileClassification.CHANNEL_CONTENT_DRAFT_7D -> {
                val explicitExpiry = asset.expiresAtMs.takeIf { it > 0L }
                    ?: asset.retainUntilMs.takeIf { it > 0L }
                    ?: ((asset.createdAtMs.takeIf { it > 0L } ?: nowMs) + CHANNEL_CONTENT_DRAFT_RETENTION_MS)
                if (nowMs >= explicitExpiry) {
                    DeletionEligibilityDecision(true, "channel_content_draft_7d_expired", rank)
                } else {
                    DeletionEligibilityDecision(false, "draft_within_7d_retention")
                }
            }
            CloudFileClassification.LIVE_RECORDING -> {
                val explicitExpiry = linkedVideo?.replayExpiresAtMs?.takeIf { it > 0L }
                    ?: asset.expiresAtMs.takeIf { it > 0L }
                    ?: asset.retainUntilMs.takeIf { it > 0L }
                    ?: ((asset.createdAtMs.takeIf { it > 0L } ?: nowMs) + LIVE_RECORDING_RETENTION_MS)
                if (nowMs >= explicitExpiry) {
                    DeletionEligibilityDecision(true, "live_recording_7d_expired", rank)
                } else {
                    DeletionEligibilityDecision(false, "within_7d_retention")
                }
            }
            CloudFileClassification.CHANNEL_SCHEDULE_TEMP -> {
                val created = asset.createdAtMs.takeIf { it > 0L } ?: nowMs
                val hardCap48hMs = created + CHANNEL_SCHEDULE_MAX_RETENTION_MS

                // Maximum 2 days from upload: delete once 48h cap elapses
                if (nowMs >= hardCap48hMs) {
                    return DeletionEligibilityDecision(true, "channel_video_48h_cap_reached", rank)
                }

                // Never delete while playback errors or retries are in progress before 48h cap
                val hasActiveErrorOrRetry =
                    (linkedMovie != null && (linkedMovie.lastPlaybackError.isNotBlank() || linkedMovie.playbackRetryCount > 0L) && !linkedMovie.playbackVerifiedSuccess) ||
                        (!asset.playbackVerifiedSuccess && (asset.lastPlaybackError.isNotBlank() || asset.playbackRetryCount > 0L))
                if (hasActiveErrorOrRetry) {
                    return DeletionEligibilityDecision(false, "playback_error_retry_hold")
                }

                val verifiedCompleted = asset.playbackVerifiedSuccess ||
                    (linkedMovie != null && (linkedMovie.playbackVerifiedSuccess ||
                        (linkedMovie.resolvedStatus() == ChannelMovieStatus.COMPLETED && linkedMovie.playbackRetryCount == 0L)))

                if (verifiedCompleted) {
                    DeletionEligibilityDecision(true, "channel_broadcast_completed_verified", rank)
                } else if (linkedMovie == null && asset.airedCompletedAtMs > 0L) {
                    DeletionEligibilityDecision(true, "channel_broadcast_completed_orphaned", rank)
                } else {
                    DeletionEligibilityDecision(false, "awaiting_broadcast_completion_or_48h")
                }
            }
            CloudFileClassification.PUBLISHED_CONTENT,
            CloudFileClassification.PERMANENT_CORE -> {
                DeletionEligibilityDecision(false, "protected_tier")
            }
        }
    }

    fun prioritizeCleanupQueue(candidates: List<CloudMediaAsset>): List<CloudMediaAsset> {
        return candidates.sortedWith(
            compareBy<CloudMediaAsset> { it.resolvedClassification().cleanupPriorityRank() }
                .thenBy { if (it.resolvedStatus() == CloudAssetStatus.DELETE_FAILED) 1 else 0 }
                .thenBy { it.retainUntilMs.takeIf { r -> r > 0L } ?: it.expiresAtMs.takeIf { e -> e > 0L } ?: it.createdAtMs }
        )
    }

    fun computeStorageHealthSummary(
        pools: List<CloudStoragePool>,
        assets: List<CloudMediaAsset>,
        logs: List<StorageCleanupLog>,
        nowMs: Long = System.currentTimeMillis()
    ): StorageHealthSummary {
        val activePools = pools.filter { it.status != "disabled" }
        val totalCap = activePools.sumOf { it.capacityBytes.coerceAtLeast(0L) }
        val totalUsed = activePools.sumOf { it.usedBytes.coerceAtLeast(0L) }
        val remaining = (totalCap - totalUsed).coerceAtLeast(0L)
        val usagePct = if (totalCap > 0L) {
            ((totalUsed.toDouble() / totalCap.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        } else 0.0

        val liveAssets = assets.filter { it.resolvedStatus() != CloudAssetStatus.DELETED }
        val compressionSaved = liveAssets.sumOf { asset ->
            if (asset.savedBytes > 0L) asset.savedBytes
            else if (asset.originalBytes > asset.compressedBytes && asset.compressedBytes > 0L) {
                asset.originalBytes - asset.compressedBytes
            } else 0L
        }
        val dedupeSaved = liveAssets.sumOf { asset ->
            asset.deduplicatedHits.coerceAtLeast(0L) * asset.effectiveStoredBytes()
        }

        val soonCutoffMs = nowMs + 12L * 3600_000L
        val expiringSoon = liveAssets.count { asset ->
            val tier = asset.resolvedClassification()
            !tier.isProtectedFromAutoDeletion() && (
                (asset.expiresAtMs in 1L..soonCutoffMs) ||
                    (asset.retainUntilMs in 1L..soonCutoffMs)
                )
        }
        val pendingRetries = liveAssets.count { it.resolvedStatus() == CloudAssetStatus.DELETE_FAILED }

        val breakdown = CloudFileClassification.entries.map { tier ->
            val items = liveAssets.filter { it.resolvedClassification() == tier }
            StorageTierBreakdown(
                classification = tier,
                count = items.size,
                totalBytes = items.sumOf { it.effectiveStoredBytes() }
            )
        }

        val latestLog = logs.maxByOrNull { it.completedAtMs.takeIf { c -> c > 0L } ?: it.startedAtMs }

        return StorageHealthSummary(
            totalCapacityBytes = totalCap,
            totalUsedBytes = totalUsed,
            remainingBytes = remaining,
            usagePercent = usagePct,
            activeAssetsCount = liveAssets.size,
            compressionSavedBytes = compressionSaved,
            deduplicationSavedBytes = dedupeSaved,
            totalSavedBytes = compressionSaved + dedupeSaved,
            expiringWithin12hCount = expiringSoon,
            pendingRetryDeletesCount = pendingRetries,
            breakdownByTier = breakdown,
            lastCleanupLog = latestLog
        )
    }
}
