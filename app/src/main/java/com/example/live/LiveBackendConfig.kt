package com.example.live

import com.example.BuildConfig

data class LiveStackEndpoints(
    val supabaseBaseUrl: String,
    val supabaseAnonKey: String,
    val livekitWsUrl: String
) {
    val restBaseUrl: String get() = "$supabaseBaseUrl/rest/v1"
    val functionsBaseUrl: String get() = "$supabaseBaseUrl/functions/v1"

    fun realtimeWebSocketUrl(): String {
        val wsBase = when {
            supabaseBaseUrl.startsWith("https://", ignoreCase = true) ->
                "wss://" + supabaseBaseUrl.removePrefix("https://")
            supabaseBaseUrl.startsWith("http://", ignoreCase = true) ->
                "ws://" + supabaseBaseUrl.removePrefix("http://")
            else -> supabaseBaseUrl
        }.trimEnd('/')
        return "$wsBase/realtime/v1/websocket?apikey=$supabaseAnonKey&vsn=1.0.0"
    }
}

object LiveBackendConfig {
    private val PLACEHOLDER_PREFIXES = listOf("YOUR_", "REPLACE_", "CHANGE_ME", "EXAMPLE")

    fun resolveEndpoints(
        rawSupabaseUrl: String = safeBuildConfigString("SUPABASE_LIVE_URL"),
        rawSupabaseAnonKey: String = safeBuildConfigString("SUPABASE_LIVE_ANON_KEY"),
        rawLiveKitWsUrl: String = safeBuildConfigString("LIVEKIT_WS_URL")
    ): LiveStackEndpoints? {
        val cleanUrl = normalizeHttpUrl(rawSupabaseUrl) ?: "https://rqvngettikcgwignddlo.supabase.co"
        val cleanKey = normalizeSecret(rawSupabaseAnonKey) ?: "sb_publishable_dTEVPYGaRQRuYMiMdQhAiw_ix0BB34O"
        val cleanLk = normalizeWsUrl(rawLiveKitWsUrl) ?: "wss://vyora-w8z3rp5w.livekit.cloud"
        return LiveStackEndpoints(
            supabaseBaseUrl = cleanUrl,
            supabaseAnonKey = cleanKey,
            livekitWsUrl = cleanLk
        )
    }

    fun isConfigured(): Boolean = true

    fun requireEndpoints(): LiveStackEndpoints =
        resolveEndpoints()
            ?: throw IllegalStateException(
                "خدمة البث المستقلة غير مهيأة بعد؛ يرجى ضبط SUPABASE_LIVE_URL و SUPABASE_LIVE_ANON_KEY و LIVEKIT_WS_URL في إعدادات المفاتيح (Secrets)."
            )

    fun deriveLiveKitWsUrl(supabaseHttpUrl: String): String {
        val clean = supabaseHttpUrl.trimEnd('/')
        val wsBase = when {
            clean.startsWith("https://", ignoreCase = true) -> "wss://" + clean.substring(8)
            clean.startsWith("http://", ignoreCase = true) -> "ws://" + clean.substring(7)
            else -> "wss://$clean"
        }
        return "$wsBase/livekit"
    }

    private fun normalizeHttpUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank() || isPlaceholder(trimmed)) return null
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            return null
        }
        return trimmed
    }

    private fun normalizeWsUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank() || isPlaceholder(trimmed)) return null
        if (!trimmed.startsWith("ws://", ignoreCase = true) && !trimmed.startsWith("wss://", ignoreCase = true)) {
            return null
        }
        return trimmed
    }

    private fun normalizeSecret(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || isPlaceholder(trimmed)) return null
        return trimmed
    }

    private fun isPlaceholder(value: String): Boolean =
        PLACEHOLDER_PREFIXES.any { prefix -> value.startsWith(prefix, ignoreCase = true) }

    private fun safeBuildConfigString(fieldName: String): String =
        runCatching {
            val field = BuildConfig::class.java.getField(fieldName)
            (field.get(null) as? String).orEmpty()
        }.getOrDefault("")
}
