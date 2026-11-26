package com.example.security

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

private const val TAG = "AppCheckInit"

// App Check contract keys defined by Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val TOKEN_STORE_PREFIX = "com.google.firebase.appcheck.store."
private const val TOKEN_STORE_TOKEN_KEY = "com.google.firebase.appcheck.APP_CHECK_TOKEN"
private const val TOKEN_STORE_TYPE_KEY = "com.google.firebase.appcheck.TOKEN_TYPE"
private const val META_STORE_PREFIX = "vyora_appcheck_meta_"
private const val META_EPOCH_KEY = "config_epoch"
private const val META_MODE_KEY = "provider_mode"
private const val META_SITE_KEY = "site_key"
private const val META_VERSION_CODE_KEY = "version_code"
private const val TRUSTED_INTENT_TOKEN_FLAG = "vyora_trusted_intent_debug_token"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

// Increment when App Check provider config or backend project/reCAPTCHA provisioning changes
// so existing installs automatically purge cached App Check tokens before SDK startup.
const val APPCHECK_CONFIG_EPOCH = 4

const val EXPECTED_DEBUG_SHA1 = "8B:0B:3F:38:64:F2:4C:D7:E1:DE:4A:4A:56:52:00:08:33:89:43:0D"

data class AppCheckDiagnosticInfo(
    val packageName: String,
    val isDebugBuild: Boolean,
    val activeMode: AppCheckProviderMode,
    val siteKeyPreview: String,
    val hasSavedDebugToken: Boolean,
    val savedDebugTokenPreview: String,
    val sha1Expected: String = EXPECTED_DEBUG_SHA1
)

private val UUID_DEBUG_TOKEN_REGEX = Regex(
    "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
)

fun isValidAppCheckDebugUuid(token: String?): Boolean =
    !token.isNullOrBlank() && UUID_DEBUG_TOKEN_REGEX.matches(token.trim())

// Dummy token emitted by DefaultAppCheckTokenResult when App Check provider fails.
const val FIREBASE_APPCHECK_DUMMY_TOKEN = "eyJlcnJvciI6IlVOS05PV05fRVJST1IifQ=="

@Volatile
private var lastConfiguredSignature: String? = null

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

fun shouldResetAppCheckCache(
    storedEpoch: Int,
    storedMode: String?,
    storedSiteKey: String?,
    storedVersionCode: Int,
    currentEpoch: Int,
    currentMode: AppCheckProviderMode,
    currentSiteKey: String,
    currentVersionCode: Int,
    hasNewIntentToken: Boolean
): Boolean {
    if (hasNewIntentToken) return true
    if (storedEpoch != currentEpoch) return true
    if (storedMode != currentMode.name) return true
    if (storedVersionCode != currentVersionCode) return true
    if (currentMode == AppCheckProviderMode.RECAPTCHA && storedSiteKey != currentSiteKey) return true
    return false
}

fun isUsableAppCheckToken(token: String?): Boolean {
    val clean = token?.trim().orEmpty()
    return clean.length >= 20 && clean != FIREBASE_APPCHECK_DUMMY_TOKEN
}

fun isAppCheckTokenError(message: String?): Boolean {
    val msg = message.orEmpty()
    return msg.contains("App Check", ignoreCase = true) ||
        msg.contains("AppCheck", ignoreCase = true) ||
        msg.contains("attestation", ignoreCase = true) ||
        msg.contains("recaptcha", ignoreCase = true)
}

fun formatAppCheckFailureMessage(error: Throwable?): String {
    val raw = error?.localizedMessage?.trim().orEmpty()
    return if (raw.isNotEmpty()) {
        "App Check attestation failed: $raw\nتعذر توثيق التطبيق عبر Firebase App Check ($raw). تأكد من اتصال الإنترنت وتحديث خدمات Google Play."
    } else {
        "App Check attestation failed.\nتعذر توثيق التطبيق عبر Firebase App Check. تأكد من اتصال الإنترنت وتحديث خدمات Google Play."
    }
}

fun formatAppCheckServerRejectionMessage(rawMessage: String?): String {
    val detail = rawMessage?.trim().orEmpty().ifBlank { "Firebase App Check token is invalid" }
    return "$detail\nتم رفض رمز التحقق من التطبيق (App Check). تأكد من مطابقة إعدادات App Check و reCAPTCHA في لوحة Firebase لمشروع التطبيق."
}

