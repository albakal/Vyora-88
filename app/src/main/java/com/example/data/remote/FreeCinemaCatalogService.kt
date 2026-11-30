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
    val year: String = ""
)

class FreeCinemaCatalogService(
    private val httpClient: OkHttpClient = defaultClient()
) {
    fun curatedCatalog(): List<LicensedMovieItem> = CURATED_PUBLIC_MOVIES

    suspend fun searchPublicDomainMovies(query: String): Result<List<LicensedMovieItem>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val localMatches = if (cleanQuery.isBlank()) {
            CURATED_PUBLIC_MOVIES
        } else {
            CURATED_PUBLIC_MOVIES.filter {
                it.title.contains(cleanQuery, ignoreCase = true) ||
                    it.description.contains(cleanQuery, ignoreCase = true)
            }
        }
        if (cleanQuery.isBlank()) {
            return@withContext Result.success(CURATED_PUBLIC_MOVIES)
        }
        runCatching {
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            val searchUrl =
                "https://archive.org/advancedsearch.php?q=(mediatype:movies+AND+($encoded)+AND+(format:h.264+OR+format:MPEG4))&fl[]=identifier,title,description,year,licenseurl&sort[]=downloads+desc&rows=8&page=1&output=json"
            val req = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "VYORA-TV/1.0 (Android)")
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
                        resolved.add(
                            LicensedMovieItem(
                                id = "ia_$identifier",
                                title = title.take(120),
                                description = desc,
                                posterUrl = "https://archive.org/services/img/$identifier",
                                mediaUrl = meta.first,
                                durationSec = meta.second.coerceIn(60L, 28_800L),
                                licenseAttribution = license.take(160),
                                year = year
                            )
                        )
                    }
                    if (resolved.size >= 6) break
                }
            }
            val merged = (resolved + localMatches).distinctBy { it.mediaUrl }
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
                .header("User-Agent", "VYORA-TV/1.0 (Android)")
                .get()
                .build()
            val raw = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string().orEmpty()
            }
            val arr = JSONObject(raw).optJSONArray("result") ?: return@runCatching null
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                val name = f.optString("name").trim()
                val format = f.optString("format").trim()
                if (name.endsWith(".mp4", ignoreCase = true) &&
                    (format.contains("MPEG4", ignoreCase = true) || format.contains("h.264", ignoreCase = true) || format.isBlank())
                ) {
                    val encodedName = name.split("/").joinToString("/") { part ->
                        URLEncoder.encode(part, "UTF-8").replace("+", "%20")
                    }
                    val url = "https://archive.org/download/$identifier/$encodedName"
                    val lenSec = f.optString("length").toDoubleOrNull()?.toLong()?.coerceAtLeast(60L) ?: 3600L
                    return@runCatching url to lenSec
                }
            }
            null
        }.getOrNull()
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        val CURATED_PUBLIC_MOVIES: List<LicensedMovieItem> = listOf(
            LicensedMovieItem(
                id = "pd_sintel",
                title = "Sintel (Blender Open Movie)",
                description = "فيلم فانتازيا ومغامرة عالمي مرخص مجاناً من Blender Foundation بجودة HD.",
                posterUrl = "https://upload.wikimedia.org/wikipedia/commons/8/8f/Sintel_poster.jpg",
                mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                durationSec = 888L,
                licenseAttribution = "Creative Commons Attribution 3.0 — Blender Foundation",
                year = "2010"
            ),
            LicensedMovieItem(
                id = "pd_tears_of_steel",
                title = "Tears of Steel (Sci-Fi Action)",
                description = "فيلم خيال علمي وأكشن مفتوح المصدر من إنتاج Blender Institute.",
                posterUrl = "https://upload.wikimedia.org/wikipedia/commons/6/6b/Tears_of_Steel_poster.jpg",
                mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                durationSec = 734L,
                licenseAttribution = "Creative Commons Attribution 3.0 — Blender Foundation",
                year = "2012"
            ),
            LicensedMovieItem(
                id = "pd_big_buck_bunny",
                title = "Big Buck Bunny (Animation)",
                description = "فيلم رسوم متحركة عائلي مجاني ومفتوح المصدر من Blender.",
                posterUrl = "https://upload.wikimedia.org/wikipedia/commons/c/c5/Big_buck_bunny_poster_big.jpg",
                mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                durationSec = 596L,
                licenseAttribution = "Creative Commons Attribution 3.0 — Blender Foundation",
                year = "2008"
            ),
            LicensedMovieItem(
                id = "pd_elephants_dream",
                title = "Elephants Dream (Open Cinema)",
                description = "أول فيلم قصير مفتوح المصدر بالكامل من إنتاج Orange Open Movie Project.",
                posterUrl = "https://upload.wikimedia.org/wikipedia/commons/e/e8/Elephants_Dream_s5_both.jpg",
                mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                durationSec = 653L,
                licenseAttribution = "Creative Commons Attribution 2.5",
                year = "2006"
            ),
            LicensedMovieItem(
                id = "pd_night_living_dead",
                title = "Night of the Living Dead (1968 Classic)",
                description = "كلاسيكية الرعب والدراما الأمريكية الشهيرة (Public Domain).",
                posterUrl = "https://archive.org/services/img/night_of_the_living_dead",
                mediaUrl = "https://archive.org/download/night_of_the_living_dead/night_of_the_living_dead_512kb.mp4",
                durationSec = 5760L,
                licenseAttribution = "Public Domain — Internet Archive",
                year = "1968"
            ),
            LicensedMovieItem(
                id = "pd_charade",
                title = "Charade (1963 Mystery Thriller)",
                description = "فيلم غموض وتشويق كلاسيكي (Public Domain) من بطولة أودري هيبورن وكاري غرانت.",
                posterUrl = "https://archive.org/services/img/Charade1963",
                mediaUrl = "https://archive.org/download/Charade1963/Charade1963_512kb.mp4",
                durationSec = 6780L,
                licenseAttribution = "Public Domain — Internet Archive",
                year = "1963"
            )
        )
    }
}
