package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    @get:PropertyName("isPrivate") val isPrivate: Boolean = false,
    @get:PropertyName("isBanned") val isBanned: Boolean = false,
    @get:PropertyName("isVerified") val isVerified: Boolean = false,
    val accountStatus: String = "active",
    val statusReason: String = "",
    val deactivatedAtMs: Long = 0L,
    val deletionScheduledAtMs: Long = 0L,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val likesCount: Long = 0L,
    val interests: List<String> = emptyList(),
    val language: String = "ar",
    val themeMode: String = "dark",
    val agencyId: String = "",
    val agencyName: String = "",
    val agencyRole: String = "",
    val vyoraRank: Int = 1,
    val seedTag: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedUserId(): String = userId.ifBlank { id }.trim()

    @Exclude
    fun isHiddenFromPlatform(): Boolean =
        isBanned || accountStatus == "deactivated" || accountStatus == "pending_deletion"

    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_DEACTIVATED = "deactivated"
        const val STATUS_PENDING_DELETION = "pending_deletion"
        const val DELETION_GRACE_PERIOD_MS = 7L * 24L * 60L * 60L * 1000L
    }
}

data class InterestTopic(
    val id: String,
    val emoji: String,
    val labelEn: String,
    val labelAr: String,
    val keywords: List<String>
) {
    fun localizedLabel(isArabic: Boolean): String = if (isArabic) labelAr else labelEn
}

object InterestCatalog {
    val topics: List<InterestTopic> = listOf(
        InterestTopic("news", "📰", "News & Culture", "أخبار وترند", listOf("news", "breaking", "report", "headline", "story", "culture", "أخبار", "عاجل", "تقرير", "ترند", "ثقافة")),
        InterestTopic("music", "🎵", "Music & Songs", "أغاني وموسيقى", listOf("music", "song", "singer", "beat", "concert", "trend", "أغاني", "أغنية", "موسيقى", "مهرجان", "طرب", "غناء")),
        InterestTopic("dance", "💃", "Dance & Choreography", "رقص واستعراض", listOf("dance", "dancer", "choreography", "ballet", "hiphop", "رقص", "استعراض", "رقصة", "تحدي_رقص")),
        InterestTopic("sports", "⚽", "Sports & Football", "رياضة وكرة قدم", listOf("sport", "sports", "football", "soccer", "basketball", "gym", "goal", "رياضة", "كورة", "كرة_قدم", "أهداف", "ملعب", "الأهلي", "الزمالك")),
        InterestTopic("fashion", "👗", "Style & Fashion", "ستايل وموضة", listOf("fashion", "style", "outfit", "beauty", "look", "runway", "ستايل", "موضة", "إطلالة", "أناقة", "ملابس", "تجميل")),
        InterestTopic("gaming", "🎮", "Gaming", "ألعاب الفيديو", listOf("game", "gaming", "gamer", "esports", "pubg", "fifa", "arcade", "tetris", "ألعاب", "جيمينج", "ببجي", "فيفا", "تحدي")),
        InterestTopic("tech", "📱", "Technology & AI", "تكنولوجيا وتقنية", listOf("tech", "technology", "phone", "app", "ai", "coding", "robot", "space", "تكنولوجيا", "تقنية", "برمجة", "موبايل", "ذكاء")),
        InterestTopic("religion", "🕌", "Quran & Supplications", "ابتهالات قرآنية ودين", listOf("quran", "duaa", "dua", "nasheed", "islam", "tilawat", "قرآن", "قرآنية", "ابتهالات", "ابتهال", "تلاوة", "دعاء", "أدعية", "دين", "تواشيح")),
        InterestTopic("variety", "🌟", "Variety & Trends", "منوعات عامة", listOf("variety", "viral", "life", "daily", "nature", "منوعات", "لقطات", "لايف_ستايل", "يومي", "طبيعة")),
        InterestTopic("comedy", "😂", "Comedy & Skits", "كوميديا ومقالب", listOf("comedy", "funny", "prank", "ضحك", "كوميديا", "مقالب", "نكت")),
        InterestTopic("cooking", "🍲", "Food & Cooking", "طبخ ووصفات", listOf("food", "cook", "recipe", "أكل", "طبخ", "وصفات", "حلويات")),
        InterestTopic("cars", "🏎️", "Cars & Motors", "سيارات وموتوسيكلات", listOf("car", "auto", "drift", "سيارات", "عربيات", "سباق")),
        InterestTopic("travel", "✈️", "Travel & Vlogs", "سفر وفلوجات", listOf("travel", "vlog", "egypt", "سفر", "فلوج", "سياحة")),
        InterestTopic("education", "📚", "Tips & Education", "تعليم ومعلومات", listOf("learn", "study", "tips", "تعليم", "معلومة", "نصائح")),
        InterestTopic("art", "🎨", "Art & Photography", "فن وتصوير", listOf("art", "draw", "photo", "رسم", "تصوير", "فنون")),
        InterestTopic("fitness", "💪", "Health & Fitness", "صحة ولياقة", listOf("fitness", "health", "workout", "لياقة", "صحة", "تمرين"))
    )

    fun resolveLabel(rawId: String, isArabic: Boolean): String {
        val found = topics.firstOrNull { it.id.equals(rawId, ignoreCase = true) }
        return found?.let { "${it.emoji} ${it.localizedLabel(isArabic)}" } ?: rawId
    }

    fun inferCategory(caption: String, hashtags: List<String>): String {
        val normalizedCaption = caption.lowercase()
        val normalizedTags = hashtags.map { it.lowercase() }
        var bestId = "variety"
        var bestScore = 0
        for (topic in topics) {
            var score = 0
            val terms = topic.keywords + topic.id
            for (term in terms) {
                if (normalizedCaption.contains(term)) score += 1
                if (normalizedTags.any { tag -> tag == term || tag.contains(term) }) score += 2
            }
            if (score > bestScore) {
                bestScore = score
                bestId = topic.id
            }
        }
        return bestId
    }

    fun countInterestMatches(
        userInterests: List<String>,
        caption: String,
        hashtags: List<String>,
        category: String = ""
    ): Int {
        if (userInterests.isEmpty()) return 0
        val cleanCategory = category.trim().lowercase()
        val normalizedCaption = caption.lowercase()
        val normalizedTags = hashtags.map { it.lowercase() }
        var matches = 0
        for (raw in userInterests) {
            val cleanInterest = raw.trim().lowercase()
            if (cleanInterest.isEmpty()) continue
            if (cleanCategory.isNotEmpty() && cleanCategory == cleanInterest) {
                matches += 3
                continue
            }
            val topic = topics.firstOrNull { it.id.equals(cleanInterest, ignoreCase = true) }
            val terms = if (topic != null) topic.keywords + topic.id else listOf(cleanInterest)
            if (terms.any { term ->
                    normalizedCaption.contains(term) || normalizedTags.any { tag -> tag.contains(term) || term.contains(tag) }
                }
            ) {
                matches += 1
            }
        }
        return matches
    }

    fun matchesVideo(
        userInterests: List<String>,
        caption: String,
        hashtags: List<String>,
        category: String = ""
    ): Boolean {
        if (userInterests.isEmpty()) return true
        return countInterestMatches(userInterests, caption, hashtags, category) > 0
    }
}

