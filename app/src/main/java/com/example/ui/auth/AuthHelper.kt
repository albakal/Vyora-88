package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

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
    val activity = findActivity() ?: return this
    return MutableContextWrapper(activity)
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

fun attemptAutoGoogleSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSuccess: () -> Unit = {}
) {
    val auth = FirebaseAuth.getInstance()
    if (auth.currentUser != null) return
    val serverClientId = context.getString(R.string.default_web_client_id).trim()
    if (serverClientId.isBlank()) return

    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(serverClientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val result = credentialManager.getCredential(context.credentialUiContext(), request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onSuccess()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            // Normal on first launch when user has not previously authorized an account
        } catch (e: Exception) {
            Log.d("Auth", "Silent Google auto-sign-in skipped: ${e.message}")
        }
    }
}

private suspend fun signInWithCredentialManagerOption(
    uiContext: Context,
    credentialManager: CredentialManager,
    option: androidx.credentials.CredentialOption
): Boolean {
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()
    val result = credentialManager.getCredential(uiContext, request)
    val credential = result.credential
    if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
        FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
        return true
    }
    return false
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: (String?) -> Unit,
    scope: CoroutineScope
) {
    val serverClientId = context.getString(R.string.default_web_client_id).trim()
    if (serverClientId.isBlank()) {
        onAuthError(context.getString(R.string.firebase_client_id_missing))
        return
    }

    val uiContext = context.credentialUiContext()
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = serverClientId).build()

    scope.launch {
        try {
            if (signInWithCredentialManagerOption(uiContext, credentialManager, signInOption)) {
                onAuthSuccess()
            } else {
                onAuthError(context.getString(R.string.firebase_google_signin_failed))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled: ${e.message}", e)
            if (isTechnicalPlayServicesCancellation(e.message)) {
                // Play Services returned a technical error wrapped as cancellation (e.g. 28436/28444).
                // Automatically try Web Google OAuth fallback.
                val activity = context.findActivity()
                if (activity != null) {
                    launchBrowserGoogleSignIn(activity, context, onAuthSuccess, onAuthError)
                } else {
                    onAuthCancelled(e.message)
                }
            } else {
                onAuthCancelled(e.message)
            }
        } catch (e: NoCredentialException) {
            Log.w("Auth", "SignInWithGoogle NoCredential, retrying GetGoogleIdOption: ${e.message}")
            try {
                val fallbackOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(serverClientId)
                    .setAutoSelectEnabled(false)
                    .build()
                if (signInWithCredentialManagerOption(uiContext, credentialManager, fallbackOption)) {
                    onAuthSuccess()
                } else {
                    onAuthError(context.getString(R.string.firebase_google_signin_failed))
                }
            } catch (e2: NoCredentialException) {
                Log.w("Auth", "No Google account via CredentialManager, trying browser OAuth: ${e2.message}")
                val activity = context.findActivity()
                if (activity != null) {
                    launchBrowserGoogleSignIn(activity, context, onAuthSuccess, onAuthError)
                } else {
                    onAuthError(context.getString(R.string.firebase_no_google_account))
                }
            } catch (e2: GetCredentialCancellationException) {
                onAuthCancelled(e2.message)
            } catch (e2: CancellationException) {
                throw e2
            } catch (e2: Exception) {
                Log.e("Auth", "Fallback GetGoogleIdOption failed: ${e2.message}", e2)
                onAuthError(e2.localizedMessage ?: context.getString(R.string.firebase_google_signin_failed))
            }
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Credential Manager failed (${e.type}): ${e.message}", e)
            val activity = context.findActivity()
            if (activity != null) {
                launchBrowserGoogleSignIn(activity, context, onAuthSuccess, onAuthError)
            } else {
                onAuthError(e.localizedMessage ?: context.getString(R.string.firebase_google_signin_failed))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Firebase Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: context.getString(R.string.firebase_google_signin_failed))
        }
    }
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
    scope.launch {
        launchBrowserGoogleSignIn(activity, context, onAuthSuccess, onAuthError)
    }
}

private suspend fun launchBrowserGoogleSignIn(
    activity: Activity,
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    val auth = FirebaseAuth.getInstance()
    try {
        val pendingTask = auth.pendingAuthResult
        if (pendingTask != null) {
            pendingTask.await()
            onAuthSuccess()
            return
        }
        val provider = OAuthProvider.newBuilder("google.com")
            .setScopes(listOf("email", "profile"))
            .addCustomParameter("prompt", "select_account")
            .build()
        auth.startActivityForSignInWithProvider(activity, provider).await()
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
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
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
