package com.televault.aakif.backup

import kotlinx.coroutines.CompletableDeferred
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
data class TelegramCapabilitiesResponse(
    val ok: Boolean = true,
    val apiMode: String = "mtproto_saved_messages",
    val storageTarget: String = "Saved Messages (me)",
    val serverHasApiCredentials: Boolean = true,
    val uploadLimitBytes: Long = 2000L * 1024L * 1024L,
    val downloadLimitBytes: Long = 2000L * 1024L * 1024L,
    val recommendedChunkBytes: Long = 64L * 1024L * 1024L
)

@Serializable
data class TelegramMtprotoSendCodeResponse(
    val ok: Boolean = false,
    val authAttemptId: String = "",
    val phoneMasked: String = "",
    val codeDeliveryType: String = "Telegram App / SMS",
    val expiresInSec: Int = 300,
    val error: String = ""
)

@Serializable
data class TelegramMtprotoVerifyResponse(
    val ok: Boolean = false,
    val authenticated: Boolean = false,
    val requires2fa: Boolean = false,
    val authAttemptId: String = "",
    val passwordHint: String = "",
    val sessionToken: String = "",
    val userId: String = "",
    val phoneMasked: String = "",
    val accountLabel: String = "",
    val username: String = "",
    val storagePeer: String = "Saved Messages",
    val error: String = ""
)

@Serializable
data class TelegramUploadPartResponse(
    val ok: Boolean,
    val fileId: String = "",
    val messageId: Long = 0L,
    val fileSize: Long = 0L,
    val peer: String = "Saved Messages",
    val error: String = ""
)

@Serializable
data class SavedMessagesSearchMessage(
    val messageId: Long = 0L,
    val fileId: String = "",
    val fileName: String = "",
    val fileSize: Long = 0L,
    val caption: String = "",
    val backupId: String = "",
    val category: String = "",
    val originalFileName: String = "",
    val partNumber: Int = 0,
    val totalParts: Int = 0,
    val backupDate: String = "",
    val sha256Checksum: String = "",
    val deviceId: String = ""
)

@Serializable
data class SavedMessagesSearchResponse(
    val ok: Boolean = true,
    val peer: String = "Saved Messages",
    val backupId: String = "",
    val category: String = "",
    val totalMatched: Int = 0,
    val messages: List<SavedMessagesSearchMessage> = emptyList()
)

@Serializable
data class TelegramRemoteBackupSummary(
    val backupId: String,
    val originalFileName: String = "",
    val libraryCategoryId: String = SavedMessagesLibraryCategory.FULL_DEVICE_BACKUP.id,
    val libraryCategories: List<String> = listOf(
        SavedMessagesLibraryCategory.TELEVAULT_BACKUPS.id,
        SavedMessagesLibraryCategory.FULL_DEVICE_BACKUP.id
    ),
    val deviceId: String = "",
    val backupDateUtc: String = "",
    val storagePeer: String = "Saved Messages",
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
    val peer: String = "Saved Messages",
    val backups: List<TelegramRemoteBackupSummary> = emptyList()
)

