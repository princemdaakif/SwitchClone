package com.example.backup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

@Serializable
data class TelegramCapabilitiesResponse(
    val ok: Boolean = true,
    val apiMode: String = "hosted_bot_api",
    val uploadLimitBytes: Long = BackupCryptoEngine.BOT_API_HOSTED_UPLOAD_LIMIT,
    val downloadLimitBytes: Long = BackupCryptoEngine.BOT_API_HOSTED_DOWNLOAD_LIMIT,
    val recommendedChunkBytes: Long = BackupCryptoEngine.DEFAULT_MAX_PART_BYTES
)

@Serializable
data class TelegramLinkStartResponse(
    val linkCode: String,
    val botUsername: String,
    val deepLinkUrl: String,
    val expiresInSec: Int = 300
)

@Serializable
data class TelegramLinkStatusResponse(
    val linked: Boolean,
    val sessionToken: String = "",
    val chatLabel: String = "",
    val chatIdMasked: String = "",
    val botUsername: String = ""
)

@Serializable
data class TelegramUploadPartResponse(
    val ok: Boolean,
    val fileId: String = "",
    val messageId: Long = 0L,
    val fileSize: Long = 0L,
    val error: String = ""
)

@Serializable
data class TelegramRemoteBackupSummary(
    val backupId: String,
    val originalFileName: String = "",
    val createdAtMillis: Long,
    val deviceName: String,
    val backupMode: String,
    val totalEncryptedBytes: Long,
    val plainArchiveSizeBytes: Long = 0L,
    val itemCount: Int,
    val categories: List<String> = emptyList(),
    val manifestFileId: String = "",
    val manifestMessageId: Long = 0L,
    val parts: List<CloudPartDescriptor> = emptyList(),
    val plainArchiveSha256: String = "",
    val encryptedManifestBase64: String = "",
    val verificationStatus: String = "VERIFIED"
)

@Serializable
private data class TelegramListBackupsResponse(
    val ok: Boolean = true,
    val backups: List<TelegramRemoteBackupSummary> = emptyList()
)

@Serializable
private data class RegisterBackupMetadataPayload(
    val backupId: String,
    val originalFileName: String,
    val createdAtMillis: Long,
    val deviceName: String,
    val backupMode: String,
    val totalEncryptedBytes: Long,
    val plainArchiveSizeBytes: Long,
    val itemCount: Int,
    val categories: List<String>,
    val manifestFileId: String,
    val manifestMessageId: Long,
    val parts: List<CloudPartDescriptor>,
    val plainArchiveSha256: String,
    val encryptedManifestBase64: String,
    val verificationStatus: String
)

/**
 * Communicates over HTTPS with the Telegram Bot Relay backend.
 * Zero Telegram bot tokens are embedded in the APK; the backend queries actual Telegram
 * API limits and streams multipart documents safely.
 */
class TelegramCloudClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(300, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun validateBackendUrl(rawUrl: String): Result<String> = runCatching {
        val trimmed = rawUrl.trim().trimEnd('/')
        require(trimmed.isNotBlank()) { "Enter your Telegram Backup Backend URL first" }
        val uri = URI(trimmed)
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        require(host.isNotBlank()) { "Invalid backend URL host" }
        val isLocalDev = scheme == "http" && (host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2")
        require(scheme == "https" || isLocalDev) {
            "Backend URL must use HTTPS (or localhost/10.0.2.2 for local testing)"
        }
        trimmed
    }

    suspend fun fetchCapabilities(backendBaseUrl: String): Result<TelegramCapabilitiesResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                val req = Request.Builder().url("$base/api/telegram/capabilities").get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use TelegramCapabilitiesResponse()
                    val text = resp.body?.string().orEmpty()
                    runCatching { json.decodeFromString<TelegramCapabilitiesResponse>(text) }
                        .getOrDefault(TelegramCapabilitiesResponse())
                }
            }
        }

    suspend fun startBotLinking(backendBaseUrl: String, deviceName: String): Result<TelegramLinkStartResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                val bodyJson = """{"deviceName":${json.encodeToString(deviceName)}}"""
                val req = Request.Builder()
                    .url("$base/api/telegram/link/start")
                    .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Link start failed (${resp.code}): ${body.take(180)}")
                    }
                    json.decodeFromString<TelegramLinkStartResponse>(body)
                }
            }
        }

    suspend fun pollLinkStatus(backendBaseUrl: String, linkCode: String): Result<TelegramLinkStatusResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                val req = Request.Builder()
                    .url("$base/api/telegram/link/status?code=${java.net.URLEncoder.encode(linkCode, "UTF-8")}")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Status check failed (${resp.code}): ${body.take(180)}")
                    }
                    json.decodeFromString<TelegramLinkStatusResponse>(body)
                }
            }
        }

    suspend fun unlinkAccount(backendBaseUrl: String, sessionToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                val req = Request.Builder()
                    .url("$base/api/telegram/unlink")
                    .header("Authorization", "Bearer $sessionToken")
                    .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 404) {
                        error("Unlink failed (${resp.code})")
                    }
                }
            }
        }

    suspend fun uploadEncryptedFileWithRetry(
        backendBaseUrl: String,
        sessionToken: String,
        file: File,
        caption: String,
        maxAttempts: Int = 4,
        shouldPauseOrCancel: () -> Pair<Boolean, Boolean>,
        onBytesSent: (Long, Long) -> Unit
    ): Result<TelegramUploadPartResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBackendUrl(backendBaseUrl).getOrThrow()
            var lastError: Throwable? = null

            for (attempt in 1..maxAttempts) {
                while (true) {
                    val (paused, cancelled) = shouldPauseOrCancel()
                    if (cancelled) error("Upload cancelled by user")
                    if (!paused) break
                    delay(350)
                }

                try {
                    val fileBody = ProgressFileRequestBody(file, "application/octet-stream") { written, total ->
                        onBytesSent(written, total)
                    }
                    val multipart = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("caption", caption.take(1024))
                        .addFormDataPart("document", file.name, fileBody)
                        .build()

                    val req = Request.Builder()
                        .url("$base/api/telegram/upload")
                        .header("Authorization", "Bearer $sessionToken")
                        .post(multipart)
                        .build()

                    client.newCall(req).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            throw IOException("HTTP ${resp.code}: ${text.take(180)}")
                        }
                        val parsed = json.decodeFromString<TelegramUploadPartResponse>(text)
                        if (!parsed.ok || parsed.fileId.isBlank()) {
                            throw IOException(parsed.error.ifBlank { "Telegram relay returned empty file_id" })
                        }
                        return@runCatching parsed
                    }
                } catch (e: Throwable) {
                    lastError = e
                    val (_, cancelled) = shouldPauseOrCancel()
                    if (cancelled) throw e
                    if (attempt < maxAttempts) {
                        delay(1500L * attempt)
                    }
                }
            }
            throw (lastError ?: IOException("Upload failed after $maxAttempts attempts"))
        }
    }

    suspend fun registerCloudBackupRun(
        backendBaseUrl: String,
        sessionToken: String,
        manifest: CloudBackupManifest,
        deviceName: String,
        encryptedManifestBase64: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBackendUrl(backendBaseUrl).getOrThrow()
            val payload = RegisterBackupMetadataPayload(
                backupId = manifest.backupId,
                originalFileName = manifest.originalFileName,
                createdAtMillis = manifest.createdAtMillis,
                deviceName = deviceName,
                backupMode = manifest.backupMode,
                totalEncryptedBytes = manifest.totalEncryptedBytes,
                plainArchiveSizeBytes = manifest.plainArchiveSizeBytes,
                itemCount = manifest.itemCount,
                categories = manifest.categoriesIncluded,
                manifestFileId = manifest.manifestTelegramFileId,
                manifestMessageId = manifest.manifestTelegramMessageId,
                parts = manifest.parts,
                plainArchiveSha256 = manifest.plainArchiveSha256,
                encryptedManifestBase64 = encryptedManifestBase64,
                verificationStatus = "VERIFIED"
            )
            val req = Request.Builder()
                .url("$base/api/telegram/backups")
                .header("Authorization", "Bearer $sessionToken")
                .post(json.encodeToString(payload).toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Failed to register cloud backup index (${resp.code})")
                }
            }
        }
    }

    suspend fun fetchRemoteBackups(
        backendBaseUrl: String,
        sessionToken: String
    ): Result<List<TelegramRemoteBackupSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBackendUrl(backendBaseUrl).getOrThrow()
            val req = Request.Builder()
                .url("$base/api/telegram/backups")
                .header("Authorization", "Bearer $sessionToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Failed to fetch cloud backups (${resp.code}): ${text.take(180)}")
                }
                json.decodeFromString<TelegramListBackupsResponse>(text).backups
            }
        }
    }

    suspend fun downloadFileByIdWithRetry(
        backendBaseUrl: String,
        sessionToken: String,
        fileId: String,
        outFile: File,
        expectedSha256: String? = null,
        maxAttempts: Int = 4,
        shouldPauseOrCancel: () -> Pair<Boolean, Boolean> = { false to false },
        onBytesRead: (Long, Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBackendUrl(backendBaseUrl).getOrThrow()
            outFile.parentFile?.mkdirs()

            // Reuse already-downloaded verified part on disk if resuming an interrupted restore
            if (outFile.exists() && !expectedSha256.isNullOrBlank()) {
                val existingSha = com.example.util.Formatters.sha256(outFile)
                if (existingSha.equals(expectedSha256, ignoreCase = true)) {
                    onBytesRead(outFile.length(), outFile.length())
                    return@runCatching outFile
                }
            }

            val partialFile = File(outFile.parentFile, "${outFile.name}.downloading")
            var lastError: Throwable? = null

            for (attempt in 1..maxAttempts) {
                while (true) {
                    val (paused, cancelled) = shouldPauseOrCancel()
                    if (cancelled) error("Download cancelled by user")
                    if (!paused) break
                    delay(350)
                }

                try {
                    val existingBytes = if (partialFile.exists()) partialFile.length() else 0L
                    val encodedId = java.net.URLEncoder.encode(fileId, "UTF-8")
                    val reqBuilder = Request.Builder()
                        .url("$base/api/telegram/download?fileId=$encodedId")
                        .header("Authorization", "Bearer $sessionToken")
                        .get()
                    if (existingBytes > 0L) {
                        reqBuilder.header("Range", "bytes=$existingBytes-")
                    }

                    client.newCall(reqBuilder.build()).execute().use { resp ->
                        if (!resp.isSuccessful && resp.code != 206) {
                            if (resp.code == 416) {
                                partialFile.delete()
                            }
                            throw IOException("Download failed (${resp.code})")
                        }
                        val body = resp.body ?: throw IOException("Empty download body")
                        val isResumed = resp.code == 206 && existingBytes > 0L
                        val startOffset = if (isResumed) existingBytes else 0L
                        val total = startOffset + body.contentLength().coerceAtLeast(0L)
                        val buffer = ByteArray(64 * 1024)
                        var copied = startOffset

                        body.byteStream().use { input ->
                            FileOutputStream(partialFile, isResumed).use { fos ->
                                var n = input.read(buffer)
                                while (n != -1) {
                                    while (true) {
                                        val (paused, cancelled) = shouldPauseOrCancel()
                                        if (cancelled) error("Download cancelled by user")
                                        if (!paused) break
                                        delay(250)
                                    }
                                    fos.write(buffer, 0, n)
                                    copied += n
                                    onBytesRead(copied, total)
                                    n = input.read(buffer)
                                }
                            }
                        }
                    }

                    if (!expectedSha256.isNullOrBlank()) {
                        val actual = com.example.util.Formatters.sha256(partialFile)
                        if (!actual.equals(expectedSha256, ignoreCase = true)) {
                            partialFile.delete()
                            throw IOException("Part integrity SHA-256 mismatch")
                        }
                    }
                    if (outFile.exists()) outFile.delete()
                    partialFile.renameTo(outFile)
                    return@runCatching outFile
                } catch (e: Throwable) {
                    lastError = e
                    val (_, cancelled) = shouldPauseOrCancel()
                    if (cancelled) throw e
                    if (attempt < maxAttempts) delay(1500L * attempt)
                }
            }
            throw (lastError ?: IOException("Download failed"))
        }
    }

    suspend fun deleteCloudBackup(
        backendBaseUrl: String,
        sessionToken: String,
        backupId: String,
        messageIds: List<Long>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBackendUrl(backendBaseUrl).getOrThrow()
            val payload = """{"backupId":${json.encodeToString(backupId)},"messageIds":${json.encodeToString(messageIds)}}"""
            val req = Request.Builder()
                .url("$base/api/telegram/backups/delete")
                .header("Authorization", "Bearer $sessionToken")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Cloud delete failed (${resp.code})")
                }
            }
        }
    }
}

private class ProgressFileRequestBody(
    private val file: File,
    private val contentType: String,
    private val onProgress: (Long, Long) -> Unit
) : RequestBody() {
    override fun contentType() = contentType.toMediaType()
    override fun contentLength(): Long = file.length()

    override fun writeTo(sink: BufferedSink) {
        val total = file.length()
        val buffer = ByteArray(64 * 1024)
        var uploaded = 0L
        file.inputStream().use { input ->
            var read = input.read(buffer)
            while (read != -1) {
                sink.write(buffer, 0, read)
                uploaded += read
                onProgress(uploaded, total)
                read = input.read(buffer)
            }
        }
    }
}
