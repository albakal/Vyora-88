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
    val description: String = "",
    val posterUrl: String = "",
    val startAtMs: Long = 0L,
    val endAtMs: Long = 0L,
    val durationMinutes: Long = 60L,
    val recurringDays: List<String> = emptyList(),
    val sortOrder: Int = 0,
    @get:PropertyName("isAutoEnabled") val isAutoEnabled: Boolean = true
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id.trim().take(64),
        "title" to title.trim().take(120),
        "scheduleDays" to scheduleDays.trim().take(80),
        "startTime" to startTime.trim().take(20),
        "endTime" to endTime.trim().take(20),
        "description" to description.trim().take(400),
        "posterUrl" to posterUrl.trim().take(2000),
        "startAtMs" to startAtMs.coerceAtLeast(0L),
        "endAtMs" to endAtMs.coerceAtLeast(0L),
        "durationMinutes" to durationMinutes.coerceIn(1L, 1440L),
        "recurringDays" to recurringDays.map { it.trim().take(16) }.filter { it.isNotBlank() }.take(8),
        "sortOrder" to sortOrder.coerceIn(0, 10_000),
        "isAutoEnabled" to isAutoEnabled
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

    fun parseStartMinutesOfDay(): Int? = parseClockMinutesOfDay(startTime)

    fun parseEndMinutesOfDay(): Int? = parseClockMinutesOfDay(endTime)

    fun effectiveDurationMinutes(): Long {
        if (endAtMs > startAtMs && startAtMs > 0L) {
            return ((endAtMs - startAtMs) / 60_000L).coerceIn(1L, 1440L)
        }
        val sMin = parseStartMinutesOfDay()
        val eMin = parseEndMinutesOfDay()
        if (sMin != null && eMin != null) {
            val diff = if (eMin > sMin) eMin - sMin else (1440 - sMin + eMin)
            if (diff > 0) return diff.toLong().coerceIn(1L, 1440L)
        }
        return durationMinutes.coerceIn(1L, 1440L)
    }

    fun formattedBumperTimeLabel(isArabic: Boolean, fallbackNowMs: Long = 0L): String {
        val parsedMin = parseStartMinutesOfDay()
        if (parsedMin != null) {
            return formatMinutesAsBroadcastTime(parsedMin, isArabic)
        }
        if (startAtMs > 0L) {
            return formatTimestampAsBroadcastTime(startAtMs, isArabic)
        }
        if (startTime.isNotBlank()) {
            return if (isArabic) "الساعة ${startTime.trim()}" else startTime.trim()
        }
        if (fallbackNowMs > 0L) {
            return formatTimestampAsBroadcastTime(fallbackNowMs, isArabic)
        }
        return ""
    }

    fun appliesToCalendarDay(calendar: java.util.Calendar): Boolean {
        if (!isAutoEnabled) return false
        val dayKey = when (calendar.get(java.util.Calendar.DAY_OF_WEEK)) {
            java.util.Calendar.SATURDAY -> "sat"
            java.util.Calendar.SUNDAY -> "sun"
            java.util.Calendar.MONDAY -> "mon"
            java.util.Calendar.TUESDAY -> "tue"
            java.util.Calendar.WEDNESDAY -> "wed"
            java.util.Calendar.THURSDAY -> "thu"
            java.util.Calendar.FRIDAY -> "fri"
            else -> "daily"
        }
        if (recurringDays.isNotEmpty()) {
            val normalized = recurringDays.map { it.lowercase(java.util.Locale.US).trim() }
            if ("daily" in normalized || "all" in normalized) return true
            return dayKey in normalized
        }
        val text = scheduleDays.trim().lowercase(java.util.Locale.getDefault())
        if (text.isBlank() || text.contains("يوم") || text.contains("daily") || text.contains("all")) {
            return true
        }
        val arabicMatches = mapOf(
            "sat" to listOf("سبت", "sat"),
            "sun" to listOf("أحد", "احد", "sun"),
            "mon" to listOf("إثنين", "اثنين", "mon"),
            "tue" to listOf("ثلاثاء", "tue"),
            "wed" to listOf("أربعاء", "اربعاء", "wed"),
            "thu" to listOf("خميس", "thu"),
            "fri" to listOf("جمعة", "جمعه", "fri")
        )[dayKey].orEmpty()
        return arabicMatches.any { text.contains(it) }
    }

    companion object {
        val WEEK_DAYS_AR = listOf(
            "daily" to "يومياً",
            "sat" to "السبت",
            "sun" to "الأحد",
            "mon" to "الإثنين",
            "tue" to "الثلاثاء",
            "wed" to "الأربعاء",
            "thu" to "الخميس",
            "fri" to "الجمعة"
        )

        fun normalizeArabicDigits(raw: String): String {
            val sb = StringBuilder(raw.length)
            for (ch in raw) {
                sb.append(
                    when (ch) {
                        in '٠'..'٩' -> ('0' + (ch - '٠'))
                        in '۰'..'۹' -> ('0' + (ch - '۰'))
                        else -> ch
                    }
                )
            }
            return sb.toString()
        }

        fun parseClockMinutesOfDay(raw: String): Int? {
            val clean = normalizeArabicDigits(raw).trim().lowercase(java.util.Locale.US)
            if (clean.isBlank()) return null
            val isPm = clean.contains("pm") || clean.contains("مساء") || Regex("""\bم\b""").containsMatchIn(clean) || clean.endsWith("م")
            val isAm = clean.contains("am") || clean.contains("صباح") || Regex("""\bص\b""").containsMatchIn(clean) || clean.endsWith("ص")
            val match = Regex("""(\d{1,2})(?::(\d{1,2}))?""").find(clean) ?: return null
            var hour = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.toIntOrNull() ?: 0
            if (minute !in 0..59 || hour !in 0..23) return null
            if (isPm && hour in 1..11) hour += 12
            if (isAm && hour == 12) hour = 0
            return (hour * 60) + minute
        }

        fun formatMinutesAsBroadcastTime(totalMinutes: Int, isArabic: Boolean): String {
            val wrapped = ((totalMinutes % 1440) + 1440) % 1440
            val h24 = wrapped / 60
            val m = wrapped % 60
            val h12 = when {
                h24 == 0 -> 12
                h24 > 12 -> h24 - 12
                else -> h24
            }
            val mm = String.format(java.util.Locale.US, "%02d", m)
            return if (isArabic) {
                val period = if (h24 >= 12) "مساءً" else "صباحاً"
                "الساعة $h12:$mm $period"
            } else {
                val period = if (h24 >= 12) "PM" else "AM"
                "$h12:$mm $period"
            }
        }

        fun formatTimestampAsBroadcastTime(epochMs: Long, isArabic: Boolean): String {
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = epochMs }
            val mins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
            return formatMinutesAsBroadcastTime(mins, isArabic)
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
    val bumperDurationSec: Long = 10L,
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
    val producerUids: List<String> = emptyList(),
    val subscriptionMonths: Long = 12L,
    val channelExpiresAtMs: Long = 0L,
    val smartSlug: String = "",
    val smartLinkUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedSmartSlug(): String =
        com.example.util.ChannelShareLinkBuilder.sanitizeSlug(smartSlug, name, id)

    fun canBePurchased(): Boolean = !isQuranRadio && !isFree

    fun isActiveProducer(uid: String): Boolean = uid.isNotBlank() && uid in producerUids

    fun resolvedBumperDurationSec(): Long =
        if (bumperDurationSec <= 0L) 10L else bumperDurationSec.coerceIn(3L, 60L)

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
    val hasEnded: Boolean,
    val isContinuousRolling: Boolean = false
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
    val assetId: String = "",
    val retainUntilMs: Long = 0L,
    val playbackVerifiedSuccess: Boolean = false,
    val playbackCompletedAtMs: Long = 0L,
    val playbackRetryCount: Long = 0L,
    val lastPlaybackError: String = "",
    val sortOrder: Long = 0L,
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

enum class ChannelPurchaseDuration(
    val months: Int,
    val days: Long,
    val labelAr: String,
    val labelEn: String
) {
    SIX_MONTHS(6, 180L, "6 أشهر", "6 Months"),
    TWELVE_MONTHS(12, 365L, "سنة كاملة (12 شهر)", "1 Year (12 Months)");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromMonths(months: Int): ChannelPurchaseDuration =
            if (months <= 6) SIX_MONTHS else TWELVE_MONTHS
    }
}

