package com.example.data.local

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.media.FaceFilterPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class VideoDraft(
    val id: String,
    val userId: String,
    val videoFilePath: String,
    val coverFilePath: String = "",
    val caption: String = "",
    val soundId: String = "",
    val soundTitle: String = "",
    val soundArtist: String = "",
    val soundAudioUrl: String = "",
    val filterName: String = FaceFilterPreset.NONE.name,
    val beautyIntensity: Float = 0.72f,
    val originalVolume: Float = 1.0f,
    val musicVolume: Float = 0.85f,
    val durationSec: Long = 5L,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val duetSourceVideoId: String = "",
    val duetSourceUsername: String = "",
    val duetLayout: String = "",
    val isDuetComposed: Boolean = false
) {
    fun resolvedFilterPreset(): FaceFilterPreset =
        FaceFilterPreset.entries.firstOrNull { it.name == filterName } ?: FaceFilterPreset.NONE
}

object VideoDraftJson {
    fun toJsonArray(drafts: List<VideoDraft>): String {
        val arr = JSONArray()
        drafts.forEach { d ->
            val obj = JSONObject().apply {
                put("id", d.id)
                put("userId", d.userId)
                put("videoFilePath", d.videoFilePath)
                put("coverFilePath", d.coverFilePath)
                put("caption", d.caption)
                put("soundId", d.soundId)
                put("soundTitle", d.soundTitle)
                put("soundArtist", d.soundArtist)
                put("soundAudioUrl", d.soundAudioUrl)
                put("filterName", d.filterName)
                put("beautyIntensity", d.beautyIntensity.toDouble())
                put("originalVolume", d.originalVolume.toDouble())
                put("musicVolume", d.musicVolume.toDouble())
                put("durationSec", d.durationSec)
                put("updatedAtMs", d.updatedAtMs)
                put("duetSourceVideoId", d.duetSourceVideoId)
                put("duetSourceUsername", d.duetSourceUsername)
                put("duetLayout", d.duetLayout)
                put("isDuetComposed", d.isDuetComposed)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun fromJsonArray(raw: String): List<VideoDraft> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        return runCatching {
            val arr = JSONArray(trimmed)
            val result = ArrayList<VideoDraft>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val videoPath = obj.optString("videoFilePath").trim()
                if (id.isBlank() || videoPath.isBlank()) continue
                result.add(
                    VideoDraft(
                        id = id,
                        userId = obj.optString("userId"),
                        videoFilePath = videoPath,
                        coverFilePath = obj.optString("coverFilePath"),
                        caption = obj.optString("caption"),
                        soundId = obj.optString("soundId"),
                        soundTitle = obj.optString("soundTitle"),
                        soundArtist = obj.optString("soundArtist"),
                        soundAudioUrl = obj.optString("soundAudioUrl"),
                        filterName = obj.optString("filterName", FaceFilterPreset.NONE.name),
                        beautyIntensity = obj.optDouble("beautyIntensity", 0.72).toFloat().coerceIn(0.1f, 1.0f),
                        originalVolume = obj.optDouble("originalVolume", 1.0).toFloat().coerceIn(0.0f, 1.0f),
                        musicVolume = obj.optDouble("musicVolume", 0.85).toFloat().coerceIn(0.0f, 1.0f),
                        durationSec = obj.optLong("durationSec", 5L).coerceIn(1L, 300L),
                        updatedAtMs = obj.optLong("updatedAtMs", 0L),
                        duetSourceVideoId = obj.optString("duetSourceVideoId"),
                        duetSourceUsername = obj.optString("duetSourceUsername"),
                        duetLayout = obj.optString("duetLayout"),
                        isDuetComposed = obj.optBoolean("isDuetComposed", false)
                    )
                )
            }
            result.sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }

    fun upsertDraft(existing: List<VideoDraft>, draft: VideoDraft): List<VideoDraft> {
        val withoutCurrent = existing.filterNot { it.id == draft.id }
        return (listOf(draft) + withoutCurrent).sortedByDescending { it.updatedAtMs }
    }

    fun filterForUser(all: List<VideoDraft>, userId: String): List<VideoDraft> =
        all.filter { it.userId == userId || it.userId.isBlank() }.sortedByDescending { it.updatedAtMs }
}

class VideoDraftStore(context: Context) {
    private val appContext = context.applicationContext
    private val rootDir: File
        get() = File(appContext.filesDir, "vyora_drafts").apply { mkdirs() }
    private val indexFile: File
        get() = File(rootDir, "drafts_index.json")

    suspend fun loadDrafts(userId: String): List<VideoDraft> = withContext(Dispatchers.IO) {
        val all = readAllRaw()
        val valid = all.filter { File(it.videoFilePath).exists() }
        if (valid.size != all.size) {
            writeAllRaw(valid)
        }
        VideoDraftJson.filterForUser(valid, userId)
    }

    suspend fun saveDraft(
        existingDraftId: String?,
        userId: String,
        sourceVideoUri: Uri,
        sourceCoverUri: Uri?,
        caption: String,
        soundId: String,
        soundTitle: String,
        soundArtist: String,
        soundAudioUrl: String,
        filterPreset: FaceFilterPreset,
        beautyIntensity: Float,
        originalVolume: Float,
        musicVolume: Float,
        durationSec: Long,
        duetSourceVideoId: String = "",
        duetSourceUsername: String = "",
        duetLayout: String = "",
        isDuetComposed: Boolean = false
    ): Result<VideoDraft> = withContext(Dispatchers.IO) {
        runCatching {
            val draftId = existingDraftId?.takeIf { it.isNotBlank() }
                ?: ("dft_" + UUID.randomUUID().toString().replace("-", "").take(16))
            val draftDir = File(rootDir, draftId).apply { mkdirs() }

            val targetVideoFile = File(draftDir, "video.mp4")
            val existingSourcePath = if (sourceVideoUri.scheme == "file") sourceVideoUri.path else null
            if (existingSourcePath != targetVideoFile.absolutePath) {
                copyUriToFile(sourceVideoUri, targetVideoFile)
            }
            require(targetVideoFile.exists() && targetVideoFile.length() > 0L) {
                "Draft video file could not be saved."
            }

            val existing = readAllRaw()
            val prev = existing.firstOrNull { it.id == draftId }

            val coverPath = if (sourceCoverUri != null) {
                val targetCoverFile = File(draftDir, "cover.jpg")
                val existingCoverPath = if (sourceCoverUri.scheme == "file") sourceCoverUri.path else null
                if (existingCoverPath != targetCoverFile.absolutePath) {
                    copyUriToFile(sourceCoverUri, targetCoverFile)
                }
                if (targetCoverFile.exists() && targetCoverFile.length() > 0L) {
                    targetCoverFile.absolutePath
                } else {
                    prev?.coverFilePath.orEmpty()
                }
            } else {
                ""
            }

            val draft = VideoDraft(
                id = draftId,
                userId = userId,
                videoFilePath = targetVideoFile.absolutePath,
                coverFilePath = coverPath,
                caption = caption.trim().take(500),
                soundId = soundId,
                soundTitle = soundTitle,
                soundArtist = soundArtist,
                soundAudioUrl = soundAudioUrl,
                filterName = filterPreset.name,
                beautyIntensity = beautyIntensity.coerceIn(0.1f, 1.0f),
                originalVolume = originalVolume.coerceIn(0.0f, 1.0f),
                musicVolume = musicVolume.coerceIn(0.0f, 1.0f),
                durationSec = durationSec.coerceIn(1L, 300L),
                updatedAtMs = System.currentTimeMillis(),
                duetSourceVideoId = duetSourceVideoId,
                duetSourceUsername = duetSourceUsername,
                duetLayout = duetLayout,
                isDuetComposed = isDuetComposed
            )

            val updated = VideoDraftJson.upsertDraft(existing, draft)
            writeAllRaw(updated)
            draft
        }.onFailure { err ->
            Log.e(TAG, "Failed to save video draft", err)
        }
    }

    suspend fun deleteDraft(draftId: String): Unit = withContext(Dispatchers.IO) {
        if (draftId.isBlank()) return@withContext
        val all = readAllRaw()
        val remaining = all.filterNot { it.id == draftId }
        writeAllRaw(remaining)
        runCatching {
            File(rootDir, draftId).deleteRecursively()
        }
    }

    private fun copyUriToFile(uri: Uri, destFile: File) {
        val tempFile = File(destFile.parentFile, "${destFile.name}.tmp")
        try {
            val input = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open source media URI")
            input.use { stream ->
                FileOutputStream(tempFile).use { out ->
                    stream.copyTo(out, bufferSize = 32 * 1024)
                    out.flush()
                }
            }
            if (destFile.exists()) {
                destFile.delete()
            }
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            throw e
        }
    }

    @Synchronized
    private fun readAllRaw(): List<VideoDraft> {
        val file = indexFile
        if (!file.exists()) return emptyList()
        return runCatching {
            VideoDraftJson.fromJsonArray(file.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun writeAllRaw(drafts: List<VideoDraft>) {
        val file = indexFile
        val tmp = File(rootDir, "drafts_index.json.tmp")
        tmp.writeText(VideoDraftJson.toJsonArray(drafts), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        private const val TAG = "VideoDraftStore"
    }
}
