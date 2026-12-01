package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class ChannelCategory(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    PERSONAL("personal", "قناة شخصية", "Personal Channel"),
    BROADCASTER("broadcaster", "قناة مذيع", "Broadcaster Channel"),
    FOREIGN_MOVIES("foreign_movies", "أفلام أجنبي", "Foreign Movies"),
    SPORTS("sports", "قنوات رياضية", "Sports Channels"),
    ENTERTAINMENT("entertainment", "ترفيه ومنوعات", "Entertainment"),
    RELIGIOUS("religious", "دينية وثقافية", "Religious & Cultural"),
    NEWS_SPORT("news_sport", "أخبار ورياضة", "News & Sports"),
    QURAN_RADIO("quran_radio", "إذاعة القرآن الكريم", "Holy Quran Radio");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(raw: String): ChannelCategory =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: BROADCASTER

        fun selectableForCreators(): List<ChannelCategory> =
            entries.filterNot { it == QURAN_RADIO }
    }
}

enum class ExternalStreamContentType(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    NONE("none", "بث VYORA TV الداخلي فقط", "VYORA TV Live Only"),
    FOREIGN_MOVIES("foreign_movies", "بث مباشر أفلام أجنبي", "Foreign Movies Live"),
    SPORTS("sports", "بث مباشر قنوات رياضية", "Sports Live Channel"),
    LIVE_TV("live_tv", "بث تلفزيوني مباشر", "Live TV Broadcast"),
    AUDIO_RADIO("audio_radio", "بث إذاعي / صوتي مباشر", "Live Audio Stream");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(raw: String): ExternalStreamContentType =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: NONE

        fun selectableForLinking(): List<ExternalStreamContentType> =
            entries.filterNot { it == NONE }
    }
}

enum class ChannelLogoPosition(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    TOP_START("top_start", "أعلى اليمين / البداية", "Top Start"),
    TOP_END("top_end", "أعلى اليسار / النهاية", "Top End"),
    BOTTOM_START("bottom_start", "أسفل اليمين / البداية", "Bottom Start"),
    BOTTOM_END("bottom_end", "أسفل اليسار / النهاية", "Bottom End");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(raw: String): ChannelLogoPosition =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: TOP_END
    }
}

enum class ChannelLogoSize(
    val key: String,
    val labelAr: String,
    val labelEn: String,
    val dpSize: Int
) {
    SMALL("small", "صغير", "Small", 34),
    MEDIUM("medium", "متوسط", "Medium", 46),
    LARGE("large", "كبير", "Large", 60);

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(raw: String): ChannelLogoSize =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: MEDIUM
    }
}

enum class ChannelBroadcastMode(val key: String) {
    AUTO_CINEMA("auto_cinema"),
    LIVE_OVERRIDE("live_override"),
    EXTERNAL_STREAM("external_stream");

    companion object {
        fun fromKey(raw: String): ChannelBroadcastMode =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: AUTO_CINEMA
    }
}

enum class ChannelMovieSourceType(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    EXTERNAL_LICENSED("external_licensed", "مكتبة الأفلام والمسلسلات", "Free Library"),
    CLOUD_UPLOADED("cloud_uploaded", "فيلم مرفوع سحابياً", "Uploaded Movie"),
    SHORT_VIDEO("short_video", "فيديو قصير (حتى 20 دقيقة)", "Short Video (<= 20 min)"),
    LIVE_STREAM_LINK("live_stream_link", "رابط بث مباشر مجدول", "Scheduled Live Link"),
    PROGRAM("program", "برنامج تلفزيوني مجدول", "Scheduled TV Program"),
    LIVE_INAPP("live_inapp", "بث مباشر داخل التطبيق", "In-App Live Slot");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    fun requiresMediaUrl(): Boolean = when (this) {
        PROGRAM, LIVE_INAPP -> false
        else -> true
    }

    fun isCloudUploadType(): Boolean =
        this == CLOUD_UPLOADED || this == SHORT_VIDEO

    fun allowsExplicitEndTime(): Boolean =
        this == PROGRAM || this == LIVE_STREAM_LINK || this == LIVE_INAPP

    fun isSeekSyncedVod(): Boolean = when (this) {
        EXTERNAL_LICENSED, CLOUD_UPLOADED, SHORT_VIDEO -> true
        LIVE_STREAM_LINK, PROGRAM, LIVE_INAPP -> false
    }

    companion object {
        const val SHORT_VIDEO_MAX_DURATION_SEC = 20L * 60L // 1200 sec = 20 minutes
        const val FEATURE_MOVIE_MAX_DURATION_SEC = 24L * 3600L // up to 24h for programs/live links

        fun fromKey(raw: String): ChannelMovieSourceType =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: EXTERNAL_LICENSED
    }
}

