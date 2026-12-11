package com.example

import com.example.data.model.UserStory
import com.example.data.model.VideoPost
import com.example.ui.feed.StoryPlaybackKind
import com.example.ui.feed.enrichStoriesWithVideos
import com.example.ui.feed.isLikelyStaticImageUrl
import com.example.ui.feed.resolveStoryPlaybackKind
import com.example.ui.feed.resolveStoryPlaybackUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryPlaybackResolverTest {

    @Test
    fun `video URL with extension or token resolves to VIDEO playback kind`() {
        val story = UserStory(
            id = "s1",
            userId = "u1",
            mediaUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/videos%2Fclip.mp4?alt=media&token=abc",
            thumbnailUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/thumbs%2Fclip.jpg?alt=media",
            mediaType = "video"
        )
        val url = resolveStoryPlaybackUrl(story)
        assertEquals(story.mediaUrl, url)
        assertEquals(StoryPlaybackKind.VIDEO, resolveStoryPlaybackKind(story, url))
    }

    @Test
    fun `story with thumbnail mistakenly stored as mediaUrl recovers source VideoPost videoUrl`() {
        val video = VideoPost(
            id = "vid_123",
            userId = "u1",
            videoUrl = "https://cdn.vyora.app/streams/real_video.mp4",
            thumbnailUrl = "https://cdn.vyora.app/thumbs/poster.jpg",
            durationSec = 22L
        )
        val brokenStory = UserStory(
            id = "s2",
            userId = "u1",
            mediaUrl = "https://cdn.vyora.app/thumbs/poster.jpg",
            thumbnailUrl = "https://cdn.vyora.app/thumbs/poster.jpg",
            mediaType = "video",
            sourceVideoId = "vid_123"
        )

        val enriched = enrichStoriesWithVideos(
            stories = listOf(brokenStory),
            videosById = mapOf(video.id to video)
        )
        assertEquals(1, enriched.size)
        assertEquals(video.videoUrl, enriched.first().mediaUrl)
        assertEquals(StoryPlaybackKind.VIDEO, resolveStoryPlaybackKind(enriched.first()))
    }

    @Test
    fun `story with blank mediaUrl and valid sourceVideoId resolves video URL`() {
        val video = VideoPost(
            id = "vid_456",
            userId = "u2",
            videoUrl = "https://cdn.vyora.app/videos/clip456.mp4",
            thumbnailUrl = "https://cdn.vyora.app/thumbs/456.jpg",
            durationSec = 18L
        )
        val story = UserStory(
            id = "s3",
            userId = "u2",
            mediaUrl = "",
            thumbnailUrl = "https://cdn.vyora.app/thumbs/456.jpg",
            sourceVideoId = "vid_456"
        )

        val enriched = enrichStoriesWithVideos(listOf(story), mapOf(video.id to video))
        assertEquals(video.videoUrl, enriched.single().mediaUrl)
        assertEquals("video", enriched.single().mediaType)
        assertEquals(StoryPlaybackKind.VIDEO, resolveStoryPlaybackKind(enriched.single()))
    }

    @Test
    fun `image-only story without video URL resolves to IMAGE kind`() {
        val story = UserStory(
            id = "s4",
            userId = "u3",
            mediaUrl = "https://cdn.vyora.app/photos/moment.webp?size=large",
            mediaType = "image"
        )
        assertTrue(isLikelyStaticImageUrl(story.mediaUrl))
        assertFalse(isLikelyStaticImageUrl("https://cdn.vyora.app/videos/moment.mp4?token=1"))
        assertEquals(StoryPlaybackKind.IMAGE, resolveStoryPlaybackKind(story))
    }
}
