package com.example

import com.example.data.model.CloudStoragePool
import com.example.data.preferences.InMemoryUploadSessionStore
import com.example.data.remote.StorageHttpException
import com.example.data.remote.StorageMediaRepository
import com.example.data.remote.VyoraStorageClient
import com.example.util.StorageCredentialCipher
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

class MultiVyoraStoragePoolsTest {

    private lateinit var nodeAlpha: KeyProtectedVyoraNodeServer
    private lateinit var nodeBeta: KeyProtectedVyoraNodeServer

    @Before
    fun setup() {
        nodeAlpha = KeyProtectedVyoraNodeServer(requiredApiKey = "sec_alpha_pool_key_1111").also { it.start() }
        nodeBeta = KeyProtectedVyoraNodeServer(requiredApiKey = "sec_beta_pool_key_2222").also { it.start() }
    }

    @After
    fun teardown() {
        nodeAlpha.stop()
        nodeBeta.stop()
    }

    @Test
    fun `cipher encrypts AES-256-GCM credentials with pool AAD binding and rejects tampering or SSRF URLs`() {
        val poolId = "pool_vyora_alpha"
        val rawUrl = "https://storage-alpha.vyora.example/"
        val rawKey = "alpha_secret_token_987654"

        val encUrl1 = StorageCredentialCipher.encrypt(rawUrl, poolId)
        val encUrl2 = StorageCredentialCipher.encrypt(rawUrl, poolId)
        val encKey = StorageCredentialCipher.encrypt(rawKey, poolId)

        assertTrue(StorageCredentialCipher.isEncryptedPayload(encUrl1))
        assertTrue(StorageCredentialCipher.isEncryptedPayload(encKey))
        // Random 12-byte GCM IV guarantees distinct ciphertexts even for identical plaintext
        assertNotEquals(encUrl1, encUrl2)
        assertFalse(encUrl1.contains("storage-alpha"))
        assertFalse(encKey.contains("987654"))

        assertEquals(
            "https://storage-alpha.vyora.example/",
            StorageCredentialCipher.decrypt(encUrl1, poolId)
        )
        assertEquals(
            rawKey,
            StorageCredentialCipher.decrypt(encKey, poolId)
        )

        // Wrong poolId AAD must fail GCM tag verification
        try {
            StorageCredentialCipher.decrypt(encKey, "pool_vyora_other")
            fail("Expected decryption with mismatched poolId AAD to throw")
        } catch (_: Exception) {
        }

        // Tampered ciphertext must fail GCM tag verification
        val tampered = encKey.dropLast(3) + "XYZ"
        try {
            StorageCredentialCipher.decrypt(tampered, poolId)
            fail("Expected tampered GCM ciphertext to throw")
        } catch (_: Exception) {
        }

        // SSRF & protocol validation
        assertEquals(
            "https://node2.vyora-cdn.example",
            StorageCredentialCipher.normalizeAndValidateServiceUrl("https://node2.vyora-cdn.example/")
        )
        listOf(
            "http://insecure.vyora.example",
            "https://127.0.0.1:8080",
            "https://localhost/api",
            "https://169.254.169.254",
            "https://10.0.0.5"
        ).forEach { invalid ->
            try {
                StorageCredentialCipher.normalizeAndValidateServiceUrl(invalid)
                fail("Expected $invalid to be rejected")
            } catch (_: IllegalArgumentException) {
            }
        }

        val maskedUrl = StorageCredentialCipher.maskServiceUrl("https://very-long-vyora-storage-node.run.app")
        assertTrue(maskedUrl.contains("•••"))
        assertFalse(maskedUrl.contains("vyora-storage"))

        val maskedKey = StorageCredentialCipher.maskApiKey("alpha_secret_token_987654")
        assertEquals("alpha_••••7654", maskedKey)
    }

