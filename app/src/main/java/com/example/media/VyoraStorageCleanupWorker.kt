package com.example.media

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.data.model.StorageGovernancePolicy
import com.example.data.repository.SmartCloudStorageRepository
import com.example.security.configureAppCheck
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.TimeUnit

class VyoraStorageCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {

    override fun doWork(): Result {
        val ctx = applicationContext
        configureAppCheck(ctx, null)
        // Always clean stale local temporary cache files safely even when signed out
        VyoraVideoCompressor.purgeStaleLocalTempFiles(ctx)

        val user = FirebaseAuth.getInstance().currentUser ?: return Result.success()
        if (user.uid.isBlank()) return Result.success()

        return try {
            val trigger = inputData.getString(KEY_TRIGGERED_BY).orEmpty().ifBlank { "workmanager_24h" }
            val isAdmin = inputData.getBoolean(KEY_IS_ADMIN_SCAN, false)
            runBlocking(Dispatchers.IO) {
                val repo = SmartCloudStorageRepository(ctx)
                repo.executeCleanupCycle(
                    context = ctx,
                    triggeredBy = trigger,
                    isAdminScan = isAdmin
                )
            }
            Result.success()
        } catch (err: Exception) {
            if (isTransientFailure(err)) Result.retry() else Result.success()
        }
    }

    private fun isTransientFailure(err: Throwable): Boolean {
        if (err is IOException) return true
        if (err is FirebaseFirestoreException) {
            return err.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                err.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
        }
        val cause = err.cause
        return cause != null && cause !== err && isTransientFailure(cause)
    }

    companion object {
        const val KEY_TRIGGERED_BY = "triggered_by"
        const val KEY_IS_ADMIN_SCAN = "is_admin_scan"
    }
}

object VyoraStorageCleanupScheduler {
    private const val PERIODIC_CLEANUP_WORK_NAME = "vyora_smart_storage_cleanup_24h"
    private const val IMMEDIATE_CLEANUP_WORK_NAME = "vyora_smart_storage_cleanup_now"

    private fun connectedConstraints(): Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    private fun workManagerOrNull(appCtx: Context): WorkManager? = runCatching {
        WorkManager.getInstance(appCtx)
    }.recoverCatching {
        WorkManager.initialize(appCtx, Configuration.Builder().build())
        WorkManager.getInstance(appCtx)
    }.getOrNull()

    fun ensurePeriodicCleanup(context: Context) {
        val appCtx = context.applicationContext
        val wm = workManagerOrNull(appCtx) ?: return
        val request = PeriodicWorkRequest.Builder(
            VyoraStorageCleanupWorker::class.java,
            StorageGovernancePolicy.CLEANUP_INTERVAL_HOURS,
            TimeUnit.HOURS
        )
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .addTag(PERIODIC_CLEANUP_WORK_NAME)
            .build()

        runCatching {
            wm.enqueueUniquePeriodicWork(
                PERIODIC_CLEANUP_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    fun triggerImmediateCleanup(context: Context, isAdminScan: Boolean = false) {
        val appCtx = context.applicationContext
        val wm = workManagerOrNull(appCtx) ?: return
        val data = androidx.work.Data.Builder()
            .putString(VyoraStorageCleanupWorker.KEY_TRIGGERED_BY, if (isAdminScan) "manual_admin" else "startup_sweep")
            .putBoolean(VyoraStorageCleanupWorker.KEY_IS_ADMIN_SCAN, isAdminScan)
            .build()
        val request = OneTimeWorkRequest.Builder(VyoraStorageCleanupWorker::class.java)
            .setConstraints(connectedConstraints())
            .setInputData(data)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .addTag(IMMEDIATE_CLEANUP_WORK_NAME)
            .build()
        runCatching {
            wm.enqueueUniqueWork(
                IMMEDIATE_CLEANUP_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
