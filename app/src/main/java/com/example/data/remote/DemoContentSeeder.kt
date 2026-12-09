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
            username = "vyora_news",
            displayName = "نبض الأخبار العاجلة",
            bio = "تغطية يومية لأهم الأخبار التقنية والعالمية والمحتوى الرائج",
            avatarUrl = "",
            isVerified = true,
            followersCount = 14800L,
            followingCount = 42L,
            likesCount = 62400L,
            interests = listOf("news", "tech", "education")
        ),
        DemoUserTemplate(
            uid = "seed_user_music_vibes",
            username = "nagham_beats",
            displayName = "نغم وموسيقى",
            bio = "أحدث الأغاني والريمكسات والمقاطع الموسيقية القصيرة",
            avatarUrl = "",
            isVerified = true,
            followersCount = 29400L,
            followingCount = 115L,
            likesCount = 184000L,
            interests = listOf("music", "dance", "variety")
        ),
        DemoUserTemplate(
            uid = "seed_user_dance_studio",
            username = "step_dance_eg",
            displayName = "استوديو الإيقاع والرقص",
            bio = "تحديات الرقص الاستعراضي والحركات الإبداعية",
            avatarUrl = "",
            isVerified = false,
            followersCount = 19200L,
            followingCount = 88L,
            likesCount = 97500L,
            interests = listOf("dance", "music", "fitness")
        ),
        DemoUserTemplate(
            uid = "seed_user_sports_arena",
            username = "kora_arena",
            displayName = "ملعب الرياضة",
            bio = "لقطات كرة القدم، كرة السلة، وتمارين اللياقة البدنية",
            avatarUrl = "",
            isVerified = true,
            followersCount = 41500L,
            followingCount = 63L,
            likesCount = 265000L,
            interests = listOf("sports", "fitness", "news")
        ),
        DemoUserTemplate(
            uid = "seed_user_style_look",
            username = "vyora_style",
            displayName = "ستايل وإطلالة",
            bio = "تنسيقات ملابس يومية، موضة عصرية ولمسات أناقة",
            avatarUrl = "",
            isVerified = true,
            followersCount = 22100L,
            followingCount = 140L,
            likesCount = 112000L,
            interests = listOf("fashion", "art", "variety")
        ),
        DemoUserTemplate(
            uid = "seed_user_gaming_pro",
            username = "pro_gamer_vx",
            displayName = "بوابة الألعاب",
            bio = "تحديات جيمينج، لقطات أسطورية وألعاب كلاسيكية وحديثة",
            avatarUrl = "",
            isVerified = true,
            followersCount = 35900L,
            followingCount = 95L,
            likesCount = 218000L,
            interests = listOf("gaming", "tech", "comedy")
        ),
        DemoUserTemplate(
            uid = "seed_user_tech_lab",
            username = "tech_horizon",
            displayName = "مختبر التكنولوجيا",
            bio = "الذكاء الاصطناعي، الفضاء، وأحدث مراجعات الهواتف والتقنية",
            avatarUrl = "",
            isVerified = true,
            followersCount = 27800L,
            followingCount = 54L,
            likesCount = 149000L,
            interests = listOf("tech", "education", "news")
        ),
        DemoUserTemplate(
            uid = "seed_user_quran_light",
            username = "noor_tilawat",
            displayName = "نور التلاوات والابتهالات",
            bio = "تلاوات قرآنية خاشعة وابتهالات دينية تبعث الطمأنينة",
            avatarUrl = "",
            isVerified = true,
            followersCount = 58400L,
            followingCount = 18L,
            likesCount = 412000L,
            interests = listOf("religion", "education")
        ),
        DemoUserTemplate(
            uid = "seed_user_variety_hub",
            username = "vyora_mix",
            displayName = "منوعات فيورا",
            bio = "كوميديا، طبخ، سفر ولقطات يومية ممتعة من كل قسم",
            avatarUrl = "",
            isVerified = false,
            followersCount = 16500L,
            followingCount = 120L,
            likesCount = 86000L,
            interests = listOf("variety", "comedy", "cooking", "travel")
        )
    ).map { user ->
        user.copy(
            username = user.username.lowercase().replace(Regex("[^a-z0-9_]"), "_").ifBlank { "vyora_creator" }
        )
    }

    internal val demoVideos: List<DemoVideoTemplate> = listOf(
        // --- NEWS (أخبار) ---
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
            caption = "ملخص أبرز أحداث اليوم ولقطات من الشارع حول العالم 🗞️✨ #أخبار #ملخص_اليوم #news",
            hashtags = listOf("أخبار", "ملخص_اليوم", "news"),
            soundTitle = "موجز المساء",
            videoUrl = "https://download.samplelib.com/mp4/sample-15s.mp4",
            thumbnailUrl = "",
            durationSec = 15L,
            viewsCount = 4100L,
            likesCount = 390L,
            commentsCount = 29L,
            sharesCount = 44L,
            bookmarksCount = 72L
        ),

        // --- MUSIC (أغاني) ---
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

        // --- DANCE (رقص) ---
        DemoVideoTemplate(
            idSuffix = "dance_1",
            categoryId = "dance",
            creatorUid = "seed_user_dance_studio",
            caption = "تحدي الرقص الاستعراضي وتناغم الحركة مع الإيقاع 💃✨ #رقص #استعراض #dance #تحدي_رقص",
            hashtags = listOf("رقص", "استعراض", "dance", "تحدي_رقص"),
            soundTitle = "إيقاع الاستعراض الحر",
            videoUrl = "https://archive.org/download/silent-schleiertanz-aka-the-veil-dance/Schleiertanz%20AKA%20The%20Veil%20Dance.mp4",
            thumbnailUrl = "https://archive.org/services/img/silent-schleiertanz-aka-the-veil-dance",
            durationSec = 39L,
            viewsCount = 31200L,
            likesCount = 4650L,
            commentsCount = 290L,
            sharesCount = 610L,
            bookmarksCount = 890L
        ),
        DemoVideoTemplate(
            idSuffix = "dance_2",
            categoryId = "dance",
            creatorUid = "seed_user_dance_studio",
            caption = "خطوات رقص سريعة للمبتدئين مع حركة متناسقة 🕺🔥 #رقص #رقصة #choreography",
            hashtags = listOf("رقص", "رقصة", "choreography"),
            soundTitle = "Dance Groove Mix",
            videoUrl = "https://download.samplelib.com/mp4/sample-20s.mp4",
            thumbnailUrl = "",
            durationSec = 20L,
            viewsCount = 11800L,
            likesCount = 1410L,
            commentsCount = 88L,
            sharesCount = 175L,
            bookmarksCount = 340L
        ),
        DemoVideoTemplate(
            idSuffix = "dance_3",
            categoryId = "dance",
            creatorUid = "seed_user_dance_studio",
            caption = "استعراض حركي وإبداعي بإضاءة متناغمة 💃🎬 #رقص #استعراض #dance",
            hashtags = listOf("رقص", "استعراض", "dance"),
            soundTitle = "Rhythm Motion",
            videoUrl = "https://archive.org/download/SchoolOfMotionAnimationBootcamp/Week%206/Day%2030/Goodbye.mp4",
            thumbnailUrl = "https://archive.org/services/img/SchoolOfMotionAnimationBootcamp",
            durationSec = 91L,
            viewsCount = 6300L,
            likesCount = 620L,
            commentsCount = 42L,
            sharesCount = 70L,
            bookmarksCount = 130L
        ),

        // --- SPORTS (رياضة) ---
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

        // --- FASHION / STYLE (ستايل) ---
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
            caption = "لمسات أناقة سريعة لإطلالة مميزة في كل مناسبة 👜✨ #ستايل #أناقة #fashion",
            hashtags = listOf("ستايل", "أناقة", "fashion"),
            soundTitle = "Chic Look",
            videoUrl = "https://download.samplelib.com/mp4/sample-10s.mp4",
            thumbnailUrl = "",
            durationSec = 10L,
            viewsCount = 12900L,
            likesCount = 1580L,
            commentsCount = 92L,
            sharesCount = 210L,
            bookmarksCount = 470L
        ),
        DemoVideoTemplate(
            idSuffix = "fashion_3",
            categoryId = "fashion",
            creatorUid = "seed_user_style_look",
            caption = "أبرز صيحات الموضة والستايل لهذا الموسم 🧥🔥 #موضة #ستايل #ملابس",
            hashtags = listOf("موضة", "ستايل", "ملابس"),
            soundTitle = "Style Showcase",
            videoUrl = "https://download.samplelib.com/mp4/sample-30s.mp4",
            thumbnailUrl = "",
            durationSec = 30L,
            viewsCount = 5900L,
            likesCount = 640L,
            commentsCount = 41L,
            sharesCount = 85L,
            bookmarksCount = 180L
        ),

        // --- GAMING (ألعاب) ---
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
            caption = "مغامرة كرتونية ممتعة لعشاق القصص والألعاب الكلاسيكية 🎮🌟 #ألعاب #مغامرات #game",
            hashtags = listOf("ألعاب", "مغامرات", "game"),
            soundTitle = "Adventure Loop",
            videoUrl = "https://archive.org/download/Popeye_meetsSinbadtheSailor/Popeye_meetsSinbadtheSailor_512kb.mp4",
            thumbnailUrl = "https://archive.org/services/img/Popeye_meetsSinbadtheSailor",
            durationSec = 90L,
            viewsCount = 6700L,
            likesCount = 720L,
            commentsCount = 49L,
            sharesCount = 88L,
            bookmarksCount = 150L
        ),

        // --- TECH (تكنولوجيا) ---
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
            caption = "جولة تقنية داخل أحدث أنظمة التصوير الفضائي بدقة 4K 🔭🚀 #تكنولوجيا #برمجة #ai",
            hashtags = listOf("تكنولوجيا", "برمجة", "ai"),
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
        DemoVideoTemplate(
            idSuffix = "tech_3",
            categoryId = "tech",
            creatorUid = "seed_user_tech_lab",
            caption = "خدعة برمجية سريعة لتسريع تطبيقات الموبايل والأداء الذكي 💻⚡ #تقنية #تكنولوجيا #موبايل",
            hashtags = listOf("تقنية", "تكنولوجيا", "موبايل"),
            soundTitle = "Clean Code Flow",
            videoUrl = "https://download.samplelib.com/mp4/sample-20s.mp4",
            thumbnailUrl = "",
            durationSec = 20L,
            viewsCount = 7900L,
            likesCount = 860L,
            commentsCount = 58L,
            sharesCount = 104L,
            bookmarksCount = 290L
        ),

        // --- QURAN & SUPPLICATIONS (ابتهالات قرآنية) ---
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
            caption = "رحمة للعالمين — خواطر قرآنية وابتهالات وتواشيح روحانية 🕌✨ #ابتهالات #تواشيح #دعاء",
            hashtags = listOf("ابتهالات", "تواشيح", "دعاء"),
            soundTitle = "روحانيات وتواشيح",
            videoUrl = "https://archive.org/download/islamTvRadio.Com_507/rahmatn_lel_3alamin2_f.mp4",
            thumbnailUrl = "https://archive.org/services/img/islamTvRadio.Com_507",
            durationSec = 123L,
            viewsCount = 28600L,
            likesCount = 4910L,
            commentsCount = 310L,
            sharesCount = 890L,
            bookmarksCount = 1480L
        ),

        // --- VARIETY & OTHER SECTIONS (منوعات وأقسام أخرى) ---
        DemoVideoTemplate(
            idSuffix = "variety_1",
            categoryId = "variety",
            creatorUid = "seed_user_variety_hub",
            caption = "مقطع منوع كوميدي ولطيف في الطبيعة الساحرة 🌟😂 #منوعات #كوميديا #ضحك #طبيعة",
            hashtags = listOf("منوعات", "كوميديا", "ضحك", "طبيعة"),
            soundTitle = "أجواء مرحة",
            videoUrl = "https://media.w3.org/2010/05/bunny/trailer.mp4",
            thumbnailUrl = "https://archive.org/services/img/BigBuckBunny_328",
            durationSec = 33L,
            viewsCount = 39400L,
            likesCount = 6120L,
            commentsCount = 420L,
            sharesCount = 910L,
            bookmarksCount = 1150L
        ),
        DemoVideoTemplate(
            idSuffix = "variety_2",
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
            idSuffix = "variety_3",
            categoryId = "variety",
            creatorUid = "seed_user_variety_hub",
            caption = "لقطات إبداعية وفن بصري قصير لليوميات والأفكار الملهمة 🎨🌟 #منوعات #فن #تصوير #يومي",
            hashtags = listOf("منوعات", "فن", "تصوير", "يومي"),
            soundTitle = "إلهام يومي",
            videoUrl = "https://download.samplelib.com/mp4/sample-5s.mp4",
            thumbnailUrl = "",
            durationSec = 5L,
            viewsCount = 7200L,
            likesCount = 830L,
            commentsCount = 52L,
            sharesCount = 96L,
            bookmarksCount = 210L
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
        videosPerCategory: Int = 3,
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
            .flatMap { (_, list) -> list.take(videosPerCategory.coerceIn(1, 3)) }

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
