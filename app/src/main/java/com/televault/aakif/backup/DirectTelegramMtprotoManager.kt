package com.televault.aakif.backup

import android.annotation.SuppressLint
import android.content.Context
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
private data class DirectIndexedBackupRecord(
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
    val createdAtMillis: Long = System.currentTimeMillis(),
    val deviceName: String = "Android",
    val backupMode: String = "FULL_BACKUP",
    val totalEncryptedBytes: Long = 0L,
    val plainArchiveSizeBytes: Long = 0L,
    val itemCount: Int = 0,
    val categories: List<String> = emptyList(),
    val manifestFileId: String = "",
    val manifestMessageId: Long = 0L,
    val parts: List<CloudPartDescriptor> = emptyList(),
    val plainArchiveSha256: String = "",
    val encryptedManifestBase64: String = "",
    val verificationStatus: String = "VERIFIED"
)

private class ActiveDownloadSink(
    val targetFile: File,
    val resumeFromByte: Long,
    val onProgress: (Long) -> Unit
) {
    private val fos = BufferedOutputStream(FileOutputStream(targetFile, resumeFromByte > 0L), 64 * 1024)
    var totalWritten: Long = resumeFromByte
        private set

    @Synchronized
    fun writeChunk(bytes: ByteArray) {
        fos.write(bytes)
        totalWritten += bytes.size
        onProgress(totalWritten)
    }

    @Synchronized
    fun close() {
        runCatching { fos.flush() }
        runCatching { fos.close() }
    }
}

/**
 * Direct On-Device Official Telegram MTProto Engine for TeleVault.
 *
 * Connects directly from the user's Android device to Telegram's official MTProto servers
 * (`wss://kws2.web.telegram.org/apiws`, `wss://kws1.web.telegram.org/apiws`, `wss://kws4.web.telegram.org/apiws`, `wss://kws5.web.telegram.org/apiws`)
 * using an embedded headless WebView running the locally bundled `teleproto` MTProto WebSocket engine
 * (zero external CDN imports, zero Node.js polyfills, zero WASM loading issues).
 *
 * - No external backend server URL (`10.0.2.2:8787`) is required.
 * - Uses built-in Telegram Web defaults (optional user API ID / API Hash override supported).
 * - Authenticates directly via Phone Number -> OTP Code -> 2FA Cloud Password (if enabled).
 * - Never logs, caches, or stores OTP codes or 2FA passwords.
 * - Uploads and downloads AES-256-GCM encrypted backup parts directly to/from personal Saved Messages (`me` / `InputPeerSelf`).
 */
@SuppressLint("SetJavaScriptEnabled", "StaticFieldLeak")
object DirectTelegramMtprotoManager {

    const val DIRECT_MODE_MARKER = "DIRECT_ON_DEVICE"
    private const val LOCAL_PART_HOST_PREFIX = "https://web.telegram.org/__televault_local_part__/"
    private const val LOCAL_ASSET_PREFIX = "https://web.telegram.org/__televault_assets__/"
    private const val TELEPROTO_BUNDLE_FILE = "televault_teleproto.bundle.js"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val initMutex = Mutex()
    private val indexMutex = Mutex()
    private val circuitBreaker = TelegramCircuitBreakerRegistry.shared
    private val recordLruCache = android.util.LruCache<String, DirectIndexedBackupRecord>(128)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var webView: WebView? = null

    @Volatile
    var onAuthProgressListener: ((String) -> Unit)? = null

    private var bridgeReadyDeferred = CompletableDeferred<Unit>()
    private val pendingRpcCalls = ConcurrentHashMap<String, CompletableDeferred<String>>()
    private val pendingUploadFiles = ConcurrentHashMap<String, File>()
    private val activeUploadProgressCallbacks = ConcurrentHashMap<String, (Long, Long) -> Unit>()
    private val activeDownloadSinks = ConcurrentHashMap<String, ActiveDownloadSink>()
    private val pendingAttemptAccountIds = ConcurrentHashMap<String, String>()

