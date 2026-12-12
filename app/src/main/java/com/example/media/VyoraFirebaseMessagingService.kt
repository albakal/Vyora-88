package com.example.media

import android.util.Log
import com.example.R
import com.example.VyoraApplication
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repository.NotificationRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class VyoraFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        VyoraApplication.ensureFirebaseInitialized(applicationContext)
        runCatching { LocalNotificationHelper.ensureChannel(applicationContext) }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val clean = token.trim()
        if (clean.isEmpty()) return
        val ctx = applicationContext
        serviceScope.launch {
            runCatching {
                val prefsRepo = AppPreferencesRepository(ctx)
                prefsRepo.saveFcmToken(clean)
                val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
                if (uid.isNotBlank()) {
                    val dbId = ctx.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(dbId)
                    NotificationRepository(db, FirebaseAuth.getInstance()).registerFcmToken(uid, clean)
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to persist new FCM token", err)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val ctx = applicationContext
        val data = message.data
        val notifId = data["notifId"]?.trim().orEmpty()
        val type = data["type"]?.trim().orEmpty().ifBlank { "general" }
        val targetId = data["targetId"]?.trim().orEmpty()
        val actorId = data["actorId"]?.trim().orEmpty()
        val actorUsername = data["actorUsername"]?.trim().orEmpty()
        val explicitTitle = data["title"]?.trim().orEmpty()
            .ifBlank { message.notification?.title?.trim().orEmpty() }
        val explicitBody = data["body"]?.trim().orEmpty()
            .ifBlank { data["message"]?.trim().orEmpty() }
            .ifBlank { message.notification?.body?.trim().orEmpty() }

        LocalNotificationHelper.dispatchRemotePush(
            context = ctx,
            notifId = notifId,
            type = type,
            targetId = targetId,
            actorId = actorId,
            actorUsername = actorUsername,
            explicitTitle = explicitTitle,
            explicitBody = explicitBody
        )

        if (notifId.isNotBlank()) {
            serviceScope.launch {
                runCatching {
                    val prefsRepo = AppPreferencesRepository(ctx)
                    prefsRepo.markNotificationsNotified(listOf(notifId), System.currentTimeMillis())
                }
            }
        }
    }

    companion object {
        private const val TAG = "VyoraFCMService"
    }
}
