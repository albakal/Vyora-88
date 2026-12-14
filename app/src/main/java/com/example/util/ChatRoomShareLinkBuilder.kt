package com.example.util

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

object ChatRoomShareLinkBuilder {

    const val FALLBACK_WEB_ORIGIN = "https://vyora.app"

    fun buildRoomDirectLink(
        roomId: String,
        roomName: String = "",
        baseUrl: String = ""
    ): String {
        val cleanId = roomId.trim().take(128).ifBlank { "room_global" }
        val origin = if (baseUrl.isNotBlank() && baseUrl.startsWith("https://")) {
            baseUrl.trimEnd('/')
        } else {
            FALLBACK_WEB_ORIGIN
        }
        val safeName = roomName.trim().take(80)
        return if (safeName.isNotBlank()) {
            val encodedName = runCatching { URLEncoder.encode(safeName, "UTF-8") }.getOrDefault(safeName)
            "$origin/chat/room/$cleanId?name=$encodedName"
        } else {
            "$origin/chat/room/$cleanId"
        }
    }

    fun buildRoomShareMessage(
        roomId: String,
        roomName: String,
        directLink: String
    ): String {
        val displayName = roomName.trim().ifBlank { "غرفة الشات العامة" }
        return "انضم إلينا الآن في غرفة شات فيورا ($displayName) 🌸\nرابط الدخول المباشر للغرفة:\n$directLink"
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
                // Check path like room/{id} or rooms/{id}
                if (path.startsWith("room/", ignoreCase = true)) {
                    val id = path.substring("room/".length).trim().take(128)
                    if (id.isNotEmpty()) return id
                }
                if (path.startsWith("rooms/", ignoreCase = true)) {
                    val id = path.substring("rooms/".length).trim().take(128)
                    if (id.isNotEmpty()) return id
                }
                if (path.isNotEmpty() && !path.contains("/")) {
                    return path.trim().take(128)
                }
                // Check query parameters
                val queryParams = parseQueryParams(query)
                val idFromQuery = queryParams["roomId"] ?: queryParams["room"] ?: queryParams["id"]
                if (!idFromQuery.isNullOrBlank()) {
                    return idFromQuery.trim().take(128)
                }
            }
        }

        // 2. Check https URLs: https://vyora.app/chat/room/{roomId} or query params
        val uri = runCatching { URI(clean) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path.orEmpty()
        val query = uri.rawQuery.orEmpty()

        val isKnownHost = host == "vyora.app" ||
            host == "www.vyora.app" ||
            host.endsWith(".workers.dev") ||
            host == "127.0.0.1" ||
            host == "localhost"

        if (!isKnownHost && !clean.contains("/chat/room/", ignoreCase = true)) return null

        val pathSegments = path.split('/').filter { it.isNotBlank() }
        // /chat/room/{roomId} or /chat/rooms/{roomId}
        if (pathSegments.size >= 3 && pathSegments[0].equals("chat", ignoreCase = true) &&
            (pathSegments[1].equals("room", ignoreCase = true) || pathSegments[1].equals("rooms", ignoreCase = true))
        ) {
            val id = runCatching { URLDecoder.decode(pathSegments[2], "UTF-8") }.getOrDefault(pathSegments[2]).trim().take(128)
            if (id.isNotEmpty()) return id
        }

        // /chat/{roomId}
        if (pathSegments.size == 2 && pathSegments[0].equals("chat", ignoreCase = true)) {
            val id = runCatching { URLDecoder.decode(pathSegments[1], "UTF-8") }.getOrDefault(pathSegments[1]).trim().take(128)
            if (id.isNotEmpty() && id != "room" && id != "rooms") return id
        }

        // Query parameters: vyora_room, roomId, room
        val queryParams = parseQueryParams(query)
        val idFromQuery = queryParams["vyora_room"]
            ?: queryParams["roomId"]
            ?: queryParams["room"]
            ?: queryParams["r"]

        if (!idFromQuery.isNullOrBlank()) {
            val id = runCatching { URLDecoder.decode(idFromQuery, "UTF-8") }.getOrDefault(idFromQuery).trim().take(128)
            if (id.isNotEmpty()) return id
        }

        return null
    }

    fun extractRoomIdFromClipboardText(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val trimmed = text.trim()

        val direct = extractRoomIdFromUri(trimmed)
        if (direct != null) return direct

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
                val key = pair.substring(0, idx).trim()
                val value = pair.substring(idx + 1).trim()
                key to value
            } else null
        }.toMap()
    }
}
