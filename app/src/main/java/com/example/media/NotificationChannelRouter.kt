package com.example.media

enum class NotificationCategory(
    val activeChannelId: String,
    val silentChannelId: String,
    val channelNameAr: String,
    val channelNameEn: String,
    val channelDescAr: String,
    val channelDescEn: String,
    val rawSoundName: String
) {
    MESSAGES(
        activeChannelId = "vyora_ch_messages_v1",
        silentChannelId = "vyora_ch_messages_silent_v1",
        channelNameAr = "الرسائل الخاصة",
        channelNameEn = "Private Messages",
        channelDescAr = "إشعارات صوتية وفورية للرسائل الخاصة الجديدة",
        channelDescEn = "Audible alerts for new private messages",
        rawSoundName = "vyora_notif_message"
    ),
    VIDEOS(
        activeChannelId = "vyora_ch_videos_v1",
        silentChannelId = "vyora_ch_videos_silent_v1",
        channelNameAr = "فيديوهات المتابَعين",
        channelNameEn = "Following New Videos",
        channelDescAr = "تنبيهات عند نشر شخص تتابعه فيديو جديد",
        channelDescEn = "Alerts when someone you follow publishes a new video",
        rawSoundName = "vyora_notif_video"
    ),
    LIVE(
        activeChannelId = "vyora_ch_live_v1",
        silentChannelId = "vyora_ch_live_silent_v1",
        channelNameAr = "البث المباشر",
        channelNameEn = "Live Broadcasts",
        channelDescAr = "تنبيهات فورية عند بدء بث مباشر لمن تتابعهم",
        channelDescEn = "Instant alerts when creators you follow start a live broadcast",
        rawSoundName = "vyora_notif_live"
    ),
    FOLLOWERS(
        activeChannelId = "vyora_ch_followers_v1",
        silentChannelId = "vyora_ch_followers_silent_v1",
        channelNameAr = "المتابعون والأصدقاء",
        channelNameEn = "Followers & Friends",
        channelDescAr = "إشعارات المتابعين الجدد وطلبات الصداقة",
        channelDescEn = "New followers and friend request alerts",
        rawSoundName = "vyora_notif_social"
    ),
    INTERACTIONS(
        activeChannelId = "vyora_ch_interactions_v1",
        silentChannelId = "vyora_ch_interactions_silent_v1",
        channelNameAr = "الإعجابات والتعليقات",
        channelNameEn = "Likes & Comments",
        channelDescAr = "إشعارات الإعجابات والتعليقات وإعادة النشر",
        channelDescEn = "Likes, comments, reactions, and share notifications",
        rawSoundName = "vyora_notif_social"
    ),
    GIFTS(
        activeChannelId = "vyora_ch_gifts_v1",
        silentChannelId = "vyora_ch_gifts_silent_v1",
        channelNameAr = "هدايا وتفاعلات البث المباشر",
        channelNameEn = "Live Gifts & Interactions",
        channelDescAr = "إشعارات الهدايا والتفاعلات المهمة داخل البث المباشر",
        channelDescEn = "Live gifts and important live broadcast interactions",
        rawSoundName = "vyora_notif_gift"
    ),
    VYORA_CHAT_PRIVATE(
        activeChannelId = "vyora_ch_vyora_chat_v1",
        silentChannelId = "vyora_ch_vyora_chat_silent_v1",
        channelNameAr = "رسائل شات فيورا الخاصة",
        channelNameEn = "Vyora Chat Private Messages",
        channelDescAr = "نغمة قصيرة مستقلة لرسائل شات فيورا الخاصة",
        channelDescEn = "Independent tick alerts for Vyora Chat private messages",
        rawSoundName = "vyora_chat_tick"
    ),
    GENERAL(
        activeChannelId = "vyora_ch_general_v1",
        silentChannelId = "vyora_ch_general_silent_v1",
        channelNameAr = "إشعارات فيورا العامة",
        channelNameEn = "VYORA General Alerts",
        channelDescAr = "الدعم الفني والتنبيهات العامة لتطبيق فيورا",
        channelDescEn = "Support replies and general VYORA updates",
        rawSoundName = "vyora_notif_social"
    )
}