@Serializable
private data class RegisterBackupMetadataPayload(
    val backupId: String,
    val originalFileName: String,
    val libraryCategoryId: String,
    val libraryCategories: List<String>,
    val deviceId: String,
    val backupDateUtc: String,
    val storagePeer: String,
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

@Serializable
private data class SendCodePayload(
    val phoneNumber: String,
    val deviceName: String,
    val apiId: Int = 0,
    val apiHash: String = ""
)

/**
 * Official Telegram MTProto user authentication & Saved Messages backup client.
 * - Authenticates the user's own Telegram account via Phone Number -> OTP -> 2FA password.
 * - Never persists or logs OTP codes or Telegram 2FA passwords (wipes CharArray buffers immediately).
 * - Uploads all encrypted backup parts directly to the user's personal "Saved Messages".
 * - Searches Saved Messages by BACKUP_ID to locate, verify, download, and merge multipart files.
 */
class TelegramCloudClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val circuitBreaker = TelegramCircuitBreakerRegistry.shared

    private val inFlightRemoteBackups =
        ConcurrentHashMap<String, CompletableDeferred<Result<List<TelegramRemoteBackupSummary>>>>()
    private val inFlightSavedSearch =
        ConcurrentHashMap<String, CompletableDeferred<Result<SavedMessagesSearchResponse>>>()

    fun isDirectOnDeviceMode(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        return trimmed.isBlank() ||
            trimmed.equals(DirectTelegramMtprotoManager.DIRECT_MODE_MARKER, ignoreCase = true) ||
            trimmed.contains("10.0.2.2")
    }

    fun validateBackendUrl(rawUrl: String): Result<String> = runCatching {
        if (isDirectOnDeviceMode(rawUrl)) {
            return@runCatching DirectTelegramMtprotoManager.DIRECT_MODE_MARKER
        }
        val trimmed = rawUrl.trim().trimEnd('/')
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
            if (isDirectOnDeviceMode(backendBaseUrl)) {
                return@withContext Result.success(TelegramCapabilitiesResponse())
            }
            runCatching {
                circuitBreaker.ensureCanExecute()
                val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                val req = Request.Builder().url("$base/api/telegram/capabilities").get().build()
                apiClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use TelegramCapabilitiesResponse()
                    val text = resp.body?.string().orEmpty()
                    val parsed = runCatching { json.decodeFromString<TelegramCapabilitiesResponse>(text) }
                        .getOrDefault(TelegramCapabilitiesResponse())
                    circuitBreaker.recordSuccess()
                    parsed
                }
            }.onFailure { err ->
                circuitBreaker.recordFailure(err)
                DiagnosticLogBuffer.recordWarn("NET", "CAPABILITIES_ERR", err.message ?: "Capabilities fetch failed")
            }
        }

    /**
     * Step 1 of Official Telegram MTProto User Login: Send OTP Code to [phoneNumber].
     */
    suspend fun sendPhoneLoginCode(
        backendBaseUrl: String,
        phoneNumber: String,
        deviceName: String,
        apiId: Int = 0,
        apiHash: String = ""
    ): Result<TelegramMtprotoSendCodeResponse> = withContext(Dispatchers.IO) {
        if (isDirectOnDeviceMode(backendBaseUrl)) {
            return@withContext DirectTelegramMtprotoManager.sendPhoneLoginCode(
                phoneNumber = phoneNumber,
                apiId = apiId,
                apiHash = apiHash
            )
        }
            runCatching {
                circuitBreaker.ensureCanExecute()
                val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                val payload = SendCodePayload(
                    phoneNumber = phoneNumber.trim(),
                    deviceName = deviceName,
                    apiId = apiId,
                    apiHash = apiHash.trim()
                )
                val req = Request.Builder()
                    .url("$base/api/telegram/auth/send-code")
                    .post(json.encodeToString(payload).toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                apiClient.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    val parsed = runCatching { json.decodeFromString<TelegramMtprotoSendCodeResponse>(text) }.getOrNull()
                    if (!resp.isSuccessful || parsed?.ok != true) {
                        error(parsed?.error?.ifBlank { null } ?: "Failed to send OTP code (${resp.code})")
                    }
                    circuitBreaker.recordSuccess()
                    DiagnosticLogBuffer.recordInfo("AUTH", "SEND_CODE_OK", "Verification code requested")
                    parsed
                }
            }.onFailure { err ->
                circuitBreaker.recordFailure(err)
                DiagnosticLogBuffer.recordWarn("AUTH", "SEND_CODE_ERR", err.message ?: "Send code failed")
            }
        }

    /**
     * Step 2 of Official Telegram MTProto User Login: Verify OTP Code.
     * Immediately zeroes [otpCode] in memory after transmitting.
     */
    suspend fun verifyPhoneLoginOtp(
        backendBaseUrl: String,
        authAttemptId: String,
        otpCode: CharArray
    ): Result<TelegramMtprotoVerifyResponse> = withContext(Dispatchers.IO) {
        if (isDirectOnDeviceMode(backendBaseUrl)) {
            return@withContext DirectTelegramMtprotoManager.verifyPhoneLoginOtp(authAttemptId, otpCode)
        }
        try {
            runCatching {
                circuitBreaker.ensureCanExecute()
                val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                val bodyJson = buildString {
                    append("""{"authAttemptId":""")
                    append(json.encodeToString(authAttemptId))
                    append(""","otpCode":"""")
                    otpCode.forEach { ch ->
                        if (ch.isDigit()) append(ch)
                    }
                    append(""""}""")
                }
                val req = Request.Builder()
                    .url("$base/api/telegram/auth/verify-code")
                    .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                apiClient.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    val parsed = runCatching { json.decodeFromString<TelegramMtprotoVerifyResponse>(text) }.getOrNull()
                    if (!resp.isSuccessful || parsed?.ok != true) {
                        error(parsed?.error?.ifBlank { null } ?: "OTP verification failed (${resp.code})")
                    }
                    circuitBreaker.recordSuccess()
                    DiagnosticLogBuffer.recordInfo("AUTH", "VERIFY_OTP_OK", "OTP verification completed")
                    parsed
                }
            }.onFailure { err ->
                circuitBreaker.recordFailure(err)
                DiagnosticLogBuffer.recordWarn("AUTH", "VERIFY_OTP_ERR", err.message ?: "OTP verification failed")
            }
        } finally {
            otpCode.fill('\u0000')
        }
    }

    /**
     * Step 3 of Official Telegram MTProto User Login: Verify 2FA Cloud Password (if enabled).
     * Immediately zeroes [password2fa] in memory after transmitting.
     */
    suspend fun verifyTwoFactorPassword(
        backendBaseUrl: String,
        authAttemptId: String,
        password2fa: CharArray
    ): Result<TelegramMtprotoVerifyResponse> = withContext(Dispatchers.IO) {
        if (isDirectOnDeviceMode(backendBaseUrl)) {
            return@withContext DirectTelegramMtprotoManager.verifyTwoFactorPassword(authAttemptId, password2fa)
        }
        try {
            runCatching {
                circuitBreaker.ensureCanExecute()
                val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                val bodyJson = """{"authAttemptId":${json.encodeToString(authAttemptId)},"password":${json.encodeToString(String(password2fa))}}"""
                val req = Request.Builder()
                    .url("$base/api/telegram/auth/verify-2fa")
                    .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                apiClient.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    val parsed = runCatching { json.decodeFromString<TelegramMtprotoVerifyResponse>(text) }.getOrNull()
                    if (!resp.isSuccessful || parsed?.ok != true) {
                        error(parsed?.error?.ifBlank { null } ?: "2FA verification failed (${resp.code})")
                    }
                    circuitBreaker.recordSuccess()
                    DiagnosticLogBuffer.recordInfo("AUTH", "VERIFY_2FA_OK", "2FA verification completed")
                    parsed
                }
            }.onFailure { err ->
                circuitBreaker.recordFailure(err)
                DiagnosticLogBuffer.recordWarn("AUTH", "VERIFY_2FA_ERR", err.message ?: "2FA verification failed")
            }
        } finally {
            password2fa.fill('\u0000')
        }
    }

    /**
     * Logs out the MTProto user session and revokes the server session token.
     */
    suspend fun unlinkAccount(backendBaseUrl: String, sessionToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (isDirectOnDeviceMode(backendBaseUrl)) {
                return@withContext DirectTelegramMtprotoManager.logoutSession(sessionToken)
            }
            runCatching {
                val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                val req = Request.Builder()
                    .url("$base/api/telegram/auth/logout")
                    .header("Authorization", "Bearer $sessionToken")
                    .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                apiClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 404) {
                        error("Logout failed (${resp.code})")
                    }
                }
            }
        }

    /**
     * Searches the user's Telegram Saved Messages by [backupId] and optional [categoryId]
     * to discover all multipart files belonging to that backup.
     */
    suspend fun searchSavedMessagesByBackupId(
        backendBaseUrl: String,
        sessionToken: String,
        backupId: String,
        categoryId: String = ""
    ): Result<SavedMessagesSearchResponse> = withContext(Dispatchers.IO) {
        val dedupKey = "${backendBaseUrl.trim()}|${sessionToken.hashCode()}|$backupId|$categoryId"
        inFlightSavedSearch[dedupKey]?.takeIf { !it.isCompleted }?.let { return@withContext it.await() }
        val deferred = CompletableDeferred<Result<SavedMessagesSearchResponse>>()
        val existing = inFlightSavedSearch.putIfAbsent(dedupKey, deferred)
        if (existing != null && !existing.isCompleted) {
            return@withContext existing.await()
        }
        try {
            val result = if (isDirectOnDeviceMode(backendBaseUrl)) {
                DirectTelegramMtprotoManager.searchSavedMessagesByBackupId(
                    sessionString = sessionToken,
                    backupId = backupId,
                    categoryId = categoryId
                )
            } else {
                runCatching {
                    circuitBreaker.ensureCanExecute()
                    val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                    val encBkp = java.net.URLEncoder.encode(backupId, "UTF-8")
                    val encCat = java.net.URLEncoder.encode(categoryId, "UTF-8")
                    val req = Request.Builder()
                        .url("$base/api/telegram/saved-messages/search?backupId=$encBkp&category=$encCat")
                        .header("Authorization", "Bearer $sessionToken")
                        .get()
                        .build()
                    apiClient.newCall(req).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            error("Saved Messages search failed (${resp.code})")
                        }
                        circuitBreaker.recordSuccess()
                        json.decodeFromString<SavedMessagesSearchResponse>(text)
                    }
                }.onFailure { err ->
                    circuitBreaker.recordFailure(err)
                    DiagnosticLogBuffer.recordWarn("SYNC", "SEARCH_ERR", err.message ?: "Saved Messages search failed")
                }
            }
            deferred.complete(result)
            result
        } catch (t: Throwable) {
            val fail = Result.failure<SavedMessagesSearchResponse>(t)
            deferred.complete(fail)
            fail
        } finally {
            inFlightSavedSearch.remove(dedupKey, deferred)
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
        if (isDirectOnDeviceMode(backendBaseUrl)) {
            return@withContext runCatching {
                var lastErr: Throwable? = null
                for (attempt in 1..maxAttempts) {
                    while (true) {
                        val (paused, cancelled) = shouldPauseOrCancel()
                        if (cancelled) error("Upload cancelled by user")
                        if (!paused) break
                        delay(350)
                    }
                    try {
                        return@runCatching DirectTelegramMtprotoManager.uploadDocumentToSavedMessages(
                            sessionString = sessionToken,
                            file = file,
                            captionText = caption,
                            onBytesSent = onBytesSent
                        ).getOrThrow()
                    } catch (e: Throwable) {
                        lastErr = e
                        val (_, cancelled) = shouldPauseOrCancel()
                        if (cancelled) throw e
                        if (attempt < maxAttempts) delay(1500L * attempt)
                    }
                }
                throw (lastErr ?: IOException("Direct MTProto Saved Messages upload failed after $maxAttempts attempts"))
            }
        }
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
                    circuitBreaker.ensureCanExecute()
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
                            throw IOException(parsed.error.ifBlank { "Telegram Saved Messages upload returned empty file_id" })
                        }
                        circuitBreaker.recordSuccess()
                        return@runCatching parsed
                    }
                } catch (e: Throwable) {
                    lastError = e
                    circuitBreaker.recordFailure(e)
                    DiagnosticLogBuffer.recordWarn("UPLOAD", "PART_RETRY", e.message ?: "Upload retry triggered")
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
        if (isDirectOnDeviceMode(backendBaseUrl)) {
            return@withContext DirectTelegramMtprotoManager.registerCloudBackupRun(
                manifest = manifest,
                deviceName = deviceName,
                encryptedManifestBase64 = encryptedManifestBase64
            )
        }
        runCatching {
            circuitBreaker.ensureCanExecute()
            val base = validateBackendUrl(backendBaseUrl).getOrThrow()
            val payload = RegisterBackupMetadataPayload(
                backupId = manifest.backupId,
                originalFileName = manifest.originalFileName,
                libraryCategoryId = manifest.libraryCategoryId,
                libraryCategories = manifest.libraryCategories,
                deviceId = manifest.deviceId,
                backupDateUtc = manifest.backupDateUtc,
                storagePeer = "Saved Messages",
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
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Failed to register Saved Messages backup index (${resp.code})")
                }
                circuitBreaker.recordSuccess()
            }
        }.onFailure { err ->
            circuitBreaker.recordFailure(err)
            DiagnosticLogBuffer.recordWarn("SYNC", "REG_ERR", err.message ?: "Backup registration failed")
        }
    }

    suspend fun fetchRemoteBackups(
        backendBaseUrl: String,
        sessionToken: String
    ): Result<List<TelegramRemoteBackupSummary>> = withContext(Dispatchers.IO) {
        val dedupKey = "${backendBaseUrl.trim()}|${sessionToken.hashCode()}"
        inFlightRemoteBackups[dedupKey]?.takeIf { !it.isCompleted }?.let { return@withContext it.await() }
        val deferred = CompletableDeferred<Result<List<TelegramRemoteBackupSummary>>>()
        val existing = inFlightRemoteBackups.putIfAbsent(dedupKey, deferred)
        if (existing != null && !existing.isCompleted) {
            return@withContext existing.await()
        }
        try {
            val result = if (isDirectOnDeviceMode(backendBaseUrl)) {
                DirectTelegramMtprotoManager.listBackupsFromSavedMessages(sessionToken)
            } else {
                runCatching {
                    circuitBreaker.ensureCanExecute()
                    val base = validateBackendUrl(backendBaseUrl).getOrThrow()
                    val req = Request.Builder()
                        .url("$base/api/telegram/backups")
                        .header("Authorization", "Bearer $sessionToken")
                        .get()
                        .build()
                    apiClient.newCall(req).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            error("Failed to fetch Saved Messages backups (${resp.code}): ${text.take(180)}")
                        }
                        circuitBreaker.recordSuccess()
                        json.decodeFromString<TelegramListBackupsResponse>(text).backups
                    }
                }.onFailure { err ->
                    circuitBreaker.recordFailure(err)
                    DiagnosticLogBuffer.recordWarn("SYNC", "FETCH_ERR", err.message ?: "Fetch backups failed")
                }
            }
            deferred.complete(result)
            result
        } catch (t: Throwable) {
            val fail = Result.failure<List<TelegramRemoteBackupSummary>>(t)
            deferred.complete(fail)
            fail
        } finally {
            inFlightRemoteBackups.remove(dedupKey, deferred)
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
        if (isDirectOnDeviceMode(backendBaseUrl)) {
            return@withContext runCatching {
                outFile.parentFile?.mkdirs()
                if (outFile.exists() && !expectedSha256.isNullOrBlank()) {
                    val existingSha = com.televault.aakif.util.Formatters.sha256(outFile)
                    if (existingSha.equals(expectedSha256, ignoreCase = true)) {
                        onBytesRead(outFile.length(), outFile.length())
                        return@runCatching outFile
                    }
                }
                val partialFile = File(outFile.parentFile, "${outFile.name}.downloading")
                var lastErr: Throwable? = null
                for (attempt in 1..maxAttempts) {
                    while (true) {
                        val (paused, cancelled) = shouldPauseOrCancel()
                        if (cancelled) error("Download cancelled by user")
                        if (!paused) break
                        delay(350)
                    }
                    try {
                        val resumeOffset = if (partialFile.exists()) partialFile.length() else 0L
                        DirectTelegramMtprotoManager.downloadPartFromSavedMessages(
                            sessionString = sessionToken,
                            fileId = fileId,
                            targetFile = partialFile,
                            resumeFromByte = resumeOffset
                        ) { downloadedBytes ->
                            onBytesRead(downloadedBytes, downloadedBytes)
                        }.getOrThrow()

                        if (!expectedSha256.isNullOrBlank()) {
                            val actual = com.televault.aakif.util.Formatters.sha256(partialFile)
                            if (!actual.equals(expectedSha256, ignoreCase = true)) {
                                partialFile.delete()
                                throw IOException("Part integrity SHA-256 mismatch")
                            }
                        }
                        if (outFile.exists()) outFile.delete()
                        partialFile.renameTo(outFile)
                        return@runCatching outFile
                    } catch (e: Throwable) {
                        lastErr = e
                        val (_, cancelled) = shouldPauseOrCancel()
                        if (cancelled) throw e
                        if (attempt < maxAttempts) delay(1500L * attempt)
                    }
                }
                throw (lastErr ?: IOException("Direct MTProto Saved Messages download failed"))
            }
        }
        runCatching {
            val base = validateBackendUrl(backendBaseUrl).getOrThrow()
            outFile.parentFile?.mkdirs()

            if (outFile.exists() && !expectedSha256.isNullOrBlank()) {
                val existingSha = com.televault.aakif.util.Formatters.sha256(outFile)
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
                        val actual = com.televault.aakif.util.Formatters.sha256(partialFile)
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
        if (isDirectOnDeviceMode(backendBaseUrl)) {
            return@withContext DirectTelegramMtprotoManager.deleteBackupFromSavedMessages(
                sessionString = sessionToken,
                backupId = backupId,
                explicitMessageIds = messageIds
            )
        }
        runCatching {
            circuitBreaker.ensureCanExecute()
            val base = validateBackendUrl(backendBaseUrl).getOrThrow()
            val payload = """{"backupId":${json.encodeToString(backupId)},"messageIds":${json.encodeToString(messageIds)}}"""
            val req = Request.Builder()
                .url("$base/api/telegram/backups/delete")
                .header("Authorization", "Bearer $sessionToken")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Saved Messages delete failed (${resp.code})")
                }
                circuitBreaker.recordSuccess()
            }
        }.onFailure { err ->
            circuitBreaker.recordFailure(err)
            DiagnosticLogBuffer.recordWarn("SYNC", "DELETE_ERR", err.message ?: "Delete backup failed")
        }
    }

    suspend fun detectMasterIndexInSavedMessages(
        backendBaseUrl: String,
        sessionToken: String
    ): Result<DetectedMasterIndexInfo?> = withContext(Dispatchers.IO) {
        if (!isDirectOnDeviceMode(backendBaseUrl) || sessionToken.isBlank()) {
            return@withContext Result.success(null)
        }
        DirectTelegramMtprotoManager.findMasterIndexInSavedMessages(sessionToken)
    }

    suspend fun uploadMasterIndex(
        backendBaseUrl: String,
        sessionToken: String,
        indexFile: File,
        deviceId: String,
        entryCount: Int
    ): Result<TelegramUploadPartResponse> = withContext(Dispatchers.IO) {
        if (!isDirectOnDeviceMode(backendBaseUrl)) {
            return@withContext Result.failure(IllegalStateException("Master index cloud sync requires Direct Telegram mode."))
        }
        val caption = SavedMessagesCaptionFormatter.formatMasterIndexCaption(
            deviceId = deviceId,
            totalEntries = entryCount,
            fileSizeBytes = indexFile.length()
        )
        DirectTelegramMtprotoManager.uploadDocumentToSavedMessages(
            sessionString = sessionToken,
            file = indexFile,
            captionText = caption
        )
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
