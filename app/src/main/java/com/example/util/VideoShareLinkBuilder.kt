package com.example.util

import com.example.data.model.AdminSettings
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

    @JvmOverloads
    fun buildWatchWebUrl(
        video: VideoPost,
        baseUrl: String = "",
        fallbackDownloadUrl: String = ""
    ): String {
        val cleanOrigin = baseUrl.trim().trimEnd('/')
            .takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: FALLBACK_WEB_ORIGIN

        val params = buildList {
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
            val safeAuthor = video.authorUsername.ifBlank { video.authorDisplayName }.trim()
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
        val params = buildList {
            if (videoId.isNotBlank()) add("vid=${encode(videoId.trim().take(128))}")
            val safeVideo = videoUrl.trim()
            if (safeVideo.startsWith("https://") || safeVideo.startsWith("http://")) {
                add("v=${encode(safeVideo.take(1500))}")
            }
        }
        return if (params.isEmpty()) "vyora://watch" else "vyora://watch?${params.joinToString("&")}"
    }

    fun buildShareMessage(
        video: VideoPost,
        settings: AdminSettings
    ): String {
        val workerOrigin = settings.resolvedPaymentWorkerBaseUrl()
        val hasWorker = workerOrigin.startsWith("https://")
        val dlUrl = settings.resolvedApkDownloadUrl()
        val watchUrl = buildWatchWebUrl(
            video = video,
            baseUrl = workerOrigin,
            fallbackDownloadUrl = if (hasWorker) "" else dlUrl
        )
        val caption = video.caption.trim().take(160)
        return buildString {
            if (caption.isNotEmpty()) {
                append(caption)
                append("\n")
            }
            append(watchUrl)
            if (!hasWorker && dlUrl.startsWith("https://")) {
                append("\n")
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

        val isWatchUri = (scheme == "vyora" && host == "watch") ||
            ((scheme == "https" || scheme == "http") &&
                (host == "vyora.app" || host == "www.vyora.app" || host.endsWith(".workers.dev")) &&
                path.startsWith("/watch"))
        if (!isWatchUri) return null

        val queryMap = parseQuery(uri.rawQuery.orEmpty())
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
