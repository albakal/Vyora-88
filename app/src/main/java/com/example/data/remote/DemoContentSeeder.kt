package com.example.data.remote

import com.example.data.model.UserProfile
import com.example.earn.EarnLogic
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

enum class DemoCategoryOption(
    val id: String,
    val emoji: String,
    val labelAr: String,
    val labelEn: String
) {
    NEWS("news", "📰", "أخبار", "News"),
    MUSIC("music", "🎵", "أغاني", "Songs & Music"),
    DANCE("dance", "💃", "رقص", "Dance"),
    SPORTS("sports", "⚽", "رياضة", "Sports"),
    FASHION("fashion", "👗", "ستايل", "Style & Fashion"),
    GAMING("gaming", "🎮", "ألعاب", "Gaming"),
    TECH("tech", "📱", "تكنولوجيا", "Technology"),
    RELIGION("religion", "🕌", "ابتهالات قرآنية", "Quranic Supplications"),
    VARIETY("variety", "🌟", "أقسام أخرى ومنوعات", "Variety & Other");

    fun label(isArabic: Boolean): String = if (isArabic) "$emoji $labelAr" else "$emoji $labelEn"
}

data class DemoSeedReport(
    val usersWritten: Int = 0,
    val videosWritten: Int = 0,
    val categoriesSeeded: List<String> = emptyList()
)

data class DemoClearReport(
    val usersDeleted: Int = 0,
    val videosDeleted: Int = 0
)

internal data class DemoUserTemplate(
    val uid: String,
    val username: String,
    val displayName: String,
    val bio: String,
    val avatarUrl: String,
    val isVerified: Boolean,
    val followersCount: Long,
    val followingCount: Long,
    val likesCount: Long,
    val interests: List<String>
)

internal data class DemoVideoTemplate(
    val idSuffix: String,
    val categoryId: String,
    val creatorUid: String,
    val caption: String,
    val hashtags: List<String>,
    val soundTitle: String,
    val videoUrl: String,
    val thumbnailUrl: String,
    val durationSec: Long,
    val viewsCount: Long,
    val likesCount: Long,
    val commentsCount: Long,
    val sharesCount: Long,
    val bookmarksCount: Long
)

object DemoContentCatalog {
    const val SEED_TAG = "vyora_demo_seed"
    const val SEED_USER_PREFIX = "seed_user_"
    const val SEED_VIDEO_PREFIX = "seed_video_"

    internal val demoUsers: List<DemoUserTemplate> = listOf(
        DemoUserTemplate(
            uid = "seed_user_news_pulse",
            username = "karim_mansour",
            displayName = "كريم منصور",
            bio = "مراسل ومقدم أخبار يومية وتغطيات عاجلة من حول العالم",
            avatarUrl = "https://randomuser.me/api/portraits/men/32.jpg",
            isVerified = true,
            followersCount = 14800L,
            followingCount = 42L,
            likesCount = 62400L,
            interests = listOf("news", "tech", "education")
        ),
        DemoUserTemplate(
            uid = "seed_user_music_vibes",
            username = "youssef_nagham",
            displayName = "يوسف نغم",
            bio = "موزع موسيقي وعازف ألحان عصرية وريمكسات شرقية",
            avatarUrl = "https://randomuser.me/api/portraits/men/11.jpg",
            isVerified = true,
            followersCount = 29400L,
            followingCount = 115L,
            likesCount = 184000L,
            interests = listOf("music", "dance", "variety")
        ),
        DemoUserTemplate(
            uid = "seed_user_dance_studio",
            username = "laila_sharqi",
            displayName = "ليلى الشامي",
            bio = "فنانة ومصممة استعراضات للرقص الشرقي والإيقاع العربي الأصيل",
            avatarUrl = "https://randomuser.me/api/portraits/women/68.jpg",
            isVerified = true,
            followersCount = 24900L,
            followingCount = 88L,
            likesCount = 138500L,
            interests = listOf("dance", "music", "fitness")
        ),
        DemoUserTemplate(
            uid = "seed_user_sports_arena",
            username = "tarek_elbadry",
            displayName = "طارق البدري",
            bio = "مدرب لياقة بدنية ومحلل لأهم لقطات كرة القدم والرياضات القتالية",
            avatarUrl = "https://randomuser.me/api/portraits/men/75.jpg",
            isVerified = true,
            followersCount = 41500L,
            followingCount = 63L,
            likesCount = 265000L,
            interests = listOf("sports", "fitness", "news")
        ),
        DemoUserTemplate(
            uid = "seed_user_style_look",
            username = "salma_elmasry",
            displayName = "سلمى المصري",
            bio = "منسقة أزياء وموضة عصرية ولمسات أناقة يومية",
            avatarUrl = "https://randomuser.me/api/portraits/women/44.jpg",
            isVerified = true,
            followersCount = 22100L,
            followingCount = 140L,
            likesCount = 112000L,
            interests = listOf("fashion", "art", "variety")
        ),
        DemoUserTemplate(
            uid = "seed_user_gaming_pro",
            username = "omar_shahin",
            displayName = "عمر شاهين",
            bio = "صانع محتوى ألعاب وتحديات جيمينج ولقطات احترافية",
            avatarUrl = "https://randomuser.me/api/portraits/men/52.jpg",
            isVerified = true,
            followersCount = 35900L,
            followingCount = 95L,
            likesCount = 218000L,
            interests = listOf("gaming", "tech", "comedy")
        ),
        DemoUserTemplate(
            uid = "seed_user_tech_lab",
            username = "ziad_elfeki",
            displayName = "زياد الفقي",
            bio = "مطور برمجيات ومهتم بالذكاء الاصطناعي وأحدث الابتكارات التقنية",
            avatarUrl = "https://randomuser.me/api/portraits/men/86.jpg",
            isVerified = true,
            followersCount = 27800L,
            followingCount = 54L,
            likesCount = 149000L,
            interests = listOf("tech", "education", "news")
        ),
        DemoUserTemplate(
            uid = "seed_user_quran_light",
            username = "sheikh_mahmoud_noor",
            displayName = "الشيخ محمود نور",
            bio = "تلاوات قرآنية مباركة وابتهالات دينية تبعث الطمأنينة والسكينة",
            avatarUrl = "https://randomuser.me/api/portraits/men/22.jpg",
            isVerified = true,
            followersCount = 58400L,
            followingCount = 18L,
            likesCount = 412000L,
            interests = listOf("religion", "education")
        ),
        DemoUserTemplate(
            uid = "seed_user_variety_hub",
            username = "hana_fahmy",
            displayName = "هنا فهمي",
            bio = "فلوجات سفر، رسم وتجارب يومية منوعة بروح إبداعية",
            avatarUrl = "https://randomuser.me/api/portraits/women/26.jpg",
            isVerified = false,
            followersCount = 18600L,
            followingCount = 120L,
            likesCount = 96400L,
            interests = listOf("variety", "comedy", "cooking", "travel")
        )
    ).map { user ->
        user.copy(
            username = user.username.lowercase().replace(Regex("[^a-z0-9_]"), "_").ifBlank { "vyora_creator" }
        )
    }

