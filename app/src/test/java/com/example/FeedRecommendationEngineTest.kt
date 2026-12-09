package com.example

import com.example.data.model.InterestCatalog
import com.example.data.model.VideoPost
import com.example.data.remote.DemoCategoryOption
import com.example.data.remote.DemoContentCatalog
import com.example.ui.feed.FeedRecommendationEngine
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class FeedRecommendationEngineTest {

    private fun makeVideo(
        id: String,
        category: String,
        views: Long,
        likes: Long,
        userId: String = "creator_1",
        hashtags: List<String> = emptyList(),
        caption: String = "",
        ageHours: Long = 2L
    ): VideoPost {
        val createdMs = System.currentTimeMillis() - ageHours * 3_600_000L
        return VideoPost(
            id = id,
            userId = userId,
            caption = caption,
            hashtags = hashtags,
            category = category,
            videoUrl = "https://example.com/$id.mp4",
            viewsCount = views,
            likesCount = likes,
            createdAt = Timestamp(Date(createdMs))
        )
    }

    @Test
    fun `when user has interests, matched videos lead first then balance with top trending videos`() {
        val nowMs = System.currentTimeMillis()
        val videos = listOf(
            makeVideo(id = "sports_hot", category = "sports", views = 90_000L, likes = 14_000L, ageHours = 1),
            makeVideo(id = "tech_1", category = "tech", views = 18_000L, likes = 2_400L, ageHours = 1),
            makeVideo(id = "music_viral", category = "music", views = 120_000L, likes = 19_000L, ageHours = 1),
            makeVideo(id = "tech_2", category = "tech", views = 12_000L, likes = 1_500L, ageHours = 2),
            makeVideo(id = "tech_3", category = "tech", views = 6_000L, likes = 700L, ageHours = 3),
            makeVideo(id = "news_mid", category = "news", views = 35_000L, likes = 4_000L, ageHours = 2)
        )

        val ranked = FeedRecommendationEngine.rankForYouFeed(
            videos = videos,
            userInterests = listOf("tech"),
            followingIds = emptySet(),
            nowMs = nowMs
        )

        assertEquals(videos.size, ranked.size)
        // First two slots MUST prioritize matching user interest ("tech")
        assertEquals("tech", ranked[0].category)
        assertEquals("tech", ranked[1].category)
        // Third slot balances with the top trending non-interest video ("music_viral")
        assertEquals("music_viral", ranked[2].id)
        // Fourth slot returns to the remaining matched video ("tech_3")
        assertEquals("tech", ranked[3].category)
        // Remaining slots sorted by trend score ("sports_hot" before "news_mid")
        assertEquals("sports_hot", ranked[4].id)
        assertEquals("news_mid", ranked[5].id)
    }

    @Test
    fun `when user has no selected interests, feed sorts strictly by trend and following boost`() {
        val nowMs = System.currentTimeMillis()
        val low = makeVideo(id = "low", category = "variety", views = 200L, likes = 20L, ageHours = 10)
        val mid = makeVideo(id = "mid", category = "news", views = 5_000L, likes = 500L, ageHours = 5)
        val viral = makeVideo(id = "viral", category = "music", views = 80_000L, likes = 9_000L, ageHours = 1)

        val ranked = FeedRecommendationEngine.rankForYouFeed(
            videos = listOf(low, mid, viral),
            userInterests = emptyList(),
            followingIds = emptySet(),
            nowMs = nowMs
        )

        assertEquals(listOf("viral", "mid", "low"), ranked.map { it.id })
    }

    @Test
    fun `interest inference and demo catalog cover all nine requested categories with valid https urls`() {
        val expectedCategories = setOf(
            "news", "music", "dance", "sports", "fashion", "gaming", "tech", "religion", "variety"
        )
        assertEquals(expectedCategories, DemoCategoryOption.entries.map { it.id }.toSet())

        expectedCategories.forEach { catId ->
            val catVideos = DemoContentCatalog.demoVideos.filter { it.categoryId == catId }
            assertTrue("Expected at least 3 demo videos for category $catId", catVideos.size >= 3)
            catVideos.forEach { v ->
                assertTrue(
                    "Demo video ${v.idSuffix} URL must use HTTPS external source",
                    v.videoUrl.startsWith("https://")
                )
            }
        }

        assertEquals(
            "religion",
            InterestCatalog.inferCategory(
                caption = "ابتهال قرآني وتلاوة خاشعة",
                hashtags = listOf("قرآن")
            )
        )
        assertEquals(
            "dance",
            InterestCatalog.inferCategory(
                caption = "تحدي رقص واستعراض حركي",
                hashtags = listOf("dance")
            )
        )
    }
}
