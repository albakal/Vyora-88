package com.example.util

import com.example.data.model.AdminSettings
import com.example.data.model.CloudStoragePool
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

object ChatRoomShareLinkBuilder {

    fun resolveChatOrigin(
        settings: AdminSettings,
        storagePools: List<CloudStoragePool> = emptyList(),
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
        }
        return candidates.firstNotNullOfOrNull { candidate ->
            VideoShareLinkBuilder.normalizeWorkerOrigin(candidate).takeIf { it.isNotEmpty() }
        }.orEmpty()
    }

    fun resolveRoomOrigin(
        settings: AdminSettings,
        storagePools: List<CloudStoragePool> = emptyList(),
        fallbackWorkerUrl: String = ""
    ): String = resolveChatOrigin(settings, storagePools, fallbackWorkerUrl)

    fun buildRoomDirectLink(
        roomId: String,
        roomName: String = "",
        baseUrl: String = "",
        fallbackDownloadUrl: String = AdminSettings.DEFAULT_APK_DOWNLOAD_URL
    ): String {
        val cleanId = roomId.trim().take(128).ifBlank { "room_global" }
        val cleanOrigin = VideoShareLinkBuilder.normalizeWorkerOrigin(baseUrl)
        val safeName = roomName.trim().take(80)
        val encodedName = if (safeName.isNotBlank()) {
            runCatching { URLEncoder.encode(safeName, "UTF-8") }.getOrDefault(safeName)
        } else ""

        if (cleanOrigin.isNotBlank()) {
            return if (encodedName.isNotBlank()) {
                "$cleanOrigin/chat/room/$cleanId?name=$encodedName"
            } else {
                "$cleanOrigin/chat/room/$cleanId"
            }
        }

        // When no Worker origin is configured, NEVER route to vyora.app (which is an unowned/redirecting domain giving 404).
        // Link safely to the official APK release URL with room metadata so the user downloads/opens the app directly.
        val apkUrl = fallbackDownloadUrl.trim().takeIf { VideoShareLinkBuilder.isValidPlayableWebUrl(it) }
            ?: AdminSettings.DEFAULT_APK_DOWNLOAD_URL
        val sep = if ('?' in apkUrl) '&' else '?'
        return if (encodedName.isNotBlank()) {
            "${apkUrl}${sep}vyora_room=$cleanId&name=$encodedName"
        } else {
            "${apkUrl}${sep}vyora_room=$cleanId"
        }
    }

    fun buildRoomShareMessage(
        roomId: String,
        roomName: String,
        directLink: String,
        customSchemeLink: String = "vyora://chat/room/${roomId.trim()}",
        fallbackDownloadUrl: String = ""
    ): String {
        val displayName = roomName.trim().ifBlank { "غرفة الشات العامة" }
        val cleanRoomId = roomId.trim().ifBlank { "room_global" }
        return buildString {
            append("انضم إلينا الآن في غرفة شات فيورا ($displayName) 🌸\n")
            if (directLink.isNotBlank() && (directLink.startsWith("https://") || directLink.startsWith("http://"))) {
                append("🔗 رابط الدخول المباشر:\n$directLink\n")
            }
            append("📲 فتح فوري في التطبيق:\nvyora://chat/room/$cleanRoomId")
            val dl = fallbackDownloadUrl.trim()
            if (dl.startsWith("https://") && dl != directLink) {
                append("\n📥 تنزيل تطبيق فيورا (APK):\n$dl")
            }
        }.trim()
    }

    fun extractRoomIdFromUri(rawUri: String?): String? {
        if (rawUri.isNullOrBlank()) return null
        val clean = rawUri.trim()

        // 1. Check custom scheme: vyora://chat/... or vyora://chatroom/...
        if (clean.startsWith("vyora://", ignoreCase = true)) {
            val withoutScheme = clean.substring("vyora://".length)
            val host = withoutScheme.substringBefore('/').substringBefore('?')
            val path = if ('/' in withoutScheme) withoutScheme.substringAfter('/').substringBefore('?') else ""
            val query = if ('?' in withoutScheme) withoutScheme.substringAfter('?') else ""

            if (host.equals("chat", ignoreCase = true) || host.equals("chatroom", ignoreCase = true)) {
                if (path.startsWith("room/", ignoreCase = true)) {
                    val rawId = path.substring("room/".length).substringBefore('/')
                    val id = decode(rawId).trim().take(128)
                    if (id.isNotEmpty()) return id
                }
                if (path.startsWith("rooms/", ignoreCase = true)) {
                    val rawId = path.substring("rooms/".length).substringBefore('/')
                    val id = decode(rawId).trim().take(128)
                    if (id.isNotEmpty()) return id
                }
                if (path.isNotEmpty() && !path.contains("/")) {
                    val id = decode(path).trim().take(128)
                    if (id.isNotEmpty() && !id.equals("room", ignoreCase = true) && !id.equals("rooms", ignoreCase = true)) {
                        return id
                    }
                }
                val queryParams = parseQueryParams(query)
                val idFromQuery = queryParams["vyora_room"]
                    ?: queryParams["roomId"]
                    ?: queryParams["room"]
                    ?: queryParams["id"]
                if (!idFromQuery.isNullOrBlank()) {
                    val id = decode(idFromQuery).trim().take(128)
                    if (id.isNotEmpty()) return id
                }
            }
        }

        // 2. Check https/http URLs: Worker /chat/room/{roomId}, /chatroom/{roomId}, or ?vyora_room=...
        val uri = runCatching { URI(clean) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http" && scheme != "vyora") return null

        val host = uri.host?.lowercase().orEmpty()
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery.orEmpty()
        val queryParams = parseQueryParams(query)

        // Allow vyora_room query parameter on ANY valid web link (including APK download fallback URLs)
        val vyoraRoomParam = queryParams["vyora_room"]?.let { decode(it).trim().take(128) }.orEmpty()
        if (vyoraRoomParam.isNotEmpty()) {
            return vyoraRoomParam
        }

        val isKnownHost = host == "vyora.app" ||
            host == "www.vyora.app" ||
            host.endsWith(".workers.dev") ||
            host.endsWith(".web.app") ||
            host.endsWith(".firebaseapp.com") ||
            host.endsWith(".run.app") ||
            host == "127.0.0.1" ||
            host == "localhost"

        val hasChatPath = clean.contains("/chat/room/", ignoreCase = true) ||
            clean.contains("/chat/rooms/", ignoreCase = true) ||
            clean.contains("/chatroom/", ignoreCase = true)

        if (!isKnownHost && !hasChatPath) return null

        val pathSegments = path.split('/').filter { it.isNotBlank() }
        // /v1/chat/room/{roomId} or /api/chat/room/{roomId}
        if (pathSegments.size >= 4 &&
            (pathSegments[0].equals("v1", ignoreCase = true) || pathSegments[0].equals("api", ignoreCase = true)) &&
            pathSegments[1].equals("chat", ignoreCase = true) &&
            (pathSegments[2].equals("room", ignoreCase = true) || pathSegments[2].equals("rooms", ignoreCase = true))
        ) {
            val id = decode(pathSegments[3]).trim().take(128)
            if (id.isNotEmpty()) return id
        }

        // /chat/room/{roomId} or /chat/rooms/{roomId}
        if (pathSegments.size >= 3 && pathSegments[0].equals("chat", ignoreCase = true) &&
            (pathSegments[1].equals("room", ignoreCase = true) || pathSegments[1].equals("rooms", ignoreCase = true))
        ) {
            val id = decode(pathSegments[2]).trim().take(128)
            if (id.isNotEmpty()) return id
        }

        // /chat/{roomId} or /chatroom/{roomId} or /chatrooms/{roomId}
        if (pathSegments.size >= 2 &&
            (pathSegments[0].equals("chat", ignoreCase = true) ||
                pathSegments[0].equals("chatroom", ignoreCase = true) ||
                pathSegments[0].equals("chatrooms", ignoreCase = true))
        ) {
            val candidate = if (pathSegments.size >= 3 &&
                (pathSegments[1].equals("room", ignoreCase = true) || pathSegments[1].equals("rooms", ignoreCase = true))
            ) {
                pathSegments[2]
            } else {
                pathSegments[1]
            }
            val id = decode(candidate).trim().take(128)
            if (id.isNotEmpty() && !id.equals("room", ignoreCase = true) && !id.equals("rooms", ignoreCase = true)) {
                return id
            }
        }

        // Query parameters: roomId, room, r, id
        val idFromQuery = queryParams["roomId"]
            ?: queryParams["room"]
            ?: queryParams["r"]
            ?: queryParams["id"]

        if (!idFromQuery.isNullOrBlank()) {
            val id = decode(idFromQuery).trim().take(128)
            if (id.isNotEmpty()) return id
        }

        return null
    }

    fun extractRoomIdFromClipboardText(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val trimmed = text.trim()

        val tokenMatch = Regex("vyora-chatroom:([A-Za-z0-9_-]{1,128})").find(trimmed)
        if (tokenMatch != null) {
            val id = tokenMatch.groupValues.getOrNull(1)?.trim().orEmpty().take(128)
            if (id.isNotEmpty()) return id
        }

        val direct = extractRoomIdFromUri(trimmed)
        if (direct != null) return direct

        val urlMatches = Regex("(vyora://(?:chat|chatroom)[^\\s]+|https?://[^\\s]+)", RegexOption.IGNORE_CASE).findAll(trimmed)
        for (match in urlMatches) {
            val id = extractRoomIdFromUri(match.value)
            if (!id.isNullOrBlank()) return id
        }

        val match = Regex("""https?://[^\s]+/chat/room/([a-zA-Z0-9_\-]+)""", RegexOption.IGNORE_CASE).find(trimmed)
        if (match != null) {
            val candidate = match.groupValues.getOrNull(1)?.trim().orEmpty().take(128)
            if (candidate.isNotEmpty()) return candidate
        }

        val schemeMatch = Regex("""vyora://chat(?:/room)?/([a-zA-Z0-9_\-]+)""", RegexOption.IGNORE_CASE).find(trimmed)
        if (schemeMatch != null) {
            val candidate = schemeMatch.groupValues.getOrNull(1)?.trim().orEmpty().take(128)
            if (candidate.isNotEmpty()) return candidate
        }

        return null
    }

    private fun parseQueryParams(query: String?): Map<String, String> {
        if (query.isNullOrBlank()) return emptyMap()
        return query.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = decode(pair.substring(0, idx)).trim()
                val value = pair.substring(idx + 1).trim()
                key to value
            } else null
        }.toMap()
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
