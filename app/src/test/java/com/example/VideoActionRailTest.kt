package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.model.VideoPost
import com.example.ui.feed.VideoActionRail
import com.example.ui.feed.VideoMoreActionsBottomSheet
import com.example.ui.theme.VyoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoActionRailTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun shortenedSideRail_allButtonsWorkAndDuetReportShareMergedTab() {
        var followClicked = 0
        var likeClicked = 0
        var commentClicked = 0
        var bookmarkClicked = 0
        var repostClicked = 0
        var shareClicked = 0
        var downloadClicked = 0
        var soundClicked = 0
        var duetClicked = 0
        var reportClicked = 0

        val sampleVideo = VideoPost(
            id = "vid1",
            userId = "creator1",
            creatorUsername = "vyora_star",
            soundId = "snd1",
            soundTitle = "Original Sound",
            likesCount = 12,
            commentsCount = 3,
            bookmarksCount = 4,
            repostsCount = 2,
            sharesCount = 5
        )

        composeRule.setContent {
            VyoraTheme {
                var showMoreSheet by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxSize()) {
                    VideoActionRail(
                        video = sampleVideo,
                        isOwnVideo = false,
                        isFollowing = false,
                        isBookmarked = false,
                        isLiked = false,
                        isReposted = false,
                        hasCreatorActiveStory = false,
                        isDownloading = false,
                        downloadProgress = null,
                        discRotation = 0f,
                        onCreatorClick = {},
                        onFollowCreator = { followClicked++ },
                        onToggleLike = { likeClicked++ },
                        onOpenComments = { commentClicked++ },
                        onToggleBookmark = { bookmarkClicked++ },
                        onToggleRepost = { repostClicked++ },
                        onShare = { shareClicked++ },
                        onDownload = { downloadClicked++ },
                        onOpenMoreActions = { showMoreSheet = true },
                        onOpenSound = { soundClicked++ },
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                    if (showMoreSheet) {
                        VideoMoreActionsBottomSheet(
                            videoId = sampleVideo.id,
                            onDuetClick = {
                                showMoreSheet = false
                                duetClicked++
                            },
                            onReportClick = {
                                showMoreSheet = false
                                reportClicked++
                            },
                            onDismiss = { showMoreSheet = false }
                        )
                    }
                }
            }
        }

        // Duet & Report are merged — not separate on the initial rail
        composeRule.onNodeWithTag("duet_button_vid1").assertDoesNotExist()
        composeRule.onNodeWithTag("report_button_vid1").assertDoesNotExist()
        composeRule.onNodeWithTag("more_actions_button_vid1").assertIsDisplayed()

        // Verify every side rail button dispatches properly
        composeRule.onNodeWithTag("follow_badge_vid1").performClick()
        composeRule.onNodeWithTag("like_button_vid1").performClick()
        composeRule.onNodeWithTag("comment_button_vid1").performClick()
        composeRule.onNodeWithTag("bookmark_button_vid1").performClick()
        composeRule.onNodeWithTag("repost_button_vid1").performClick()
        composeRule.onNodeWithTag("share_button_vid1").performClick()
        composeRule.onNodeWithTag("download_button_vid1").performClick()
        composeRule.onNodeWithTag("sound_disc_button_vid1").performClick()

        assertEquals(1, followClicked)
        assertEquals(1, likeClicked)
        assertEquals(1, commentClicked)
        assertEquals(1, bookmarkClicked)
        assertEquals(1, repostClicked)
        assertEquals(1, shareClicked)
        assertEquals(1, downloadClicked)
        assertEquals(1, soundClicked)

        // Open merged More tab -> tap Duet
        composeRule.onNodeWithTag("more_actions_button_vid1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_more_actions_sheet_vid1").assertIsDisplayed()
        composeRule.onNodeWithTag("duet_button_vid1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, duetClicked)
        composeRule.onNodeWithTag("video_more_actions_sheet_vid1").assertDoesNotExist()

        // Re-open merged More tab -> tap Report
        composeRule.onNodeWithTag("more_actions_button_vid1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report_button_vid1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, reportClicked)
        assertFalse(false)
        assertTrue(duetClicked == 1 && reportClicked == 1)
    }
}
