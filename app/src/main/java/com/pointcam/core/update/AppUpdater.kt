package com.pointcam.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.pointcam.BuildConfig
import com.pointcam.core.datastore.SettingsDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val version: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data class UpToDate(val currentVersion: String) : UpdateStatus
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateStatus
    data class Downloading(val release: ReleaseInfo, val progressPercent: Int) : UpdateStatus
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateStatus
    data class Error(val message: String) : UpdateStatus
}

class AppUpdater(
    private val context: Context,
    private val settingsDataStore: SettingsDataStore
) {
    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    suspend fun checkForUpdates(): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        _status.value = UpdateStatus.Checking
        try {
            val apiUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "PointCamAndroid/${BuildConfig.VERSION_NAME}")
            }

            val code = conn.responseCode
            if (code == 404) {
                settingsDataStore.updateLastUpdateCheckMillis(System.currentTimeMillis())
                _status.value = UpdateStatus.UpToDate(BuildConfig.VERSION_NAME)
                return@withContext Result.success(null)
            }
            if (code !in 200..299) {
                val msg = "GitHub check failed (HTTP $code)"
                _status.value = UpdateStatus.Error(msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name").trim().removePrefix("v").removePrefix("V")
            val releaseName = json.optString("name").ifBlank { "v$tagName" }
            val releaseNotes = json.optString("body").ifBlank { "Bug fixes and improvements." }
            val htmlUrl = json.optString("html_url")

            var apkUrl: String? = null
            var apkName: String? = null
            var apkSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        apkName = name
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            settingsDataStore.updateLastUpdateCheckMillis(System.currentTimeMillis())

            if (tagName.isNotBlank() && isNewerVersion(tagName, BuildConfig.VERSION_NAME)) {
                val release = ReleaseInfo(
                    version = tagName,
                    title = releaseName,
                    releaseNotes = releaseNotes,
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkName,
                    apkSizeBytes = apkSize,
                    htmlUrl = htmlUrl
                )
                _status.value = UpdateStatus.UpdateAvailable(release)
                Result.success(release)
            } else {
                _status.value = UpdateStatus.UpToDate(BuildConfig.VERSION_NAME)
                Result.success(null)
            }
        } catch (t: Throwable) {
            val msg = t.message ?: "Unable to check for updates"
            _status.value = UpdateStatus.Error(msg)
            Result.failure(t)
        }
    }

    suspend fun downloadAndInstall(release: ReleaseInfo): Result<File> = withContext(Dispatchers.IO) {
        val urlStr = release.apkDownloadUrl
        if (urlStr.isNullOrBlank()) {
            val msg = "No APK asset attached to release v${release.version}"
            _status.value = UpdateStatus.Error(msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        _status.value = UpdateStatus.Downloading(release, 0)
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { old ->
                if (old.name.endsWith(".apk")) runCatching { old.delete() }
            }
            val targetApk = File(updatesDir, release.apkFileName ?: "PointCam-${release.version}.apk")

            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PointCamAndroid/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode !in 200..299) {
                val msg = "Download failed (HTTP ${conn.responseCode})"
                _status.value = UpdateStatus.Error(msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val totalBytes = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSizeBytes
            var downloaded = 0L
            conn.inputStream.use { input ->
                targetApk.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            _status.value = UpdateStatus.Downloading(release, pct)
                        }
                    }
                    out.flush()
                }
            }

            _status.value = UpdateStatus.ReadyToInstall(release, targetApk)
            withContext(Dispatchers.Main) {
                installApk(targetApk)
            }
            Result.success(targetApk)
        } catch (t: Throwable) {
            val msg = t.message ?: "Download failed"
            _status.value = UpdateStatus.Error(msg)
            Result.failure(t)
        }
    }

    fun installApk(apkFile: File) {
        if (!apkFile.exists()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }

    companion object {
        fun isNewerVersion(remote: String, local: String): Boolean {
            val rParts = remote.split(".", "-", "_").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
            val lParts = local.split(".", "-", "_").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
            val maxLen = maxOf(rParts.size, lParts.size)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (r > l) return true
                if (r < l) return false
            }
            return false
        }
    }
}
