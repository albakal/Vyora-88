package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "vyora_prefs")

data class AppPreferences(
    val language: String = "ar",
    val themeMode: String = "dark",
    val pendingReferralCode: String = "",
    val rewardedWatchDate: String = "",
    val rewardedWatchVideoIds: Set<String> = emptySet(),
    val clipboardInviteChecked: Boolean = false,
    val interestsPromptedUids: Set<String> = emptySet(),
    val adImpressionsDate: String = "",
    val adImpressionsTodayCount: Int = 0,
    val lastInterstitialShownAtMs: Long = 0L,
    val notificationPermissionPrompted: Boolean = false,
    val notifiedNotificationIds: Set<String> = emptySet(),
    val lastNotifiedEpochMs: Long = 0L,
    val pendingAccountSignOutUid: String = "",
    val activeThemeId: String = "vyora_default",
    val installedApkDownloadUrl: String = "",
    val pendingApkDownloadUrl: String = "",
    val installedApkUpdateTimeMs: Long = 0L
)

class AppPreferencesRepository(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("language")
    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyPendingReferral = stringPreferencesKey("pending_referral_code")
    private val keyRewardedWatchDate = stringPreferencesKey("rewarded_watch_date")
    private val keyRewardedWatchVideoIds = stringSetPreferencesKey("rewarded_watch_video_ids")
    private val keyClipboardInviteChecked = booleanPreferencesKey("clipboard_invite_checked")
    private val keyInterestsPromptedUids = stringSetPreferencesKey("interests_prompted_uids")
    private val keyAdImpressionsDate = stringPreferencesKey("ad_impressions_date")
    private val keyAdImpressionsTodayCount = intPreferencesKey("ad_impressions_today_count")
    private val keyLastInterstitialShownAtMs = longPreferencesKey("last_interstitial_shown_at_ms")
    private val keyNotificationPermissionPrompted = booleanPreferencesKey("notification_permission_prompted")
    private val keyNotifiedNotificationIds = stringSetPreferencesKey("notified_notification_ids")
    private val keyLastNotifiedEpochMs = longPreferencesKey("last_notified_epoch_ms")
    private val keyPendingAccountSignOutUid = stringPreferencesKey("pending_account_sign_out_uid")
    private val keyActiveThemeId = stringPreferencesKey("active_theme_id")
    private val keyInstalledApkDownloadUrl = stringPreferencesKey("installed_apk_download_url")
    private val keyPendingApkDownloadUrl = stringPreferencesKey("pending_apk_download_url")
    private val keyInstalledApkUpdateTimeMs = longPreferencesKey("installed_apk_update_time_ms")

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            language = prefs[keyLanguage] ?: "ar",
            themeMode = prefs[keyTheme] ?: "dark",
            pendingReferralCode = prefs[keyPendingReferral].orEmpty(),
            rewardedWatchDate = prefs[keyRewardedWatchDate].orEmpty(),
            rewardedWatchVideoIds = prefs[keyRewardedWatchVideoIds] ?: emptySet(),
            clipboardInviteChecked = prefs[keyClipboardInviteChecked] ?: false,
            interestsPromptedUids = prefs[keyInterestsPromptedUids] ?: emptySet(),
            adImpressionsDate = prefs[keyAdImpressionsDate].orEmpty(),
            adImpressionsTodayCount = prefs[keyAdImpressionsTodayCount] ?: 0,
            lastInterstitialShownAtMs = prefs[keyLastInterstitialShownAtMs] ?: 0L,
            notificationPermissionPrompted = prefs[keyNotificationPermissionPrompted] ?: false,
            notifiedNotificationIds = prefs[keyNotifiedNotificationIds] ?: emptySet(),
            lastNotifiedEpochMs = prefs[keyLastNotifiedEpochMs] ?: 0L,
            pendingAccountSignOutUid = prefs[keyPendingAccountSignOutUid].orEmpty(),
            activeThemeId = prefs[keyActiveThemeId].orEmpty().ifBlank { "vyora_default" },
            installedApkDownloadUrl = prefs[keyInstalledApkDownloadUrl].orEmpty(),
            pendingApkDownloadUrl = prefs[keyPendingApkDownloadUrl].orEmpty(),
            installedApkUpdateTimeMs = prefs[keyInstalledApkUpdateTimeMs] ?: 0L
        )
    }

    suspend fun setLanguage(language: String) {
        context.dataStore.edit { it[keyLanguage] = language }
    }

    suspend fun setThemeMode(themeMode: String) {
        context.dataStore.edit { it[keyTheme] = themeMode }
    }

    suspend fun setPendingReferralCode(code: String) {
        context.dataStore.edit { it[keyPendingReferral] = code.trim().uppercase() }
    }

    suspend fun clearPendingReferralCode() {
        context.dataStore.edit { it.remove(keyPendingReferral) }
    }

    suspend fun addRewardedWatchVideo(dateStr: String, videoId: String) {
        if (videoId.isBlank()) return
        context.dataStore.edit { prefs ->
            val prevDate = prefs[keyRewardedWatchDate].orEmpty()
            val nextSet = if (prevDate == dateStr) {
                (prefs[keyRewardedWatchVideoIds] ?: emptySet()) + videoId
            } else {
                setOf(videoId)
            }
            prefs[keyRewardedWatchDate] = dateStr
            prefs[keyRewardedWatchVideoIds] = nextSet
        }
    }

    suspend fun setClipboardInviteChecked() {
        context.dataStore.edit { it[keyClipboardInviteChecked] = true }
    }

    suspend fun markInterestsPrompted(uid: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            val existing = prefs[keyInterestsPromptedUids] ?: emptySet()
            prefs[keyInterestsPromptedUids] = existing + uid
        }
    }

    suspend fun recordInterstitialImpression(dateStr: String, timestampMs: Long) {
        context.dataStore.edit { prefs ->
            val prevDate = prefs[keyAdImpressionsDate].orEmpty()
            val prevCount = if (prevDate == dateStr) (prefs[keyAdImpressionsTodayCount] ?: 0) else 0
            prefs[keyAdImpressionsDate] = dateStr
            prefs[keyAdImpressionsTodayCount] = prevCount + 1
            prefs[keyLastInterstitialShownAtMs] = timestampMs
        }
    }

    suspend fun setNotificationPermissionPrompted() {
        context.dataStore.edit { it[keyNotificationPermissionPrompted] = true }
    }

    suspend fun markNotificationsNotified(ids: Collection<String>, latestEpochMs: Long) {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanIds.isEmpty() && latestEpochMs <= 0L) return
        context.dataStore.edit { prefs ->
            val existing = prefs[keyNotifiedNotificationIds] ?: emptySet()
            val merged = (existing + cleanIds)
            val bounded = if (merged.size > 180) {
                // Reverse-timestamp IDs sort lexicographically newest-first; retain support keys too
                val supportKeys = merged.filter { it.startsWith("support_") }.takeLast(30)
                val notifKeys = merged.filterNot { it.startsWith("support_") }.sorted().take(150)
                (notifKeys + supportKeys).toSet()
            } else {
                merged
            }
            prefs[keyNotifiedNotificationIds] = bounded
            val prevTs = prefs[keyLastNotifiedEpochMs] ?: 0L
            if (latestEpochMs > prevTs) {
                prefs[keyLastNotifiedEpochMs] = latestEpochMs
            }
        }
    }

    suspend fun setPendingAccountSignOutUid(uid: String) {
        context.dataStore.edit { it[keyPendingAccountSignOutUid] = uid.trim() }
    }

    suspend fun clearPendingAccountSignOutUid() {
        context.dataStore.edit { it.remove(keyPendingAccountSignOutUid) }
    }

    suspend fun setActiveThemeId(themeId: String) {
        val clean = themeId.trim().lowercase().ifBlank { "vyora_default" }.take(40)
        context.dataStore.edit { it[keyActiveThemeId] = clean }
    }

    suspend fun syncInstalledApkState(packageUpdateTimeMs: Long, builtInDefaultUrl: String) {
        val normDefault = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(builtInDefaultUrl)
        context.dataStore.edit { prefs ->
            val currentStoredUrl = prefs[keyInstalledApkDownloadUrl].orEmpty()
            val prevUpdateTimeMs = prefs[keyInstalledApkUpdateTimeMs] ?: 0L
            val pendingUrl = prefs[keyPendingApkDownloadUrl].orEmpty()

            if (currentStoredUrl.isBlank()) {
                prefs[keyInstalledApkDownloadUrl] = normDefault
                if (packageUpdateTimeMs > 0L) {
                    prefs[keyInstalledApkUpdateTimeMs] = packageUpdateTimeMs
                }
            } else if (packageUpdateTimeMs > 0L && prevUpdateTimeMs > 0L && packageUpdateTimeMs > prevUpdateTimeMs) {
                if (pendingUrl.startsWith("https://")) {
                    prefs[keyInstalledApkDownloadUrl] = pendingUrl
                    prefs.remove(keyPendingApkDownloadUrl)
                }
                prefs[keyInstalledApkUpdateTimeMs] = packageUpdateTimeMs
            } else if (packageUpdateTimeMs > 0L && prevUpdateTimeMs == 0L) {
                prefs[keyInstalledApkUpdateTimeMs] = packageUpdateTimeMs
            }
        }
    }

    suspend fun setPendingApkUpdateUrl(targetUrl: String) {
        val norm = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(targetUrl)
        if (!norm.startsWith("https://")) return
        context.dataStore.edit { prefs ->
            prefs[keyPendingApkDownloadUrl] = norm
        }
    }
}
