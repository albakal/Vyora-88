package com.example.media

import android.content.Context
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
 * 100% Free, Zero-Credit-Card Cloud Audio Library powered by Internet Archive public CC/PD audio catalog.
 * Requires no API key, no billing account, and no card details.
 */
object CloudAudioRepository {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun searchFreeCloudAudio(query: String, limit: Int = 14): Result<List<SoundTrack>> =
        withContext(Dispatchers.IO) {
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
                                    usesCount = doc.downloads.coerceAtLeast(0L)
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
                val targetFile = File(cacheDir, "track_$key.mp3")
                if (targetFile.exists() && targetFile.length() > 4096L) {
                    return@runCatching targetFile
                }
                val tmpFile = File(cacheDir, "track_${key}.tmp")
                val req = Request.Builder()
                    .url(cleanUrl)
                    .header("User-Agent", "VYORA-Android/1.0")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Audio download failed (HTTP ${resp.code})")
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
        val candidates = ArrayList<Triple<String, Long, Long>>() // name, sizeBytes, durationSec
        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            val name = f.optString("name").trim()
            if (!name.endsWith(".mp3", ignoreCase = true)) continue
            val sizeBytes = f.optString("size").toLongOrNull() ?: f.optLong("size", 0L)
            if (sizeBytes > 18L * 1024L * 1024L) continue // keep light & fast for short video mixing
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
