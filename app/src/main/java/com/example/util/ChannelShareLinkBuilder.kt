package com.example.util

import com.example.data.model.AdminSettings
import com.example.data.model.CloudStoragePool
import com.example.data.model.QuranRadioDefaults
import com.example.data.model.VyoraChannel
import com.example.data.model.VyoraNewsDefaults
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

data class SharedChannelDeepLink(
    val channelId: String = "",
    val slug: String = "",
    val name: String = "",
    val openChannelsDirectory: Boolean = false
)

object ChannelShareLinkBuilder {

    fun generateChannelSlug(name: String, channelId: String): String {
        val cleanId = channelId.trim()
        if (cleanId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) return "quran-radio"
        if (cleanId == VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID) return "vyora-news"

        val asciiName = name.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(28)
            .trim('-')

        val idAlnum = cleanId.lowercase().replace(Regex("[^a-z0-9]"), "")
        val idSuffix = when {
            idAlnum.length >= 6 -> idAlnum.takeLast(6)
            idAlnum.isNotEmpty() -> idAlnum
            else -> shortHexHash(name.ifBlank { "vyora-tv" }, 6)
        }

        return if (asciiName.isNotBlank()) {
            "${asciiName}-${idSuffix}".take(48).trim('-')
        } else {
            "tv-${idSuffix}".take(48)
        }
    }