    internal val demoVideos: List<DemoVideoTemplate> = listOf(
        // --- NEWS (أخبار) - 4+ videos ---
        DemoVideoTemplate(
            idSuffix = "news_1",
            categoryId = "news",
            creatorUid = "seed_user_news_pulse",
            caption = "عاجل: لقطات مذهلة بدقة فائقة لأحدث مهمات الفضاء والتغطية العلمية اليوم 📰🚀 #أخبار #عاجل #تقرير #ترند",
            hashtags = listOf("أخبار", "عاجل", "تقرير", "ترند"),
            soundTitle = "نشرة الأخبار العاجلة",
            videoUrl = "https://archive.org/download/NASA-Ultra-High-Definition/4kRedKickoff-teaser.mp4",
            thumbnailUrl = "https://archive.org/services/img/NASA-Ultra-High-Definition",
            durationSec = 20L,
            viewsCount = 18400L,
            likesCount = 2150L,
            commentsCount = 148L,
            sharesCount = 310L,
            bookmarksCount = 420L
        ),
        DemoVideoTemplate(
            idSuffix = "news_2",
            categoryId = "news",
            creatorUid = "seed_user_news_pulse",
            caption = "تقرير خاص: كيف يتكيف رواد الفضاء مع الجاذبية في المحطة الدولية؟ 🛰️ #أخبار #علوم #ثقافة",
            hashtags = listOf("أخبار", "علوم", "ثقافة"),
            soundTitle = "صوت التقرير الإخباري",
            videoUrl = "https://archive.org/download/NasaKsnn-SpaceFlightPhysicalChanges/NASAKSN-SpaceFlightPhysicalChanges_512kb.mp4",
            thumbnailUrl = "https://archive.org/services/img/NasaKsnn-SpaceFlightPhysicalChanges",
            durationSec = 58L,
            viewsCount = 9200L,
            likesCount = 870L,
            commentsCount = 64L,
            sharesCount = 95L,
            bookmarksCount = 190L
        ),
        DemoVideoTemplate(
            idSuffix = "news_3",
            categoryId = "news",
            creatorUid = "seed_user_news_pulse",
            caption = "عدسات الصحافة والمؤتمرات الرسمية في قلب الحدث الإعلامي 🎥🗞️ #أخبار #إعلام #تغطية",
            hashtags = listOf("أخبار", "إعلام", "تغطية"),
            soundTitle = "مراسلو الميدان",
            videoUrl = "https://archive.org/download/DVSFIIEvent_Queen_poses_for_the_cameras/Queen_512kb.mp4",
            thumbnailUrl = "https://archive.org/services/img/DVSFIIEvent_Queen_poses_for_the_cameras",
            durationSec = 18L,
            viewsCount = 11300L,
            likesCount = 1140L,
            commentsCount = 72L,
            sharesCount = 128L,
            bookmarksCount = 205L
        ),
        DemoVideoTemplate(
            idSuffix = "news_4",
            categoryId = "news",
            creatorUid = "seed_user_news_pulse",
            caption = "مبادرات بيئية وزراعية في تقرير ميداني خاص بالمدن الخضراء 🌱📰 #أخبار #بيئة #تقرير",
            hashtags = listOf("أخبار", "بيئة", "تقرير"),
            soundTitle = "موجز المساء",
            videoUrl = "https://archive.org/download/coptx-A_little_tree_trimming_goes_a_long_way-HSL0pLd61NI/A_little_tree_trimming_goes_a_long_way-HSL0pLd61NI.mp4",
            thumbnailUrl = "https://archive.org/services/img/coptx-A_little_tree_trimming_goes_a_long_way-HSL0pLd61NI",
            durationSec = 25L,
            viewsCount = 7400L,
            likesCount = 780L,
            commentsCount = 46L,
            sharesCount = 84L,
            bookmarksCount = 152L
        ),

        // --- MUSIC (أغاني) - 4 videos ---
        DemoVideoTemplate(
            idSuffix = "music_1",
            categoryId = "music",
            creatorUid = "seed_user_music_vibes",
            caption = "مقطع موسيقي ترند بإيقاع سريع ومونتاج سينمائي 🎵🔥 #أغاني #موسيقى #ترند #طرب",
            hashtags = listOf("أغاني", "موسيقى", "ترند", "طرب"),
            soundTitle = "إيقاع الصيف - ترند",
            videoUrl = "https://archive.org/download/hindi-song-capcut-template-1/download%20%2815%29.mp4",
            thumbnailUrl = "https://archive.org/services/img/hindi-song-capcut-template-1",
            durationSec = 18L,
            viewsCount = 42900L,
            likesCount = 6840L,
            commentsCount = 412L,
            sharesCount = 980L,
            bookmarksCount = 1320L
        ),
        DemoVideoTemplate(
            idSuffix = "music_2",
            categoryId = "music",
            creatorUid = "seed_user_music_vibes",
            caption = "نغمة قصيرة بتوزيع موسيقي هادئ ومناسب للستوري 🎶✨ #أغاني #موسيقى #music",
            hashtags = listOf("أغاني", "موسيقى", "music"),
            soundTitle = "لحن الهدوء",
            videoUrl = "https://archive.org/download/tamil-song-capcut-template_202403/ssscap.net_download%20%284%29.mp4",
            thumbnailUrl = "https://archive.org/services/img/tamil-song-capcut-template_202403",
            durationSec = 10L,
            viewsCount = 15600L,
            likesCount = 1920L,
            commentsCount = 104L,
            sharesCount = 260L,
            bookmarksCount = 510L
        ),
        DemoVideoTemplate(
            idSuffix = "music_3",
            categoryId = "music",
            creatorUid = "seed_user_music_vibes",
            caption = "أداء حي مع الفرقة الموسيقية وإيقاعات الجاز الأصيلة 🎷🎸 #موسيقى #غناء #حفل",
            hashtags = listOf("موسيقى", "غناء", "حفل"),
            soundTitle = "Live Band Session",
            videoUrl = "https://archive.org/download/ManYouKillMe/JWOrinda.mp4",
            thumbnailUrl = "https://archive.org/services/img/ManYouKillMe",
            durationSec = 146L,
            viewsCount = 7400L,
            likesCount = 780L,
            commentsCount = 53L,
            sharesCount = 81L,
            bookmarksCount = 165L
        ),
        DemoVideoTemplate(
            idSuffix = "music_4",
            categoryId = "music",
            creatorUid = "seed_user_music_vibes",
            caption = "ريمكس إلكتروني ومؤثرات صوتية ليلية عالية الحماس 🎧🔊 #موسيقى #أغاني #ريمكس",
            hashtags = listOf("موسيقى", "أغاني", "ريمكس"),
            soundTitle = "Midnight Groove Mix",
            videoUrl = "https://archive.org/download/CurtisLawrenceSeventeenYears/Ratatat_512kb.mp4",
            thumbnailUrl = "https://archive.org/services/img/CurtisLawrenceSeventeenYears",
            durationSec = 35L,
            viewsCount = 19400L,
            likesCount = 2430L,
            commentsCount = 144L,
            sharesCount = 310L,
            bookmarksCount = 590L
        ),

        // --- DANCE (الرقص الشرقي / العربي حصراً) - 5 videos ---
        DemoVideoTemplate(
            idSuffix = "dance_1",
            categoryId = "dance",
            creatorUid = "seed_user_dance_studio",
            caption = "أمسية رقص شرقي أصيل على أنغام الطبلة والإيقاعات العربية الساحرة 💃🥁 #رقص_شرقي #رقص #عربي #طبلة",
            hashtags = listOf("رقص_شرقي", "رقص", "عربي", "طبلة"),
            soundTitle = "حفلة الإيقاع الشرقي",
            videoUrl = "https://archive.org/download/World_Beat_2012_Hafla_11/World_Beat_2012_Hafla_11.mp4",
            thumbnailUrl = "https://archive.org/services/img/World_Beat_2012_Hafla_11",
            durationSec = 45L,
            viewsCount = 38200L,
            likesCount = 5420L,
            commentsCount = 315L,
            sharesCount = 740L,
            bookmarksCount = 1180L
        ),
        DemoVideoTemplate(
            idSuffix = "dance_2",
            categoryId = "dance",
            creatorUid = "seed_user_dance_studio",
            caption = "تقسيم طبلة شرقي وأداء رقص عربي متناغم مع النقرات السريعة 🥁✨ #رقص_شرقي #رقص #طبلة_شرقي",
            hashtags = listOf("رقص_شرقي", "رقص", "طبلة_شرقي"),
            soundTitle = "تقسيم طبلة شرقي",
            videoUrl = "https://archive.org/download/411Show-BellyDanceDrumsImprovJune553/411Show-BellyDanceDrumsImprovJune553.mp4",
            thumbnailUrl = "https://archive.org/services/img/411Show-BellyDanceDrumsImprovJune553",
            durationSec = 40L,
            viewsCount = 26400L,
            likesCount = 3890L,
            commentsCount = 220L,
            sharesCount = 480L,
            bookmarksCount = 870L
        ),
        DemoVideoTemplate(
            idSuffix = "dance_3",
            categoryId = "dance",
            creatorUid = "seed_user_dance_studio",
            caption = "تحدي الرقص العربي مع صوت الطبلة الشرقية والإيقاع المتصاعد 💃🔥 #رقص #رقص_عربي #رقص_شرقي",
            hashtags = listOf("رقص", "رقص_عربي", "رقص_شرقي"),
            soundTitle = "أنغام الدف والطبلة",
            videoUrl = "https://archive.org/download/hello-here-is-a-little-clip-from-me-playing-around-with-zara-and-tamers-drum/Facebook_1765575911308.mp4",
            thumbnailUrl = "https://archive.org/services/img/hello-here-is-a-little-clip-from-me-playing-around-with-zara-and-tamers-drum",
            durationSec = 24L,
            viewsCount = 21900L,
            likesCount = 3120L,
            commentsCount = 178L,
            sharesCount = 390L,
            bookmarksCount = 695L
        ),
        DemoVideoTemplate(
            idSuffix = "dance_4",
            categoryId = "dance",
            creatorUid = "seed_user_dance_studio",
            caption = "لوحة استعراضية راقية من فنون الرقص الشرقي الكلاسيكي على المسرح 💃🌟 #رقص_شرقي #فن #استعراض",
            hashtags = listOf("رقص_شرقي", "فن", "استعراض"),
            soundTitle = "سحر الشرق الكلاسيكي",
            videoUrl = "https://archive.org/download/1433577YanaIGNATENKO03/143_3577_Yana_IGNATENKO_03.mp4",
            thumbnailUrl = "https://archive.org/services/img/1433577YanaIGNATENKO03",
            durationSec = 36L,
            viewsCount = 17800L,
            likesCount = 2460L,
            commentsCount = 136L,
            sharesCount = 285L,
            bookmarksCount = 540L
        ),
        DemoVideoTemplate(
            idSuffix = "dance_5",
            categoryId = "dance",
            creatorUid = "seed_user_dance_studio",
            caption = "رقص شرقي بالشال وحركات انسيابية مع الأنغام الشرقية التراثية 💃🕊️ #رقص_شرقي #تراث #رقص",
            hashtags = listOf("رقص_شرقي", "تراث", "رقص"),
            soundTitle = "رقصة الشال الشرقية",
            videoUrl = "https://archive.org/download/silent-schleiertanz-aka-the-veil-dance/Schleiertanz%20AKA%20The%20Veil%20Dance.mp4",
            thumbnailUrl = "https://archive.org/services/img/silent-schleiertanz-aka-the-veil-dance",
            durationSec = 39L,
            viewsCount = 14900L,
            likesCount = 2050L,
            commentsCount = 112L,
            sharesCount = 230L,
            bookmarksCount = 460L
        ),

        // --- SPORTS (رياضة) - 4 videos ---
        DemoVideoTemplate(
            idSuffix = "sports_1",
            categoryId = "sports",
            creatorUid = "seed_user_sports_arena",
            caption = "مهارات ولا أروع في الملعب ولحظات حماسية لا تُنسى ⚽🏀🔥 #رياضة #كورة #أهداف #sports",
            hashtags = listOf("رياضة", "كورة", "أهداف", "sports"),
            soundTitle = "حماس الملاعب",
            videoUrl = "https://archive.org/download/TikTok-7475643830566391071/7475643830566391071.ia.mp4",
            thumbnailUrl = "https://archive.org/services/img/TikTok-7475643830566391071",
            durationSec = 28L,
            viewsCount = 54700L,
            likesCount = 8920L,
            commentsCount = 530L,
            sharesCount = 1420L,
            bookmarksCount = 1890L
        ),
        DemoVideoTemplate(
            idSuffix = "sports_2",
            categoryId = "sports",
            creatorUid = "seed_user_sports_arena",
            caption = "تمرين جيم سريع لرفع اللياقة وحرق الدهون في 8 ثواني 💪🏋️ #رياضة #لياقة #gym",
            hashtags = listOf("رياضة", "لياقة", "gym"),
            soundTitle = "Workout Beat",
            videoUrl = "https://archive.org/download/new-gym-templates/5.%207488038327845948725.mp4",
            thumbnailUrl = "https://archive.org/services/img/new-gym-templates",
            durationSec = 8L,
            viewsCount = 21300L,
            likesCount = 2980L,
            commentsCount = 165L,
            sharesCount = 410L,
            bookmarksCount = 950L
        ),
        DemoVideoTemplate(
            idSuffix = "sports_3",
            categoryId = "sports",
            creatorUid = "seed_user_sports_arena",
            caption = "تكتيكات كرة القدم وإدارة المباريات الكبرى ⚽📋 #كرة_قدم #رياضة #football",
            hashtags = listOf("كرة_قدم", "رياضة", "football"),
            soundTitle = "تكتيك الكرة",
            videoUrl = "https://archive.org/download/FootballManagerHandheld2015/Football%20Manager%20Handheld%202015%20.mp4",
            thumbnailUrl = "https://archive.org/services/img/FootballManagerHandheld2015",
            durationSec = 32L,
            viewsCount = 8700L,
            likesCount = 910L,
            commentsCount = 74L,
            sharesCount = 112L,
            bookmarksCount = 220L
        ),
        DemoVideoTemplate(
            idSuffix = "sports_4",
            categoryId = "sports",
            creatorUid = "seed_user_sports_arena",
            caption = "ملخص أهداف ولقطات حماسية من البطولة الرياضية الأوروبية 🏆⚽ #رياضة #بطولة #أهداف",
            hashtags = listOf("رياضة", "بطولة", "أهداف"),
            soundTitle = "أجواء المدرجات",
            videoUrl = "https://archive.org/download/AEKTVAboutAEKTVaboutwmv/about_512kb.mp4",
            thumbnailUrl = "https://archive.org/services/img/AEKTVAboutAEKTVaboutwmv",
            durationSec = 40L,
            viewsCount = 16200L,
            likesCount = 1890L,
            commentsCount = 118L,
            sharesCount = 240L,
            bookmarksCount = 410L
        ),

        // --- FASHION / STYLE (ستايل) - 4 videos ---
        DemoVideoTemplate(
            idSuffix = "fashion_1",
            categoryId = "fashion",
            creatorUid = "seed_user_style_look",
            caption = "أفكار ستايل وتنسيق ملابس يومية عصرية بألوان متناسقة 👗✨ #ستايل #موضة #إطلالة #style",
            hashtags = listOf("ستايل", "موضة", "إطلالة", "style"),
            soundTitle = "Runway Vibes",
            videoUrl = "https://archive.org/download/000TampaPdf/File20141202172937.mp4",
            thumbnailUrl = "https://archive.org/services/img/000TampaPdf",
            durationSec = 57L,
            viewsCount = 26400L,
            likesCount = 3740L,
            commentsCount = 215L,
            sharesCount = 490L,
            bookmarksCount = 1120L
        ),
        DemoVideoTemplate(
            idSuffix = "fashion_2",
            categoryId = "fashion",
            creatorUid = "seed_user_style_look",
            caption = "لمسات أناقة وموضة الشارع العصرية لإطلالة ملفتة كل يوم 👜✨ #ستايل #أناقة #fashion",
            hashtags = listOf("ستايل", "أناقة", "fashion"),
            soundTitle = "Chic Look",
            videoUrl = "https://archive.org/download/youtube-6KOxD-ezAaU/6KOxD-ezAaU.mp4",
            thumbnailUrl = "https://archive.org/services/img/youtube-6KOxD-ezAaU",
            durationSec = 24L,
            viewsCount = 15800L,
            likesCount = 2110L,
            commentsCount = 124L,
            sharesCount = 265L,
            bookmarksCount = 540L
        ),
        DemoVideoTemplate(
            idSuffix = "fashion_3",
            categoryId = "fashion",
            creatorUid = "seed_user_style_look",
            caption = "جلسة تصوير خارجية مع الطبيعة لتنسيقات الخريف الهادئة 🧥🌿 #موضة #ستايل #تصوير",
            hashtags = listOf("موضة", "ستايل", "تصوير"),
            soundTitle = "Autumn Aesthetic",
            videoUrl = "https://archive.org/download/aruntvmd-Jack_Creek_Park_-_Sights_Sounds/Jack_Creek_Park_-_Sights_Sounds.mp4",
            thumbnailUrl = "https://archive.org/services/img/aruntvmd-Jack_Creek_Park_-_Sights_Sounds",
            durationSec = 20L,
            viewsCount = 9600L,
            likesCount = 1090L,
            commentsCount = 67L,
            sharesCount = 118L,
            bookmarksCount = 320L
        ),
        DemoVideoTemplate(
            idSuffix = "fashion_4",
            categoryId = "fashion",
            creatorUid = "seed_user_style_look",
            caption = "أبرز صيحات الموضة والألوان المتناسقة لهذا الموسم 👠✨ #موضة #ستايل #ملابس",
            hashtags = listOf("موضة", "ستايل", "ملابس"),
            soundTitle = "Style Showcase",
            videoUrl = "https://download.samplelib.com/mp4/sample-10s.mp4",
            thumbnailUrl = "",
            durationSec = 10L,
            viewsCount = 12900L,
            likesCount = 1580L,
            commentsCount = 92L,
            sharesCount = 210L,
            bookmarksCount = 470L
        ),

        // --- GAMING (ألعاب) - 4 videos ---
        DemoVideoTemplate(
            idSuffix = "gaming_1",
            categoryId = "gaming",
            creatorUid = "seed_user_gaming_pro",
            caption = "نوستالجيا الألعاب الكلاسيكية وتحدي السرعة في تتريس 🎮⚡ #ألعاب #جيمينج #gaming #تحدي",
            hashtags = listOf("ألعاب", "جيمينج", "gaming", "تحدي"),
            soundTitle = "Retro Arcade Beat",
            videoUrl = "https://archive.org/download/640x240_videogame_commercials/GB-Tetris%202.mp4",
            thumbnailUrl = "https://archive.org/services/img/640x240_videogame_commercials",
            durationSec = 9L,
            viewsCount = 38100L,
            likesCount = 5420L,
            commentsCount = 340L,
            sharesCount = 770L,
            bookmarksCount = 980L
        ),
        DemoVideoTemplate(
            idSuffix = "gaming_2",
            categoryId = "gaming",
            creatorUid = "seed_user_gaming_pro",
            caption = "مؤثرات سينمائية ثلاثية الأبعاد مستوحاة من عالم ألعاب المغامرات 🎮🐉 #ألعاب #جيمينج #3d",
            hashtags = listOf("ألعاب", "جيمينج", "3d"),
            soundTitle = "Epic Boss Theme",
            videoUrl = "https://media.w3.org/2010/05/sintel/trailer.mp4",
            thumbnailUrl = "https://archive.org/services/img/Sintel",
            durationSec = 52L,
            viewsCount = 19800L,
            likesCount = 2610L,
            commentsCount = 188L,
            sharesCount = 360L,
            bookmarksCount = 610L
        ),
        DemoVideoTemplate(
            idSuffix = "gaming_3",
            categoryId = "gaming",
            creatorUid = "seed_user_gaming_pro",
            caption = "مواجهات البقاء وتكتيكات القتال في ألعاب الأكشن الجديدة 🎮🔥 #ألعاب #أكشن #جيمينج",
            hashtags = listOf("ألعاب", "أكشن", "جيمينج"),
            soundTitle = "Combat Arena",
            videoUrl = "https://archive.org/download/screen-recording-10-23-2026-19-06-36-1/ScreenRecording_10-23-2026%2019-06-36_1.ia.mp4",
            thumbnailUrl = "https://archive.org/services/img/screen-recording-10-23-2026-19-06-36-1",
            durationSec = 26L,
            viewsCount = 14300L,
            likesCount = 1820L,
            commentsCount = 98L,
            sharesCount = 215L,
            bookmarksCount = 430L
        ),
        DemoVideoTemplate(
            idSuffix = "gaming_4",
            categoryId = "gaming",
            creatorUid = "seed_user_gaming_pro",
            caption = "لقطة جيم بلاي أسطورية وتفاصيل المحرك الرسومي الحديث 🎮💥 #ألعاب #gaming #قيمرز",
            hashtags = listOf("ألعاب", "gaming", "قيمرز"),
            soundTitle = "Pro Gamer Pulse",
            videoUrl = "https://archive.org/download/youtube-DXWrKwolSgs/DXWrKwolSgs.mp4",
            thumbnailUrl = "https://archive.org/services/img/youtube-DXWrKwolSgs",
            durationSec = 30L,
            viewsCount = 23500L,
            likesCount = 3190L,
            commentsCount = 195L,
            sharesCount = 440L,
            bookmarksCount = 720L
        ),

        // --- TECH (تكنولوجيا) - 4 videos ---
        DemoVideoTemplate(
            idSuffix = "tech_1",
            categoryId = "tech",
            creatorUid = "seed_user_tech_lab",
            caption = "تقنيات المستقبل والروبوتات والذكاء الاصطناعي في خدمة الإنسان 📱🤖 #تكنولوجيا #تقنية #ذكاء #tech",
            hashtags = listOf("تكنولوجيا", "تقنية", "ذكاء", "tech"),
            soundTitle = "Future Tech Pulse",
            videoUrl = "https://archive.org/download/NasaSciFiles-BodySystems/NASASF-BodySystems_512kb.mp4",
            thumbnailUrl = "https://archive.org/services/img/NasaSciFiles-BodySystems",
            durationSec = 82L,
            viewsCount = 34500L,
            likesCount = 4920L,
            commentsCount = 310L,
            sharesCount = 690L,
            bookmarksCount = 1240L
        ),
        DemoVideoTemplate(
            idSuffix = "tech_2",
            categoryId = "tech",
            creatorUid = "seed_user_tech_lab",
            caption = "استعراض روبوت ذكي ومهارات الهندسة الميكانيكية الدقيقة 🤖⚙️ #تكنولوجيا #روبوتات #هندسة",
            hashtags = listOf("تكنولوجيا", "روبوتات", "هندسة"),
            soundTitle = "Robotics Lab",
            videoUrl = "https://archive.org/download/BronxScienceRoboticsTeam_1/Hammertime1.mp4",
            thumbnailUrl = "https://archive.org/services/img/BronxScienceRoboticsTeam_1",
            durationSec = 14L,
            viewsCount = 16900L,
            likesCount = 2140L,
            commentsCount = 132L,
            sharesCount = 275L,
            bookmarksCount = 560L
        ),
        DemoVideoTemplate(
            idSuffix = "tech_3",
            categoryId = "tech",
            creatorUid = "seed_user_tech_lab",
            caption = "كيف تدير الأجهزة المنزلية الذكية طاقتها بتقنيات الذكاء الاصطناعي؟ 💡📱 #تقنية #ai #تكنولوجيا",
            hashtags = listOf("تقنية", "ai", "تكنولوجيا"),
            soundTitle = "Smart Home AI",
            videoUrl = "https://archive.org/download/youtube-EANaOSNDjAQ/EANaOSNDjAQ.mp4",
            thumbnailUrl = "https://archive.org/services/img/youtube-EANaOSNDjAQ",
            durationSec = 22L,
            viewsCount = 12800L,
            likesCount = 1520L,
            commentsCount = 86L,
            sharesCount = 180L,
            bookmarksCount = 390L
        ),
        DemoVideoTemplate(
            idSuffix = "tech_4",
            categoryId = "tech",
            creatorUid = "seed_user_tech_lab",
            caption = "جولة تقنية داخل أحدث أنظمة التصوير الفضائي بدقة 4K 🔭🚀 #تكنولوجيا #برمجة #تقنية",
            hashtags = listOf("تكنولوجيا", "برمجة", "تقنية"),
            soundTitle = "Digital Horizon",
            videoUrl = "https://archive.org/download/NASA-Ultra-High-Definition/4kRedKickoff-teaser.mp4",
            thumbnailUrl = "https://archive.org/services/img/NASA-Ultra-High-Definition",
            durationSec = 20L,
            viewsCount = 14200L,
            likesCount = 1750L,
            commentsCount = 112L,
            sharesCount = 240L,
            bookmarksCount = 520L
        ),

        // --- QURAN & SUPPLICATIONS (ابتهالات قرآنية) - 4 videos ---
        DemoVideoTemplate(
            idSuffix = "religion_1",
            categoryId = "religion",
            creatorUid = "seed_user_quran_light",
            caption = "تلاوة قرآنية مباركة — سورة الإخلاص بصوت ندي يبعث السكينة 🕌🤍 #ابتهالات #قرآن #تلاوة #قرآنية",
            hashtags = listOf("ابتهالات", "قرآن", "تلاوة", "قرآنية"),
            soundTitle = "تلاوة سورة الإخلاص",
            videoUrl = "https://archive.org/download/Quran4u_Quran_Kids/112-.mp4",
            thumbnailUrl = "https://archive.org/services/img/Quran4u_Quran_Kids",
            durationSec = 33L,
            viewsCount = 67400L,
            likesCount = 12800L,
            commentsCount = 840L,
            sharesCount = 2350L,
            bookmarksCount = 4100L
        ),
        DemoVideoTemplate(
            idSuffix = "religion_2",
            categoryId = "religion",
            creatorUid = "seed_user_quran_light",
            caption = "آيات شاهدة وتدبر وابتهالات إيمانية خاشعة تريح القلب 🌙🤲 #ابتهالات #أدعية #دين #quran",
            hashtags = listOf("ابتهالات", "أدعية", "دين", "quran"),
            soundTitle = "قبسات قرآنية",
            videoUrl = "https://archive.org/download/islamway_303-qabasat-low/ayat-shaheda-3_512kb.mp4",
            thumbnailUrl = "https://archive.org/services/img/islamway_303-qabasat-low",
            durationSec = 48L,
            viewsCount = 44200L,
            likesCount = 7950L,
            commentsCount = 520L,
            sharesCount = 1640L,
            bookmarksCount = 2850L
        ),
        DemoVideoTemplate(
            idSuffix = "religion_3",
            categoryId = "religion",
            creatorUid = "seed_user_quran_light",
            caption = "سورة القدر المباركة بالتلاوة الواضحة ومعانيها العظيمة 🕌📖 #قرآن #ابتهالات #تلاوة",
            hashtags = listOf("قرآن", "ابتهالات", "تلاوة"),
            soundTitle = "تلاوة سورة القدر",
            videoUrl = "https://archive.org/download/097-al-qadr-the-night-of-decree-video-surat-quran-translation-arabic-english-french/097%20-%20Al-Qadr%20%28%20The%20Night%20of%20Decree%20%29%20%20%20video%20surat%20quran%20translation%20arabic%20english%20french%20.mp4",
            thumbnailUrl = "https://archive.org/services/img/097-al-qadr-the-night-of-decree-video-surat-quran-translation-arabic-english-french",
            durationSec = 35L,
            viewsCount = 39800L,
            likesCount = 7210L,
            commentsCount = 410L,
            sharesCount = 1420L,
            bookmarksCount = 2590L
        ),
        DemoVideoTemplate(
            idSuffix = "religion_4",
            categoryId = "religion",
            creatorUid = "seed_user_quran_light",
            caption = "الشيخ مصطفى إسماعيل وتلاوة خاشعة تلامس القلوب من سورة التحريم 🕌✨ #تلاوة #قرآن_كريم #ابتهالات",
            hashtags = listOf("تلاوة", "قرآن_كريم", "ابتهالات"),
            soundTitle = "تلاوات خاشعة",
            videoUrl = "https://archive.org/download/youtube-bHPUSiSZXuE/bHPUSiSZXuE.mp4",
            thumbnailUrl = "https://archive.org/services/img/youtube-bHPUSiSZXuE",
            durationSec = 60L,
            viewsCount = 51600L,
            likesCount = 9640L,
            commentsCount = 615L,
            sharesCount = 1890L,
            bookmarksCount = 3420L
        ),

        // --- VARIETY & OTHER SECTIONS (منوعات وأقسام أخرى) - 4 videos ---
        DemoVideoTemplate(
            idSuffix = "variety_1",
            categoryId = "variety",
            creatorUid = "seed_user_variety_hub",
            caption = "جولة سريعة ولقطات يومية من السفر والمدينة ✈️🌆 #منوعات #سفر #فلوج",
            hashtags = listOf("منوعات", "سفر", "فلوج"),
            soundTitle = "رحلة سريعة",
            videoUrl = "https://archive.org/download/MOV00A/MOV05D.mp4",
            thumbnailUrl = "https://archive.org/services/img/MOV00A",
            durationSec = 5L,
            viewsCount = 10400L,
            likesCount = 1210L,
            commentsCount = 74L,
            sharesCount = 140L,
            bookmarksCount = 280L
        ),
        DemoVideoTemplate(
            idSuffix = "variety_2",
            categoryId = "variety",
            creatorUid = "seed_user_variety_hub",
            caption = "فلوج يومي ومغامرة لطيفة مع أجواء المدينة النابضة بالحياة 🌇🌟 #منوعات #فلوج #يوميات",
            hashtags = listOf("منوعات", "فلوج", "يوميات"),
            soundTitle = "يوميات السفر",
            videoUrl = "https://archive.org/download/1659809777098/1659809777098.mp4",
            thumbnailUrl = "https://archive.org/services/img/1659809777098",
            durationSec = 18L,
            viewsCount = 16700L,
            likesCount = 2240L,
            commentsCount = 138L,
            sharesCount = 290L,
            bookmarksCount = 510L
        ),
        DemoVideoTemplate(
            idSuffix = "variety_3",
            categoryId = "variety",
            creatorUid = "seed_user_variety_hub",
            caption = "تجارب إبداعية سريعة وفكرة ملهمة لتصوير اللحظات اليومية 🎨📷 #منوعات #فن #تصوير",
            hashtags = listOf("منوعات", "فن", "تصوير"),
            soundTitle = "إلهام يومي",
            videoUrl = "https://archive.org/download/youtube-1QPr7SBCxOM/1QPr7SBCxOM.mp4",
            thumbnailUrl = "https://archive.org/services/img/youtube-1QPr7SBCxOM",
            durationSec = 15L,
            viewsCount = 13500L,
            likesCount = 1690L,
            commentsCount = 96L,
            sharesCount = 215L,
            bookmarksCount = 410L
        ),
        DemoVideoTemplate(
            idSuffix = "variety_4",
            categoryId = "variety",
            creatorUid = "seed_user_variety_hub",
            caption = "مقطع منوع كوميدي ولطيف في الطبيعة الساحرة 🌟😂 #منوعات #كوميديا #ضحك #طبيعة",
            hashtags = listOf("منوعات", "كوميديا", "ضحك", "طبيعة"),
            soundTitle = "أجواء مرحة",
            videoUrl = "https://archive.org/download/i-love-working-with-red/i%20love%20working%20with%20red.mp4",
            thumbnailUrl = "https://archive.org/services/img/i-love-working-with-red",
            durationSec = 20L,
            viewsCount = 18200L,
            likesCount = 2580L,
            commentsCount = 164L,
            sharesCount = 340L,
            bookmarksCount = 640L
        )
    )
}

