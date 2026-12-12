package com.example

import com.example.media.NotificationCategory
import com.example.media.NotificationChannelRouter
import com.example.media.NotificationSoundToggles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NotificationChannelsAndRoutingTest {

    @Test
    fun allRequiredCategoriesMapToDistinctActiveChannels() {
        val allOn = NotificationSoundToggles()
        val chMessage = NotificationChannelRouter.channelIdForType("message", allOn)
        val chVideo = NotificationChannelRouter.channelIdForType("video", allOn)
        val chLive = NotificationChannelRouter.channelIdForType("live", allOn)
        val chFollow = NotificationChannelRouter.channelIdForType("follow", allOn)
        val chInteraction = NotificationChannelRouter.channelIdForType("like", allOn)
        val chGift = NotificationChannelRouter.channelIdForType("live_gift", allOn)
        val chVyoraChat = NotificationChannelRouter.channelIdForType("vyora_chat_private", allOn)

        val uniqueChannels = setOf(
            chMessage, chVideo, chLive, chFollow, chInteraction, chGift, chVyoraChat
        )
        assertEquals(7, uniqueChannels.size)
        assertEquals(NotificationCategory.MESSAGES.activeChannelId, chMessage)
        assertEquals(NotificationCategory.VIDEOS.activeChannelId, chVideo)
        assertEquals(NotificationCategory.LIVE.activeChannelId, chLive)
        assertEquals(NotificationCategory.FOLLOWERS.activeChannelId, chFollow)
        assertEquals(NotificationCategory.INTERACTIONS.activeChannelId, chInteraction)
        assertEquals(NotificationCategory.GIFTS.activeChannelId, chGift)
        assertEquals(NotificationCategory.VYORA_CHAT_PRIVATE.activeChannelId, chVyoraChat)
    }

    @Test
    fun soundTogglesControlPlatformAndVyoraChatChannelsIndependently() {
        val mutedPlatformMessages = NotificationSoundToggles(messagesEnabled = false)
        assertEquals(
            NotificationCategory.MESSAGES.silentChannelId,
            NotificationChannelRouter.channelIdForType("message", mutedPlatformMessages)
        )
        // Vyora Chat private tick remains independent and active
        assertEquals(
            NotificationCategory.VYORA_CHAT_PRIVATE.activeChannelId,
            NotificationChannelRouter.channelIdForType("vyora_chat_private", mutedPlatformMessages)
        )

        val mutedVyoraChatTick = NotificationSoundToggles(vyoraChatPrivateTickEnabled = false)
        assertEquals(
            NotificationCategory.VYORA_CHAT_PRIVATE.silentChannelId,
            NotificationChannelRouter.channelIdForType("vyora_chat_private", mutedVyoraChatTick)
        )
        assertEquals(
            NotificationCategory.MESSAGES.activeChannelId,
            NotificationChannelRouter.channelIdForType("message", mutedVyoraChatTick)
        )

        val mutedLiveAndGifts = NotificationSoundToggles(liveEnabled = false, giftsEnabled = false)
        assertEquals(
            NotificationCategory.LIVE.silentChannelId,
            NotificationChannelRouter.channelIdForType("live", mutedLiveAndGifts)
        )
        assertEquals(
            NotificationCategory.GIFTS.silentChannelId,
            NotificationChannelRouter.channelIdForType("live_interaction", mutedLiveAndGifts)
        )
        assertNotEquals(
            NotificationCategory.VIDEOS.silentChannelId,
            NotificationChannelRouter.channelIdForType("video", mutedLiveAndGifts)
        )
    }

    @Test
    fun deepLinkDestinationRoutesEveryPushTypeToTargetScreen() {
        val msgDest = NotificationChannelRouter.resolveDeepLinkDestination(
            rawType = "message",
            targetId = "conv_123",
            actorId = "user_bob"
        )
        assertEquals("chat", msgDest.routeKey)
        assertEquals("conv_123", msgDest.targetId)

        val videoDest = NotificationChannelRouter.resolveDeepLinkDestination(
            rawType = "video",
            targetId = "vid_77",
            actorId = "user_bob"
        )
        assertEquals("watch_video", videoDest.routeKey)

        val liveDest = NotificationChannelRouter.resolveDeepLinkDestination(
            rawType = "live_gift",
            targetId = "stream_99",
            actorId = "user_bob"
        )
        assertEquals("live_room", liveDest.routeKey)
        assertEquals("stream_99", liveDest.targetId)

        val followDest = NotificationChannelRouter.resolveDeepLinkDestination(
            rawType = "friend_request",
            targetId = "",
            actorId = "user_bob"
        )
        assertEquals("user_profile", followDest.routeKey)
        assertEquals("user_bob", followDest.actorId)

        val vyoraChatDest = NotificationChannelRouter.resolveDeepLinkDestination(
            rawType = "vyora_chat_private",
            targetId = "chat_ab",
            actorId = "user_alice"
        )
        assertEquals("vyora_chat", vyoraChatDest.routeKey)
        assertEquals("user_alice", vyoraChatDest.actorId)
    }
}
