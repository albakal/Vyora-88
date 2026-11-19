package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AdminSettings
import com.example.data.remote.StorageMediaRepository
import com.example.ui.feed.WatchWheelLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WatchWheelAndUploadTest {

    @Test
    fun `adminSettings model provides valid watch wheel defaults and custom toggles`() {
        val defaults = AdminSettings(id = "global")
        assertTrue(defaults.watchWheelEnabled)
        assertEquals(30L, defaults.watchWheelCycleSec)
        assertEquals(5L, defaults.watchWheelPointsPerCycle)
        assertEquals(60L, defaults.watchWheelDailyCapCycles)

        val disabled = AdminSettings(
            id = "global",
            pointValueUsd = 0.02,
            minWithdrawalUsd = 5.0,
            rewardsEnabled = true,
            maxVideoDurationSec = 120L,
            watchWheelEnabled = false,
            watchWheelCycleSec = 45L,
            watchWheelPointsPerCycle = 10L,
            watchWheelDailyCapCycles = 40L
        )
        assertFalse(disabled.watchWheelEnabled)
        assertEquals(45L, disabled.watchWheelCycleSec)
        assertEquals(10L, disabled.watchWheelPointsPerCycle)
        assertEquals(40L, disabled.watchWheelDailyCapCycles)
    }

    @Test
    fun `watch wheel pauses when admin disables it or video is paused or screen inactive`() {
        val pausedVideo = WatchWheelLogic.advanceTick(
            currentElapsedMillis = 12_000L,
            deltaMillis = 1_000L,
            cycleSec = 30L,
            isEnabled = true,
            isScreenActive = true,
            isVideoPlaying = false,
            isClaiming = false,
            isDailyCapReached = false
        )
        assertEquals(12_000L, pausedVideo.nextElapsedMillis)
        assertFalse(pausedVideo.cycleCompleted)

        val adminOff = WatchWheelLogic.advanceTick(
            currentElapsedMillis = 12_000L,
            deltaMillis = 1_000L,
            cycleSec = 30L,
            isEnabled = false,
            isScreenActive = true,
            isVideoPlaying = true,
            isClaiming = false,
            isDailyCapReached = false
        )
        assertEquals(12_000L, adminOff.nextElapsedMillis)
        assertFalse(adminOff.cycleCompleted)

        val inactiveScreen = WatchWheelLogic.advanceTick(
            currentElapsedMillis = 12_000L,
            deltaMillis = 1_000L,
            cycleSec = 30L,
            isEnabled = true,
            isScreenActive = false,
            isVideoPlaying = true,
            isClaiming = false,
            isDailyCapReached = false
        )
        assertEquals(12_000L, inactiveScreen.nextElapsedMillis)
        assertFalse(inactiveScreen.cycleCompleted)

        val capped = WatchWheelLogic.advanceTick(
            currentElapsedMillis = 0L,
            deltaMillis = 500L,
            cycleSec = 30L,
            isEnabled = true,
            isScreenActive = true,
            isVideoPlaying = true,
            isClaiming = false,
            isDailyCapReached = true
        )
        assertEquals(0L, capped.nextElapsedMillis)
        assertFalse(capped.cycleCompleted)
    }

    @Test
    fun `watch wheel advances and completes cycle when playback reaches target seconds`() {
        val mid = WatchWheelLogic.advanceTick(
            currentElapsedMillis = 14_500L,
            deltaMillis = 500L,
            cycleSec = 30L,
            isEnabled = true,
            isScreenActive = true,
            isVideoPlaying = true,
            isClaiming = false,
            isDailyCapReached = false
        )
        assertEquals(15_000L, mid.nextElapsedMillis)
        assertFalse(mid.cycleCompleted)
        assertEquals(0.5f, WatchWheelLogic.computeProgress(mid.nextElapsedMillis, 30L, false), 0.001f)
        assertEquals(15L, WatchWheelLogic.computeRemainingSeconds(mid.nextElapsedMillis, 30L))

        val completed = WatchWheelLogic.advanceTick(
            currentElapsedMillis = 29_750L,
            deltaMillis = 250L,
            cycleSec = 30L,
            isEnabled = true,
            isScreenActive = true,
            isVideoPlaying = true,
            isClaiming = false,
            isDailyCapReached = false,
            isVideoAlreadyRewarded = false
        )
        assertTrue(completed.cycleCompleted)
        assertEquals(30_000L, completed.nextElapsedMillis)
        assertEquals(30L, completed.completedWatchSeconds)
        assertEquals(1f, WatchWheelLogic.computeProgress(completed.nextElapsedMillis, 30L, dailyCapReached = true), 0.001f)

        val lockedSameVideo = WatchWheelLogic.advanceTick(
            currentElapsedMillis = 30_000L,
            deltaMillis = 1_000L,
            cycleSec = 30L,
            isEnabled = true,
            isScreenActive = true,
            isVideoPlaying = true,
            isClaiming = false,
            isDailyCapReached = false,
            isVideoAlreadyRewarded = true
        )
        assertFalse(lockedSameVideo.cycleCompleted)
        assertEquals(30_000L, lockedSameVideo.nextElapsedMillis)

        val nextUnrewardedVideo = WatchWheelLogic.advanceTick(
            currentElapsedMillis = 0L,
            deltaMillis = 1_000L,
            cycleSec = 30L,
            isEnabled = true,
            isScreenActive = true,
            isVideoPlaying = true,
            isClaiming = false,
            isDailyCapReached = false,
            isVideoAlreadyRewarded = false
        )
        assertFalse(nextUnrewardedVideo.cycleCompleted)
        assertEquals(1_000L, nextUnrewardedVideo.nextElapsedMillis)
    }

    @Test
    fun `arabic and english watch wheel strings are present`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val arCfg = Configuration(base.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("ar"))
        }
        val enCfg = Configuration(base.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("en"))
        }
        val arRes = base.createConfigurationContext(arCfg).resources
        val enRes = base.createConfigurationContext(enCfg).resources

        assertEquals("عجلة الربح من المشاهدات", arRes.getString(R.string.watch_wheel_title))
        assertEquals("تشغيل عجلة الربح للمستخدمين", arRes.getString(R.string.watch_wheel_admin_toggle))
        assertEquals("Watch Earnings Wheel", enRes.getString(R.string.watch_wheel_title))
        assertEquals("Enable Watch Wheel on Home Feed", enRes.getString(R.string.watch_wheel_admin_toggle))
    }

    @Test
    fun `cloudflare R2 signed upload ticket and quota summary parse accurately`() {
        val ticketJson = """
            {
              "ok": true,
              "objectKey": "videos/uid123/clip.mp4",
              "uploadUrl": "https://acct.r2.cloudflarestorage.com/vyora-media/videos/uid123/clip.mp4?X-Amz-Algorithm=AWS4-HMAC-SHA256",
              "cdnUrl": "https://cdn.vyora.example/videos/uid123/clip.mp4",
              "expiresInSec": 300,
              "requiredHeaders": { "Content-Type": "video/mp4" }
            }
        """.trimIndent()
        val ticket = StorageMediaRepository.parseSignedUploadResponse(ticketJson, "video/mp4")
        assertEquals("videos/uid123/clip.mp4", ticket.objectKey)
        assertTrue(ticket.uploadUrl.startsWith("https://"))
        assertEquals("https://cdn.vyora.example/videos/uid123/clip.mp4", ticket.cdnUrl)
        assertEquals(300, ticket.expiresInSec)

        val quotaJson = """
            {
              "ok": true,
              "usage": {
                "monthKey": "2026-11",
                "storageBytes": 104857600,
                "storageLimitBytes": 9500000000,
                "freeTierStorageBytes": 10000000000,
                "classAOps": 240,
                "classALimit": 950000,
                "classBOps": 4200,
                "classBLimit": 9500000,
                "uploadsCount": 42,
                "usagePercent": 1.05,
                "alertLevel": "ok",
                "uploadsBlocked": false
              }
            }
        """.trimIndent()
        val quota = StorageMediaRepository.parseQuotaSummaryResponse(quotaJson)
        assertEquals("2026-11", quota.monthKey)
        assertEquals(104857600L, quota.storageBytes)
        assertEquals(240L, quota.classAOps)
        assertEquals(4200L, quota.classBOps)
        assertEquals("ok", quota.alertLevel)
        assertFalse(quota.uploadsBlocked)

        val err429 = StorageMediaRepository.parseWorkerErrorMessage(
            429,
            """{"code":"QUOTA_GUARDRAIL_REACHED","error":"95% free-tier cap reached"}"""
        )
        assertTrue(err429.contains("QUOTA_GUARDRAIL_REACHED"))

        val err500Html = StorageMediaRepository.parseWorkerErrorMessage(500, "<html>Error 1101</html>")
        assertTrue(err500Html.contains("500"))
        assertFalse(err500Html.contains("R2 backend error"))

        assertEquals(
            "https://vyora-r2.workers.dev",
            StorageMediaRepository.normalizeSignerBaseUrl("  https://vyora-r2.workers.dev/  ")
        )
    }

    @Test
    fun `cloudinary response parsing and cardless backend resolution work properly`() {
        val sampleJson = """
            {
              "secure_url": "https://res.cloudinary.com/demo_vyora/video/upload/v1760000/vyora/videos/u1/clip.mp4",
              "public_id": "vyora/videos/u1/clip",
              "resource_type": "video"
            }
        """.trimIndent()
        val parsed = StorageMediaRepository.parseCloudinaryUploadResponse(sampleJson, "demo_vyora")
        assertEquals(
            "https://res.cloudinary.com/demo_vyora/video/upload/v1760000/vyora/videos/u1/clip.mp4",
            parsed.secureUrl
        )
        assertEquals("vyora/videos/u1/clip", parsed.publicId)
        assertEquals(
            "https://res.cloudinary.com/demo_vyora/video/upload/so_0/vyora/videos/u1/clip.jpg",
            parsed.derivedPosterUrl
        )

        val errJson = """{"error":{"message":"Upload preset not found"}}"""
        val parsedErr = StorageMediaRepository.parseCloudinaryErrorMessage(400, errJson)
        assertTrue(parsedErr.contains("Upload preset not found"))

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = StorageMediaRepository(ctx)
        repo.updateStorageConfig(
            backend = "cloudinary",
            workerUrl = "https://vyora-b2-signer.workers.dev",
            cloudName = "demo_vyora",
            uploadPreset = "vyora_unsigned"
        )
        val active = repo.resolveActiveBackend()
        assertTrue(active is com.example.data.remote.ActiveMediaBackend.Cloudinary)
        val cloudCfg = active as com.example.data.remote.ActiveMediaBackend.Cloudinary
        assertEquals("demo_vyora", cloudCfg.cloudName)
        assertEquals("vyora_unsigned", cloudCfg.uploadPreset)
    }
}