    fun attachContext(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    private fun requireAppContext(): Context {
        return appContext ?: error("DirectTelegramMtprotoManager context not initialized")
    }

    private fun indexFile(): File {
        return File(requireAppContext().filesDir, "saved_messages_direct_index.json")
    }

    private suspend fun readLocalIndex(): MutableMap<String, DirectIndexedBackupRecord> = indexMutex.withLock {
        withContext(Dispatchers.IO) {
            val f = indexFile()
            if (!f.exists()) return@withContext linkedMapOf()
            runCatching {
                val list = json.decodeFromString<List<DirectIndexedBackupRecord>>(f.readText())
                val map = list.associateByTo(linkedMapOf()) { it.backupId }
                map.values.forEach { rec -> recordLruCache.put(rec.backupId, rec) }
                map
            }.getOrDefault(linkedMapOf())
        }
    }

    private suspend fun writeLocalIndex(map: Map<String, DirectIndexedBackupRecord>) = indexMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val target = indexFile()
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.writeText(json.encodeToString(map.values.toList()))
                if (target.exists()) target.delete()
                tmp.renameTo(target)
                recordLruCache.evictAll()
                map.values.forEach { rec -> recordLruCache.put(rec.backupId, rec) }
            }
        }
    }

    /**
     * Checks local LRU + persisted Saved Messages index for an already uploaded part or manifest
     * matching [backupId], [partIndex], and [encryptedSha256] so retries remain strictly idempotent.
     */
    suspend fun findUploadedMessageByChecksum(
        backupId: String,
        encryptedSha256: String,
        partIndex: Int
    ): TelegramUploadPartResponse? {
        if (backupId.isBlank() || encryptedSha256.isBlank()) return null
        val cached = recordLruCache.get(backupId) ?: readLocalIndex()[backupId] ?: return null
        if (partIndex == 0) {
            if (cached.manifestMessageId > 0L && cached.plainArchiveSha256.equals(encryptedSha256, ignoreCase = true)) {
                return TelegramUploadPartResponse(
                    ok = true,
                    fileId = cached.manifestFileId.ifBlank { "msg_${cached.manifestMessageId}" },
                    messageId = cached.manifestMessageId,
                    fileSize = cached.totalEncryptedBytes,
                    peer = "Saved Messages"
                )
            }
            return null
        }
        val existingPart = cached.parts.firstOrNull { p ->
            p.partIndex == partIndex &&
                p.telegramMessageId > 0L &&
                p.encryptedSha256.equals(encryptedSha256, ignoreCase = true)
        } ?: return null
        return TelegramUploadPartResponse(
            ok = true,
            fileId = existingPart.telegramFileId.ifBlank { "msg_${existingPart.telegramMessageId}" },
            messageId = existingPart.telegramMessageId,
            fileSize = existingPart.encryptedSizeBytes,
            peer = "Saved Messages"
        )
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private suspend fun ensureBridgeInitialized() {
        initMutex.withLock {
            if (webView != null && bridgeReadyDeferred.isCompleted && !bridgeReadyDeferred.isCancelled) {
                val completedNormally = runCatching { bridgeReadyDeferred.getCompleted() }.isSuccess
                if (completedNormally) return
            }
            val ctx = requireAppContext()
            bridgeReadyDeferred = CompletableDeferred()
            withContext(Dispatchers.Main) {
                val existing = webView
                if (existing == null) {
                    val wv = WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                    }
                    wv.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }
                    wv.addJavascriptInterface(JsBridgeReceiver(), "TeleVaultNativeBridge")
                    wv.webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val url = request?.url?.toString().orEmpty()
                            if (url.startsWith(LOCAL_ASSET_PREFIX)) {
                                val assetName = url.removePrefix(LOCAL_ASSET_PREFIX).substringBefore('?')
                                if (assetName == TELEPROTO_BUNDLE_FILE) {
                                    return runCatching {
                                        WebResourceResponse(
                                            "application/javascript",
                                            "UTF-8",
                                            200,
                                            "OK",
                                            mapOf(
                                                "Access-Control-Allow-Origin" to "*",
                                                "Cache-Control" to "no-store"
                                            ),
                                            ctx.assets.open(TELEPROTO_BUNDLE_FILE)
                                        )
                                    }.getOrElse { err ->
                                        WebResourceResponse(
                                            "text/plain",
                                            "UTF-8",
                                            500,
                                            "Asset Error",
                                            mapOf("Access-Control-Allow-Origin" to "*"),
                                            ("Failed to open bundled asset: ${err.message}").byteInputStream()
                                        )
                                    }
                                }
                                return WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    404,
                                    "Not Found",
                                    mapOf("Access-Control-Allow-Origin" to "*"),
                                    "Asset not found".byteInputStream()
                                )
                            }
                            if (url.startsWith(LOCAL_PART_HOST_PREFIX)) {
                                val uploadId = url.removePrefix(LOCAL_PART_HOST_PREFIX).substringBefore('?')
                                val partFile = pendingUploadFiles[uploadId]
                                if (partFile != null && partFile.exists()) {
                                    return WebResourceResponse(
                                        "application/octet-stream",
                                        "binary",
                                        200,
                                        "OK",
                                        mapOf(
                                            "Access-Control-Allow-Origin" to "*",
                                            "Content-Length" to partFile.length().toString()
                                        ),
                                        FileInputStream(partFile)
                                    )
                                }
                                return WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    404,
                                    "Not Found",
                                    mapOf("Access-Control-Allow-Origin" to "*"),
                                    "Part file not found".byteInputStream()
                                )
                            }
                            return super.shouldInterceptRequest(view, request)
                        }
                    }
                    wv.loadDataWithBaseURL(
                        "https://web.telegram.org/",
                        DIRECT_MTPROTO_HTML,
                        "text/html",
                        "UTF-8",
                        null
                    )
                    webView = wv
                } else {
                    existing.loadDataWithBaseURL(
                        "https://web.telegram.org/",
                        DIRECT_MTPROTO_HTML,
                        "text/html",
                        "UTF-8",
                        null
                    )
                }
            }
        }
        withTimeout(15_000L) {
            bridgeReadyDeferred.await()
        }
    }

    private suspend fun invokeJsRpc(
        method: String,
        payloadJson: String,
        timeoutMs: Long = 120_000L
    ): String {
        circuitBreaker.ensureCanExecute()
        ensureBridgeInitialized()
        val reqId = "rpc_" + UUID.randomUUID().toString().replace("-", "")
        val deferred = CompletableDeferred<String>()
        pendingRpcCalls[reqId] = deferred

        val b64Payload = Base64.encodeToString(payloadJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        try {
            withContext(Dispatchers.Main) {
                val wv = webView ?: error("MTProto WebView unavailable")
                wv.evaluateJavascript(
                    "window.__teleVaultDispatch('$reqId', '$method', '$b64Payload');",
                    null
                )
            }
            val result = withTimeout(timeoutMs) {
                deferred.await()
            }
            circuitBreaker.recordSuccess()
            return result
        } catch (err: Throwable) {
            circuitBreaker.recordFailure(err)
            DiagnosticLogBuffer.recordWarn("MTPROTO", "RPC_${method.uppercase()}_ERR", err.message ?: "RPC failed")
            throw err
        } finally {
            pendingRpcCalls.remove(reqId)
        }
    }

    private class JsBridgeReceiver {
        @JavascriptInterface
        fun onBridgeReady() {
            if (!bridgeReadyDeferred.isCompleted) {
                bridgeReadyDeferred.complete(Unit)
            }
        }

        @JavascriptInterface
        fun onBridgeInitError(errorMsg: String) {
            if (!bridgeReadyDeferred.isCompleted) {
                bridgeReadyDeferred.completeExceptionally(
                    IllegalStateException("Failed to initialize Telegram MTProto engine: $errorMsg")
                )
            }
        }

        @JavascriptInterface
        fun onRpcSuccess(reqId: String, resultJson: String) {
            pendingRpcCalls[reqId]?.complete(resultJson)
        }

        @JavascriptInterface
        fun onRpcError(reqId: String, errorMsg: String) {
            pendingRpcCalls[reqId]?.completeExceptionally(IllegalStateException(errorMsg))
        }

        @JavascriptInterface
        fun onAuthProgress(message: String) {
            onAuthProgressListener?.invoke(message)
        }

        @JavascriptInterface
        fun onUploadProgress(uploadId: String, bytesSent: Long, totalBytes: Long) {
            val cb = activeUploadProgressCallbacks[uploadId] ?: return
            cb(bytesSent.coerceAtLeast(0L), totalBytes.coerceAtLeast(0L))
        }

        @JavascriptInterface
        fun onDownloadChunk(downloadId: String, base64Chunk: String) {
            val sink = activeDownloadSinks[downloadId] ?: return
            if (base64Chunk.isNotEmpty()) {
                val bytes = Base64.decode(base64Chunk, Base64.DEFAULT)
                sink.writeChunk(bytes)
            }
        }

        @JavascriptInterface
        fun readLocalPartSlice(uploadId: String, offset: Long, length: Int): String {
            val partFile = pendingUploadFiles[uploadId] ?: return ""
            if (!partFile.exists() || offset < 0L || length <= 0) return ""
            val safeLen = length.coerceAtMost(1024 * 1024)
            return runCatching {
                java.io.RandomAccessFile(partFile, "r").use { raf ->
                    if (offset >= raf.length()) return@use ""
                    raf.seek(offset)
                    val remaining = (raf.length() - offset).coerceAtMost(safeLen.toLong()).toInt()
                    val buf = ByteArray(remaining)
                    var readTotal = 0
                    while (readTotal < remaining) {
                        val n = raf.read(buf, readTotal, remaining - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                    val actual = if (readTotal == buf.size) buf else buf.copyOf(readTotal)
                    Base64.encodeToString(actual, Base64.NO_WRAP)
                }
            }.getOrDefault("")
        }

        @JavascriptInterface
        fun loadUploadResumeState(resumeKey: String): String {
            if (resumeKey.isBlank()) return ""
            val ctx = appContext ?: return ""
            val sp = ctx.getSharedPreferences("televault_upload_resume", Context.MODE_PRIVATE)
            return sp.getString(resumeKey, "").orEmpty()
        }

        @JavascriptInterface
        fun saveUploadResumeState(resumeKey: String, stateJson: String) {
            if (resumeKey.isBlank() || stateJson.isBlank()) return
            val ctx = appContext ?: return
            val sp = ctx.getSharedPreferences("televault_upload_resume", Context.MODE_PRIVATE)
            sp.edit().putString(resumeKey, stateJson).apply()
        }

        @JavascriptInterface
        fun clearUploadResumeState(resumeKey: String) {
            if (resumeKey.isBlank()) return
            val ctx = appContext ?: return
            val sp = ctx.getSharedPreferences("televault_upload_resume", Context.MODE_PRIVATE)
            sp.edit().remove(resumeKey).apply()
        }
    }

    // -------------------------------------------------------------------------
    // 1. Direct On-Device MTProto Authentication (Phone -> OTP -> 2FA Password)
    // -------------------------------------------------------------------------

    suspend fun sendPhoneLoginCode(
        phoneNumber: String,
        apiId: Int = 0,
        apiHash: String = ""
    ): Result<TelegramMtprotoSendCodeResponse> = runCatching {
        val cleanPhone = "+" + phoneNumber.filter { it.isDigit() }
        require(cleanPhone.length in 8..17) {
            "Enter a valid phone number with country code (e.g., +919876543210)."
        }
        val reqJson = buildString {
            append("{\"phoneNumber\":")
            append(json.encodeToString(cleanPhone))
            if (apiId > 0) {
                append(",\"apiId\":$apiId")
            }
            if (apiHash.isNotBlank()) {
                append(",\"apiHash\":")
                append(json.encodeToString(apiHash.trim()))
            }
            append("}")
        }
        val raw = try {
            invokeJsRpc("sendCode", reqJson, timeoutMs = 15_000L)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw IllegalStateException("Connection to Telegram timed out. Please check your internet and tap Retry.")
        }
        val obj = json.parseToJsonElement(raw).jsonObject
        val attemptId = obj["authAttemptId"]?.jsonPrimitive?.content.orEmpty()
        if (attemptId.isNotBlank()) {
            pendingAttemptAccountIds[attemptId] = EncryptedVaultPrefs.deriveDeterministicAccountId(cleanPhone)
        }
        TelegramMtprotoSendCodeResponse(
            ok = true,
            authAttemptId = attemptId,
            phoneMasked = obj["phoneMasked"]?.jsonPrimitive?.content.orEmpty(),
            codeDeliveryType = obj["codeDeliveryType"]?.jsonPrimitive?.content ?: "Telegram App / SMS",
            expiresInSec = 300
        )
    }

    suspend fun verifyPhoneLoginOtp(
        authAttemptId: String,
        otpCode: CharArray
    ): Result<TelegramMtprotoVerifyResponse> {
        return try {
            runCatching {
                val otpStr = String(otpCode).trim().filter { it.isDigit() }
                require(otpStr.length in 4..8) { "Enter the 5-digit login code sent by Telegram." }
                val reqJson = buildString {
                    append("{\"authAttemptId\":")
                    append(json.encodeToString(authAttemptId))
                    append(",\"otpCode\":")
                    append(json.encodeToString(otpStr))
                    append("}")
                }
                val raw = try {
                    invokeJsRpc("verifyOtp", reqJson, timeoutMs = 15_000L)
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    throw IllegalStateException("Verification timed out. Please tap Retry.")
                }
                val obj = json.parseToJsonElement(raw).jsonObject
                val status = obj["status"]?.jsonPrimitive?.content.orEmpty()
                val requires2fa = status == "AWAITING_2FA_PASSWORD"
                val sessionToken = obj["sessionString"]?.jsonPrimitive?.content.orEmpty()
                val userSummary = obj["userSummary"]?.jsonPrimitive?.content.orEmpty()
                val phoneMasked = obj["phoneMasked"]?.jsonPrimitive?.content.orEmpty()
                val derivedUserId = obj["userId"]?.jsonPrimitive?.content.orEmpty().ifBlank {
                    val attemptSeed = if (!requires2fa) {
                        pendingAttemptAccountIds.remove(authAttemptId)
                    } else {
                        pendingAttemptAccountIds[authAttemptId]
                    }
                    attemptSeed ?: EncryptedVaultPrefs.deriveDeterministicAccountId("$phoneMasked|$userSummary")
                }
                TelegramMtprotoVerifyResponse(
                    ok = true,
                    authenticated = !requires2fa && sessionToken.isNotBlank(),
                    requires2fa = requires2fa,
                    authAttemptId = authAttemptId,
                    passwordHint = obj["passwordHint"]?.jsonPrimitive?.content.orEmpty(),
                    sessionToken = sessionToken,
                    userId = derivedUserId,
                    phoneMasked = phoneMasked,
                    accountLabel = obj["chatLabel"]?.jsonPrimitive?.content
                        ?: "Saved Messages (${userSummary.ifBlank { phoneMasked }})",
                    username = userSummary,
                    storagePeer = "Saved Messages"
                )
            }
        } finally {
            otpCode.fill('\u0000')
        }
    }

    suspend fun verifyTwoFactorPassword(
        authAttemptId: String,
        password2fa: CharArray
    ): Result<TelegramMtprotoVerifyResponse> {
        return try {
            runCatching {
                val pwdStr = String(password2fa)
                require(pwdStr.isNotEmpty()) { "Enter your Telegram 2FA Cloud Password." }
                val reqJson = buildString {
                    append("{\"authAttemptId\":")
                    append(json.encodeToString(authAttemptId))
                    append(",\"password2fa\":")
                    append(json.encodeToString(pwdStr))
                    append("}")
                }
                val raw = try {
                    invokeJsRpc("verify2fa", reqJson, timeoutMs = 15_000L)
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    throw IllegalStateException("Sign-in timed out. Please tap Retry.")
                }
                val obj = json.parseToJsonElement(raw).jsonObject
                val sessionToken = obj["sessionString"]?.jsonPrimitive?.content.orEmpty()
                val userSummary = obj["userSummary"]?.jsonPrimitive?.content.orEmpty()
                val phoneMasked = obj["phoneMasked"]?.jsonPrimitive?.content.orEmpty()
                val derivedUserId = obj["userId"]?.jsonPrimitive?.content.orEmpty().ifBlank {
                    pendingAttemptAccountIds.remove(authAttemptId)
                        ?: EncryptedVaultPrefs.deriveDeterministicAccountId("$phoneMasked|$userSummary")
                }
                TelegramMtprotoVerifyResponse(
                    ok = true,
                    authenticated = sessionToken.isNotBlank(),
                    requires2fa = false,
                    authAttemptId = authAttemptId,
                    sessionToken = sessionToken,
                    userId = derivedUserId,
                    phoneMasked = phoneMasked,
                    accountLabel = obj["chatLabel"]?.jsonPrimitive?.content
                        ?: "Saved Messages (${userSummary.ifBlank { phoneMasked }})",
                    username = userSummary,
                    storagePeer = "Saved Messages"
                )
            }
        } finally {
            password2fa.fill('\u0000')
        }
    }

    suspend fun logoutSession(sessionString: String): Result<Unit> = runCatching {
        if (sessionString.isNotBlank()) {
            val reqJson = "{\"sessionString\":${json.encodeToString(sessionString)}}"
            runCatching { invokeJsRpc("logout", reqJson, timeoutMs = 25_000L) }
        }
    }

    // -------------------------------------------------------------------------
    // 2. Direct Saved Messages Multipart Upload, Discovery, Search & Download
    // -------------------------------------------------------------------------

    suspend fun uploadDocumentToSavedMessages(
        sessionString: String,
        file: File,
        captionText: String,
        onBytesSent: (Long, Long) -> Unit = { _, _ -> }
    ): Result<TelegramUploadPartResponse> = runCatching {
        require(sessionString.isNotBlank()) { "Telegram account is not signed in. Please sign in first." }
        require(file.exists()) { "Backup part file missing: ${file.name}" }

        // Idempotency guard: if this exact backup part (BACKUP_ID + PART_NUMBER + SHA256)
        // is already indexed in Saved Messages, reuse the existing message ID cleanly.
        val preMeta = SavedMessagesCaptionFormatter.parseCaptionMetadata(captionText)
        val preBackupId = preMeta["BACKUP_ID"].orEmpty()
        val prePartNum = preMeta["PART_NUMBER"]?.toIntOrNull() ?: if (preMeta["FILE_ID"] == "MANIFEST") 0 else -1
        val preChecksum = preMeta["SHA256_CHECKSUM"] ?: preMeta["CHECKSUM"].orEmpty()
        if (preBackupId.isNotBlank() && prePartNum >= 0 && preChecksum.isNotBlank()) {
            findUploadedMessageByChecksum(preBackupId, preChecksum, prePartNum)?.let { existing ->
                val totalSize = file.length()
                onBytesSent(totalSize, totalSize)
                DiagnosticLogBuffer.recordInfo("UPLOAD", "IDEMPOTENT_HIT", "Reused existing uploaded part #$prePartNum")
                return@runCatching existing
            }
        }

        val totalSize = file.length()
        onBytesSent(0L, totalSize)

        val uploadId = "up_" + UUID.randomUUID().toString().replace("-", "")
        pendingUploadFiles[uploadId] = file
        activeUploadProgressCallbacks[uploadId] = onBytesSent
        try {
            val resumeKey = "${file.name}_${totalSize}_${file.lastModified()}"
            val reqJson = buildString {
                append("{")
                append("\"sessionString\":${json.encodeToString(sessionString)},")
                append("\"uploadId\":${json.encodeToString(uploadId)},")
                append("\"resumeKey\":${json.encodeToString(resumeKey)},")
                append("\"fileName\":${json.encodeToString(file.name)},")
                append("\"fileSize\":$totalSize,")
                append("\"concurrency\":4,")
                append("\"caption\":${json.encodeToString(captionText)}")
                append("}")
            }
            val raw = invokeJsRpc("uploadSavedMessagesDocument", reqJson, timeoutMs = 3_600_000L)
            val obj = json.parseToJsonElement(raw).jsonObject
            val msgId = obj["messageId"]?.jsonPrimitive?.longOrNull ?: 0L
            val fileId = "msg_$msgId"
            onBytesSent(totalSize, totalSize)

            // Parse caption metadata and update local index checkpoint immediately
            val meta = SavedMessagesCaptionFormatter.parseCaptionMetadata(captionText)
            val bId = meta["BACKUP_ID"]
            if (!bId.isNullOrBlank() && bId != SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID) {
                val indexMap = readLocalIndex()
                val rawCat = meta["CATEGORY"].orEmpty()
                val catId = rawCat.substringAfterLast('(', "").substringBefore(')', "").ifBlank { rawCat }
                val libCat = SavedMessagesLibraryCategory.fromId(catId)
                val origName = meta["ORIGINAL_FILENAME"] ?: meta["FILE_NAME"] ?: file.name
                val partNum = meta["PART_NUMBER"]?.toIntOrNull() ?: 0
                val totParts = meta["TOTAL_PARTS"]?.toIntOrNull() ?: 1
                val dateUtc = meta["BACKUP_DATE"] ?: SavedMessagesCaptionFormatter.formatUtcDate(System.currentTimeMillis())
                val checksum = meta["SHA256_CHECKSUM"] ?: meta["CHECKSUM"].orEmpty()
                val devId = meta["DEVICE_ID"] ?: "ANDROID"
                val bMode = meta["TYPE"] ?: "FULL_BACKUP"
                val isManifest = meta["FILE_ID"] == "MANIFEST" || partNum == 0 || file.name.contains(".manifest.")

                val current = indexMap[bId] ?: DirectIndexedBackupRecord(
                    backupId = bId,
                    originalFileName = origName,
                    libraryCategoryId = libCat.id,
                    libraryCategories = listOf(SavedMessagesLibraryCategory.TELEVAULT_BACKUPS.id, libCat.id).distinct(),
                    deviceId = devId,
                    backupDateUtc = dateUtc,
                    createdAtMillis = System.currentTimeMillis(),
                    deviceName = devId,
                    backupMode = bMode,
                    totalEncryptedBytes = totalSize,
                    plainArchiveSha256 = if (isManifest) checksum else ""
                )

                val updated = if (isManifest) {
                    val inlineB64 = runCatching { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }.getOrDefault("")
                    current.copy(
                        manifestFileId = fileId,
                        manifestMessageId = msgId,
                        plainArchiveSha256 = checksum.ifBlank { current.plainArchiveSha256 },
                        encryptedManifestBase64 = inlineB64.ifBlank { current.encryptedManifestBase64 }
                    )
                } else {
                    val partDesc = CloudPartDescriptor(
                        partIndex = partNum.coerceAtLeast(1),
                        totalParts = totParts.coerceAtLeast(1),
                        fileId = "FILE_${partNum.coerceAtLeast(1).toString().padStart(3, '0')}",
                        originalFileName = origName,
                        fileName = file.name,
                        telegramFileId = fileId,
                        telegramMessageId = msgId,
                        plainSizeBytes = totalSize,
                        encryptedSizeBytes = totalSize,
                        encryptedSha256 = checksum,
                        categoryId = libCat.id,
                        backupDateUtc = dateUtc,
                        deviceId = devId,
                        status = "UPLOADED"
                    )
                    val mergedParts = (current.parts.filterNot { it.partIndex == partDesc.partIndex } + partDesc)
                        .sortedBy { it.partIndex }
                    current.copy(
                        parts = mergedParts,
                        totalEncryptedBytes = mergedParts.sumOf { it.encryptedSizeBytes }
                    )
                }
                indexMap[bId] = updated
                writeLocalIndex(indexMap)
            }

            TelegramUploadPartResponse(
                ok = true,
                fileId = fileId,
                messageId = msgId,
                fileSize = totalSize,
                peer = "Saved Messages"
            )
        } finally {
            activeUploadProgressCallbacks.remove(uploadId)
            pendingUploadFiles.remove(uploadId)
        }
    }

    suspend fun registerCloudBackupRun(
        manifest: CloudBackupManifest,
        deviceName: String,
        encryptedManifestBase64: String
    ): Result<Unit> = runCatching {
        val indexMap = readLocalIndex()
        indexMap[manifest.backupId] = DirectIndexedBackupRecord(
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
            parts = manifest.parts.sortedBy { it.partIndex },
            plainArchiveSha256 = manifest.plainArchiveSha256,
            encryptedManifestBase64 = encryptedManifestBase64,
            verificationStatus = "VERIFIED"
        )
        writeLocalIndex(indexMap)
    }

    suspend fun listBackupsFromSavedMessages(
        sessionString: String
    ): Result<List<TelegramRemoteBackupSummary>> = runCatching {
        require(sessionString.isNotBlank()) { "Telegram account is not signed in." }
        val indexMap = readLocalIndex()
        if (indexMap.remove(SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID) != null) {
            writeLocalIndex(indexMap)
        }

        // Reconcile with live Saved Messages history via MTProto with strict 15s metadata timeout
        // and 50-item batch checkpointing so UI & local index stay fast.
        runCatching {
            val reqJson = "{\"sessionString\":${json.encodeToString(sessionString)},\"limit\":100}"
            val raw = invokeJsRpc("scanSavedMessagesHistory", reqJson, timeoutMs = 15_000L)
            val arr = json.parseToJsonElement(raw).jsonArray
            var changed = false
            arr.chunked(50).forEach { batch ->
                for (el in batch) {
                val item = el.jsonObject
                val msgId = item["messageId"]?.jsonPrimitive?.longOrNull ?: continue
                val caption = item["caption"]?.jsonPrimitive?.content.orEmpty()
                val docName = item["fileName"]?.jsonPrimitive?.content.orEmpty()
                val docSize = item["fileSize"]?.jsonPrimitive?.longOrNull ?: 0L
                val msgDateSec = item["dateSec"]?.jsonPrimitive?.longOrNull ?: (System.currentTimeMillis() / 1000L)

                if (!caption.contains("BACKUP_ID:")) continue
                val meta = SavedMessagesCaptionFormatter.parseCaptionMetadata(caption)
                val bId = meta["BACKUP_ID"] ?: continue
                if (bId == SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID) continue
                val rawCat = meta["CATEGORY"].orEmpty()
                val catId = rawCat.substringAfterLast('(', "").substringBefore(')', "").ifBlank { rawCat }
                val libCat = SavedMessagesLibraryCategory.fromId(catId)
                val origName = meta["ORIGINAL_FILENAME"] ?: meta["FILE_NAME"] ?: docName
                val partNum = meta["PART_NUMBER"]?.toIntOrNull() ?: 0
                val totParts = meta["TOTAL_PARTS"]?.toIntOrNull() ?: 1
                val fileSize = meta["FILE_SIZE"]?.toLongOrNull() ?: docSize
                val dateUtc = meta["BACKUP_DATE"] ?: SavedMessagesCaptionFormatter.formatUtcDate(msgDateSec * 1000L)
                val checksum = meta["SHA256_CHECKSUM"] ?: meta["CHECKSUM"].orEmpty()
                val devId = meta["DEVICE_ID"] ?: "ANDROID"
                val bMode = meta["TYPE"] ?: "FULL_BACKUP"
                val isManifest = meta["FILE_ID"] == "MANIFEST" || partNum == 0 || docName.contains(".manifest.")

                val current = indexMap[bId] ?: DirectIndexedBackupRecord(
                    backupId = bId,
                    originalFileName = origName,
                    libraryCategoryId = libCat.id,
                    libraryCategories = listOf(SavedMessagesLibraryCategory.TELEVAULT_BACKUPS.id, libCat.id).distinct(),
                    deviceId = devId,
                    backupDateUtc = dateUtc,
                    createdAtMillis = msgDateSec * 1000L,
                    deviceName = devId,
                    backupMode = bMode,
                    totalEncryptedBytes = fileSize,
                    plainArchiveSha256 = if (isManifest) checksum else ""
                )

                val fileId = "msg_$msgId"
                val next = if (isManifest) {
                    current.copy(
                        manifestFileId = fileId,
                        manifestMessageId = msgId,
                        totalEncryptedBytes = if (fileSize > 0 && current.parts.isEmpty()) fileSize else current.totalEncryptedBytes,
                        plainArchiveSha256 = checksum.ifBlank { current.plainArchiveSha256 }
                    )
                } else {
                    val pIdx = partNum.coerceAtLeast(1)
                    val partDesc = CloudPartDescriptor(
                        partIndex = pIdx,
                        totalParts = totParts.coerceAtLeast(1),
                        fileId = "FILE_${pIdx.toString().padStart(3, '0')}",
                        originalFileName = origName,
                        fileName = docName.ifBlank { "$origName.part${pIdx.toString().padStart(3, '0')}" },
                        telegramFileId = fileId,
                        telegramMessageId = msgId,
                        plainSizeBytes = docSize,
                        encryptedSizeBytes = docSize.takeIf { it > 0L } ?: fileSize,
                        encryptedSha256 = checksum,
                        categoryId = libCat.id,
                        backupDateUtc = dateUtc,
                        deviceId = devId,
                        status = "UPLOADED"
                    )
                    val mergedParts = (current.parts.filterNot { it.partIndex == partDesc.partIndex } + partDesc)
                        .sortedBy { it.partIndex }
                    current.copy(
                        parts = mergedParts,
                        totalEncryptedBytes = mergedParts.sumOf { it.encryptedSizeBytes }
                    )
                }
                if (next != current) {
                    indexMap[bId] = next
                    changed = true
                }
                }
                if (changed) {
                    writeLocalIndex(indexMap)
                    changed = false
                }
            }
            if (changed) {
                writeLocalIndex(indexMap)
            }
        }

        indexMap.values
            .sortedByDescending { it.createdAtMillis }
            .map { rec ->
                TelegramRemoteBackupSummary(
                    backupId = rec.backupId,
                    originalFileName = rec.originalFileName,
                    libraryCategoryId = rec.libraryCategoryId,
                    libraryCategories = rec.libraryCategories,
                    deviceId = rec.deviceId,
                    backupDateUtc = rec.backupDateUtc,
                    storagePeer = rec.storagePeer,
                    createdAtMillis = rec.createdAtMillis,
                    deviceName = rec.deviceName,
                    backupMode = rec.backupMode,
                    totalEncryptedBytes = rec.totalEncryptedBytes,
                    plainArchiveSizeBytes = rec.plainArchiveSizeBytes,
                    itemCount = rec.itemCount.coerceAtLeast(rec.parts.size),
                    categories = rec.categories,
                    manifestFileId = rec.manifestFileId,
                    manifestMessageId = rec.manifestMessageId,
                    parts = rec.parts,
                    plainArchiveSha256 = rec.plainArchiveSha256,
                    encryptedManifestBase64 = rec.encryptedManifestBase64,
                    verificationStatus = rec.verificationStatus
                )
            }
    }

    /**
     * Scans recent Saved Messages for the newest TeleVault Master Index (`TV_MASTER_INDEX` / `.tvidx`)
     * so a new phone can auto-detect and restore its encrypted vault index right after Telegram login.
     */
    suspend fun findMasterIndexInSavedMessages(
        sessionString: String
    ): Result<DetectedMasterIndexInfo?> = runCatching {
        require(sessionString.isNotBlank()) { "Telegram account is not signed in." }
        suspend fun parseCandidates(rawJson: String): DetectedMasterIndexInfo? {
            val arr = json.parseToJsonElement(rawJson).jsonArray
            var newest: DetectedMasterIndexInfo? = null
            for (el in arr) {
                val item = el.jsonObject
                val msgId = item["messageId"]?.jsonPrimitive?.longOrNull ?: continue
                val caption = item["caption"]?.jsonPrimitive?.content.orEmpty()
                val docName = item["fileName"]?.jsonPrimitive?.content.orEmpty()
                val docSize = item["fileSize"]?.jsonPrimitive?.longOrNull ?: 0L
                val msgDateSec = item["dateSec"]?.jsonPrimitive?.longOrNull ?: 0L

                val isMasterIndex = caption.contains(SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID) ||
                    caption.contains("TELEVAULT_MASTER_INDEX") ||
                    docName.endsWith(".tvidx", ignoreCase = true)
                if (!isMasterIndex) continue

                val meta = SavedMessagesCaptionFormatter.parseCaptionMetadata(caption)
                val candidate = DetectedMasterIndexInfo(
                    messageId = msgId,
                    fileId = "msg_$msgId",
                    fileName = docName.ifBlank { "televault_master_index.tvidx" },
                    fileSize = meta["FILE_SIZE"]?.toLongOrNull()?.takeIf { it > 0L } ?: docSize,
                    timestampMillis = msgDateSec * 1000L,
                    entryCount = meta["ENTRY_COUNT"]?.toIntOrNull() ?: 0,
                    deviceId = meta["DEVICE_ID"].orEmpty()
                )
                if (newest == null || candidate.messageId > newest.messageId) {
                    newest = candidate
                }
            }
            return newest
        }

        val recentReq = "{\"sessionString\":${json.encodeToString(sessionString)},\"limit\":100}"
        val recentBest = parseCandidates(invokeJsRpc("scanSavedMessagesHistory", recentReq, timeoutMs = 15_000L))
        if (recentBest != null) return@runCatching recentBest

        val queryReq = "{\"sessionString\":${json.encodeToString(sessionString)},\"limit\":25,\"query\":\"TV_MASTER_INDEX\"}"
        parseCandidates(invokeJsRpc("scanSavedMessagesHistory", queryReq, timeoutMs = 15_000L))
    }

    suspend fun searchSavedMessagesByBackupId(
        sessionString: String,
        backupId: String,
        categoryId: String = ""
    ): Result<SavedMessagesSearchResponse> = runCatching {
        val allBackups = listBackupsFromSavedMessages(sessionString).getOrThrow()
        val matched = allBackups.filter { b ->
            val idMatch = backupId.isBlank() || b.backupId.equals(backupId, ignoreCase = true)
            val catMatch = categoryId.isBlank() ||
                b.libraryCategoryId.equals(categoryId, ignoreCase = true) ||
                b.libraryCategories.any { it.equals(categoryId, ignoreCase = true) }
            idMatch && catMatch
        }

        val messages = mutableListOf<SavedMessagesSearchMessage>()
        for (b in matched) {
            val ordered = b.parts.sortedBy { it.partIndex }
            ordered.forEach { p ->
                messages += SavedMessagesSearchMessage(
                    messageId = p.telegramMessageId,
                    fileId = p.telegramFileId,
                    fileName = p.fileName,
                    fileSize = p.encryptedSizeBytes,
                    backupId = b.backupId,
                    category = b.libraryCategoryId,
                    originalFileName = b.originalFileName,
                    partNumber = p.partIndex,
                    totalParts = p.totalParts,
                    backupDate = b.backupDateUtc,
                    sha256Checksum = p.encryptedSha256,
                    deviceId = b.deviceId
                )
            }
            if (b.manifestMessageId > 0L) {
                messages += SavedMessagesSearchMessage(
                    messageId = b.manifestMessageId,
                    fileId = b.manifestFileId,
                    fileName = "${b.backupId}.manifest.scbak",
                    fileSize = 0L,
                    backupId = b.backupId,
                    category = b.libraryCategoryId,
                    originalFileName = b.originalFileName,
                    partNumber = 0,
                    totalParts = b.parts.size,
                    backupDate = b.backupDateUtc,
                    sha256Checksum = b.plainArchiveSha256,
                    deviceId = b.deviceId
                )
            }
        }

        SavedMessagesSearchResponse(
            ok = true,
            peer = "Saved Messages",
            backupId = backupId,
            category = categoryId,
            totalMatched = messages.size,
            messages = messages
        )
    }

    suspend fun downloadPartFromSavedMessages(
        sessionString: String,
        fileId: String,
        targetFile: File,
        resumeFromByte: Long = 0L,
        onBytesDownloaded: (Long) -> Unit = {}
    ): Result<File> = runCatching {
        require(sessionString.isNotBlank()) { "Telegram account is not signed in." }
        val msgId = fileId.removePrefix("msg_").toLongOrNull()
            ?: error("Invalid Saved Messages message identifier: $fileId")

        targetFile.parentFile?.mkdirs()
        if (resumeFromByte <= 0L && targetFile.exists()) {
            targetFile.delete()
        }

        val downloadId = "dl_" + UUID.randomUUID().toString().replace("-", "")
        val sink = ActiveDownloadSink(
            targetFile = targetFile,
            resumeFromByte = resumeFromByte,
            onProgress = onBytesDownloaded
        )
        activeDownloadSinks[downloadId] = sink
        try {
            val reqJson = buildString {
                append("{")
                append("\"sessionString\":${json.encodeToString(sessionString)},")
                append("\"messageId\":$msgId,")
                append("\"downloadId\":${json.encodeToString(downloadId)},")
                append("\"offsetBytes\":$resumeFromByte")
                append("}")
            }
            invokeJsRpc("downloadSavedMessagesDocument", reqJson, timeoutMs = 600_000L)
            sink.close()
            targetFile
        } finally {
            sink.close()
            activeDownloadSinks.remove(downloadId)
        }
    }

    suspend fun deleteBackupFromSavedMessages(
        sessionString: String,
        backupId: String,
        explicitMessageIds: List<Long> = emptyList()
    ): Result<Unit> = runCatching {
        val indexMap = readLocalIndex()
        val record = indexMap.remove(backupId)
        writeLocalIndex(indexMap)

        if (sessionString.isNotBlank()) {
            val msgIds = buildSet {
                addAll(explicitMessageIds.filter { it > 0L })
                if (record != null) {
                    if (record.manifestMessageId > 0L) add(record.manifestMessageId)
                    record.parts.forEach { if (it.telegramMessageId > 0L) add(it.telegramMessageId) }
                }
            }.toList()

            if (msgIds.isNotEmpty()) {
                val reqJson = buildString {
                    append("{\"sessionString\":${json.encodeToString(sessionString)},")
                    append("\"messageIds\":${json.encodeToString(msgIds)}}")
                }
                runCatching { invokeJsRpc("deleteSavedMessages", reqJson, timeoutMs = 15_000L) }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Embedded HTML Loader for Locally Bundled `teleproto` MTProto Engine
    // (Served offline from assets via shouldInterceptRequest — zero CDN URLs)
    // -------------------------------------------------------------------------

    private const val DIRECT_MTPROTO_HTML = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="color-scheme" content="light dark" />
<title>TeleVault Direct MTProto Bridge</title>
<style>html,body{margin:0;padding:0;background:transparent;}</style>
</head>
<body>
<script src="https://web.telegram.org/__televault_assets__/televault_teleproto.bundle.js"
  onerror="try { TeleVaultNativeBridge.onBridgeInitError('Unable to load bundled Telegram MTProto runtime.'); } catch (_) {}"></script>
</body>
</html>
"""
}