@IgnoreExtraProperties
data class FollowEdge(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class FollowRequest(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val requesterUsername: String = "",
    val requesterAvatarUrl: String = "",
    val targetId: String = "",
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class FriendEdge(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val avatarUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val requesterUsername: String = "",
    val requesterDisplayName: String = "",
    val requesterAvatarUrl: String = "",
    val targetId: String = "",
    val targetUsername: String = "",
    val targetDisplayName: String = "",
    val targetAvatarUrl: String = "",
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class FriendshipStatus {
    NONE,
    OUTGOING_PENDING,
    INCOMING_PENDING,
    FRIENDS
}

fun resolveFriendshipStatus(
    targetUserId: String,
    currentUserId: String,
    friendIds: Set<String>,
    incomingRequests: List<FriendRequest>,
    outgoingRequests: List<FriendRequest>
): FriendshipStatus {
    val cleanTarget = targetUserId.trim()
    val cleanSelf = currentUserId.trim()
    if (cleanTarget.isEmpty() || cleanSelf.isEmpty() || cleanTarget == cleanSelf) {
        return FriendshipStatus.NONE
    }
    if (cleanTarget in friendIds) {
        return FriendshipStatus.FRIENDS
    }
    if (incomingRequests.any { it.requesterId == cleanTarget && it.status == "pending" }) {
        return FriendshipStatus.INCOMING_PENDING
    }
    if (outgoingRequests.any { it.targetId == cleanTarget && it.status == "pending" }) {
        return FriendshipStatus.OUTGOING_PENDING
    }
    return FriendshipStatus.NONE
}

@IgnoreExtraProperties
data class VideoPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val creatorUsername: String = "",
    val creatorAvatarUrl: String = "",
    val videoUrl: String = "",
    val thumbnailUrl: String = "",
    val caption: String = "",
    val hashtags: List<String> = emptyList(),
    val category: String = "",
    val soundId: String = "",
    val soundTitle: String = "",
    val durationSec: Long = 15L,
    val viewsCount: Long = 0L,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val sharesCount: Long = 0L,
    val bookmarksCount: Long = 0L,
    val repostsCount: Long = 0L,
    val duetSourceVideoId: String = "",
    val duetSourceUsername: String = "",
    val duetLayout: String = "",
    val status: String = "active",
    val contentHash: String = "",
    val fileSizeBytes: Long = 0L,
    @get:PropertyName("isLiveReplay") val isLiveReplay: Boolean = false,
    val replayExpiresAtMs: Long = 0L,
    val seedTag: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @Exclude
    fun isReplayExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        isLiveReplay && replayExpiresAtMs > 0L && nowMs >= replayExpiresAtMs

    @Exclude
    fun replayRemainingDaysCeil(nowMs: Long = System.currentTimeMillis()): Int {
        if (!isLiveReplay || replayExpiresAtMs <= nowMs) return 0
        val remainingMs = replayExpiresAtMs - nowMs
        return (((remainingMs + 86_399_999L) / 86_400_000L)).toInt().coerceIn(1, 7)
    }
}

enum class CommentReactionType(
    val key: String,
    val emoji: String,
    val labelAr: String,
    val labelEn: String
) {
    LIKE("like", "👍", "لايك", "Like"),
    HEART("heart", "❤️", "قلب", "Love"),
    ANGRY("angry", "😡", "أغضبني", "Angry"),
    SUPPORT("support", "🤗", "أدعمه", "Support");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(raw: String?): CommentReactionType? =
            entries.firstOrNull { it.key.equals(raw?.trim().orEmpty(), ignoreCase = true) }
    }
}

@IgnoreExtraProperties
data class VideoComment(
    @DocumentId val id: String = "",
    val videoId: String = "",
    val userId: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val text: String = "",
    val parentCommentId: String = "",
    val replyToUsername: String = "",
    val likeCount: Long = 0L,
    val heartCount: Long = 0L,
    val angryCount: Long = 0L,
    val supportCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun countFor(type: CommentReactionType): Long = when (type) {
        CommentReactionType.LIKE -> likeCount.coerceAtLeast(0L)
        CommentReactionType.HEART -> heartCount.coerceAtLeast(0L)
        CommentReactionType.ANGRY -> angryCount.coerceAtLeast(0L)
        CommentReactionType.SUPPORT -> supportCount.coerceAtLeast(0L)
    }

    fun totalReactionsCount(): Long =
        likeCount.coerceAtLeast(0L) +
            heartCount.coerceAtLeast(0L) +
            angryCount.coerceAtLeast(0L) +
            supportCount.coerceAtLeast(0L)
}

@IgnoreExtraProperties
data class HashtagItem(
    @DocumentId val id: String = "",
    val tag: String = "",
    val videosCount: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SoundTrack(
    @DocumentId val id: String = "",
    val title: String = "",
    val artist: String = "",
    val audioUrl: String = "",
    val coverUrl: String = "",
    val sourceVideoId: String = "",
    val sourceCreatorUsername: String = "",
    val durationSec: Long = 30L,
    @get:PropertyName("isLicensed") val isLicensed: Boolean = true,
    val creatorId: String = "",
    val usesCount: Long = 0L,
    @get:Exclude val category: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastMessageType: String = "text",
    val lastSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val participantIds: List<String> = emptyList(),
    val type: String = "text",
    val text: String = "",
    val mediaUrl: String = "",
    val audioDurationMs: Long = 0L,
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val actorUsername: String = "",
    val actorAvatarUrl: String = "",
    val type: String = "like",
    val targetId: String = "",
    val message: String = "",
    @get:PropertyName("isRead") val isRead: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class LiveStream(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val hostUsername: String = "",
    val hostAvatarUrl: String = "",
    val channelName: String = "",
    val channelId: String = "",
    @get:PropertyName("isChannelLive") val isChannelLive: Boolean = false,
    val title: String = "",
    @get:PropertyName("isActive") val isActive: Boolean = true,
    val viewerCount: Long = 1L,
    val likesCount: Long = 0L,
    val giftsCount: Long = 0L,
    val giftsPointsTotal: Long = 0L,
    val kickedUserIds: List<String> = emptyList(),
    val coHostIds: List<String> = emptyList(),
    val coHostNames: Map<String, String> = emptyMap(),
    val coHostAvatars: Map<String, String> = emptyMap(),
    val speakerRequestIds: List<String> = emptyList(),
    val speakerRequestNames: Map<String, String> = emptyMap(),
    val audioOnlySpeakerIds: List<String> = emptyList(),
    val audioRequestIds: List<String> = emptyList(),
    @get:PropertyName("allowAudioCallIns") val allowAudioCallIns: Boolean = true,
    @get:PropertyName("hostAskingAudioInput") val hostAskingAudioInput: Boolean = false,
    val activePkStreamId: String = "",
    @ServerTimestamp val startedAt: Timestamp? = null,
    val endedAt: Timestamp? = null
) {
    fun resolvedBattleStreamId(): String = activePkStreamId.ifBlank { id }
    fun isPublicPlatformLive(): Boolean = !isChannelLive && channelId.isBlank()
    fun activeSpeakerIds(maxSpeakers: Int = MAX_LIVE_SPEAKERS): List<String> {
        val result = ArrayList<String>(maxSpeakers)
        if (hostId.isNotBlank()) result.add(hostId)
        coHostIds.forEach { uid ->
            if (uid.isNotBlank() && uid !in result && result.size < maxSpeakers) {
                result.add(uid)
            }
        }
        return result
    }

    fun isSpeaker(uid: String): Boolean = uid.isNotBlank() && (uid == hostId || uid in coHostIds)

    fun isAudioOnlySpeaker(uid: String): Boolean =
        uid.isNotBlank() && uid in coHostIds && uid in audioOnlySpeakerIds

    fun isAudioRequest(uid: String): Boolean =
        uid.isNotBlank() && uid in audioRequestIds

    fun activeAudioCallInIds(): List<String> =
        audioOnlySpeakerIds.filter { it.isNotBlank() && it in coHostIds }.distinct()

    fun speakerUsername(uid: String): String = when {
        uid == hostId -> hostUsername.ifBlank { "Host" }
        else -> coHostNames[uid]?.takeIf { it.isNotBlank() } ?: "Guest"
    }

    fun speakerAvatar(uid: String): String = when {
        uid == hostId -> hostAvatarUrl
        else -> coHostAvatars[uid].orEmpty()
    }

    companion object {
        const val MAX_LIVE_SPEAKERS = 4
        const val MAX_CO_HOSTS = 3
    }
}

@IgnoreExtraProperties
data class LiveBattle(
    @DocumentId val id: String = "",
    val streamId: String = "",
    val host1Id: String = "",
    val host1Username: String = "",
    val host1AvatarUrl: String = "",
    val host2Id: String = "",
    val host2Username: String = "",
    val host2AvatarUrl: String = "",
    val host2StreamId: String = "",
    val score1: Long = 0L,
    val score2: Long = 0L,
    val taps1: Long = 0L,
    val taps2: Long = 0L,
    val giftsScore1: Long = 0L,
    val giftsScore2: Long = 0L,
    val durationSec: Long = 180L,
    val remainingSec: Long = 180L,
    val status: String = "active", // "active", "result", "ended"
    val winnerId: String = "",
    val lastGiftId: String = "",
    val startedAtMs: Long = 0L,
    val endedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    @Exclude
    fun effectiveRemainingSec(nowMs: Long = System.currentTimeMillis()): Long {
        if (status == "ended" || status == "result") return 0L
        if (startedAtMs > 0L && durationSec > 0L) {
            val elapsedSec = ((nowMs - startedAtMs).coerceAtLeast(0L)) / 1000L
            return (durationSec - elapsedSec).coerceAtLeast(0L)
        }
        return remainingSec.coerceAtLeast(0L)
    }

    @Exclude
    fun isTimeUp(nowMs: Long = System.currentTimeMillis()): Boolean =
        status == "active" && effectiveRemainingSec(nowMs) <= 0L

    @Exclude
    fun isEnded(nowMs: Long = System.currentTimeMillis()): Boolean =
        status == "ended" || status == "result" || effectiveRemainingSec(nowMs) <= 0L

    @Exclude
    fun resolvedWinnerId(): String = when {
        winnerId.isNotBlank() -> winnerId
        score1 > score2 -> host1Id
        score2 > score1 -> host2Id
        else -> DRAW_WINNER_ID
    }

    @Exclude
    fun isDraw(): Boolean = resolvedWinnerId() == DRAW_WINNER_ID || score1 == score2

    companion object {
        const val DRAW_WINNER_ID = "DRAW"
        const val DEFAULT_DURATION_SEC = 180L
        const val AUDIENCE_CHALLENGER_ID = "audience_challenger_team"
    }
}

@IgnoreExtraProperties
data class LiveBattleInvite(
    @DocumentId val id: String = "",
    val battleStreamId: String = "",
    val fromHostId: String = "",
    val fromHostUsername: String = "",
    val fromHostAvatarUrl: String = "",
    val toUserId: String = "",
    val toUsername: String = "",
    val toAvatarUrl: String = "",
    val toStreamId: String = "",
    val durationSec: Long = 180L,
    val status: String = "pending", // "pending", "accepted", "declined", "cancelled"
    val battleId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * Pure, thread-safe tap micro-batcher & duplicate/ghost-touch guard for high-concurrency PK battles.
 * Debounces rapid duplicate touch bounce (< [minTapGapMs]) and atomically drains queued taps once per
 * flush window so network retries or concurrent coroutines can never double-count taps.
 */
class BattleTapBatcher(
    private val minTapGapMs: Long = 35L,
    private val maxBatchSize: Int = 50
) {
    private val lock = Any()
    private var lastTapAtMs: Long = 0L
    private var pendingHost1: Long = 0L
    private var pendingHost2: Long = 0L

    fun recordTap(isHost1: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean {
        synchronized(lock) {
            if (nowMs - lastTapAtMs < minTapGapMs) return false
            lastTapAtMs = nowMs
            if (isHost1) pendingHost1 += 1L else pendingHost2 += 1L
            return true
        }
    }

    fun drainBatch(isHost1: Boolean): Long {
        synchronized(lock) {
            val available = if (isHost1) pendingHost1 else pendingHost2
            if (available <= 0L) return 0L
            val take = available.coerceAtMost(maxBatchSize.toLong())
            if (isHost1) pendingHost1 -= take else pendingHost2 -= take
            return take
        }
    }

    fun pendingTotal(isHost1: Boolean): Long = synchronized(lock) {
        if (isHost1) pendingHost1 else pendingHost2
    }

    fun reset() {
        synchronized(lock) {
            pendingHost1 = 0L
            pendingHost2 = 0L
            lastTapAtMs = 0L
        }
    }
}

/**
 * Pure, thread-safe tap micro-batcher for live stream tap-to-like ("التكبيس") across concurrent streams.
 * Debounces sub-[minTapGapMs] duplicate touch bounce and atomically drains bounded batches up to [maxBatchSize].
 */
class LiveLikeTapBatcher(
    private val minTapGapMs: Long = 35L,
    private val maxBatchSize: Int = 50
) {
    private val lock = Any()
    private val lastTapAtByStream = mutableMapOf<String, Long>()
    private val pendingByStream = mutableMapOf<String, Long>()

    fun recordTap(streamId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (streamId.isBlank()) return false
        synchronized(lock) {
            val prevAt = lastTapAtByStream[streamId] ?: 0L
            if (nowMs - prevAt < minTapGapMs) return false
            lastTapAtByStream[streamId] = nowMs
            pendingByStream[streamId] = (pendingByStream[streamId] ?: 0L) + 1L
            return true
        }
    }

    fun drainBatch(streamId: String): Long {
        if (streamId.isBlank()) return 0L
        synchronized(lock) {
            val available = pendingByStream[streamId] ?: 0L
            if (available <= 0L) return 0L
            val take = available.coerceAtMost(maxBatchSize.toLong())
            val remaining = available - take
            if (remaining <= 0L) {
                pendingByStream.remove(streamId)
            } else {
                pendingByStream[streamId] = remaining
            }
            return take
        }
    }

    fun pendingTotal(streamId: String): Long = synchronized(lock) {
        pendingByStream[streamId] ?: 0L
    }

    fun reset(streamId: String? = null) {
        synchronized(lock) {
            if (streamId == null) {
                pendingByStream.clear()
                lastTapAtByStream.clear()
            } else {
                pendingByStream.remove(streamId)
                lastTapAtByStream.remove(streamId)
            }
        }
    }
}

fun formatCompactLiveLikes(count: Long): String {
    val safe = count.coerceAtLeast(0L)
    return when {
        safe >= 1_000_000L -> {
            val whole = safe / 1_000_000L
            val tenth = (safe % 1_000_000L) / 100_000L
            if (tenth == 0L) "${whole}M" else "${whole}.${tenth}M"
        }
        safe >= 1_000L -> {
            val whole = safe / 1_000L
            val tenth = (safe % 1_000L) / 100L
            if (tenth == 0L) "${whole}K" else "${whole}.${tenth}K"
        }
        else -> safe.toString()
    }
}

fun formatVideoDurationMs(durationMs: Long): String {
    val totalSec = (durationMs.coerceAtLeast(0L)) / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
    }
}

@IgnoreExtraProperties
data class LiveComment(
    @DocumentId val id: String = "",
    val streamId: String = "",
    val userId: String = "",
    val username: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class LiveGift(
    @DocumentId val id: String = "",
    val streamId: String = "",
    val senderId: String = "",
    val senderUsername: String = "",
    val senderAvatarUrl: String = "",
    val hostId: String = "",
    val giftId: String = "",
    val giftName: String = "",
    val giftEmoji: String = "",
    val pointsCost: Long = 10L,
    val amountUsd: Double = 0.0,
    val grossAmountUsd: Double = 0.0,
    val hostSharePercent: Long = 75L,
    val hostPointsEarned: Long = 0L,
    val hostAmountUsd: Double = 0.0,
    val appSharePercent: Long = 25L,
    val appPointsEarned: Long = 0L,
    val appAmountUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class LiveGiftItem(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val emoji: String,
    val pointsCost: Long,
    val accentHex: Long,
    val sortOrder: Long = 0L
) {
    fun localizedName(isArabic: Boolean): String = if (isArabic) nameAr else nameEn
}

object LiveGiftCatalog {
    val items: List<LiveGiftItem> = listOf(
        LiveGiftItem("spark", "شرارة", "Spark", "✨", 5L, 0xFF38BDF8L, 1L),
        LiveGiftItem("rose", "وردة", "Rose", "🌹", 10L, 0xFFEC4899L, 2L),
        LiveGiftItem("coffee", "قهوة", "Coffee", "☕", 25L, 0xFFF59E0BL, 3L),
        LiveGiftItem("mic", "مايك ذهبي", "Golden Mic", "🎤", 50L, 0xFF22D3EEL, 4L),
        LiveGiftItem("firework", "ألعاب نارية", "Firework", "🎆", 100L, 0xFF8B5CF6L, 5L),
        LiveGiftItem("crown", "تاج ملكي", "Royal Crown", "👑", 250L, 0xFFFACC15L, 6L),
        LiveGiftItem("rocket", "صاروخ الماس", "Diamond Rocket", "🚀", 500L, 0xFF10B981L, 7L)
    )
}

@IgnoreExtraProperties
data class GiftCatalogEntry(
    @DocumentId val id: String = "",
    val nameAr: String = "",
    val nameEn: String = "",
    val emoji: String = "🎁",
    val pointsCost: Long = 10L,
    val accentHex: Long = 0xFFEC4899L,
    val sortOrder: Long = 0L,
    @get:PropertyName("isActive") val isActive: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toLiveGiftItem(): LiveGiftItem = LiveGiftItem(
        id = id.ifBlank { nameEn.lowercase().replace(" ", "_") },
        nameAr = nameAr.ifBlank { nameEn },
        nameEn = nameEn.ifBlank { nameAr },
        emoji = emoji.ifBlank { "🎁" },
        pointsCost = pointsCost.coerceAtLeast(1L),
        accentHex = if (accentHex != 0L) accentHex else 0xFFEC4899L,
        sortOrder = sortOrder
    )
}

data class GiftSplitBreakdown(
    val grossPoints: Long,
    val grossAmountUsd: Double,
    val hostSharePercent: Long,
    val hostPointsEarned: Long,
    val hostAmountUsd: Double,
    val appSharePercent: Long,
    val appPointsEarned: Long,
    val appAmountUsd: Double
)

object GiftSplitCalculator {
    private fun round4(value: Double): Double =
        Math.round(value * 10000.0) / 10000.0

    fun calculateSplit(
        pointsCost: Long,
        pointValueUsd: Double,
        hostSharePercent: Long = 75L
    ): GiftSplitBreakdown {
        val safeCost = pointsCost.coerceAtLeast(1L)
        val safePointUsd = pointValueUsd.coerceIn(0.0001, 1.0)
        val safeHostPct = hostSharePercent.coerceIn(0L, 100L)
        val safeAppPct = 100L - safeHostPct

        val grossUsd = round4(safeCost * safePointUsd)
        val hostPts = Math.round(safeCost * (safeHostPct / 100.0)).coerceIn(0L, safeCost)
        val appPts = safeCost - hostPts

        val hostUsd = round4(grossUsd * (safeHostPct / 100.0))
        val appUsd = round4((grossUsd - hostUsd).coerceAtLeast(0.0))

        return GiftSplitBreakdown(
            grossPoints = safeCost,
            grossAmountUsd = grossUsd,
            hostSharePercent = safeHostPct,
            hostPointsEarned = hostPts,
            hostAmountUsd = hostUsd,
            appSharePercent = safeAppPct,
            appPointsEarned = appPts,
            appAmountUsd = appUsd
        )
    }
}

@IgnoreExtraProperties
data class TrendingSong(
    @DocumentId val id: String = "",
    val title: String = "",
    val artist: String = "",
    val audioUrl: String = "",
    val coverUrl: String = "",
    val genre: String = "Trending",
    val durationSec: Long = 30L,
    val trendRank: Long = 1L,
    val usesCount: Long = 0L,
    @get:PropertyName("isActive") val isActive: Boolean = true,
    @get:PropertyName("isFeatured") val isFeatured: Boolean = true,
    val addedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toSoundTrack(): SoundTrack = SoundTrack(
        id = id,
        title = title,
        artist = artist,
        audioUrl = audioUrl,
        coverUrl = coverUrl,
        durationSec = durationSec.coerceIn(1L, 600L),
        isLicensed = true,
        creatorId = addedBy.ifBlank { "trending_cloud" },
        usesCount = usesCount,
        category = genre
    )
}

@IgnoreExtraProperties
data class TopUpRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val method: String = "vodafone_cash",
    val amountEgp: Double = 0.0,
    val amountUsd: Double = 0.0,
    val pointsRequested: Long = 0L,
    val senderReference: String = "",
    val gatewayProvider: String = "",
    val gatewayOrderId: String = "",
    val gatewayTransactionId: String = "",
    val checkoutUrl: String = "",
    @get:PropertyName("webhookVerified") val webhookVerified: Boolean = false,
    val status: String = "pending",
    val reviewedBy: String = "",
    val reviewNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class AppRevenueEntry(
    @DocumentId val id: String = "",
    val giftId: String = "",
    val streamId: String = "",
    val senderId: String = "",
    val hostId: String = "",
    val grossPoints: Long = 0L,
    val hostPoints: Long = 0L,
    val appPointsEarned: Long = 0L,
    val appSharePercent: Long = 25L,
    val amountUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ModerationReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = "video",
    val targetId: String = "",
    val reason: String = "",
    val details: String = "",
    val videoId: String = "",
    val targetUserId: String = "",
    val targetUsername: String = "",
    val commentText: String = "",
    val status: String = "pending",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Wallet(
    @DocumentId val id: String = "",
    val userId: String = "",
    val points: Long = 0L,
    val balanceUsd: Double = 0.0,
    val totalEarnedUsd: Double = 0.0,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class WalletTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "view_reward",
    val pointsDelta: Long = 0L,
    val amountDelta: Double = 0.0,
    val description: String = "",
    val status: String = "completed",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class WithdrawalRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val amountUsd: Double = 0.0,
    val pointsSpent: Long = 0L,
    val method: String = "",
    val accountDetails: String = "",
    val status: String = "pending",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object AppVersionComparator {
    fun normalize(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .trim()
    }

    fun isValidVersionFormat(raw: String): Boolean {
        val clean = normalize(raw)
        if (clean.isEmpty()) return false
        return clean.matches(Regex("^\\d+(\\.\\d+){0,3}$"))
    }

    fun parseSegments(raw: String): List<Int> {
        val clean = normalize(raw)
        if (clean.isEmpty()) return emptyList()
        return clean.split('.', '-', '_')
            .mapNotNull { seg ->
                val digits = seg.takeWhile { it.isDigit() }
                digits.toIntOrNull()
            }
    }

    /**
     * Returns negative if v1 < v2, zero if equal, positive if v1 > v2.
     */
    fun compareVersions(v1: String, v2: String): Int {
        val p1 = parseSegments(v1)
        val p2 = parseSegments(v2)
        val maxLen = maxOf(p1.size, p2.size)
        for (i in 0 until maxLen) {
            val a = p1.getOrElse(i) { 0 }
            val b = p2.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    fun isUpdateRequired(installedVersion: String, targetLatestVersion: String): Boolean {
        val targetParts = parseSegments(targetLatestVersion)
        if (targetParts.isEmpty() || targetParts.all { it == 0 }) return false
        val installedParts = parseSegments(installedVersion)
        if (installedParts.isEmpty()) return true
        return compareVersions(installedVersion, targetLatestVersion) < 0
    }
}

object AppUpdateUrlComparator {
    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withoutFragment = trimmed.substringBefore('#').trim()
        val withLowerScheme = when {
            withoutFragment.startsWith("https://", ignoreCase = true) ->
                "https://" + withoutFragment.substring(8)
            withoutFragment.startsWith("http://", ignoreCase = true) ->
                "http://" + withoutFragment.substring(7)
            else -> withoutFragment
        }
        val schemeLen = when {
            withLowerScheme.startsWith("https://") -> 8
            withLowerScheme.startsWith("http://") -> 7
            else -> 0
        }
        val slashIdx = if (schemeLen > 0) withLowerScheme.indexOf('/', startIndex = schemeLen) else -1
        val normalizedHost = if (slashIdx > 0) {
            withLowerScheme.substring(0, slashIdx).lowercase() + withLowerScheme.substring(slashIdx)
        } else if (schemeLen > 0) {
            withLowerScheme.lowercase()
        } else {
            withLowerScheme
        }
        return if (!normalizedHost.contains('?') && normalizedHost.endsWith('/')) {
            normalizedHost.dropLast(1)
        } else {
            normalizedHost
        }
    }

    fun isValidHttpsUrl(raw: String): Boolean {
        val norm = normalizeUrl(raw)
        if (!norm.startsWith("https://")) return false
        val afterScheme = norm.removePrefix("https://")
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore(':')
        return host.isNotBlank() && host.contains('.')
    }

    fun isDifferentDownloadUrl(currentDeviceUrl: String, targetDownloadUrl: String): Boolean {
        val target = normalizeUrl(targetDownloadUrl)
        if (!target.startsWith("https://")) return false
        val current = normalizeUrl(currentDeviceUrl).ifBlank {
            normalizeUrl(AdminSettings.DEFAULT_APK_DOWNLOAD_URL)
        }
        return current != target
    }
}

@IgnoreExtraProperties
data class AdminSettings(
    @DocumentId val id: String = "",
    val pointValueUsd: Double = 0.01,
    val usdToEgpRate: Double = 50.0,
    val minWithdrawalUsd: Double = 10.0,
    val hostGiftSharePercent: Long = 75L,
    val verificationFeePoints: Long = 500L,
    val rewardsEnabled: Boolean = true,
    val maxVideoDurationSec: Long = 180L,
    val watchWheelEnabled: Boolean = true,
    val watchWheelCycleSec: Long = 30L,
    val watchWheelPointsPerCycle: Long = 5L,
    val watchWheelDailyCapCycles: Long = 60L,
    val r2SignerBaseUrl: String = "",
    val storageBackend: String = "",
    val cloudinaryCloudName: String = "",
    val cloudinaryUploadPreset: String = "",
    val apkDownloadUrl: String = "",
    val vodafoneCashNumber: String = "",
    val instaPayHandle: String = "",
    val instaPayPaymentLink: String = "",
    val autoPaymentGatewayUrl: String = "",
    val paymentGatewayProvider: String = "paymob",
    @get:PropertyName("paymentGatewayEnabled") val paymentGatewayEnabled: Boolean = false,
    val paymentGatewayWorkerBaseUrl: String = "",
    val gatewayMerchantId: String = "",
    val gatewayPublicKey: String = "",
    val gatewayCardIntegrationId: String = "",
    val gatewayWalletIntegrationId: String = "",
    val gatewaySettlementAccount: String = "",
    val gatewaySettlementWallet: String = "",
    @get:PropertyName("gatewaySecretsConfigured") val gatewaySecretsConfigured: Boolean = false,
    @get:PropertyName("supportEnabled") val supportEnabled: Boolean = true,
    @get:PropertyName("supportAiAutoReplyEnabled") val supportAiAutoReplyEnabled: Boolean = true,
    val supportWelcomeMessage: String = "",
    @get:PropertyName("whatsappHandoffEnabled") val whatsappHandoffEnabled: Boolean = true,
    val whatsappMaskLabel: String = "",
    val whatsappProtectedRouteToken: String = "",
    @get:PropertyName("whatsappWorkerConfigured") val whatsappWorkerConfigured: Boolean = false,
    @get:PropertyName("adsEnabled") val adsEnabled: Boolean = true,
    val interstitialAdPricePoints: Long = 100L,
    val bannerAdPricePoints: Long = 50L,
    val bannerImpressionCostPoints: Long = 1L,
    val interstitialImpressionCostPoints: Long = 2L,
    val interstitialCooldownSec: Long = 25L,
    val interstitialMaxPerDayPerUser: Long = 5L,
    val interstitialMinVideosGap: Long = 3L,
    val interstitialMaxVideosGap: Long = 6L,
    @get:PropertyName("autoFailoverEnabled") val autoFailoverEnabled: Boolean = true,
    @get:PropertyName("agencyBonusEnabled") val agencyBonusEnabled: Boolean = true,
    val agencyMinMonthlyHours: Long = 20L,
    val agencyMinActiveHosts: Long = 2L,
    val agencyMinMonthlyGiftPoints: Long = 2000L,
    val agencyDefaultBonusPercent: Long = 5L,
    val agencyDefaultFlatBonusPoints: Long = 500L,
    val activeThemeId: String = DEFAULT_THEME_ID,
    @get:PropertyName("channelPurchaseEnabled") val channelPurchaseEnabled: Boolean = true,
    val defaultChannelPricePoints: Long = 1000L,
    val channelPrice6MonthsPoints: Long = 1000L,
    val channelPrice12MonthsPoints: Long = 1800L,
    val defaultChannelFeatures: List<String> = emptyList(),
    @get:PropertyName("appUpdatePromptEnabled") val appUpdatePromptEnabled: Boolean = true,
    @get:PropertyName("appUpdateForceMandatory") val appUpdateForceMandatory: Boolean = false,
    val appUpdateMessage: String = "",
    val appLatestVersion: String = "",
    val appMinSupportedVersion: String = "",
    val appUpdateUpdatedAtMs: Long = 0L,
    @get:PropertyName("quranRadioEnabled") val quranRadioEnabled: Boolean = true,
    val quranRadioTitle: String = QuranRadioDefaults.DEFAULT_TITLE_AR,
    val quranRadioStreamUrl: String = QuranRadioDefaults.DEFAULT_STREAM_URL,
    val channelPaymentNotes: String = "",
    val channelAdMinSharePercent: Long = 50L,
    val channelAdMaxSharePercent: Long = 85L,
    val channelAdDefaultSharePercent: Long = 70L,
    val channelAdImpressionRewardPoints: Long = 1L,
    val channelAdClickRewardPoints: Long = 3L,
    val channelSubMinPricePoints: Long = 50L,
    val channelSubMaxPricePoints: Long = 50_000L,
    val channelSubPlatformPercent: Long = 20L,
    @get:PropertyName("globalNewsTickerEnabled") val globalNewsTickerEnabled: Boolean = true,
    val globalNewsTickerSpeed: String = "medium",
    @get:PropertyName("contentSafetyFilterEnabled") val contentSafetyFilterEnabled: Boolean = false,
    @get:PropertyName("allowSwimwearMode") val allowSwimwearMode: Boolean = true,
    val chatMessageEditWindowMin: Long = 15L,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedApkDownloadUrl(): String {
        val trimmed = AppUpdateUrlComparator.normalizeUrl(apkDownloadUrl)
        return if (trimmed.startsWith("https://")) trimmed else AppUpdateUrlComparator.normalizeUrl(DEFAULT_APK_DOWNLOAD_URL)
    }

    fun resolvedLatestVersion(): String = AppVersionComparator.normalize(appLatestVersion)

    fun resolvedAppLatestVersion(): String = resolvedLatestVersion()

    fun resolvedMinSupportedVersion(): String = AppVersionComparator.normalize(appMinSupportedVersion)

    fun hasNewDownloadUrl(currentDeviceDownloadUrl: String = DEFAULT_APK_DOWNLOAD_URL): Boolean {
        val explicitTarget = AppUpdateUrlComparator.normalizeUrl(apkDownloadUrl)
        if (!explicitTarget.startsWith("https://")) return false
        return AppUpdateUrlComparator.isDifferentDownloadUrl(
            currentDeviceUrl = currentDeviceDownloadUrl,
            targetDownloadUrl = explicitTarget
        )
    }

    fun isMandatoryUpdate(currentVersion: String = ""): Boolean {
        val minSup = resolvedMinSupportedVersion()
        val cleanVer = AppVersionComparator.normalize(currentVersion)
        if (minSup.isNotBlank() && cleanVer.isNotBlank()) {
            return AppVersionComparator.compareVersions(cleanVer, minSup) < 0
        }
        if (minSup.isNotBlank() && cleanVer.isBlank()) {
            return true
        }
        return appUpdateForceMandatory
    }

    fun hasAvailableUpdate(
        currentDeviceDownloadUrl: String = DEFAULT_APK_DOWNLOAD_URL,
        currentVersion: String = ""
    ): Boolean {
        val latest = resolvedLatestVersion()
        val minSup = resolvedMinSupportedVersion()
        val cleanVer = AppVersionComparator.normalize(currentVersion)
        if (cleanVer.isNotBlank() && latest.isNotBlank()) {
            return AppVersionComparator.isUpdateRequired(cleanVer, latest) ||
                AppVersionComparator.isUpdateRequired(cleanVer, minSup)
        }
        if (cleanVer.isNotBlank() && minSup.isNotBlank() && AppVersionComparator.isUpdateRequired(cleanVer, minSup)) {
            return true
        }
        return hasNewDownloadUrl(currentDeviceDownloadUrl)
    }

    fun shouldPromptAppUpdate(
        dismissedThisLaunch: Boolean,
        currentDeviceDownloadUrl: String = DEFAULT_APK_DOWNLOAD_URL,
        currentVersion: String = ""
    ): Boolean {
        if (!appUpdatePromptEnabled) return false
        val mandatory = isMandatoryUpdate(currentVersion)
        if (dismissedThisLaunch && !mandatory) return false
        return hasAvailableUpdate(currentDeviceDownloadUrl, currentVersion)
    }

    fun resolveChannelPriceForDuration(months: Int, packageBasePrice: Long? = null): Long {
        val base6 = channelPrice6MonthsPoints.takeIf { it > 0L }
            ?: defaultChannelPricePoints.coerceAtLeast(1L)
        val base12 = channelPrice12MonthsPoints.takeIf { it > 0L }
            ?: (base6 * 18L / 10L).coerceAtLeast(base6)
        if (packageBasePrice != null && packageBasePrice > 0L) {
            return if (months <= 6) {
                packageBasePrice.coerceAtLeast(1L)
            } else {
                val ratio12 = base12.toDouble() / base6.coerceAtLeast(1L).toDouble()
                Math.round(packageBasePrice * ratio12.coerceIn(1.0, 3.0)).coerceAtLeast(packageBasePrice)
            }
        }
        return if (months <= 6) base6.coerceAtLeast(1L) else base12.coerceAtLeast(1L)
    }

    fun resolvedPaymentWorkerBaseUrl(): String {
        val dedicated = paymentGatewayWorkerBaseUrl.trim().trimEnd('/')
        if (dedicated.startsWith("https://")) return dedicated
        val shared = r2SignerBaseUrl.trim().trimEnd('/')
        return if (shared.startsWith("https://")) shared else ""
    }

    fun resolvedAppUpdateWorkerBaseUrl(): String {
        val shared = r2SignerBaseUrl.trim().trimEnd('/')
        if (shared.startsWith("https://")) return shared
        val dedicated = paymentGatewayWorkerBaseUrl.trim().trimEnd('/')
        return if (dedicated.startsWith("https://")) dedicated else ""
    }

    fun usdForEgp(egpAmount: Double): Double {
        val safeRate = usdToEgpRate.coerceIn(1.0, 5000.0)
        return Math.round((egpAmount.coerceAtLeast(0.0) / safeRate) * 100.0) / 100.0
    }

    fun pointsForEgp(egpAmount: Double): Long {
        val usd = usdForEgp(egpAmount)
        val safePointUsd = pointValueUsd.coerceIn(0.0001, 1.0)
        return Math.round(usd / safePointUsd).coerceAtLeast(0L)
    }

    fun egpForPoints(points: Long): Double {
        val safeRate = usdToEgpRate.coerceIn(1.0, 5000.0)
        val safePointUsd = pointValueUsd.coerceIn(0.0001, 1.0)
        return Math.round(points.coerceAtLeast(0L) * safePointUsd * safeRate * 100.0) / 100.0
    }

    companion object {
        const val DEFAULT_THEME_ID = "vyora_default"
        const val DEFAULT_APK_DOWNLOAD_URL =
            "https://github.com/albakal/Vyora-88/releases/download/Vyora_APK/VYORA.apk"
    }
}

@IgnoreExtraProperties
data class AppVersionCheckResponse(
    val ok: Boolean = true,
    val updateRequired: Boolean = false,
    val isMandatory: Boolean = false,
    val latestVersion: String = "",
    val minSupportedVersion: String = "",
    val currentVersion: String = "",
    val currentDownloadUrl: String = "",
    val downloadUrl: String = "",
    val message: String = "",
    val promptEnabled: Boolean = true,
    val policy: String = "up_to_date",
    val checkedViaApi: Boolean = true
) {
    fun resolvedDownloadUrl(): String {
        val trimmed = AppUpdateUrlComparator.normalizeUrl(downloadUrl)
        return if (trimmed.startsWith("https://")) trimmed else AdminSettings.DEFAULT_APK_DOWNLOAD_URL
    }

    fun isActuallyMandatory(fallbackInstalledVersion: String = ""): Boolean {
        if (!isMandatory) return false
        val minSup = AppVersionComparator.normalize(minSupportedVersion)
        if (minSup.isBlank()) return isMandatory
        val clientV = AppVersionComparator.normalize(currentVersion.ifBlank { fallbackInstalledVersion })
        if (clientV.isBlank()) return isMandatory
        return AppVersionComparator.compareVersions(clientV, minSup) < 0
    }

    fun shouldShowToUser(
        dismissedThisLaunch: Boolean,
        fallbackInstalledVersion: String = ""
    ): Boolean {
        if (!updateRequired || !promptEnabled) return false
        val clientV = AppVersionComparator.normalize(currentVersion.ifBlank { fallbackInstalledVersion })
        val latestV = AppVersionComparator.normalize(latestVersion)
        val minSupV = AppVersionComparator.normalize(minSupportedVersion)
        if (clientV.isNotBlank() && latestV.isNotBlank()) {
            val lowerThanTarget = AppVersionComparator.isUpdateRequired(clientV, latestV) ||
                AppVersionComparator.isUpdateRequired(clientV, minSupV)
            if (!lowerThanTarget) return false
        }
        val mandatory = isActuallyMandatory(fallbackInstalledVersion)
        return mandatory || !dismissedThisLaunch
    }
}

data class WatchWheelStatus(
    val enabled: Boolean = true,
    val cycleSec: Long = 30L,
    val pointsPerCycle: Long = 5L,
    val dailyCapCycles: Long = 60L,
    val todayCycles: Long = 0L
)

data class WatchWheelClaimResult(
    val awarded: Boolean = false,
    val reason: String = "",
    val pointsDelta: Long = 0L,
    val todayCycles: Long = 0L,
    val dailyCapCycles: Long = 60L,
    val walletPoints: Long = 0L
)

enum class ModeratorSpecialty(
    val key: String,
    val labelResId: Int
) {
    USERS("users", com.example.R.string.mod_spec_users),
    REPORTS("reports", com.example.R.string.mod_spec_reports),
    FINANCE("finance", com.example.R.string.mod_spec_finance),
    EARN("earn", com.example.R.string.mod_spec_earn),
    TRENDS_GIFTS("trends_gifts", com.example.R.string.mod_spec_trends_gifts),
    AGENCIES("agencies", com.example.R.string.mod_spec_agencies),
    SETTINGS("settings", com.example.R.string.mod_spec_settings);

    companion object {
        fun fromKey(raw: String): ModeratorSpecialty? =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) }

        fun fromKeys(keys: List<String>): Set<ModeratorSpecialty> =
            keys.mapNotNull { fromKey(it) }.toSet()
    }
}

data class AdminAccessState(
    val hasAccess: Boolean = false,
    val isSuperAdmin: Boolean = false,
    val role: String = "",
    val permissions: Set<ModeratorSpecialty> = emptySet()
) {
    fun canAccess(specialty: ModeratorSpecialty): Boolean =
        hasAccess && (isSuperAdmin || specialty in permissions)
}

@IgnoreExtraProperties
data class AdminRole(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val username: String = "",
    val displayName: String = "",
    val role: String = "moderator",
    val permissions: List<String> = emptyList(),
    val assignedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SupportFaqEntry(
    @DocumentId val id: String = "",
    val category: String = "general",
    val questionAr: String = "",
    val questionEn: String = "",
    val answerAr: String = "",
    val answerEn: String = "",
    val keywords: List<String> = emptyList(),
    @get:PropertyName("isActive") val isActive: Boolean = true,
    val sortOrder: Long = 0L,
    val hitCount: Long = 0L,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val subject: String = "",
    val status: String = "open", // "open", "library_replied", "whatsapp_handoff", "ai_replied", "human_active", "resolved"
    @get:PropertyName("handledByHuman") val handledByHuman: Boolean = false,
    @get:PropertyName("whatsappHandoffSuggested") val whatsappHandoffSuggested: Boolean = false,
    val matchedFaqId: String = "",
    val assignedModeratorId: String = "",
    val assignedModeratorName: String = "",
    val lastMessage: String = "",
    val lastSenderRole: String = "user", // "user", "library", "ai", "moderator"
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SupportMessage(
    @DocumentId val id: String = "",
    val ticketId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = "user", // "user", "library", "ai", "moderator"
    val text: String = "",
    val matchedFaqId: String = "",
    @get:PropertyName("whatsappHandoffSuggested") val whatsappHandoffSuggested: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class AdCampaign(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val title: String = "",
    val details: String = "",
    val mediaType: String = "template_image", // "video" | "image" | "template_image"
    val mediaUrl: String = "",
    val templateId: String = "",
    val adType: String = "banner", // "interstitial" | "banner"
    val ctaUrl: String = "",
    val budgetMode: String = "fixed_duration", // "fixed_duration" | "until_balance_depleted"
    val durationDays: Long = 1L,
    val expiresAtMs: Long = 0L,
    val pointsRemaining: Long = 0L,
    val pointsSpentTotal: Long = 0L,
    val costPerImpression: Long = 1L,
    val pointsCost: Long = 50L,
    val amountUsd: Double = 0.5,
    val status: String = "active", // "active" | "paused" | "depleted" | "rejected"
    val impressionsCount: Long = 0L,
    val clicksCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        budgetMode == "fixed_duration" && expiresAtMs > 0L && nowMs > expiresAtMs

    fun isBalanceDepleted(): Boolean =
        budgetMode == "until_balance_depleted" && pointsRemaining < costPerImpression.coerceAtLeast(1L)

    fun isEligibleToShow(nowMs: Long = System.currentTimeMillis()): Boolean =
        status == "active" && !isExpired(nowMs) && !isBalanceDepleted()

    fun resolvedTemplate(): AdTemplateItem? =
        AdTemplateCatalog.findById(templateId)
            ?: if (mediaUrl.startsWith("template://")) {
                AdTemplateCatalog.findById(mediaUrl.removePrefix("template://"))
            } else null

    fun resolvedCtaUrl(): String = normalizeCtaUrl(ctaUrl)

    companion object {
        fun normalizeCtaUrl(raw: String): String {
            val trimmed = raw.trim().take(500)
            if (trimmed.isEmpty()) return ""
            val lower = trimmed.lowercase()
            if (lower.startsWith("https://") || lower.startsWith("http://")) {
                return trimmed
            }
            if (trimmed.contains("://") ||
                lower.startsWith("javascript:") ||
                lower.startsWith("data:") ||
                lower.startsWith("file:") ||
                lower.startsWith("content:") ||
                lower.startsWith("intent:")
            ) {
                return ""
            }
            if (trimmed.contains('.') && !trimmed.any { it.isWhitespace() }) {
                return "https://$trimmed".take(500)
            }
            return ""
        }
    }
}

data class AdTemplateItem(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val drawableResId: Int,
    val accentHex: Long
) {
    fun localizedTitle(isArabic: Boolean): String = if (isArabic) titleAr else titleEn
}

object AdTemplateCatalog {
    val templates: List<AdTemplateItem> = listOf(
        AdTemplateItem(
            id = "neon_sale",
            titleEn = "Flash Offer • Neon",
            titleAr = "عرض سريع • نيون",
            drawableResId = com.example.R.drawable.img_ad_tpl_neon_sale_1795450053732,
            accentHex = 0xFF06B6D4L
        ),
        AdTemplateItem(
            id = "gold_luxury",
            titleEn = "VIP Gold • Luxury",
            titleAr = "بريميوم ذهبي • فاخر",
            drawableResId = com.example.R.drawable.img_ad_tpl_gold_luxury_1795450053718,
            accentHex = 0xFFF59E0BL
        ),
        AdTemplateItem(
            id = "magenta_live",
            titleEn = "Creator Spotlight",
            titleAr = "إبراز المبدع والمنتج",
            drawableResId = com.example.R.drawable.img_ad_tpl_magenta_live_1795450054074,
            accentHex = 0xFFEC4899L
        )
    )

    fun findById(id: String): AdTemplateItem? =
        templates.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
}

@IgnoreExtraProperties
data class CloudStoragePool(
    @DocumentId val id: String = "",
    val label: String = "",
    val provider: String = "cloudinary", // "cloudinary" | "supabase" | "worker_s3" | "vyora_backup"
    val cloudName: String = "",
    val uploadPreset: String = "",
    val endpointUrl: String = "",
    val anonKey: String = "",
    val bucketName: String = "vyora-media",
    val encryptedServiceUrl: String = "",
    val encryptedApiKey: String = "",
    val maskedServiceUrl: String = "",
    val maskedApiKey: String = "",
    @get:PropertyName("credentialsEncrypted") val credentialsEncrypted: Boolean = false,
    val credentialMode: String = "", // "" | "legacy_env" | "worker_proxy" | "direct_encrypted"
    val usedBytes: Long = 0L,
    val capacityBytes: Long = 25_000_000_000L,
    val filesCount: Long = 0L,
    val status: String = "active", // "active" | "full" | "disabled"
    val priority: Int = 1,
    val alertThresholdPercent: Int = 85,
    val lastHealthStatus: String = "", // "" | "healthy" | "threshold_warning" | "unreachable" | "error"
    val lastHealthError: String = "",
    val lastHealthCheckAtMs: Long = 0L,
    val remoteUsedBytes: Long = -1L,
    val remoteCapacityBytes: Long = -1L,
    val remoteFilesCount: Long = -1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasCustomEncryptedCredentials(): Boolean =
        encryptedServiceUrl.isNotBlank() && encryptedApiKey.isNotBlank()

    fun effectiveUsedBytes(): Long = if (remoteUsedBytes >= 0L) remoteUsedBytes else usedBytes.coerceAtLeast(0L)

    fun effectiveCapacityBytes(): Long =
        if (remoteCapacityBytes > 0L) remoteCapacityBytes else capacityBytes.coerceAtLeast(0L)

    fun effectiveFilesCount(): Long =
        if (remoteFilesCount >= 0L) remoteFilesCount else filesCount.coerceAtLeast(0L)

    fun remainingBytes(): Long {
        val cap = effectiveCapacityBytes()
        return if (cap <= 0L) 0L else (cap - effectiveUsedBytes()).coerceAtLeast(0L)
    }

    fun usageFraction(): Float {
        val cap = effectiveCapacityBytes()
        return if (cap <= 0L) 0f else (effectiveUsedBytes().toFloat() / cap.toFloat()).coerceIn(0f, 1f)
    }

    fun usagePercent(): Double {
        val cap = effectiveCapacityBytes()
        return if (cap <= 0L) 0.0 else ((effectiveUsedBytes().toDouble() / cap.toDouble()) * 100.0).coerceIn(0.0, 100.0)
    }

    fun normalizedAlertThresholdPercent(): Int = alertThresholdPercent.coerceIn(10, 100)

    fun isThresholdReached(incomingBytes: Long = 0L): Boolean {
        val cap = effectiveCapacityBytes()
        if (cap <= 0L) return false
        val thresholdBytes = (cap * normalizedAlertThresholdPercent().toLong()) / 100L
        return (effectiveUsedBytes() + incomingBytes.coerceAtLeast(0L)) >= thresholdBytes
    }

    fun isConfigured(): Boolean = when (provider) {
        "cloudinary" -> cloudName.isNotBlank() && uploadPreset.isNotBlank()
        "supabase" -> endpointUrl.startsWith("https://") && anonKey.isNotBlank() && bucketName.isNotBlank()
        "worker_s3" -> endpointUrl.startsWith("https://") || endpointUrl.startsWith("http://127.0.0.1") || endpointUrl.startsWith("http://localhost")
        "vyora_backup" -> endpointUrl.startsWith("https://") ||
            endpointUrl.startsWith("http://127.0.0.1") ||
            endpointUrl.startsWith("http://localhost") ||
            hasCustomEncryptedCredentials()
        else -> false
    }

    fun isAvailableForUpload(incomingBytes: Long = 0L): Boolean {
        if (status != "active" || !isConfigured()) return false
        val cap = effectiveCapacityBytes()
        if (cap <= 0L) return true
        return (effectiveUsedBytes() + incomingBytes.coerceAtLeast(0L)) <= cap
    }
}

object AdFrequencyScheduler {
    fun pickRandomGap(
        minGap: Long,
        maxGap: Long,
        random: kotlin.random.Random = kotlin.random.Random.Default
    ): Int {
        val safeMin = minGap.coerceIn(1L, 50L).toInt()
        val safeMax = maxGap.coerceIn(safeMin.toLong(), 100L).toInt()
        return if (safeMin == safeMax) safeMin else random.nextInt(safeMin, safeMax + 1)
    }

    fun shouldShowInterstitial(
        adsEnabled: Boolean,
        lastShownAtMs: Long,
        cooldownSec: Long,
        todayShownCount: Int,
        maxPerDayPerUser: Long,
        swipesSinceLastAd: Int,
        targetSwipeGap: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!adsEnabled) return false
        val safeMaxDaily = maxPerDayPerUser.coerceIn(1L, 50L).toInt()
        if (todayShownCount >= safeMaxDaily) return false
        val safeTargetGap = targetSwipeGap.coerceAtLeast(1)
        if (swipesSinceLastAd < safeTargetGap) return false
        val cooldownMs = cooldownSec.coerceIn(5L, 3600L) * 1000L
        if (lastShownAtMs > 0L && (nowMs - lastShownAtMs) < cooldownMs) return false
        return true
    }

    fun pickRandomInterstitialAd(
        ads: List<AdCampaign>,
        shownIdsInCycle: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
        random: kotlin.random.Random = kotlin.random.Random.Default
    ): Pair<AdCampaign, Set<String>>? {
        val eligible = ads.filter { it.adType == "interstitial" && it.isEligibleToShow(nowMs) }
        if (eligible.isEmpty()) return null
        val unseen = eligible.filter { it.id !in shownIdsInCycle }
        val picked = if (unseen.isNotEmpty()) {
            unseen[random.nextInt(unseen.size)]
        } else {
            eligible[random.nextInt(eligible.size)]
        }
        val nextShown = if (unseen.isNotEmpty()) {
            shownIdsInCycle + picked.id
        } else {
            setOf(picked.id)
        }
        return picked to nextShown
    }
}

@IgnoreExtraProperties
data class UserStory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val mediaUrl: String = "",
    val thumbnailUrl: String = "",
    val mediaType: String = "video",
    val caption: String = "",
    val sourceVideoId: String = "",
    val durationSec: Long = 15L,
    val expiresAtMs: Long = 0L,
    val viewerIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs > 0L && nowMs > expiresAtMs

    companion object {
        const val STORY_TTL_MS: Long = 24L * 60L * 60L * 1000L
    }
}

@IgnoreExtraProperties
data class VyoraPublicRoomMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatarUrl: String = "",
    val type: String = "text",
    val text: String = "",
    val replyToMessageId: String = "",
    val replyToSenderName: String = "",
    val replyToText: String = "",
    val replyToType: String = "text",
    val mentionedUserIds: List<String> = emptyList(),
    val mentionedNames: List<String> = emptyList(),
    val likedBy: List<String> = emptyList(),
    @get:PropertyName("isEdited") val isEdited: Boolean = false,
    val editedAtMs: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class VyoraChatPresence(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    @get:PropertyName("isVerified") val isVerified: Boolean = false,
    val inChat: Boolean = false,
    val currentRoomId: String = "",
    val lastActiveMs: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @Exclude
    fun resolvedUserId(): String = userId.ifBlank { id }.trim()

    @Exclude
    fun isCurrentlyOnline(nowMs: Long = System.currentTimeMillis()): Boolean =
        inChat && lastActiveMs > 0L && (nowMs - lastActiveMs) <= PRESENCE_TIMEOUT_MS

    companion object {
        const val PRESENCE_TIMEOUT_MS: Long = 90_000L
    }
}

@IgnoreExtraProperties
data class VyoraChatRoomDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val thumbnailUrl: String = "",
    val type: String = "public",
    val createdBy: String = "",
    val minRank: Int = 1,
    @get:PropertyName("isActive") val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class VyoraChatUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val pseudonym: String = "",
    val birthdate: String = "",
    val age: Int = 0,
    val country: String = "",
    val avatarUri: String = "",
    val selectedRoomId: String = "room_global",
    val rank: Int = 1,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @Exclude
    fun resolvedUserId(): String = userId.ifBlank { id }.trim()
}

@IgnoreExtraProperties
data class VyoraPrivateChat(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantAvatars: Map<String, String> = emptyMap(),
    val lastMessage: String = "",
    val lastMessageId: String = "",
    val lastMessageType: String = "text",
    val lastSenderId: String = "",
    val lastMessageAtMs: Long = 0L,
    val unreadCounts: Map<String, Long> = emptyMap(),
    val clearedAtMsBy: Map<String, Long> = emptyMap(),
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @Exclude
    fun peerIdFor(currentUid: String): String =
        participantIds.firstOrNull { it != currentUid }.orEmpty()

    @Exclude
    fun peerNameFor(currentUid: String): String =
        participantNames[peerIdFor(currentUid)].orEmpty()

    @Exclude
    fun peerAvatarFor(currentUid: String): String =
        participantAvatars[peerIdFor(currentUid)].orEmpty()

    @Exclude
    fun unreadCountFor(currentUid: String): Int =
        (unreadCounts[currentUid] ?: 0L).coerceAtLeast(0L).toInt()

    @Exclude
    fun clearedAtMsFor(currentUid: String): Long =
        (clearedAtMsBy[currentUid] ?: 0L).coerceAtLeast(0L)
}

@IgnoreExtraProperties
data class VyoraPrivateMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatarUrl: String = "",
    val participantIds: List<String> = emptyList(),
    val type: String = "text", // "text", "image", "video", "audio"
    val text: String = "",
    val mediaUrl: String = "",
    val audioDurationMs: Long = 0L,
    val replyToMessageId: String = "",
    val replyToSenderName: String = "",
    val replyToText: String = "",
    val replyToType: String = "text",
    val mentionedUserIds: List<String> = emptyList(),
    val mentionedNames: List<String> = emptyList(),
    val likedBy: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    val readBy: List<String> = emptyList(),
    @get:PropertyName("isEdited") val isEdited: Boolean = false,
    val editedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class VyoraChatReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val reporterUsername: String = "",
    val reportedUserId: String = "",
    val reportedUsername: String = "",
    val chatId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "pending", // "pending", "resolved", "dismissed"
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class VyoraRankConfig(
    val rank: Int = 1,
    val titleAr: String = "مبتدئ",
    val titleEn: String = "Member",
    val canChangePseudonym: Boolean = false,
    val canChangeAvatar: Boolean = false,
    val canSendPrivateChat: Boolean = true,
    val canEnterVipRooms: Boolean = false
) {
    val canChangeDisplayName: Boolean get() = canChangePseudonym
}

object VyoraRankDefaults {
    const val MIN_RANK = 1
    const val MAX_RANK = 20
    const val DEFAULT_PSEUDONYM_UNLOCK_RANK = 8
    const val DEFAULT_AVATAR_UNLOCK_RANK = 10

    private val rankTitlesAr = listOf(
        "زائر جديد", "عضو مبتدئ", "عضو نشيط", "متفاعل", "صديق الغرفة",
        "مشارك مميز", "ضيف شرف", "نجم صاعد", "صوت الغرفة", "نجم متألق",
        "سفير فيورا", "وصيف التاج", "نبيل الدردشة", "قائد الغرفة", "حارس الورد",
        "سلطان القلوب", "إمبراطور فيورا", "تاج الماس", "أسطورة ذهبية", "أسطورة فيورا العليا"
    )

    private val rankTitlesEn = listOf(
        "Newcomer", "Starter", "Active Member", "Engaged", "Room Friend",
        "Rising Star", "Honor Guest", "Bright Star", "Room Voice", "Radiant Star",
        "Ambassador", "Crown Prince", "Chat Noble", "Room Leader", "Rose Guardian",
        "Heart Sovereign", "Vyora Emperor", "Diamond Crown", "Golden Legend", "Supreme Legend"
    )

    fun defaultConfigs(): List<VyoraRankConfig> = (MIN_RANK..MAX_RANK).map { rank ->
        VyoraRankConfig(
            rank = rank,
            titleAr = rankTitlesAr[rank - 1],
            titleEn = rankTitlesEn[rank - 1],
            canChangePseudonym = rank >= DEFAULT_PSEUDONYM_UNLOCK_RANK,
            canChangeAvatar = rank >= DEFAULT_AVATAR_UNLOCK_RANK,
            canSendPrivateChat = true,
            canEnterVipRooms = rank >= 12
        )
    }

    fun normalizeRank(rank: Int): Int = rank.coerceIn(MIN_RANK, MAX_RANK)

    fun resolvePermissions(rank: Int, configs: List<VyoraRankConfig> = defaultConfigs()): VyoraRankConfig {
        val safeRank = normalizeRank(rank)
        return configs.firstOrNull { it.rank == safeRank }
            ?: defaultConfigs()[safeRank - 1]
    }

    fun parseFromFirestoreMap(rawMap: Map<*, *>?): List<VyoraRankConfig> {
        val base = defaultConfigs().associateBy { it.rank }.toMutableMap()
        val rawRanks = rawMap?.get("ranks") as? Map<*, *> ?: return defaultConfigs()
        for (entry in rawRanks.entries) {
            val rankNum = entry.key?.toString()?.toIntOrNull()?.coerceIn(MIN_RANK, MAX_RANK) ?: continue
            val m = entry.value as? Map<*, *> ?: continue
            val fallback = base[rankNum] ?: continue
            base[rankNum] = VyoraRankConfig(
                rank = rankNum,
                titleAr = (m["titleAr"] as? String)?.takeIf { it.isNotBlank() }?.take(40) ?: fallback.titleAr,
                titleEn = (m["titleEn"] as? String)?.takeIf { it.isNotBlank() }?.take(40) ?: fallback.titleEn,
                canChangePseudonym = (m["canChangePseudonym"] as? Boolean) ?: fallback.canChangePseudonym,
                canChangeAvatar = (m["canChangeAvatar"] as? Boolean) ?: fallback.canChangeAvatar,
                canSendPrivateChat = (m["canSendPrivateChat"] as? Boolean) ?: fallback.canSendPrivateChat,
                canEnterVipRooms = (m["canEnterVipRooms"] as? Boolean) ?: fallback.canEnterVipRooms
            )
        }
        return (MIN_RANK..MAX_RANK).mapNotNull { base[it] }
    }

    fun toFirestorePayload(configs: List<VyoraRankConfig>, updatedBy: String): Map<String, Any> {
        val ranksMap = (MIN_RANK..MAX_RANK).associate { rank ->
            val cfg = resolvePermissions(rank, configs)
            rank.toString() to mapOf(
                "rank" to cfg.rank,
                "titleAr" to cfg.titleAr.trim().take(40),
                "titleEn" to cfg.titleEn.trim().take(40),
                "canChangePseudonym" to cfg.canChangePseudonym,
                "canChangeAvatar" to cfg.canChangeAvatar,
                "canSendPrivateChat" to cfg.canSendPrivateChat,
                "canEnterVipRooms" to cfg.canEnterVipRooms
            )
        }
        return mapOf(
            "ranks" to ranksMap,
            "updatedBy" to updatedBy.take(128),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun firstUnlockRankForPseudonym(configs: List<VyoraRankConfig>): Int =
        configs.sortedBy { it.rank }.firstOrNull { it.canChangePseudonym }?.rank ?: DEFAULT_PSEUDONYM_UNLOCK_RANK

    fun firstUnlockRankForDisplayName(configs: List<VyoraRankConfig>): Int =
        firstUnlockRankForPseudonym(configs)

    fun firstUnlockRankForAvatar(configs: List<VyoraRankConfig>): Int =
        configs.sortedBy { it.rank }.firstOrNull { it.canChangeAvatar }?.rank ?: DEFAULT_AVATAR_UNLOCK_RANK

    fun computeVyoraPrivateUnreadCount(
        chats: List<VyoraPrivateChat>,
        currentUserId: String,
        blockedIds: Set<String>
    ): Int {
        if (currentUserId.isBlank()) return 0
        return chats
            .filter { chat ->
                val peer = chat.peerIdFor(currentUserId)
                peer.isNotBlank() && peer !in blockedIds
            }
            .sumOf { it.unreadCountFor(currentUserId) }
    }

    fun isMessageVisibleAfterClear(
        messageCreatedAtMs: Long,
        clearedAtMs: Long
    ): Boolean {
        if (clearedAtMs <= 0L) return true
        return messageCreatedAtMs > clearedAtMs
    }

    fun formatRankBadgeText(rank: Int, isArabic: Boolean, configs: List<VyoraRankConfig>): String {
        val cfg = resolvePermissions(rank, configs)
        val title = if (isArabic) cfg.titleAr else cfg.titleEn
        return if (isArabic) "الرتبة ${cfg.rank} • $title" else "Rank ${cfg.rank} • $title"
    }
}