    @Test
    fun `multiple encrypted VYORA pools route to separate servers with failover while legacy pool keeps working`() = runBlocking {
        val p1Id = "pool_alpha_enc"
        val p2Id = "pool_beta_enc"

        val poolAlpha = CloudStoragePool(
            id = p1Id,
            label = "VYORA Node Alpha",
            provider = "vyora_backup",
            endpointUrl = "",
            encryptedServiceUrl = StorageCredentialCipher.encrypt(
                StorageCredentialCipher.normalizeAndValidateServiceUrl(nodeAlpha.baseUrl, allowLocalhost = true),
                p1Id
            ),
            encryptedApiKey = StorageCredentialCipher.encrypt("sec_alpha_pool_key_1111", p1Id),
            maskedServiceUrl = StorageCredentialCipher.maskServiceUrl(nodeAlpha.baseUrl),
            maskedApiKey = StorageCredentialCipher.maskApiKey("sec_alpha_pool_key_1111"),
            credentialsEncrypted = true,
            credentialMode = "direct_encrypted",
            capacityBytes = 10_000_000_000L,
            status = "active",
            priority = 1,
            alertThresholdPercent = 85
        )

        val poolBeta = CloudStoragePool(
            id = p2Id,
            label = "VYORA Node Beta",
            provider = "vyora_backup",
            endpointUrl = "",
            encryptedServiceUrl = StorageCredentialCipher.encrypt(
                StorageCredentialCipher.normalizeAndValidateServiceUrl(nodeBeta.baseUrl, allowLocalhost = true),
                p2Id
            ),
            encryptedApiKey = StorageCredentialCipher.encrypt("sec_beta_pool_key_2222", p2Id),
            maskedServiceUrl = StorageCredentialCipher.maskServiceUrl(nodeBeta.baseUrl),
            maskedApiKey = StorageCredentialCipher.maskApiKey("sec_beta_pool_key_2222"),
            credentialsEncrypted = true,
            credentialMode = "direct_encrypted",
            capacityBytes = 10_000_000_000L,
            status = "active",
            priority = 2,
            alertThresholdPercent = 85
        )

        val workerProxyPool = CloudStoragePool(
            id = "pool_worker_proxy",
            label = "VYORA Worker Proxy",
            provider = "vyora_backup",
            endpointUrl = "https://vyora-proxy.example.workers.dev",
            encryptedServiceUrl = StorageCredentialCipher.encrypt("https://node-c.vyora.example", "pool_worker_proxy"),
            encryptedApiKey = StorageCredentialCipher.encrypt("sec_gamma_9999", "pool_worker_proxy"),
            credentialsEncrypted = true,
            credentialMode = "worker_proxy",
            capacityBytes = 10_000_000_000L,
            status = "active",
            priority = 3
        )

        val legacyPool = CloudStoragePool(
            id = "pool_legacy_env",
            label = "Legacy VYORA Backup",
            provider = "vyora_backup",
            endpointUrl = "https://legacy-worker.example.workers.dev",
            credentialsEncrypted = false,
            credentialMode = "",
            capacityBytes = 10_000_000_000L,
            status = "active",
            priority = 4
        )

        assertTrue(poolAlpha.isConfigured())
        assertTrue(poolAlpha.hasCustomEncryptedCredentials())
        assertTrue(poolBeta.isConfigured())
        assertTrue(workerProxyPool.isConfigured())
        assertTrue(legacyPool.isConfigured())
        assertFalse(legacyPool.hasCustomEncryptedCredentials())

        // Resolve specs across direct encrypted, worker proxy, and legacy modes
        val alphaSpec = StorageMediaRepository.resolveVyoraConnectionSpec(poolAlpha)
        assertEquals(nodeAlpha.baseUrl, alphaSpec.directServiceUrl)
        assertEquals("sec_alpha_pool_key_1111", alphaSpec.apiKey)
        assertFalse(alphaSpec.isCustomWorkerPool)

        val betaSpec = StorageMediaRepository.resolveVyoraConnectionSpec(poolBeta)
        assertEquals(nodeBeta.baseUrl, betaSpec.directServiceUrl)
        assertEquals("sec_beta_pool_key_2222", betaSpec.apiKey)
        assertFalse(betaSpec.isCustomWorkerPool)

        val proxySpec = StorageMediaRepository.resolveVyoraConnectionSpec(workerProxyPool)
        assertEquals("https://vyora-proxy.example.workers.dev", proxySpec.endpointUrl)
        assertEquals("", proxySpec.apiKey)
        assertTrue(proxySpec.isCustomWorkerPool)

        val legacySpec = StorageMediaRepository.resolveVyoraConnectionSpec(legacyPool)
        assertEquals("https://legacy-worker.example.workers.dev", legacySpec.endpointUrl)
        assertEquals("", legacySpec.directServiceUrl)
        assertEquals("", legacySpec.apiKey)
        assertFalse(legacySpec.isCustomWorkerPool)

        val httpClient = OkHttpClient.Builder().build()
        val client = VyoraStorageClient(
            httpClient = httpClient,
            sessionStore = InMemoryUploadSessionStore(),
            authHeadersProvider = { mapOf("Authorization" to "Bearer fb_id_token_mock") }
        )

        // Check routes and headers across all 3 modes
        val alphaRoutes = client.resolveRoutes(alphaSpec)
        assertTrue(alphaRoutes.isDirectMode)
        assertEquals("${nodeAlpha.baseUrl}/api/worker/upload", alphaRoutes.directUploadUrl)
        val alphaHeaders = client.buildRequestHeaders(alphaSpec, alphaRoutes.isDirectMode)
        assertEquals("sec_alpha_pool_key_1111", alphaHeaders["X-VYORA-API-Key"])
        assertNull(alphaHeaders["Authorization"])

        val proxyRoutes = client.resolveRoutes(proxySpec)
        assertFalse(proxyRoutes.isDirectMode)
        assertEquals("https://vyora-proxy.example.workers.dev/v1/backup-storage/worker/upload?poolId=pool_worker_proxy&customPool=1", proxyRoutes.directUploadUrl)
        assertEquals("https://vyora-proxy.example.workers.dev/v1/backup-storage/cdn/p/pool_worker_proxy/fid1/vid.mp4", proxyRoutes.cdnFileUrl("fid1", "vid.mp4"))
        val proxyHeaders = client.buildRequestHeaders(proxySpec, proxyRoutes.isDirectMode)
        assertEquals("fb_id_token_mock", proxyHeaders["Authorization"]?.removePrefix("Bearer "))
        assertEquals("pool_worker_proxy", proxyHeaders["X-VYORA-Pool-Id"])
        assertEquals("1", proxyHeaders["X-VYORA-Custom-Pool"])
        assertNull(proxyHeaders["X-VYORA-API-Key"])

        val legacyRoutes = client.resolveRoutes(legacySpec)
        assertFalse(legacyRoutes.isDirectMode)
        assertEquals("https://legacy-worker.example.workers.dev/v1/backup-storage/worker/upload", legacyRoutes.directUploadUrl)
        assertEquals("https://legacy-worker.example.workers.dev/v1/backup-storage/cdn/fid1/vid.mp4", legacyRoutes.cdnFileUrl("fid1", "vid.mp4"))
        val legacyHeaders = client.buildRequestHeaders(legacySpec, legacyRoutes.isDirectMode)
        assertEquals("fb_id_token_mock", legacyHeaders["Authorization"]?.removePrefix("Bearer "))
        assertNull(legacyHeaders["X-VYORA-Pool-Id"])
        assertNull(legacyHeaders["X-VYORA-API-Key"])

        // Real TCP HTTP calls using decrypted credentials to Node Alpha & Node Beta with failover ordering
        val orderedInitial = StorageMediaRepository.orderCandidatePools(
            pools = listOf(poolBeta, poolAlpha),
            incomingBytes = 4_096L,
            autoFailover = true
        )
        assertEquals(listOf(p1Id, p2Id), orderedInitial.map { it.id })

        val req1 = Request.Builder()
            .url(alphaRoutes.directUploadUrl)
            .apply { alphaHeaders.forEach { (k, v) -> addHeader(k, v) } }
            .post("ALPHA_VIDEO_PAYLOAD".toByteArray().toRequestBody("application/octet-stream".toMediaType()))
            .build()
        httpClient.newCall(req1).execute().use { resp ->
            assertEquals(201, resp.code)
        }
        assertEquals(1, nodeAlpha.storedFiles.size)
        assertEquals(0, nodeBeta.storedFiles.size)
        assertEquals(listOf("sec_alpha_pool_key_1111"), nodeAlpha.seenApiKeys.distinct())

        // Alpha hits 86% (>85% threshold) -> priority fails over to Beta using Beta's decrypted key
        val orderedFailover = StorageMediaRepository.orderCandidatePools(
            pools = listOf(poolAlpha.copy(usedBytes = 8_600_000_000L), poolBeta),
            incomingBytes = 4_096L,
            autoFailover = true
        )
        assertEquals(listOf(p2Id, p1Id), orderedFailover.map { it.id })
        val betaRoutes = client.resolveRoutes(betaSpec)
        val betaHeaders = client.buildRequestHeaders(betaSpec, betaRoutes.isDirectMode)
        val req2 = Request.Builder()
            .url(betaRoutes.directUploadUrl)
            .apply { betaHeaders.forEach { (k, v) -> addHeader(k, v) } }
            .post("BETA_VIDEO_PAYLOAD".toByteArray().toRequestBody("application/octet-stream".toMediaType()))
            .build()
        httpClient.newCall(req2).execute().use { resp ->
            assertEquals(201, resp.code)
        }
        assertEquals(1, nodeAlpha.storedFiles.size)
        assertEquals(1, nodeBeta.storedFiles.size)
        assertEquals(listOf("sec_beta_pool_key_2222"), nodeBeta.seenApiKeys.distinct())

        // Cross-node key check: Alpha's key sent to Beta is rejected with 401
        val badReq = Request.Builder()
            .url(betaRoutes.filesUrl)
            .addHeader("X-VYORA-API-Key", "sec_alpha_pool_key_1111")
            .get()
            .build()
        httpClient.newCall(badReq).execute().use { resp ->
            assertEquals(401, resp.code)
        }

        // Delete Beta object leaves Node Alpha untouched
        val betaFileId = nodeBeta.storedFiles.keys.first()
        val delReq = Request.Builder()
            .url(betaRoutes.deleteFileUrl(betaFileId))
            .apply { betaHeaders.forEach { (k, v) -> addHeader(k, v) } }
            .delete()
            .build()
        httpClient.newCall(delReq).execute().use { resp ->
            assertEquals(200, resp.code)
        }
        assertEquals(0, nodeBeta.storedFiles.size)
        assertEquals(1, nodeAlpha.storedFiles.size)

        // CDN URL parsing preserves backward compatibility for legacy 2-segment & new pool-scoped 3-segment paths
        assertEquals(
            "pool_alpha_enc",
            VyoraStorageClient.extractPoolIdFromCdnUrl("https://vyora.workers.dev/v1/backup-storage/cdn/p/pool_alpha_enc/f_123/video.mp4")
        )
        assertEquals(
            "",
            VyoraStorageClient.extractPoolIdFromCdnUrl("https://vyora.workers.dev/v1/backup-storage/cdn/f_legacy_99/video.mp4")
        )
        assertEquals(
            "f_123" to "video.mp4",
            VyoraStorageClient.extractFileIdAndNameFromUrl("https://vyora.workers.dev/v1/backup-storage/cdn/p/pool_alpha_enc/f_123/video.mp4")
        )
        assertEquals(
            "f_legacy_99" to "video.mp4",
            VyoraStorageClient.extractFileIdAndNameFromUrl("https://vyora.workers.dev/v1/backup-storage/cdn/f_legacy_99/video.mp4")
        )
    }