data class NotificationSoundToggles(
    val messagesEnabled: Boolean = true,
    val videosEnabled: Boolean = true,
    val liveEnabled: Boolean = true,
    val followersEnabled: Boolean = true,
    val interactionsEnabled: Boolean = true,
    val giftsEnabled: Boolean = true,
    val vyoraChatPrivateTickEnabled: Boolean = true
) {
    fun isEnabledFor(category: NotificationCategory): Boolean = when (category) {
        NotificationCategory.MESSAGES -> messagesEnabled
        NotificationCategory.VIDEOS -> videosEnabled
        NotificationCategory.LIVE -> liveEnabled
        NotificationCategory.FOLLOWERS -> followersEnabled
        NotificationCategory.INTERACTIONS -> interactionsEnabled
        NotificationCategory.GIFTS -> giftsEnabled
        NotificationCategory.VYORA_CHAT_PRIVATE -> vyoraChatPrivateTickEnabled
        NotificationCategory.GENERAL -> interactionsEnabled
    }
}

data class ResolvedNotificationDestination(
    val routeKey: String,
    val targetId: String,
    val actorId: String
)

object NotificationChannelRouter {
    fun categoryForType(rawType: String): NotificationCategory = when (rawType.trim().lowercase()) {
        "message" -> NotificationCategory.MESSAGES
        "video" -> NotificationCategory.VIDEOS
        "live" -> NotificationCategory.LIVE
        "follow", "follow_request", "friend_request", "friend_accept" -> NotificationCategory.FOLLOWERS
        "like", "comment", "comment_reaction", "share", "repost" -> NotificationCategory.INTERACTIONS
        "live_gift", "live_interaction", "live_request" -> NotificationCategory.GIFTS
        "vyora_chat_private" -> NotificationCategory.VYORA_CHAT_PRIVATE
        else -> NotificationCategory.GENERAL
    }

    fun channelIdForType(rawType: String, toggles: NotificationSoundToggles): String {
        val category = categoryForType(rawType)
        val enabled = toggles.isEnabledFor(category)
        return if (enabled) category.activeChannelId else category.silentChannelId
    }

    fun channelIdForType(rawType: String, soundEnabled: Boolean): String {
        val category = categoryForType(rawType)
        return if (soundEnabled) category.activeChannelId else category.silentChannelId
    }

    fun resolveDeepLinkDestination(
        rawType: String,
        targetId: String,
        actorId: String
    ): ResolvedNotificationDestination {
        val type = rawType.trim().lowercase()
        val cleanTarget = targetId.trim()
        val cleanActor = actorId.trim()
        val routeKey = when (type) {
            "live", "live_gift", "live_interaction", "live_request" -> {
                if (cleanTarget.isNotBlank()) "live_room" else "live_lobby"
            }
            "message" -> {
                if (cleanTarget.isNotBlank() && cleanActor.isNotBlank()) "chat" else "messages"
            }
            "vyora_chat_private" -> "vyora_chat"
            "video" -> if (cleanTarget.isNotBlank()) "watch_video" else if (cleanActor.isNotBlank()) "user_profile" else "home"
            "like", "comment", "comment_reaction", "share", "repost" -> {
                if (cleanTarget.isNotBlank()) "watch_video" else if (cleanActor.isNotBlank()) "user_profile" else "notifications"
            }
            "follow", "follow_request", "friend_request", "friend_accept" -> {
                if (cleanActor.isNotBlank()) "user_profile" else "friends"
            }
            "support" -> "support"
            "vyora_tv_channel" -> if (cleanTarget.isNotBlank()) "channel_detail" else "channels"
            else -> "notifications"
        }
        return ResolvedNotificationDestination(
            routeKey = routeKey,
            targetId = cleanTarget,
            actorId = cleanActor
        )
    }
}
