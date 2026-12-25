package com.televault.aakif.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.televault.aakif.BuildConfig
import com.televault.aakif.system.UpdateInstallReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

@Serializable
private data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val size: Long = 0L
)

@Serializable
private data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val hasUpdate: Boolean,
    val changelog: String,
    val downloadUrl: String,
    val isDirectApk: Boolean = false,
    val apkSizeBytes: Long = 0L
)

sealed class ApkInstallState {
    data object Idle : ApkInstallState()
    data class Downloading(val percent: Int, val downloadedBytes: Long, val totalBytes: Long) : ApkInstallState()
    data object Installing : ApkInstallState()
    data object AwaitingConfirmation : ApkInstallState()
    data object Installed : ApkInstallState()
    data class Error(val message: String) : ApkInstallState()
}

object UpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/princemdaakif/TeleVault/releases/latest"
    private const val RELEASES_WEB_URL = "https://github.com/princemdaakif/TeleVault/releases/latest"
    private const val ACTION_INSTALL_COMMIT = "com.televault.aakif.UPDATE_INSTALL_STATUS"

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    private val _installState = MutableStateFlow<ApkInstallState>(ApkInstallState.Idle)
    val installState: StateFlow<ApkInstallState> = _installState.asStateFlow()

    fun emitInstallState(state: ApkInstallState) {
        _installState.value = state
    }

    fun resetInstallState() {
        _installState.value = ApkInstallState.Idle
    }

    suspend fun checkForUpdates(): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TeleVault-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("No release update found (HTTP ${resp.code})")
                }
                val text = resp.body?.string().orEmpty()
                val release = json.decodeFromString<GitHubReleaseResponse>(text)
                val latestClean = release.tagName.trim().removePrefix("v").removePrefix("V")
                val currentClean = BuildConfig.VERSION_NAME.trim().removePrefix("v").removePrefix("V")
                val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                val apkUrl = apkAsset?.downloadUrl ?: release.htmlUrl.ifBlank { RELEASES_WEB_URL }
                AppUpdateInfo(
                    currentVersion = currentClean,
                    latestVersion = latestClean.ifBlank { currentClean },
                    hasUpdate = isNewerVersion(latestClean, currentClean),
                    changelog = release.body.trim().ifBlank { "Bug fixes and performance improvements." },
                    downloadUrl = apkUrl,
                    isDirectApk = apkAsset != null && apkAsset.downloadUrl.isNotBlank(),
                    apkSizeBytes = apkAsset?.size ?: 0L
                )
            }
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
        }
    }

    /**
     * Downloads the release APK into app cache with real 0–100% progress updates.
     */
    suspend fun downloadUpdateApk(
        context: Context,
        update: AppUpdateInfo
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(update.isDirectApk && update.downloadUrl.startsWith("https://")) {
                "No direct HTTPS APK asset attached to v${update.latestVersion}."
            }
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }
            val outFile = File(updatesDir, "TeleVault-v${update.latestVersion}.apk")

            _installState.value = ApkInstallState.Downloading(0, 0L, update.apkSizeBytes)
            val req = Request.Builder()
                .url(update.downloadUrl)
                .header("User-Agent", "TeleVault-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Failed to download update (HTTP ${resp.code})")
                }
                val body = resp.body ?: error("Empty update download response")
                val total = body.contentLength().takeIf { it > 0L } ?: update.apkSizeBytes
                var downloaded = 0L
                var lastPct = -1
                val buffer = ByteArray(64 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                            if (pct != lastPct) {
                                lastPct = pct
                                _installState.value = ApkInstallState.Downloading(pct, downloaded, total)
                            }
                        }
                        output.flush()
                    }
                }
                if (outFile.length() < 100_000L) {
                    error("Downloaded update file is incomplete.")
                }
                outFile
            }
        }.onFailure { err ->
            _installState.value = ApkInstallState.Error(err.message ?: "Update download failed.")
        }
    }

    /**
     * Installs an APK in-place using Android's [PackageInstaller.Session] API without uninstalling
     * the existing app. On Android 12+ (API 31+), requests silent update (`USER_ACTION_NOT_REQUIRED`)
     * when the app is its own update owner with a matching signing certificate and higher versionCode.
     */
    suspend fun installApkSilentlyInPlace(
        context: Context,
        apkFile: File
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(apkFile.exists() && apkFile.length() > 0L) { "Update APK file not found." }
            if (!canInstallPackages(context)) {
                _installState.value = ApkInstallState.Error(
                    "Allow 'Install unknown apps' for TeleVault in Settings, then tap Update Now."
                )
                openInstallUnknownAppsSettings(context)
                return@runCatching
            }

            _installState.value = ApkInstallState.Installing
            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    setRequestUpdateOwnership(true)
                }
            }

            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)
            try {
                FileInputStream(apkFile).use { input ->
                    session.openWrite("televault_update.apk", 0L, apkFile.length()).use { out ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                        session.fsync(out)
                    }
                }
                val callbackIntent = Intent(context, UpdateInstallReceiver::class.java).apply {
                    action = ACTION_INSTALL_COMMIT
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    callbackIntent,
                    flags
                )
                session.commit(pendingIntent.intentSender)
            } catch (t: Throwable) {
                runCatching { session.abandon() }
                throw t
            }
        }.onFailure { err ->
            _installState.value = ApkInstallState.Error(err.message ?: "Unable to start in-place update.")
        }
    }

    /**
     * Copies a user-selected APK content URI into cache and installs it in-place without uninstalling.
     */
    suspend fun installLocalApkUri(
        context: Context,
        uri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val dest = File(updatesDir, "TeleVault-local-update.apk")
            _installState.value = ApkInstallState.Downloading(50, 0L, 0L)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: error("Unable to read selected APK file.")
            installApkSilentlyInPlace(context, dest).getOrThrow()
        }.onFailure { err ->
            _installState.value = ApkInstallState.Error(err.message ?: "Unable to install selected APK.")
        }
    }

    internal fun isNewerVersion(candidate: String, current: String): Boolean {
        if (candidate.isBlank() || candidate == current) return false
        val a = candidate.split('.', '-', '_').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.', '-', '_').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return false
    }
}
