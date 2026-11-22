package com.example.media

import android.content.Context
import com.example.R
import com.example.data.model.SoundTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class CloudSongCategory(
    val id: String,
    val genreTag: String,
    val labelResId: Int
) {
    ALL("all", "Trending", R.string.audio_cat_all),
    EGYPTIAN("egyptian", "Egyptian", R.string.audio_cat_egyptian),
    ARABIC("arabic", "Arabic", R.string.audio_cat_arabic),
    FOREIGN("foreign", "Foreign", R.string.audio_cat_foreign),
    SUPPLICATIONS("supplications", "Supplications", R.string.audio_cat_supplications);

    fun matchesGenre(rawGenre: String): Boolean {
        if (this == ALL) return true
        val g = rawGenre.trim().lowercase()
        return when (this) {
            ALL -> true
            EGYPTIAN -> g.contains("egypt") || g.contains("مصر") || g.contains("شعبي") || g.contains("مهرجان")
            ARABIC -> g.contains("arab") || g.contains("عرب") || g.contains("خليج") || g.contains("طرب")
            FOREIGN -> g.contains("foreign") || g.contains("pop") || g.contains("hip") ||
                g.contains("global") || g.contains("أجنب") || g.contains("انجليز") || g.contains("english")
            SUPPLICATIONS -> g.contains("supplic") || g.contains("dua") || g.contains("islamic") ||
                g.contains("nasheed") || g.contains("quran") || g.contains("دعاء") ||
                g.contains("أدعية") || g.contains("ادعيه") || g.contains("دين") || g.contains("ابتهال")
        }
    }
}

data class ArchiveAudioDoc(
    val identifier: String,
    val title: String,
    val creator: String,
    val downloads: Long
)

data class ArchiveResolvedMp3(
    val fileName: String,
    val downloadUrl: String,
    val durationSec: Long
)

/**
 * 100% Free, Zero-Credit-Card, No-API-Key Cloud Trending Music & Supplications Library:
 * 1. Deezer Public Editorial Charts & Search API (Egypt Top Chart / Global Chart / Arabic / Dua).
 * 2. Apple iTunes Public Search API (country=eg / us, instant HTTPS AAC/M4A previews).
 * 3. Audius Public Discovery API (/v1/tracks/trending & /v1/tracks/search).
 * 4. Internet Archive Open Public Audio Catalog (especially rich for Islamic supplications / أدعية).
 */
object CloudAudioRepository {

