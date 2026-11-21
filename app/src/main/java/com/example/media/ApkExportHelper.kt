package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Zero-permission APK exporter that supports saving via SAF/MediaStore or sharing the currently
 * installed signed APK (containing all latest modifications) via FileProvider.
 */
object ApkExportHelper {

    const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun fileProviderAuthority(packageName: String = BuildConfig.APPLICATION_ID): String =
        "${packageName}.fileprovider"

    fun resolveExportedApkFileName(versionName: String): String {
        val cleanVersion = versionName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "1.0" }
        return "VYORA_v${cleanVersion}.apk"
    }

    fun defaultApkFileName(versionName: String = BuildConfig.VERSION_NAME): String =
        resolveExportedApkFileName(versionName)

    private fun resolveSourceApk(context: Context): File {
        val appCtx = context.applicationContext
        val sourcePath = appCtx.applicationInfo.publicSourceDir
            ?.takeIf { it.isNotBlank() }
            ?: appCtx.applicationInfo.sourceDir
        val sourceApk = File(sourcePath)
        require(sourceApk.exists() && sourceApk.length() > 1024L) {
            "APK source binary is unavailable on this device"
        }
        return sourceApk
    }

    private fun resolveVersionName(context: Context): String {
        val appCtx = context.applicationContext
        return runCatching {
            appCtx.packageManager.getPackageInfo(appCtx.packageName, 0).versionName.orEmpty()
        }.getOrDefault(BuildConfig.VERSION_NAME)
    }

    suspend fun copyInstalledApkToUri(context: Context, destUri: Uri): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val sourceApk = resolveSourceApk(appCtx)
                var copiedBytes = 0L
                val out = appCtx.contentResolver.openOutputStream(destUri)
                    ?: error("Unable to open destination file")
                out.use { output ->
                    FileInputStream(sourceApk).use { input ->
                        copiedBytes = input.copyTo(output)
                        output.flush()
                    }
                }
                copiedBytes
            }
        }

    suspend fun createShareApkIntent(context: Context): Result<Intent> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val sourceApk = resolveSourceApk(appCtx)
                val fileName = resolveExportedApkFileName(resolveVersionName(appCtx))
                val exportDir = File(appCtx.cacheDir, "exports").apply { mkdirs() }
                val exportedFile = File(exportDir, fileName)
                FileInputStream(sourceApk).use { input ->
                    FileOutputStream(exportedFile).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
                val contentUri = FileProvider.getUriForFile(
                    appCtx,
                    fileProviderAuthority(BuildConfig.APPLICATION_ID),
                    exportedFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = APK_MIME_TYPE
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(Intent.EXTRA_SUBJECT, fileName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                Intent.createChooser(shareIntent, fileName).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }

    suspend fun exportAndShareCurrentApk(context: Context): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val sourceApk = resolveSourceApk(appCtx)
                val fileName = resolveExportedApkFileName(resolveVersionName(appCtx))

                val exportDir = File(appCtx.cacheDir, "exports").apply { mkdirs() }
                val exportedFile = File(exportDir, fileName)
                FileInputStream(sourceApk).use { input ->
                    FileOutputStream(exportedFile).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                            put(MediaStore.Downloads.MIME_TYPE, APK_MIME_TYPE)
                            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/VYORA")
                            put(MediaStore.Downloads.IS_PENDING, 1)
                        }
                        val resolver = appCtx.contentResolver
                        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        if (uri != null) {
                            resolver.openOutputStream(uri)?.use { out ->
                                FileInputStream(exportedFile).use { input -> input.copyTo(out) }
                            }
                            values.clear()
                            values.put(MediaStore.Downloads.IS_PENDING, 0)
                            resolver.update(uri, values, null, null)
                        }
                    }
                }

                val contentUri = FileProvider.getUriForFile(
                    appCtx,
                    fileProviderAuthority(BuildConfig.APPLICATION_ID),
                    exportedFile
                )

                withContext(Dispatchers.Main) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = APK_MIME_TYPE
                        putExtra(Intent.EXTRA_STREAM, contentUri)
                        putExtra(Intent.EXTRA_SUBJECT, fileName)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooser = Intent.createChooser(shareIntent, fileName).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(chooser)
                }

                fileName
            }
        }
}