/**
 * Configures Firebase App Check before any UI or Firebase calls:
 * - Purges stale App Check token cache BEFORE calling [FirebaseAppCheck.getInstance] whenever
 *   the provider mode, config epoch, site key, or APK version changes.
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
        val tokenStorePrefs = context.getSharedPreferences(
            "$TOKEN_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val metaPrefs = context.getSharedPreferences(
            "$META_STORE_PREFIX$persistenceKey",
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

        val resId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName
        )
        val siteKey = if (resId != 0) context.getString(resId).trim() else ""

        val currentSignature = "${mode.name}|$siteKey|${intentDebugToken.orEmpty()}"
        if (lastConfiguredSignature == currentSignature && intentDebugToken.isNullOrBlank()) {
            return
        }

        val shouldClearCache = shouldResetAppCheckCache(
            storedEpoch = metaPrefs.getInt(META_EPOCH_KEY, -1),
            storedMode = metaPrefs.getString(META_MODE_KEY, null),
            storedSiteKey = metaPrefs.getString(META_SITE_KEY, null),
            storedVersionCode = metaPrefs.getInt(META_VERSION_CODE_KEY, -1),
            currentEpoch = APPCHECK_CONFIG_EPOCH,
            currentMode = mode,
            currentSiteKey = siteKey,
            currentVersionCode = BuildConfig.VERSION_CODE,
            hasNewIntentToken = !intentDebugToken.isNullOrBlank()
        )

        // MUST mutate SharedPreferences BEFORE calling FirebaseAppCheck.getInstance(), because
        // DefaultFirebaseAppCheck's constructor immediately loads cached tokens on a background executor.
        if (shouldClearCache) {
            tokenStorePrefs.edit()
                .remove(TOKEN_STORE_TOKEN_KEY)
                .remove(TOKEN_STORE_TYPE_KEY)
                .commit()
            Log.d(TAG, "Cleared stale App Check token cache before provider initialization.")
        }

        when (mode) {
            AppCheckProviderMode.DEBUG_FROM_INTENT -> {
                // Synchronous commit() ensures the debug secret is persisted before provider init.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, intentDebugToken)
                    .putBoolean(TRUSTED_INTENT_TOKEN_FLAG, true)
                    .commit()
            }
            AppCheckProviderMode.DEBUG_FROM_TRUSTED_SAVED -> Unit
            AppCheckProviderMode.RECAPTCHA -> {
                // Avoid sending unregistered auto-generated debug secrets from physical devices.
                if (debugPrefs.contains(DEBUG_SECRET_KEY) || debugPrefs.contains(TRUSTED_INTENT_TOKEN_FLAG)) {
                    debugPrefs.edit()
                        .remove(DEBUG_SECRET_KEY)
                        .remove(TRUSTED_INTENT_TOKEN_FLAG)
                        .commit()
                }
            }
        }

        metaPrefs.edit()
            .putInt(META_EPOCH_KEY, APPCHECK_CONFIG_EPOCH)
            .putString(META_MODE_KEY, mode.name)
            .putString(META_SITE_KEY, siteKey)
            .putInt(META_VERSION_CODE_KEY, BuildConfig.VERSION_CODE)
            .commit()

        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.setTokenAutoRefreshEnabled(true)

        when (mode) {
            AppCheckProviderMode.DEBUG_FROM_INTENT -> {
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

        lastConfiguredSignature = currentSignature

        // Pre-warm App Check client/token asynchronously so first AI call is fast.
        appCheck.getAppCheckToken(shouldClearCache)
            .addOnSuccessListener {
                Log.d(TAG, "App Check token pre-warmed successfully (forced=$shouldClearCache).")
            }
            .addOnFailureListener { err ->
                Log.w(TAG, "App Check token pre-warm warning: ${err.localizedMessage}")
            }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

fun clearStoredAppCheckToken(context: Context?) {
    if (context == null) return
    runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        context.getSharedPreferences("$TOKEN_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
            .edit()
            .remove(TOKEN_STORE_TOKEN_KEY)
            .remove(TOKEN_STORE_TYPE_KEY)
            .commit()
    }
}

/**
 * Ensures a real, non-dummy App Check token can be obtained before calling Firebase AI Logic.
 * Using [FirebaseAppCheck.getAppCheckToken] instead of `getToken()` preserves the underlying
 * provider exception instead of silently emitting Firebase's DUMMY_TOKEN placeholder.
 */
