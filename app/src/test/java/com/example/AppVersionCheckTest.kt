package com.example

import com.example.data.model.AdminSettings
import com.example.data.model.AppUpdateUrlComparator
import com.example.data.model.AppVersionCheckResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionCheckTest {

    @Test
    fun adminSettings_triggersUpdateWhenDownloadUrlDiffersAndHonorsPromptToggle() {
        val currentDeviceUrl = "https://cdn.example.com/vyora-v1.apk"
        val settings = AdminSettings(
            appUpdatePromptEnabled = true,
            appUpdateForceMandatory = false,
            apkDownloadUrl = "https://cdn.example.com/vyora-v2.apk"
        )

        // Different download URL triggers optional prompt (dismissible via Skip)
        assertTrue(settings.hasNewDownloadUrl(currentDeviceUrl))
        assertFalse(settings.isMandatoryUpdate())
        assertTrue(settings.shouldPromptAppUpdate(dismissedThisLaunch = false, currentDeviceDownloadUrl = currentDeviceUrl))
        assertFalse(settings.shouldPromptAppUpdate(dismissedThisLaunch = true, currentDeviceDownloadUrl = currentDeviceUrl))

        // Once user device URL matches dashboard URL -> no prompt
        assertFalse(settings.hasNewDownloadUrl("https://cdn.example.com/vyora-v2.apk"))
        assertFalse(
            settings.shouldPromptAppUpdate(
                dismissedThisLaunch = false,
                currentDeviceDownloadUrl = "https://cdn.example.com/vyora-v2.apk"
            )
        )

        // Turning off prompt toggle hides message even if URLs differ
        val hiddenPrompt = settings.copy(appUpdatePromptEnabled = false)
        assertFalse(hiddenPrompt.shouldPromptAppUpdate(dismissedThisLaunch = false, currentDeviceDownloadUrl = currentDeviceUrl))
    }

    @Test
    fun adminSettings_forceMandatoryBlocksSkipWhenUrlDiffers() {
        val currentDeviceUrl = AdminSettings.DEFAULT_APK_DOWNLOAD_URL
        val forced = AdminSettings(
            appUpdatePromptEnabled = true,
            appUpdateForceMandatory = true,
            apkDownloadUrl = "https://cdn.example.com/vyora-v3.apk"
        )

        assertTrue(forced.isMandatoryUpdate())
        assertTrue(forced.shouldPromptAppUpdate(dismissedThisLaunch = false, currentDeviceDownloadUrl = currentDeviceUrl))
        assertTrue(forced.shouldPromptAppUpdate(dismissedThisLaunch = true, currentDeviceDownloadUrl = currentDeviceUrl))

        // Turning off prompt toggle hides even when mandatory flag was preserved
        assertFalse(
            forced.copy(appUpdatePromptEnabled = false)
                .shouldPromptAppUpdate(dismissedThisLaunch = false, currentDeviceDownloadUrl = currentDeviceUrl)
        )
    }

    @Test
    fun adminSettings_minSupportedVersionEnforcesMandatoryOnlyWhenVersionIsLower() {
        val settings = AdminSettings(
            appUpdatePromptEnabled = true,
            appUpdateForceMandatory = true,
            appMinSupportedVersion = "1.5",
            apkDownloadUrl = "https://cdn.example.com/vyora-v2.apk"
        )

        // User on 1.9 (>= 1.5): NOT mandatory update (can skip)
        assertFalse(settings.isMandatoryUpdate("1.9"))
        assertFalse(
            settings.shouldPromptAppUpdate(
                dismissedThisLaunch = true,
                currentDeviceDownloadUrl = "https://cdn.example.com/vyora-v1.apk",
                currentVersion = "1.9"
            )
        )

        // User on 1.2 (< 1.5): Mandatory update
        assertTrue(settings.isMandatoryUpdate("1.2"))
        assertTrue(
            settings.shouldPromptAppUpdate(
                dismissedThisLaunch = true,
                currentDeviceDownloadUrl = "https://cdn.example.com/vyora-v1.apk",
                currentVersion = "1.2"
            )
        )

        // AppVersionCheckResponse isActuallyMandatory
        val res19 = AppVersionCheckResponse(
            updateRequired = true,
            isMandatory = true,
            minSupportedVersion = "1.5",
            currentVersion = "1.9"
        )
        assertFalse(res19.isActuallyMandatory())

        val res12 = AppVersionCheckResponse(
            updateRequired = true,
            isMandatory = true,
            minSupportedVersion = "1.5",
            currentVersion = "1.2"
        )
        assertTrue(res12.isActuallyMandatory())
    }

    @Test
    fun appUpdateUrlComparator_normalizesTrailingSlashHostCaseAndFragments() {
        assertEquals(
            "https://cdn.example.com/releases/VYORA.apk",
            AppUpdateUrlComparator.normalizeUrl("  HTTPS://CDN.Example.COM/releases/VYORA.apk/#top ")
        )
        assertFalse(
            AppUpdateUrlComparator.isDifferentDownloadUrl(
                currentDeviceUrl = "https://CDN.Example.com/releases/VYORA.apk/",
                targetDownloadUrl = "https://cdn.example.com/releases/VYORA.apk"
            )
        )
        assertTrue(
            AppUpdateUrlComparator.isDifferentDownloadUrl(
                currentDeviceUrl = "https://cdn.example.com/releases/VYORA-1.apk",
                targetDownloadUrl = "https://cdn.example.com/releases/VYORA-2.apk"
            )
        )
        assertTrue(AppUpdateUrlComparator.isValidHttpsUrl("https://cdn.example.com/vyora.apk"))
        assertFalse(AppUpdateUrlComparator.isValidHttpsUrl("http://cdn.example.com/vyora.apk"))
    }

    @Test
    fun appVersionCheckResponse_resolvesDownloadUrlFallback() {
        val withUrl = AppVersionCheckResponse(downloadUrl = "https://cdn.example.com/vyora.apk")
        assertEquals("https://cdn.example.com/vyora.apk", withUrl.resolvedDownloadUrl())

        val blankUrl = AppVersionCheckResponse(downloadUrl = "")
        assertEquals(AdminSettings.DEFAULT_APK_DOWNLOAD_URL, blankUrl.resolvedDownloadUrl())
    }

    @Test
    fun adminSettings_triggersUpdateForLowerVersionEvenWhenDownloadUrlIsUnchanged() {
        val sameUrl = AdminSettings.DEFAULT_APK_DOWNLOAD_URL
        val settings = AdminSettings(
            appUpdatePromptEnabled = true,
            appUpdateForceMandatory = false,
            appLatestVersion = "2.1",
            appMinSupportedVersion = "1.5",
            apkDownloadUrl = sameUrl
        )

        // User on 2.0 (< 2.1) sees optional update even though URL did not change
        assertTrue(settings.hasAvailableUpdate(currentDeviceDownloadUrl = sameUrl, currentVersion = "2.0"))
        assertTrue(
            settings.shouldPromptAppUpdate(
                dismissedThisLaunch = false,
                currentDeviceDownloadUrl = sameUrl,
                currentVersion = "2.0"
            )
        )
        assertFalse(settings.isMandatoryUpdate("2.0"))

        // User on 1.2 (< minSupported 1.5) sees mandatory update
        assertTrue(settings.isMandatoryUpdate("1.2"))
        assertTrue(
            settings.shouldPromptAppUpdate(
                dismissedThisLaunch = true,
                currentDeviceDownloadUrl = sameUrl,
                currentVersion = "1.2"
            )
        )

        // User already on 2.1 or 2.2 does NOT see update prompt
        assertFalse(settings.hasAvailableUpdate(currentDeviceDownloadUrl = sameUrl, currentVersion = "2.1"))
        assertFalse(
            settings.shouldPromptAppUpdate(
                dismissedThisLaunch = false,
                currentDeviceDownloadUrl = "https://other.example.com/old.apk",
                currentVersion = "2.2"
            )
        )

        // AppVersionCheckResponse.shouldShowToUser validates client version strictly
        val apiRespSameVer = AppVersionCheckResponse(
            updateRequired = true,
            isMandatory = false,
            latestVersion = "2.1",
            currentVersion = "2.1",
            promptEnabled = true
        )
        assertFalse(apiRespSameVer.shouldShowToUser(dismissedThisLaunch = false))

        val apiRespOldVer = apiRespSameVer.copy(currentVersion = "2.0")
        assertTrue(apiRespOldVer.shouldShowToUser(dismissedThisLaunch = false))
        assertFalse(apiRespOldVer.shouldShowToUser(dismissedThisLaunch = true))
    }
}
