package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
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
    val installedApkUpdateTimeMs: Long = 0L,
    val persistSessionEnabled: Boolean = true,
    val savedSessionUid: String = "",
    val savedSessionEmail: String = "",
    val savedGoogleIdToken: String = "",
    val savedFirebaseIdToken: String = "",
    val savedSessionUpdatedAtMs: Long = 0L,
    val explicitlySignedOut: Boolean = false,
    val hiddenVideoIds: Set<String> = emptySet(),
    val wordBlacklist: Set<String> = emptySet(),
    val customRoomsJson: String = "",
    val soundMessagesEnabled: Boolean = true,
    val soundVideosEnabled: Boolean = true,
    val soundLiveEnabled: Boolean = true,
    val soundFollowersEnabled: Boolean = true,
    val soundInteractionsEnabled: Boolean = true,
    val soundGiftsEnabled: Boolean = true,
    val soundVyoraChatPrivateTickEnabled: Boolean = true,
    val fcmToken: String = ""
) {
    fun hasPersistedSession(): Boolean =
        persistSessionEnabled &&
            !explicitlySignedOut &&
            (savedSessionUid.isNotBlank() ||
                savedGoogleIdToken.isNotBlank() ||
                savedFirebaseIdToken.isNotBlank())

    fun toSoundToggles(): com.example.media.NotificationSoundToggles =
        com.example.media.NotificationSoundToggles(
            messagesEnabled = soundMessagesEnabled,
            videosEnabled = soundVideosEnabled,
            liveEnabled = soundLiveEnabled,
            followersEnabled = soundFollowersEnabled,
            interactionsEnabled = soundInteractionsEnabled,
            giftsEnabled = soundGiftsEnabled,
            vyoraChatPrivateTickEnabled = soundVyoraChatPrivateTickEnabled
        )
}

class AppPreferencesRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val appContext: Context? = null
) {
    constructor(context: Context) : this(context.dataStore, context.applicationContext)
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
    private val keyPersistSessionEnabled = booleanPreferencesKey("auth_persist_session_enabled")
    private val keySavedSessionUid = stringPreferencesKey("auth_saved_session_uid")
    private val keySavedSessionEmail = stringPreferencesKey("auth_saved_session_email")
    private val keySavedGoogleIdToken = stringPreferencesKey("auth_saved_google_id_token")
    private val keySavedFirebaseIdToken = stringPreferencesKey("auth_saved_firebase_id_token")
    private val keySavedSessionUpdatedAtMs = longPreferencesKey("auth_saved_session_updated_at_ms")
    private val keyExplicitlySignedOut = booleanPreferencesKey("auth_explicitly_signed_out")
    private val keyHiddenVideoIds = stringSetPreferencesKey("hidden_video_ids")
    private val keyWordBlacklist = stringSetPreferencesKey("word_blacklist")
    private val keyCustomRoomsJson = stringPreferencesKey("custom_rooms_json")
    private val keySoundMessages = booleanPreferencesKey("notif_sound_messages")
    private val keySoundVideos = booleanPreferencesKey("notif_sound_videos")
    private val keySoundLive = booleanPreferencesKey("notif_sound_live")
    private val keySoundFollowers = booleanPreferencesKey("notif_sound_followers")
    private val keySoundInteractions = booleanPreferencesKey("notif_sound_interactions")
    private val keySoundGifts = booleanPreferencesKey("notif_sound_gifts")
    private val keySoundVyoraChatTick = booleanPreferencesKey("notif_sound_vyora_chat_tick")
    private val keyFcmToken = stringPreferencesKey("fcm_token")

    val preferencesFlow: Flow<AppPreferences> = dataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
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
            installedApkUpdateTimeMs = prefs[keyInstalledApkUpdateTimeMs] ?: 0L,
            persistSessionEnabled = prefs[keyPersistSessionEnabled] ?: true,
            savedSessionUid = prefs[keySavedSessionUid].orEmpty(),
            savedSessionEmail = prefs[keySavedSessionEmail].orEmpty(),
            savedGoogleIdToken = prefs[keySavedGoogleIdToken].orEmpty(),
            savedFirebaseIdToken = prefs[keySavedFirebaseIdToken].orEmpty(),
            savedSessionUpdatedAtMs = prefs[keySavedSessionUpdatedAtMs] ?: 0L,
            explicitlySignedOut = prefs[keyExplicitlySignedOut] ?: false,
            hiddenVideoIds = prefs[keyHiddenVideoIds] ?: emptySet(),
            wordBlacklist = prefs[keyWordBlacklist] ?: emptySet(),
            customRoomsJson = prefs[keyCustomRoomsJson].orEmpty(),
            soundMessagesEnabled = prefs[keySoundMessages] ?: true,
            soundVideosEnabled = prefs[keySoundVideos] ?: true,
            soundLiveEnabled = prefs[keySoundLive] ?: true,
            soundFollowersEnabled = prefs[keySoundFollowers] ?: true,
            soundInteractionsEnabled = prefs[keySoundInteractions] ?: true,
            soundGiftsEnabled = prefs[keySoundGifts] ?: true,
            soundVyoraChatPrivateTickEnabled = prefs[keySoundVyoraChatTick] ?: true,
            fcmToken = prefs[keyFcmToken].orEmpty()
        )
    }

    suspend fun setLanguage(language: String) {
        dataStore.edit { it[keyLanguage] = language }
    }

    suspend fun setThemeMode(themeMode: String) {
        dataStore.edit { it[keyTheme] = themeMode }
    }

    suspend fun setPendingReferralCode(code: String) {
        dataStore.edit { it[keyPendingReferral] = code.trim().uppercase() }
    }

    suspend fun clearPendingReferralCode() {
        dataStore.edit { it.remove(keyPendingReferral) }
    }

    suspend fun addRewardedWatchVideo(dateStr: String, videoId: String) {
        if (videoId.isBlank()) return
        dataStore.edit { prefs ->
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
        dataStore.edit { it[keyClipboardInviteChecked] = true }
    }

    suspend fun markInterestsPrompted(uid: String) {
        if (uid.isBlank()) return
        dataStore.edit { prefs ->
            val existing = prefs[keyInterestsPromptedUids] ?: emptySet()
            prefs[keyInterestsPromptedUids] = existing + uid
        }
    }

    suspend fun recordInterstitialImpression(dateStr: String, timestampMs: Long) {
        dataStore.edit { prefs ->
            val prevDate = prefs[keyAdImpressionsDate].orEmpty()
            val prevCount = if (prevDate == dateStr) (prefs[keyAdImpressionsTodayCount] ?: 0) else 0
            prefs[keyAdImpressionsDate] = dateStr
            prefs[keyAdImpressionsTodayCount] = prevCount + 1
            prefs[keyLastInterstitialShownAtMs] = timestampMs
        }
    }

    suspend fun setNotificationPermissionPrompted() {
        dataStore.edit { it[keyNotificationPermissionPrompted] = true }
    }

    suspend fun markNotificationsNotified(ids: Collection<String>, latestEpochMs: Long) {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanIds.isEmpty() && latestEpochMs <= 0L) return
        dataStore.edit { prefs ->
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
        dataStore.edit { it[keyPendingAccountSignOutUid] = uid.trim() }
    }

    suspend fun clearPendingAccountSignOutUid() {
        dataStore.edit { it.remove(keyPendingAccountSignOutUid) }
    }

    suspend fun setActiveThemeId(themeId: String) {
        val clean = themeId.trim().lowercase().ifBlank { "vyora_default" }.take(40)
        dataStore.edit { it[keyActiveThemeId] = clean }
    }

    suspend fun syncInstalledApkState(packageUpdateTimeMs: Long, builtInDefaultUrl: String) {
        val normDefault = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(builtInDefaultUrl)
        dataStore.edit { prefs ->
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
        dataStore.edit { prefs ->
            prefs[keyPendingApkDownloadUrl] = norm
        }
    }

    suspend fun saveAuthSession(
        uid: String,
        email: String = "",
        googleIdToken: String? = null,
        firebaseIdToken: String? = null,
        updatedAtMs: Long = System.currentTimeMillis()
    ) {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return
        dataStore.edit { prefs ->
            prefs[keyPersistSessionEnabled] = true
            prefs[keyExplicitlySignedOut] = false
            prefs[keySavedSessionUid] = cleanUid
            val cleanEmail = email.trim()
            if (cleanEmail.isNotEmpty()) {
                prefs[keySavedSessionEmail] = cleanEmail
            }
            val cleanGoogleToken = googleIdToken?.trim().orEmpty()
            if (cleanGoogleToken.isNotEmpty()) {
                prefs[keySavedGoogleIdToken] = cleanGoogleToken
            }
            val cleanFirebaseToken = firebaseIdToken?.trim().orEmpty()
            if (cleanFirebaseToken.isNotEmpty()) {
                prefs[keySavedFirebaseIdToken] = cleanFirebaseToken
            }
            prefs[keySavedSessionUpdatedAtMs] = updatedAtMs
        }
    }

    suspend fun markExplicitSignOut() {
        dataStore.edit { prefs ->
            prefs[keyExplicitlySignedOut] = true
            prefs.remove(keySavedSessionUid)
            prefs.remove(keySavedSessionEmail)
            prefs.remove(keySavedGoogleIdToken)
            prefs.remove(keySavedFirebaseIdToken)
            prefs.remove(keySavedSessionUpdatedAtMs)
        }
    }

    suspend fun setPersistSessionEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[keyPersistSessionEnabled] = enabled
        }
    }

    suspend fun addHiddenVideoId(videoId: String) {
        if (videoId.isBlank()) return
        dataStore.edit { prefs ->
            val cur = prefs[keyHiddenVideoIds] ?: emptySet()
            prefs[keyHiddenVideoIds] = cur + videoId
        }
    }

    suspend fun addBlacklistWord(word: String) {
        val clean = word.trim().lowercase()
        if (clean.isBlank()) return
        dataStore.edit { prefs ->
            val cur = prefs[keyWordBlacklist] ?: emptySet()
            prefs[keyWordBlacklist] = cur + clean
        }
    }

    suspend fun removeBlacklistWord(word: String) {
        val clean = word.trim().lowercase()
        dataStore.edit { prefs ->
            val cur = prefs[keyWordBlacklist] ?: emptySet()
            prefs[keyWordBlacklist] = cur - clean
        }
    }

    suspend fun saveCustomRoomsJson(json: String) {
        dataStore.edit { it[keyCustomRoomsJson] = json }
    }

    suspend fun setNotificationSoundEnabled(categoryKey: String, enabled: Boolean) {
        val targetKey = when (categoryKey) {
            SOUND_KEY_MESSAGES -> keySoundMessages
            SOUND_KEY_VIDEOS -> keySoundVideos
            SOUND_KEY_LIVE -> keySoundLive
            SOUND_KEY_FOLLOWERS -> keySoundFollowers
            SOUND_KEY_INTERACTIONS -> keySoundInteractions
            SOUND_KEY_GIFTS -> keySoundGifts
            SOUND_KEY_VYORA_CHAT_TICK -> keySoundVyoraChatTick
            else -> return
        }
        dataStore.edit { it[targetKey] = enabled }
        appContext?.getSharedPreferences(SOUND_PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putBoolean(categoryKey, enabled)
            ?.apply()
    }

    suspend fun saveFcmToken(token: String) {
        val clean = token.trim()
        dataStore.edit { it[keyFcmToken] = clean }
        appContext?.getSharedPreferences(SOUND_PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString("cached_fcm_token", clean)
            ?.apply()
    }

    companion object {
        const val SOUND_PREFS_NAME = "vyora_notif_sound_prefs"
        const val SOUND_KEY_MESSAGES = "sound_messages"
        const val SOUND_KEY_VIDEOS = "sound_videos"
        const val SOUND_KEY_LIVE = "sound_live"
        const val SOUND_KEY_FOLLOWERS = "sound_followers"
        const val SOUND_KEY_INTERACTIONS = "sound_interactions"
        const val SOUND_KEY_GIFTS = "sound_gifts"
        const val SOUND_KEY_VYORA_CHAT_TICK = "sound_vyora_chat_tick"

        fun readSoundTogglesSync(context: Context): com.example.media.NotificationSoundToggles {
            val sp = context.applicationContext.getSharedPreferences(SOUND_PREFS_NAME, Context.MODE_PRIVATE)
            return com.example.media.NotificationSoundToggles(
                messagesEnabled = sp.getBoolean(SOUND_KEY_MESSAGES, true),
                videosEnabled = sp.getBoolean(SOUND_KEY_VIDEOS, true),
                liveEnabled = sp.getBoolean(SOUND_KEY_LIVE, true),
                followersEnabled = sp.getBoolean(SOUND_KEY_FOLLOWERS, true),
                interactionsEnabled = sp.getBoolean(SOUND_KEY_INTERACTIONS, true),
                giftsEnabled = sp.getBoolean(SOUND_KEY_GIFTS, true),
                vyoraChatPrivateTickEnabled = sp.getBoolean(SOUND_KEY_VYORA_CHAT_TICK, true)
            )
        }
    }
}
