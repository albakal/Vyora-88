package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.CloudinaryAssetRef
import com.example.data.remote.StorageMediaRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudinaryDestroyAndDeleteTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
    }

    @Test
    fun `parseCloudinaryUrl extracts cloudName resourceType publicId and derived flag accurately`() {
        val videoRef = StorageMediaRepository.parseCloudinaryUrl(
            "https://res.cloudinary.com/vyora-prod/video/upload/v1700000001/vyora/videos/user_1/clip_42.mp4"
        )
        assertEquals(
            CloudinaryAssetRef(
                cloudName = "vyora-prod",
                resourceType = "video",
                publicId = "vyora/videos/user_1/clip_42",
                isDerivedTransformation = false
            ),
            videoRef
        )

        val imageRef = StorageMediaRepository.parseCloudinaryUrl(
            "https://res.cloudinary.com/vyora-prod/image/upload/v1700000002/vyora/avatars/u1/avatar.jpg?t=123"
        )
        assertEquals(
            CloudinaryAssetRef(
                cloudName = "vyora-prod",
                resourceType = "image",
                publicId = "vyora/avatars/u1/avatar",
                isDerivedTransformation = false
            ),
            imageRef
        )

        val derivedThumb = StorageMediaRepository.parseCloudinaryUrl(
            "https://res.cloudinary.com/vyora-prod/video/upload/so_0/vyora/videos/user_1/clip_42.jpg"
        )
        assertNotNull(derivedThumb)
        assertEquals("vyora-prod", derivedThumb?.cloudName)
        assertEquals("video", derivedThumb?.resourceType)
        assertEquals("vyora/videos/user_1/clip_42", derivedThumb?.publicId)
        assertTrue(derivedThumb?.isDerivedTransformation == true)

        val transformedImage = StorageMediaRepository.parseCloudinaryUrl(
            "https://res.cloudinary.com/vyora-prod/image/upload/c_fill,w_400,h_400/v99/vyora/logos/ch1.webp"
        )
        assertEquals("image", transformedImage?.resourceType)
        assertEquals("vyora/logos/ch1", transformedImage?.publicId)
        assertFalse(transformedImage?.isDerivedTransformation == true)

        val rawRef = StorageMediaRepository.parseCloudinaryUrl(
            "https://res.cloudinary.com/vyora-prod/raw/upload/v12/docs/terms.json"
        )
        assertEquals("raw", rawRef?.resourceType)
        assertEquals("docs/terms.json", rawRef?.publicId)

        assertNull(StorageMediaRepository.parseCloudinaryUrl("https://cdn.example.com/videos/clip.mp4"))
    }

    @Test
    fun `computeCloudinaryDestroySignature matches expected SHA-1 hex digest`() {
        val publicId = "vyora/videos/u1/sample_clip"
        val timestampSec = 1700000000L
        val secret = "test_api_secret_xyz"
        val actual = StorageMediaRepository.computeCloudinaryDestroySignature(
            publicId = publicId,
            timestampSec = timestampSec,
            apiSecret = secret,
            invalidate = true
        )
        val raw = "invalidate=true&public_id=$publicId&timestamp=$timestampSec$secret"
        val expected = MessageDigest.getInstance("SHA-1")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, actual)
        assertEquals(40, actual.length)
    }

    @Test
    fun `deleteCloudObject executes signed Cloudinary destroy POST with exact public_id and signature`() = runTest {
        val capturedRequests = mutableListOf<Pair<String, Map<String, String>>>()
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val body = req.body as? FormBody
            val params = buildMap {
                if (body != null) {
                    for (i in 0 until body.size) {
                        put(body.name(i), body.value(i))
                    }
                }
            }
            capturedRequests.add(req.url.toString() to params)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"result":"ok"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }
        val mockHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val repo = StorageMediaRepository(
            appContext = context,
            auth = FirebaseAuth.getInstance(),
            httpClient = mockHttp,
            cloudinaryApiKeyOverride = "key_123456",
            cloudinaryApiSecretOverride = "secret_abcdef"
        )

        val res = repo.deleteCloudObject(
            url = "https://res.cloudinary.com/vyora-demo/video/upload/v1700000009/vyora/videos/u1/vid_99.mp4",
            providerHint = "cloudinary"
        )

        assertTrue(res.deleted)
        assertFalse(res.alreadyGone)
        assertEquals(200, res.httpCode)
        assertEquals(1, capturedRequests.size)

        val (endpoint, form) = capturedRequests.first()
        assertEquals("https://api.cloudinary.com/v1_1/vyora-demo/video/destroy", endpoint)
        assertEquals("vyora/videos/u1/vid_99", form["public_id"])
        assertEquals("true", form["invalidate"])
        assertEquals("key_123456", form["api_key"])
        val ts = form["timestamp"]?.toLongOrNull() ?: 0L
        assertTrue(ts > 0L)
        assertEquals(
            StorageMediaRepository.computeCloudinaryDestroySignature(
                publicId = "vyora/videos/u1/vid_99",
                timestampSec = ts,
                apiSecret = "secret_abcdef",
                invalidate = true
            ),
            form["signature"]
        )
    }

    @Test
    fun `deleteCloudObject treats Cloudinary not found response as cleanly gone and supports delete_by_token fallback`() = runTest {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val urlStr = req.url.toString()
            val json = if (urlStr.endsWith("/delete_by_token")) {
                """{"result":"ok"}"""
            } else {
                """{"result":"not found"}"""
            }
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(json.toResponseBody("application/json".toMediaType()))
                .build()
        }
        val mockHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()

        val signedRepo = StorageMediaRepository(
            appContext = context,
            auth = FirebaseAuth.getInstance(),
            httpClient = mockHttp,
            cloudinaryApiKeyOverride = "key_123",
            cloudinaryApiSecretOverride = "secret_123"
        )
        val notFoundRes = signedRepo.deleteCloudObject(
            url = "https://res.cloudinary.com/vyora-demo/image/upload/v5/vyora/avatars/u1/old.jpg"
        )
        assertTrue(notFoundRes.deleted)
        assertTrue(notFoundRes.alreadyGone)

        val tokenOnlyRepo = StorageMediaRepository(
            appContext = context,
            auth = FirebaseAuth.getInstance(),
            httpClient = mockHttp,
            cloudinaryApiKeyOverride = "",
            cloudinaryApiSecretOverride = ""
        )
        val tokenRes = tokenOnlyRepo.deleteCloudObject(
            url = "https://res.cloudinary.com/vyora-demo/image/upload/v5/vyora/avatars/u1/recent.jpg",
            deleteToken = "del_tok_xyz"
        )
        assertTrue(tokenRes.deleted)
        assertFalse(tokenRes.alreadyGone)
    }
}
