package com.example.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
import com.example.R
import com.example.data.model.AppNotification
import com.example.data.model.SupportTicket
import com.example.data.preferences.AppPreferencesRepository
import com.example.security.configureAppCheck
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.util.concurrent.TimeUnit

data class BackgroundSyncSelection(
    val notificationsToShow: List<AppNotification>,
    val supportRepliesToShow: List<SupportTicket>,
    val supportDedupeKeys: Set<String>,
    val allScannedIds: Set<String>,
    val latestEpochMs: Long
)

object BackgroundNotificationFilter {
    const val DEFAULT_INITIAL_LOOKBACK_MS = 24L * 60L * 60L * 1000L
    const val REORDER_GRACE_MS = 5L * 60L * 1000L
    const val MAX_NOTIFICATIONS_PER_RUN = 5
    const val MAX_SUPPORT_ALERTS_PER_RUN = 3

    fun supportDedupeKey(ticketId: String, updatedEpochMs: Long): String =
        "support_${ticketId}_$updatedEpochMs"

    fun selectPendingNotifications(
        notifications: List<AppNotification>,
        supportTickets: List<SupportTicket>,
        alreadyNotifiedIds: Set<String>,
        lastNotifiedEpochMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): BackgroundSyncSelection {
        val cutoffMs = if (lastNotifiedEpochMs > 0L) {
            (lastNotifiedEpochMs - REORDER_GRACE_MS).coerceAtLeast(0L)
        } else {
            (nowMs - DEFAULT_INITIAL_LOOKBACK_MS).coerceAtLeast(0L)
        }

        val sortedNotifs = notifications
            .filter { it.id.isNotBlank() }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }

        val pendingNotifs = sortedNotifs.filter { notif ->
            if (notif.isRead || notif.id in alreadyNotifiedIds) {
                false
            } else {
                val createdMs = notif.createdAt?.toDate()?.time ?: 0L
                createdMs == 0L || createdMs >= cutoffMs
            }
        }.take(MAX_NOTIFICATIONS_PER_RUN)

        val sortedSupportReplies = supportTickets
            .filter { ticket ->
                ticket.id.isNotBlank() &&
                    ticket.status != "resolved" &&
                    (ticket.lastSenderRole == "library" || ticket.lastSenderRole == "ai" || ticket.lastSenderRole == "moderator") &&
                    ticket.lastMessage.isNotBlank()
            }
            .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }

        val selectedSupport = mutableListOf<SupportTicket>()
        val supportKeys = linkedSetOf<String>()
        for (ticket in sortedSupportReplies) {
            val updatedMs = ticket.updatedAt?.toDate()?.time ?: 0L
            if (updatedMs > 0L && updatedMs < cutoffMs) continue
            val key = supportDedupeKey(ticket.id, updatedMs)
            if (key in alreadyNotifiedIds) continue
            supportKeys.add(key)
            if (selectedSupport.size < MAX_SUPPORT_ALERTS_PER_RUN) {
                selectedSupport.add(ticket)
            }
        }

        val scannedIds = linkedSetOf<String>().apply {
            sortedNotifs.forEach { add(it.id) }
            addAll(supportKeys)
        }
        val latestNotifEpoch = sortedNotifs.mapNotNull { it.createdAt?.toDate()?.time }.maxOrNull() ?: 0L
        val latestSupportEpoch = sortedSupportReplies.mapNotNull { it.updatedAt?.toDate()?.time }.maxOrNull() ?: 0L
        val latestEpoch = maxOf(lastNotifiedEpochMs, latestNotifEpoch, latestSupportEpoch)

        return BackgroundSyncSelection(
            notificationsToShow = pendingNotifs,
            supportRepliesToShow = selectedSupport,
            supportDedupeKeys = supportKeys,
            allScannedIds = scannedIds,
            latestEpochMs = latestEpoch
        )
    }
}

class BackgroundNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {

    override fun doWork(): Result {
        val ctx = applicationContext
        configureAppCheck(ctx, null)
        val auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) {
            return Result.success()
        }
        if (!LocalNotificationHelper.areNotificationsEnabled(ctx)) {
            return Result.success()
        }