    @Test
    fun `URL normalization strips pasted endpoint paths and client rejects HTTP 200 HTML across upload, chunked upload, and health check`() = runBlocking {
        // 1. Strip pasted upload/health/files subpaths & query strings
        assertEquals(
            "https://node2.vyora-cdn.example",
            StorageCredentialCipher.normalizeAndValidateServiceUrl("https://node2.vyora-cdn.example/api/worker/upload?debug=1")
        )
        assertEquals(
            "https://vyora-worker.example.workers.dev",
            StorageMediaRepository.normalizeSignerBaseUrl("https://vyora-worker.example.workers.dev/v1/backup-storage/health?poolId=p1")
        )

        val httpClient = OkHttpClient.Builder().build()
        val client = VyoraStorageClient(
            httpClient = httpClient,
            sessionStore = InMemoryUploadSessionStore(),
            smallFileThresholdBytes = 8L,
            defaultChunkSizeBytes = 16_384L,
            authHeadersProvider = { mapOf("Authorization" to "Bearer fb_test_token") }
        )
        val pastedDirectRoutes = client.resolveRoutes(
            VyoraStorageClient.VyoraConnectionSpec(
                endpointUrl = "https://node.vyora.example/api/worker/upload",
                apiKey = "key_1234"
            )
        )
        assertTrue(pastedDirectRoutes.isDirectMode)
        assertEquals("https://node.vyora.example/api/worker/upload", pastedDirectRoutes.directUploadUrl)
        assertEquals("https://node.vyora.example/api/health", pastedDirectRoutes.healthUrl)

        val pastedWorkerRoutes = client.resolveRoutes(
            VyoraStorageClient.VyoraConnectionSpec(
                endpointUrl = "https://worker.vyora.example/v1/backup-storage/worker/upload",
                poolId = "p_custom",
                isCustomWorkerPool = true
            )
        )
        assertFalse(pastedWorkerRoutes.isDirectMode)
        assertEquals("https://worker.vyora.example/v1/backup-storage/worker/upload?poolId=p_custom&customPool=1", pastedWorkerRoutes.directUploadUrl)

        // 2. HTML-returning server (simulates SPA index.html / SSO wall returning HTTP 200 HTML)
        val htmlServer = HtmlTrapServer().also { it.start() }
        try {
            val htmlSpec = VyoraStorageClient.VyoraConnectionSpec(
                endpointUrl = htmlServer.baseUrl,
                directServiceUrl = htmlServer.baseUrl,
                apiKey = "secret_key_123"
            )

            // Multipart upload rejecting HTTP 200 HTML
            try {
                client.upload(
                    endpointUrl = htmlServer.baseUrl,
                    source = VyoraStorageClient.ByteArraySource("1234".toByteArray()),
                    filename = "img.jpg",
                    mimeType = "image/jpeg",
                    category = "image",
                    connectionSpec = htmlSpec
                )
                fail("Expected upload against HTML endpoint to throw StorageHttpException")
            } catch (e: StorageHttpException) {
                assertEquals(200, e.httpCode)
                assertTrue(e.localizedMessage.orEmpty().contains("HTML", ignoreCase = true))
            }

            // Chunked init rejecting HTTP 200 HTML
            try {
                client.upload(
                    endpointUrl = htmlServer.baseUrl,
                    source = VyoraStorageClient.ByteArraySource(ByteArray(32) { 1 }),
                    filename = "vid.mp4",
                    mimeType = "video/mp4",
                    category = "video",
                    forceChunked = true,
                    connectionSpec = htmlSpec
                )
                fail("Expected chunked upload against HTML endpoint to throw StorageHttpException")
            } catch (e: StorageHttpException) {
                assertEquals(200, e.httpCode)
                assertTrue(e.localizedMessage.orEmpty().contains("HTML", ignoreCase = true))
            }

            // Health check detects HTML instead of JSON and probes /api/health
            val healthSnap = client.fetchHealth(htmlServer.baseUrl, "p_html", connectionSpec = htmlSpec)
            assertFalse(healthSnap.reachable)
            assertEquals(200, healthSnap.httpStatus)
            assertTrue(healthSnap.error.contains("HTML", ignoreCase = true))
            assertTrue(htmlServer.seenPaths.contains("/api/files"))
            assertTrue(htmlServer.seenPaths.contains("/api/health"))
            assertTrue(htmlServer.seenAcceptHeaders.all { it.contains("application/json") })

            // If /api/health returns valid JSON while /api/files returns HTML, health succeeds cleanly
            htmlServer.returnValidJsonOnHealth = true
            val recoveredHealth = client.fetchHealth(htmlServer.baseUrl, "p_html", connectionSpec = htmlSpec)
            assertTrue(recoveredHealth.reachable)
            assertEquals(2, recoveredHealth.filesCount)

            // listFiles and deleteFile must also reject HTTP 200 HTML
            val listRes = client.listFiles(htmlServer.baseUrl, "p_html", connectionSpec = htmlSpec)
            assertTrue(listRes.isFailure)
            assertTrue(listRes.exceptionOrNull() is StorageHttpException)

            val delRes = client.deleteFile(htmlServer.baseUrl, "f_1", connectionSpec = htmlSpec)
            assertFalse(delRes.deleted)
            assertTrue(delRes.errorMessage.contains("HTML", ignoreCase = true))
        } finally {
            htmlServer.stop()
        }
    }

