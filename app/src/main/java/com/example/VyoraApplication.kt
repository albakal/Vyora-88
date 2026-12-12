package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import com.example.media.LocalNotificationHelper
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

class VyoraApplication : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (!Build.FINGERPRINT.equals("robolectric", ignoreCase = true) && !isCrashProcess(base)) {
            installUncaughtCrashGuard(base)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!isCrashProcess(this)) {
            ensureFirebaseInitialized(this)
            runCatching { LocalNotificationHelper.ensureChannel(this) }
            runDataMigrationOnUpdate(this)
        }
    }

        private fun runDataMigrationOnUpdate(context: Context) {
            runCatching {
                val prefs = context.getSharedPreferences("vyora_version_migration", Context.MODE_PRIVATE)
                val lastVersion = prefs.getInt("last_version_code", 0)
                val currentVersion = BuildConfig.VERSION_CODE
                if (lastVersion < currentVersion) {
                    val cacheDirs = listOf(context.cacheDir, context.externalCacheDir)
                    cacheDirs.forEach { dir ->
                        dir?.listFiles()?.forEach { file ->
                            if (file.name.startsWith("vyora_") && file.isDirectory) {
                                runCatching { file.deleteRecursively() }
                            }
                        }
                    }
                    prefs.edit().putInt("last_version_code", currentVersion).apply()
                    Log.i(TAG, "Successfully migrated data from version $lastVersion to $currentVersion")
                }
            }.onFailure { err ->
                Log.e(TAG, "Data migration on update failed", err)
            }
        }

    companion object {
        private const val TAG = "VyoraApp"
        const val CRASH_PREFS = "vyora_crash_diag"
        const val KEY_LAST_CRASH_TRACE = "last_crash_trace"
        const val KEY_LAST_CRASH_TIME_MS = "last_crash_time_ms"
        private val handlingCrash = AtomicBoolean(false)

        fun ensureFirebaseInitialized(context: Context): Boolean {
            return runCatching {
                if (FirebaseApp.getApps(context).isNotEmpty()) {
                    return@runCatching true
                }
                if (FirebaseApp.initializeApp(context) != null) {
                    return@runCatching true
                }
                val appId = runCatching { context.getString(R.string.google_app_id).trim() }.getOrDefault("")
                val apiKey = runCatching { context.getString(R.string.google_api_key).trim() }.getOrDefault("")
                val projectId = runCatching { context.getString(R.string.project_id).trim() }.getOrDefault("")
                val senderId = runCatching { context.getString(R.string.gcm_defaultSenderId).trim() }.getOrDefault("")
                val storageBucket = runCatching { context.getString(R.string.google_storage_bucket).trim() }.getOrDefault("")
                if (appId.isNotBlank() && apiKey.isNotBlank()) {
                    val options = FirebaseOptions.Builder()
                        .setApplicationId(appId)
                        .setApiKey(apiKey)
                        .apply {
                            if (projectId.isNotBlank()) setProjectId(projectId)
                            if (senderId.isNotBlank()) setGcmSenderId(senderId)
                            if (storageBucket.isNotBlank()) setStorageBucket(storageBucket)
                        }
                        .build()
                    FirebaseApp.initializeApp(context, options) != null
                } else {
                    false
                }
            }.onFailure { err ->
                Log.e(TAG, "Firebase initialization fallback failed", err)
            }.getOrDefault(false)
        }

        private fun isCrashProcess(context: Context): Boolean {
            return runCatching {
                val pid = Process.myPid()
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val procName = am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName.orEmpty()
                procName.endsWith(":crash")
            }.getOrDefault(false)
        }

        private fun installUncaughtCrashGuard(context: Context) {
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                if (!handlingCrash.compareAndSet(false, true)) {
                    previousHandler?.uncaughtException(thread, throwable)
                    return@setDefaultUncaughtExceptionHandler
                }
                val trace = buildString {
                    appendLine("VYORA v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                    appendLine("Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) - ${Build.MANUFACTURER} ${Build.MODEL}")
                    appendLine("Thread: ${thread.name}")
                    appendLine()
                    append(Log.getStackTraceString(throwable))
                }
                Log.e(TAG, "Uncaught startup/runtime exception:\n$trace")
                runCatching {
                    context.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_LAST_CRASH_TRACE, trace)
                        .putLong(KEY_LAST_CRASH_TIME_MS, System.currentTimeMillis())
                        .commit()
                }
                val launched = runCatching {
                    val intent = Intent(context, CrashDiagnosticActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION
                        )
                        putExtra(CrashDiagnosticActivity.EXTRA_TRACE, trace)
                    }
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)

                if (launched) {
                    runCatching { Thread.sleep(150L) }
                    Process.killProcess(Process.myPid())
                    exitProcess(10)
                } else {
                    previousHandler?.uncaughtException(thread, throwable)
                }
            }
        }
    }
}
