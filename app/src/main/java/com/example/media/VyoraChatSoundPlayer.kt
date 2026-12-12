package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.R
import com.example.data.preferences.AppPreferencesRepository
import java.util.Collections

/**
 * Plays a gentle, short, non-repeating tick sound when a new private message arrives
 * inside Vyora Chat (strictly decoupled from Platform notification sounds).
 */
object VyoraChatSoundPlayer {
    private const val MIN_TICK_INTERVAL_MS = 700L

    @Volatile
    private var soundPool: SoundPool? = null
    @Volatile
    private var tickSoundId: Int = 0
    @Volatile
    private var isTickLoaded: Boolean = false
    @Volatile
    private var lastPlayedAtMs: Long = 0L

    private val playedMessageIds: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun preload(context: Context) {
        ensureLoaded(context.applicationContext)
    }

    private fun ensureLoaded(appCtx: Context) {
        if (soundPool != null && tickSoundId != 0) return
        synchronized(this) {
            if (soundPool == null) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(1)
                    .setAudioAttributes(attrs)
                    .build()
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0 && sampleId == tickSoundId) {
                        isTickLoaded = true
                    }
                }
                tickSoundId = pool.load(appCtx, R.raw.vyora_chat_tick, 1)
                soundPool = pool
            }
        }
    }

    fun shouldPlayTick(
        messageId: String,
        soundEnabled: Boolean,
        nowMs: Long,
        lastTickAtMs: Long,
        alreadyPlayedIds: Set<String>
    ): Boolean {
        if (!soundEnabled) return false
        val cleanId = messageId.trim()
        if (cleanId.isNotEmpty() && cleanId in alreadyPlayedIds) return false
        if (lastTickAtMs > 0L && (nowMs - lastTickAtMs) < MIN_TICK_INTERVAL_MS) return false
        return true
    }

    fun playPrivateTickIfAllowed(
        context: Context,
        messageId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val appCtx = context.applicationContext
        val toggles = AppPreferencesRepository.readSoundTogglesSync(appCtx)
        val allowed = synchronized(this) {
            if (!shouldPlayTick(messageId, toggles.vyoraChatPrivateTickEnabled, nowMs, lastPlayedAtMs, playedMessageIds)) {
                false
            } else {
                val cleanId = messageId.trim()
                if (cleanId.isNotEmpty()) {
                    if (playedMessageIds.size > 300) {
                        playedMessageIds.clear()
                    }
                    playedMessageIds.add(cleanId)
                }
                lastPlayedAtMs = nowMs
                true
            }
        }
        if (!allowed) return false

        ensureLoaded(appCtx)
        val pool = soundPool
        if (pool != null && tickSoundId != 0 && isTickLoaded) {
            pool.play(tickSoundId, 0.42f, 0.42f, 1, 0, 1.0f)
            return true
        }
        return false
    }
}
