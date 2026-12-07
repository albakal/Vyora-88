package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.ui.auth.AuthSessionDecider
import com.example.ui.auth.StartupAuthAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AuthSessionPersistenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun authSessionDecider_entersHomeDirectlyWhenFirebaseSessionActive() {
        val action = AuthSessionDecider.decideStartupAction(
            hasFirebaseCurrentUser = true,
            currentFirebaseUid = "uid_123",
            hasPendingOAuthResult = false,
            persistSessionEnabled = true,
            explicitlySignedOut = false,
            savedSessionUid = "uid_123",
            savedGoogleIdToken = "",
            savedFirebaseIdToken = "",
            pendingAccountSignOutUid = ""
        )
        assertEquals(StartupAuthAction.ENTER_HOME_IMMEDIATELY, action)
    }

    @Test
    fun authSessionDecider_restoresSilentlyWhenTokenSavedAndNotSignedOut() {
        val action = AuthSessionDecider.decideStartupAction(
            hasFirebaseCurrentUser = false,
            currentFirebaseUid = "",
            hasPendingOAuthResult = false,
            persistSessionEnabled = true,
            explicitlySignedOut = false,
            savedSessionUid = "uid_123",
            savedGoogleIdToken = "eyJ_google_token",
            savedFirebaseIdToken = "eyJ_firebase_token",
            pendingAccountSignOutUid = ""
        )
        assertEquals(StartupAuthAction.RESTORE_SILENTLY, action)
    }

    @Test
    fun authSessionDecider_consumesPendingOAuthBeforeShowingAuthScreen() {
        val action = AuthSessionDecider.decideStartupAction(
            hasFirebaseCurrentUser = false,
            currentFirebaseUid = "",
            hasPendingOAuthResult = true,
            persistSessionEnabled = true,
            explicitlySignedOut = false,
            savedSessionUid = "",
            savedGoogleIdToken = "",
            savedFirebaseIdToken = "",
            pendingAccountSignOutUid = ""
        )
        assertEquals(StartupAuthAction.CONSUME_PENDING_OAUTH, action)
    }

    @Test
    fun authSessionDecider_showsAuthScreenWithoutPopupForNewOrSignedOutUsers() {
        val freshUserAction = AuthSessionDecider.decideStartupAction(
            hasFirebaseCurrentUser = false,
            currentFirebaseUid = "",
            hasPendingOAuthResult = false,
            persistSessionEnabled = true,
            explicitlySignedOut = false,
            savedSessionUid = "",
            savedGoogleIdToken = "",
            savedFirebaseIdToken = "",
            pendingAccountSignOutUid = ""
        )
        assertEquals(StartupAuthAction.SHOW_AUTH_SCREEN, freshUserAction)

        val signedOutAction = AuthSessionDecider.decideStartupAction(
            hasFirebaseCurrentUser = false,
            currentFirebaseUid = "",
            hasPendingOAuthResult = false,
            persistSessionEnabled = true,
            explicitlySignedOut = true,
            savedSessionUid = "uid_123",
            savedGoogleIdToken = "eyJ_google_token",
            savedFirebaseIdToken = "",
            pendingAccountSignOutUid = ""
        )
        assertEquals(StartupAuthAction.SHOW_AUTH_SCREEN, signedOutAction)
    }

    @Test
    fun appPreferencesRepository_persistsTokensAcrossRestartsAndClearsOnSignOut() = runTest {
        val prefsFile = File(tempFolder.root, "vyora_auth_test.preferences_pb")

        // First launch: sign in and persist tokens to disk
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val repo1 = AppPreferencesRepository(
            PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        )
        repo1.saveAuthSession(
            uid = "uid_vyora_1",
            email = "creator@vyora.app",
            googleIdToken = "google_id_tok_abc",
            firebaseIdToken = "firebase_jwt_xyz",
            updatedAtMs = 1_750_000_000_000L
        )
        val saved1 = repo1.preferencesFlow.first()
        assertTrue(saved1.persistSessionEnabled)
        assertFalse(saved1.explicitlySignedOut)
        assertTrue(saved1.hasPersistedSession())
        scope1.cancel()

        // Second launch (fresh DataStore reader simulating app restart / APK update)
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val repo2 = AppPreferencesRepository(
            PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        )
        val reloaded = repo2.preferencesFlow.first()
        assertTrue(reloaded.persistSessionEnabled)
        assertFalse(reloaded.explicitlySignedOut)
        assertTrue(reloaded.hasPersistedSession())
        assertEquals("uid_vyora_1", reloaded.savedSessionUid)
        assertEquals("creator@vyora.app", reloaded.savedSessionEmail)
        assertEquals("google_id_tok_abc", reloaded.savedGoogleIdToken)
        assertEquals("firebase_jwt_xyz", reloaded.savedFirebaseIdToken)

        // Token refresh without passing googleIdToken preserves previously saved google token
        repo2.saveAuthSession(
            uid = "uid_vyora_1",
            email = "creator@vyora.app",
            googleIdToken = null,
            firebaseIdToken = "firebase_jwt_refreshed",
            updatedAtMs = 1_750_000_050_000L
        )
        val refreshed = repo2.preferencesFlow.first()
        assertEquals("google_id_tok_abc", refreshed.savedGoogleIdToken)
        assertEquals("firebase_jwt_refreshed", refreshed.savedFirebaseIdToken)

        // Explicit sign out clears cached tokens and sets explicitlySignedOut = true
        repo2.markExplicitSignOut()
        val cleared = repo2.preferencesFlow.first()
        assertTrue(cleared.explicitlySignedOut)
        assertFalse(cleared.hasPersistedSession())
        assertEquals("", cleared.savedSessionUid)
        assertEquals("", cleared.savedGoogleIdToken)
        assertEquals("", cleared.savedFirebaseIdToken)
        scope2.cancel()

        val manualPref = AppPreferences(
            persistSessionEnabled = true,
            explicitlySignedOut = false,
            savedSessionUid = "u1"
        )
        assertTrue(manualPref.hasPersistedSession())
    }
}
