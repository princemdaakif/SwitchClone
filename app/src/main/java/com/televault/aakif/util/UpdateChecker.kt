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
    val draft: Boolean = false,
    val prerelease: Boolean = false,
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
    private const val ALL_RELEASES_API = "https://api.github.com/repos/princemdaakif/TeleVault/releases?per_page=15"
    private const val RELEASES_WEB_URL = "https://github.com/princemdaakif/TeleVault/releases"
    private const val ACTION_INSTALL_COMMIT = "com.televault.aakif.UPDATE_INSTALL_STATUS"
    private val VERSION_REGEX = Regex("""(\d+\.\d+(?:\.\d+)?)""")

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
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
            val currentClean = extractVersionString(BuildConfig.VERSION_NAME).ifBlank {
                BuildConfig.VERSION_NAME.trim().removePrefix("v").removePrefix("V")
            }

            val candidates = mutableListOf<GitHubReleaseResponse>()

            // 1. Fast path: check /releases/latest first
            val latestCode = fetchJson(LATEST_RELEASE_API) { body ->
                runCatching { json.decodeFromString<GitHubReleaseResponse>(body) }.getOrNull()
                    ?.takeIf { !it.draft }
                    ?.let { candidates.add(it) }
            }

            // Return immediately when /releases/latest already contains a strictly newer direct APK
            candidates.firstOrNull()?.let { rel ->
                val apkAsset = rel.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                val latestVer = extractVersionString(rel.tagName)
                    .ifBlank { extractVersionString(apkAsset?.name.orEmpty()) }
                    .ifBlank { extractVersionString(rel.name) }
                if (apkAsset != null && apkAsset.downloadUrl.isNotBlank() && isNewerVersion(latestVer, currentClean)) {
                    return@runCatching AppUpdateInfo(
                        currentVersion = currentClean,
                        latestVersion = latestVer,
                        hasUpdate = true,
                        changelog = rel.body.trim().ifBlank { "Bug fixes and performance improvements." },
                        downloadUrl = apkAsset.downloadUrl,
                        isDirectApk = true,
                        apkSizeBytes = apkAsset.size
                    )
                }
            }

            // 2. Fallback: query /releases to pick up pre-releases, un-flagged latest releases, or higher semver APKs
            val listCode = fetchJson(ALL_RELEASES_API) { body ->
                runCatching { json.decodeFromString<List<GitHubReleaseResponse>>(body) }.getOrNull()
                    ?.filter { !it.draft }
                    ?.let { candidates.addAll(it) }
            }

            if (candidates.isEmpty()) {
                when {
                    latestCode == 403 || listCode == 403 || latestCode == 429 || listCode == 429 ->
                        error("Update check rate-limited by GitHub. Please try again shortly.")
                    latestCode == 404 || listCode == 404 ->
                        error("No published updates found yet on GitHub (princemdaakif/TeleVault).")
                    latestCode in 200..299 || listCode in 200..299 ->
                        error("No releases published yet for TeleVault.")
                    else ->
                        error("Could not reach update server (HTTP ${if (latestCode > 0) latestCode else listCode}).")
                }
            }

            val parsed = candidates
                .distinctBy { it.htmlUrl.ifBlank { "${it.tagName}_${it.name}" } }
                .map { rel ->
                    val apkAsset = rel.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    val version = extractVersionString(rel.tagName)
                        .ifBlank { extractVersionString(apkAsset?.name.orEmpty()) }
                        .ifBlank { extractVersionString(rel.name) }
                        .ifBlank { rel.tagName.trim().removePrefix("v").removePrefix("V").trimEnd('-', '_') }
                    Triple(rel, apkAsset, version)
                }

            val best = parsed.maxWithOrNull { a, b ->
                val cmp = compareVersions(a.third, b.third)
                if (cmp != 0) cmp
                else {
                    val aHasApk = if (a.second != null) 1 else 0
                    val bHasApk = if (b.second != null) 1 else 0
                    aHasApk.compareTo(bHasApk)
                }
            } ?: error("No valid release information found.")

            val (release, apkAsset, latestClean) = best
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

    private fun fetchJson(url: String, onSuccess: (String) -> Unit): Int {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("Cache-Control", "no-cache")
                .header("Pragma", "no-cache")
                .header("User-Agent", "TeleVault-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val text = resp.body?.string().orEmpty()
                    if (text.isNotBlank()) onSuccess(text)
                }
                resp.code
            }
        }.getOrDefault(-1)
    }

    internal fun extractVersionString(raw: String): String {
        if (raw.isBlank()) return ""
        return VERSION_REGEX.find(raw)?.groupValues?.getOrNull(1).orEmpty()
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
                val buffer = ByteArray(256 * 1024)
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

    internal fun compareVersions(candidate: String, current: String): Int {
        if (candidate.isBlank() && current.isBlank()) return 0
        if (candidate.isBlank()) return -1
        if (current.isBlank()) return 1
        val a = candidate.split('.', '-', '_').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.', '-', '_').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    internal fun isNewerVersion(candidate: String, current: String): Boolean {
        if (candidate.isBlank() || candidate == current) return false
        return compareVersions(candidate, current) > 0
    }
}
