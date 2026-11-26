package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AdCampaign
import com.example.data.model.AdminSettings
import com.example.data.model.GiftSplitCalculator
import com.example.data.model.LiveGiftCatalog
import com.example.media.ApkExportHelper
import com.example.media.CloudAudioRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EconomyWalletAndTrendsTest {

    @Test
    fun `gift split calculator enforces 75 host and 25 app split deterministically`() {
        val sparkSplit = GiftSplitCalculator.calculateSplit(
            pointsCost = 5L,
            pointValueUsd = 0.01,
            hostSharePercent = 75L
        )
        assertEquals(5L, sparkSplit.grossPoints)
        assertEquals(4L, sparkSplit.hostPointsEarned)
        assertEquals(1L, sparkSplit.appPointsEarned)
        assertEquals(75L, sparkSplit.hostSharePercent)
        assertEquals(25L, sparkSplit.appSharePercent)
        assertEquals(5L, sparkSplit.hostPointsEarned + sparkSplit.appPointsEarned)

        val hundredSplit = GiftSplitCalculator.calculateSplit(
            pointsCost = 100L,
            pointValueUsd = 0.01,
            hostSharePercent = 75L
        )
        assertEquals(75L, hundredSplit.hostPointsEarned)
        assertEquals(25L, hundredSplit.appPointsEarned)
        assertEquals(0.75, hundredSplit.hostAmountUsd, 0.0001)
        assertEquals(0.25, hundredSplit.appAmountUsd, 0.0001)

        val customSplit = GiftSplitCalculator.calculateSplit(
            pointsCost = 250L,
            pointValueUsd = 0.02,
            hostSharePercent = 80L
        )
        assertEquals(200L, customSplit.hostPointsEarned)
        assertEquals(50L, customSplit.appPointsEarned)
        assertEquals(4.0, customSplit.hostAmountUsd, 0.0001)
        assertEquals(1.0, customSplit.appAmountUsd, 0.0001)

        val clampedSplit = GiftSplitCalculator.calculateSplit(
            pointsCost = -50L,
            pointValueUsd = -1.0,
            hostSharePercent = 150L
        )
        assertTrue(clampedSplit.grossPoints >= 1L)
        assertTrue(clampedSplit.hostPointsEarned >= 0L)
        assertTrue(clampedSplit.appPointsEarned >= 0L)
        assertEquals(100L, clampedSplit.hostSharePercent)
        assertEquals(0L, clampedSplit.appSharePercent)
    }

    @Test
    fun `admin settings converts egp usd and points without negative values`() {
        val settings = AdminSettings(
            pointValueUsd = 0.01,
            usdToEgpRate = 50.0
        )
        assertEquals(2.0, settings.usdForEgp(100.0), 0.001)
        assertEquals(200L, settings.pointsForEgp(100.0))
        assertEquals(100.0, settings.egpForPoints(200L), 0.001)

        // Negative values must safely clamp to zero
        assertEquals(0.0, settings.usdForEgp(-500.0), 0.0001)
        assertEquals(0L, settings.pointsForEgp(-500.0))
        assertEquals(0.0, settings.egpForPoints(-25L), 0.0001)
    }

    @Test
    fun `gift catalog includes starter spark gift and ascending pricing`() {
        val ids = LiveGiftCatalog.items.map { it.id }
        assertTrue(ids.contains("spark"))
        assertTrue(ids.contains("rose"))
        assertTrue(ids.contains("rocket"))
        assertEquals(5L, LiveGiftCatalog.items.first { it.id == "spark" }.pointsCost)
        assertTrue(LiveGiftCatalog.items.zipWithNext().all { (a, b) -> a.pointsCost <= b.pointsCost })
    }

    @Test
    fun `audius trending parser extracts streamable trending songs cleanly`() {
        val json = """
            {
              "data": [
                {
                  "id": "tr_901",
                  "title": "Cairo Nights Beat",
                  "is_streamable": true,
                  "duration": 142,
                  "play_count": 48200,
                  "user": { "name": "Nile Producer", "handle": "nile_prod" },
                  "artwork": { "150x150": "https://cdn.example.com/art150.jpg" }
                },
                {
                  "id": "tr_902",
                  "title": "Private Track",
                  "is_streamable": false,
                  "duration": 90,
                  "play_count": 100,
                  "user": { "handle": "hidden_user" }
                },
                {
                  "id": "tr_903",
                  "title": "Handle Fallback Song",
                  "is_streamable": true,
                  "duration": 45,
                  "user": { "handle": "viral_dj" }
                }
              ]
            }
        """.trimIndent()

        val tracks = CloudAudioRepository.parseAudiusTrendingJson(json)
        assertEquals(2, tracks.size)
        assertEquals("audius_tr_901", tracks[0].id)
        assertEquals("Cairo Nights Beat", tracks[0].title)
        assertEquals("Nile Producer", tracks[0].artist)
        assertEquals(142L, tracks[0].durationSec)
        assertEquals(48200L, tracks[0].usesCount)
        assertTrue(tracks[0].audioUrl.contains("/v1/tracks/tr_901/stream"))

        assertEquals("audius_tr_903", tracks[1].id)
        assertEquals("viral_dj", tracks[1].artist)
    }

    @Test
    fun `apk export helper and wallet topup navigation routes format correctly`() {
        assertEquals("VYORA_v1.2.3.apk", ApkExportHelper.resolveExportedApkFileName("1.2.3"))
        assertEquals("VYORA_v1.0.apk", ApkExportHelper.resolveExportedApkFileName("   "))
        assertEquals("com.aistudio.vyora.m9x7kp.fileprovider", ApkExportHelper.fileProviderAuthority("com.aistudio.vyora.m9x7kp"))

        assertEquals("wallet?topUp=true&verify=false", VyoraRoutes.wallet(topUp = true))
        assertEquals("wallet?topUp=false&verify=false", VyoraRoutes.wallet(topUp = false))
    }

    @Test
    fun `new localized strings exist in english and arabic`() {
        val baseCtx = ApplicationProvider.getApplicationContext<Context>()

        val enCfg = Configuration(baseCtx.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        val enCtx = baseCtx.createConfigurationContext(enCfg)
        assertTrue(enCtx.getString(R.string.trending_songs_title).isNotBlank())
        assertTrue(enCtx.getString(R.string.wallet_topup_title).isNotBlank())
        assertTrue(enCtx.getString(R.string.export_current_apk_btn).contains("APK"))

        val arCfg = Configuration(baseCtx.resources.configuration).apply { setLocale(Locale.forLanguageTag("ar")) }
        val arCtx = baseCtx.createConfigurationContext(arCfg)
        assertTrue(arCtx.getString(R.string.trending_songs_title).contains("الترند"))
        assertTrue(arCtx.getString(R.string.wallet_topup_title).contains("المحفظة"))
        assertTrue(arCtx.getString(R.string.export_current_apk_btn).contains("APK"))

        assertTrue(enCtx.getString(R.string.ad_source_image).isNotBlank())
        assertTrue(enCtx.getString(R.string.ad_mode_until_depleted).isNotBlank())
        assertTrue(enCtx.getString(R.string.ad_edit_btn).isNotBlank())
        assertTrue(arCtx.getString(R.string.ad_source_image).contains("صورة"))
        assertTrue(arCtx.getString(R.string.ad_mode_until_depleted).contains("الرصيد"))
        assertTrue(arCtx.getString(R.string.ad_edit_btn).contains("تعديل"))
    }

    @Test
    fun `ad campaign eligibility enforces active status, fixed expiration, and depleted balance`() {
        val now = 1_700_000_000_000L

        val fixedActive = AdCampaign(
            id = "ad_fixed",
            status = "active",
            budgetMode = "fixed_duration",
            durationDays = 7L,
            expiresAtMs = now + 3_600_000L
        )
        assertTrue(fixedActive.isEligibleToShow(now))
        assertTrue(!fixedActive.isExpired(now))

        val fixedExpired = fixedActive.copy(expiresAtMs = now - 1_000L)
        assertTrue(fixedExpired.isExpired(now))
        assertTrue(!fixedExpired.isEligibleToShow(now))

        val depletedEnough = AdCampaign(
            id = "ad_bal",
            status = "active",
            budgetMode = "until_balance_depleted",
            pointsRemaining = 4L,
            costPerImpression = 2L
        )
        assertTrue(depletedEnough.isEligibleToShow(now))
        assertTrue(!depletedEnough.isBalanceDepleted())

        val depletedLow = depletedEnough.copy(pointsRemaining = 1L)
        assertTrue(depletedLow.isBalanceDepleted())
        assertTrue(!depletedLow.isEligibleToShow(now))

        val paused = depletedEnough.copy(status = "paused")
        assertTrue(!paused.isEligibleToShow(now))
    }
}
