package com.example

import com.example.data.model.AdCampaign
import com.example.data.model.AdFrequencyScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AdFrequencySchedulerTest {

    private fun makeInterstitial(id: String, status: String = "active"): AdCampaign =
        AdCampaign(
            id = id,
            title = "Ad $id",
            details = "Details $id",
            adType = "interstitial",
            budgetMode = "until_balance_depleted",
            pointsRemaining = 50L,
            costPerImpression = 2L,
            status = status
        )

    @Test
    fun `shouldShowInterstitial enforces daily cap per user`() {
        val allowed = AdFrequencyScheduler.shouldShowInterstitial(
            adsEnabled = true,
            lastShownAtMs = 1_000_000L,
            cooldownSec = 25L,
            todayShownCount = 4,
            maxPerDayPerUser = 5L,
            swipesSinceLastAd = 4,
            targetSwipeGap = 3,
            nowMs = 1_100_000L
        )
        assertTrue(allowed)

        val blocked = AdFrequencyScheduler.shouldShowInterstitial(
            adsEnabled = true,
            lastShownAtMs = 1_000_000L,
            cooldownSec = 25L,
            todayShownCount = 5,
            maxPerDayPerUser = 5L,
            swipesSinceLastAd = 10,
            targetSwipeGap = 3,
            nowMs = 1_200_000L
        )
        assertFalse(blocked)
    }

    @Test
    fun `shouldShowInterstitial enforces cooldown and swipe gap`() {
        // Cooldown not elapsed
        assertFalse(
            AdFrequencyScheduler.shouldShowInterstitial(
                adsEnabled = true,
                lastShownAtMs = 1_000_000L,
                cooldownSec = 30L,
                todayShownCount = 1,
                maxPerDayPerUser = 5L,
                swipesSinceLastAd = 6,
                targetSwipeGap = 3,
                nowMs = 1_015_000L
            )
        )

        // Swipe gap not reached
        assertFalse(
            AdFrequencyScheduler.shouldShowInterstitial(
                adsEnabled = true,
                lastShownAtMs = 1_000_000L,
                cooldownSec = 30L,
                todayShownCount = 1,
                maxPerDayPerUser = 5L,
                swipesSinceLastAd = 2,
                targetSwipeGap = 3,
                nowMs = 1_050_000L
            )
        )

        // Global ads switch disabled
        assertFalse(
            AdFrequencyScheduler.shouldShowInterstitial(
                adsEnabled = false,
                lastShownAtMs = 0L,
                cooldownSec = 10L,
                todayShownCount = 0,
                maxPerDayPerUser = 5L,
                swipesSinceLastAd = 10,
                targetSwipeGap = 1,
                nowMs = 2_000_000L
            )
        )
    }

    @Test
    fun `pickRandomGap always stays within configured min and max bounds`() {
        val rng = Random(42)
        repeat(50) {
            val gap = AdFrequencyScheduler.pickRandomGap(minGap = 3L, maxGap = 6L, random = rng)
            assertTrue("Expected gap in 3..6, got $gap", gap in 3..6)
        }
        assertEquals(4, AdFrequencyScheduler.pickRandomGap(minGap = 4L, maxGap = 4L, random = rng))
    }

    @Test
    fun `pickRandomInterstitialAd selects eligible interstitials without repeating in cycle`() {
        val ads = listOf(
            makeInterstitial("a1"),
            makeInterstitial("a2"),
            makeInterstitial("a3"),
            AdCampaign(id = "b1", adType = "banner", status = "active", pointsRemaining = 100L),
            makeInterstitial("paused1", status = "paused")
        )
        val rng = Random(123)
        var shownCycle = emptySet<String>()
        val pickedIds = mutableListOf<String>()

        repeat(3) {
            val res = AdFrequencyScheduler.pickRandomInterstitialAd(
                ads = ads,
                shownIdsInCycle = shownCycle,
                nowMs = 5_000_000L,
                random = rng
            )
            assertNotNull(res)
            pickedIds += res!!.first.id
            shownCycle = res.second
        }

        // All 3 eligible interstitial ads visited before repeating, and no banners or paused ads picked
        assertEquals(setOf("a1", "a2", "a3"), pickedIds.toSet())

        // 4th pick resets cycle cleanly
        val fourth = AdFrequencyScheduler.pickRandomInterstitialAd(
            ads = ads,
            shownIdsInCycle = shownCycle,
            nowMs = 5_000_000L,
            random = rng
        )
        assertNotNull(fourth)
        assertEquals(setOf(fourth!!.first.id), fourth.second)

        // Empty when no interstitials exist
        assertNull(
            AdFrequencyScheduler.pickRandomInterstitialAd(
                ads = listOf(AdCampaign(id = "b_only", adType = "banner", status = "active")),
                shownIdsInCycle = emptySet(),
                nowMs = 5_000_000L
            )
        )
    }
}
