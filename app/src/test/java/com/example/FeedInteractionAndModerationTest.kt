package com.example

import com.example.data.model.ModerationReport
import com.example.data.model.SoundTrack
import com.example.data.model.UserProfile
import com.example.data.model.VideoPost
import com.example.ui.FeedInteractionReducer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedInteractionAndModerationTest {

    @Test
    fun `optimistic like updates only targeted video and converges cleanly with server`() {
        val v1 = VideoPost(id = "vid_1", userId = "u1", likesCount = 10L)
        val v2 = VideoPost(id = "vid_2", userId = "u2", likesCount = 5L)

        val opt1 = FeedInteractionReducer.computeOptimisticLike(
            currentDisplayedCount = v1.likesCount,
            baseServerCount = v1.likesCount,
            currentlyLiked = false,
            likeOnly = false
        )
        assertNotNull(opt1)
        assertTrue(opt1!!.liked)
        assertEquals(11L, opt1.targetCount)

        // Apply only to vid_1; vid_2 must remain untouched
        val updatedBeforeServer = FeedInteractionReducer.applyOptimisticLikesToVideos(
            videos = listOf(v1, v2),
            overrides = mapOf("vid_1" to opt1)
        )
        assertEquals(11L, updatedBeforeServer.first { it.id == "vid_1" }.likesCount)
        assertEquals(5L, updatedBeforeServer.first { it.id == "vid_2" }.likesCount)

        // Once server increments to 11L, no double increment occurs
        val v1FromServer = v1.copy(likesCount = 11L)
        val updatedAfterServer = FeedInteractionReducer.applyOptimisticLikesToVideos(
            videos = listOf(v1FromServer, v2),
            overrides = mapOf("vid_1" to opt1)
        )
        assertEquals(11L, updatedAfterServer.first { it.id == "vid_1" }.likesCount)

        // Double-tap (likeOnly = true) on already-liked video does NOT unlike or decrement
        assertNull(
            FeedInteractionReducer.computeOptimisticLike(
                currentDisplayedCount = 11L,
                baseServerCount = 11L,
                currentlyLiked = true,
                likeOnly = true
            )
        )
    }

    @Test
    fun `syncLikedVideoIds preserves in-flight and off-feed likes while updating feed likes`() {
        val currentLiked = setOf("off_feed_vid", "in_flight_vid", "stale_vid")
        val synced = FeedInteractionReducer.syncLikedVideoIds(
            currentIds = currentLiked,
            fetchedIds = listOf("in_flight_vid", "stale_vid", "newly_liked_vid"),
            likedInFeed = setOf("newly_liked_vid"),
            inFlightIds = setOf("in_flight_vid")
        )
        assertTrue("off_feed_vid" in synced)
        assertTrue("in_flight_vid" in synced)
        assertTrue("newly_liked_vid" in synced)
        assertFalse("stale_vid" in synced)
    }

    @Test
    fun `follow overrides and resolvedUserId isolate single target user`() {
        val docOnlyProfile = UserProfile(id = "uid_doc_only", userId = "", username = "creatorA")
        assertEquals("uid_doc_only", docOnlyProfile.resolvedUserId())

        val initialFollowing = setOf("uid_existing")
        val afterFollow = FeedInteractionReducer.applyOptimisticFollows(
            serverFollowingIds = initialFollowing,
            overrides = mapOf("uid_target" to true)
        )
        assertEquals(setOf("uid_existing", "uid_target"), afterFollow)

        val afterUnfollow = FeedInteractionReducer.applyOptimisticFollows(
            serverFollowingIds = afterFollow,
            overrides = mapOf("uid_target" to false)
        )
        assertEquals(setOf("uid_existing"), afterUnfollow)
    }

    @Test
    fun `sound detail resolution selects exact source video instead of first video with matching title`() {
        val firstVideo = VideoPost(
            id = "vid_first",
            userId = "u1",
            soundId = "",
            soundTitle = "Original Sound",
            videoUrl = "https://cdn.example.com/first.mp4"
        )
        val clickedThirdVideo = VideoPost(
            id = "vid_third",
            userId = "u1",
            soundId = "",
            soundTitle = "Original Sound",
            videoUrl = "https://cdn.example.com/third.mp4"
        )
        val extractedFirstSound = SoundTrack(
            id = "snd_first",
            title = "Original Sound",
            sourceVideoId = "vid_first",
            audioUrl = "https://cdn.example.com/first.m4a"
        )
        val extractedThirdSound = SoundTrack(
            id = "snd_third",
            title = "Original Sound",
            sourceVideoId = "vid_third",
            audioUrl = "https://cdn.example.com/third.m4a"
        )

        // When user clicks vid_third on profile, resolveSoundDetailTargetVideo MUST pick vid_third (not vid_first)
        val resolvedTarget = FeedInteractionReducer.resolveSoundDetailTargetVideo(
            sourceVideoId = "vid_third",
            allVideos = listOf(firstVideo, clickedThirdVideo),
            matchingVideos = listOf(firstVideo, clickedThirdVideo)
        )
        assertNotNull(resolvedTarget)
        assertEquals("vid_third", resolvedTarget!!.id)

        // When resolved sound lookup runs for vid_third before it has its own soundId,
        // it must pick snd_third (matched by sourceVideoId) and NOT snd_first (matched only by title)
        val resolvedTrackForThird = FeedInteractionReducer.resolveSoundTrackForDetail(
            soundId = "",
            soundTitle = "Original Sound",
            sourceVideoId = "vid_third",
            sounds = listOf(extractedFirstSound, extractedThirdSound),
            trendingSongs = emptyList(),
            cloudTracks = emptyList()
        )
        assertNotNull(resolvedTrackForThird)
        assertEquals("snd_third", resolvedTrackForThird!!.id)

        // If vid_third hasn't been extracted yet, do NOT substitute snd_first by title alone!
        val unextractedThird = FeedInteractionReducer.resolveSoundTrackForDetail(
            soundId = "",
            soundTitle = "Original Sound",
            sourceVideoId = "vid_third",
            sounds = listOf(extractedFirstSound),
            trendingSongs = emptyList(),
            cloudTracks = emptyList()
        )
        assertNull(unextractedThird)
    }

    @Test
    fun `extractReportTargetVideoId parses video and comment moderation reports cleanly`() {
        val plainVideoReport = ModerationReport(
            id = "rep1",
            targetType = "video",
            targetId = "vid_999"
        )
        assertEquals("vid_999", FeedInteractionReducer.extractReportTargetVideoId(plainVideoReport))

        val prefixedVideoReport = ModerationReport(
            id = "rep2",
            targetType = "VIDEO",
            targetId = " video: vid_abc_123 "
        )
        assertEquals("vid_abc_123", FeedInteractionReducer.extractReportTargetVideoId(prefixedVideoReport))

        val commentReport = ModerationReport(
            id = "rep3",
            targetType = "comment",
            targetId = "cmt_456",
            details = "[video:vid_parent_77] spam comment"
        )
        assertEquals("vid_parent_77", FeedInteractionReducer.extractReportTargetVideoId(commentReport))

        val explicitVideoCommentReport = ModerationReport(
            id = "rep4",
            targetType = "comment",
            targetId = "cmt_789",
            videoId = "vid_direct_88",
            targetUserId = "u_bad",
            targetUsername = "bad_user",
            commentText = "offensive comment",
            details = "[video:vid_fallback] extra notes"
        )
        assertEquals("vid_direct_88", FeedInteractionReducer.extractReportTargetVideoId(explicitVideoCommentReport))
    }

    @Test
    fun `computeCommentReactionCounts adds switches and removes all four reactions accurately`() {
        val base = com.example.data.model.VideoComment(
            id = "c1",
            videoId = "v1",
            userId = "u1",
            text = "Great video!"
        )
        assertEquals(0L, base.totalReactionsCount())

        // 1. Add LIKE
        val (afterLike, selLike) = FeedInteractionReducer.computeCommentReactionCounts(
            comment = base,
            previousReaction = null,
            clickedReaction = com.example.data.model.CommentReactionType.LIKE
        )
        assertEquals(com.example.data.model.CommentReactionType.LIKE, selLike)
        assertEquals(1L, afterLike.likeCount)
        assertEquals(1L, afterLike.totalReactionsCount())

        // 2. Switch LIKE -> HEART
        val (afterHeart, selHeart) = FeedInteractionReducer.computeCommentReactionCounts(
            comment = afterLike,
            previousReaction = selLike,
            clickedReaction = com.example.data.model.CommentReactionType.HEART
        )
        assertEquals(com.example.data.model.CommentReactionType.HEART, selHeart)
        assertEquals(0L, afterHeart.likeCount)
        assertEquals(1L, afterHeart.heartCount)

        // 3. Switch HEART -> ANGRY
        val (afterAngry, selAngry) = FeedInteractionReducer.computeCommentReactionCounts(
            comment = afterHeart,
            previousReaction = selHeart,
            clickedReaction = com.example.data.model.CommentReactionType.ANGRY
        )
        assertEquals(com.example.data.model.CommentReactionType.ANGRY, selAngry)
        assertEquals(0L, afterAngry.heartCount)
        assertEquals(1L, afterAngry.angryCount)

        // 4. Switch ANGRY -> SUPPORT
        val (afterSupport, selSupport) = FeedInteractionReducer.computeCommentReactionCounts(
            comment = afterAngry,
            previousReaction = selAngry,
            clickedReaction = com.example.data.model.CommentReactionType.SUPPORT
        )
        assertEquals(com.example.data.model.CommentReactionType.SUPPORT, selSupport)
        assertEquals(0L, afterSupport.angryCount)
        assertEquals(1L, afterSupport.supportCount)

        // 5. Toggle SUPPORT off -> back to zero
        val (afterToggleOff, selNone) = FeedInteractionReducer.computeCommentReactionCounts(
            comment = afterSupport,
            previousReaction = selSupport,
            clickedReaction = com.example.data.model.CommentReactionType.SUPPORT
        )
        assertNull(selNone)
        assertEquals(0L, afterToggleOff.supportCount)
        assertEquals(0L, afterToggleOff.totalReactionsCount())
    }
}
