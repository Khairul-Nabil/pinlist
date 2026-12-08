package com.pinlist.app.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.pinlist.app.BuildConfig
import com.pinlist.app.MainActivity
import com.pinlist.app.R
import com.pinlist.app.notification.NotificationConstants
import com.pinlist.app.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progressPercent: Int) : UpdateState
    data class ReadyToInstall(val info: UpdateInfo, val apkFile: File) : UpdateState
    data class Error(val message: String, val info: UpdateInfo? = null) : UpdateState
}

class AppUpdater(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    @Volatile
    private var lastCheckedAtMs: Long = 0L

    @Volatile
    private var lastNotifiedVersionCode: Int = -1

    fun checkForUpdatesAsync(force: Boolean = false) {
        scope.launch {
            checkForUpdates(force)
        }
    }

    suspend fun checkForUpdates(force: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - lastCheckedAtMs < 15 * 60_000L) {
            return@withContext (_updateState.value as? UpdateState.Available)?.info
        }
        val currentState = _updateState.value
        if (currentState is UpdateState.Downloading || currentState is UpdateState.ReadyToInstall) {
            return@withContext null
        }

        if (force) {
            _updateState.value = UpdateState.Checking
        }

        return@withContext try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_API)
                .addHeader("Accept", "application/vnd.github+json")
                .addHeader("User-Agent", "PinList-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                lastCheckedAtMs = now
                if (response.code == 404) {
                    if (force) _updateState.value = UpdateState.UpToDate
                    return@withContext null
                }
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    if (force) {
                        _updateState.value = UpdateState.Error("Update check failed (${response.code})")
                    }
                    return@withContext null
                }

                val json = JSONObject(raw)
                val tagName = json.optString("tag_name").trim()
                val remoteVersionName = tagName.removePrefix("v").ifBlank { json.optString("name").trim() }
                val body = json.optString("body")
                val parsedCode = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
                    .find(body)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()

                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            break
                        }
                    }
                }

                if (apkUrl.isNullOrBlank()) {
                    if (force) _updateState.value = UpdateState.UpToDate
                    return@withContext null
                }

                val isNewer = if (parsedCode != null) {
                    parsedCode > BuildConfig.VERSION_CODE
                } else {
                    isNewerSemver(remoteVersionName, BuildConfig.VERSION_NAME)
                }

                if (!isNewer) {
                    _updateState.value = if (force) UpdateState.UpToDate else UpdateState.Idle
                    return@withContext null
                }

                val info = UpdateInfo(
                    versionCode = parsedCode ?: (BuildConfig.VERSION_CODE + 1),
                    versionName = remoteVersionName.ifBlank { "latest" },
                    apkUrl = apkUrl,
                    notes = body.lineSequence()
                        .filterNot { it.contains("versionCode", ignoreCase = true) }
                        .joinToString("\n")
                        .trim(),
                )

                _updateState.value = UpdateState.Available(info)
                if (lastNotifiedVersionCode != info.versionCode) {
                    lastNotifiedVersionCode = info.versionCode
                    postUpdateNotification(info)
                }
                info
            }
        } catch (ex: Exception) {
            if (force) {
                _updateState.value = UpdateState.Error(ex.message ?: "Update check failed")
            }
            null
        }
    }

    suspend fun downloadUpdate(info: UpdateInfo): File? = withContext(Dispatchers.IO) {
        _updateState.value = UpdateState.Downloading(info, 0)
        return@withContext try {
            val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "pinlist-update.apk")
            val tempFile = File(updatesDir, "pinlist-update.apk.part")

            val request = Request.Builder()
                .url(info.apkUrl)
                .addHeader("User-Agent", "PinList-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Download failed (${response.code})")
                }
                val body = response.body ?: throw IllegalStateException("Empty APK response")
                val totalBytes = body.contentLength()

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastPct = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _updateState.value = UpdateState.Downloading(info, pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (apkFile.exists()) apkFile.delete()
            if (!tempFile.renameTo(apkFile)) {
                tempFile.copyTo(apkFile, overwrite = true)
                tempFile.delete()
            }

            cancelUpdateNotification()
            _updateState.value = UpdateState.ReadyToInstall(info, apkFile)
            apkFile
        } catch (ex: Exception) {
            _updateState.value = UpdateState.Error(
                message = ex.message ?: "Download failed",
                info = info,
            )
            null
        }
    }

    fun buildInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun postUpdateNotification(info: UpdateInfo) {
        if (!NotificationHelper.hasNotificationPermission(appContext)) return
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return

        if (manager.getNotificationChannel(NotificationConstants.UPDATE_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                NotificationConstants.UPDATE_CHANNEL_ID,
                "App Updates",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Notifies when a new PinList APK update is available"
            }
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            appContext,
            1003,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_UPDATE, true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(appContext, NotificationConstants.UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pin_notification)
            .setContentTitle("PinList v${info.versionName} update available")
            .setContentText("Tap to open PinList and download update")
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(NotificationConstants.UPDATE_NOTIFICATION_ID, notification)
    }

    private fun cancelUpdateNotification() {
        val manager = appContext.getSystemService(NotificationManager::class.java)
        manager?.cancel(NotificationConstants.UPDATE_NOTIFICATION_ID)
    }

    private fun isNewerSemver(remote: String, local: String): Boolean {
        val rParts = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    companion object {
        const val EXTRA_OPEN_UPDATE = "extra_open_update"
        private const val LATEST_RELEASE_API =
            "https://api.github.com/repos/Khairul-Nabil/pinlist/releases/latest"
    }
}
