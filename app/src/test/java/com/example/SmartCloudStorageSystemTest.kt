package com.example

import com.example.data.model.ActiveReferenceSnapshot
import com.example.data.model.ChannelMovie
import com.example.data.model.CloudAssetStatus
import com.example.data.model.CloudFileClassification
import com.example.data.model.CloudMediaAsset
import com.example.data.model.CloudStoragePool
import com.example.data.model.StorageCleanupLog
import com.example.data.model.StorageGovernancePolicy
import com.example.data.model.VideoPost
import com.example.data.remote.StorageMediaRepository
import com.example.media.VyoraVideoCompressor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartCloudStorageSystemTest {

    @Test
    fun `adaptive video compression downscales 4K 60fps, limits chat clips, and skips compact clips`() {
        val heavy4k = VyoraVideoCompressor.computeAdaptiveProfile(
            width = 3840,
            height = 2160,
            sourceBitrateBps = 22_000_000,
            sourceFps = 60f,
            originalBytes = 85_000_000L,
            durationMs = 30_000L
        )
        assertEquals(720, heavy4k.targetShortSide)
        assertEquals(30, heavy4k.targetFps)
        assertTrue(heavy4k.targetBitrateBps <= 2_400_000)
        assertFalse(heavy4k.shouldSkip)

        val chatClip = VyoraVideoCompressor.computeAdaptiveProfile(
            width = 1080,
            height = 1920,
            sourceBitrateBps = 5_000_000,
            sourceFps = 30f,
            originalBytes = 9_000_000L,
            durationMs = 15_000L,
            isChat = true
        )
        assertEquals(VyoraVideoCompressor.CHAT_SHORT_SIDE_PX, chatClip.targetShortSide)
        assertEquals(24, chatClip.targetFps)
        assertTrue(chatClip.targetBitrateBps <= VyoraVideoCompressor.CHAT_TARGET_BITRATE_BPS)
        assertFalse(chatClip.shouldSkip)

        val compactClip = VyoraVideoCompressor.computeAdaptiveProfile(
            width = 480,
            height = 854,
            sourceBitrateBps = 900_000,
            sourceFps = 30f,
            originalBytes = 1_100_000L,
            durationMs = 10_000L
        )
        assertTrue(compactClip.shouldSkip)
    }

    @Test
    fun `remote URL extraction parses Supabase bucket paths and S3 object keys accurately`() {
        val supaUrl = "https://abcxyz.supabase.co/storage/v1/object/public/vyora-media/videos/u1/clip_42.mp4"
        assertEquals("https://abcxyz.supabase.co", StorageMediaRepository.extractSupabaseBaseEndpoint(supaUrl))
        assertEquals(
            "vyora-media" to "videos/u1/clip_42.mp4",
            StorageMediaRepository.extractSupabaseBucketAndPath(supaUrl)
        )

        val fallbackPair = StorageMediaRepository.extractSupabaseBucketAndPath(
            url = "https://custom.domain/raw",
            fallbackBucket = "fallback-bucket",
            fallbackPath = "/folder/video.mp4"
        )
        assertEquals("fallback-bucket" to "folder/video.mp4", fallbackPair)

        val cdnUrl = "https://cdn.vyora.tv/channels/ch_1/clips/trailer_9.mp4?token=abc#frag"
        assertEquals("channels/ch_1/clips/trailer_9.mp4", StorageMediaRepository.extractObjectKeyFromUrl(cdnUrl))
    }

    @Test
    fun `permanent core and published regular videos remain immune across any age`() {
        val nowMs = 2_000_000_000_000L
        val fiveYearsAgoMs = nowMs - 5L * 365L * 24L * 3600_000L

        val coreAsset = CloudMediaAsset(
            id = "ast_core_1",
            classification = CloudFileClassification.PERMANENT_CORE.key,
            status = CloudAssetStatus.ACTIVE.key,
            mediaUrl = "https://cdn.vyora.tv/logos/vyora_main.png",
            createdAtMs = fiveYearsAgoMs,
            expiresAtMs = fiveYearsAgoMs + 1000L,
            isProtectedFlag = false
        )
        val coreDecision = StorageGovernancePolicy.evaluateDeletionEligibility(coreAsset, nowMs)
        assertFalse(coreDecision.shouldDelete)
        assertEquals("protected_tier", coreDecision.reason)

        val publishedVideoAsset = CloudMediaAsset(
            id = "ast_pub_1",
            classification = CloudFileClassification.PUBLISHED_CONTENT.key,
            status = CloudAssetStatus.ACTIVE.key,
            mediaUrl = "https://cdn.vyora.tv/videos/normal_post.mp4",
            createdAtMs = fiveYearsAgoMs
        )
        val pubDecision = StorageGovernancePolicy.evaluateDeletionEligibility(publishedVideoAsset, nowMs)
        assertFalse(pubDecision.shouldDelete)

        // Defense-in-depth: even if misclassified, active regular VideoPost or active URL ref blocks deletion
        val misclassifiedAsset = CloudMediaAsset(
            id = "ast_mis_1",
            classification = CloudFileClassification.DELETABLE_TRASH.key,
            status = CloudAssetStatus.TRASHED.key,
            mediaUrl = "https://cdn.vyora.tv/videos/still_live.mp4",
            createdAtMs = fiveYearsAgoMs
        )
        val activeVideo = VideoPost(
            id = "v_1",
            videoUrl = misclassifiedAsset.mediaUrl,
            status = "active",
            isLiveReplay = false
        )
        val protectedByVideo = StorageGovernancePolicy.evaluateDeletionEligibility(
            asset = misclassifiedAsset,
            nowMs = nowMs,
            linkedVideo = activeVideo
        )
        assertFalse(protectedByVideo.shouldDelete)
        assertEquals("published_regular_video_protected", protectedByVideo.reason)

        val refSnapshot = ActiveReferenceSnapshot(activeChannelAssetUrls = setOf(misclassifiedAsset.mediaUrl))
        val protectedByRef = StorageGovernancePolicy.evaluateDeletionEligibility(
            asset = misclassifiedAsset,
            nowMs = nowMs,
            activeRefs = refSnapshot
        )
        assertFalse(protectedByRef.shouldDelete)
        assertEquals("active_reference_present", protectedByRef.reason)
    }

    @Test
    fun `channel schedule temp video obeys post-airing delete, error retry hold, and 48h hard cap`() {
        val uploadMs = 1_700_000_000_000L
        val movieUrl = "https://cdn.vyora.tv/channels/ch1/temp_movie.mp4"

        val tempAsset = CloudMediaAsset(
            id = "ast_ch_tmp_1",
            classification = CloudFileClassification.CHANNEL_SCHEDULE_TEMP.key,
            status = CloudAssetStatus.ACTIVE.key,
            mediaUrl = movieUrl,
            retainUntilMs = StorageGovernancePolicy.resolveChannelTempRetainUntilMs(
                uploadedAtMs = uploadMs,
                scheduledEndAtMs = uploadMs + 4L * 3600_000L
            ),
            createdAtMs = uploadMs
        )

        // Before airing completes -> keep
        val scheduledMovie = ChannelMovie(
            id = "m1",
            mediaUrl = movieUrl,
            status = "scheduled",
            playbackVerifiedSuccess = false
        )
        val beforeAiring = StorageGovernancePolicy.evaluateDeletionEligibility(
            asset = tempAsset,
            nowMs = uploadMs + 2L * 3600_000L,
            linkedMovie = scheduledMovie
        )
        assertFalse(beforeAiring.shouldDelete)

        // Playback error or retry active before 48h -> hold safely!
        val retryingMovie = scheduledMovie.copy(
            status = "playing",
            playbackRetryCount = 2L,
            lastPlaybackError = "HLS buffer timeout"
        )
        val duringRetry = StorageGovernancePolicy.evaluateDeletionEligibility(
            asset = tempAsset,
            nowMs = uploadMs + 10L * 3600_000L,
            linkedMovie = retryingMovie
        )
        assertFalse(duringRetry.shouldDelete)
        assertEquals("playback_error_retry_hold", duringRetry.reason)

        // Verified playback completion -> delete immediately
        val completedMovie = scheduledMovie.copy(
            status = "completed",
            playbackVerifiedSuccess = true,
            playbackCompletedAtMs = uploadMs + 4L * 3600_000L
        )
        val afterVerifiedPlay = StorageGovernancePolicy.evaluateDeletionEligibility(
            asset = tempAsset,
            nowMs = uploadMs + 4L * 3600_000L + 5000L,
            linkedMovie = completedMovie
        )
        assertTrue(afterVerifiedPlay.shouldDelete)
        assertEquals("channel_broadcast_completed_verified", afterVerifiedPlay.reason)

        // Even if playback stayed broken/unverified, 48h cap triggers deletion
        val at48h = StorageGovernancePolicy.evaluateDeletionEligibility(
            asset = tempAsset,
            nowMs = uploadMs + StorageGovernancePolicy.CHANNEL_SCHEDULE_MAX_RETENTION_MS,
            linkedMovie = retryingMovie
        )
        assertTrue(at48h.shouldDelete)
        assertEquals("channel_video_48h_cap_reached", at48h.reason)
    }

    @Test
    fun `live recording retains for full 7 days, temp orphans after 60m, and queue prioritizes trash first`() {
        val endedMs = 1_700_000_000_000L
        val sevenDaysMs = StorageGovernancePolicy.LIVE_RECORDING_RETENTION_MS

        val liveAsset = CloudMediaAsset(
            id = "ast_live_1",
            classification = CloudFileClassification.LIVE_RECORDING.key,
            status = CloudAssetStatus.ACTIVE.key,
            mediaUrl = "https://cdn.vyora.tv/live/rec_1.mp4",
            expiresAtMs = StorageGovernancePolicy.resolveLiveRecordingExpiresAtMs(endedMs),
            createdAtMs = endedMs
        )
        assertFalse(
            StorageGovernancePolicy.evaluateDeletionEligibility(
                liveAsset,
                endedMs + sevenDaysMs - 60_000L
            ).shouldDelete
        )
        val expiredLiveDecision = StorageGovernancePolicy.evaluateDeletionEligibility(
            liveAsset,
            endedMs + sevenDaysMs
        )
        assertTrue(expiredLiveDecision.shouldDelete)
        assertEquals("live_recording_7d_expired", expiredLiveDecision.reason)

        val orphanAsset = CloudMediaAsset(
            id = "ast_tmp_1",
            classification = CloudFileClassification.TEMPORARY_PROCESSING.key,
            status = CloudAssetStatus.ACTIVE.key,
            mediaUrl = "https://cdn.vyora.tv/tmp/part1.mp4",
            createdAtMs = endedMs
        )
        assertFalse(
            StorageGovernancePolicy.evaluateDeletionEligibility(
                orphanAsset,
                endedMs + 30L * 60_000L
            ).shouldDelete
        )
        assertTrue(
            StorageGovernancePolicy.evaluateDeletionEligibility(
                orphanAsset,
                endedMs + StorageGovernancePolicy.TEMP_ORPHAN_AGE_MS
            ).shouldDelete
        )

        val trashAsset = CloudMediaAsset(
            id = "ast_trash_1",
            classification = CloudFileClassification.DELETABLE_TRASH.key,
            status = CloudAssetStatus.TRASHED.key,
            mediaUrl = "https://cdn.vyora.tv/trash/old.mp4",
            createdAtMs = endedMs
        )
        val ordered = StorageGovernancePolicy.prioritizeCleanupQueue(
            listOf(liveAsset, tempRetryFailed(trashAsset, endedMs), orphanAsset, trashAsset)
        )
        assertEquals(
            listOf("ast_trash_1", "ast_trash_1", "ast_tmp_1", "ast_live_1"),
            ordered.map { it.id }
        )

        // Exponential backoff blocks immediate retry until nextDeleteRetryAtMs arrives
        val retryHold = StorageGovernancePolicy.evaluateDeletionEligibility(
            tempRetryFailed(trashAsset, endedMs),
            nowMs = endedMs + 60_000L
        )
        assertFalse(retryHold.shouldDelete)
        assertEquals("retry_backoff_pending", retryHold.reason)
    }

    @Test
    fun `storage health summary aggregates pool quota, compression and deduplication savings`() {
        val nowMs = 1_700_000_000_000L
        val pools = listOf(
            CloudStoragePool(id = "p1", usedBytes = 300_000_000L, capacityBytes = 1_000_000_000L, status = "active"),
            CloudStoragePool(id = "p2", usedBytes = 200_000_000L, capacityBytes = 1_000_000_000L, status = "active"),
            CloudStoragePool(id = "p_off", usedBytes = 500_000_000L, capacityBytes = 1_000_000_000L, status = "disabled")
        )
        val assets = listOf(
            CloudMediaAsset(
                id = "a1",
                classification = CloudFileClassification.PUBLISHED_CONTENT.key,
                status = CloudAssetStatus.ACTIVE.key,
                originalBytes = 20_000_000L,
                compressedBytes = 6_000_000L,
                savedBytes = 14_000_000L,
                deduplicatedHits = 2L
            ),
            CloudMediaAsset(
                id = "a2",
                classification = CloudFileClassification.LIVE_RECORDING.key,
                status = CloudAssetStatus.ACTIVE.key,
                originalBytes = 10_000_000L,
                compressedBytes = 4_000_000L,
                savedBytes = 6_000_000L,
                expiresAtMs = nowMs + 6L * 3600_000L
            ),
            CloudMediaAsset(
                id = "a3",
                classification = CloudFileClassification.DELETABLE_TRASH.key,
                status = CloudAssetStatus.DELETE_FAILED.key,
                originalBytes = 5_000_000L,
                compressedBytes = 5_000_000L
            ),
            CloudMediaAsset(
                id = "a_del",
                classification = CloudFileClassification.DELETABLE_TRASH.key,
                status = CloudAssetStatus.DELETED.key,
                originalBytes = 99_000_000L,
                compressedBytes = 50_000_000L
            )
        )
        val latestLog = StorageCleanupLog(
            id = "log_2",
            triggeredBy = "workmanager_24h",
            completedAtMs = nowMs - 1000L,
            deletedCount = 4L,
            freedBytes = 45_000_000L
        )

        val summary = StorageGovernancePolicy.computeStorageHealthSummary(
            pools = pools,
            assets = assets,
            logs = listOf(latestLog),
            nowMs = nowMs
        )

        assertEquals(2_000_000_000L, summary.totalCapacityBytes)
        assertEquals(500_000_000L, summary.totalUsedBytes)
        assertEquals(1_500_000_000L, summary.remainingBytes)
        assertEquals(25.0, summary.usagePercent, 0.01)
        assertEquals(3, summary.activeAssetsCount)
        assertEquals(20_000_000L, summary.compressionSavedBytes)
        assertEquals(12_000_000L, summary.deduplicationSavedBytes) // 2 hits * 6MB
        assertEquals(32_000_000L, summary.totalSavedBytes)
        assertEquals(1, summary.expiringWithin12hCount)
        assertEquals(1, summary.pendingRetryDeletesCount)
        assertNotNull(summary.lastCleanupLog)
        assertEquals("log_2", summary.lastCleanupLog?.id)
    }

    private fun tempRetryFailed(base: CloudMediaAsset, nowMs: Long): CloudMediaAsset =
        base.copy(
            status = CloudAssetStatus.DELETE_FAILED.key,
            deleteAttempts = 1L,
            nextDeleteRetryAtMs = StorageGovernancePolicy.computeNextRetryAtMs(nowMs, 1L)
        )
}
