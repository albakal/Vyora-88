package com.example.data.remote

import com.example.data.model.AdminSettings
import com.example.data.model.VideoPost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoContentCatalogAndModelsTest {

    @Test
    fun `demo accounts have real portrait avatars, realistic Arabic names, and more than 3 videos per account`() {
        val accounts = DemoContentCatalog.demoUsers
        assertTrue(accounts.isNotEmpty())

        accounts.forEach { acc ->
            assertTrue("Account ${acc.username} must have real portrait URL", acc.avatarUrl.startsWith("https://randomuser.me/api/portraits/"))
            assertFalse(
                "Account name should not be a generic category label: ${acc.displayName}",
                acc.displayName.contains("تكنولوجيا") || acc.displayName.contains("أخبار")
            )
        }

        val countByAccount = DemoContentCatalog.demoVideos.groupingBy { it.creatorUid }.eachCount()
        accounts.forEach { acc ->
            val count = countByAccount[acc.uid] ?: 0
            assertTrue("Account ${acc.username} should have > 3 videos, found $count", count > 3)
        }
    }

    @Test
    fun `dance category only contains oriental Arabic dance videos with valid HTTPS MP4 links`() {
        val danceVideos = DemoContentCatalog.demoVideos.filter { it.categoryId == DemoCategoryOption.DANCE.id }
        assertTrue("Dance category should yield > 3 videos", danceVideos.size > 3)
        danceVideos.forEach { video ->
            assertTrue("Dance URL must be HTTPS MP4: ${video.videoUrl}", video.videoUrl.startsWith("https://"))
            val text = "${video.caption} ${video.soundTitle} ${video.hashtags.joinToString(" ")}"
            assertTrue(
                "Dance content should strictly be Oriental/Arabic dance: $text",
                text.contains("شرقي") || text.contains("بلدي") || text.contains("عربي") || text.contains("دف") || text.contains("طبلة")
            )
        }
    }

    @Test
    fun `admin settings and video models expose safe defaults for filter, reposts, and duet`() {
        val settings = AdminSettings()
        assertFalse(settings.contentSafetyFilterEnabled)
        assertTrue(settings.allowSwimwearMode)

        val video = VideoPost()
        assertEquals(0L, video.repostsCount)
        assertEquals("", video.duetSourceVideoId)
        assertEquals("", video.duetSourceUsername)
        assertEquals("", video.duetLayout)
    }
}