enum class ChannelMovieStatus(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    SCHEDULED("scheduled", "مجدول للعرض", "Scheduled"),
    PLAYING("playing", "يُعرض الآن", "Playing Now"),
    STOPPED_FOR_LIVE("stopped_for_live", "متوقف للبث المباشر", "Stopped for Live"),
    COMPLETED("completed", "انتهى العرض", "Completed"),
    CANCELLED("cancelled", "ملغي", "Cancelled");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(raw: String): ChannelMovieStatus =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: SCHEDULED
    }
}

enum class ChannelAdPlacement(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    BANNER("banner", "إعلان ثابت أسفل/أعلى البث", "Fixed Banner Ad"),
    INTERSTITIAL("interstitial", "إعلان بيني (فاصل)", "Interstitial Ad");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(raw: String): ChannelAdPlacement =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: BANNER
    }
}

enum class ChannelAdMediaType(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    TEXT("text", "إعلان نصي", "Text Ad"),
    IMAGE("image", "صورة إعلانية", "Image Ad"),
    VIDEO("video", "فيديو إعلاني", "Video Ad");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(raw: String): ChannelAdMediaType =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: TEXT
    }
}

enum class NewsTickerSpeed(
    val key: String,
    val labelAr: String,
    val labelEn: String,
    val pixelsPerSecond: Float
) {
    SLOW("slow", "بطيئة", "Slow", 42f),
    MEDIUM("medium", "متوسطة", "Medium", 72f),
    FAST("fast", "سريعة", "Fast", 110f);

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromKey(raw: String): NewsTickerSpeed =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: MEDIUM
    }
}

@IgnoreExtraProperties
data class ChannelProgram(
    val id: String = "",
    val title: String = "",
    val scheduleDays: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val description: String = ""
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id.trim().take(64),
        "title" to title.trim().take(120),
        "scheduleDays" to scheduleDays.trim().take(80),
        "startTime" to startTime.trim().take(20),
        "endTime" to endTime.trim().take(20),
        "description" to description.trim().take(400)
    )

    fun formattedTimeRange(): String {
        val start = startTime.trim()
        val end = endTime.trim()
        return when {
            start.isNotBlank() && end.isNotBlank() -> "$start - $end"
            start.isNotBlank() -> start
            end.isNotBlank() -> end
            else -> ""
        }
    }
}