@IgnoreExtraProperties
data class ChannelProducer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelId: String = "",
    val username: String = "",
    val displayName: String = "",
    val avatarUrl: String = "",
    val roleTitle: String = "",
    val specialty: String = "",
    @get:PropertyName("canAddPrograms") val canAddPrograms: Boolean = true,
    @get:PropertyName("canEditSchedule") val canEditSchedule: Boolean = false,
    @get:PropertyName("canStartLive") val canStartLive: Boolean = false,
    val addedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasAnyPermission(): Boolean = canAddPrograms || canEditSchedule || canStartLive

    fun canAccessContentStudio(): Boolean = canAddPrograms || canEditSchedule || canStartLive

    fun toFirestoreMap(actorUid: String): Map<String, Any> = mapOf(
        "userId" to userId.trim().take(128),
        "channelId" to channelId.trim().take(128),
        "username" to username.trim().take(80),
        "displayName" to displayName.trim().take(100),
        "avatarUrl" to avatarUrl.trim().take(2000),
        "roleTitle" to roleTitle.trim().take(80),
        "specialty" to specialty.trim().take(80),
        "canAddPrograms" to canAddPrograms,
        "canEditSchedule" to canEditSchedule,
        "canStartLive" to canStartLive,
        "addedByUid" to addedByUid.ifBlank { actorUid }.trim().take(128)
    )
}

