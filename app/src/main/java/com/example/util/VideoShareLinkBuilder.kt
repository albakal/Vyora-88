package com.example.util

import com.example.data.model.AdminSettings
import com.example.data.model.CloudStoragePool
import com.example.data.model.VideoPost
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class SharedVideoDeepLink(
    val videoId: String = "",
    val videoUrl: String = "",
    val title: String = ""
)

object VideoShareLinkBuilder {
    const val FALLBACK_WEB_ORIGIN = "https://vyora.app"

    private val PLACEHOLDER_HOSTS = setOf(
        "vyora.app",
        "www.vyora.app",
        "cdn.vyora.app",
        "example.com",
        "www.example.com"
    )

    fun normalizeWorkerOrigin(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return ""
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http") return ""
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || !host.contains('.') || host in PLACEHOLDER_HOSTS) return ""
        val authority = uri.rawAuthority?.trim().orEmpty()
        if (authority.isBlank()) return ""
        return "$scheme://$authority"
    }

    fun isValidPlayableWebUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http") return false
        val host = uri.host?.lowercase().orEmpty()
        return host.isNotBlank() && host.contains('.') && host !in PLACEHOLDER_HOSTS
    }

    fun resolveWatchOrigin(
        settings: AdminSettings,
        storagePools: List<CloudStoragePool> = emptyList(),
        videoUrl: String = "",
        fallbackWorkerUrl: String = ""
    ): String {
        val candidates = buildList {
            add(settings.resolvedAppUpdateWorkerBaseUrl())
            add(settings.resolvedPaymentWorkerBaseUrl())
            storagePools
                .firstOrNull {
                    it.provider.equals("worker_s3", ignoreCase = true) &&
                        it.status.equals("active", ignoreCase = true) &&
                        it.endpointUrl.isNotBlank()
                }
                ?.let { add(it.endpointUrl) }
            add(fallbackWorkerUrl)
            val videoHost = runCatching { URI(videoUrl.trim()).host?.lowercase().orEmpty() }.getOrDefault("")
            if (videoHost.endsWith(".workers.dev")) {
                add(videoUrl)
            }
        }
        return candidates.firstNotNullOfOrNull { candidate ->
            normalizeWorkerOrigin(candidate).takeIf { it.isNotEmpty() }
        }.orEmpty()
    }

    @JvmOverloads
    fun buildWatchWebUrl(
        video: VideoPost,
        baseUrl: String = "",
        fallbackDownloadUrl: String = ""
    ): String {
        val cleanOrigin = normalizeWorkerOrigin(baseUrl)
        if (cleanOrigin.isBlank()) {
            val safeDl = fallbackDownloadUrl.trim()
            if (isValidPlayableWebUrl(safeDl)) return safeDl
            val safeVideo = video.videoUrl.trim()
            if (isValidPlayableWebUrl(safeVideo)) return safeVideo
            return AdminSettings.DEFAULT_APK_DOWNLOAD_URL
        }

        val params = buildList<String> {
            if (video.id.isNotBlank()) add("vid=${encode(video.id.trim().take(128))}")
            val safeVideo = video.videoUrl.trim()
            if (safeVideo.startsWith("https://") || safeVideo.startsWith("http://")) {
                add("v=${encode(safeVideo.take(1500))}")
            }
            val safeTitle = video.caption.trim()
            if (safeTitle.isNotBlank()) {
                add("t=${encode(safeTitle.take(120))}")
            }
            val safePoster = video.thumbnailUrl.trim()
            if (safePoster.startsWith("https://") || safePoster.startsWith("http://")) {
                add("p=${encode(safePoster.take(1500))}")
            }
            val safeAuthor = video.creatorUsername.trim()
            if (safeAuthor.isNotBlank()) {
                add("u=${encode(safeAuthor.take(64))}")
            }
            val safeDl = fallbackDownloadUrl.trim()
            if (safeDl.startsWith("https://")) {
                add("dl=${encode(safeDl.take(500))}")
            }
        }
        return if (params.isEmpty()) {
            "$cleanOrigin/watch"
        } else {
            "$cleanOrigin/watch?${params.joinToString("&")}"
        }
    }

    fun buildCustomSchemeWatchUri(
        videoId: String,
        videoUrl: String = ""
    ): String {
        val params = buildList<String> {
            if (videoId.isNotBlank()) add("vid=${encode(videoId.trim().take(128))}")
            val safeVideo = videoUrl.trim()
            if (safeVideo.startsWith("https://") || safeVideo.startsWith("http://")) {
                add("v=${encode(safeVideo.take(1500))}")
            }
        }
        return if (params.isEmpty()) "vyora://watch" else "vyora://watch?${params.joinToString("&")}"
    }

    @JvmOverloads
    fun buildShareMessage(
        video: VideoPost,
        settings: AdminSettings,
        storagePools: List<CloudStoragePool> = emptyList(),
        fallbackWorkerUrl: String = "",
        useWorkerWatchRoute: Boolean = true
    ): String {
        val workerOrigin = if (useWorkerWatchRoute) {
            resolveWatchOrigin(
                settings = settings,
                storagePools = storagePools,
                videoUrl = video.videoUrl,
                fallbackWorkerUrl = fallbackWorkerUrl
            )
        } else {
            ""
        }
        val dlUrl = settings.resolvedApkDownloadUrl()
        val caption = video.caption.trim().take(160)

        if (workerOrigin.isNotBlank()) {
            val watchUrl = buildWatchWebUrl(
                video = video,
                baseUrl = workerOrigin,
                fallbackDownloadUrl = dlUrl
            )
            return buildString {
                if (caption.isNotEmpty()) {
                    append(caption)
                    append("\n")
                }
                append(watchUrl)
            }
        }

        val directVideoUrl = video.videoUrl.trim().takeIf { isValidPlayableWebUrl(it) }.orEmpty()
        return buildString {
            if (caption.isNotEmpty()) {
                append(caption)
                append("\n")
            }
            if (directVideoUrl.isNotEmpty()) {
                append(directVideoUrl)
                if (dlUrl.startsWith("https://") && dlUrl != directVideoUrl) {
                    append("\n")
                    append(dlUrl)
                }
            } else if (dlUrl.startsWith("https://")) {
                append(dlUrl)
            }
        }
    }

    fun extractWatchTargetFromUri(rawUri: String?): SharedVideoDeepLink? {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.rawPath.orEmpty()
        val queryMap = parseQuery(uri.rawQuery.orEmpty())

        val isKnownHost = host == "vyora.app" ||
            host == "www.vyora.app" ||
            host.endsWith(".workers.dev") ||
            host.endsWith(".web.app") ||
            host.endsWith(".firebaseapp.com") ||
            host.endsWith(".run.app")

        val isWatchPath = path == "/watch" || path.startsWith("/watch/")
        val hasWatchQueryKeys = queryMap.containsKey("vid") ||
            queryMap.containsKey("id") ||
            queryMap.containsKey("v") ||
            queryMap.containsKey("video")

        val isWatchUri = (scheme == "vyora" && host == "watch") ||
            ((scheme == "https" || scheme == "http") && isWatchPath && (isKnownHost || hasWatchQueryKeys))
        if (!isWatchUri) return null

        val pathTail = path.removePrefix("/watch").trimStart('/').split('/').firstOrNull().orEmpty()
        val vid = (queryMap["vid"] ?: queryMap["id"] ?: pathTail).trim().take(128)
        val vUrl = (queryMap["v"] ?: queryMap["video"]).orEmpty().trim().take(1500)
        val title = (queryMap["t"] ?: queryMap["title"]).orEmpty().trim().take(120)
        if (vid.isBlank() && vUrl.isBlank()) return null
        return SharedVideoDeepLink(videoId = vid, videoUrl = vUrl, title = title)
    }

    private fun parseQuery(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) decode(pair.substring(0, idx)) else decode(pair)
            val value = if (idx >= 0) decode(pair.substring(idx + 1)) else ""
            if (key.isNotBlank()) {
                result[key] = value
            }
        }
        return result
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
