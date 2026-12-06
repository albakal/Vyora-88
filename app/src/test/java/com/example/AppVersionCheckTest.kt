package com.example

import com.example.data.model.AdminSettings
import com.example.data.model.AppVersionCheckResponse
import com.example.data.model.AppVersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionCheckTest {

    @Test
    fun adminSettings_minimumSupportedVersionForcesMandatoryUpdate() {
        val settings = AdminSettings(
            appUpdatePromptEnabled = true,
            appLatestVersion = "2.5",
            appMinSupportedVersion = "2.0",
            appUpdateForceMandatory = false,
            apkDownloadUrl = "https://example.com/vyora-v2.5.apk"
        )

        // Installed 1.9 is below minSupportedVersion (2.0) -> mandatory even when dismissed
        assertTrue(settings.isVersionBelowMinimum("1.9"))
        assertTrue(settings.isMandatoryUpdate("1.9"))
        assertTrue(settings.shouldPromptAppUpdate(dismissedThisLaunch = false, installedVersion = "1.9"))
        assertTrue(settings.shouldPromptAppUpdate(dismissedThisLaunch = true, installedVersion = "1.9"))

        // Installed 2.1 is >= min (2.0) and < latest (2.5) -> optional update with skip
        assertFalse(settings.isVersionBelowMinimum("2.1"))
        assertFalse(settings.isMandatoryUpdate("2.1"))
        assertTrue(settings.shouldPromptAppUpdate(dismissedThisLaunch = false, installedVersion = "2.1"))
        assertFalse(settings.shouldPromptAppUpdate(dismissedThisLaunch = true, installedVersion = "2.1"))

        // Installed 2.5 matches latest -> no prompt
        assertFalse(settings.shouldPromptAppUpdate(dismissedThisLaunch = false, installedVersion = "2.5"))
    }

    @Test
    fun adminSettings_forceMandatoryOverridesOptionalVersion() {
        val forced = AdminSettings(
            appUpdatePromptEnabled = true,
            appLatestVersion = "2.5",
            appMinSupportedVersion = "2.0",
            appUpdateForceMandatory = true,
            apkDownloadUrl = "https://example.com/vyora-v2.5.apk"
        )

        // Even though 2.2 >= min (2.0), forceMandatory=true prevents skipping
        assertTrue(forced.isMandatoryUpdate("2.2"))
        assertTrue(forced.shouldPromptAppUpdate(dismissedThisLaunch = true, installedVersion = "2.2"))
    }

    @Test
    fun appVersionComparator_handlesMultiSegmentVersions() {
        assertTrue(AppVersionComparator.compareVersions("2.0", "2.10") < 0)
        assertTrue(AppVersionComparator.compareVersions("1.9.5", "2.0") < 0)
        assertEquals(0, AppVersionComparator.compareVersions("v2.5.0", "2.5"))
        assertTrue(AppVersionComparator.compareVersions("2.6", "2.5.9") > 0)
    }

    @Test
    fun appVersionCheckResponse_resolvesDownloadUrlFallback() {
        val withUrl = AppVersionCheckResponse(downloadUrl = "https://cdn.example.com/vyora.apk")
        assertEquals("https://cdn.example.com/vyora.apk", withUrl.resolvedDownloadUrl())

        val blankUrl = AppVersionCheckResponse(downloadUrl = "")
        assertEquals(AdminSettings.DEFAULT_APK_DOWNLOAD_URL, blankUrl.resolvedDownloadUrl())
    }
}
