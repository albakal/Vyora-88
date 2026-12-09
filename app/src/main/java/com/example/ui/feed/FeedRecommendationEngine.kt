package com.example.ui.feed

import com.example.data.model.InterestCatalog
import com.example.data.model.VideoPost
import kotlin.math.ln

object FeedRecommendationEngine {

    private const val FRESHNESS_WINDOW_MS = 72L * 60L * 60L * 1000L

    fun computeTrendScore(video: VideoPost, nowMs: Long = System.currentTimeMillis()): Double {
        val views = video.viewsCount.coerceAtLeast(0L).toDouble()
        val likes = video.likesCount.coerceAtLeast(0L).toDouble()
        val comments = video.commentsCount.coerceAtLeast(0L).toDouble()
        val shares = video.sharesCount.coerceAtLeast(0L).toDouble()
        val bookmarks = video.bookmarksCount.coerceAtLeast(0L).toDouble()

        val rawEngagement = views + likes * 4.0 + comments * 6.0 + shares * 8.0 + bookmarks * 5.0
        val logEngagement = ln(1.0 + rawEngagement) * 120.0 + rawEngagement * 0.05

        val createdMs = video.createdAt?.toDate()?.time ?: nowMs
        val ageMs = (nowMs - createdMs).coerceAtLeast(0L)
        val recencyBoost = if (ageMs < FRESHNESS_WINDOW_MS) {
            ((FRESHNESS_WINDOW_MS - ageMs).toDouble() / FRESHNESS_WINDOW_MS.toDouble()) * 220.0
        } else {
            0.0
        }

        return logEngagement + recencyBoost
    }

    /**
     * Ranks the For You feed by prioritizing videos matching [userInterests] at the very start
     * while continuously balancing them with the highest-trending videos from across VYORA.
     */
    fun rankForYouFeed(
        videos: List<VideoPost>,
        userInterests: List<String>,
        followingIds: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis()
    ): List<VideoPost> {
        if (videos.size <= 1) return videos

        val cleanInterests = userInterests.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        val scored = videos.map { video ->
            val followBoost = if (video.userId in followingIds) 60.0 else 0.0
            val trend = computeTrendScore(video, nowMs) + followBoost
            val interestHits = if (cleanInterests.isEmpty()) {
                0
            } else {
                InterestCatalog.countInterestMatches(
                    userInterests = cleanInterests,
                    caption = video.caption,
                    hashtags = video.hashtags,
                    category = video.category
                )
            }
            Triple(video, interestHits, trend)
        }

        if (cleanInterests.isEmpty()) {
            return scored
                .sortedByDescending { it.third }
                .map { it.first }
        }

        val matched = scored
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Triple<VideoPost, Int, Double>> { it.second }
                    .thenByDescending { it.third }
            )
            .map { it.first }

        val trendingRest = scored
            .filter { it.second == 0 }
            .sortedByDescending { it.third }
            .map { it.first }

        if (matched.isEmpty()) return trendingRest
        if (trendingRest.isEmpty()) return matched

        val result = ArrayList<VideoPost>(videos.size)
        var mIdx = 0
        var tIdx = 0

        // Always open the feed with up to 2 videos matching the user's interests
        repeat(2) {
            if (mIdx < matched.size) {
                result.add(matched[mIdx++])
            }
        }

        // Balance: interleave 1 top trending video after every 2 interest-matched videos
        while (mIdx < matched.size || tIdx < trendingRest.size) {
            if (tIdx < trendingRest.size) {
                result.add(trendingRest[tIdx++])
            }
            repeat(2) {
                if (mIdx < matched.size) {
                    result.add(matched[mIdx++])
                }
            }
        }

        return result
    }
}
