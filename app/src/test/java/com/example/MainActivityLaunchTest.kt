package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `main activity launches and displays vyora auth screen`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(FirebaseApp.getApps(context).isNotEmpty())
        composeRule.waitForIdle()
        composeRule.onNodeWithText("VYORA").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_version_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_language_toggle").assertIsDisplayed()
    }
}
