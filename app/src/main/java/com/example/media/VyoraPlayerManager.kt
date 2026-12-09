package com.example.media

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private const val PLAYER_POOL_TAG = "VyoraPlayerPool"

/**
 * Pure, framework-free LRU + active-pin eviction policy used by [VyoraPlayerPool].
 * Guarantees that currently pinned (visible/focused) video IDs are never evicted while off-screen
 * entries are evicted least-recently-used first.
 */
class LruPlayerPoolPolicy<T>(private val maxCapacity: Int = 2) {
    private val map = LinkedHashMap<String, T>(maxCapacity + 2, 0.75f, true)
    private var pinnedKey: String? = null

    fun setPinned(key: String?) {
        pinnedKey = key
        key?.let { map[it] } // touch pinned entry as MRU
    }

    fun getPinned(): String? = pinnedKey

    fun get(key: String): T? = map[key]

    fun contains(key: String): Boolean = map.containsKey(key)

    fun put(key: String, value: T): List<Pair<String, T>> {
        val evicted = mutableListOf<Pair<String, T>>()
        map[key] = value
        while (map.size > maxCapacity) {
            val candidate = map.keys.firstOrNull { it != key && it != pinnedKey }
                ?: map.keys.firstOrNull { it != key }
                ?: break
            val removed = map.remove(candidate)
            if (removed != null) {
                evicted += candidate to removed
            }
        }
        return evicted
    }

    fun remove(key: String): T? = map.remove(key)

    fun entries(): List<Pair<String, T>> = map.entries.map { it.key to it.value }

    fun clear(): List<T> {
        val values = map.values.toList()
        map.clear()
        pinnedKey = null
        return values
    }

    fun size(): Int = map.size
}

@OptIn(UnstableApi::class)
object VyoraMediaCache {
    @Volatile
    private var simpleCache: SimpleCache? = null

    fun getCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val cacheDir = File(context.applicationContext.cacheDir, "vyora_video_cache")
                val evictor = LeastRecentlyUsedCacheEvictor(300L * 1024L * 1024L) // 300MB LRU cache
                val dbProvider = StandaloneDatabaseProvider(context.applicationContext)
                SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
            }
        }
    }

    fun evictVideoUrl(context: Context, videoUrl: String) {
        if (videoUrl.isBlank()) return
        runCatching {
            val cache = getCache(context)
            val key = CacheKeyFactory.DEFAULT.buildCacheKey(DataSpec(Uri.parse(videoUrl)))
            cache.removeResource(key)
        }
    }
}

