package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

private val Context.uploadSessionDataStore by preferencesDataStore(name = "vyora_upload_sessions")

data class PersistedChunkUploadSession(
    val fingerprint: String,
    val sessionId: String,
    val endpointBaseUrl: String,
    val filename: String,
    val mimeType: String,
    val totalBytes: Long,
    val chunkSize: Long,
    val uploadedBytes: Long,
    val nextChunkIndex: Int,
    val category: String,
    val visibility: String,
    val ownerId: String,
    val updatedAtMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("fingerprint", fingerprint)
        put("sessionId", sessionId)
        put("endpointBaseUrl", endpointBaseUrl)
        put("filename", filename)
        put("mimeType", mimeType)
        put("totalBytes", totalBytes)
        put("chunkSize", chunkSize)
        put("uploadedBytes", uploadedBytes)
        put("nextChunkIndex", nextChunkIndex)
        put("category", category)
        put("visibility", visibility)
        put("ownerId", ownerId)
        put("updatedAtMs", updatedAtMs)
    }

    companion object {
        fun fromJson(json: JSONObject): PersistedChunkUploadSession? {
            val sessionId = json.optString("sessionId", "").trim()
            val fingerprint = json.optString("fingerprint", "").trim()
            val endpointBaseUrl = json.optString("endpointBaseUrl", "").trim()
            if (sessionId.isEmpty() || fingerprint.isEmpty() || endpointBaseUrl.isEmpty()) return null
            return PersistedChunkUploadSession(
                fingerprint = fingerprint,
                sessionId = sessionId,
                endpointBaseUrl = endpointBaseUrl,
                filename = json.optString("filename", "video.mp4"),
                mimeType = json.optString("mimeType", "video/mp4"),
                totalBytes = json.optLong("totalBytes", 0L).coerceAtLeast(0L),
                chunkSize = json.optLong("chunkSize", 5L * 1024L * 1024L).coerceAtLeast(65_536L),
                uploadedBytes = json.optLong("uploadedBytes", 0L).coerceAtLeast(0L),
                nextChunkIndex = json.optInt("nextChunkIndex", 0).coerceAtLeast(0),
                category = json.optString("category", "video"),
                visibility = json.optString("visibility", "public"),
                ownerId = json.optString("ownerId", ""),
                updatedAtMs = json.optLong("updatedAtMs", 0L)
            )
        }
    }
}

interface UploadSessionStore {
    suspend fun getSession(fingerprint: String): PersistedChunkUploadSession?
    suspend fun saveSession(session: PersistedChunkUploadSession)
    suspend fun removeSession(fingerprint: String)
}

class DataStoreUploadSessionStore(
    private val context: Context,
    private val sessionTtlMs: Long = DEFAULT_SESSION_TTL_MS
) : UploadSessionStore {
    private val keySessionsJson = stringPreferencesKey("sessions_map_json")

    override suspend fun getSession(fingerprint: String): PersistedChunkUploadSession? {
        val cleanKey = fingerprint.trim()
        if (cleanKey.isEmpty()) return null
        val prefs = context.uploadSessionDataStore.data.first()
        val raw = prefs[keySessionsJson].orEmpty()
        if (raw.isBlank()) return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val entry = root.optJSONObject(cleanKey) ?: return null
        val parsed = PersistedChunkUploadSession.fromJson(entry) ?: return null
        val nowMs = System.currentTimeMillis()
        if (parsed.updatedAtMs > 0L && (nowMs - parsed.updatedAtMs) > sessionTtlMs) {
            removeSession(cleanKey)
            return null
        }
        return parsed
    }

    override suspend fun saveSession(session: PersistedChunkUploadSession) {
        val cleanKey = session.fingerprint.trim()
        if (cleanKey.isEmpty() || session.sessionId.isBlank()) return
        context.uploadSessionDataStore.edit { prefs ->
            val root = runCatching {
                prefs[keySessionsJson]?.let { JSONObject(it) }
            }.getOrNull() ?: JSONObject()

            val nowMs = System.currentTimeMillis()
            val keysToDelete = mutableListOf<String>()
            val iter = root.keys()
            while (iter.hasNext()) {
                val k = iter.next()
                val obj = root.optJSONObject(k)
                val ts = obj?.optLong("updatedAtMs", 0L) ?: 0L
                if (obj == null || (ts > 0L && (nowMs - ts) > sessionTtlMs)) {
                    keysToDelete.add(k)
                }
            }
            keysToDelete.forEach { root.remove(it) }
            root.put(cleanKey, session.copy(updatedAtMs = nowMs).toJson())
            prefs[keySessionsJson] = root.toString()
        }
    }

    override suspend fun removeSession(fingerprint: String) {
        val cleanKey = fingerprint.trim()
        if (cleanKey.isEmpty()) return
        context.uploadSessionDataStore.edit { prefs ->
            val raw = prefs[keySessionsJson].orEmpty()
            if (raw.isBlank()) return@edit
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return@edit
            if (root.has(cleanKey)) {
                root.remove(cleanKey)
                prefs[keySessionsJson] = root.toString()
            }
        }
    }

    companion object {
        const val DEFAULT_SESSION_TTL_MS: Long = 24L * 60L * 60L * 1000L

        fun buildFingerprint(
            endpointBaseUrl: String,
            ownerId: String,
            contentHash: String,
            totalBytes: Long,
            category: String,
            visibility: String
        ): String {
            val cleanBase = endpointBaseUrl.trim().trimEnd('/').lowercase()
            val cleanHash = contentHash.trim().ifBlank { "nohash" }
            return "$cleanBase|$ownerId|$cleanHash|$totalBytes|${category.trim().lowercase()}|${visibility.trim().lowercase()}"
        }
    }
}

class InMemoryUploadSessionStore : UploadSessionStore {
    private val sessions = ConcurrentHashMap<String, PersistedChunkUploadSession>()

    override suspend fun getSession(fingerprint: String): PersistedChunkUploadSession? =
        sessions[fingerprint.trim()]

    override suspend fun saveSession(session: PersistedChunkUploadSession) {
        sessions[session.fingerprint.trim()] = session
    }

    override suspend fun removeSession(fingerprint: String) {
        sessions.remove(fingerprint.trim())
    }
}