@IgnoreExtraProperties
data class ChannelContentDraft(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val ownerUserId: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val title: String = "",
    val draftType: String = "video_montage", // video_montage, photo_slideshow, camera_capture
    val mediaUrl: String = "",
    val thumbnailUrl: String = "",
    val audioUrl: String = "",
    val audioTitle: String = "",
    val photoUrls: List<String> = emptyList(),
    val durationSec: Long = 30L,
    val retentionDays: Long = 7L,
    val expiresAtMs: Long = 0L,
    val assetId: String = "",
    val status: String = "saved", // saved, broadcast_queued
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long): Boolean = expiresAtMs > 0L && nowMs >= expiresAtMs

    fun remainingDays(nowMs: Long): Int {
        if (expiresAtMs <= nowMs) return 0
        val diff = expiresAtMs - nowMs
        return (((diff + 86_399_999L) / 86_400_000L).toInt()).coerceIn(0, 7)
    }

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "channelId" to channelId.trim().take(128),
        "ownerUserId" to ownerUserId.trim().take(128),
        "createdByUid" to createdByUid.trim().take(128),
        "createdByName" to createdByName.trim().take(100),
        "title" to title.trim().take(140),
        "draftType" to draftType.trim().take(40),
        "mediaUrl" to mediaUrl.trim().take(2000),
        "thumbnailUrl" to thumbnailUrl.trim().take(2000),
        "audioUrl" to audioUrl.trim().take(2000),
        "audioTitle" to audioTitle.trim().take(120),
        "photoUrls" to photoUrls.map { it.trim().take(2000) }.filter { it.startsWith("https://") }.take(20),
        "durationSec" to durationSec.coerceIn(3L, 7200L),
        "retentionDays" to retentionDays.coerceIn(1L, 7L),
        "expiresAtMs" to expiresAtMs.coerceAtLeast(0L),
        "assetId" to assetId.trim().take(128),
        "status" to status.trim().take(32)
    )
}

