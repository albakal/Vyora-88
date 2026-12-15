package com.example.ads

import android.app.Activity
import android.content.Context
import android.os.Build
import android.util.Log
import com.example.R
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages Google AdMob SDK initialization, Interstitial preloading, and compliant
 * presentation strictly between feed videos (never on Profile screens).
 */
object AdMobManager {
    private const val TAG = "VyoraAdMob"

    const val ADMOB_APP_ID = "ca-app-pub-3888834309797169~3570200918"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3888834309797169/9463536325"
    const val APP_ADS_TXT_LINE = "google.com, pub-3888834309797169, DIRECT, f08c47fec0942fa0"

    private val initialized = AtomicBoolean(false)
    private val isLoading = AtomicBoolean(false)

    @Volatile
    private var cachedInterstitial: InterstitialAd? = null

    private val _isInterstitialReady = MutableStateFlow(false)
    val isInterstitialReady: StateFlow<Boolean> = _isInterstitialReady.asStateFlow()

    internal fun isEmulatorBuild(
        fingerprint: String = Build.FINGERPRINT,
        model: String = Build.MODEL,
        manufacturer: String = Build.MANUFACTURER,
        hardware: String = Build.HARDWARE,
        product: String = Build.PRODUCT
    ): Boolean {
        return fingerprint.startsWith("generic", ignoreCase = true) ||
            fingerprint.startsWith("unknown", ignoreCase = true) ||
            fingerprint.contains("emulator", ignoreCase = true) ||
            model.contains("google_sdk", ignoreCase = true) ||
            model.contains("Emulator", ignoreCase = true) ||
            model.contains("Android SDK built for", ignoreCase = true) ||
            manufacturer.contains("Genymotion", ignoreCase = true) ||
            hardware.contains("goldfish", ignoreCase = true) ||
            hardware.contains("ranchu", ignoreCase = true) ||
            hardware.contains("vsoc", ignoreCase = true) ||
            product.contains("sdk_gphone", ignoreCase = true) ||
            product.contains("emulator", ignoreCase = true) ||
            product.contains("vbox86p", ignoreCase = true)
    }

    private fun shouldUseMobileAds(context: Context): Boolean {
        if (isEmulatorBuild()) return false
        return runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo("com.android.vending", 0)
            true
        }.getOrDefault(false)
    }

    fun resolveInterstitialUnitId(context: Context): String {
        return runCatching {
            context.getString(R.string.admob_interstitial_unit_id).trim()
        }.getOrDefault("").ifBlank { INTERSTITIAL_AD_UNIT_ID }
    }

    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        if (!shouldUseMobileAds(appCtx)) {
            Log.d(TAG, "Skipping MobileAds WebView initialization in emulator/non-Play environment.")
            return
        }
        if (initialized.compareAndSet(false, true)) {
            runCatching {
                MobileAds.initialize(appCtx) {
                    preloadInterstitial(appCtx)
                }
            }.onFailure { err ->
                initialized.set(false)
                Log.w(TAG, "MobileAds initialization deferred/unavailable: ${err.localizedMessage}")
            }
        } else {
            preloadInterstitial(appCtx)
        }
    }

    fun preloadInterstitial(context: Context, adUnitId: String = resolveInterstitialUnitId(context)) {
        val appCtx = context.applicationContext
        if (!shouldUseMobileAds(appCtx)) return
        if (cachedInterstitial != null || !isLoading.compareAndSet(false, true)) return
        val loadRunnable = Runnable {
            runCatching {
                val request = AdRequest.Builder().build()
                InterstitialAd.load(
                    appCtx,
                    adUnitId,
                    request,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            isLoading.set(false)
                            cachedInterstitial = ad
                            _isInterstitialReady.value = true
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            isLoading.set(false)
                            cachedInterstitial = null
                            _isInterstitialReady.value = false
                            Log.d(TAG, "AdMob interstitial not loaded (${error.code}): ${error.message}")
                        }
                    }
                )
            }.onFailure {
                isLoading.set(false)
            }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            loadRunnable.run()
        } else {
            mainHandler.post(loadRunnable)
        }
    }

    fun showInterstitialIfReady(
        activity: Activity,
        onAdOpened: () -> Unit,
        onAdDismissed: () -> Unit,
        onNotReady: () -> Unit
    ): Boolean {
        val ad = cachedInterstitial
        if (ad == null || activity.isFinishing || activity.isDestroyed) {
            preloadInterstitial(activity.applicationContext)
            onNotReady()
            return false
        }

        cachedInterstitial = null
        _isInterstitialReady.value = false

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                onAdOpened()
            }

            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(activity.applicationContext)
                onAdDismissed()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Log.w(TAG, "AdMob interstitial failed to show: ${adError.message}")
                preloadInterstitial(activity.applicationContext)
                onNotReady()
            }
        }

        return runCatching {
            ad.show(activity)
            true
        }.getOrElse {
            preloadInterstitial(activity.applicationContext)
            onNotReady()
            false
        }
    }
}
