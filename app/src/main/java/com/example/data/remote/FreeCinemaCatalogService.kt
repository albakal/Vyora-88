package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LicensedMovieItem(
    val id: String,
    val title: String,
    val description: String,
    val posterUrl: String,
    val mediaUrl: String,
    val durationSec: Long,
    val licenseAttribution: String,
    val year: String = "",
    val mediaKind: String = "movie" // "movie" or "series"
)

class FreeCinemaCatalogService(
    private val httpClient: OkHttpClient = defaultClient()
) {
    fun curatedCatalog(): List<LicensedMovieItem> = CURATED_PUBLIC_MOVIES

    suspend fun searchPublicDomainMovies(
        query: String,
        mediaKindFilter: String? = null
    ): Result<List<LicensedMovieItem>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val kindFilteredLocal = CURATED_PUBLIC_MOVIES.filter { item ->
            mediaKindFilter.isNullOrBlank() || mediaKindFilter == "all" || item.mediaKind == mediaKindFilter
        }
        val localMatches = if (cleanQuery.isBlank()) {
            kindFilteredLocal
        } else {
            kindFilteredLocal.filter {
                it.title.contains(cleanQuery, ignoreCase = true) ||
                    it.description.contains(cleanQuery, ignoreCase = true) ||
                    it.year.contains(cleanQuery, ignoreCase = true)
            }
        }
        if (cleanQuery.isBlank()) {
            return@withContext Result.success(kindFilteredLocal)
        }
        runCatching {
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            val searchUrl =
                "https://archive.org/advancedsearch.php?q=(mediatype:movies+AND+($encoded)+AND+(format:h.264+OR+format:MPEG4))&fl[]=identifier,title,description,year,licenseurl&sort[]=downloads+desc&rows=8&page=1&output=json"
            val req = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "VYORA-TV/1.5 (Android)")
                .get()
                .build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Archive search HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val root = JSONObject(body)
            val docs = root.optJSONObject("response")?.optJSONArray("docs")
            val resolved = mutableListOf<LicensedMovieItem>()
            if (docs != null) {
                for (i in 0 until docs.length()) {
                    val doc = docs.optJSONObject(i) ?: continue
                    val identifier = doc.optString("identifier").trim()
                    if (identifier.isBlank()) continue
                    val title = doc.optString("title").trim().ifBlank { identifier }
                    val desc = doc.optString("description").replace(Regex("<[^>]+>"), " ").trim().take(360)
                    val year = doc.optString("year").trim()
                    val license = doc.optString("licenseurl").trim()
                        .ifBlank { "Public Domain / Internet Archive Open Library" }
                    val meta = fetchArchiveMp4Details(identifier)
                    if (meta != null && meta.first.startsWith("https://")) {
                        val guessedKind = if (
                            title.contains("episode", ignoreCase = true) ||
                            title.contains("season", ignoreCase = true) ||
                            title.contains("series", ignoreCase = true)
                        ) "series" else "movie"
                        resolved.add(
                            LicensedMovieItem(
                                id = "ia_$identifier",
                                title = title.take(120),
                                description = desc,
                                posterUrl = "https://archive.org/services/img/$identifier",
                                mediaUrl = meta.first,
                                durationSec = meta.second.coerceIn(60L, 28_800L),
                                licenseAttribution = license.take(160),
                                year = year,
                                mediaKind = guessedKind
                            )
                        )
                    }
                    if (resolved.size >= 6) break
                }
            }
            val merged = (resolved + localMatches)
                .filter { mediaKindFilter.isNullOrBlank() || mediaKindFilter == "all" || it.mediaKind == mediaKindFilter }
                .distinctBy { it.mediaUrl }
            merged
        }.recover {
            localMatches
        }
    }

    private fun fetchArchiveMp4Details(identifier: String): Pair<String, Long>? {
        return runCatching {
            val metaUrl = "https://archive.org/metadata/$identifier/files"
            val req = Request.Builder()
                .url(metaUrl)
                .header("User-Agent", "VYORA-TV/1.5 (Android)")
                .get()
                .build()
            val raw = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string().orEmpty()
            }
            val arr = JSONObject(raw).optJSONArray("result") ?: return@runCatching null
            val candidates = mutableListOf<Triple<String, Long, Long>>()
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                val name = f.optString("name").trim()
                val format = f.optString("format").trim()
                if (name.endsWith(".mp4", ignoreCase = true) &&
                    (format.contains("MPEG4", ignoreCase = true) ||
                        format.contains("h.264", ignoreCase = true) ||
                        format.isBlank())
                ) {
                    val encodedName = name.split("/").joinToString("/") { part ->
                        URLEncoder.encode(part, "UTF-8").replace("+", "%20")
                    }
                    val url = "https://archive.org/download/$identifier/$encodedName"
                    val lenSec = f.optString("length").toDoubleOrNull()?.toLong()?.coerceAtLeast(60L) ?: 3600L
                    val sizeBytes = f.optString("size").toLongOrNull() ?: 50_000_000L
                    val score = if (name.contains("512kb", ignoreCase = true)) 0L else sizeBytes
                    candidates.add(Triple(url, lenSec, score))
                }
            }
            candidates.minByOrNull { it.third }?.let { it.first to it.second }
        }.getOrNull()
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        fun resolveWorkingMediaUrl(rawUrl: String, titleHint: String = ""): String {
            val clean = rawUrl.trim()
            if (clean.isBlank()) return ""
            val legacyBrokenMap = mapOf(
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4" to
                    "https://archive.org/download/Sintel/sintel-2048-stereo_512kb.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4" to
                    "https://archive.org/download/Tears-of-Steel/tears_of_steel_1080p.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4" to
                    "https://archive.org/download/BigBuckBunny_328/BigBuckBunny_512kb.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4" to
                    "https://archive.org/download/ElephantsDream/ed_1024_512kb.mp4",
                "https://archive.org/download/night_of_the_living_dead/night_of_the_living_dead_512kb.mp4" to
                    "https://archive.org/download/TheLittleShopOfHorrors1960/The-Little-Shop-of-Horrors_512kb.mp4",
                "https://archive.org/download/Charade1963/Charade1963_512kb.mp4" to
                    "https://archive.org/download/la35ca-Cinema_35_-_Charade_1963/Cinema_35_-_Charade_1963.mp4"
            )
            legacyBrokenMap[clean]?.let { return it }
            if (clean.contains("commondatastorage.googleapis.com/gtv-videos-bucket/sample", ignoreCase = true)) {
                val hint = titleHint.lowercase()
                return when {
                    "sintel" in hint -> "https://archive.org/download/Sintel/sintel-2048-stereo_512kb.mp4"
                    "tears" in hint -> "https://archive.org/download/Tears-of-Steel/tears_of_steel_1080p.mp4"
                    "elephant" in hint -> "https://archive.org/download/ElephantsDream/ed_1024_512kb.mp4"
                    else -> "https://archive.org/download/BigBuckBunny_328/BigBuckBunny_512kb.mp4"
                }
            }
            return clean
        }

        fun resolveWorkingPosterUrl(rawUrl: String): String {
            val clean = rawUrl.trim()
            if (clean.isBlank()) return ""
            return when {
                clean.contains("Sintel_poster.jpg", ignoreCase = true) ->
                    "https://archive.org/services/img/Sintel"
                clean.contains("Tears_of_Steel_poster.jpg", ignoreCase = true) ->
                    "https://archive.org/services/img/Tears-of-Steel"
                clean.contains("Big_buck_bunny_poster_big.jpg", ignoreCase = true) ->
                    "https://archive.org/services/img/BigBuckBunny_328"
                clean.contains("Elephants_Dream", ignoreCase = true) && clean.contains("wikimedia", ignoreCase = true) ->
                    "https://archive.org/services/img/ElephantsDream"
                clean.endsWith("services/img/Charade1963", ignoreCase = true) ->
                    "https://archive.org/services/img/la35ca-Cinema_35_-_Charade_1963"
                clean.endsWith("services/img/night_of_the_living_dead", ignoreCase = true) ->
                    "https://archive.org/services/img/TheLittleShopOfHorrors1960"
                else -> clean
            }
        }

        val CURATED_PUBLIC_MOVIES: List<LicensedMovieItem> = listOf(
            LicensedMovieItem(
                id = "pd_sintel",
                title = "Sintel (Blender Open Movie)",
                description = "فيلم فانتازيا ومغامرة عالمي مرخص مجاناً من Blender Foundation بجودة واضحة ومستقرة.",
                posterUrl = "https://archive.org/services/img/Sintel",
                mediaUrl = "https://archive.org/download/Sintel/sintel-2048-stereo_512kb.mp4",
                durationSec = 888L,
                licenseAttribution = "Creative Commons Attribution 3.0 — Blender Foundation",
                year = "2010",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_tears_of_steel",
                title = "Tears of Steel (Sci-Fi Action)",
                description = "فيلم خيال علمي وأكشن مفتوح المصدر من إنتاج Blender Institute بجودة HD.",
                posterUrl = "https://archive.org/services/img/Tears-of-Steel",
                mediaUrl = "https://archive.org/download/Tears-of-Steel/tears_of_steel_1080p.mp4",
                durationSec = 734L,
                licenseAttribution = "Creative Commons Attribution 3.0 — Blender Foundation",
                year = "2012",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_big_buck_bunny",
                title = "Big Buck Bunny (Animation)",
                description = "فيلم رسوم متحركة عائلي مجاني ومفتوح المصدر من Blender Foundation.",
                posterUrl = "https://archive.org/services/img/BigBuckBunny_328",
                mediaUrl = "https://archive.org/download/BigBuckBunny_328/BigBuckBunny_512kb.mp4",
                durationSec = 596L,
                licenseAttribution = "Creative Commons Attribution 3.0 — Blender Foundation",
                year = "2008",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_elephants_dream",
                title = "Elephants Dream (Open Cinema)",
                description = "أول فيلم قصير مفتوح المصدر بالكامل من إنتاج Orange Open Movie Project.",
                posterUrl = "https://archive.org/services/img/ElephantsDream",
                mediaUrl = "https://archive.org/download/ElephantsDream/ed_1024_512kb.mp4",
                durationSec = 653L,
                licenseAttribution = "Creative Commons Attribution 2.5 — Orange Open Movie",
                year = "2006",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_charade",
                title = "Charade (1963 Mystery Thriller)",
                description = "فيلم غموض وتشويق كلاسيكي شهير (Public Domain) من بطولة أودري هيبورن وكاري غرانت.",
                posterUrl = "https://archive.org/services/img/la35ca-Cinema_35_-_Charade_1963",
                mediaUrl = "https://archive.org/download/la35ca-Cinema_35_-_Charade_1963/Cinema_35_-_Charade_1963.mp4",
                durationSec = 7590L,
                licenseAttribution = "Public Domain — Internet Archive",
                year = "1963",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_the_general",
                title = "The General (1926 Buster Keaton)",
                description = "تحفة الكوميديا والأكشن الكلاسيكية الصامتة من بطولة باستر كيتون (Public Domain).",
                posterUrl = "https://archive.org/services/img/The_General_Buster_Keaton",
                mediaUrl = "https://archive.org/download/The_General_Buster_Keaton/The_General_512kb.mp4",
                durationSec = 4724L,
                licenseAttribution = "Public Domain — Internet Archive",
                year = "1926",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_his_girl_friday",
                title = "His Girl Friday (1940 Comedy Drama)",
                description = "فيلم دراما وكوميديا صحفية كلاسيكي حائز على تصنيف التراث السينمائي (Public Domain).",
                posterUrl = "https://archive.org/services/img/his_girl_friday",
                mediaUrl = "https://archive.org/download/his_girl_friday/his_girl_friday_512kb.mp4",
                durationSec = 5504L,
                licenseAttribution = "Public Domain — Internet Archive",
                year = "1940",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_scarlet_street",
                title = "Scarlet Street (1945 Classic Noir)",
                description = "فيلم نوار وتشويق كلاسيكي من إخراج فريتز لانغ (Public Domain).",
                posterUrl = "https://archive.org/services/img/ScarletStreet",
                mediaUrl = "https://archive.org/download/ScarletStreet/Scarlet_Street_512kb.mp4",
                durationSec = 6086L,
                licenseAttribution = "Public Domain — Internet Archive",
                year = "1945",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_little_shop_horrors",
                title = "The Little Shop of Horrors (1960)",
                description = "فيلم كوميديا سوداء كلاسيكي مرخص للمشاهدة المجانية العامة (Public Domain).",
                posterUrl = "https://archive.org/services/img/TheLittleShopOfHorrors1960",
                mediaUrl = "https://archive.org/download/TheLittleShopOfHorrors1960/The-Little-Shop-of-Horrors_512kb.mp4",
                durationSec = 4353L,
                licenseAttribution = "Public Domain — Internet Archive",
                year = "1960",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_nosferatu",
                title = "Nosferatu (1922 Silent Classic)",
                description = "النسخة الكلاسيكية التاريخية للسينما الصامتة المفتوحة المصدر (Public Domain).",
                posterUrl = "https://archive.org/services/img/Nosferatu_DVD_quality",
                mediaUrl = "https://archive.org/download/Nosferatu_DVD_quality/nosferatu-1of5_512kb.mp4",
                durationSec = 1190L,
                licenseAttribution = "Public Domain — Internet Archive",
                year = "1922",
                mediaKind = "movie"
            ),
            LicensedMovieItem(
                id = "pd_series_sherlock_holmes",
                title = "Sherlock Holmes — The Shy Ballerina (Series)",
                description = "حلقة من المسلسل البوليسي الكلاسيكي شيرلوك هولمز 1954 (Public Domain Series).",
                posterUrl = "https://archive.org/services/img/SherlockHolmes-TheCaseoftheShyBallerina",
                mediaUrl = "https://archive.org/download/SherlockHolmes-TheCaseoftheShyBallerina/TheCaseoftheShyBallerina_512kb.mp4",
                durationSec = 1564L,
                licenseAttribution = "Public Domain — Internet Archive Classic TV",
                year = "1954",
                mediaKind = "series"
            ),
            LicensedMovieItem(
                id = "pd_series_beverly_hillbillies",
                title = "The Beverly Hillbillies — S02E18 (Series)",
                description = "حلقة كلاسيكية من المسلسل الكوميدي العائلي الشهير (Public Domain TV).",
                posterUrl = "https://archive.org/services/img/bevhill-s01e01-36",
                mediaUrl = "https://archive.org/download/bevhill-s01e01-36/s02e18_Lafe_Lingers_On.mp4",
                durationSec = 1471L,
                licenseAttribution = "Public Domain — Internet Archive Classic TV",
                year = "1963",
                mediaKind = "series"
            ),
            LicensedMovieItem(
                id = "pd_series_three_stooges",
                title = "The Three Stooges — Malice in the Palace (Series)",
                description = "حلقة كوميدية كلاسيكية من سلسلة ذا ثري ستوجز (Public Domain Series).",
                posterUrl = "https://archive.org/services/img/3stooges",
                mediaUrl = "https://archive.org/download/3stooges/3stooges_NewMalice1_512kb.mp4",
                durationSec = 939L,
                licenseAttribution = "Public Domain — Internet Archive Classic TV",
                year = "1949",
                mediaKind = "series"
            ),
            LicensedMovieItem(
                id = "pd_series_popeye_sindbad",
                title = "Popeye Meets Sindbad the Sailor (Animated Series)",
                description = "حلقة أنيميشن كلاسيكية مدبلجة ومفتوحة التوزيع لجميع الأعمار (Public Domain).",
                posterUrl = "https://archive.org/services/img/Popeye_meetsSinbadtheSailor",
                mediaUrl = "https://archive.org/download/Popeye_meetsSinbadtheSailor/Popeye_meetsSinbadtheSailor_512kb.mp4",
                durationSec = 966L,
                licenseAttribution = "Public Domain — Internet Archive Animation",
                year = "1936",
                mediaKind = "series"
            )
        )
    }
}
