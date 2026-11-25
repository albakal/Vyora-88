package com.example.security

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// App Check contract keys defined by Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val TRUSTED_INTENT_TOKEN_FLAG = "vyora_trusted_intent_debug_token"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

enum class AppCheckProviderMode {
    DEBUG_FROM_INTENT,
    DEBUG_FROM_TRUSTED_SAVED,
    RECAPTCHA
}

fun resolveAppCheckProviderMode(
    isDebugBuild: Boolean,
    intentDebugToken: String?,
    hasTrustedSavedDebugToken: Boolean
): AppCheckProviderMode {
    if (!isDebugBuild) return AppCheckProviderMode.RECAPTCHA
    if (!intentDebugToken.isNullOrBlank()) return AppCheckProviderMode.DEBUG_FROM_INTENT
    if (hasTrustedSavedDebugToken) return AppCheckProviderMode.DEBUG_FROM_TRUSTED_SAVED
    return AppCheckProviderMode.RECAPTCHA
}

/**
 * Configures Firebase App Check before any UI or Firebase calls:
 * - When launched by the test/emulator harness with an injected registered debug token
 *   (`FIREBASE_APPCHECK_DEBUG_TOKEN`), persists it synchronously via commit() and installs
 *   [DebugAppCheckProviderFactory].
 * - On real devices (including sideloaded debug APKs without an injected harness debug token)
 *   and Release builds, clears any untrusted auto-generated debug secret and installs
 *   [RecaptchaAppCheckProviderFactory] using the Firebase-provisioned `recaptcha_site_key`.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
        val hasTrustedSavedDebugToken =
            debugPrefs.getBoolean(TRUSTED_INTENT_TOKEN_FLAG, false) &&
                !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()

        val mode = resolveAppCheckProviderMode(
            isDebugBuild = BuildConfig.DEBUG,
            intentDebugToken = intentDebugToken,
            hasTrustedSavedDebugToken = hasTrustedSavedDebugToken
        )

        val appCheck = FirebaseAppCheck.getInstance()

        when (mode) {
            AppCheckProviderMode.DEBUG_FROM_INTENT -> {
                // Synchronous commit() ensures the debug secret is persisted before provider init.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, intentDebugToken)
                    .putBoolean(TRUSTED_INTENT_TOKEN_FLAG, true)
                    .commit()
                Log.d(TAG, "App Check debug secret configured from launch intent.")
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }
            AppCheckProviderMode.DEBUG_FROM_TRUSTED_SAVED -> {
                Log.d(TAG, "Using trusted saved App Check debug secret.")
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }
            AppCheckProviderMode.RECAPTCHA -> {
                // Avoid sending unregistered auto-generated debug secrets from physical devices.
                if (debugPrefs.contains(DEBUG_SECRET_KEY) || debugPrefs.contains(TRUSTED_INTENT_TOKEN_FLAG)) {
                    debugPrefs.edit()
                        .remove(DEBUG_SECRET_KEY)
                        .remove(TRUSTED_INTENT_TOKEN_FLAG)
                        .commit()
                }

                val resId = context.resources.getIdentifier(
                    RECAPTCHA_SITE_KEY_RES,
                    "string",
                    context.packageName
                )
                val siteKey = if (resId != 0) context.getString(resId).trim() else ""
                if (siteKey.isNotBlank()) {
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key string resource not found or blank.")
                    return
                }
            }
        }

        // Pre-warm App Check client/token asynchronously so first AI call is fast.
        appCheck.getAppCheckToken(false)
            .addOnSuccessListener {
                Log.d(TAG, "App Check token pre-warmed successfully.")
            }
            .addOnFailureListener { err ->
                Log.w(TAG, "App Check token pre-warm warning: ${err.localizedMessage}")
            }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
