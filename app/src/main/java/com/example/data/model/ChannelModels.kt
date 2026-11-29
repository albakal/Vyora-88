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
    NONE("none", "بث فيورا الداخلي فقط", "VYORA Live Only"),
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
    @get:PropertyName("isQuranRadio") val isQuranRadio: Boolean = false,
    @get:PropertyName("isFree") val isFree: Boolean = false,
    val streamUrl: String = "",
    @get:PropertyName("externalStreamEnabled") val externalStreamEnabled: Boolean = false,
    val externalStreamType: String = ExternalStreamContentType.NONE.key,
    val externalStreamLabel: String = "",
    @get:PropertyName("isLive") val isLive: Boolean = false,
    val activeLiveStreamId: String = "",
    val viewerCount: Long = 0L,
    val operatingHours: String = "",
    val upcomingBroadcastNote: String = "",
    val upcomingStartAtLabel: String = "",
    val programs: List<ChannelProgram> = emptyList(),
    @get:PropertyName("isActive") val isActive: Boolean = true,
    @get:PropertyName("isVisible") val isVisible: Boolean = true,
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

    fun hasActiveExternalStream(): Boolean =
        !isQuranRadio && externalStreamEnabled && streamUrl.trim().startsWith("https://")

    fun isPlayableLive(): Boolean =
        isQuranRadio || (isLive && activeLiveStreamId.isNotBlank()) || hasActiveExternalStream()

    fun isMoviesChannel(): Boolean =
        category == ChannelCategory.FOREIGN_MOVIES.key ||
            (hasActiveExternalStream() && externalStreamType == ExternalStreamContentType.FOREIGN_MOVIES.key)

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
        val creatorChannels = remoteChannels.filterNot {
            it.id == QURAN_RADIO_CHANNEL_ID || it.isQuranRadio
        }
        val effectiveQuran = buildChannel(settings, remoteQuran)
        val combined = buildList {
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
            descriptionAr = "أنشئ قناتك الخاصة باسمك، جدول برامجك، وتفاعل مباشر مع جمهورك.",
            descriptionEn = "Launch your own named channel with program schedules and live fan gifts.",
            pricePoints = defaultPricePoints.coerceAtLeast(1L),
            features = listOf(
                "اسم قناة خاص بك وهوية مميزة داخل قنوات فيورا",
                "إدارة جدول البرامج ومواعيد البث وساعات العمل بحرية",
                "استلام الهدايا من المشاهدين وإضافة الأرباح لمحفظتك"
            ),
            services = listOf(
                "ربط فوري بالبث المباشر داخل التطبيق",
                "عرض عدد المشاهدين المباشر للجميع"
            ),
            benefits = listOf(
                "انتشار أوسع داخل قسم البث المباشر",
                "ملكية كاملة للقناة وتعديل البرامج في أي وقت"
            ),
            isActive = true,
            sortOrder = 1L
        )
    )
}