        return try {
            runBlocking(Dispatchers.IO) {
                val dbId = ctx.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)

                val notifSnap = db.collection("notifications")
                    .whereEqualTo("recipientId", uid)
                    .limit(30)
                    .get(Source.SERVER)
                    .await()
                val notifications = notifSnap.documents.mapNotNull { doc ->
                    doc.toObject(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }

                val supportTickets = runCatching {
                    db.collection("support_tickets")
                        .whereEqualTo("userId", uid)
                        .limit(10)
                        .get(Source.SERVER)
                        .await()
                        .documents
                        .mapNotNull { doc ->
                            doc.toObject(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }
                }.getOrDefault(emptyList())

                val prefsRepo = AppPreferencesRepository(ctx)
                val prefs = prefsRepo.preferencesFlow.first()
                val selection = BackgroundNotificationFilter.selectPendingNotifications(
                    notifications = notifications,
                    supportTickets = supportTickets,
                    alreadyNotifiedIds = prefs.notifiedNotificationIds,
                    lastNotifiedEpochMs = prefs.lastNotifiedEpochMs
                )

                selection.notificationsToShow.forEach { notif ->
                    LocalNotificationHelper.dispatchAppNotification(ctx, notif)
                }

                selection.supportRepliesToShow.forEach { ticket ->
                    val subjectLabel = ticket.subject.ifBlank {
                        ctx.getString(R.string.support_ai_sender_name)
                    }
                    LocalNotificationHelper.showNotification(
                        context = ctx,
                        id = ("support_${ticket.id}").hashCode(),
                        title = ctx.getString(R.string.notif_push_support_title, subjectLabel),
                        body = ticket.lastMessage.ifBlank { ctx.getString(R.string.notif_push_support_body) },
                        type = "support",
                        targetId = ticket.id,
                        actorId = ticket.assignedModeratorId
                    )
                }

                if (selection.allScannedIds.isNotEmpty() || selection.latestEpochMs > prefs.lastNotifiedEpochMs) {
                    prefsRepo.markNotificationsNotified(
                        ids = selection.allScannedIds,
                        latestEpochMs = selection.latestEpochMs
                    )
                }
            }
            Result.success()
        } catch (err: Exception) {
            if (isTransientNetworkFailure(err)) {
                Result.retry()
            } else {
                Result.success()
            }
        }
    }

    private fun isTransientNetworkFailure(err: Throwable): Boolean {
        if (err is IOException) return true
        if (err is FirebaseFirestoreException) {
            return err.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                err.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
        }
        val cause = err.cause
        return cause != null && cause !== err && isTransientNetworkFailure(cause)
    }
}

object BackgroundNotificationScheduler {
    private const val PERIODIC_WORK_NAME = "vyora_background_notif_periodic"
    private const val CATCHUP_WORK_NAME = "vyora_background_notif_catchup"

    private fun connectedConstraints(): Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    private fun workManagerOrNull(appCtx: Context): WorkManager? = runCatching {
        WorkManager.getInstance(appCtx)
    }.recoverCatching {
        WorkManager.initialize(appCtx, Configuration.Builder().build())
        WorkManager.getInstance(appCtx)
    }.getOrNull()

    fun ensurePeriodicSync(context: Context) {
        val appCtx = context.applicationContext
        val wm = workManagerOrNull(appCtx) ?: return
        val request = PeriodicWorkRequest.Builder(
            BackgroundNotificationWorker::class.java,
            15,
            TimeUnit.MINUTES
        )
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(PERIODIC_WORK_NAME)
            .build()
        runCatching {
            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    fun scheduleCatchUpOnInternet(context: Context, delaySeconds: Long = 15L) {
        val appCtx = context.applicationContext
        val wm = workManagerOrNull(appCtx) ?: return
        val request = OneTimeWorkRequest.Builder(BackgroundNotificationWorker::class.java)
            .setConstraints(connectedConstraints())
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(CATCHUP_WORK_NAME)
            .build()
        runCatching {
            wm.enqueueUniqueWork(
                CATCHUP_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}

class VyoraBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context?.applicationContext ?: return
        val action = intent?.action.orEmpty()
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            LocalNotificationHelper.ensureChannel(ctx)
            BackgroundNotificationScheduler.ensurePeriodicSync(ctx)
            BackgroundNotificationScheduler.scheduleCatchUpOnInternet(ctx, delaySeconds = 5L)
            VyoraStorageCleanupScheduler.ensurePeriodicCleanup(ctx)
        }
    }
}
