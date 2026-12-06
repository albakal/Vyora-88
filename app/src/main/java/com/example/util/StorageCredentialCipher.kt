package com.example.util

import android.content.Context
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM encryption helper for dynamic VYORA storage database credentials
 * ("Service URL" & "Security Key") stored in Firestore `storage_pools`.
 *
 * Uses a runtime-derived 256-bit key (preferring `BuildConfig.STORAGE_ENCRYPTION_KEY` from
 * AI Studio Secrets when provided, or Firebase project + package configuration metadata) so no
 * plaintext credentials are ever written to Firestore and no literal secret is hardcoded.
 */
object StorageCredentialCipher {
    private const val ENC_PREFIX = "enc_v1:"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()
    private val b64Encoder = Base64.getUrlEncoder().withoutPadding()
    private val b64Decoder = Base64.getUrlDecoder()

    fun isEncryptedPayload(value: String): Boolean = value.trim().startsWith(ENC_PREFIX)

    fun encrypt(
        plaintext: String,
        poolId: String,
        context: Context? = null,
        secretOverride: String? = null
    ): String {
        val clean = plaintext.trim()
        require(clean.isNotEmpty()) { "Credential value cannot be empty" }
        val key = deriveAesKey(context = context, secretOverride = secretOverride)
        val iv = ByteArray(GCM_IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val aad = poolId.trim().toByteArray(Charsets.UTF_8)
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
        return "$ENC_PREFIX${b64Encoder.encodeToString(iv)}:${b64Encoder.encodeToString(ciphertext)}"
    }

    fun decrypt(
        payload: String,
        poolId: String,
        context: Context? = null,
        secretOverride: String? = null
    ): String {
        val clean = payload.trim()
        require(clean.startsWith(ENC_PREFIX)) { "Unsupported encrypted payload prefix" }
        val body = clean.removePrefix(ENC_PREFIX)
        val sepIdx = body.indexOf(':')
        require(sepIdx > 0 && sepIdx < body.length - 1) { "Malformed encrypted credential payload" }
        val iv = b64Decoder.decode(body.substring(0, sepIdx))
        val ciphertext = b64Decoder.decode(body.substring(sepIdx + 1))
        require(iv.size == GCM_IV_LENGTH_BYTES) { "Invalid IV size" }

        val key = deriveAesKey(context = context, secretOverride = secretOverride)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val aad = poolId.trim().toByteArray(Charsets.UTF_8)
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    fun maskServiceUrl(rawUrl: String): String {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return ""
        return runCatching {
            val uri = URI(clean)
            val scheme = uri.scheme?.lowercase().orEmpty().ifBlank { "https" }
            val host = uri.host.orEmpty()
            if (host.isBlank()) return@runCatching "$scheme://•••"
            val maskedHost = if (host.length <= 16) {
                host
            } else {
                "${host.take(8)}•••${host.takeLast(10)}"
            }
            val portSuffix = if (uri.port > 0) ":${uri.port}" else ""
            "$scheme://$maskedHost$portSuffix"
        }.getOrDefault("https://•••")
    }

    fun maskApiKey(rawKey: String): String {
        val clean = rawKey.trim()
        if (clean.isEmpty()) return ""
        if (clean.length <= 8) return "••••••••"
        return "${clean.take(6)}••••${clean.takeLast(4)}"
    }

    private val KNOWN_ENDPOINT_SUFFIXES = listOf(
        "/v1/backup-storage/worker/upload",
        "/v1/backup-storage/uploads/init",
        "/v1/backup-storage/uploads",
        "/v1/backup-storage/files",
        "/v1/backup-storage/health",
        "/v1/backup-storage",
        "/api/worker/upload",
        "/api/uploads/init",
        "/api/uploads",
        "/api/files",
        "/api/health",
        "/api"
    )

    fun stripKnownEndpointSuffix(path: String): String {
        var current = path.trimEnd('/')
        val lower = current.lowercase()
        for (suffix in KNOWN_ENDPOINT_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                current = current.dropLast(suffix.length).trimEnd('/')
                break
            }
        }
        return current
    }

    fun normalizeAndValidateServiceUrl(
        rawUrl: String,
        allowLocalhost: Boolean = false
    ): String {
        val clean = rawUrl.trim().trimEnd('/').take(500)
        require(clean.isNotEmpty()) { "Service URL is required" }
        val uri = runCatching { URI(clean) }.getOrNull()
            ?: throw IllegalArgumentException("Invalid Service URL format")
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        require(host.isNotEmpty()) { "Service URL must include a valid host" }
        require(uri.userInfo.isNullOrBlank()) { "Service URL must not embed credentials in URL" }

        val isLoopbackHost = host == "localhost" || host == "127.0.0.1" || host == "::1"
        if (allowLocalhost && isLoopbackHost) {
            require(scheme == "https" || scheme == "http") { "Invalid protocol" }
        } else {
            require(scheme == "https") { "Service URL must start with https://" }
            require(!isDisallowedInternalHost(host)) { "Private or loopback host is not allowed for remote storage" }
        }
        val portSuffix = if (uri.port > 0) ":${uri.port}" else ""
        val cleanPath = stripKnownEndpointSuffix(uri.rawPath.orEmpty())
        return "$scheme://$host$portSuffix$cleanPath".trimEnd('/')
    }

    private fun isDisallowedInternalHost(host: String): Boolean {
        val clean = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (clean in setOf("localhost", "0.0.0.0", "::1") ||
            clean.endsWith(".local") ||
            clean.endsWith(".internal")
        ) return true
        val parsed = runCatching {
            if (clean.all { it.isDigit() || it == '.' } || clean.contains(':')) {
                InetAddress.getByName(clean)
            } else null
        }.getOrNull() ?: return false
        return when (parsed) {
            is Inet4Address -> parsed.isAnyLocalAddress || parsed.isLoopbackAddress || parsed.isSiteLocalAddress || parsed.isLinkLocalAddress
            is Inet6Address -> parsed.isAnyLocalAddress || parsed.isLoopbackAddress || parsed.isSiteLocalAddress || parsed.isLinkLocalAddress
            else -> false
        }
    }

    private fun deriveAesKey(context: Context?, secretOverride: String?): SecretKey {
        val configuredSecret = secretOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: runCatching { BuildConfig.STORAGE_ENCRYPTION_KEY.trim() }.getOrDefault("")
                .takeIf { it.isNotEmpty() && !it.startsWith("YOUR_") }

        val seedMaterial = if (configuredSecret != null) {
            "vyora-storage-cipher-v2:$configuredSecret"
        } else {
            val app = runCatching {
                if (context != null && FirebaseApp.getApps(context).isEmpty()) {
                    FirebaseApp.initializeApp(context)
                }
                FirebaseApp.getInstance()
            }.getOrNull()
            val projectId = app?.options?.projectId.orEmpty()
            val appId = app?.options?.applicationId.orEmpty()
            val bucket = app?.options?.storageBucket.orEmpty()
            val pkg = runCatching { context?.packageName ?: BuildConfig.APPLICATION_ID }.getOrDefault("com.example")
            "vyora-storage-cipher-fallback-v2:$pkg:$projectId:$appId:$bucket"
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(seedMaterial.toByteArray(Charsets.UTF_8))
        return SecretKeySpec(digest, "AES")
    }
}