@IgnoreExtraProperties
data class VyoraChannel(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = ChannelCategory.BROADCASTER.key,
    val ownerUserId: String = "",
    val ownerUsername: String = "",
    val ownerDisplayName: String = "",
    val avatarUrl: String = "",
    val coverUrl: String = "",
    val logoUrl: String = "",
    val logoPosition: String = ChannelLogoPosition.TOP_END.key,
    val logoSize: String = ChannelLogoSize.MEDIUM.key,
    @get:PropertyName("isQuranRadio") val isQuranRadio: Boolean = false,
    @get:PropertyName("isFree") val isFree: Boolean = false,
    val streamUrl: String = "",
    @get:PropertyName("externalStreamEnabled") val externalStreamEnabled: Boolean = false,
    val externalStreamType: String = ExternalStreamContentType.NONE.key,
    val externalStreamLabel: String = "",
    val broadcastMode: String = ChannelBroadcastMode.AUTO_CINEMA.key,
    val currentMovieId: String = "",
    @get:PropertyName("isPlayingScheduledMovie") val isPlayingScheduledMovie: Boolean = false,
    @get:PropertyName("isLive") val isLive: Boolean = false,
    val activeLiveStreamId: String = "",
    val viewerCount: Long = 0L,
    val operatingHours: String = "",
    val upcomingBroadcastNote: String = "",
    val upcomingStartAtLabel: String = "",
    val programs: List<ChannelProgram> = emptyList(),
    @get:PropertyName("isActive") val isActive: Boolean = true,
    @get:PropertyName("isVisible") val isVisible: Boolean = true,
    @get:PropertyName("isEncrypted") val isEncrypted: Boolean = false,
    val subscriptionPricePoints: Long = 100L,
    val subscriptionDurationDays: Long = 30L,
    val totalSubscribersCount: Long = 0L,
    val totalSubscriptionRevenuePoints: Long = 0L,
    val adRevenueSharePercent: Long = 70L,
    val totalAdImpressions: Long = 0L,
    val totalAdClicks: Long = 0L,
    val totalAdRevenuePoints: Long = 0L,
    val availableEarningsPoints: Long = 0L,
    val withdrawnEarningsPoints: Long = 0L,
    @get:PropertyName("newsTickerEnabled") val newsTickerEnabled: Boolean = true,
    val newsTickerSpeed: String = NewsTickerSpeed.MEDIUM.key,
    @get:PropertyName("tickerBlockedByAdmin") val tickerBlockedByAdmin: Boolean = false,
    @get:PropertyName("canManageNewsTicker") val canManageNewsTicker: Boolean = true,
    @get:PropertyName("canUseEncryption") val canUseEncryption: Boolean = true,
    @get:PropertyName("canRunAds") val canRunAds: Boolean = true,
    @get:PropertyName("canUploadMovies") val canUploadMovies: Boolean = true,
    @get:PropertyName("isSuspendedByAdmin") val isSuspendedByAdmin: Boolean = false,
    val suspensionReason: String = "",
    val pinnedNotificationText: String = "",
    val pinnedNotificationAtMs: Long = 0L,
    val packageId: String = "",
    val pricePointsPaid: Long = 0L,
    val giftsCount: Long = 0L,
    val giftsPointsTotal: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun canBePurchased(): Boolean = !isQuranRadio && !isFree

    fun resolvedCategory(): ChannelCategory =
        if (isQuranRadio) ChannelCategory.QURAN_RADIO else ChannelCategory.fromKey(category)

    fun resolvedExternalStreamType(): ExternalStreamContentType =
        ExternalStreamContentType.fromKey(externalStreamType)

    fun resolvedLogoPosition(): ChannelLogoPosition =
        ChannelLogoPosition.fromKey(logoPosition)

    fun resolvedLogoSize(): ChannelLogoSize =
        ChannelLogoSize.fromKey(logoSize)

    fun resolvedBroadcastMode(): ChannelBroadcastMode =
        ChannelBroadcastMode.fromKey(broadcastMode)

    fun resolvedTickerSpeed(): NewsTickerSpeed =
        NewsTickerSpeed.fromKey(newsTickerSpeed)

    fun hasActiveExternalStream(): Boolean =
        !isQuranRadio && externalStreamEnabled && streamUrl.trim().startsWith("https://")

    fun isPlayableLive(): Boolean =
        isQuranRadio ||
            (isLive && activeLiveStreamId.isNotBlank()) ||
            hasActiveExternalStream() ||
            isPlayingScheduledMovie

    fun isMoviesChannel(): Boolean =
        category == ChannelCategory.FOREIGN_MOVIES.key ||
            (hasActiveExternalStream() && externalStreamType == ExternalStreamContentType.FOREIGN_MOVIES.key) ||
            isPlayingScheduledMovie

    fun isSportsChannel(): Boolean =
        category == ChannelCategory.SPORTS.key ||
            category == ChannelCategory.NEWS_SPORT.key ||
            (hasActiveExternalStream() && externalStreamType == ExternalStreamContentType.SPORTS.key)

    fun effectiveViewerCount(activeStreams: List<LiveStream> = emptyList()): Long {
        if (isQuranRadio) return viewerCount.coerceAtLeast(0L)
        if (!isLive || activeLiveStreamId.isBlank()) return viewerCount.coerceAtLeast(0L)
        val matched = activeStreams.firstOrNull { it.id == activeLiveStreamId && it.isActive }
        return maxOf(viewerCount.coerceAtLeast(0L), matched?.viewerCount?.coerceAtLeast(0L) ?: 0L)
    }
}

