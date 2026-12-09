package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.content.Intent
import androidx.activity.result.ActivityResult
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

enum class StartupAuthAction {
    ENTER_HOME_IMMEDIATELY,
    CONSUME_PENDING_OAUTH,
    RESTORE_SILENTLY,
    SHOW_AUTH_SCREEN
}

object AuthSessionDecider {
    fun decideStartupAction(
        hasFirebaseCurrentUser: Boolean,
        currentFirebaseUid: String,
        hasPendingOAuthResult: Boolean,
        persistSessionEnabled: Boolean,
        explicitlySignedOut: Boolean,
        savedSessionUid: String,
        savedGoogleIdToken: String,
        savedFirebaseIdToken: String,
        pendingAccountSignOutUid: String
    ): StartupAuthAction {
        val cleanUid = currentFirebaseUid.trim()
        val cleanPendingOut = pendingAccountSignOutUid.trim()
        if (hasFirebaseCurrentUser && cleanUid.isNotEmpty() && cleanUid != cleanPendingOut) {
            return StartupAuthAction.ENTER_HOME_IMMEDIATELY
        }
        if (hasPendingOAuthResult) {
            return StartupAuthAction.CONSUME_PENDING_OAUTH
        }
        val hasSavedSession = savedSessionUid.isNotBlank() ||
            savedGoogleIdToken.isNotBlank() ||
            savedFirebaseIdToken.isNotBlank()
        if (persistSessionEnabled && !explicitlySignedOut && hasSavedSession) {
            return StartupAuthAction.RESTORE_SILENTLY
        }
        return StartupAuthAction.SHOW_AUTH_SCREEN
    }
}

data class AppSigningFingerprints(
    val packageName: String,
    val sha1: String,
    val sha256: String
)