suspend fun ensureValidAppCheckToken(
    context: Context?,
    forceRefresh: Boolean = false
): Result<String> {
    return try {
        if (context != null) {
            configureAppCheck(context, null)
        }
        val appCheck = FirebaseAppCheck.getInstance()
        val firstAttempt = if (!forceRefresh) {
            runCatching {
                withTimeout(20_000L) { appCheck.getAppCheckToken(false).await().token }
            }.getOrNull()
        } else {
            null
        }

        if (isUsableAppCheckToken(firstAttempt)) {
            return Result.success(firstAttempt!!.trim())
        }

        clearStoredAppCheckToken(context)
        val refreshedToken = withTimeout(25_000L) {
            appCheck.getAppCheckToken(true).await().token
        }
        if (isUsableAppCheckToken(refreshedToken)) {
            Result.success(refreshedToken.trim())
        } else {
            Result.failure(
                IllegalStateException(
                    formatAppCheckFailureMessage(
                        IllegalStateException("Received empty or placeholder App Check token")
                    )
                )
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "App Check token verification/refresh failed", e)
        Result.failure(IllegalStateException(formatAppCheckFailureMessage(e), e))
    }
}

fun getAppCheckDiagnosticInfo(context: Context): AppCheckDiagnosticInfo {
    val appCtx = context.applicationContext
    val resId = appCtx.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", appCtx.packageName)
    val siteKey = if (resId != 0) appCtx.getString(resId).trim() else ""
    val siteKeyPreview = if (siteKey.length > 10) "${siteKey.take(10)}…" else siteKey.ifBlank { "missing" }

    var hasSaved = false
    var savedPreview = ""
    runCatching {
        if (FirebaseApp.getApps(appCtx).isEmpty()) {
            FirebaseApp.initializeApp(appCtx)
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugPrefs = appCtx.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
        val saved = debugPrefs.getString(DEBUG_SECRET_KEY, null)?.trim().orEmpty()
        hasSaved = debugPrefs.getBoolean(TRUSTED_INTENT_TOKEN_FLAG, false) && saved.isNotBlank()
        if (hasSaved && saved.length >= 8) {
            savedPreview = "${saved.take(8)}…${saved.takeLast(4)}"
        }
    }

    val mode = resolveAppCheckProviderMode(
        isDebugBuild = BuildConfig.DEBUG,
        intentDebugToken = null,
        hasTrustedSavedDebugToken = hasSaved
    )
    return AppCheckDiagnosticInfo(
        packageName = appCtx.packageName,
        isDebugBuild = BuildConfig.DEBUG,
        activeMode = mode,
        siteKeyPreview = siteKeyPreview,
        hasSavedDebugToken = hasSaved,
        savedDebugTokenPreview = savedPreview
    )
}

fun saveManualAppCheckDebugToken(context: Context, rawUuidToken: String): Result<String> {
    if (!BuildConfig.DEBUG) {
        return Result.failure(IllegalStateException("Manual debug tokens are only supported in debug builds."))
    }
    val clean = rawUuidToken.trim()
    if (!isValidAppCheckDebugUuid(clean)) {
        return Result.failure(IllegalArgumentException("Debug token must be a valid UUID (xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx)."))
    }
    return runCatching {
        val appCtx = context.applicationContext
        if (FirebaseApp.getApps(appCtx).isEmpty()) {
            FirebaseApp.initializeApp(appCtx)
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        appCtx.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
            .edit()
            .putString(DEBUG_SECRET_KEY, clean)
            .putBoolean(TRUSTED_INTENT_TOKEN_FLAG, true)
            .commit()
        clearStoredAppCheckToken(appCtx)
        lastConfiguredSignature = null
        configureAppCheck(appCtx, null)
        clean
    }
}

fun clearManualAppCheckDebugToken(context: Context): Result<Unit> = runCatching {
    val appCtx = context.applicationContext
    if (FirebaseApp.getApps(appCtx).isEmpty()) {
        FirebaseApp.initializeApp(appCtx)
    }
    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    appCtx.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
        .edit()
        .remove(DEBUG_SECRET_KEY)
        .remove(TRUSTED_INTENT_TOKEN_FLAG)
        .commit()
    clearStoredAppCheckToken(appCtx)
    lastConfiguredSignature = null
    configureAppCheck(appCtx, null)
    Unit
}
