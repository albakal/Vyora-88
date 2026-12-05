package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CloudStoragePool
import com.example.data.preferences.InMemoryUploadSessionStore
import com.example.data.remote.ReusableCloudAsset
import com.example.data.remote.StorageMediaRepository
import com.example.data.remote.StorageOperationEvent
import com.example.data.remote.UploadStatus
import com.example.data.remote.VyoraStorageClient
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VyoraBackupStorageIntegrationTest {

    private lateinit var context: Context
    private lateinit var tempFiles: MutableList<File>
    private lateinit var server: FakeVyoraBackupHttpServer

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        tempFiles = mutableListOf()
        server = FakeVyoraBackupHttpServer().also { it.start() }
    }

    @After
    fun teardown() {
        tempFiles.forEach { runCatching { it.delete() } }
        server.stop()
    }

    private fun writeTempFile(name: String, bytes: ByteArray): File {
        val file = File(context.cacheDir, "${UUID.randomUUID()}_$name")
        file.writeBytes(bytes)
        tempFiles.add(file)
        return file
    }

    @Test
    fun `scenario 1 - direct small image multipart upload with category and visibility`() = runBlocking {
        val sessionStore = InMemoryUploadSessionStore()
        val client = VyoraStorageClient(
            httpClient = OkHttpClient.Builder().build(),
            sessionStore = sessionStore,
            smallFileThresholdBytes = 64 * 1024L
        )
        val payload = ByteArray(4_096) { (it % 251).toByte() }
        val result = client.upload(
            endpointUrl = server.baseUrl,
            source = VyoraStorageClient.ByteArraySource(payload),
            filename = "cover.jpg",
            mimeType = "image/jpeg",
            category = "avatar",
            visibility = "public",
            ownerId = "user_alpha"
        )

        assertTrue(result.fileId.isNotBlank())
        assertEquals("avatar", result.category)
        assertEquals("public", result.visibility)
        assertTrue(result.cdnUrl.contains("/cdn/${result.fileId}/cover.jpg"))
        assertEquals(1, server.multipartUploads.get())
        assertArrayEquals(payload, server.storedFiles[result.fileId]?.bytes)
    }

    @Test
    fun `scenario 2 - large chunked upload sends x-chunk-index and x-chunk-offset cleanly`() = runBlocking {
        val sessionStore = InMemoryUploadSessionStore()
        val client = VyoraStorageClient(
            httpClient = OkHttpClient.Builder().build(),
            sessionStore = sessionStore,
            smallFileThresholdBytes = 32 * 1024L,
            defaultChunkSizeBytes = 20 * 1024L
        )
        val payload = ByteArray(75 * 1024) { ((it * 7) % 253).toByte() }
        val progressEvents = mutableListOf<Long>()
        val result = client.upload(
            endpointUrl = server.baseUrl,
            source = VyoraStorageClient.ByteArraySource(payload),
            filename = "big_movie.mp4",
            mimeType = "video/mp4",
            category = "video",
            visibility = "public",
            ownerId = "creator_1",
            chunkSizeBytes = 20 * 1024L,
            onProgress = { written, _ -> progressEvents.add(written) }
        )

        assertTrue(result.sessionId.isNotBlank())
        assertEquals(0L, result.resumedFromBytes)
        assertEquals(payload.size.toLong(), result.sizeBytes)
        assertEquals(listOf(0L, 20480L, 40960L, 61440L), server.recordedChunkOffsets)
        assertEquals(listOf(0, 1, 2, 3), server.recordedChunkIndices)
        assertArrayEquals(payload, server.storedFiles[result.fileId]?.bytes)
        assertTrue(progressEvents.last() == payload.size.toLong())
        val expectedFingerprint = com.example.data.preferences.DataStoreUploadSessionStore.buildFingerprint(
            endpointBaseUrl = server.baseUrl,
            ownerId = "creator_1",
            contentHash = "big_movie.mp4:${payload.size}",
            totalBytes = payload.size.toLong(),
            category = "video",
            visibility = "public"
        )
        assertNull(sessionStore.getSession(expectedFingerprint))
    }

    @Test
    fun `scenario 3 and 4 - mid-upload failure persists session and restarts from server offset`() = runBlocking {
        val sharedStore = InMemoryUploadSessionStore()
        val payload = ByteArray(70 * 1024) { ((it * 3) % 241).toByte() }

        // Fail after chunk 1 succeeds (at chunk index 2)
        server.failChunkAtIndexOnce.set(2)

        val firstClient = VyoraStorageClient(
            httpClient = OkHttpClient.Builder().build(),
            sessionStore = sharedStore,
            smallFileThresholdBytes = 10_000L,
            defaultChunkSizeBytes = 20 * 1024L,
            maxChunkRetries = 1
        )

        var firstFailed = false
        try {
            firstClient.upload(
                endpointUrl = server.baseUrl,
                source = VyoraStorageClient.ByteArraySource(payload),
                filename = "resume_clip.mp4",
                mimeType = "video/mp4",
                category = "video",
                visibility = "public",
                ownerId = "user_resume",
                contentHash = "hash_resume_clip_70k",
                chunkSizeBytes = 20 * 1024L
            )
        } catch (_: Exception) {
            firstFailed = true
        }
        assertTrue("Expected first upload attempt to pause/fail on chunk 2", firstFailed)

        val expectedFingerprint = com.example.data.preferences.DataStoreUploadSessionStore.buildFingerprint(
            endpointBaseUrl = server.baseUrl,
            ownerId = "user_resume",
            contentHash = "hash_resume_clip_70k",
            totalBytes = payload.size.toLong(),
            category = "video",
            visibility = "public"
        )
        val persisted = sharedStore.getSession(expectedFingerprint)
        assertNotNull(persisted)
        assertEquals(40 * 1024L, persisted?.uploadedBytes)
        assertEquals(2, persisted?.nextChunkIndex)

        // Simulate app restart with a brand new client sharing the persisted sessionStore
        server.recordedChunkOffsets.clear()
        server.recordedChunkIndices.clear()
        var resumedOffsetObserved = -1L
        val restartedClient = VyoraStorageClient(
            httpClient = OkHttpClient.Builder().build(),
            sessionStore = sharedStore,
            smallFileThresholdBytes = 10_000L,
            defaultChunkSizeBytes = 20 * 1024L,
            maxChunkRetries = 2
        )

        val completed = restartedClient.upload(
            endpointUrl = server.baseUrl,
            source = VyoraStorageClient.ByteArraySource(payload),
            filename = "resume_clip.mp4",
            mimeType = "video/mp4",
            category = "video",
            visibility = "public",
            ownerId = "user_resume",
            contentHash = "hash_resume_clip_70k",
            chunkSizeBytes = 20 * 1024L,
            onSessionResumed = { _, resumedBytes -> resumedOffsetObserved = resumedBytes }
        )

        assertEquals(40 * 1024L, resumedOffsetObserved)
        assertEquals(40 * 1024L, completed.resumedFromBytes)
        // Must ONLY upload missing chunks (index 2 and 3), never re-uploading 0 or 1
        assertEquals(listOf(2, 3), server.recordedChunkIndices)
        assertEquals(listOf(40960L, 61440L), server.recordedChunkOffsets)
        assertArrayEquals(payload, server.storedFiles[completed.fileId]?.bytes)
        assertNull(sharedStore.getSession(expectedFingerprint))
    }

    @Test
    fun `scenario 5 - CDN playback supports HTTP 206 Partial Content Range requests`() = runBlocking {
        val client = VyoraStorageClient(OkHttpClient.Builder().build(), InMemoryUploadSessionStore())
        val payload = "VYORA_STREAMING_RANGE_TEST_BYTES_0123456789".toByteArray()
        val res = client.upload(
            endpointUrl = server.baseUrl,
            source = VyoraStorageClient.ByteArraySource(payload),
            filename = "stream_sample.mp4",
            mimeType = "video/mp4",
            category = "video",
            visibility = "public",
            ownerId = "u_stream"
        )
        val rangeCheck = client.verifyCdnRangePlayback(res.cdnUrl)
        assertTrue(rangeCheck.isSuccess)
        assertEquals(206, rangeCheck.getOrNull())
    }

    @Test
    fun `scenario 6, 7 and 8 - threshold failover, HTTP failure failover, and auto-return to P1 primary`() = runBlocking {
        val events = CopyOnWriteArrayList<StorageOperationEvent>()
        val client = VyoraStorageClient(
            httpClient = OkHttpClient.Builder().build(),
            sessionStore = InMemoryUploadSessionStore(),
            smallFileThresholdBytes = 1024L
        )
        // Fake failing/quota Cloudinary server via OkHttp interceptor while letting loopback hit embedded backup server
        val failPrimaryMode = AtomicInteger(0) // 0=ok, 1=quota 429
        val hybridHttp = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val host = req.url.host
                if (host == "127.0.0.1" || host == "localhost") {
                    chain.proceed(req)
                } else if (failPrimaryMode.get() == 1) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(429)
                        .message("Too Many Requests")
                        .body("""{"error":{"message":"Quota exceeded"}}""".toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("""{"secure_url":"https://res.cloudinary.com/demo/image/upload/v1/primary_ok.jpg","public_id":"vyora/posts/u1/primary_ok","resource_type":"image"}""".toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
            .build()

        val repo = StorageMediaRepository(
            appContext = context,
            auth = FirebaseAuth.getInstance(),
            httpClient = hybridHttp,
            vyoraClientOverride = client
        )
        repo.setOperationLogCallback { events.add(it) }

        val fullPrimary = CloudStoragePool(
            id = "primary_cloud",
            label = "Cloudinary Primary",
            provider = "cloudinary",
            cloudName = "demo",
            uploadPreset = "preset_demo",
            usedBytes = 860_000_000L,
            capacityBytes = 1_000_000_000L,
            status = "active",
            priority = 1,
            alertThresholdPercent = 85
        )
        val backupPool = CloudStoragePool(
            id = "backup_vyora",
            label = "VYORA Backup Server",
            provider = "vyora_backup",
            endpointUrl = server.baseUrl,
            usedBytes = 0L,
            capacityBytes = 50_000_000_000L,
            status = "active",
            priority = 2,
            alertThresholdPercent = 90
        )

        val sampleImageFile = writeTempFile("sample_post.jpg", byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        val sampleUri = Uri.fromFile(sampleImageFile)

        // Scenario 6: Primary at 86% (>85% threshold) -> routes directly to vyora_backup + logs threshold_alert
        repo.updateStoragePools(listOf(fullPrimary, backupPool), autoFailover = true)
        val thresholdUrl = repo.uploadImage("u1", "posts", sampleUri).getOrThrow()
        assertTrue(thresholdUrl.contains("/cdn/"))
        assertTrue(events.any { it.eventType == "threshold_alert" && it.targetPoolId == "backup_vyora" })

        // Scenario 7: Primary under threshold in metadata, but live endpoint throws 429 quota error -> runtime failover to vyora_backup
        events.clear()
        failPrimaryMode.set(1)
        val lowPrimary = fullPrimary.copy(usedBytes = 100_000_000L)
        repo.updateStoragePools(listOf(lowPrimary, backupPool), autoFailover = true)
        val failoverUrl = repo.uploadImage("u1", "posts", sampleUri).getOrThrow()
        assertTrue(failoverUrl.contains("/cdn/"))
        assertTrue(events.any { it.eventType == "failover_switch" && it.httpCode == 429 && it.targetPoolId == "backup_vyora" })

        // Scenario 8: Primary recovers cleanly -> automatically returns to P1 primary & logs primary_restored
        events.clear()
        failPrimaryMode.set(0)
        val restoredUrl = repo.uploadImage("u1", "posts", sampleUri).getOrThrow()
        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/primary_ok.jpg", restoredUrl)
        assertTrue(events.any { it.eventType == "primary_restored" && it.poolId == "primary_cloud" })
    }

    @Test
    fun `scenario 9 - health check returns real capacity and exact HTTP 404 when server unavailable`() = runBlocking {
        val client = VyoraStorageClient(OkHttpClient.Builder().build(), InMemoryUploadSessionStore())
        val payload = ByteArray(2048) { 7 }
        client.upload(
            endpointUrl = server.baseUrl,
            source = VyoraStorageClient.ByteArraySource(payload),
            filename = "health_probe.png",
            mimeType = "image/png",
            category = "image",
            visibility = "public",
            ownerId = "u_h"
        )

        val liveHealth = client.fetchHealth(server.baseUrl, poolId = "vyora_1")
        assertTrue(liveHealth.reachable)
        assertEquals(200, liveHealth.httpStatus)
        assertEquals(1_000_000_000L, liveHealth.capacityBytes)
        assertEquals(2048L, liveHealth.usedBytes)
        assertEquals(1_000_000_000L - 2048L, liveHealth.remainingBytes)
        assertEquals(1, liveHealth.filesCount)

        // Force 404 on /api/files and ensure zero fabricated metrics are returned
        server.forceFilesHttpError.set(404)
        val deadHealth = client.fetchHealth(server.baseUrl, poolId = "vyora_1")
        assertFalse(deadHealth.reachable)
        assertEquals(404, deadHealth.httpStatus)
        assertNull(deadHealth.capacityBytes)
        assertNull(deadHealth.usedBytes)
        assertTrue(deadHealth.error.contains("404"))
    }

    @Test
    fun `scenario 10 - file listing and remote file deletion remove file from server`() = runBlocking {
        val client = VyoraStorageClient(OkHttpClient.Builder().build(), InMemoryUploadSessionStore())
        val uploaded = client.upload(
            endpointUrl = server.baseUrl,
            source = VyoraStorageClient.ByteArraySource(byteArrayOf(11, 22, 33, 44)),
            filename = "delete_me.bin",
            mimeType = "application/octet-stream",
            category = "document",
            visibility = "private",
            ownerId = "u_del"
        )

        val listedBefore = client.listFiles(server.baseUrl, "p_backup").getOrThrow().first
        assertEquals(1, listedBefore.size)
        assertEquals(uploaded.fileId, listedBefore.first().fileId)

        val repo = StorageMediaRepository(
            appContext = context,
            auth = FirebaseAuth.getInstance(),
            httpClient = OkHttpClient.Builder().build(),
            vyoraClientOverride = client
        )
        repo.updateStoragePools(
            listOf(
                CloudStoragePool(
                    id = "p_backup",
                    label = "VYORA Backup",
                    provider = "vyora_backup",
                    endpointUrl = server.baseUrl,
                    status = "active",
                    priority = 1
                )
            )
        )

        val deleteRes = repo.deleteCloudObject(
            url = uploaded.cdnUrl,
            objectKey = uploaded.fileId,
            providerHint = "vyora_backup",
            poolId = "p_backup"
        )
        assertTrue(deleteRes.deleted)
        assertEquals(200, deleteRes.httpCode)
        val listedAfter = client.listFiles(server.baseUrl, "p_backup").getOrThrow().first
        assertTrue(listedAfter.isEmpty())
    }

    @Test
    fun `scenario 11 - duplicate video upload is deduplicated via SHA-256 without double network upload`() = runBlocking {
        val client = VyoraStorageClient(OkHttpClient.Builder().build(), InMemoryUploadSessionStore())
        val videoBytes = ByteArray(3_072) { (it % 199).toByte() }
        val localFile = writeTempFile("dup_video.mp4", videoBytes)

        val repo = StorageMediaRepository(
            appContext = context,
            auth = FirebaseAuth.getInstance(),
            httpClient = OkHttpClient.Builder().build(),
            vyoraClientOverride = client
        )
        repo.updateStoragePools(
            listOf(
                CloudStoragePool(
                    id = "p_backup",
                    label = "VYORA Backup",
                    provider = "vyora_backup",
                    endpointUrl = server.baseUrl,
                    status = "active",
                    priority = 1
                )
            )
        )

        val firstStatuses = repo.uploadVideoWithThumbnail(
            context = context,
            userId = "u_dup",
            videoUri = Uri.fromFile(localFile),
            categoryHint = "video",
            visibility = "public"
        ).toList()
        val firstCompleted = firstStatuses.filterIsInstance<UploadStatus.Completed>().single()
        assertEquals(1, server.storedFiles.size)

        val dedupHits = AtomicInteger(0)
        repo.setAssetDeduplicationHooks(
            lookup = { _, _, _ ->
                ReusableCloudAsset(
                    assetId = "asset_1",
                    mediaUrl = firstCompleted.downloadUrl,
                    thumbnailUrl = firstCompleted.thumbnailUrl,
                    objectKey = firstCompleted.objectKey,
                    thumbnailObjectKey = firstCompleted.thumbnailObjectKey,
                    poolId = firstCompleted.poolId,
                    provider = firstCompleted.provider
                )
            },
            onDedupHit = { dedupHits.incrementAndGet() }
        )

        val secondStatuses = repo.uploadVideoWithThumbnail(
            context = context,
            userId = "u_dup",
            videoUri = Uri.fromFile(localFile)
        ).toList()
        val secondCompleted = secondStatuses.filterIsInstance<UploadStatus.Completed>().single()

        assertTrue(secondCompleted.wasDeduplicated)
        assertEquals(firstCompleted.downloadUrl, secondCompleted.downloadUrl)
        assertEquals(1, dedupHits.get())
        // Stored file count on server stayed at 1 — zero duplicate network upload!
        assertEquals(1, server.storedFiles.size)
    }

    @Test
    fun `scenario 12 - supports all 6 categories and both public and private visibilities`() = runBlocking {
        val client = VyoraStorageClient(OkHttpClient.Builder().build(), InMemoryUploadSessionStore())
        val categories = listOf("video", "image", "audio", "avatar", "post", "document")
        val visibilities = listOf("public", "private")

        for ((idx, cat) in categories.withIndex()) {
            val vis = visibilities[idx % 2]
            val res = client.upload(
                endpointUrl = server.baseUrl,
                source = VyoraStorageClient.ByteArraySource("payload_$cat".toByteArray()),
                filename = "item_$cat.dat",
                mimeType = "application/octet-stream",
                category = cat,
                visibility = vis,
                ownerId = "u_cat"
            )
            assertEquals(cat, res.category)
            assertEquals(vis, res.visibility)
        }
        val listed = client.listFiles(server.baseUrl).getOrThrow().first
        assertEquals(6, listed.size)
        assertEquals(categories.toSet(), listed.map { it.category }.toSet())
    }

    @Test
    fun `scenario 13 - preserves legacy Cloudinary URL parsing and routing alongside backup pool`() {
        val parsed = StorageMediaRepository.parseCloudinaryUrl(
            "https://res.cloudinary.com/legacy-cloud/video/upload/v1700000001/vyora/videos/u1/legacy.mp4"
        )
        assertNotNull(parsed)
        assertEquals("legacy-cloud", parsed?.cloudName)
        assertEquals("video", parsed?.resourceType)
        assertEquals("vyora/videos/u1/legacy", parsed?.publicId)
    }

    @Test
    fun `scenario 14 - zero hardcoded VYORA API key anywhere in Android app source or env example`() {
        val cwd = File(".").canonicalFile
        val projectRoot = if (File(cwd, "app/src").exists()) cwd else cwd.parentFile
        val dirsToScan = listOfNotNull(
            File(projectRoot, "app/src/main").takeIf { it.exists() },
            File(projectRoot, ".env.example").takeIf { it.exists() },
            File(projectRoot, "backend/cloudflare-r2-worker/src").takeIf { it.exists() }
        )
        val keyPattern = Regex("vyora_live_[0-9a-fA-F]{32,}")
        val leakedFiles = mutableListOf<String>()
        dirsToScan.forEach { root ->
            root.walkTopDown().filter { it.isFile }.forEach { f ->
                val text = f.readText()
                if (keyPattern.containsMatchIn(text)) {
                    leakedFiles.add(f.path)
                }
            }
        }
        assertTrue("Secret key leaked into repository files: $leakedFiles", leakedFiles.isEmpty())
    }

    private class FakeVyoraBackupHttpServer {
        data class StoredFile(
            val fileId: String,
            val filename: String,
            val mimeType: String,
            val category: String,
            val visibility: String,
            val ownerId: String,
            val bytes: ByteArray
        )

        data class ChunkSession(
            val sessionId: String,
            val filename: String,
            val mimeType: String,
            val totalSize: Long,
            val category: String,
            val visibility: String,
            val ownerId: String,
            val chunkSize: Long,
            val buffer: ByteArrayOutputStream = ByteArrayOutputStream()
        )

        val storedFiles = ConcurrentHashMap<String, StoredFile>()
        val sessions = ConcurrentHashMap<String, ChunkSession>()
        val multipartUploads = AtomicInteger(0)
        val failChunkAtIndexOnce = AtomicInteger(-1)
        val forceFilesHttpError = AtomicInteger(0)
        val recordedChunkOffsets = CopyOnWriteArrayList<Long>()
        val recordedChunkIndices = CopyOnWriteArrayList<Int>()

        private val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl: String get() = "http://127.0.0.1:${httpServer.address.port}"

        fun start() {
            httpServer.executor = Executors.newCachedThreadPool()
            httpServer.createContext("/") { ex -> handle(ex) }
            httpServer.start()
        }

        fun stop() {
            storedFiles.clear()
            sessions.clear()
            httpServer.stop(0)
        }

        private fun handle(ex: HttpExchange) {
            val path = ex.requestURI.path
            val method = ex.requestMethod.uppercase()
            when {
                method == "POST" && path == "/api/worker/upload" -> handleMultipart(ex)
                method == "POST" && path == "/api/uploads/init" -> handleInit(ex)
                path.startsWith("/api/uploads/") && path.endsWith("/complete") && method == "POST" -> {
                    val sid = path.removePrefix("/api/uploads/").removeSuffix("/complete").trim('/')
                    handleComplete(ex, sid)
                }
                path.startsWith("/api/uploads/") -> {
                    val sid = path.removePrefix("/api/uploads/").trim('/')
                    when (method) {
                        "GET" -> handleSessionStatus(ex, sid)
                        "PATCH" -> handleChunkPatch(ex, sid)
                        else -> sendJson(ex, 405, """{"error":"Method not allowed"}""")
                    }
                }
                method == "GET" && path == "/api/files" -> handleListFiles(ex)
                method == "DELETE" && path.startsWith("/api/files/") -> {
                    val fid = path.removePrefix("/api/files/").trim('/')
                    if (storedFiles.remove(fid) != null) {
                        sendJson(ex, 200, """{"deleted":true,"fileId":"$fid"}""")
                    } else {
                        sendJson(ex, 404, """{"error":"Not found"}""")
                    }
                }
                (method == "GET" || method == "HEAD") && path.startsWith("/cdn/") -> handleCdn(ex, path, method == "HEAD")
                else -> sendJson(ex, 404, """{"error":"Route not found: $method $path"}""")
            }
        }

        private fun handleMultipart(ex: HttpExchange) {
            val contentType = ex.requestHeaders.getFirst("Content-Type").orEmpty()
            val boundary = contentType.substringAfter("boundary=", "").trim()
            val bodyBytes = ex.requestBody.readBytes()
            val fields = mutableMapOf<String, String>()
            var fileBytes = byteArrayOf()
            var filename = "upload.bin"
            var partMime = "application/octet-stream"

            if (boundary.isNotBlank()) {
                val boundaryBytes = "--$boundary".toByteArray(Charsets.ISO_8859_1)
                val rawStr = String(bodyBytes, Charsets.ISO_8859_1)
                val parts = rawStr.split("--$boundary")
                for (part in parts) {
                    if (!part.contains("Content-Disposition")) continue
                    val headerEnd = part.indexOf("\r\n\r\n")
                    if (headerEnd < 0) continue
                    val headers = part.substring(0, headerEnd)
                    var contentRaw = part.substring(headerEnd + 4)
                    if (contentRaw.endsWith("\r\n")) contentRaw = contentRaw.dropLast(2)
                    val name = Regex("""name="([^"]+)"""").find(headers)?.groupValues?.get(1).orEmpty()
                    val fname = Regex("""filename="([^"]+)"""").find(headers)?.groupValues?.get(1)
                    if (fname != null) {
                        filename = fname
                        partMime = Regex("""Content-Type:\s*([^\r\n]+)""", RegexOption.IGNORE_CASE)
                            .find(headers)?.groupValues?.get(1)?.trim().orEmpty().ifBlank { "application/octet-stream" }
                        fileBytes = contentRaw.toByteArray(Charsets.ISO_8859_1)
                    } else if (name.isNotBlank()) {
                        fields[name] = contentRaw
                    }
                }
                @Suppress("UNUSED_VARIABLE")
                val unusedBoundaryLen = boundaryBytes.size
            }

            multipartUploads.incrementAndGet()
            val fid = "f_${UUID.randomUUID().toString().take(8)}"
            val item = StoredFile(
                fileId = fid,
                filename = filename,
                mimeType = partMime,
                category = fields["category"].orEmpty().ifBlank { "document" },
                visibility = fields["visibility"].orEmpty().ifBlank { "public" },
                ownerId = fields["ownerId"].orEmpty(),
                bytes = fileBytes
            )
            storedFiles[fid] = item
            val cdn = "$baseUrl/cdn/$fid/${item.filename}"
            sendJson(
                ex,
                200,
                JSONObject().apply {
                    put("fileId", fid)
                    put("filename", item.filename)
                    put("cdnUrl", cdn)
                    put("size", fileBytes.size)
                    put("category", item.category)
                    put("visibility", item.visibility)
                }.toString()
            )
        }

        private fun handleInit(ex: HttpExchange) {
            val req = JSONObject(String(ex.requestBody.readBytes(), Charsets.UTF_8))
            val sid = "sess_${UUID.randomUUID().toString().take(8)}"
            val session = ChunkSession(
                sessionId = sid,
                filename = req.optString("filename", "video.mp4"),
                mimeType = req.optString("mimeType", "video/mp4"),
                totalSize = req.optLong("size", 0L),
                category = req.optString("category", "video"),
                visibility = req.optString("visibility", "public"),
                ownerId = req.optString("ownerId", ""),
                chunkSize = req.optLong("chunkSize", 20_480L)
            )
            sessions[sid] = session
            sendJson(
                ex,
                200,
                JSONObject().apply {
                    put("sessionId", sid)
                    put("chunkSize", session.chunkSize)
                    put("uploadedBytes", 0L)
                }.toString()
            )
        }

        private fun handleSessionStatus(ex: HttpExchange, sid: String) {
            val sess = sessions[sid]
            if (sess == null) {
                sendJson(ex, 404, """{"error":"Session not found"}""")
                return
            }
            sendJson(
                ex,
                200,
                JSONObject().apply {
                    put("sessionId", sid)
                    put("uploadedBytes", sess.buffer.size())
                }.toString()
            )
        }

        private fun handleChunkPatch(ex: HttpExchange, sid: String) {
            val sess = sessions[sid]
            if (sess == null) {
                sendJson(ex, 404, """{"error":"Session not found"}""")
                return
            }
            val chunkIndex = ex.requestHeaders.getFirst("x-chunk-index")?.toIntOrNull() ?: -1
            val chunkOffset = ex.requestHeaders.getFirst("x-chunk-offset")?.toLongOrNull() ?: -1L
            val chunkBytes = ex.requestBody.readBytes()

            if (failChunkAtIndexOnce.compareAndSet(chunkIndex, -1)) {
                sendJson(ex, 503, """{"error":"Simulated mid-upload drop at chunk $chunkIndex"}""")
                return
            }

            if (chunkOffset != sess.buffer.size().toLong()) {
                sendJson(ex, 409, """{"error":"Offset mismatch expected ${sess.buffer.size()} got $chunkOffset"}""")
                return
            }
            recordedChunkIndices.add(chunkIndex)
            recordedChunkOffsets.add(chunkOffset)
            sess.buffer.write(chunkBytes)
            sendJson(
                ex,
                200,
                JSONObject().apply {
                    put("sessionId", sid)
                    put("uploadedBytes", sess.buffer.size())
                }.toString()
            )
        }

        private fun handleComplete(ex: HttpExchange, sid: String) {
            val sess = sessions.remove(sid)
            if (sess == null) {
                sendJson(ex, 404, """{"error":"Session not found"}""")
                return
            }
            val bytes = sess.buffer.toByteArray()
            val fid = "f_${UUID.randomUUID().toString().take(8)}"
            storedFiles[fid] = StoredFile(
                fileId = fid,
                filename = sess.filename,
                mimeType = sess.mimeType,
                category = sess.category,
                visibility = sess.visibility,
                ownerId = sess.ownerId,
                bytes = bytes
            )
            val cdn = "$baseUrl/cdn/$fid/${sess.filename}"
            sendJson(
                ex,
                200,
                JSONObject().apply {
                    put("fileId", fid)
                    put("filename", sess.filename)
                    put("cdnUrl", cdn)
                    put("size", bytes.size)
                    put("category", sess.category)
                    put("visibility", sess.visibility)
                }.toString()
            )
        }

        private fun handleListFiles(ex: HttpExchange) {
            val forced = forceFilesHttpError.get()
            if (forced > 0) {
                sendJson(ex, forced, """{"error":"Upstream unavailable"}""")
                return
            }
            val arr = JSONArray()
            var totalUsed = 0L
            storedFiles.values.forEach { f ->
                totalUsed += f.bytes.size
                arr.put(
                    JSONObject().apply {
                        put("fileId", f.fileId)
                        put("filename", f.filename)
                        put("mimeType", f.mimeType)
                        put("size", f.bytes.size)
                        put("category", f.category)
                        put("visibility", f.visibility)
                        put("ownerId", f.ownerId)
                        put("cdnUrl", "$baseUrl/cdn/${f.fileId}/${f.filename}")
                    }
                )
            }
            sendJson(
                ex,
                200,
                JSONObject().apply {
                    put("files", arr)
                    put("capacityBytes", 1_000_000_000L)
                    put("usedBytes", totalUsed)
                    put("remainingBytes", 1_000_000_000L - totalUsed)
                    put("filesCount", storedFiles.size)
                }.toString()
            )
        }

        private fun handleCdn(ex: HttpExchange, path: String, headOnly: Boolean = false) {
            val tail = path.removePrefix("/cdn/").split("/")
            val fid = tail.firstOrNull().orEmpty()
            val item = storedFiles[fid]
            if (item == null) {
                sendJson(ex, 404, """{"error":"File not found"}""")
                return
            }
            val data = item.bytes
            if (headOnly) {
                ex.responseHeaders.add("Content-Type", item.mimeType)
                ex.responseHeaders.add("Accept-Ranges", "bytes")
                ex.responseHeaders.add("Content-Length", data.size.toString())
                ex.sendResponseHeaders(200, -1)
                return
            }
            val range = ex.requestHeaders.getFirst("Range").orEmpty()
            if (range.startsWith("bytes=")) {
                val parts = range.removePrefix("bytes=").split("-")
                val start = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, data.lastIndex.coerceAtLeast(0)) ?: 0
                val end = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(start, data.lastIndex.coerceAtLeast(0)) ?: data.lastIndex
                val slice = data.copyOfRange(start, end + 1)
                ex.responseHeaders.add("Content-Type", item.mimeType)
                ex.responseHeaders.add("Accept-Ranges", "bytes")
                ex.responseHeaders.add("Content-Range", "bytes $start-$end/${data.size}")
                ex.sendResponseHeaders(206, slice.size.toLong())
                ex.responseBody.use { it.write(slice) }
            } else {
                ex.responseHeaders.add("Content-Type", item.mimeType)
                ex.responseHeaders.add("Accept-Ranges", "bytes")
                ex.sendResponseHeaders(200, data.size.toLong())
                ex.responseBody.use { it.write(data) }
            }
        }

        private fun sendJson(ex: HttpExchange, code: Int, body: String) {
            val bytes = body.toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            ex.sendResponseHeaders(code, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
    }
}