fun readAppSigningFingerprints(context: Context): AppSigningFingerprints {
    val pkg = context.packageName
    return try {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
        } else {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray()
        if (certBytes == null) {
            AppSigningFingerprints(pkg, "Unavailable", "Unavailable")
        } else {
            fun digestHex(alg: String): String =
                MessageDigest.getInstance(alg)
                    .digest(certBytes)
                    .joinToString(":") { "%02X".format(it) }
            AppSigningFingerprints(
                packageName = pkg,
                sha1 = digestHex("SHA-1"),
                sha256 = digestHex("SHA-256")
            )
        }
    } catch (e: Exception) {
        Log.w("Auth", "Failed to read signing fingerprint: ${e.message}")
        AppSigningFingerprints(pkg, "Unavailable", "Unavailable")
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.credentialUiContext(): Context {
    return findActivity() ?: this
}

private fun isTechnicalPlayServicesCancellation(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    val lower = message.lowercase()
    return lower.contains("28436") ||
        lower.contains("28444") ||
        lower.contains("16:") ||
        lower.contains("developer") ||
        lower.contains("reauth") ||
        lower.contains("sync") ||
        lower.contains("cannot find") ||
        lower.contains("blocked") ||
        lower.contains("timeout") ||
        lower.contains("internal") ||
        lower.contains("network")
}

fun observeFirebaseAuthUser(auth: FirebaseAuth = FirebaseAuth.getInstance()): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    trySend(auth.currentUser)
    awaitClose { auth.removeAuthStateListener(listener) }
}

suspend fun persistFirebaseSession(
    user: FirebaseUser?,
    prefsRepo: AppPreferencesRepository?,
    googleIdToken: String? = null
) {
    val repo = prefsRepo ?: return
    val safeUser = user ?: return
    val firebaseToken = runCatching { safeUser.getIdToken(false).await().token }.getOrNull()
    runCatching {
        repo.saveAuthSession(
            uid = safeUser.uid,
            email = safeUser.email.orEmpty(),
            googleIdToken = googleIdToken,
            firebaseIdToken = firebaseToken
        )
    }
}

fun registerAuthSessionTokenPersistence(
    auth: FirebaseAuth,
    prefsRepo: AppPreferencesRepository,
    scope: CoroutineScope
): FirebaseAuth.IdTokenListener {
    val listener = FirebaseAuth.IdTokenListener { firebaseAuth ->
        val user = firebaseAuth.currentUser ?: return@IdTokenListener
        scope.launch {
            val prefs = runCatching { prefsRepo.preferencesFlow.first() }.getOrNull()
            if (prefs?.pendingAccountSignOutUid == user.uid) return@launch
            val token = runCatching { user.getIdToken(false).await().token }.getOrNull()
            runCatching {
                prefsRepo.saveAuthSession(
                    uid = user.uid,
                    email = user.email.orEmpty(),
                    firebaseIdToken = token
                )
            }
        }
    }
    auth.addIdTokenListener(listener)
    return listener
}

suspend fun restoreSessionOnStartup(
    context: Context,
    auth: FirebaseAuth,
    credentialManager: CredentialManager,
    prefsRepo: AppPreferencesRepository,
    onRestoringChanged: (Boolean) -> Unit = {}
) {
    val currentUser = auth.currentUser
    val prefs = runCatching { prefsRepo.preferencesFlow.first() }.getOrDefault(AppPreferences())
    val action = AuthSessionDecider.decideStartupAction(
        hasFirebaseCurrentUser = currentUser != null,
        currentFirebaseUid = currentUser?.uid.orEmpty(),
        hasPendingOAuthResult = auth.pendingAuthResult != null,
        persistSessionEnabled = prefs.persistSessionEnabled,
        explicitlySignedOut = prefs.explicitlySignedOut,
        savedSessionUid = prefs.savedSessionUid,
        savedGoogleIdToken = prefs.savedGoogleIdToken,
        savedFirebaseIdToken = prefs.savedFirebaseIdToken,
        pendingAccountSignOutUid = prefs.pendingAccountSignOutUid
    )

    when (action) {
        StartupAuthAction.ENTER_HOME_IMMEDIATELY -> {
            onRestoringChanged(false)
            persistFirebaseSession(currentUser, prefsRepo)
        }
        StartupAuthAction.CONSUME_PENDING_OAUTH -> {
            onRestoringChanged(true)
            try {
                val res = auth.pendingAuthResult?.await()
                persistFirebaseSession(res?.user ?: auth.currentUser, prefsRepo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Auth", "Pending OAuth completion failed: ${e.message}")
            } finally {
                onRestoringChanged(false)
            }
        }
        StartupAuthAction.RESTORE_SILENTLY -> {
            onRestoringChanged(true)
            try {
                // 1. Try locally persisted Google ID token first with zero interactive chooser UI
                val cachedGoogleToken = prefs.savedGoogleIdToken.trim()
                if (cachedGoogleToken.isNotEmpty()) {
                    val restored = runCatching {
                        val res = auth.signInWithCredential(
                            GoogleAuthProvider.getCredential(cachedGoogleToken, null)
                        ).await()
                        persistFirebaseSession(
                            user = res.user ?: auth.currentUser,
                            prefsRepo = prefsRepo,
                            googleIdToken = cachedGoogleToken
                        )
                        true
                    }.getOrDefault(false)
                    if (restored && auth.currentUser != null) {
                        return
                    }
                }

                // 2. Fallback to silent authorized Credential Manager auto-select
                val serverClientId = context.getString(R.string.default_web_client_id).trim()
                if (serverClientId.isNotBlank()) {
                    val googleIdOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(true)
                        .setServerClientId(serverClientId)
                        .setAutoSelectEnabled(true)
                        .build()
                    val request = GetCredentialRequest.Builder()
                        .addCredentialOption(googleIdOption)
                        .build()
                    val result = credentialManager.getCredential(context.credentialUiContext(), request)
                    val credential = result.credential
                    if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                        val authRes = auth.signInWithCredential(
                            GoogleAuthProvider.getCredential(idToken, null)
                        ).await()
                        persistFirebaseSession(
                            user = authRes.user ?: auth.currentUser,
                            prefsRepo = prefsRepo,
                            googleIdToken = idToken
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: NoCredentialException) {
                // Authorized credential not immediately available
            } catch (e: Exception) {
                Log.d("Auth", "Silent session restoration skipped: ${e.message}")
            } finally {
                onRestoringChanged(false)
            }
        }
        StartupAuthAction.SHOW_AUTH_SCREEN -> {
            onRestoringChanged(false)
        }
    }
}

fun attemptAutoGoogleSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSuccess: () -> Unit = {}
) {
    val auth = FirebaseAuth.getInstance()
    val prefsRepo = AppPreferencesRepository(context.applicationContext)
    scope.launch {
        restoreSessionOnStartup(
            context = context,
            auth = auth,
            credentialManager = credentialManager,
            prefsRepo = prefsRepo
        )
        if (auth.currentUser != null) {
            onSuccess()
        }
    }
}

private suspend fun signInWithCredentialManagerOption(
    uiContext: Context,
    credentialManager: CredentialManager,
    option: androidx.credentials.CredentialOption,
    prefsRepo: AppPreferencesRepository?
): Boolean {
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()
    val result = credentialManager.getCredential(uiContext, request)
    val credential = result.credential
    if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
        val authRes = FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
        persistFirebaseSession(
            user = authRes.user ?: FirebaseAuth.getInstance().currentUser,
            prefsRepo = prefsRepo,
            googleIdToken = idToken
        )
        return true
    }
    return false
}

private suspend fun prepareGoogleSignInIntent(context: Context): Intent? {
    val serverClientId = context.getString(R.string.default_web_client_id).trim()
    if (serverClientId.isBlank()) return null
    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestIdToken(serverClientId)
        .requestEmail()
        .build()
    val client = GoogleSignIn.getClient(context, gso)
    // Wait for signOut() to finish before creating/launching signInIntent to avoid Play Services IPC race conditions
    runCatching { client.signOut().await() }
    return client.signInIntent
}

fun createGoogleSignInIntent(context: Context): Intent? {
    val serverClientId = context.getString(R.string.default_web_client_id).trim()
    if (serverClientId.isBlank()) return null
    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestIdToken(serverClientId)
        .requestEmail()
        .build()
    return GoogleSignIn.getClient(context, gso).signInIntent
}

fun handleGoogleSignInResult(
    result: ActivityResult,
    context: Context,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit,
    scope: CoroutineScope
) {
    val data = result.data
    if (data == null) {
        onCancelled()
        return
    }
    val task = GoogleSignIn.getSignedInAccountFromIntent(data)
    try {
        val account = task.getResult(ApiException::class.java)
        val idToken = account?.idToken
        if (idToken.isNullOrBlank()) {
            Log.e("Auth", "GoogleSignInClient returned null/blank idToken (email=${account?.email})")
            onError(context.getString(R.string.firebase_google_signin_failed))
            return
        }
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val prefsRepo = AppPreferencesRepository(context.applicationContext)
        scope.launch {
            try {
                val authRes = FirebaseAuth.getInstance().signInWithCredential(credential).await()
                persistFirebaseSession(
                    user = authRes.user ?: FirebaseAuth.getInstance().currentUser,
                    prefsRepo = prefsRepo,
                    googleIdToken = idToken
                )
                onSuccess()
            } catch (e: Exception) {
                Log.e("Auth", "Firebase auth with Google token failed", e)
                onError(e.localizedMessage ?: context.getString(R.string.firebase_google_signin_failed))
            }
        }
    } catch (e: ApiException) {
        val codeName = GoogleSignInStatusCodes.getStatusCodeString(e.statusCode)
        Log.e("Auth", "GoogleSignInClient failed with statusCode=${e.statusCode} ($codeName), message=${e.message}", e)
        if (result.resultCode == Activity.RESULT_CANCELED && (e.statusCode == 12501 || e.statusCode == CommonStatusCodes.CANCELED)) {
            onCancelled()
        } else {
            onError(context.getString(R.string.firebase_google_signin_failed) + " (${e.statusCode}: $codeName)")
        }
    } catch (e: Exception) {
        Log.e("Auth", "GoogleSignInClient unexpected failure: ${e.message}", e)
        onError(e.localizedMessage ?: context.getString(R.string.firebase_google_signin_failed))
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: (String?) -> Unit,
    scope: CoroutineScope,
    onFallbackToGoogleSignInClient: ((Intent) -> Unit)? = null
) {
    val serverClientId = context.getString(R.string.default_web_client_id).trim()
    if (serverClientId.isBlank()) {
        onAuthError(context.getString(R.string.firebase_client_id_missing))
        return
    }

    val prefsRepo = AppPreferencesRepository(context.applicationContext)
    val uiContext = context.credentialUiContext()
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = serverClientId).build()

    scope.launch {
        try {
            if (signInWithCredentialManagerOption(uiContext, credentialManager, signInOption, prefsRepo)) {
                onAuthSuccess()
                return@launch
            }
            tryGoogleIdOptionThenLegacyFallback(
                uiContext = uiContext,
                context = context,
                credentialManager = credentialManager,
                serverClientId = serverClientId,
                prefsRepo = prefsRepo,
                initialError = "Empty credential result",
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = onAuthCancelled,
                onFallbackToGoogleSignInClient = onFallbackToGoogleSignInClient
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "GetSignInWithGoogleOption cancelled: ${e.message}", e)
            if (!isTechnicalPlayServicesCancellation(e.message)) {
                onAuthCancelled(e.message)
                return@launch
            }
            tryGoogleIdOptionThenLegacyFallback(
                uiContext = uiContext,
                context = context,
                credentialManager = credentialManager,
                serverClientId = serverClientId,
                prefsRepo = prefsRepo,
                initialError = e.message,
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = onAuthCancelled,
                onFallbackToGoogleSignInClient = onFallbackToGoogleSignInClient
            )
        } catch (e: NoCredentialException) {
            Log.w("Auth", "GetSignInWithGoogleOption NoCredential, retrying GetGoogleIdOption: ${e.message}")
            tryGoogleIdOptionThenLegacyFallback(
                uiContext = uiContext,
                context = context,
                credentialManager = credentialManager,
                serverClientId = serverClientId,
                prefsRepo = prefsRepo,
                initialError = e.message,
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = onAuthCancelled,
                onFallbackToGoogleSignInClient = onFallbackToGoogleSignInClient
            )
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Credential Manager failed (${e.type}): ${e.message}", e)
            tryGoogleIdOptionThenLegacyFallback(
                uiContext = uiContext,
                context = context,
                credentialManager = credentialManager,
                serverClientId = serverClientId,
                prefsRepo = prefsRepo,
                initialError = "${e.type}: ${e.localizedMessage ?: e.message}",
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = onAuthCancelled,
                onFallbackToGoogleSignInClient = onFallbackToGoogleSignInClient
            )
        } catch (e: Exception) {
            Log.e("Auth", "Firebase Google Sign-In failed", e)
            tryGoogleIdOptionThenLegacyFallback(
                uiContext = uiContext,
                context = context,
                credentialManager = credentialManager,
                serverClientId = serverClientId,
                prefsRepo = prefsRepo,
                initialError = e.localizedMessage ?: e.message,
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = onAuthCancelled,
                onFallbackToGoogleSignInClient = onFallbackToGoogleSignInClient
            )
        }
    }
}

private suspend fun tryGoogleIdOptionThenLegacyFallback(
    uiContext: Context,
    context: Context,
    credentialManager: CredentialManager,
    serverClientId: String,
    prefsRepo: AppPreferencesRepository?,
    initialError: String?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: (String?) -> Unit,
    onFallbackToGoogleSignInClient: ((Intent) -> Unit)?
) {
    try {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(serverClientId)
            .setAutoSelectEnabled(false)
            .build()
        if (signInWithCredentialManagerOption(uiContext, credentialManager, googleIdOption, prefsRepo)) {
            onAuthSuccess()
            return
        }
    } catch (e2: CancellationException) {
        throw e2
    } catch (e2: GetCredentialCancellationException) {
        Log.w("Auth", "GetGoogleIdOption cancelled: ${e2.message}", e2)
        if (!isTechnicalPlayServicesCancellation(e2.message)) {
            onAuthCancelled(e2.message)
            return
        }
    } catch (e2: Exception) {
        Log.w("Auth", "GetGoogleIdOption failed: ${e2.message}", e2)
    }

    if (onFallbackToGoogleSignInClient != null) {
        val intent = prepareGoogleSignInIntent(context)
        if (intent != null) {
            onFallbackToGoogleSignInClient(intent)
            return
        }
    }

    val detail = initialError.orEmpty().ifBlank { context.getString(R.string.firebase_google_signin_failed) }
    onAuthError(context.getString(R.string.auth_credential_error_no_redirect, detail))
}

fun onGoogleBrowserSignInClicked(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
) {
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError(context.getString(R.string.firebase_google_signin_failed))
        return
    }
    val prefsRepo = AppPreferencesRepository(context.applicationContext)
    scope.launch {
        launchBrowserGoogleSignIn(activity, context, prefsRepo, onAuthSuccess, onAuthError)
    }
}

private suspend fun launchBrowserGoogleSignIn(
    activity: Activity,
    context: Context,
    prefsRepo: AppPreferencesRepository?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    val auth = FirebaseAuth.getInstance()
    try {
        val pendingTask = auth.pendingAuthResult
        if (pendingTask != null) {
            val res = pendingTask.await()
            persistFirebaseSession(res.user ?: auth.currentUser, prefsRepo)
            onAuthSuccess()
            return
        }
        // Do NOT force prompt=select_account so returning browser sessions stay seamless
        val provider = OAuthProvider.newBuilder("google.com")
            .setScopes(listOf("email", "profile"))
            .build()
        val authRes = auth.startActivityForSignInWithProvider(activity, provider).await()
        persistFirebaseSession(authRes.user ?: auth.currentUser, prefsRepo)
        onAuthSuccess()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("Auth", "Browser Google Sign-In failed: ${e.message}", e)
        onAuthError(e.localizedMessage ?: context.getString(R.string.firebase_google_signin_failed))
    }
}

fun signOutVyora(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    context: Context? = null,
    prefsRepo: AppPreferencesRepository? = null,
    onSignOutComplete: () -> Unit = {}
) {
    val resolvedPrefs = prefsRepo ?: context?.let { AppPreferencesRepository(it.applicationContext) }
    scope.launch {
        withContext(NonCancellable) {
            runCatching { resolvedPrefs?.markExplicitSignOut() }
            if (context != null) {
                runCatching {
                    val serverClientId = context.getString(R.string.default_web_client_id).trim()
                    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).apply {
                        if (serverClientId.isNotBlank()) requestIdToken(serverClientId)
                        requestEmail()
                    }.build()
                    GoogleSignIn.getClient(context, gso).signOut().await()
                }
            }
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                FirebaseAuth.getInstance().signOut()
                onSignOutComplete()
            }
        }
    }
}