@OptIn(UnstableApi::class)
class VyoraPlayerPool(private val context: Context) {
    private val appContext = context.applicationContext
    private val cache = VyoraMediaCache.getCache(appContext)
    private val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent("VYORA-Android/1.2")
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(6_000)
        .setReadTimeoutMs(12_000)
    private val upstreamFactory = DefaultDataSource.Factory(appContext, httpFactory)
    private val cacheDataSourceFactory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(upstreamFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private class PlayerSlot(
        val videoUrl: String,
        val player: ExoPlayer,
        @Volatile var isReleased: Boolean = false
    )

    // Keep up to 4 live ExoPlayer instances (current + previous + next pre-warmed slots)
    // so swiping between adjacent videos starts instantaneously while still recovering cleanly.
    private val slotPolicy = LruPlayerPoolPolicy<PlayerSlot>(maxCapacity = 4)
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activePrefetchWriters = mutableMapOf<String, CacheWriter>()
    private val activePrefetchJobs = mutableMapOf<String, Job>()

    private fun buildPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_500, 18_000, 250, 750)
            .setBackBuffer(5_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val renderersFactory = DefaultRenderersFactory(appContext)
            .setEnableDecoderFallback(true)
        return ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
            .setLoadControl(loadControl)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            }
    }

    /**
     * Pre-warms the next off-screen video slot with [playWhenReady] = false so swiping
     * down delivers an already-decoded first frame without buffering lag.
     */
    fun prewarmNextPlayer(videoId: String, videoUrl: String) {
        if (videoId.isBlank() || videoUrl.isBlank()) return
        val player = getOrPreparePlayer(videoId, videoUrl)
        if (slotPolicy.getPinned() != videoId) {
            player.playWhenReady = false
        }
    }

    /**
     * Acquires a guaranteed-live [ExoPlayer] for [videoId].
     * Never returns a previously released player; re-creates cleanly if evicted while off-screen.
     */
    fun getOrPreparePlayer(videoId: String, videoUrl: String): ExoPlayer {
        val existing = slotPolicy.get(videoId)
        if (existing != null && !existing.isReleased) {
            if (existing.videoUrl != videoUrl && videoUrl.isNotBlank()) {
                existing.player.stop()
                existing.player.setMediaItem(MediaItem.fromUri(Uri.parse(videoUrl)))
                existing.player.prepare()
                slotPolicy.remove(videoId)
                val replacedSlot = PlayerSlot(videoUrl, existing.player)
                releaseEvictedSlots(slotPolicy.put(videoId, replacedSlot))
                return replacedSlot.player
            }
            return existing.player
        }
        if (existing != null && existing.isReleased) {
            slotPolicy.remove(videoId)
        }

        val player = buildPlayer()
        if (videoUrl.isNotBlank()) {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(videoUrl)))
            player.prepare()
        }
        val slot = PlayerSlot(videoUrl, player)
        releaseEvictedSlots(slotPolicy.put(videoId, slot))
        return player
    }

    /**
     * Checks whether a given [ExoPlayer] instance is still live inside the pool and has not been evicted.
     */
    fun isPlayerAlive(videoId: String, candidate: ExoPlayer): Boolean {
        val slot = slotPolicy.get(videoId) ?: return false
        return !slot.isReleased && slot.player === candidate
    }

    private fun releaseEvictedSlots(evicted: List<Pair<String, PlayerSlot>>) {
        evicted.forEach { (_, oldSlot) ->
            if (!oldSlot.isReleased) {
                oldSlot.isReleased = true
                runCatching {
                    oldSlot.player.playWhenReady = false
                    oldSlot.player.stop()
                    oldSlot.player.clearVideoSurface()
                    oldSlot.player.release()
                }
            }
        }
    }

    /**
     * Marks [activeVideoId] as pinned so it can never be evicted while focused on screen,
     * and pauses all non-focused players.
     */
    fun pauseAllExcept(activeVideoId: String?) {
        slotPolicy.setPinned(activeVideoId)
        slotPolicy.entries().forEach { (id, slot) ->
            if (id != activeVideoId && !slot.isReleased) {
                slot.player.playWhenReady = false
                if (slot.player.isPlaying) {
                    slot.player.pause()
                }
            }
        }
    }

    /**
     * Recovers smoothly from playback/cache/decoder errors by releasing idle players, optionally
     * evicting corrupt cache entries for [videoUrl], and re-preparing [player].
     */
    fun recoverFromPlaybackError(
        videoId: String,
        videoUrl: String,
        player: ExoPlayer,
        error: PlaybackException
    ): ExoPlayer {
        Log.w(PLAYER_POOL_TAG, "Recovering playback for $videoId (${error.errorCodeName}): ${error.message}")
        // Release all non-focused players first in case hardware MediaCodec decoders were saturated
        val nonTargetIds = slotPolicy.entries().map { it.first }.filter { it != videoId }
        nonTargetIds.forEach { id ->
            slotPolicy.remove(id)?.let { oldSlot ->
                releaseEvictedSlots(listOf(id to oldSlot))
            }
        }

        // Purge cached chunks for this URL in case a partial range write corrupted the cache
        VyoraMediaCache.evictVideoUrl(appContext, videoUrl)

        return if (isPlayerAlive(videoId, player)) {
            runCatching {
                player.stop()
                if (videoUrl.isNotBlank()) {
                    player.setMediaItem(MediaItem.fromUri(Uri.parse(videoUrl)))
                    player.prepare()
                }
            }
            player
        } else {
            getOrPreparePlayer(videoId, videoUrl)
        }
    }

    /**
     * Pre-fetches upcoming video bytes directly into [VyoraMediaCache] using [CacheWriter] on IO
     * without cancelling still-relevant in-flight prefetches.
     */
    fun preloadNext(videoId: String, videoUrl: String) {
        if (videoUrl.isBlank()) return
        prefetchUrls(listOf(videoUrl))
    }

    fun prefetchUrls(videoUrls: List<String>, bytesPerVideo: Long = 3_500_000L) {
        val validUrls = videoUrls
            .map { it.trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
            .take(4)
        if (validUrls.isEmpty()) return

        val desiredSet = validUrls.toSet()
        synchronized(activePrefetchJobs) {
            val staleUrls = activePrefetchJobs.keys.filter { it !in desiredSet }
            staleUrls.forEach { staleUrl ->
                activePrefetchJobs.remove(staleUrl)?.cancel()
                synchronized(activePrefetchWriters) {
                    activePrefetchWriters.remove(staleUrl)?.let { runCatching { it.cancel() } }
                }
            }
            validUrls.take(2).forEach { url ->
                if (activePrefetchJobs[url]?.isActive == true) return@forEach
                val job = prefetchScope.launch {
                    val spec = DataSpec.Builder()
                        .setUri(Uri.parse(url))
                        .setPosition(0L)
                        .setLength(bytesPerVideo)
                        .build()
                    val writerDataSource = cacheDataSourceFactory.createDataSourceForDownloading()
                    val writer = CacheWriter(writerDataSource, spec, null, null)
                    synchronized(activePrefetchWriters) {
                        activePrefetchWriters[url] = writer
                    }
                    try {
                        writer.cache()
                    } catch (_: Exception) {
                        // Interrupted by fast scroll or temporary network blip — ignore cleanly
                    } finally {
                        synchronized(activePrefetchWriters) {
                            activePrefetchWriters.remove(url)
                        }
                        synchronized(activePrefetchJobs) {
                            activePrefetchJobs.remove(url)
                        }
                    }
                }
                activePrefetchJobs[url] = job
            }
        }
    }

    private fun cancelActivePrefetches() {
        synchronized(activePrefetchJobs) {
            activePrefetchJobs.values.forEach { runCatching { it.cancel() } }
            activePrefetchJobs.clear()
        }
        synchronized(activePrefetchWriters) {
            activePrefetchWriters.values.forEach { runCatching { it.cancel() } }
            activePrefetchWriters.clear()
        }
    }

    fun pauseAll() {
        slotPolicy.entries().forEach { (_, slot) ->
            if (!slot.isReleased) {
                slot.player.playWhenReady = false
                if (slot.player.isPlaying) {
                    slot.player.pause()
                }
            }
        }
    }

    fun releaseAll() {
        cancelActivePrefetches()
        prefetchScope.cancel()
        slotPolicy.clear().forEach { slot ->
            if (!slot.isReleased) {
                slot.isReleased = true
                runCatching {
                    slot.player.playWhenReady = false
                    slot.player.stop()
                    slot.player.clearVideoSurface()
                    slot.player.release()
                }
            }
        }
    }
}

fun formatCompactCount(count: Long): String {
    return when {
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
        else -> count.toString()
    }
}
