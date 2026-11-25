package com.example.ui

import com.example.data.model.ModerationReport
import com.example.data.model.SoundTrack
import com.example.data.model.TrendingSong
import com.example.data.model.VideoPost

data class OptimisticLikeState(
    val liked: Boolean,
    val baseServerCount: Long,
    val targetCount: Long
)

sealed interface ReportedVideoPreviewUiState {
    data object Hidden : ReportedVideoPreviewUiState
    data class Loading(val videoId: String, val reportId: String = "") : ReportedVideoPreviewUiState
    data class Ready(val video: VideoPost, val reportId: String = "") : ReportedVideoPreviewUiState
    data class Error(val videoId: String, val reportId: String = "", val message: String) : ReportedVideoPreviewUiState
}

object FeedInteractionReducer {

    fun computeOptimisticLike(
        currentDisplayedCount: Long,
        baseServerCount: Long,
        currentlyLiked: Boolean,
        likeOnly: Boolean
    ): OptimisticLikeState? {
        val targetLiked = if (likeOnly) true else !currentlyLiked
        if (likeOnly && currentlyLiked) return null
        val nextCount = if (targetLiked && !currentlyLiked) {
            currentDisplayedCount.coerceAtLeast(0L) + 1L
        } else if (!targetLiked && currentlyLiked) {
            (currentDisplayedCount - 1L).coerceAtLeast(0L)
        } else {
            currentDisplayedCount.coerceAtLeast(0L)
        }
        return OptimisticLikeState(
            liked = targetLiked,
            baseServerCount = baseServerCount.coerceAtLeast(0L),
            targetCount = nextCount
        )
    }

    fun applyOptimisticLikesToVideos(
        videos: List<VideoPost>,
        overrides: Map<String, OptimisticLikeState>
    ): List<VideoPost> {
        if (overrides.isEmpty() || videos.isEmpty()) return videos
        return videos.map { video ->
            val override = overrides[video.id] ?: return@map video
            val resolvedCount = if (video.likesCount != override.baseServerCount) {
                video.likesCount
            } else {
                override.targetCount
            }
            if (resolvedCount == video.likesCount) video else video.copy(likesCount = resolvedCount)
        }
    }

    fun syncLikedVideoIds(
        currentIds: Set<String>,
        fetchedIds: List<String>,
        likedInFeed: Set<String>,
        inFlightIds: Set<String>
    ): Set<String> {
        val updated = HashSet(currentIds)
        for (rawId in fetchedIds) {
            val id = rawId.trim()
            if (id.isEmpty() || id in inFlightIds) continue
            if (id in likedInFeed) updated.add(id) else updated.remove(id)
        }
        return updated
    }

    fun applyOptimisticFollows(
        serverFollowingIds: Set<String>,
        overrides: Map<String, Boolean>
    ): Set<String> {
        if (overrides.isEmpty()) return serverFollowingIds
        val resolved = HashSet(serverFollowingIds)
        for ((uid, isFollowing) in overrides) {
            val clean = uid.trim()
            if (clean.isEmpty()) continue
            if (isFollowing) resolved.add(clean) else resolved.remove(clean)
        }
        return resolved
    }

    fun resolveSoundDetailTargetVideo(
        sourceVideoId: String,
        allVideos: List<VideoPost>,
        matchingVideos: List<VideoPost>
    ): VideoPost? {
        val cleanSourceId = sourceVideoId.trim()
        if (cleanSourceId.isNotEmpty()) {
            return allVideos.firstOrNull { it.id == cleanSourceId }
                ?: matchingVideos.firstOrNull { it.id == cleanSourceId }
        }
        return matchingVideos.firstOrNull()
    }

    fun resolveSoundTrackForDetail(
        soundId: String,
        soundTitle: String,
        sourceVideoId: String,
        sounds: List<SoundTrack>,
        trendingSongs: List<TrendingSong>,
        cloudTracks: List<SoundTrack>
    ): SoundTrack? {
        val cleanSoundId = soundId.trim()
        val cleanSourceVideoId = sourceVideoId.trim()
        val cleanTitle = soundTitle.trim()

        if (cleanSoundId.isNotEmpty()) {
            sounds.firstOrNull { it.id == cleanSoundId }?.let { return it }
            trendingSongs.firstOrNull { it.id == cleanSoundId }?.toSoundTrack()?.let { return it }
            cloudTracks.firstOrNull { it.id == cleanSoundId }?.let { return it }
        }

        if (cleanSourceVideoId.isNotEmpty()) {
            // Do NOT fall back to title matching across other creators' original-sound videos!
            return sounds.firstOrNull { it.sourceVideoId == cleanSourceVideoId }
        }

        if (cleanTitle.isNotEmpty()) {
            sounds.firstOrNull { it.title == cleanTitle }?.let { return it }
            trendingSongs.firstOrNull { it.title == cleanTitle }?.toSoundTrack()?.let { return it }
            cloudTracks.firstOrNull { it.title == cleanTitle }?.let { return it }
        }
        return null
    }

    fun extractReportTargetVideoId(report: ModerationReport): String {
        val type = report.targetType.trim().lowercase()
        val rawTarget = report.targetId.trim()
            .removePrefix("video:")
            .removePrefix("videos/")
            .trim()
        if (type == "video" && rawTarget.isNotEmpty()) {
            return rawTarget
        }
        if (type == "comment") {
            val match = Regex("\\[video:([a-zA-Z0-9_-]+)]").find(report.details)
            if (match != null) {
                return match.groupValues[1].trim()
            }
        }
        return ""
    }
}