    private class KeyProtectedVyoraNodeServer(
        private val requiredApiKey: String
    ) {
        data class StoredItem(val fileId: String, val filename: String, val bytes: ByteArray)

        private var server: HttpServer? = null
        var baseUrl: String = ""
            private set
        val storedFiles = ConcurrentHashMap<String, StoredItem>()
        val seenApiKeys = CopyOnWriteArrayList<String>()

        fun start() {
            val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            s.executor = Executors.newCachedThreadPool()
            s.createContext("/") { ex ->
                try {
                    handle(ex)
                } catch (e: Exception) {
                    sendJson(ex, 500, """{"error":"${e.message}"}""")
                }
            }
            s.start()
            server = s
            baseUrl = "http://127.0.0.1:${s.address.port}"
        }

        fun stop() {
            runCatching { server?.stop(0) }
        }

        private fun handle(ex: HttpExchange) {
            val path = ex.requestURI.path ?: "/"
            val method = ex.requestMethod.uppercase()
            if (path.startsWith("/api/")) {
                val suppliedKey = ex.requestHeaders.getFirst("X-VYORA-API-Key").orEmpty()
                seenApiKeys.add(suppliedKey)
                if (suppliedKey != requiredApiKey) {
                    sendJson(ex, 401, """{"error":"Invalid VYORA API key"}""")
                    return
                }
            }

            when {
                method == "POST" && path == "/api/worker/upload" -> {
                    val body = ex.requestBody.readBytes()
                    val fid = "f_${UUID.randomUUID().toString().take(8)}"
                    storedFiles[fid] = StoredItem(fid, "video.mp4", body)
                    sendJson(ex, 201, """{"fileId":"$fid","filename":"video.mp4","cdnUrl":"$baseUrl/cdn/$fid/video.mp4","size":${body.size}}""")
                }
                method == "GET" && path == "/api/files" -> {
                    sendJson(ex, 200, """{"filesCount":${storedFiles.size}}""")
                }
                method == "DELETE" && path.startsWith("/api/files/") -> {
                    val fid = path.removePrefix("/api/files/").substringBefore('?')
                    val removed = storedFiles.remove(fid)
                    if (removed == null) {
                        sendJson(ex, 404, """{"error":"Not found"}""")
                    } else {
                        sendJson(ex, 200, """{"ok":true,"deleted":"$fid"}""")
                    }
                }
                else -> sendJson(ex, 404, """{"error":"Unknown route $method $path"}""")
            }
        }

        private fun sendJson(ex: HttpExchange, code: Int, body: String) {
            val bytes = body.toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            ex.sendResponseHeaders(code, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
    }

    private class HtmlTrapServer {
        private var server: HttpServer? = null
        var baseUrl: String = ""
            private set
        var returnValidJsonOnHealth: Boolean = false
        val seenPaths = CopyOnWriteArrayList<String>()
        val seenAcceptHeaders = CopyOnWriteArrayList<String>()

        fun start() {
            val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            s.executor = Executors.newCachedThreadPool()
            s.createContext("/") { ex ->
                seenPaths.add(ex.requestURI.path ?: "/")
                seenAcceptHeaders.add(ex.requestHeaders.getFirst("Accept").orEmpty())
                if (returnValidJsonOnHealth && ex.requestURI.path == "/api/health") {
                    val body = """{"ok":true,"filesCount":2,"usedBytes":1024,"capacityBytes":100000}""".toByteArray(Charsets.UTF_8)
                    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                } else {
                    val html = "<!doctype html><html><head><title>VYORA</title></head><body>SPA</body></html>".toByteArray(Charsets.UTF_8)
                    ex.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                    ex.sendResponseHeaders(200, html.size.toLong())
                    ex.responseBody.use { it.write(html) }
                }
            }
            s.start()
            server = s
            baseUrl = "http://127.0.0.1:${s.address.port}"
        }

        fun stop() {
            runCatching { server?.stop(0) }
        }
    }
}