data class PendingChannelPurchaseDraft(
    val channelName: String,
    val description: String,
    val category: String,
    val operatingHours: String,
    val packageId: String,
    val packageTitle: String,
    val pricePoints: Long,
    val durationMonths: Int = 12,
    val durationDays: Long = 365L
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

data class UpcomingBumperProgram(
    val id: String,
    val title: String,
    val timeLabel: String,
    val posterUrl: String = "",
    val startAtMs: Long = 0L
)

enum class ChannelAirSlotKind {
    LIVE_TAKEOVER,
    BUMPER_INTERMISSION,
    SYNCED_MEDIA,
    SCHEDULED_PROGRAM,
    EXTERNAL_STREAM,
    STANDBY
}

data class ChannelTimelineResolution(
    val kind: ChannelAirSlotKind,
    val activeItem: ChannelMovie? = null,
    val activeSync: MoviePlaybackSync? = null,
    val upcomingForBumper: List<UpcomingBumperProgram> = emptyList(),
    val nextScheduledItem: ChannelMovie? = null,
    val bumperDurationSec: Long = 10L,
    val bumperRemainingSec: Long = 0L,
    val bumperProgress: Float = 0f
)

/**
 * Deterministic server-clock timeline engine for VYORA TV channels.
 * Guarantees synchronized program playback, automatic VYORA bumpers between programs,
 * live broadcaster takeover priority, and automatic return to schedule after live ends.
 */
object ChannelTimelineResolver {

    fun materializeProgramSlots(
        channel: VyoraChannel,
        nowMs: Long
    ): List<ChannelMovie> {
        if (channel.programs.isEmpty()) return emptyList()
        val result = mutableListOf<ChannelMovie>()
        val dayCal = java.util.Calendar.getInstance()
        val baseCal = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
        // Build slots for yesterday (in case a late-night show crosses midnight), today, and tomorrow
        for (dayOffset in listOf(-1, 0, 1)) {
            dayCal.timeInMillis = baseCal.timeInMillis
            dayCal.add(java.util.Calendar.DAY_OF_YEAR, dayOffset)
            dayCal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            dayCal.set(java.util.Calendar.MINUTE, 0)
            dayCal.set(java.util.Calendar.SECOND, 0)
            dayCal.set(java.util.Calendar.MILLISECOND, 0)

            val dayStartMs = dayCal.timeInMillis
            val dayKey = "${dayCal.get(java.util.Calendar.YEAR)}_${dayCal.get(java.util.Calendar.DAY_OF_YEAR)}"

            channel.programs.forEachIndexed { idx, prog ->
                if (!prog.isAutoEnabled || prog.title.isBlank()) return@forEachIndexed
                if (prog.startAtMs > 0L && prog.recurringDays.isEmpty() && prog.scheduleDays.isBlank()) {
                    if (dayOffset == 0) {
                        val endMs = if (prog.endAtMs > prog.startAtMs) {
                            prog.endAtMs
                        } else {
                            prog.startAtMs + prog.effectiveDurationMinutes() * 60_000L
                        }
                        result += ChannelMovie(
                            id = "prog_${prog.id.ifBlank { idx.toString() }}_exact",
                            channelId = channel.id,
                            ownerUserId = channel.ownerUserId,
                            title = prog.title.trim(),
                            description = prog.description.trim(),
                            posterUrl = prog.posterUrl.trim(),
                            mediaUrl = "",
                            mediaKind = "program",
                            sourceType = ChannelMovieSourceType.PROGRAM.key,
                            durationSec = ((endMs - prog.startAtMs) / 1000L).coerceAtLeast(60L),
                            scheduledStartAtMs = prog.startAtMs,
                            scheduledEndAtMs = endMs,
                            status = ChannelMovieStatus.SCHEDULED.key
                        )
                    }
                    return@forEachIndexed
                }

                if (!prog.appliesToCalendarDay(dayCal)) return@forEachIndexed
                val startMin = prog.parseStartMinutesOfDay() ?: return@forEachIndexed
                val durMin = prog.effectiveDurationMinutes()
                val slotStartMs = dayStartMs + startMin * 60_000L
                val slotEndMs = slotStartMs + durMin * 60_000L
                result += ChannelMovie(
                    id = "prog_${prog.id.ifBlank { idx.toString() }}_$dayKey",
                    channelId = channel.id,
                    ownerUserId = channel.ownerUserId,
                    title = prog.title.trim(),
                    description = prog.description.trim(),
                    posterUrl = prog.posterUrl.trim(),
                    mediaUrl = "",
                    mediaKind = "program",
                    sourceType = ChannelMovieSourceType.PROGRAM.key,
                    durationSec = (durMin * 60L).coerceAtLeast(60L),
                    scheduledStartAtMs = slotStartMs,
                    scheduledEndAtMs = slotEndMs,
                    status = ChannelMovieStatus.SCHEDULED.key
                )
            }
        }
        return result.sortedBy { it.scheduledStartAtMs }
    }

    fun buildUpcomingProgramsForBumper(
        channel: VyoraChannel,
        movies: List<ChannelMovie>,
        nowMs: Long,
        isArabic: Boolean,
        excludeActiveItemId: String? = null,
        maxItems: Int = 8
    ): List<UpcomingBumperProgram> {
        val scheduledMoviesUpcoming = movies
            .asSequence()
            .filter { mov ->
                val st = mov.resolvedStatus()
                st != ChannelMovieStatus.CANCELLED &&
                    st != ChannelMovieStatus.COMPLETED &&
                    st != ChannelMovieStatus.STOPPED_FOR_LIVE &&
                    mov.id != excludeActiveItemId &&
                    mov.scheduledStartAtMs > (nowMs - 60_000L) &&
                    mov.effectiveEndAtMs() > nowMs
            }
            .map { mov ->
                UpcomingBumperProgram(
                    id = "mov_${mov.id}",
                    title = mov.title.trim(),
                    timeLabel = ChannelProgram.formatTimestampAsBroadcastTime(mov.scheduledStartAtMs, isArabic),
                    posterUrl = mov.posterUrl.trim(),
                    startAtMs = mov.scheduledStartAtMs
                )
            }

        val materializedPrograms = materializeProgramSlots(channel, nowMs)
            .asSequence()
            .filter { slot ->
                slot.id != excludeActiveItemId &&
                    slot.scheduledStartAtMs > (nowMs - 60_000L) &&
                    slot.effectiveEndAtMs() > nowMs
            }
            .map { slot ->
                UpcomingBumperProgram(
                    id = slot.id,
                    title = slot.title,
                    timeLabel = ChannelProgram.formatTimestampAsBroadcastTime(slot.scheduledStartAtMs, isArabic),
                    posterUrl = slot.posterUrl,
                    startAtMs = slot.scheduledStartAtMs
                )
            }

        val combined = (scheduledMoviesUpcoming + materializedPrograms)
            .sortedBy { it.startAtMs }
            .distinctBy { "${it.title.lowercase(java.util.Locale.getDefault())}_${it.startAtMs / 60_000L}" }
            .take(maxItems)
            .toList()

        if (combined.isNotEmpty()) return combined

        // Fallback: if owner added programs without strict parseable clock strings yet, list them cleanly
        return channel.programs
            .filter { it.isAutoEnabled && it.title.isNotBlank() }
            .sortedBy { it.sortOrder }
            .take(maxItems)
            .mapIndexed { idx, prog ->
                UpcomingBumperProgram(
                    id = "raw_${prog.id.ifBlank { idx.toString() }}",
                    title = prog.title.trim(),
                    timeLabel = prog.formattedBumperTimeLabel(isArabic, nowMs),
                    posterUrl = prog.posterUrl.trim(),
                    startAtMs = prog.startAtMs
                )
            }
    }

    fun resolveChannelAirState(
        channel: VyoraChannel,
        movies: List<ChannelMovie>,
        nowMs: Long,
        isArabic: Boolean,
        ignoreOverrideForPreview: Boolean = false
    ): ChannelTimelineResolution {
        val bumperSec = channel.resolvedBumperDurationSec()
        val bumperMs = bumperSec * 1000L

        val hasInAppLive = !ignoreOverrideForPreview &&
            !channel.isQuranRadio &&
            channel.isLive &&
            channel.activeLiveStreamId.isNotBlank()
        if (hasInAppLive) {
            return ChannelTimelineResolution(
                kind = ChannelAirSlotKind.LIVE_TAKEOVER,
                upcomingForBumper = buildUpcomingProgramsForBumper(channel, movies, nowMs, isArabic),
                bumperDurationSec = bumperSec
            )
        }

        val isOverrideOnly = !ignoreOverrideForPreview &&
            channel.resolvedBroadcastMode() == ChannelBroadcastMode.LIVE_OVERRIDE
        if (isOverrideOnly) {
            return ChannelTimelineResolution(
                kind = ChannelAirSlotKind.LIVE_TAKEOVER,
                upcomingForBumper = buildUpcomingProgramsForBumper(channel, movies, nowMs, isArabic),
                bumperDurationSec = bumperSec
            )
        }

        val validMovies = movies.filter { mov ->
            val st = mov.resolvedStatus()
            st != ChannelMovieStatus.CANCELLED && st != ChannelMovieStatus.STOPPED_FOR_LIVE
        }
        val programSlots = materializeProgramSlots(channel, nowMs).filter { pSlot ->
            // Do not double-schedule a synthetic program card if a real media slot already occupies that exact moment
            validMovies.none { m ->
                pSlot.scheduledStartAtMs < m.effectiveEndAtMs() &&
                    pSlot.effectiveEndAtMs() > m.scheduledStartAtMs
            }
        }
        val timeline = (validMovies + programSlots).sortedBy { it.scheduledStartAtMs }

        val activePair = timeline
            .asSequence()
            .mapNotNull { item ->
                val sync = item.computeSyncPlaybackState(nowMs)
                if (sync.isActive) item to sync else null
            }
            .sortedByDescending { it.first.scheduledStartAtMs }
            .firstOrNull()

        val activeItem = activePair?.first
        val activeSync = activePair?.second
        val nextItem = timeline.firstOrNull { it.scheduledStartAtMs > nowMs && it.id != activeItem?.id }

        // Check if an item just ended and we are inside the inter-program VYORA TV bumper window
        val justEnded = timeline
            .filter { item ->
                val endMs = item.effectiveEndAtMs()
                endMs in (nowMs - bumperMs + 1L)..nowMs
            }
            .maxByOrNull { it.effectiveEndAtMs() }

        val inPostProgramBumperWindow = justEnded != null && (
            activeItem == null ||
                (
                    kotlin.math.abs(activeItem.scheduledStartAtMs - justEnded.effectiveEndAtMs()) <= 5_000L &&
                        (activeItem.effectiveEndAtMs() - activeItem.scheduledStartAtMs) > (bumperMs * 2L)
                    )
            )

        if (inPostProgramBumperWindow && justEnded != null) {
            val elapsed = (nowMs - justEnded.effectiveEndAtMs()).coerceIn(0L, bumperMs)
            val remainingSec = (((bumperMs - elapsed) + 999L) / 1000L).coerceIn(1L, bumperSec)
            val upcoming = buildUpcomingProgramsForBumper(
                channel = channel,
                movies = movies,
                nowMs = nowMs - 5_000L,
                isArabic = isArabic,
                excludeActiveItemId = justEnded.id
            )
            return ChannelTimelineResolution(
                kind = ChannelAirSlotKind.BUMPER_INTERMISSION,
                upcomingForBumper = upcoming,
                nextScheduledItem = activeItem ?: nextItem,
                bumperDurationSec = bumperSec,
                bumperRemainingSec = remainingSec,
                bumperProgress = (elapsed.toFloat() / bumperMs.toFloat()).coerceIn(0f, 1f)
            )
        }

        if (activeItem != null && activeSync != null) {
            val isMediaPlayable = activeItem.mediaUrl.startsWith("https://")
            val upcoming = buildUpcomingProgramsForBumper(
                channel = channel,
                movies = movies,
                nowMs = nowMs,
                isArabic = isArabic,
                excludeActiveItemId = activeItem.id
            )
            return ChannelTimelineResolution(
                kind = if (isMediaPlayable) ChannelAirSlotKind.SYNCED_MEDIA else ChannelAirSlotKind.SCHEDULED_PROGRAM,
                activeItem = activeItem,
                activeSync = activeSync,
                upcomingForBumper = upcoming,
                nextScheduledItem = nextItem,
                bumperDurationSec = bumperSec
            )
        }

        // Fallback 1: check eligible rolling schedule queue when channel operates in continuous 24/7 loop
        val rollingCandidates = timeline.filter { mov ->
            val st = mov.resolvedStatus()
            val isCompletedCloudTemp = mov.resolvedSourceType().isCloudUploadType() &&
                st == ChannelMovieStatus.COMPLETED
            !isCompletedCloudTemp &&
                st != ChannelMovieStatus.CANCELLED &&
                st != ChannelMovieStatus.STOPPED_FOR_LIVE &&
                (mov.mediaUrl.startsWith("https://") || mov.resolvedSourceType() == ChannelMovieSourceType.PROGRAM) &&
                mov.effectiveDurationSec() > 0L
        }.sortedWith(
            compareBy<ChannelMovie> { if (it.sortOrder > 0L) it.sortOrder else Long.MAX_VALUE }
                .thenBy { it.scheduledStartAtMs }
                .thenBy { it.id }
        )

        if (rollingCandidates.isNotEmpty() && !channel.hasActiveExternalStream()) {
            val anchorMs = rollingCandidates
                .mapNotNull { it.scheduledStartAtMs.takeIf { s -> s > 0L } }
                .minOrNull() ?: 0L
            if (anchorMs > 0L && nowMs >= anchorMs) {
                val slotSpansMs = rollingCandidates.map { mov ->
                    val durMs = (mov.effectiveDurationSec().coerceAtLeast(30L)) * 1000L
                    durMs to (durMs + bumperMs)
                }
                val totalCycleMs = slotSpansMs.sumOf { it.second }.coerceAtLeast(1000L)
                var offset = (nowMs - anchorMs) % totalCycleMs
                var chosenIndex = 0
                for (i in rollingCandidates.indices) {
                    val (_, fullSpan) = slotSpansMs[i]
                    if (offset < fullSpan) {
                        chosenIndex = i
                        break
                    }
                    offset -= fullSpan
                }
                val chosenItem = rollingCandidates[chosenIndex]
                val chosenDurMs = slotSpansMs[chosenIndex].first
                val nextRollingItem = rollingCandidates[(chosenIndex + 1) % rollingCandidates.size]
                val rollingUpcoming = buildList {
                    var cursor = nowMs + (chosenDurMs - offset).coerceAtLeast(0L) + bumperMs
                    for (step in 1..minOf(rollingCandidates.size, 8)) {
                        val cand = rollingCandidates[(chosenIndex + step) % rollingCandidates.size]
                        if (cand.id == chosenItem.id && rollingCandidates.size > 1) continue
                        add(
                            UpcomingBumperProgram(
                                id = "roll_${cand.id}_$step",
                                title = cand.title.trim(),
                                timeLabel = ChannelProgram.formatTimestampAsBroadcastTime(cursor, isArabic),
                                posterUrl = cand.posterUrl.trim(),
                                startAtMs = cursor
                            )
                        )
                        cursor += (cand.effectiveDurationSec().coerceAtLeast(30L) * 1000L) + bumperMs
                    }
                }
                if (offset < chosenDurMs) {
                    val isPlayable = chosenItem.mediaUrl.startsWith("https://")
                    return ChannelTimelineResolution(
                        kind = if (isPlayable) ChannelAirSlotKind.SYNCED_MEDIA else ChannelAirSlotKind.SCHEDULED_PROGRAM,
                        activeItem = chosenItem,
                        activeSync = MoviePlaybackSync(
                            isActive = true,
                            positionMs = if (chosenItem.isSeekSyncedContent()) offset else 0L,
                            remainingMs = (chosenDurMs - offset).coerceAtLeast(0L),
                            hasEnded = false,
                            isContinuousRolling = true
                        ),
                        upcomingForBumper = rollingUpcoming,
                        nextScheduledItem = nextRollingItem,
                        bumperDurationSec = bumperSec
                    )
                } else {
                    val bumperElapsed = (offset - chosenDurMs).coerceIn(0L, bumperMs)
                    val remainingSec = (((bumperMs - bumperElapsed) + 999L) / 1000L).coerceIn(1L, bumperSec)
                    return ChannelTimelineResolution(
                        kind = ChannelAirSlotKind.BUMPER_INTERMISSION,
                        upcomingForBumper = rollingUpcoming,
                        nextScheduledItem = nextRollingItem,
                        bumperDurationSec = bumperSec,
                        bumperRemainingSec = remainingSec,
                        bumperProgress = (bumperElapsed.toFloat() / bumperMs.toFloat()).coerceIn(0f, 1f)
                    )
                }
            }
        }

        if (channel.hasActiveExternalStream()) {
            return ChannelTimelineResolution(
                kind = ChannelAirSlotKind.EXTERNAL_STREAM,
                upcomingForBumper = buildUpcomingProgramsForBumper(channel, movies, nowMs, isArabic),
                nextScheduledItem = nextItem,
                bumperDurationSec = bumperSec
            )
        }

        // Between programs or idle standby: render the animated VYORA TV upcoming-programs bumper
        val upcoming = buildUpcomingProgramsForBumper(channel, movies, nowMs, isArabic)
        val preShowRemainingSec = if (nextItem != null && nextItem.scheduledStartAtMs > nowMs) {
            ((nextItem.scheduledStartAtMs - nowMs) / 1000L).coerceAtLeast(1L)
        } else {
            bumperSec
        }
        val preShowProgress = if (nextItem != null && (nextItem.scheduledStartAtMs - nowMs) in 1L..bumperMs) {
            val elapsed = bumperMs - (nextItem.scheduledStartAtMs - nowMs)
            (elapsed.toFloat() / bumperMs.toFloat()).coerceIn(0f, 1f)
        } else {
            ((nowMs % bumperMs).toFloat() / bumperMs.toFloat()).coerceIn(0f, 1f)
        }
        return ChannelTimelineResolution(
            kind = if (upcoming.isNotEmpty() || channel.programs.isNotEmpty()) {
                ChannelAirSlotKind.BUMPER_INTERMISSION
            } else {
                ChannelAirSlotKind.STANDBY
            },
            upcomingForBumper = upcoming,
            nextScheduledItem = nextItem,
            bumperDurationSec = bumperSec,
            bumperRemainingSec = minOf(preShowRemainingSec, bumperSec),
            bumperProgress = preShowProgress
        )
    }
}