    fun sanitizeSlug(rawSlug: String, fallbackName: String, channelId: String): String {
        val clean = rawSlug.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9-]+"), "-")
            .trim('-')
            .take(48)
            .trim('-')
        return if (clean.length >= 3) clean else generateChannelSlug(fallbackName, channelId)
    }

    fun resolveChannelOrigin(
        settings: AdminSettings,
        storagePools: List<CloudStoragePool> = emptyList(),
        fallbackWorkerUrl: String = ""
    ): String = VideoShareLinkBuilder.resolveWatchOrigin(
        settings = settings,
        storagePools = storagePools,
        videoUrl = "",
        fallbackWorkerUrl = fallbackWorkerUrl
    )

    @JvmOverloads
    fun buildChannelWebUrl(
        channelId: String,
        channelName: String,
        category: String = "",
        smartSlug: String = "",
        baseUrl: String = "",
        fallbackDownloadUrl: String = ""
    ): String {
        val cleanId = channelId.trim().take(128)
        if (cleanId.isBlank()) return AdminSettings.DEFAULT_APK_DOWNLOAD_URL
        val resolvedSlug = sanitizeSlug(smartSlug, channelName, cleanId)
        val cleanOrigin = VideoShareLinkBuilder.normalizeWorkerOrigin(baseUrl)
        val safeDl = fallbackDownloadUrl.trim()

        if (cleanOrigin.isBlank()) {
            val apkUrl = safeDl.takeIf { VideoShareLinkBuilder.isValidPlayableWebUrl(it) }
                ?: AdminSettings.DEFAULT_APK_DOWNLOAD_URL
            val sep = if ('?' in apkUrl) '&' else '?'
            return "${apkUrl}${sep}vyora_ch=${encode(cleanId)}&vyora_slug=${encode(resolvedSlug)}"
        }

        val params = buildList {
            add("cid=${encode(cleanId)}")
            val safeName = channelName.trim()
            if (safeName.isNotBlank()) {
                add("n=${encode(safeName.take(90))}")
            }
            val safeCategory = category.trim()
            if (safeCategory.isNotBlank()) {
                add("c=${encode(safeCategory.take(40))}")
            }
            if (safeDl.startsWith("https://") && safeDl != AdminSettings.DEFAULT_APK_DOWNLOAD_URL) {
                add("dl=${encode(safeDl.take(500))}")
            }
        }
        return "$cleanOrigin/channel/${encode(resolvedSlug)}?${params.joinToString("&")}"
    }

    @JvmOverloads
    fun resolveDirectChannelLink(
        channel: VyoraChannel,
        settings: AdminSettings,
        storagePools: List<CloudStoragePool> = emptyList(),
        fallbackWorkerUrl: String = ""
    ): String {
        val origin = resolveChannelOrigin(
            settings = settings,
            storagePools = storagePools,
            fallbackWorkerUrl = fallbackWorkerUrl
        )
        val slug = channel.resolvedSmartSlug()
        val stored = channel.smartLinkUrl.trim()
        if (origin.isNotBlank()) {
            if (stored.startsWith("$origin/channel/", ignoreCase = true) &&
                stored.contains("cid=${encode(channel.id.trim())}")
            ) {
                return stored
            }
            return buildChannelWebUrl(
                channelId = channel.id,
                channelName = channel.name,
                category = channel.category,
                smartSlug = slug,
                baseUrl = origin,
                fallbackDownloadUrl = settings.resolvedApkDownloadUrl()
            )
        }
        if (VideoShareLinkBuilder.isValidPlayableWebUrl(stored)) {
            return stored
        }
        return buildChannelWebUrl(
            channelId = channel.id,
            channelName = channel.name,
            category = channel.category,
            smartSlug = slug,
            baseUrl = "",
            fallbackDownloadUrl = settings.resolvedApkDownloadUrl()
        )
    }

    fun buildCustomSchemeChannelUri(
        channelId: String,
        slug: String = ""
    ): String {
        val cleanId = channelId.trim().take(128)
        val cleanSlug = slug.trim().take(64)
        val params = buildList {
            if (cleanId.isNotBlank()) add("cid=${encode(cleanId)}")
            if (cleanSlug.isNotBlank()) add("slug=${encode(cleanSlug)}")
        }
        return if (params.isEmpty()) "vyora://channel" else "vyora://channel?${params.joinToString("&")}"
    }

    @JvmOverloads
    fun buildShareMessage(
        channel: VyoraChannel,
        settings: AdminSettings,
        storagePools: List<CloudStoragePool> = emptyList(),
        fallbackWorkerUrl: String = "",
        isArabic: Boolean = true
    ): String {
        val directUrl = resolveDirectChannelLink(
            channel = channel,
            settings = settings,
            storagePools = storagePools,
            fallbackWorkerUrl = fallbackWorkerUrl
        )
        val cleanName = channel.name.trim().ifBlank { "VYORA TV" }
        val cleanDesc = channel.description.trim().take(120)
        return buildString {
            if (isArabic) {
                append("📺 شاهد قناة ")
                append(cleanName)
                append(" مباشرة على VYORA TV")
            } else {
                append("📺 Watch ")
                append(cleanName)
                append(" live on VYORA TV")
            }
            if (cleanDesc.isNotBlank()) {
                append("\n")
                append(cleanDesc)
            }
            append("\n")
            append(directUrl)
        }
    }

    fun extractChannelTargetFromUri(rawUri: String?): SharedChannelDeepLink? {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.rawPath.orEmpty()
        val pathLower = path.lowercase()
        val queryMap = parseQuery(uri.rawQuery.orEmpty())

        val vyoraChParam = queryMap["vyora_ch"]?.trim().orEmpty().take(128)
        if (vyoraChParam.isNotBlank() && (scheme == "https" || scheme == "http" || scheme == "vyora")) {
            val slug = queryMap["vyora_slug"]?.trim().orEmpty().take(64)
            val name = (queryMap["n"] ?: queryMap["name"]).orEmpty().trim().take(90)
            return SharedChannelDeepLink(channelId = vyoraChParam, slug = slug, name = name)
        }

        val isKnownHost = host == "vyora.app" ||
            host == "www.vyora.app" ||
            host.endsWith(".workers.dev") ||
            host.endsWith(".web.app") ||
            host.endsWith(".firebaseapp.com") ||
            host.endsWith(".run.app")

        val isChannelPath = pathLower == "/channel" ||
            pathLower.startsWith("/channel/") ||
            pathLower == "/channels" ||
            pathLower.startsWith("/channels/") ||
            pathLower == "/tv" ||
            pathLower.startsWith("/tv/") ||
            pathLower == "/live" ||
            pathLower.startsWith("/live/")
        val isRootPath = pathLower.isEmpty() || pathLower == "/"
        val hasChannelQueryKeys = queryMap.containsKey("cid") ||
            queryMap.containsKey("channelId") ||
            queryMap.containsKey("vyora_ch")

        val isCustomChannelScheme = scheme == "vyora" &&
            (host == "channel" || host == "channels" || host == "tv")
        val isWebChannelUri = (scheme == "https" || scheme == "http") &&
            ((isChannelPath && (isKnownHost || hasChannelQueryKeys)) ||
                (isRootPath && hasChannelQueryKeys))

        if (!isCustomChannelScheme && !isWebChannelUri) return null

        val pathTail = extractChannelPathTail(path)
        val cid = (queryMap["cid"] ?: queryMap["channelId"] ?: queryMap["id"]).orEmpty().trim().take(128)
        val slug = (queryMap["slug"] ?: pathTail).trim().take(64)
        val name = (queryMap["n"] ?: queryMap["name"]).orEmpty().trim().take(90)
        if (cid.isBlank() && slug.isBlank()) {
            val isDirectoryHost = host == "channels" || host == "tv" || host == "channel"
            val isDirectoryPath = pathLower == "/channels" || pathLower == "/tv" || pathLower == "/live" || pathLower == "/channel"
            if (isCustomChannelScheme && isDirectoryHost) {
                return SharedChannelDeepLink(openChannelsDirectory = true)
            }
            if ((scheme == "https" || scheme == "http") && isDirectoryPath && isKnownHost) {
                return SharedChannelDeepLink(openChannelsDirectory = true)
            }
            return null
        }
        return SharedChannelDeepLink(channelId = cid, slug = slug, name = name)
    }

    private fun extractChannelPathTail(rawPath: String): String {
        val lower = rawPath.lowercase()
        val prefixes = listOf("/channel/", "/channels/", "/tv/", "/live/")
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                val seg = rawPath.substring(prefix.length).split('/').firstOrNull().orEmpty()
                return decode(seg).trim().take(64)
            }
        }
        return ""
    }

    fun extractChannelIdFromClipboardText(rawText: String?): SharedChannelDeepLink? {
        val trimmed = rawText?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val prefixMatch = Regex("vyora-channel:([A-Za-z0-9_-]{3,128})").find(trimmed)
        if (prefixMatch != null) {
            return SharedChannelDeepLink(channelId = prefixMatch.groupValues[1].trim())
        }
        val urlMatches = Regex("(vyora://(?:channel|channels|tv)[^\\s]+|https?://[^\\s]+)").findAll(trimmed)
        for (match in urlMatches) {
            val target = extractChannelTargetFromUri(match.value)
            if (target != null) return target
        }
        return null
    }

    private fun shortHexHash(input: String, len: Int): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(len)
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