    private const val AUDIUS_DISCOVERY_BASE = "https://discoveryprovider.audius.co"
    private const val DEEZER_API_BASE = "https://api.deezer.com"
    private const val ITUNES_API_BASE = "https://itunes.apple.com"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(18, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun fetchTrendingCloudAudio(
        query: String = "",
        category: CloudSongCategory = CloudSongCategory.ALL,
        limit: Int = 20
    ): Result<List<SoundTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim()
            val safeLimit = limit.coerceIn(4, 24)

            if (cleanQuery.isNotBlank()) {
                return@runCatching fetchForQuery(cleanQuery, category, safeLimit)
            }

            coroutineScope {
                when (category) {
                    CloudSongCategory.EGYPTIAN -> {
                        val deezerChart = async {
                            fetchDeezerChart(81, CloudSongCategory.EGYPTIAN.genreTag, 14)
                        }
                        val deezerSearch = async {
                            fetchDeezerSearch("اغاني مصرية ترند", CloudSongCategory.EGYPTIAN.genreTag, 10)
                        }
                        val itunesEg = async {
                            fetchItunesSearch("عمرو دياب تامر حسني ويجز", "eg", CloudSongCategory.EGYPTIAN.genreTag, 10)
                        }
                        mergeDistinct(deezerChart.await(), itunesEg.await(), deezerSearch.await())
                            .take(safeLimit)
                    }
                    CloudSongCategory.ARABIC -> {
                        val deezerChart = async {
                            fetchDeezerChart(16, CloudSongCategory.ARABIC.genreTag, 12)
                        }
                        val deezerArabic = async {
                            fetchDeezerSearch("اغاني عربية ترند", CloudSongCategory.ARABIC.genreTag, 12)
                        }
                        val itunesAr = async {
                            fetchItunesSearch("arabic trending hits", "eg", CloudSongCategory.ARABIC.genreTag, 10)
                        }
                        mergeDistinct(deezerArabic.await(), itunesAr.await(), deezerChart.await())
                            .take(safeLimit)
                    }
                    CloudSongCategory.FOREIGN -> {
                        val deezerGlobal = async {
                            fetchDeezerChart(0, CloudSongCategory.FOREIGN.genreTag, 12)
                        }
                        val audiusTrend = async {
                            fetchAudiusTrending(CloudSongCategory.FOREIGN.genreTag, 10)
                        }
                        val itunesGlobal = async {
                            fetchItunesSearch("top trending pop hits", "us", CloudSongCategory.FOREIGN.genreTag, 10)
                        }
                        mergeDistinct(deezerGlobal.await(), audiusTrend.await(), itunesGlobal.await())
                            .take(safeLimit)
                    }
                    CloudSongCategory.SUPPLICATIONS -> {
                        val itunesDua = async {
                            fetchItunesSearch("دعاء ادعية اسلامية العفاسي", "eg", CloudSongCategory.SUPPLICATIONS.genreTag, 12)
                        }
                        val deezerDua = async {
                            fetchDeezerSearch("أدعية دينية إسلامية", CloudSongCategory.SUPPLICATIONS.genreTag, 10)
                        }
                        val archiveDua = async {
                            searchFreeCloudAudio(
                                query = "dua OR supplication OR دعاء OR ادعية",
                                limit = 8,
                                categoryLabel = CloudSongCategory.SUPPLICATIONS.genreTag
                            ).getOrDefault(emptyList())
                        }
                        mergeDistinct(itunesDua.await(), deezerDua.await(), archiveDua.await())
                            .take(safeLimit)
                    }
                    CloudSongCategory.ALL -> {
                        val eg = async { fetchDeezerChart(81, CloudSongCategory.EGYPTIAN.genreTag, 7) }
                        val ar = async { fetchDeezerSearch("اغاني عربية ترند", CloudSongCategory.ARABIC.genreTag, 6) }
                        val fg = async { fetchDeezerChart(0, CloudSongCategory.FOREIGN.genreTag, 6) }
                        val dua = async {
                            fetchItunesSearch("دعاء العفاسي النقشبندي", "eg", CloudSongCategory.SUPPLICATIONS.genreTag, 5)
                        }
                        val audius = async { fetchAudiusTrending(CloudSongCategory.FOREIGN.genreTag, 5) }
                        interleaveLists(
                            listOf(eg.await(), ar.await(), fg.await(), dua.await(), audius.await())
                        ).distinctBy { it.id }.take(safeLimit)
                    }
                }
            }
        }
    }

    private suspend fun fetchForQuery(
        cleanQuery: String,
        category: CloudSongCategory,
        limit: Int
    ): List<SoundTrack> = coroutineScope {
        val catLabel = if (category == CloudSongCategory.ALL) "Trending" else category.genreTag
        val effectiveQuery = when (category) {
            CloudSongCategory.SUPPLICATIONS -> "$cleanQuery دعاء"
            CloudSongCategory.EGYPTIAN -> "$cleanQuery مصر"
            else -> cleanQuery
        }
        val country = if (category == CloudSongCategory.FOREIGN) "us" else "eg"
        val deezer = async { fetchDeezerSearch(effectiveQuery, catLabel, 10) }
        val itunes = async { fetchItunesSearch(effectiveQuery, country, catLabel, 10) }
        val audius = async { fetchAudiusSearch(cleanQuery, catLabel, 8) }
        val merged = mergeDistinct(deezer.await(), itunes.await(), audius.await())
        if (merged.size >= 4) {
            merged.take(limit)
        } else {
            val archive = searchFreeCloudAudio(cleanQuery, 8, catLabel).getOrDefault(emptyList())
            mergeDistinct(merged, archive).take(limit)
        }
    }

    private fun fetchDeezerChart(chartId: Int, categoryLabel: String, limit: Int): List<SoundTrack> =
        runCatching {
            val url = "$DEEZER_API_BASE/chart/$chartId/tracks?limit=${limit.coerceIn(1, 25)}"
            parseDeezerTracksJson(fetchText(url), categoryLabel)
        }.getOrDefault(emptyList())

    private fun fetchDeezerSearch(query: String, categoryLabel: String, limit: Int): List<SoundTrack> =
        runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val url = "$DEEZER_API_BASE/search?q=$enc&limit=${limit.coerceIn(1, 25)}"
            parseDeezerTracksJson(fetchText(url), categoryLabel)
        }.getOrDefault(emptyList())

    private fun fetchItunesSearch(
        term: String,
        country: String,
        categoryLabel: String,
        limit: Int
    ): List<SoundTrack> = runCatching {
        val enc = URLEncoder.encode(term, "UTF-8")
        val url = "$ITUNES_API_BASE/search?term=$enc&media=music&entity=song&country=$country&limit=${limit.coerceIn(1, 25)}"
        parseItunesTracksJson(fetchText(url), categoryLabel)
    }.getOrDefault(emptyList())

    private fun fetchAudiusTrending(categoryLabel: String, limit: Int): List<SoundTrack> =
        runCatching {
            val url = "$AUDIUS_DISCOVERY_BASE/v1/tracks/trending?app_name=VYORA&limit=${limit.coerceIn(1, 20)}"
            parseAudiusTrendingJson(fetchText(url), categoryLabel)
        }.getOrDefault(emptyList())

    private fun fetchAudiusSearch(query: String, categoryLabel: String, limit: Int): List<SoundTrack> =
        runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val url = "$AUDIUS_DISCOVERY_BASE/v1/tracks/search?query=$enc&app_name=VYORA&limit=${limit.coerceIn(1, 20)}"
            parseAudiusTrendingJson(fetchText(url), categoryLabel)
        }.getOrDefault(emptyList())

    fun parseDeezerTracksJson(json: String, categoryLabel: String = "Trending"): List<SoundTrack> {
        val root = JSONObject(json)
        val data = root.optJSONArray("data") ?: return emptyList()
        val result = ArrayList<SoundTrack>(data.length())
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val trackId = item.optLong("id", 0L)
            if (trackId <= 0L) continue
            val preview = item.optString("preview").trim()
            if (!preview.startsWith("https://")) continue
            val title = item.optString("title_short").trim()
                .ifBlank { item.optString("title").trim() }
            if (title.isEmpty()) continue
            val artist = item.optJSONObject("artist")?.optString("name")?.trim()
                ?.takeIf { it.isNotEmpty() } ?: "Trending Artist"
            val album = item.optJSONObject("album")
            val coverUrl = album?.optString("cover_medium")?.trim()
                ?.ifBlank { album.optString("cover").trim() }.orEmpty()
            val rank = item.optLong("rank", 0L).coerceAtLeast(0L)
            result.add(
                SoundTrack(
                    id = "dz_$trackId",
                    title = title.take(150),
                    artist = artist.take(120),
                    audioUrl = preview,
                    coverUrl = coverUrl.take(2000),
                    durationSec = 30L,
                    isLicensed = true,
                    creatorId = "deezer_cloud",
                    usesCount = rank,
                    category = categoryLabel
                )
            )
        }
        return result
    }

    fun parseItunesTracksJson(json: String, categoryLabel: String = "Trending"): List<SoundTrack> {
        val root = JSONObject(json)
        val results = root.optJSONArray("results") ?: return emptyList()
        val list = ArrayList<SoundTrack>(results.length())
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val trackId = item.optLong("trackId", 0L)
            if (trackId <= 0L) continue
            val preview = item.optString("previewUrl").trim()
            if (!preview.startsWith("https://")) continue
            val title = item.optString("trackName").trim()
            if (title.isEmpty()) continue
            val artist = item.optString("artistName").trim().ifBlank { "Trending Artist" }
            val coverUrl = item.optString("artworkUrl100").trim()
            val millis = item.optLong("trackTimeMillis", 30_000L)
            val dur = (millis / 1000L).coerceIn(15L, 30L)
            list.add(
                SoundTrack(
                    id = "it_$trackId",
                    title = title.take(150),
                    artist = artist.take(120),
                    audioUrl = preview,
                    coverUrl = coverUrl.take(2000),
                    durationSec = dur,
                    isLicensed = true,
                    creatorId = "itunes_cloud",
                    usesCount = 0L,
                    category = categoryLabel
                )
            )
        }
        return list
    }

    fun parseAudiusTrendingJson(json: String, categoryLabel: String = "Foreign"): List<SoundTrack> {
        val root = JSONObject(json)
        val data = root.optJSONArray("data") ?: return emptyList()
        val result = ArrayList<SoundTrack>(data.length())
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val trackId = item.optString("id").trim()
            if (trackId.isEmpty()) continue
            val isStreamable = item.optBoolean("is_streamable", true)
            if (!isStreamable) continue
            val title = item.optString("title").trim()
            if (title.isEmpty()) continue
            val userObj = item.optJSONObject("user")
            val artist = userObj?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }
                ?: userObj?.optString("handle")?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Trending Artist"
            val artworkObj = item.optJSONObject("artwork")
            val coverUrl = artworkObj?.optString("150x150")?.trim().orEmpty()
            val duration = item.optLong("duration", 30L).coerceIn(5L, 600L)
            val playCount = item.optLong("play_count", 0L).coerceAtLeast(0L)
            result.add(
                SoundTrack(
                    id = "audius_$trackId",
                    title = title.take(150),
                    artist = artist.take(120),
                    audioUrl = "$AUDIUS_DISCOVERY_BASE/v1/tracks/$trackId/stream?app_name=VYORA",
                    coverUrl = coverUrl.take(2000),
                    durationSec = duration,
                    isLicensed = true,
                    creatorId = "audius_trending",
                    usesCount = playCount,
                    category = categoryLabel
                )
            )
        }
        return result
    }

    suspend fun searchFreeCloudAudio(
        query: String,
        limit: Int = 14,
        categoryLabel: String = "Archive"
    ): Result<List<SoundTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim()
            val baseFilter = "mediatype:audio AND (licenseurl:*creativecommons* OR licenseurl:*publicdomain*) AND format:MP3"
            val qExpr = if (cleanQuery.isBlank()) {
                "$baseFilter AND (subject:music OR subject:instrumental OR subject:beat OR subject:ambient)"
            } else {
                "$baseFilter AND (title:($cleanQuery) OR creator:($cleanQuery) OR subject:($cleanQuery))"
            }
            val encodedQ = URLEncoder.encode(qExpr, "UTF-8")
            val searchUrl =
                "https://archive.org/advancedsearch.php?q=$encodedQ" +
                    "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=creator&fl%5B%5D=downloads" +
                    "&sort%5B%5D=downloads+desc&rows=${limit.coerceIn(1, 20)}&page=1&output=json"

            val searchJson = fetchText(searchUrl)
            val docs = parseArchiveSearchJson(searchJson)

            val sem = Semaphore(4)
            coroutineScope {
                docs.map { doc ->
                    async {
                        sem.withPermit {
                            val metaJson = runCatching {
                                fetchText("https://archive.org/metadata/${URLEncoder.encode(doc.identifier, "UTF-8")}/files")
                            }.getOrNull() ?: return@withPermit null
                            val mp3 = parseArchiveBestMp3(doc.identifier, metaJson) ?: return@withPermit null
                            SoundTrack(
                                id = "ia_${doc.identifier}",
                                title = doc.title.ifBlank { doc.identifier }.take(120),
                                artist = doc.creator.ifBlank { "Archive.org CC Audio" }.take(90),
                                audioUrl = mp3.downloadUrl,
                                durationSec = mp3.durationSec.coerceIn(10L, 300L),
                                isLicensed = true,
                                creatorId = "archive_org",
                                usesCount = doc.downloads.coerceAtLeast(0L),
                                category = categoryLabel
                            )
                        }
                    }
                }.awaitAll().filterNotNull()
            }
        }
    }

    suspend fun downloadAudioToCache(context: Context, audioUrl: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUrl = audioUrl.trim()
                require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                    "Unsupported audio URL"
                }
                val cacheDir = File(context.applicationContext.cacheDir, "vyora_audio_cache").apply { mkdirs() }
                val key = sha256(cleanUrl).take(24)
                val urlExt = when {
                    cleanUrl.contains(".m4a", ignoreCase = true) || cleanUrl.contains(".mp4", ignoreCase = true) -> "m4a"
                    else -> "mp3"
                }
                val existingM4a = File(cacheDir, "track_$key.m4a")
                val existingMp3 = File(cacheDir, "track_$key.mp3")
                if (existingM4a.exists() && existingM4a.length() > 4096L) return@runCatching existingM4a
                if (existingMp3.exists() && existingMp3.length() > 4096L) return@runCatching existingMp3

                val tmpFile = File(cacheDir, "track_${key}.tmp")
                var resolvedExt = urlExt
                val req = Request.Builder()
                    .url(cleanUrl)
                    .header("User-Agent", "VYORA-Android/1.0")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Audio download failed (HTTP ${resp.code})")
                    }
                    val contentType = resp.header("Content-Type").orEmpty().lowercase()
                    if (contentType.contains("mp4") || contentType.contains("m4a") || contentType.contains("aac")) {
                        resolvedExt = "m4a"
                    } else if (contentType.contains("mpeg") || contentType.contains("mp3")) {
                        resolvedExt = "mp3"
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty audio stream")
                    body.byteStream().use { input ->
                        FileOutputStream(tmpFile).use { out ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                            }
                            out.flush()
                        }
                    }
                }
                if (tmpFile.length() < 1024L) {
                    tmpFile.delete()
                    throw IllegalStateException("Downloaded audio file is empty")
                }
                val targetFile = File(cacheDir, "track_${key}.$resolvedExt")
                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                targetFile
            }
        }

    fun parseArchiveSearchJson(json: String): List<ArchiveAudioDoc> {
        val root = JSONObject(json)
        val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        val result = ArrayList<ArchiveAudioDoc>(docs.length())
        for (i in 0 until docs.length()) {
            val item = docs.optJSONObject(i) ?: continue
            val id = item.optString("identifier").trim()
            if (id.isEmpty()) continue
            val rawTitle = item.opt("title")
            val title = when (rawTitle) {
                is org.json.JSONArray -> rawTitle.optString(0).trim()
                else -> item.optString("title").trim()
            }
            val rawCreator = item.opt("creator")
            val creator = when (rawCreator) {
                is org.json.JSONArray -> rawCreator.optString(0).trim()
                else -> item.optString("creator").trim()
            }
            val downloads = item.optLong("downloads", 0L)
            result.add(ArchiveAudioDoc(identifier = id, title = title, creator = creator, downloads = downloads))
        }
        return result
    }

    fun parseArchiveBestMp3(identifier: String, metadataJson: String): ArchiveResolvedMp3? {
        val root = JSONObject(metadataJson)
        val files = root.optJSONArray("result") ?: root.optJSONArray("files") ?: return null
        val candidates = ArrayList<Triple<String, Long, Long>>()
        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            val name = f.optString("name").trim()
            if (!name.endsWith(".mp3", ignoreCase = true)) continue
            val sizeBytes = f.optString("size").toLongOrNull() ?: f.optLong("size", 0L)
            if (sizeBytes > 18L * 1024L * 1024L) continue
            val rawLength = f.optString("length").trim()
            val durationSec = parseDurationSeconds(rawLength)
            if (durationSec in 5L..420L || rawLength.isEmpty()) {
                candidates.add(Triple(name, sizeBytes, if (durationSec > 0L) durationSec else 30L))
            }
        }
        val best = candidates.minByOrNull { (_, size, _) -> if (size > 0L) size else Long.MAX_VALUE }
            ?: return null
        val encodedPath = best.first.split("/").joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
        val downloadUrl = "https://archive.org/download/${URLEncoder.encode(identifier, "UTF-8")}/$encodedPath"
        return ArchiveResolvedMp3(
            fileName = best.first,
            downloadUrl = downloadUrl,
            durationSec = best.third
        )
    }

    internal fun parseDurationSeconds(raw: String): Long {
        val clean = raw.trim()
        if (clean.isEmpty()) return 0L
        clean.toDoubleOrNull()?.let { return it.toLong().coerceAtLeast(0L) }
        val parts = clean.split(":").mapNotNull { it.toDoubleOrNull()?.toLong() }
        return when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> 0L
        }
    }

    private fun mergeDistinct(vararg lists: List<SoundTrack>): List<SoundTrack> =
        lists.asList().flatten().distinctBy { it.id }

    private fun interleaveLists(lists: List<List<SoundTrack>>): List<SoundTrack> {
        val out = mutableListOf<SoundTrack>()
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in lists) {
                if (i < list.size) out.add(list[i])
            }
        }
        return out
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "VYORA-Android/1.0")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            return resp.body?.string().orEmpty()
        }
    }

    private fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}

