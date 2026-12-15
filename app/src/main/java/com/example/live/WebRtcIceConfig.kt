package com.example.live

import com.example.BuildConfig
import livekit.org.webrtc.PeerConnection

data class TurnServerSpec(
    val urls: List<String>,
    val username: String = "",
    val credential: String = ""
)

/**
 * Provides STUN + TURN ICE server configuration for WebRTC live streaming across
 * heterogeneous NATs, cellular carriers (4G/5G CGNAT), and Wi-Fi networks.
 * Supports optional dedicated TURN overrides via `.env` / AI Studio Secrets:
 * - WEBRTC_TURN_URL (comma-separated turn:/turns: URLs)
 * - WEBRTC_TURN_USERNAME
 * - WEBRTC_TURN_CREDENTIAL
 */
object WebRtcIceConfig {

    private val defaultStunUrls = listOf(
        "stun:stun.l.google.com:19302",
        "stun:stun1.l.google.com:19302",
        "stun:stun2.l.google.com:19302",
        "stun:stun3.l.google.com:19302",
        "stun:stun.stunprotocol.org:3478",
        "stun:stun.relay.metered.ca:80"
    )

    // Public OpenRelay & Metered TURN servers (UDP + TCP 80/443 + TLS 443) as zero-config fallback
    private val fallbackPublicTurn = TurnServerSpec(
        urls = listOf(
            "turn:openrelay.metered.ca:80",
            "turn:openrelay.metered.ca:80?transport=tcp",
            "turn:openrelay.metered.ca:443",
            "turns:openrelay.metered.ca:443?transport=tcp",
            "turn:relay.metered.ca:80",
            "turn:relay.metered.ca:443?transport=tcp"
        ),
        username = "openrelayproject",
        credential = "openrelayproject"
    )

    internal fun isUnconfiguredPlaceholder(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        return clean.isEmpty() ||
            clean.startsWith("YOUR_", ignoreCase = true) ||
            clean.equals("null", ignoreCase = true)
    }

    fun parseCustomTurnSpec(
        rawUrls: String?,
        rawUsername: String?,
        rawCredential: String?
    ): TurnServerSpec? {
        if (isUnconfiguredPlaceholder(rawUrls)) return null
        val urls = rawUrls.orEmpty()
            .split(',', ';', '\n')
            .map { it.trim() }
            .filter {
                it.startsWith("turn:", ignoreCase = true) ||
                    it.startsWith("turns:", ignoreCase = true) ||
                    it.startsWith("stun:", ignoreCase = true)
            }
            .distinct()
        if (urls.isEmpty()) return null
        val user = if (isUnconfiguredPlaceholder(rawUsername)) "" else rawUsername.orEmpty().trim()
        val cred = if (isUnconfiguredPlaceholder(rawCredential)) "" else rawCredential.orEmpty().trim()
        return TurnServerSpec(urls = urls, username = user, credential = cred)
    }

    fun resolveIceServerDescriptors(
        customTurnUrls: String? = readBuildConfigField("WEBRTC_TURN_URL"),
        customTurnUsername: String? = readBuildConfigField("WEBRTC_TURN_USERNAME"),
        customTurnCredential: String? = readBuildConfigField("WEBRTC_TURN_CREDENTIAL")
    ): List<TurnServerSpec> {
        val list = mutableListOf<TurnServerSpec>()
        parseCustomTurnSpec(customTurnUrls, customTurnUsername, customTurnCredential)?.let { list.add(it) }
        defaultStunUrls.forEach { stunUrl ->
            list.add(TurnServerSpec(urls = listOf(stunUrl)))
        }
        list.add(fallbackPublicTurn)
        return list
    }

    fun buildIceServers(): List<PeerConnection.IceServer> {
        return resolveIceServerDescriptors().mapNotNull { spec ->
            runCatching {
                val builder = PeerConnection.IceServer.builder(spec.urls)
                if (spec.username.isNotBlank()) {
                    builder.setUsername(spec.username)
                }
                if (spec.credential.isNotBlank()) {
                    builder.setPassword(spec.credential)
                }
                builder.createIceServer()
            }.getOrNull()
        }
    }

    private fun readBuildConfigField(name: String): String {
        return runCatching {
            val field = BuildConfig::class.java.getField(name)
            (field.get(null) as? String).orEmpty()
        }.getOrDefault("")
    }
}
