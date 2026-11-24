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
    val lastInterstitialShownAtMs: Long = 0L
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
            lastInterstitialShownAtMs = prefs[keyLastInterstitialShownAtMs] ?: 0L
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
}
