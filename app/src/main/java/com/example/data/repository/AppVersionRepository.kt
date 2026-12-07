package com.example.data.repository

import android.util.Log
import com.example.data.model.AdminSettings
import com.example.data.model.AppVersionCheckResponse
import com.example.data.model.AppVersionComparator
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class AppVersionRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun checkAppVersionApi(
        workerBaseUrl: String,
        currentDownloadUrl: String,
        currentVersion: String = "",
        fallbackSettings: AdminSettings? = null
    ): AppVersionCheckResponse = withContext(Dispatchers.IO) {
        val cleanCurrentVersion = AppVersionComparator.normalize(currentVersion)
        val cleanCurrentUrl = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(currentDownloadUrl)
            .ifBlank { com.example.data.model.AppUpdateUrlComparator.normalizeUrl(AdminSettings.DEFAULT_APK_DOWNLOAD_URL) }

        // 1. Try fetching remote JSON update config from direct URL (e.g. GitHub raw Update.json)
        val directJsonUrl = "https://raw.githubusercontent.com/albakal/Vyora-88/refs/heads/main/Update.json"
        try {
            val req = Request.Builder()
                .url(directJsonUrl)
                .addHeader("Accept", "application/json")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val json = JSONObject(body)
                        val remoteVersionCode = json.optInt("versionCode", 0)
                        val remoteVersionName = AppVersionComparator.normalize(
                            json.optString("versionName", json.optString("latestVersion", ""))
                        )
                        val remoteDownloadUrl = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(
                            json.optString("downloadUrl", json.optString("apkDownloadUrl", ""))
                        )
                        val remoteMessage = json.optString("message", json.optString("updateMessage", ""))
                        val remoteForceMandatory = json.optBoolean("forceMandatory", json.optBoolean("isMandatory", false))

                        if (remoteVersionName.isNotBlank() && remoteDownloadUrl.startsWith("https://")) {
                            val updateReq = cleanCurrentVersion.isNotBlank() &&
                                AppVersionComparator.isUpdateRequired(cleanCurrentVersion, remoteVersionName)
                            val isMandatory = updateReq && remoteForceMandatory
                            val policy = if (isMandatory) "mandatory" else if (updateReq) "optional" else "up_to_date"

                            Log.d(TAG, "checkAppVersionApi fetched remote Update.json successfully: vName=$remoteVersionName, url=$remoteDownloadUrl, updateReq=$updateReq")
                            return@withContext AppVersionCheckResponse(
                                ok = true,
                                updateRequired = updateReq,
                                isMandatory = isMandatory,
                                latestVersion = remoteVersionName,
                                minSupportedVersion = if (remoteForceMandatory) remoteVersionName else "",
                                currentVersion = cleanCurrentVersion,
                                currentDownloadUrl = cleanCurrentUrl,
                                downloadUrl = remoteDownloadUrl,
                                message = remoteMessage.ifBlank { "تحديث جديد متوفر للتنزيل الآن" },
                                promptEnabled = true,
                                policy = policy,
                                checkedViaApi = true
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Direct Update.json fetch skipped/failed: ${e.message}")
        }

        val cleanBaseUrl = workerBaseUrl.trim().trimEnd('/')
        if (cleanBaseUrl.startsWith("https://")) {
            try {
                val encodedUrl = URLEncoder.encode(cleanCurrentUrl, "UTF-8")
                val encodedVersion = URLEncoder.encode(cleanCurrentVersion, "UTF-8")
                val requestUrl =
                    "$cleanBaseUrl/v1/app/version-check?current_download_url=$encodedUrl&current_version=$encodedVersion"
                val request = Request.Builder()
                    .url(requestUrl)
                    .addHeader("Accept", "application/json")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bodyString = response.body?.string().orEmpty()
                        if (bodyString.isNotBlank()) {
                            val json = JSONObject(bodyString)
                            if (json.optBoolean("ok", true)) {
                                val kvConfigured = json.optBoolean("kv_configured", true)
                                val apiLatest = AppVersionComparator.normalize(json.optString("latest_version", ""))
                                val apiMin = AppVersionComparator.normalize(json.optString("min_supported_version", ""))
                                val fallbackLatest = fallbackSettings?.resolvedAppLatestVersion().orEmpty()
                                val fallbackMin = fallbackSettings?.resolvedMinSupportedVersion().orEmpty()
                                val firestoreHasNewerVersion = (fallbackLatest.isNotBlank() &&
                                    (apiLatest.isBlank() || AppVersionComparator.compareVersions(fallbackLatest, apiLatest) > 0)) ||
                                    (fallbackMin.isNotBlank() &&
                                        (apiMin.isBlank() || AppVersionComparator.compareVersions(fallbackMin, apiMin) > 0))
                                val fallbackHasCustomUrl = fallbackSettings != null &&
                                    (fallbackSettings.apkDownloadUrl.trim().startsWith("https://") ||
                                        fallbackSettings.appUpdateUpdatedAtMs > 0L)

                                if ((!kvConfigured && fallbackHasCustomUrl) || firestoreHasNewerVersion) {
                                    Log.w(TAG, "checkAppVersionApi using Firestore AdminSettings (kvConfigured=$kvConfigured, firestoreNewer=$firestoreHasNewerVersion)")
                                } else {
                                    val latest = apiLatest
                                    val minSupported = apiMin
                                    val prompt = json.optBoolean("prompt_enabled", true)
                                    val rawUpdateReq = json.optBoolean("update_required", false)
                                    val updateReq = if (cleanCurrentVersion.isNotBlank() && latest.isNotBlank()) {
                                        prompt && (AppVersionComparator.isUpdateRequired(cleanCurrentVersion, latest) ||
                                            AppVersionComparator.isUpdateRequired(cleanCurrentVersion, minSupported))
                                    } else {
                                        rawUpdateReq
                                    }
                                    val rawMandatory = json.optBoolean("is_mandatory", false)
                                    val isMandatory = updateReq && if (minSupported.isNotBlank() && cleanCurrentVersion.isNotBlank()) {
                                        AppVersionComparator.compareVersions(cleanCurrentVersion, minSupported) < 0
                                    } else {
                                        rawMandatory
                                    }
                                    val downloadUrl = json.optString("download_url", "")
                                    val message = json.optString("message", "")
                                    val policy = if (isMandatory) "mandatory" else if (updateReq) "optional" else "up_to_date"

                                    Log.d(
                                        TAG,
                                        "checkAppVersionApi SUCCESS: updateReq=$updateReq, mandatory=$isMandatory, currentVer=$cleanCurrentVersion, latest=$latest"
                                    )
                                    return@withContext AppVersionCheckResponse(
                                        ok = true,
                                        updateRequired = updateReq,
                                        isMandatory = isMandatory,
                                        latestVersion = latest,
                                        minSupportedVersion = minSupported,
                                        currentVersion = cleanCurrentVersion,
                                        currentDownloadUrl = cleanCurrentUrl,
                                        downloadUrl = downloadUrl,
                                        message = message,
                                        promptEnabled = prompt,
                                        policy = policy,
                                        checkedViaApi = true
                                    )
                                }
                            }
                        }
                    } else {
                        Log.w(TAG, "checkAppVersionApi HTTP error ${response.code}: falling back to local admin settings")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "checkAppVersionApi network failure: ${e.message}, falling back to local admin settings")
            }
        }

        // Graceful fallback to AdminSettings (synced from Firestore)
        if (fallbackSettings != null) {
            val promptEnabled = fallbackSettings.appUpdatePromptEnabled
            val updateAvailable = fallbackSettings.hasAvailableUpdate(cleanCurrentUrl, cleanCurrentVersion)
            val updateRequired = promptEnabled && updateAvailable
            val isMandatory = updateRequired && fallbackSettings.isMandatoryUpdate(cleanCurrentVersion)
            val policy = if (isMandatory) "mandatory" else if (updateRequired) "optional" else "up_to_date"

            Log.d(
                TAG,
                "checkAppVersionApi fallback used: updateReq=$updateRequired, mandatory=$isMandatory, currentVer=$cleanCurrentVersion, latest=${fallbackSettings.resolvedAppLatestVersion()}"
            )
            return@withContext AppVersionCheckResponse(
                ok = true,
                updateRequired = updateRequired,
                isMandatory = isMandatory,
                latestVersion = fallbackSettings.resolvedAppLatestVersion(),
                minSupportedVersion = fallbackSettings.resolvedMinSupportedVersion(),
                currentVersion = cleanCurrentVersion,
                currentDownloadUrl = cleanCurrentUrl,
                downloadUrl = fallbackSettings.resolvedApkDownloadUrl(),
                message = fallbackSettings.appUpdateMessage,
                promptEnabled = promptEnabled,
                policy = policy,
                checkedViaApi = false
            )
        }

        AppVersionCheckResponse(
            ok = true,
            updateRequired = false,
            isMandatory = false,
            latestVersion = cleanCurrentVersion,
            minSupportedVersion = cleanCurrentVersion,
            currentVersion = cleanCurrentVersion,
            currentDownloadUrl = cleanCurrentUrl,
            downloadUrl = AdminSettings.DEFAULT_APK_DOWNLOAD_URL,
            message = "",
            promptEnabled = false,
            policy = "up_to_date",
            checkedViaApi = false
        )
    }

    suspend fun syncWorkerVersionConfig(
        workerBaseUrl: String,
        latestVersion: String = "",
        minSupportedVersion: String = "",
        downloadUrl: String,
        forceMandatory: Boolean,
        promptEnabled: Boolean,
        message: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBaseUrl = workerBaseUrl.trim().trimEnd('/')
            if (!cleanBaseUrl.startsWith("https://")) {
                return@runCatching
            }

            val token = auth.currentUser?.getIdToken(false)?.await()?.token
                ?: throw IllegalStateException("Missing admin auth token")

            val normUrl = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(downloadUrl)
            val payload = JSONObject().apply {
                put("latest_version", AppVersionComparator.normalize(latestVersion))
                put("min_supported_version", AppVersionComparator.normalize(minSupportedVersion))
                put("apk_download_url", normUrl)
                put("download_url", normUrl)
                put("force_mandatory", forceMandatory)
                put("prompt_enabled", promptEnabled)
                put("message", message.trim())
            }.toString()

            val request = Request.Builder()
                .url("$cleanBaseUrl/v1/admin/app-version")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.w(TAG, "syncWorkerVersionConfig non-200 status ${response.code}: $respBody")
                    throw IllegalStateException("Worker HTTP ${response.code}: ${respBody.take(120)}")
                } else {
                    Log.i(TAG, "syncWorkerVersionConfig successful on worker: $cleanBaseUrl")
                }
            }
            Unit
        }
    }

    companion object {
        private const val TAG = "AppVersionRepo"
    }
}
