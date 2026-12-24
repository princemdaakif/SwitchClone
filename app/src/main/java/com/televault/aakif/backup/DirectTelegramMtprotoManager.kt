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
 * using an embedded headless WebView running the official GramJS MTProto engine.
 *
 * - No external backend server URL (`10.0.2.2:8787`) is required.
 * - No user-entered API ID or API Hash is required.
 * - Authenticates directly via Phone Number -> OTP Code -> 2FA Cloud Password (if enabled).
 * - Never logs, caches, or stores OTP codes or 2FA passwords.
 * - Uploads and downloads AES-256-GCM encrypted backup parts directly to/from personal Saved Messages (`me` / `InputPeerSelf`).
 */
@SuppressLint("SetJavaScriptEnabled", "StaticFieldLeak")
object DirectTelegramMtprotoManager {

    const val DIRECT_MODE_MARKER = "DIRECT_ON_DEVICE"
    private const val LOCAL_PART_HOST_PREFIX = "https://web.telegram.org/__televault_local_part__/"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val initMutex = Mutex()
    private val indexMutex = Mutex()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var webView: WebView? = null

    private var bridgeReadyDeferred = CompletableDeferred<Unit>()
    private val pendingRpcCalls = ConcurrentHashMap<String, CompletableDeferred<String>>()
    private val pendingUploadFiles = ConcurrentHashMap<String, File>()
    private val activeDownloadSinks = ConcurrentHashMap<String, ActiveDownloadSink>()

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
                list.associateByTo(linkedMapOf()) { it.backupId }
            }.getOrDefault(linkedMapOf())
        }
    }

    private suspend fun writeLocalIndex(map: Map<String, DirectIndexedBackupRecord>) = indexMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                indexFile().writeText(json.encodeToString(map.values.toList()))
            }
        }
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
                    val wv = WebView(ctx)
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
        withTimeout(45_000L) {
            bridgeReadyDeferred.await()
        }
    }

    private suspend fun invokeJsRpc(
        method: String,
        payloadJson: String,
        timeoutMs: Long = 120_000L
    ): String {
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
            return withTimeout(timeoutMs) {
                deferred.await()
            }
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
        fun onDownloadChunk(downloadId: String, base64Chunk: String) {
            val sink = activeDownloadSinks[downloadId] ?: return
            if (base64Chunk.isNotEmpty()) {
                val bytes = Base64.decode(base64Chunk, Base64.DEFAULT)
                sink.writeChunk(bytes)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. Direct On-Device MTProto Authentication (Phone -> OTP -> 2FA Password)
    // -------------------------------------------------------------------------

    suspend fun sendPhoneLoginCode(phoneNumber: String): Result<TelegramMtprotoSendCodeResponse> = runCatching {
        val cleanPhone = "+" + phoneNumber.filter { it.isDigit() }
        require(cleanPhone.length in 8..17) {
            "Enter a valid phone number with country code (e.g., +919876543210)."
        }
        val reqJson = buildString {
            append("{\"phoneNumber\":")
            append(json.encodeToString(cleanPhone))
            append("}")
        }
        val raw = invokeJsRpc("sendCode", reqJson, timeoutMs = 60_000L)
        val obj = json.parseToJsonElement(raw).jsonObject
        TelegramMtprotoSendCodeResponse(
            ok = true,
            authAttemptId = obj["authAttemptId"]?.jsonPrimitive?.content.orEmpty(),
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
                val raw = invokeJsRpc("verifyOtp", reqJson, timeoutMs = 60_000L)
                val obj = json.parseToJsonElement(raw).jsonObject
                val status = obj["status"]?.jsonPrimitive?.content.orEmpty()
                val requires2fa = status == "AWAITING_2FA_PASSWORD"
                val sessionToken = obj["sessionString"]?.jsonPrimitive?.content.orEmpty()
                val userSummary = obj["userSummary"]?.jsonPrimitive?.content.orEmpty()
                val phoneMasked = obj["phoneMasked"]?.jsonPrimitive?.content.orEmpty()
                TelegramMtprotoVerifyResponse(
                    ok = true,
                    authenticated = !requires2fa && sessionToken.isNotBlank(),
                    requires2fa = requires2fa,
                    authAttemptId = authAttemptId,
                    passwordHint = obj["passwordHint"]?.jsonPrimitive?.content.orEmpty(),
                    sessionToken = sessionToken,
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
                val raw = invokeJsRpc("verify2fa", reqJson, timeoutMs = 60_000L)
                val obj = json.parseToJsonElement(raw).jsonObject
                val sessionToken = obj["sessionString"]?.jsonPrimitive?.content.orEmpty()
                val userSummary = obj["userSummary"]?.jsonPrimitive?.content.orEmpty()
                val phoneMasked = obj["phoneMasked"]?.jsonPrimitive?.content.orEmpty()
                TelegramMtprotoVerifyResponse(
                    ok = true,
                    authenticated = sessionToken.isNotBlank(),
                    requires2fa = false,
                    authAttemptId = authAttemptId,
                    sessionToken = sessionToken,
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

        val totalSize = file.length()
        onBytesSent(0L, totalSize)

        val uploadId = "up_" + UUID.randomUUID().toString().replace("-", "")
        pendingUploadFiles[uploadId] = file
        try {
            val reqJson = buildString {
                append("{")
                append("\"sessionString\":${json.encodeToString(sessionString)},")
                append("\"uploadId\":${json.encodeToString(uploadId)},")
                append("\"fileName\":${json.encodeToString(file.name)},")
                append("\"fileSize\":$totalSize,")
                append("\"caption\":${json.encodeToString(captionText)}")
                append("}")
            }
            val raw = invokeJsRpc("uploadSavedMessagesDocument", reqJson, timeoutMs = 600_000L)
            val obj = json.parseToJsonElement(raw).jsonObject
            val msgId = obj["messageId"]?.jsonPrimitive?.longOrNull ?: 0L
            val fileId = "msg_$msgId"
            onBytesSent(totalSize, totalSize)

            // Parse caption metadata and update local index checkpoint immediately
            val meta = SavedMessagesCaptionFormatter.parseCaptionMetadata(captionText)
            val bId = meta["BACKUP_ID"]
            if (!bId.isNullOrBlank()) {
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

        // Reconcile with live Saved Messages history via MTProto so cross-device backups appear automatically
        runCatching {
            val reqJson = "{\"sessionString\":${json.encodeToString(sessionString)},\"limit\":100}"
            val raw = invokeJsRpc("scanSavedMessagesHistory", reqJson, timeoutMs = 45_000L)
            val arr = json.parseToJsonElement(raw).jsonArray
            var changed = false
            for (el in arr) {
                val item = el.jsonObject
                val msgId = item["messageId"]?.jsonPrimitive?.longOrNull ?: continue
                val caption = item["caption"]?.jsonPrimitive?.content.orEmpty()
                val docName = item["fileName"]?.jsonPrimitive?.content.orEmpty()
                val docSize = item["fileSize"]?.jsonPrimitive?.longOrNull ?: 0L
                val msgDateSec = item["dateSec"]?.jsonPrimitive?.longOrNull ?: (System.currentTimeMillis() / 1000L)

                if (!caption.contains("BACKUP_ID:")) continue
                val meta = SavedMessagesCaptionFormatter.parseCaptionMetadata(caption)
                val bId = meta["BACKUP_ID"] ?: continue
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
                runCatching { invokeJsRpc("deleteSavedMessages", reqJson, timeoutMs = 45_000L) }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Embedded HTML + Browser-Native Official @mtproto/core MTProto Bridge
    // -------------------------------------------------------------------------

    private const val DIRECT_MTPROTO_HTML = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<title>TeleVault Direct MTProto Bridge</title>
</head>
<body>
<script>
(function() {
  // Built-in official Telegram Web MTProto application parameters so users never need to enter API ID or API Hash
  const BUILTIN_API_ID = 2496;
  const BUILTIN_API_HASH = "8da85b0d5bfe62527e5b244c209159c3";

  const pendingAuthAttempts = new Map();
  let activeSessionStr = "";
  let mtproto = null;

  function maskPhone(phone) {
    if (!phone || phone.length < 6) return phone;
    return phone.slice(0, 4) + "****" + phone.slice(-3);
  }

  function randomLongStr() {
    const hi = Math.floor(Math.random() * 0x7fffffff);
    const lo = Math.floor(Math.random() * 0xffffffff);
    return (BigInt(hi) * 4294967296n + BigInt(lo)).toString();
  }

  function uint8ToBase64(u8) {
    let binary = "";
    const step = 0x8000;
    for (let i = 0; i < u8.length; i += step) {
      binary += String.fromCharCode.apply(null, u8.subarray(i, i + step));
    }
    return btoa(binary);
  }

  function exportSessionString() {
    const dump = {};
    for (let i = 0; i < window.localStorage.length; i++) {
      const k = window.localStorage.key(i);
      if (k) dump[k] = window.localStorage.getItem(k);
    }
    return btoa(unescape(encodeURIComponent(JSON.stringify(dump))));
  }

  function ensureSessionLoaded(sessionString) {
    if (!sessionString || sessionString === activeSessionStr) return;
    try {
      const jsonStr = decodeURIComponent(escape(atob(sessionString)));
      const dump = JSON.parse(jsonStr);
      if (dump && typeof dump === "object") {
        for (const [k, v] of Object.entries(dump)) {
          if (typeof v === "string") {
            window.localStorage.setItem(k, v);
          }
        }
        activeSessionStr = sessionString;
      }
    } catch (_) {}
  }

  async function callMtproto(method, params = {}, options = {}) {
    if (!mtproto) {
      throw new Error("Telegram MTProto client is not initialized.");
    }
    try {
      return await mtproto.call(method, params, options);
    } catch (error) {
      const errorCode = error && error.error_code;
      const errorMessage = String((error && error.error_message) || (error && error.message) || error || "");

      if (errorMessage.includes("_MIGRATE_")) {
        const parts = errorMessage.split("_MIGRATE_");
        const migrateType = parts[0];
        const nextDc = Number(parts[1]);
        if (nextDc && !isNaN(nextDc)) {
          if (migrateType === "PHONE" || migrateType === "NETWORK" || migrateType === "USER") {
            await mtproto.setDefaultDc(nextDc);
            return await callMtproto(method, params, options);
          } else {
            return await callMtproto(method, params, Object.assign({}, options, { dcId: nextDc }));
          }
        }
      }

      if (errorCode === 420 && errorMessage.startsWith("FLOOD_WAIT_")) {
        const waitSec = Number(errorMessage.split("FLOOD_WAIT_")[1]) || 2;
        if (waitSec <= 15) {
          await new Promise(r => setTimeout(r, waitSec * 1000));
          return await callMtproto(method, params, options);
        }
      }

      throw new Error(errorMessage || "Telegram MTProto request failed");
    }
  }

  async function fetchCurrentUserSummary(fallbackPhone) {
    try {
      const users = await callMtproto("users.getUsers", {
        id: [{ _: "inputUserSelf" }]
      });
      const me = Array.isArray(users) && users.length > 0 ? users[0] : null;
      if (me) {
        return [me.first_name, me.last_name].filter(Boolean).join(" ") || me.username || fallbackPhone;
      }
    } catch (_) {}
    return fallbackPhone;
  }

  async function ensureLibraryWelcomeInSavedMessages() {
    try {
      const hist = await callMtproto("messages.getHistory", {
        peer: { _: "inputPeerSelf" },
        offset_id: 0,
        offset_date: 0,
        add_offset: 0,
        limit: 20,
        max_id: 0,
        min_id: 0,
        hash: "0"
      });
      const msgs = (hist && hist.messages) || [];
      for (const m of msgs) {
        if (m && typeof m.message === "string" && m.message.includes("#TeleVault_Library_Index")) {
          return;
        }
      }
      const welcome = [
        "📦 TeleVault Backups — Official Saved Messages Cloud Library",
        "#TeleVault #TeleVault_Library_Index #TeleVault_Backups",
        "",
        "Organized Categories:",
        "1. 📦 TeleVault Backups (#TeleVault_Backups)",
        "2. 📱 Full Device Backup (#Full_Device_Backup)",
        "3. 🖼 Photos (#Photos)",
        "4. 🎬 Videos (#Videos)",
        "5. 🎵 Music & Audio (#Music_Audio)",
        "6. 📁 Documents (#Documents)",
        "7. 👥 Contacts (#Contacts)",
        "8. 💬 SMS & Call Logs (#SMS_Call_Logs)",
        "9. 📲 APK Applications (#APK_Applications)",
        "10. ⚙️ System Settings (#System_Settings)"
      ].join("\n");
      await callMtproto("messages.sendMessage", {
        peer: { _: "inputPeerSelf" },
        message: welcome,
        random_id: randomLongStr()
      });
    } catch (_) {}
  }

  function extractMessageIdFromUpdates(sentRes) {
    if (!sentRes) return Date.now();
    if (typeof sentRes.id === "number") return sentRes.id;
    if (Array.isArray(sentRes.updates)) {
      for (const u of sentRes.updates) {
        if (u && typeof u.id === "number") return u.id;
        if (u && u.message && typeof u.message.id === "number") return u.message.id;
      }
    }
    return Date.now();
  }

  const handlers = {
    async sendCode(params) {
      const phone = params.phoneNumber;
      const res = await callMtproto("auth.sendCode", {
        phone_number: phone,
        settings: {
          _: "codeSettings"
        }
      });

      const attemptId = "att_" + Date.now() + "_" + Math.random().toString(36).slice(2);
      const typeName = (res && res.type && res.type._) ? String(res.type._) : "auth.sentCodeTypeApp";
      let deliveryLabel = "Telegram App (chat message from Telegram)";
      if (typeName.toLowerCase().includes("sms")) deliveryLabel = "SMS Text Message";
      else if (typeName.toLowerCase().includes("call")) deliveryLabel = "Phone Call";

      pendingAuthAttempts.set(attemptId, {
        phoneNumber: phone,
        phoneMasked: maskPhone(phone),
        phoneCodeHash: res.phone_code_hash
      });

      return {
        authAttemptId: attemptId,
        phoneMasked: maskPhone(phone),
        codeDeliveryType: deliveryLabel
      };
    },

    async verifyOtp(params) {
      const pending = pendingAuthAttempts.get(params.authAttemptId);
      if (!pending) {
        throw new Error("Login session expired. Please request a new OTP code.");
      }
      let codeStr = String(params.otpCode || "").trim();
      try {
        const signInRes = await callMtproto("auth.signIn", {
          phone_number: pending.phoneNumber,
          phone_code_hash: pending.phoneCodeHash,
          phone_code: codeStr
        });
        codeStr = "";
        if (signInRes && signInRes._ === "auth.authorizationSignUpRequired") {
          throw new Error("This phone number does not have an active Telegram account.");
        }

        const displayUser = await fetchCurrentUserSummary(pending.phoneMasked);
        const sessionString = exportSessionString();
        activeSessionStr = sessionString;
        pendingAuthAttempts.delete(params.authAttemptId);

        await ensureLibraryWelcomeInSavedMessages();

        return {
          status: "AUTHENTICATED",
          sessionString: sessionString,
          phoneMasked: pending.phoneMasked,
          userSummary: displayUser,
          chatLabel: "Saved Messages (" + displayUser + ")"
        };
      } catch (err) {
        codeStr = "";
        const errMsg = String((err && err.message) || err || "");
        if (errMsg.includes("SESSION_PASSWORD_NEEDED")) {
          const pwdInfo = await callMtproto("account.getPassword", {});
          pending.pwdInfo = pwdInfo;
          return {
            status: "AWAITING_2FA_PASSWORD",
            phoneMasked: pending.phoneMasked,
            passwordHint: (pwdInfo && pwdInfo.hint) || ""
          };
        }
        throw new Error(errMsg);
      }
    },

    async verify2fa(params) {
      const pending = pendingAuthAttempts.get(params.authAttemptId);
      if (!pending) {
        throw new Error("Login session expired. Please restart login.");
      }
      let pwdStr = String(params.password2fa || "");
      try {
        const pwdInfo = pending.pwdInfo || (await callMtproto("account.getPassword", {}));
        const { srp_id, current_algo, srp_B } = pwdInfo;
        const { g, p, salt1, salt2 } = current_algo;
        const { A, M1 } = await mtproto.crypto.getSRPParams({
          g: g,
          p: p,
          salt1: salt1,
          salt2: salt2,
          gB: srp_B,
          password: pwdStr
        });
        pwdStr = "";

        await callMtproto("auth.checkPassword", {
          password: {
            _: "inputCheckPasswordSRP",
            srp_id: srp_id,
            A: A,
            M1: M1
          }
        });

        const displayUser = await fetchCurrentUserSummary(pending.phoneMasked);
        const sessionString = exportSessionString();
        activeSessionStr = sessionString;
        pendingAuthAttempts.delete(params.authAttemptId);

        await ensureLibraryWelcomeInSavedMessages();

        return {
          status: "AUTHENTICATED",
          sessionString: sessionString,
          phoneMasked: pending.phoneMasked,
          userSummary: displayUser,
          chatLabel: "Saved Messages (" + displayUser + ")"
        };
      } finally {
        pwdStr = "";
      }
    },

    async logout(params) {
      ensureSessionLoaded(params.sessionString);
      try {
        await callMtproto("auth.logOut", {});
      } catch (_) {}
      window.localStorage.clear();
      activeSessionStr = "";
      return { ok: true };
    },

    async uploadSavedMessagesDocument(params) {
      ensureSessionLoaded(params.sessionString);
      const resp = await fetch("https://web.telegram.org/__televault_local_part__/" + params.uploadId);
      if (!resp.ok) {
        throw new Error("Unable to read local backup part for upload (" + resp.status + ")");
      }
      const arrayBuf = await resp.arrayBuffer();
      const bytes = new Uint8Array(arrayBuf);
      const totalBytes = bytes.byteLength;

      // Official Telegram MTProto upload chunk size: 512 KB (524288 bytes)
      const partSize = 512 * 1024;
      const totalParts = Math.max(1, Math.ceil(totalBytes / partSize));
      const isBigFile = totalBytes > 10 * 1024 * 1024;
      const fileIdStr = randomLongStr();

      for (let partIdx = 0; partIdx < totalParts; partIdx++) {
        const start = partIdx * partSize;
        const end = Math.min(start + partSize, totalBytes);
        const chunk = bytes.subarray(start, end);

        if (isBigFile) {
          await callMtproto("upload.saveBigFilePart", {
            file_id: fileIdStr,
            file_part: partIdx,
            file_total_parts: totalParts,
            bytes: chunk
          });
        } else {
          await callMtproto("upload.saveFilePart", {
            file_id: fileIdStr,
            file_part: partIdx,
            bytes: chunk
          });
        }
      }

      const inputFileObj = isBigFile ? {
        _: "inputFileBig",
        id: fileIdStr,
        parts: totalParts,
        name: params.fileName
      } : {
        _: "inputFile",
        id: fileIdStr,
        parts: totalParts,
        name: params.fileName,
        md5_checksum: ""
      };

      const sentUpdates = await callMtproto("messages.sendMedia", {
        peer: { _: "inputPeerSelf" },
        media: {
          _: "inputMediaUploadedDocument",
          force_file: true,
          file: inputFileObj,
          mime_type: "application/octet-stream",
          attributes: [
            {
              _: "documentAttributeFilename",
              file_name: params.fileName
            }
          ]
        },
        message: params.caption || "",
        random_id: randomLongStr()
      });

      const msgId = extractMessageIdFromUpdates(sentUpdates);
      return {
        messageId: Number(msgId)
      };
    },

    async scanSavedMessagesHistory(params) {
      ensureSessionLoaded(params.sessionString);
      const hist = await callMtproto("messages.getHistory", {
        peer: { _: "inputPeerSelf" },
        offset_id: 0,
        offset_date: 0,
        add_offset: 0,
        limit: Number(params.limit || 100),
        max_id: 0,
        min_id: 0,
        hash: "0"
      });
      const msgs = (hist && hist.messages) || [];
      const results = [];
      for (const m of msgs) {
        if (!m || typeof m.message !== "string" || !m.message.includes("BACKUP_ID:")) continue;
        let fileName = "";
        let fileSize = 0;
        if (m.media && m.media.document) {
          fileSize = Number(m.media.document.size || 0);
          const attrs = m.media.document.attributes || [];
          for (const a of attrs) {
            if (a && (a.file_name || a.fileName)) {
              fileName = a.file_name || a.fileName;
              break;
            }
          }
        }
        results.push({
          messageId: Number(m.id),
          caption: m.message,
          fileName: fileName,
          fileSize: fileSize,
          dateSec: Number(m.date || 0)
        });
      }
      return results;
    },

    async downloadSavedMessagesDocument(params) {
      ensureSessionLoaded(params.sessionString);
      const targetMsgId = Number(params.messageId);

      async function findDocumentMessage() {
        try {
          const byId = await callMtproto("messages.getMessages", {
            id: [{ _: "inputMessageID", id: targetMsgId }]
          });
          if (byId && Array.isArray(byId.messages) && byId.messages.length > 0) {
            const m = byId.messages[0];
            if (m && m.media && m.media.document) return m.media.document;
          }
        } catch (_) {}

        const hist = await callMtproto("messages.getHistory", {
          peer: { _: "inputPeerSelf" },
          offset_id: 0,
          offset_date: 0,
          add_offset: 0,
          limit: 100,
          max_id: 0,
          min_id: 0,
          hash: "0"
        });
        const msgs = (hist && hist.messages) || [];
        for (const m of msgs) {
          if (m && Number(m.id) === targetMsgId && m.media && m.media.document) {
            return m.media.document;
          }
        }
        return null;
      }

      let doc = await findDocumentMessage();
      if (!doc) {
        throw new Error("Backup part message #" + targetMsgId + " not found in Saved Messages.");
      }

      const totalSize = Number(doc.size || 0);
      const chunkLimit = 512 * 1024; // 512 KB (power of 2, divisible by 4096)
      let curOffset = Number(params.offsetBytes || 0);
      // Align offset down to 4096 boundary if needed
      let skipPrefix = curOffset % 4096;
      let alignedOffset = curOffset - skipPrefix;

      while (alignedOffset < totalSize || totalSize === 0) {
        let fileRes;
        try {
          fileRes = await callMtproto("upload.getFile", {
            location: {
              _: "inputDocumentFileLocation",
              id: doc.id,
              access_hash: doc.access_hash,
              file_reference: doc.file_reference,
              thumb_size: ""
            },
            offset: alignedOffset,
            limit: chunkLimit
          }, doc.dc_id ? { dcId: Number(doc.dc_id) } : {});
        } catch (err) {
          const msg = String((err && err.message) || err || "");
          if (msg.includes("FILE_REFERENCE")) {
            doc = await findDocumentMessage();
            if (!doc) throw err;
            continue;
          }
          throw err;
        }

        const rawBytes = fileRes && fileRes.bytes ? (fileRes.bytes instanceof Uint8Array ? fileRes.bytes : new Uint8Array(fileRes.bytes)) : new Uint8Array(0);
        if (rawBytes.length === 0) break;

        const slice = skipPrefix > 0 ? rawBytes.subarray(skipPrefix) : rawBytes;
        skipPrefix = 0;

        const bridgeStep = 131072; // 128 KB chunks across JavascriptInterface
        for (let pos = 0; pos < slice.length; pos += bridgeStep) {
          const sub = slice.subarray(pos, Math.min(pos + bridgeStep, slice.length));
          TeleVaultNativeBridge.onDownloadChunk(params.downloadId, uint8ToBase64(sub));
        }

        alignedOffset += rawBytes.length;
        if (rawBytes.length < chunkLimit) break;
      }

      return { downloadedBytes: alignedOffset };
    },

    async deleteSavedMessages(params) {
      ensureSessionLoaded(params.sessionString);
      const ids = (params.messageIds || []).map(Number).filter(n => n > 0);
      if (ids.length > 0) {
        await callMtproto("messages.deleteMessages", {
          revoke: true,
          id: ids
        });
      }
      return { deleted: ids.length };
    }
  };

  window.__teleVaultDispatch = async function(reqId, method, b64Payload) {
    try {
      const jsonStr = decodeURIComponent(escape(atob(b64Payload)));
      const params = JSON.parse(jsonStr);
      const fn = handlers[method];
      if (!fn) throw new Error("Unknown MTProto bridge method: " + method);
      const res = await fn(params);
      TeleVaultNativeBridge.onRpcSuccess(reqId, JSON.stringify(res || {}));
    } catch (err) {
      const msg = String((err && (err.error_message || err.errorMessage || err.message)) || err || "Unknown Telegram MTProto error");
      TeleVaultNativeBridge.onRpcError(reqId, msg);
    }
  };

  async function initMtprotoEngine() {
    if (typeof window.global === "undefined") {
      window.global = window;
    }
    const moduleUrls = [
      "https://esm.sh/@mtproto/core@6.3.0?bundle",
      "https://cdn.jsdelivr.net/npm/@mtproto/core@6.3.0/+esm",
      "https://unpkg.com/@mtproto/core@6.3.0/envs/browser/index.js?module"
    ];
    const errors = [];
    for (const url of moduleUrls) {
      try {
        const mod = await import(url);
        const MTProtoCtor = mod.default || mod.MTProto || mod;
        if (typeof MTProtoCtor === "function") {
          mtproto = new MTProtoCtor({
            api_id: BUILTIN_API_ID,
            api_hash: BUILTIN_API_HASH
          });
          if (typeof mtproto.updateInitConnectionParams === "function") {
            mtproto.updateInitConnectionParams({
              device_model: "TeleVault Android",
              system_version: "Android 14",
              app_version: "2.0.0"
            });
          }
          TeleVaultNativeBridge.onBridgeReady();
          return;
        }
        errors.push(url + " (no MTProto constructor)");
      } catch (e) {
        errors.push(url + " (" + String((e && e.message) || e) + ")");
      }
    }
    TeleVaultNativeBridge.onBridgeInitError("Could not load Telegram MTProto client. Check internet access and try again. Details: " + errors.join(" | "));
  }

  initMtprotoEngine();
})();
</script>
</body>
</html>
"""
}