@IgnoreExtraProperties
data class ChannelProtectedStreamConfig(
    @DocumentId val id: String = "stream_config",
    val channelId: String = "",
    val streamUrl: String = "",
    val backupStreamUrl: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MoviePlaybackSync(
    val isActive: Boolean,
    val positionMs: Long,
    val remainingMs: Long,
    val hasEnded: Boolean
)

@IgnoreExtraProperties
data class ChannelMovie(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val ownerUserId: String = "",
    val title: String = "",
    val description: String = "",
    val posterUrl: String = "",
    val mediaUrl: String = "",
    val backupMediaUrl: String = "",
    val mediaKind: String = "movie", // movie, series, program, live
    val sourceType: String = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
    val licenseAttribution: String = "",
    val durationSec: Long = 0L,
    val scheduledStartAtMs: Long = 0L,
    val scheduledEndAtMs: Long = 0L,
    val status: String = ChannelMovieStatus.SCHEDULED.key,
    val adminConflictOverride: Boolean = false,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedSourceType(): ChannelMovieSourceType =
        ChannelMovieSourceType.fromKey(sourceType)

    fun resolvedStatus(): ChannelMovieStatus =
        ChannelMovieStatus.fromKey(status)

    fun effectiveEndAtMs(): Long {
        val durMs = durationSec.coerceAtLeast(1L) * 1000L
        return if (scheduledEndAtMs > scheduledStartAtMs) scheduledEndAtMs else scheduledStartAtMs + durMs
    }

    fun effectiveDurationSec(): Long {
        val endMs = effectiveEndAtMs()
        val spanSec = if (endMs > scheduledStartAtMs) (endMs - scheduledStartAtMs) / 1000L else durationSec
        return maxOf(durationSec, spanSec).coerceAtLeast(1L)
    }

    fun isSeekSyncedContent(): Boolean {
        val st = resolvedSourceType()
        return st.isSeekSyncedVod()
    }

    fun computeSyncPlaybackState(nowMs: Long): MoviePlaybackSync {
        val st = resolvedStatus()
        if (st == ChannelMovieStatus.CANCELLED || st == ChannelMovieStatus.STOPPED_FOR_LIVE) {
            return MoviePlaybackSync(isActive = false, positionMs = 0L, remainingMs = 0L, hasEnded = false)
        }
        val endMs = effectiveEndAtMs()
        if (scheduledStartAtMs <= 0L || endMs <= scheduledStartAtMs) {
            return MoviePlaybackSync(isActive = false, positionMs = 0L, remainingMs = 0L, hasEnded = false)
        }
        if (nowMs < scheduledStartAtMs) {
            return MoviePlaybackSync(isActive = false, positionMs = 0L, remainingMs = scheduledStartAtMs - nowMs, hasEnded = false)
        }
        if (nowMs >= endMs || st == ChannelMovieStatus.COMPLETED) {
            return MoviePlaybackSync(isActive = false, positionMs = effectiveDurationSec() * 1000L, remainingMs = 0L, hasEnded = true)
        }
        val elapsedMs = (nowMs - scheduledStartAtMs).coerceAtLeast(0L)
        val remainingMs = (endMs - nowMs).coerceAtLeast(0L)
        return MoviePlaybackSync(
            isActive = true,
            positionMs = if (isSeekSyncedContent()) elapsedMs else 0L,
            remainingMs = remainingMs,
            hasEnded = false
        )
    }
}

data class ScheduleConflict(
    val existingItem: ChannelMovie,
    val overlapStartMs: Long,
    val overlapEndMs: Long,
    val overlapMs: Long
) {
    val overlapMinutes: Long get() = ((overlapMs + 59_999L) / 60_000L).coerceAtLeast(1L)
}

@IgnoreExtraProperties
data class ChannelAd(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val ownerUserId: String = "",
    val title: String = "",
    val bodyText: String = "",
    val mediaType: String = ChannelAdMediaType.TEXT.key,
    val mediaUrl: String = "",
    val placement: String = ChannelAdPlacement.BANNER.key,
    val ctaUrl: String = "",
    val startAtMs: Long = 0L,
    val endAtMs: Long = 0L,
    val displayDurationSec: Long = 8L,
    val maxRepeats: Long = 3L,
    val repeatIntervalSec: Long = 180L,
    @get:PropertyName("isActive") val isActive: Boolean = true,
    val impressionsCount: Long = 0L,
    val clicksCount: Long = 0L,
    val earnedPoints: Long = 0L,
    val ownerSharePercent: Long = 70L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedPlacement(): ChannelAdPlacement = ChannelAdPlacement.fromKey(placement)
    fun resolvedMediaType(): ChannelAdMediaType = ChannelAdMediaType.fromKey(mediaType)

    fun isEligibleAt(nowMs: Long): Boolean {
        if (!isActive) return false
        if (startAtMs > 0L && nowMs + 60_000L < startAtMs) return false
        if (endAtMs > 0L && nowMs > endAtMs) return false
        return true
    }

    fun ctrPercent(): Double {
        if (impressionsCount <= 0L) return 0.0
        return Math.round((clicksCount.toDouble() / impressionsCount.toDouble()) * 10000.0) / 100.0
    }
}

@IgnoreExtraProperties
data class ChannelNewsItem(
    @DocumentId val id: String = "",
    val channelId: String = "global",
    val authorId: String = "",
    val text: String = "",
    val startAtMs: Long = 0L,
    val endAtMs: Long = 0L,
    @get:PropertyName("isActive") val isActive: Boolean = true,
    val priority: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isEligibleAt(nowMs: Long): Boolean {
        if (!isActive || text.isBlank()) return false
        if (startAtMs > 0L && nowMs < startAtMs) return false
        if (endAtMs > 0L && nowMs > endAtMs) return false
        return true
    }
}

@IgnoreExtraProperties
data class ChannelSubscription(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val userId: String = "",
    val username: String = "",
    val pricePointsPaid: Long = 0L,
    val ownerPointsEarned: Long = 0L,
    val appPointsEarned: Long = 0L,
    val startedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    @get:PropertyName("isActive") val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isCurrentlyActive(nowMs: Long): Boolean = isActive && expiresAtMs > nowMs
}

@IgnoreExtraProperties
data class ChannelLedgerEntry(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val ownerUserId: String = "",
    val type: String = "ad_revenue",
    val grossPoints: Long = 0L,
    val ownerSharePercent: Long = 70L,
    val ownerPoints: Long = 0L,
    val platformPoints: Long = 0L,
    val description: String = "",
    val referenceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ChannelPayoutRequest(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val ownerUserId: String = "",
    val pointsRequested: Long = 0L,
    val amountUsd: Double = 0.0,
    val method: String = "wallet_transfer",
    val accountDetails: String = "",
    val status: String = "pending",
    val reviewedBy: String = "",
    val reviewNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ChannelRevenueSplitResult(
    val grossPoints: Long,
    val ownerSharePercent: Long,
    val ownerPoints: Long,
    val platformPoints: Long
)

object ChannelRevenueCalculator {
    fun splitRevenue(
        grossPoints: Long,
        ownerSharePercent: Long,
        minSharePercent: Long = 0L,
        maxSharePercent: Long = 100L
    ): ChannelRevenueSplitResult {
        val safeGross = grossPoints.coerceAtLeast(0L)
        val lo = minSharePercent.coerceIn(0L, 100L)
        val hi = maxSharePercent.coerceIn(lo, 100L)
        val clampedShare = ownerSharePercent.coerceIn(lo, hi)
        val ownerPts = ((safeGross * clampedShare) / 100L).coerceIn(0L, safeGross)
        val platformPts = (safeGross - ownerPts).coerceAtLeast(0L)
        return ChannelRevenueSplitResult(
            grossPoints = safeGross,
            ownerSharePercent = clampedShare,
            ownerPoints = ownerPts,
            platformPoints = platformPts
        )
    }

    fun resolveActiveMovie(
        movies: List<ChannelMovie>,
        broadcastMode: String,
        nowMs: Long
    ): Pair<ChannelMovie?, MoviePlaybackSync?> {
        if (ChannelBroadcastMode.fromKey(broadcastMode) == ChannelBroadcastMode.LIVE_OVERRIDE) {
            return null to null
        }
        val active = movies
            .asSequence()
            .mapNotNull { movie ->
                val sync = movie.computeSyncPlaybackState(nowMs)
                if (sync.isActive) movie to sync else null
            }
            .sortedByDescending { it.first.scheduledStartAtMs }
            .firstOrNull()
        return active ?: (null to null)
    }

    fun resolveNextScheduledMovie(
        movies: List<ChannelMovie>,
        nowMs: Long
    ): ChannelMovie? = movies
        .asSequence()
        .filter { mov ->
            val st = mov.resolvedStatus()
            st != ChannelMovieStatus.CANCELLED &&
                st != ChannelMovieStatus.COMPLETED &&
                st != ChannelMovieStatus.STOPPED_FOR_LIVE &&
                mov.scheduledStartAtMs > nowMs
        }
        .sortedBy { it.scheduledStartAtMs }
        .firstOrNull()

    fun detectScheduleConflicts(
        candidateStartMs: Long,
        candidateEndMs: Long,
        excludeItemId: String? = null,
        existingItems: List<ChannelMovie>
    ): List<ScheduleConflict> {
        if (candidateStartMs <= 0L || candidateEndMs <= candidateStartMs) return emptyList()
        return existingItems.mapNotNull { item ->
            if (!excludeItemId.isNullOrBlank() && item.id == excludeItemId) return@mapNotNull null
            val st = item.resolvedStatus()
            if (st == ChannelMovieStatus.CANCELLED || st == ChannelMovieStatus.COMPLETED) return@mapNotNull null
            val itemStart = item.scheduledStartAtMs
            val itemEnd = item.effectiveEndAtMs()
            if (itemStart <= 0L || itemEnd <= itemStart) return@mapNotNull null
            val overlapStart = maxOf(candidateStartMs, itemStart)
            val overlapEnd = minOf(candidateEndMs, itemEnd)
            val overlapMs = overlapEnd - overlapStart
            if (overlapMs > 0L) {
                ScheduleConflict(
                    existingItem = item,
                    overlapStartMs = overlapStart,
                    overlapEndMs = overlapEnd,
                    overlapMs = overlapMs
                )
            } else {
                null
            }
        }.sortedBy { it.overlapStartMs }
    }

    fun findConflictingItemsMap(items: List<ChannelMovie>): Map<String, List<ScheduleConflict>> {
        val result = mutableMapOf<String, List<ScheduleConflict>>()
        for (item in items) {
            val st = item.resolvedStatus()
            if (st == ChannelMovieStatus.CANCELLED || st == ChannelMovieStatus.COMPLETED) continue
            val conflicts = detectScheduleConflicts(
                candidateStartMs = item.scheduledStartAtMs,
                candidateEndMs = item.effectiveEndAtMs(),
                excludeItemId = item.id,
                existingItems = items
            )
            if (conflicts.isNotEmpty() && item.id.isNotBlank()) {
                result[item.id] = conflicts
            }
        }
        return result
    }

    fun computeSubscriptionExpiry(
        existingExpiresAtMs: Long?,
        durationDays: Long,
        nowMs: Long
    ): Long {
        val safeDays = durationDays.coerceIn(1L, 3650L)
        val base = maxOf(nowMs, existingExpiresAtMs ?: 0L)
        return base + safeDays * 86_400_000L
    }

    fun isValidShortVideoDuration(sourceType: String, durationSec: Long): Boolean {
        val type = ChannelMovieSourceType.fromKey(sourceType)
        return if (type == ChannelMovieSourceType.SHORT_VIDEO) {
            durationSec in 1L..ChannelMovieSourceType.SHORT_VIDEO_MAX_DURATION_SEC
        } else {
            durationSec in 1L..ChannelMovieSourceType.FEATURE_MOVIE_MAX_DURATION_SEC
        }
    }
}

@IgnoreExtraProperties
data class ChannelPackage(
    @DocumentId val id: String = "",
    val nameAr: String = "",
    val nameEn: String = "",
    val descriptionAr: String = "",
    val descriptionEn: String = "",
    val pricePoints: Long = 1000L,
    val features: List<String> = emptyList(),
    val services: List<String> = emptyList(),
    val benefits: List<String> = emptyList(),
    @get:PropertyName("isActive") val isActive: Boolean = true,
    val sortOrder: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ChannelGift(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val senderId: String = "",
    val senderUsername: String = "",
    val senderAvatarUrl: String = "",
    val hostId: String = "",
    val giftId: String = "",
    val giftName: String = "",
    val giftEmoji: String = "",
    val pointsCost: Long = 0L,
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

data class PendingChannelPurchaseDraft(
    val channelName: String,
    val description: String,
    val category: String,
    val operatingHours: String,
    val packageId: String,
    val packageTitle: String,
    val pricePoints: Long
)

object QuranRadioDefaults {
    const val QURAN_RADIO_CHANNEL_ID = "quran_radio"
    const val DEFAULT_TITLE_AR = "إذاعة القرآن الكريم"
    const val DEFAULT_TITLE_EN = "Holy Quran Radio"
    const val DEFAULT_STREAM_URL = "https://n0a.radiojar.com/8s5u5tpdtwzuv"
    const val OPERATING_HOURS_24_7_AR = "بث متواصل على مدار 24 ساعة مجاناً للجميع"
    const val OPERATING_HOURS_24_7_EN = "Live 24/7 — Always Free for Everyone"

    fun buildChannel(settings: AdminSettings, remoteOverride: VyoraChannel? = null): VyoraChannel {
        val resolvedTitle = settings.quranRadioTitle.trim()
            .ifBlank { remoteOverride?.name?.trim().orEmpty() }
            .ifBlank { DEFAULT_TITLE_AR }
        val resolvedUrl = settings.quranRadioStreamUrl.trim()
            .takeIf { it.startsWith("https://") }
            ?: remoteOverride?.streamUrl?.trim()?.takeIf { it.startsWith("https://") }
            ?: DEFAULT_STREAM_URL
        return VyoraChannel(
            id = QURAN_RADIO_CHANNEL_ID,
            name = resolvedTitle,
            description = remoteOverride?.description?.ifBlank {
                "بث مباشر متواصل لتلاوات القرآن الكريم على مدار الساعة مجاناً بالكامل لجميع مستخدمي فيورا."
            } ?: "بث مباشر متواصل لتلاوات القرآن الكريم على مدار الساعة مجاناً بالكامل لجميع مستخدمي فيورا.",
            category = ChannelCategory.QURAN_RADIO.key,
            ownerUserId = "",
            ownerUsername = "VYORA",
            ownerDisplayName = resolvedTitle,
            avatarUrl = remoteOverride?.avatarUrl.orEmpty(),
            coverUrl = remoteOverride?.coverUrl.orEmpty(),
            isQuranRadio = true,
            isFree = true,
            isEncrypted = false,
            streamUrl = resolvedUrl,
            isLive = settings.quranRadioEnabled,
            activeLiveStreamId = "",
            viewerCount = (remoteOverride?.viewerCount ?: 0L).coerceAtLeast(0L),
            operatingHours = OPERATING_HOURS_24_7_AR,
            upcomingBroadcastNote = "",
            upcomingStartAtLabel = "",
            programs = emptyList(),
            isActive = settings.quranRadioEnabled,
            isVisible = settings.quranRadioEnabled,
            packageId = "",
            pricePointsPaid = 0L,
            giftsCount = 0L,
            giftsPointsTotal = 0L
        )
    }

    fun resolveEffectiveChannels(
        remoteChannels: List<VyoraChannel>,
        settings: AdminSettings,
        includeHiddenForAdmin: Boolean = false
    ): List<VyoraChannel> {
        val remoteQuran = remoteChannels.firstOrNull {
            it.id == QURAN_RADIO_CHANNEL_ID || it.isQuranRadio
        }
        val remoteVyoraNews = remoteChannels.firstOrNull {
            it.id == VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID
        }
        val creatorChannels = remoteChannels.filterNot {
            it.id == QURAN_RADIO_CHANNEL_ID ||
                it.isQuranRadio ||
                it.id == VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID
        }
        val effectiveQuran = buildChannel(settings, remoteQuran)
        val effectiveVyoraNews = VyoraNewsDefaults.buildChannel(remoteVyoraNews)
        val combined = buildList {
            if (includeHiddenForAdmin || (effectiveVyoraNews.isVisible && effectiveVyoraNews.isActive)) {
                add(effectiveVyoraNews)
            }
            if (includeHiddenForAdmin || (settings.quranRadioEnabled && effectiveQuran.isVisible)) {
                add(effectiveQuran)
            }
            addAll(creatorChannels)
        }
        return combined
    }

    fun defaultPackages(defaultPricePoints: Long = 1000L): List<ChannelPackage> = listOf(
        ChannelPackage(
            id = "standard_channel",
            nameAr = "باقة القناة القياسية",
            nameEn = "Standard Channel",
            descriptionAr = "أنشئ قناتك الخاصة باسمك، جدول برامجك، وتفاعل مباشر مع جمهورك في VYORA TV.",
            descriptionEn = "Launch your own named channel on VYORA TV with cinema scheduling, ads, and live streaming.",
            pricePoints = defaultPricePoints.coerceAtLeast(1L),
            features = listOf(
                "اسم قناة خاص بك وشعار مخصص داخل VYORA TV",
                "تشغيل أفلام مجدولة وفيديوهات قصيرة حتى 20 دقيقة",
                "نظام إعلانات مستقل وأرباح اشتراكات وهدايا مباشرة"
            ),
            services = listOf(
                "انتقال فوري من السينما إلى البث المباشر",
                "شريط أخبار سفلي وإشعارات لمتابعي القناة"
            ),
            benefits = listOf(
                "لوحة تحكم مستقلة بالكامل لصاحب القناة",
                "ملكية كاملة للقناة وتعديل البرامج في أي وقت"
            ),
            isActive = true,
            sortOrder = 1L
        )
    )
}

object VyoraNewsDefaults {
    const val VYORA_NEWS_CHANNEL_ID = "vyora_news"
    const val DEFAULT_TITLE = "VYORA NEWS"
    const val OPERATING_HOURS_24_7 = "بث متواصل • أفلام ومسلسلات مجانية وبرامج إخبارية 24/7"

    fun buildChannel(remoteOverride: VyoraChannel? = null): VyoraChannel {
        if (remoteOverride != null) {
            return remoteOverride.copy(
                id = VYORA_NEWS_CHANNEL_ID,
                isQuranRadio = false,
                isFree = true,
                newsTickerEnabled = remoteOverride.newsTickerEnabled
            )
        }
        return VyoraChannel(
            id = VYORA_NEWS_CHANNEL_ID,
            name = DEFAULT_TITLE,
            description = "القناة الرسمية لـ VYORA TV: مكتبة الأفلام والمسلسلات المجانية المرخصة، البرامج الإخبارية، والبث المباشر المجدول.",
            category = ChannelCategory.NEWS_SPORT.key,
            ownerUserId = "",
            ownerUsername = "VYORA",
            ownerDisplayName = DEFAULT_TITLE,
            isQuranRadio = false,
            isFree = true,
            isEncrypted = false,
            broadcastMode = ChannelBroadcastMode.AUTO_CINEMA.key,
            isLive = false,
            operatingHours = OPERATING_HOURS_24_7,
            isActive = true,
            isVisible = true,
            newsTickerEnabled = true,
            canManageNewsTicker = true,
            canUseEncryption = false,
            canRunAds = true,
            canUploadMovies = true,
            pinnedNotificationText = "مرحباً بكم في VYORA NEWS — أفلام ومسلسلات مجانية وبرامج على مدار الساعة"
        )
    }
}

sealed interface ResolvedBottomBannerAd {
    val stableKey: String
    val rotationDurationSec: Long

    data class ChannelBanner(val ad: ChannelAd) : ResolvedBottomBannerAd {
        override val stableKey: String get() = "ch_${ad.channelId}_${ad.id}"
        override val rotationDurationSec: Long get() = ad.displayDurationSec.coerceIn(3L, 60L)
    }

    data class PlatformBanner(val ad: AdCampaign) : ResolvedBottomBannerAd {
        override val stableKey: String get() = "app_${ad.id}"
        override val rotationDurationSec: Long get() = 10L
    }
}

object ChannelAdResolver {
    fun buildEligibleBottomBannerRotation(
        channelId: String,
        channelAds: List<ChannelAd>,
        platformAds: List<AdCampaign>,
        allowChannelAds: Boolean,
        allowPlatformAds: Boolean,
        nowMs: Long
    ): List<ResolvedBottomBannerAd> {
        val perChannel = if (allowChannelAds) {
            channelAds
                .filter {
                    (channelId.isBlank() || it.channelId == channelId) &&
                        it.resolvedPlacement() == ChannelAdPlacement.BANNER &&
                        it.isEligibleAt(nowMs)
                }
                .map { ResolvedBottomBannerAd.ChannelBanner(it) }
        } else {
            emptyList()
        }

        val globalPlatform = if (allowPlatformAds) {
            platformAds
                .filter { it.adType == "banner" && it.isEligibleToShow(nowMs) }
                .map { ResolvedBottomBannerAd.PlatformBanner(it) }
        } else {
            emptyList()
        }

        return perChannel + globalPlatform
    }
}