class DemoContentSeeder(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Admin must be signed in.")

    suspend fun seedDemoData(
        selectedCategories: Set<String>,
        videosPerCategory: Int = 4,
        includeUsers: Boolean = true
    ): Result<DemoSeedReport> = runCatching {
        requireUid()
        val cleanCategories = selectedCategories
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
        require(cleanCategories.isNotEmpty()) { "يرجى اختيار فئة واحدة على الأقل" }

        val targetVideos = DemoContentCatalog.demoVideos
            .filter { it.categoryId in cleanCategories }
            .groupBy { it.categoryId }
            .flatMap { (_, list) -> list.take(videosPerCategory.coerceIn(1, 5)) }

        val neededCreatorIds = targetVideos.map { it.creatorUid }.toSet()
        val targetUsers = if (includeUsers) {
            DemoContentCatalog.demoUsers.filter {
                it.uid in neededCreatorIds || it.interests.any { interest -> interest in cleanCategories }
            }
        } else {
            DemoContentCatalog.demoUsers.filter { it.uid in neededCreatorIds }
        }

        val userByUid = DemoContentCatalog.demoUsers.associateBy { it.uid }
        var usersWritten = 0
        var videosWritten = 0

        for (user in targetUsers) {
            val profileRef = db.collection("profiles").document(user.uid)
            val existingSnap = runCatching { profileRef.get().await() }.getOrNull()
            val payload = hashMapOf<String, Any>(
                "userId" to user.uid,
                "username" to user.username,
                "displayName" to user.displayName,
                "bio" to user.bio,
                "avatarUrl" to user.avatarUrl,
                "isPrivate" to false,
                "isBanned" to false,
                "isVerified" to user.isVerified,
                "accountStatus" to UserProfile.STATUS_ACTIVE,
                "statusReason" to "",
                "deactivatedAtMs" to 0L,
                "deletionScheduledAtMs" to 0L,
                "followersCount" to user.followersCount,
                "followingCount" to user.followingCount,
                "likesCount" to user.likesCount,
                "interests" to user.interests,
                "language" to "ar",
                "themeMode" to "dark",
                "seedTag" to DemoContentCatalog.SEED_TAG,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingSnap == null || !existingSnap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            } else {
                payload["createdAt"] = existingSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            }
            profileRef.set(payload).await()
            usersWritten++
        }

        val allHashtags = mutableSetOf<String>()
        for (video in targetVideos) {
            val creator = userByUid[video.creatorUid]
            val docId = "${DemoContentCatalog.SEED_VIDEO_PREFIX}${video.idSuffix}"
            val videoRef = db.collection("videos").document(docId)
            val existingSnap = runCatching { videoRef.get().await() }.getOrNull()
            val payload = hashMapOf<String, Any>(
                "userId" to video.creatorUid,
                "creatorUsername" to (creator?.username ?: "vyora_creator"),
                "creatorAvatarUrl" to (creator?.avatarUrl ?: ""),
                "videoUrl" to video.videoUrl,
                "thumbnailUrl" to video.thumbnailUrl,
                "caption" to video.caption,
                "hashtags" to video.hashtags,
                "category" to video.categoryId,
                "soundId" to "",
                "soundTitle" to video.soundTitle,
                "durationSec" to video.durationSec,
                "viewsCount" to video.viewsCount,
                "likesCount" to video.likesCount,
                "commentsCount" to video.commentsCount,
                "sharesCount" to video.sharesCount,
                "bookmarksCount" to video.bookmarksCount,
                "status" to "active",
                "contentHash" to "",
                "fileSizeBytes" to 0L,
                "isLiveReplay" to false,
                "seedTag" to DemoContentCatalog.SEED_TAG,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingSnap == null || !existingSnap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            } else {
                payload["createdAt"] = existingSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            }
            videoRef.set(payload).await()
            videosWritten++
            allHashtags.addAll(video.hashtags)
        }

        for (tag in allHashtags) {
            runCatching {
                val tagDocId = EarnLogic.stableSha256Id(tag)
                val tagRef = db.collection("hashtags").document(tagDocId)
                val snap = tagRef.get().await()
                val cur = snap.getLong("videosCount") ?: 0L
                tagRef.set(
                    mapOf(
                        "tag" to tag.take(64),
                        "videosCount" to (cur + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        DemoSeedReport(
            usersWritten = usersWritten,
            videosWritten = videosWritten,
            categoriesSeeded = cleanCategories
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "videos/seed", auth)
    }

    suspend fun clearSeededDemoData(): Result<DemoClearReport> = runCatching {
        requireUid()
        var deletedVideos = 0
        var deletedUsers = 0

        val seededVideosSnap = db.collection("videos")
            .whereEqualTo("seedTag", DemoContentCatalog.SEED_TAG)
            .get()
            .await()
        for (doc in seededVideosSnap.documents) {
            if (doc.id.startsWith(DemoContentCatalog.SEED_VIDEO_PREFIX) ||
                doc.getString("seedTag") == DemoContentCatalog.SEED_TAG
            ) {
                doc.reference.delete().await()
                deletedVideos++
            }
        }

        val seededUsersSnap = db.collection("profiles")
            .whereEqualTo("seedTag", DemoContentCatalog.SEED_TAG)
            .get()
            .await()
        for (doc in seededUsersSnap.documents) {
            if (doc.id.startsWith(DemoContentCatalog.SEED_USER_PREFIX) ||
                doc.getString("seedTag") == DemoContentCatalog.SEED_TAG
            ) {
                doc.reference.delete().await()
                deletedUsers++
            }
        }

        DemoClearReport(
            usersDeleted = deletedUsers,
            videosDeleted = deletedVideos
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "videos/seed", auth)
    }
}
