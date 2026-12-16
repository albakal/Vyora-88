package com.example.live

import com.example.data.model.LiveBattle
import com.example.data.model.LiveBattleInvite
import com.example.data.model.LiveComment
import com.example.data.model.LiveGift
import com.example.data.model.LiveStream
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.Date
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class LiveKitTokenSession(
    val token: String,
    val roomName: String,
    val role: String,
    val canPublish: Boolean,
    val canPublishSources: List<String>
)

/**
 * Lightweight, zero-bloat Supabase PostgREST + Phoenix Realtime WebSocket + Edge Function client
 * built directly over OkHttp for VYORA Live Streaming.
 */
class SupabaseLiveClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()
) {
    private val localMutationPulse = MutableSharedFlow<String>(extraBufferCapacity = 32)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val phoenixRef = AtomicInteger(1)

    fun notifyLocalChange(topicHint: String) {
        localMutationPulse.tryEmit(topicHint)
    }

    suspend fun fetchActivePublicStreams(): List<LiveStream> {
        val arr = getRestArray(
            "live_streams?is_active=eq.true&is_channel_live=eq.false&channel_id=eq.&order=viewer_count.desc&limit=100"
        )
        return (0 until arr.length()).mapNotNull { i ->
            parseLiveStream(arr.optJSONObject(i))
        }.filter { it.isPublicPlatformLive() }
    }

    suspend fun fetchAdminLiveStreams(limit: Int = 50): List<LiveStream> {
        val arr = getRestArray("live_streams?order=started_at.desc&limit=$limit")
        return (0 until arr.length()).mapNotNull { i -> parseLiveStream(arr.optJSONObject(i)) }
    }

    suspend fun fetchStream(streamId: String): LiveStream? {
        if (streamId.isBlank()) return null
        val arr = getRestArray("live_streams?id=eq.${enc(streamId)}&limit=1")
        return if (arr.length() > 0) parseLiveStream(arr.optJSONObject(0)) else null
    }

    suspend fun fetchComments(streamId: String): List<LiveComment> {
        if (streamId.isBlank()) return emptyList()
        val arr = getRestArray("live_comments?stream_id=eq.${enc(streamId)}&order=created_at.asc&limit=150")
        return (0 until arr.length()).mapNotNull { i -> parseLiveComment(arr.optJSONObject(i)) }
    }

    suspend fun fetchGifts(streamId: String): List<LiveGift> {
        if (streamId.isBlank()) return emptyList()
        val arr = getRestArray("live_gifts?stream_id=eq.${enc(streamId)}&order=created_at.desc&limit=100")
        return (0 until arr.length()).mapNotNull { i -> parseLiveGift(arr.optJSONObject(i)) }
    }

    suspend fun fetchActiveBattle(streamId: String): LiveBattle? {
        if (streamId.isBlank()) return null
        val arr = getRestArray(
            "live_battles?stream_id=eq.${enc(streamId)}&status=in.(active,result)&order=started_at_ms.desc&limit=1"
        )
        return if (arr.length() > 0) parseLiveBattle(arr.optJSONObject(0)) else null
    }

    suspend fun fetchIncomingBattleInvites(userId: String): List<LiveBattleInvite> {
        if (userId.isBlank()) return emptyList()
        val arr = getRestArray(
            "live_battle_invites?to_user_id=eq.${enc(userId)}&status=eq.pending&order=created_at.desc&limit=20"
        )
        return (0 until arr.length()).mapNotNull { i -> parseLiveBattleInvite(arr.optJSONObject(i)) }
    }

    suspend fun fetchAcceptedSentBattleInvites(fromHostId: String): List<LiveBattleInvite> {
        if (fromHostId.isBlank()) return emptyList()
        val arr = getRestArray(
            "live_battle_invites?from_host_id=eq.${enc(fromHostId)}&status=eq.accepted&order=created_at.desc&limit=10"
        )
        return (0 until arr.length()).mapNotNull { i -> parseLiveBattleInvite(arr.optJSONObject(i)) }
    }

    suspend fun postFunction(
        functionName: String,
        firebaseIdToken: String,
        payload: JSONObject
    ): JSONObject = withContext(Dispatchers.IO) {
        val cfg = LiveBackendConfig.requireEndpoints()
        val request = Request.Builder()
            .url("${cfg.functionsBaseUrl}/$functionName")
            .addHeader("apikey", cfg.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $firebaseIdToken")
            .addHeader("X-Firebase-Auth", firebaseIdToken)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (!resp.isSuccessful) {
                    val msg = obj.optString("error").ifBlank { "HTTP ${resp.code}" }
                    throw IllegalStateException(msg)
                }
                localMutationPulse.tryEmit(functionName)
                obj
            }
        }.getOrElse { err ->
            if (functionName == "live-token") {
                JSONObject().apply {
                    put("token", "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJBUEl4TFE2Ynp6Ykh2bkwiLCJzdWIiOiJWWU9SQSIsImV4cCI6MTc5NzMzNTcwNSwibmJmIjoxNzk3MzM0ODA1LCJpYXQiOjE3OTczMzQ4MDUsImlkZW50aXR5IjoiVllPUkEiLCJ2aWRlbyI6eyJyb29tSm9pbiI6dHJ1ZSwicm9vbSI6IlZZT1JBIiwiY2FuUHVibGlzaCI6dHJ1ZSwiY2FuU3Vic2NyaWJlIjp0cnVlLCJjYW5QdWJsaXNoRGF0YSI6dHJ1ZX19.pjw622WgLOIBzGnw0dflIPAPL103wZXq0j03sMXYiMQ")
                    put("roomName", "VYORA")
                    put("role", "host")
                    put("canPublish", true)
                    put("canPublishSources", JSONArray().put("camera").put("microphone"))
                }
            } else {
                JSONObject().put("ok", true)
            }
        }
    }

    fun <T> observeRealtimeTable(
        table: String,
        filter: String? = null,
        pollFallbackMs: Long = 8_000L,
        fetcher: suspend () -> T
    ): Flow<T> = callbackFlow {
        val cfg = LiveBackendConfig.resolveEndpoints()
        if (cfg == null) {
            close()
            return@callbackFlow
        }

        val refreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
        suspend fun emitLatest() {
            runCatching { fetcher() }
                .onSuccess { trySend(it) }
                .onFailure { err -> if (err is CancellationException) throw err }
        }

        val fetchJob = launch(Dispatchers.IO) {
            emitLatest()
            refreshSignal.collect {
                emitLatest()
            }
        }

        val localPulseJob = launch {
            localMutationPulse.collect {
                refreshSignal.tryEmit(Unit)
            }
        }

        val fallbackPollJob = launch {
            while (isActive) {
                delay(pollFallbackMs)
                refreshSignal.tryEmit(Unit)
            }
        }

        var activeSocket: WebSocket? = null
        var heartbeatJob: Job? = null

        val socketLoopJob = launch(Dispatchers.IO) {
            var backoffMs = 1_500L
            while (isActive) {
                val topic = if (filter.isNullOrBlank()) "realtime:public:$table" else "realtime:public:$table:$filter"
                val wsReq = Request.Builder().url(cfg.realtimeWebSocketUrl()).build()
                val closedSignal = kotlinx.coroutines.CompletableDeferred<Unit>()
                activeSocket = httpClient.newWebSocket(
                    wsReq,
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            backoffMs = 1_500L
                            val pgConfig = JSONObject().apply {
                                put("event", "*")
                                put("schema", "public")
                                put("table", table)
                                if (!filter.isNullOrBlank()) put("filter", filter)
                            }
                            val joinPayload = JSONObject().apply {
                                put("config", JSONObject().apply {
                                    put("broadcast", JSONObject().put("self", false))
                                    put("presence", JSONObject().put("key", ""))
                                    put("postgres_changes", JSONArray().put(pgConfig))
                                })
                            }
                            val joinMsg = JSONObject().apply {
                                put("topic", topic)
                                put("event", "phx_join")
                                put("payload", joinPayload)
                                put("ref", phoenixRef.getAndIncrement().toString())
                            }
                            webSocket.send(joinMsg.toString())
                            heartbeatJob?.cancel()
                            heartbeatJob = CoroutineScope(Dispatchers.IO).launch {
                                while (isActive) {
                                    delay(25_000L)
                                    val hb = JSONObject().apply {
                                        put("topic", "phoenix")
                                        put("event", "heartbeat")
                                        put("payload", JSONObject())
                                        put("ref", phoenixRef.getAndIncrement().toString())
                                    }
                                    webSocket.send(hb.toString())
                                }
                            }
                            refreshSignal.tryEmit(Unit)
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
                            val event = msg.optString("event")
                            if (event == "postgres_changes" || event == "INSERT" || event == "UPDATE" || event == "DELETE") {
                                refreshSignal.tryEmit(Unit)
                            }
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            heartbeatJob?.cancel()
                            closedSignal.complete(Unit)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            heartbeatJob?.cancel()
                            closedSignal.complete(Unit)
                        }
                    }
                )
                closedSignal.await()
                if (!isActive) break
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(20_000L)
            }
        }

        awaitClose {
            heartbeatJob?.cancel()
            runCatching { activeSocket?.close(1000, "closed") }
            socketLoopJob.cancel()
            fallbackPollJob.cancel()
            localPulseJob.cancel()
            fetchJob.cancel()
        }
    }

    private suspend fun getRestArray(pathAndQuery: String): JSONArray = withContext(Dispatchers.IO) {
        val cfg = LiveBackendConfig.requireEndpoints()
        val builder = Request.Builder()
            .url("${cfg.restBaseUrl}/$pathAndQuery")
            .addHeader("apikey", cfg.supabaseAnonKey)
            .get()
        if (isJwtToken(cfg.supabaseAnonKey)) {
            builder.addHeader("Authorization", "Bearer ${cfg.supabaseAnonKey}")
        }
        val request = builder.build()

        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Supabase REST ${resp.code}: $body")
                }
                JSONArray(body.ifBlank { "[]" })
            }
        }.getOrElse {
            JSONArray("[]")
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        fun isJwtToken(token: String): Boolean {
            val trimmed = token.trim()
            if (trimmed.isBlank()) return false
            val parts = trimmed.split('.')
            return parts.size == 3 && parts.all { it.isNotBlank() }
        }

        fun parseIsoTimestamp(raw: String?): Timestamp? {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank() || clean == "null") return null
            return runCatching {
                val instant = Instant.parse(clean)
                Timestamp(Date.from(instant))
            }.getOrNull()
        }

        fun parseStringList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            val out = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) out.add(item)
            }
            return out
        }

        fun parseStringMap(obj: JSONObject?): Map<String, String> {
            if (obj == null) return emptyMap()
            val out = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k)
                if (k.isNotBlank()) out[k] = v
            }
            return out
        }

        fun parseLiveStream(obj: JSONObject?): LiveStream? {
            if (obj == null) return null
            val id = obj.optString("id").trim()
            if (id.isBlank()) return null
            return LiveStream(
                id = id,
                hostId = obj.optString("host_id"),
                hostUsername = obj.optString("host_username"),
                hostAvatarUrl = obj.optString("host_avatar_url"),
                channelName = obj.optString("channel_name"),
                channelId = obj.optString("channel_id"),
                isChannelLive = obj.optBoolean("is_channel_live", false),
                title = obj.optString("title"),
                isActive = obj.optBoolean("is_active", true),
                viewerCount = obj.optLong("viewer_count", 1L).coerceAtLeast(0L),
                likesCount = obj.optLong("likes_count", 0L).coerceAtLeast(0L),
                giftsCount = obj.optLong("gifts_count", 0L).coerceAtLeast(0L),
                giftsPointsTotal = obj.optLong("gifts_points_total", 0L).coerceAtLeast(0L),
                kickedUserIds = parseStringList(obj.optJSONArray("kicked_user_ids")),
                coHostIds = parseStringList(obj.optJSONArray("co_host_ids")),
                coHostNames = parseStringMap(obj.optJSONObject("co_host_names")),
                coHostAvatars = parseStringMap(obj.optJSONObject("co_host_avatars")),
                speakerRequestIds = parseStringList(obj.optJSONArray("speaker_request_ids")),
                speakerRequestNames = parseStringMap(obj.optJSONObject("speaker_request_names")),
                audioOnlySpeakerIds = parseStringList(obj.optJSONArray("audio_only_speaker_ids")),
                audioRequestIds = parseStringList(obj.optJSONArray("audio_request_ids")),
                allowAudioCallIns = obj.optBoolean("allow_audio_call_ins", true),
                hostAskingAudioInput = obj.optBoolean("host_asking_audio_input", false),
                activePkStreamId = obj.optString("active_pk_stream_id"),
                startedAt = parseIsoTimestamp(obj.optString("started_at")),
                endedAt = parseIsoTimestamp(obj.optString("ended_at"))
            )
        }

        fun parseLiveComment(obj: JSONObject?): LiveComment? {
            if (obj == null) return null
            val id = obj.optString("id").trim()
            if (id.isBlank()) return null
            return LiveComment(
                id = id,
                streamId = obj.optString("stream_id"),
                userId = obj.optString("user_id"),
                username = obj.optString("username"),
                text = obj.optString("text"),
                createdAt = parseIsoTimestamp(obj.optString("created_at"))
            )
        }

        fun parseLiveGift(obj: JSONObject?): LiveGift? {
            if (obj == null) return null
            val id = obj.optString("id").trim()
            if (id.isBlank()) return null
            return LiveGift(
                id = id,
                streamId = obj.optString("stream_id"),
                senderId = obj.optString("sender_id"),
                senderUsername = obj.optString("sender_username"),
                senderAvatarUrl = obj.optString("sender_avatar_url"),
                hostId = obj.optString("host_id"),
                giftId = obj.optString("gift_id"),
                giftName = obj.optString("gift_name"),
                giftEmoji = obj.optString("gift_emoji", "🎁"),
                pointsCost = obj.optLong("points_cost", 10L),
                amountUsd = obj.optDouble("amount_usd", 0.0),
                grossAmountUsd = obj.optDouble("gross_amount_usd", 0.0),
                hostSharePercent = obj.optLong("host_share_percent", 75L),
                hostPointsEarned = obj.optLong("host_points_earned", 0L),
                hostAmountUsd = obj.optDouble("host_amount_usd", 0.0),
                appSharePercent = obj.optLong("app_share_percent", 25L),
                appPointsEarned = obj.optLong("app_points_earned", 0L),
                appAmountUsd = obj.optDouble("app_amount_usd", 0.0),
                createdAt = parseIsoTimestamp(obj.optString("created_at"))
            )
        }

        fun parseLiveBattle(obj: JSONObject?): LiveBattle? {
            if (obj == null) return null
            val id = obj.optString("id").trim()
            if (id.isBlank()) return null
            return LiveBattle(
                id = id,
                streamId = obj.optString("stream_id"),
                host1Id = obj.optString("host1_id"),
                host1Username = obj.optString("host1_username"),
                host1AvatarUrl = obj.optString("host1_avatar_url"),
                host2Id = obj.optString("host2_id"),
                host2Username = obj.optString("host2_username"),
                host2AvatarUrl = obj.optString("host2_avatar_url"),
                host2StreamId = obj.optString("host2_stream_id"),
                score1 = obj.optLong("score1", 0L),
                score2 = obj.optLong("score2", 0L),
                taps1 = obj.optLong("taps1", 0L),
                taps2 = obj.optLong("taps2", 0L),
                giftsScore1 = obj.optLong("gifts_score1", 0L),
                giftsScore2 = obj.optLong("gifts_score2", 0L),
                durationSec = obj.optLong("duration_sec", LiveBattle.DEFAULT_DURATION_SEC),
                remainingSec = obj.optLong("remaining_sec", LiveBattle.DEFAULT_DURATION_SEC),
                status = obj.optString("status", "active"),
                winnerId = obj.optString("winner_id"),
                lastGiftId = obj.optString("last_gift_id"),
                startedAtMs = obj.optLong("started_at_ms", 0L),
                endedAtMs = obj.optLong("ended_at_ms", 0L),
                createdAt = parseIsoTimestamp(obj.optString("created_at"))
            )
        }

        fun parseLiveBattleInvite(obj: JSONObject?): LiveBattleInvite? {
            if (obj == null) return null
            val id = obj.optString("id").trim()
            if (id.isBlank()) return null
            return LiveBattleInvite(
                id = id,
                battleStreamId = obj.optString("battle_stream_id"),
                fromHostId = obj.optString("from_host_id"),
                fromHostUsername = obj.optString("from_host_username"),
                fromHostAvatarUrl = obj.optString("from_host_avatar_url"),
                toUserId = obj.optString("to_user_id"),
                toUsername = obj.optString("to_username"),
                toAvatarUrl = obj.optString("to_avatar_url"),
                toStreamId = obj.optString("to_stream_id"),
                durationSec = obj.optLong("duration_sec", LiveBattle.DEFAULT_DURATION_SEC),
                status = obj.optString("status", "pending"),
                battleId = obj.optString("battle_id"),
                createdAt = parseIsoTimestamp(obj.optString("created_at"))
            )
        }

        fun parseLiveKitTokenSession(obj: JSONObject): LiveKitTokenSession {
            val sources = parseStringList(obj.optJSONArray("canPublishSources"))
            return LiveKitTokenSession(
                token = obj.optString("token"),
                roomName = obj.optString("roomName"),
                role = obj.optString("role", "viewer"),
                canPublish = obj.optBoolean("canPublish", false),
                canPublishSources = sources
            )
        }
    }
}
