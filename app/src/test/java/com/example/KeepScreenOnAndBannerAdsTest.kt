package com.example

import com.example.data.model.AdCampaign
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelAdPlacement
import com.example.data.model.ChannelAdResolver
import com.example.data.model.ResolvedBottomBannerAd
import com.example.ui.components.KeepScreenOnPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepScreenOnAndBannerAdsTest {

    @Test
    fun `KeepScreenOnPolicy keeps screen awake only during foreground active playback`() {
        assertTrue(KeepScreenOnPolicy.shouldKeepAwake(isPlaybackActive = true, isLifecycleStarted = true))
        assertFalse(KeepScreenOnPolicy.shouldKeepAwake(isPlaybackActive = false, isLifecycleStarted = true))
        assertFalse(KeepScreenOnPolicy.shouldKeepAwake(isPlaybackActive = true, isLifecycleStarted = false))
        assertFalse(KeepScreenOnPolicy.shouldKeepAwake(isPlaybackActive = false, isLifecycleStarted = false))
    }

    @Test
    fun `ChannelAd eligibility tolerates minor positive clock skew and rejects expired or inactive ads`() {
        val now = 1_800_000_000_000L
        val slightAheadAd = ChannelAd(
            id = "ad_skew",
            channelId = "ch_1",
            title = "Channel Promo",
            placement = ChannelAdPlacement.BANNER.key,
            startAtMs = now + 25_000L, // 25s ahead of viewer clock
            endAtMs = now + 3_600_000L,
            isActive = true
        )
        assertTrue(slightAheadAd.isEligibleAt(now))

        val farFutureAd = slightAheadAd.copy(startAtMs = now + 300_000L)
        assertFalse(farFutureAd.isEligibleAt(now))

        val expiredAd = slightAheadAd.copy(startAtMs = now - 7_200_000L, endAtMs = now - 1_000L)
        assertFalse(expiredAd.isEligibleAt(now))

        val pausedAd = slightAheadAd.copy(isActive = false)
        assertFalse(pausedAd.isEligibleAt(now))
    }

    @Test
    fun `ChannelAdResolver shows global admin banners across all channels while isolating channel ads`() {
        val now = 1_800_000_000_000L

        val chABanner = ChannelAd(
            id = "chA_banner",
            channelId = "channel_a",
            title = "Channel A Sponsor",
            placement = ChannelAdPlacement.BANNER.key,
            startAtMs = now - 1_000L,
            endAtMs = now + 3_600_000L,
            isActive = true
        )
        val chAInterstitial = ChannelAd(
            id = "chA_interstitial",
            channelId = "channel_a",
            title = "Channel A Break",
            placement = ChannelAdPlacement.INTERSTITIAL.key,
            startAtMs = now - 1_000L,
            endAtMs = now + 3_600_000L,
            isActive = true
        )
        val chBBanner = ChannelAd(
            id = "chB_banner",
            channelId = "channel_b",
            title = "Channel B Sponsor",
            placement = ChannelAdPlacement.BANNER.key,
            startAtMs = now - 1_000L,
            endAtMs = now + 3_600_000L,
            isActive = true
        )

        val adminBanner = AdCampaign(
            id = "admin_banner_1",
            title = "Global Platform Banner",
            adType = "banner",
            budgetMode = "fixed_duration",
            expiresAtMs = now + 86_400_000L,
            status = "active"
        )
        val adminInterstitial = AdCampaign(
            id = "admin_interstitial_1",
            title = "Global Interstitial",
            adType = "interstitial",
            budgetMode = "fixed_duration",
            expiresAtMs = now + 86_400_000L,
            status = "active"
        )
        val pausedBanner = adminBanner.copy(id = "admin_banner_paused", status = "paused")

        val allChannelAds = listOf(chABanner, chAInterstitial, chBBanner)
        val allPlatformAds = listOf(adminBanner, adminInterstitial, pausedBanner)

        // Channel A sees Channel A's banner + Global Admin banner, never Channel B's banner or interstitials
        val channelARotation = ChannelAdResolver.buildEligibleBottomBannerRotation(
            channelId = "channel_a",
            channelAds = allChannelAds,
            platformAds = allPlatformAds,
            allowChannelAds = true,
            allowPlatformAds = true,
            nowMs = now
        )
        assertEquals(2, channelARotation.size)
        assertEquals("chA_banner", (channelARotation[0] as ResolvedBottomBannerAd.ChannelBanner).ad.id)
        assertEquals("admin_banner_1", (channelARotation[1] as ResolvedBottomBannerAd.PlatformBanner).ad.id)

        // Channel directory (VyoraChannelsScreen) sees Global Admin banner for all users
        val directoryRotation = ChannelAdResolver.buildEligibleBottomBannerRotation(
            channelId = "",
            channelAds = emptyList(),
            platformAds = allPlatformAds,
            allowChannelAds = false,
            allowPlatformAds = true,
            nowMs = now
        )
        assertEquals(1, directoryRotation.size)
        assertEquals("admin_banner_1", (directoryRotation[0] as ResolvedBottomBannerAd.PlatformBanner).ad.id)

        // When global platform ads are disabled and channel ads disabled, list is empty
        val disabledRotation = ChannelAdResolver.buildEligibleBottomBannerRotation(
            channelId = "channel_a",
            channelAds = allChannelAds,
            platformAds = allPlatformAds,
            allowChannelAds = false,
            allowPlatformAds = false,
            nowMs = now
        )
        assertTrue(disabledRotation.isEmpty())
    }
}
