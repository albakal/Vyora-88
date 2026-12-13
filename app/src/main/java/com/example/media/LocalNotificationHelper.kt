package com.example.media

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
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
import com.example.data.preferences.AppPreferencesRepository
import java.util.Locale

object LocalNotificationHelper {
    private const val GROUP_VYORA_ID = "vyora_group_alerts"
    private const val LEGACY_CHANNEL_ID = "vyora_alerts_v2"

    const val EXTRA_NOTIF_TYPE = "extra_notif_type"
    const val EXTRA_TARGET_ID = "extra_target_id"
    const val EXTRA_ACTOR_ID = "extra_actor_id"

    @Volatile
    private var cachedLogoBitmap: Bitmap? = null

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

    fun openChannelSettings(context: Context, category: NotificationCategory) {
        ensureChannel(context)
        val intent = Intent().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                action = Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, category.activeChannelId)
            } else {
                action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                data = Uri.fromParts("package", context.packageName, null)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun soundUriForCategory(context: Context, category: NotificationCategory): Uri {
        val rawResId = when (category.rawSoundName) {
            "vyora_notif_message" -> R.raw.vyora_notif_message
            "vyora_notif_video" -> R.raw.vyora_notif_video
            "vyora_notif_live" -> R.raw.vyora_notif_live
            "vyora_notif_gift" -> R.raw.vyora_notif_gift
            "vyora_chat_tick" -> R.raw.vyora_chat_tick
            else -> R.raw.vyora_notif_social
        }
        return Uri.parse("android.resource://${context.packageName}/$rawResId")
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val isArabic = Locale.getDefault().language.startsWith("ar", ignoreCase = true)

        runCatching {
            manager.createNotificationChannelGroup(
                NotificationChannelGroup(GROUP_VYORA_ID, "VYORA")
            )
        }

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        NotificationCategory.entries.forEach { cat ->
            val name = if (isArabic) cat.channelNameAr else cat.channelNameEn
            val desc = if (isArabic) cat.channelDescAr else cat.channelDescEn
            val activeChannel = NotificationChannel(
                cat.activeChannelId,
                name,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                group = GROUP_VYORA_ID
                description = desc
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                enableLights(true)
                setShowBadge(true)
                setSound(soundUriForCategory(context, cat), audioAttrs)
            }
            manager.createNotificationChannel(activeChannel)

            val silentName = if (isArabic) "$name (صامت)" else "$name (Silent)"
            val silentChannel = NotificationChannel(
                cat.silentChannelId,
                silentName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                group = GROUP_VYORA_ID
                description = desc
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(false)
                enableLights(true)
                setShowBadge(true)
                setSound(null, null)
            }
            manager.createNotificationChannel(silentChannel)
        }

        // Preserve legacy fallback ID softly in case external payloads target it
        val legacyChannel = NotificationChannel(
            LEGACY_CHANNEL_ID,
            "VYORA Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
        }
        manager.createNotificationChannel(legacyChannel)
    }

    private fun resolveAppLogoBitmap(context: Context): Bitmap? {
        cachedLogoBitmap?.let { return it }
        return runCatching {
            BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher_round)
                ?: BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
        }.getOrNull()?.also { cachedLogoBitmap = it }
    }

    fun dispatchAppNotification(context: Context, notif: AppNotification) {
        val actor = "@${notif.actorUsername.ifBlank { "vyora" }}"
        val title = resolveTitleForType(context, notif.type, actor)
        val body = resolveBodyForType(context, notif.type, notif.message)
        showNotification(
            context = context,
            id = (notif.id.ifBlank { "${notif.type}_${notif.targetId}_${notif.actorId}" }).hashCode(),
            title = title,
            body = body,
            type = notif.type,
            targetId = notif.targetId,
            actorId = notif.actorId
        )
    }

    fun dispatchRemotePush(
        context: Context,
        notifId: String,
        type: String,
        targetId: String,
        actorId: String,
        actorUsername: String,
        explicitTitle: String,
        explicitBody: String
    ) {
        val actor = "@${actorUsername.ifBlank { "vyora" }}"
        val title = explicitTitle.trim().ifBlank { resolveTitleForType(context, type, actor) }
        val body = explicitBody.trim().ifBlank { resolveBodyForType(context, type, "") }
        val notificationId = notifId.ifBlank { "${type}_${targetId}_${actorId}_${System.currentTimeMillis() / 3000L}" }.hashCode()
        showNotification(
            context = context,
            id = notificationId,
            title = title,
            body = body,
            type = type,
            targetId = targetId,
            actorId = actorId
        )
    }

    private fun resolveTitleForType(context: Context, type: String, actor: String): String {
        val appName = context.getString(R.string.app_name)
        val raw = when (type.trim().lowercase()) {
            "video" -> context.getString(R.string.notif_push_video_title, actor)
            "live" -> context.getString(R.string.notif_push_live_title, actor)
            "message" -> context.getString(R.string.notif_push_message_title, actor)
            "vyora_chat_private" -> context.getString(R.string.notif_push_vyora_chat_title, actor)
            "follow", "follow_request", "friend_request", "friend_accept" ->
                context.getString(R.string.notif_push_follow_title, actor)
            "like", "comment", "comment_reaction", "share", "repost" ->
                context.getString(R.string.notif_push_interaction_title, actor)
            "live_gift", "live_interaction", "live_request" ->
                context.getString(R.string.notif_push_gift_title, actor)
            else -> actor
        }
        return if (raw.contains(appName, ignoreCase = true)) raw else "$appName • $raw"
    }

    private fun resolveBodyForType(context: Context, type: String, rawMessage: String): String {
        val trimmed = rawMessage.trim()
        if (trimmed.isNotBlank()) return trimmed
        return when (type.trim().lowercase()) {
            "video" -> context.getString(R.string.notif_push_video_body)
            "live" -> context.getString(R.string.notif_push_live_body)
            "live_gift" -> context.getString(R.string.notif_push_gift_body)
            "message", "vyora_chat_private" -> context.getString(R.string.notif_push_message_body)
            else -> context.getString(R.string.notif_push_generic_body)
        }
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

        val toggles = AppPreferencesRepository.readSoundTogglesSync(context)
        val category = NotificationChannelRouter.categoryForType(type)
        val soundEnabled = toggles.isEnabledFor(category)
        val channelId = NotificationChannelRouter.channelIdForType(type, toggles)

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

        val appName = context.getString(R.string.app_name)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setSubText(appName)
            .setContentTitle(title.ifBlank { appName })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(
                when (category) {
                    NotificationCategory.MESSAGES, NotificationCategory.VYORA_CHAT_PRIVATE -> NotificationCompat.CATEGORY_MESSAGE
                    NotificationCategory.LIVE -> NotificationCompat.CATEGORY_EVENT
                    else -> NotificationCompat.CATEGORY_SOCIAL
                }
            )
            .setPriority(if (soundEnabled) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setSilent(!soundEnabled)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        resolveAppLogoBitmap(context)?.let { logo ->
            builder.setLargeIcon(logo)
        }

        if (soundEnabled) {
            builder.setSound(soundUriForCategory(context, category))
            builder.setVibrate(longArrayOf(0L, 180L, 90L, 180L))
        } else {
            builder.setSound(null)
            builder.setVibrate(null)
        }

        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // Ignored if permission revoked
        }
    }
}
