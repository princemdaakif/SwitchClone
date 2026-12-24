package com.televault.aakif.util

import com.televault.aakif.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Serializable
private data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = ""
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
    val downloadUrl: String
)

object UpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/princemdaakif/TeleVault/releases/latest"
    private const val RELEASES_WEB_URL = "https://github.com/princemdaakif/TeleVault/releases/latest"

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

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
                val apkUrl = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }?.downloadUrl
                    ?: release.htmlUrl.ifBlank { RELEASES_WEB_URL }
                AppUpdateInfo(
                    currentVersion = currentClean,
                    latestVersion = latestClean.ifBlank { currentClean },
                    hasUpdate = isNewerVersion(latestClean, currentClean),
                    changelog = release.body.trim().ifBlank { "Bug fixes and performance improvements." },
                    downloadUrl = apkUrl
                )
            }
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
