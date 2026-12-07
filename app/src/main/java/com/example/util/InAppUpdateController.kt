package com.example.util

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class InAppUpdateUiState(
    val isCheckingPlayStore: Boolean = false,
    val downloadProgressPercent: Int? = null,
    val isDownloadedReadyToInstall: Boolean = false
)

/**
 * Play-Policy compliant internal updater backed by Google Play In-App Updates (`AppUpdateManager`).
 * Uses AppUpdateType.IMMEDIATE for mandatory updates and AppUpdateType.FLEXIBLE for optional updates
 * without downloading or installing raw APK packages manually.
 */
class InAppUpdateController(
    context: Context
) {
    private val appUpdateManager: AppUpdateManager =
        AppUpdateManagerFactory.create(context.applicationContext)

    private val _state = MutableStateFlow(InAppUpdateUiState())
    val state: StateFlow<InAppUpdateUiState> = _state.asStateFlow()

    private var registered = false

    private val installStateListener = InstallStateUpdatedListener { installState ->
        when (installState.installStatus()) {
            InstallStatus.PENDING -> {
                _state.value = _state.value.copy(
                    isCheckingPlayStore = false,
                    downloadProgressPercent = 0,
                    isDownloadedReadyToInstall = false
                )
            }
            InstallStatus.DOWNLOADING -> {
                val total = installState.totalBytesToDownload()
                val pct = if (total > 0L) {
                    ((installState.bytesDownloaded() * 100L) / total).toInt().coerceIn(0, 100)
                } else {
                    0
                }
                _state.value = _state.value.copy(
                    isCheckingPlayStore = false,
                    downloadProgressPercent = pct,
                    isDownloadedReadyToInstall = false
                )
            }
            InstallStatus.DOWNLOADED -> {
                _state.value = InAppUpdateUiState(
                    isCheckingPlayStore = false,
                    downloadProgressPercent = 100,
                    isDownloadedReadyToInstall = true
                )
            }
            InstallStatus.INSTALLED,
            InstallStatus.FAILED,
            InstallStatus.CANCELED -> {
                _state.value = InAppUpdateUiState()
            }
            else -> Unit
        }
    }

    fun registerListener() {
        if (!registered) {
            runCatching {
                appUpdateManager.registerListener(installStateListener)
                registered = true
            }
        }
    }

    fun unregisterListener() {
        if (registered) {
            runCatching {
                appUpdateManager.unregisterListener(installStateListener)
            }
            registered = false
        }
    }

    fun resumeIfUpdateInProgress(
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        isMandatory: Boolean
    ) {
        registerListener()
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    _state.value = InAppUpdateUiState(
                        isCheckingPlayStore = false,
                        downloadProgressPercent = 100,
                        isDownloadedReadyToInstall = true
                    )
                    return@addOnSuccessListener
                }
                if (isMandatory &&
                    info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                ) {
                    launchPlayFlow(info, AppUpdateType.IMMEDIATE, launcher)
                }
            }
            .addOnFailureListener { err ->
                Log.d(TAG, "In-app resume probe unavailable (non-Play build): ${err.message}")
            }
    }

    fun startInternalUpdate(
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        isMandatory: Boolean,
        onFallbackExternalUpdate: () -> Unit
    ) {
        if (_state.value.isDownloadedReadyToInstall) {
            completeFlexibleUpdate()
            return
        }
        registerListener()
        _state.value = _state.value.copy(isCheckingPlayStore = true)
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                _state.value = _state.value.copy(isCheckingPlayStore = false)
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    _state.value = InAppUpdateUiState(
                        isCheckingPlayStore = false,
                        downloadProgressPercent = 100,
                        isDownloadedReadyToInstall = true
                    )
                    completeFlexibleUpdate()
                    return@addOnSuccessListener
                }
                val availability = info.updateAvailability()
                val canUpdate = availability == UpdateAvailability.UPDATE_AVAILABLE ||
                    availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                if (!canUpdate) {
                    onFallbackExternalUpdate()
                    return@addOnSuccessListener
                }

                val preferredType = if (isMandatory) AppUpdateType.IMMEDIATE else AppUpdateType.FLEXIBLE
                val chosenType = when {
                    info.isUpdateTypeAllowed(preferredType) -> preferredType
                    info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
                    info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
                    else -> null
                }

                if (chosenType == null || !launchPlayFlow(info, chosenType, launcher)) {
                    onFallbackExternalUpdate()
                }
            }
            .addOnFailureListener { err ->
                Log.d(TAG, "Play In-App Update unavailable, falling back externally: ${err.message}")
                _state.value = _state.value.copy(isCheckingPlayStore = false)
                onFallbackExternalUpdate()
            }
    }

    fun onActivityResult(resultCode: Int) {
        if (resultCode != Activity.RESULT_OK) {
            _state.value = _state.value.copy(
                isCheckingPlayStore = false,
                downloadProgressPercent = null
            )
        }
    }

    fun completeFlexibleUpdate() {
        appUpdateManager.completeUpdate()
            .addOnFailureListener { err ->
                Log.w(TAG, "completeUpdate failed: ${err.message}")
            }
    }

    private fun launchPlayFlow(
        info: AppUpdateInfo,
        updateType: Int,
        launcher: ActivityResultLauncher<IntentSenderRequest>
    ): Boolean {
        return runCatching {
            appUpdateManager.startUpdateFlowForResult(
                info,
                launcher,
                AppUpdateOptions.newBuilder(updateType).build()
            )
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "InAppUpdateCtrl"
    }
}
