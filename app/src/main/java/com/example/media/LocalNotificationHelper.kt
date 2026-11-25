package com.example.media

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AppNotification

object LocalNotificationHelper {
    private const val CHANNEL_ID = "vyora_alerts_v2"
    private const val CHANNEL_NAME = "VYORA Alerts"

    const val EXTRA_NOTIF_TYPE = "extra_notif_type"
    const val EXTRA_TARGET_ID = "extra_target_id"
    const val EXTRA_ACTOR_ID = "extra_actor_id"

    fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areNotificationsEnabled(context: Context): Boolean =
        hasNotificationPermission(context) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun shouldShowNotificationRationale(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val activity = findActivity(context) ?: return false
        return ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.POST_NOTIFICATIONS
        )
    }

    fun canRequestNotificationPermissionViaSystemPrompt(
        context: Context,
        alreadyPrompted: Boolean
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (hasNotificationPermission(context)) return false
        return !alreadyPrompted || shouldShowNotificationRationale(context)
    }

    fun requestNotificationPermissionOrOpenSettings(
        context: Context,
        alreadyPrompted: Boolean,
        launchSystemRequest: () -> Unit
    ) {
        if (canRequestNotificationPermissionViaSystemPrompt(context, alreadyPrompted)) {
            launchSystemRequest()
        } else {
            openAppNotificationSettings(context)
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                data = Uri.fromParts("package", context.packageName, null)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Followed creator videos, live broadcasts, messages, and activity"
            enableVibration(true)
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.createNotificationChannel(channel)
    }

    fun dispatchAppNotification(context: Context, notif: AppNotification) {
        val actor = "@${notif.actorUsername.ifBlank { "vyora" }}"
        val title = when (notif.type) {
            "video" -> context.getString(R.string.notif_push_video_title, actor)
            "live" -> context.getString(R.string.notif_push_live_title, actor)
            "message" -> context.getString(R.string.notif_push_message_title, actor)
            "follow", "follow_request" -> context.getString(R.string.notif_push_follow_title, actor)
            else -> actor
        }
        val body = when (notif.type) {
            "video" -> notif.message.ifBlank { context.getString(R.string.notif_push_video_body) }
            "live" -> notif.message.ifBlank { context.getString(R.string.notif_push_live_body) }
            else -> notif.message
        }
        showNotification(
            context = context,
            id = notif.id.hashCode(),
            title = title,
            body = body,
            type = notif.type,
            targetId = notif.targetId,
            actorId = notif.actorId
        )
    }

    fun showNotification(
        context: Context,
        id: Int,
        title: String,
        body: String,
        type: String = "",
        targetId: String = "",
        actorId: String = ""
    ) {
        if (!areNotificationsEnabled(context)) return
        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIF_TYPE, type)
            putExtra(EXTRA_TARGET_ID, targetId)
            putExtra(EXTRA_ACTOR_ID, actorId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Ignored if permission revoked
        }
    }
}

