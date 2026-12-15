package com.example.ads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AdMobConfigTest {

    @Test
    fun `admob IDs and app-ads txt entry match requested publisher and unit IDs`() {
        assertEquals("ca-app-pub-3888834309797169~3570200918", AdMobManager.ADMOB_APP_ID)
        assertEquals("ca-app-pub-3888834309797169/9463536325", AdMobManager.INTERSTITIAL_AD_UNIT_ID)
        assertEquals(
            "google.com, pub-3888834309797169, DIRECT, f08c47fec0942fa0",
            AdMobManager.APP_ADS_TXT_LINE
        )

        val publicFile = listOf(
            File("public/app-ads.txt"),
            File("../public/app-ads.txt")
        ).firstOrNull { it.exists() }
        if (publicFile != null) {
            assertEquals(AdMobManager.APP_ADS_TXT_LINE, publicFile.readText().trim())
        }
    }

    @Test
    fun `emulator detector identifies cloud emulators without blocking real devices`() {
        assertTrue(
            AdMobManager.isEmulatorBuild(
                fingerprint = "google/sdk_gphone64_x86_64/emu64xa:15/AP31",
                model = "sdk_gphone64_x86_64",
                manufacturer = "Google",
                hardware = "ranchu",
                product = "sdk_gphone64_x86_64"
            )
        )
        assertFalse(
            AdMobManager.isEmulatorBuild(
                fingerprint = "google/panther/panther:15/AP2A",
                model = "Pixel 7",
                manufacturer = "Google",
                hardware = "panther",
                product = "panther"
            )
        )
    }
}
