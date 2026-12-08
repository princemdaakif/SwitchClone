package com.example.transfer

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.example.data.clone.CloneDataHelpers
import com.example.data.local.TransferHistoryEntity
import com.example.data.local.TransferHistoryRepository
import com.example.data.model.TransferDirection
import com.example.data.model.TransferQueueItem
import com.example.data.model.TransferSessionStats
import com.example.data.model.TransferStatus
import com.example.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

@Serializable
private data class TransferFileHeader(
    val fileName: String,
    val category: String,
    val totalBytes: Long,
    val sha256: String,
    val isApk: Boolean = false,
    val cloneImportKind: String? = null
)

data class OutgoingPayload(
    val fileName: String,
    val category: String,
    val sizeBytes: Long,
    val pathOrUri: String,
    val isApk: Boolean = false,
    val cloneImportKind: String? = null
)

class TcpTransferEngine(
    private val context: Context,
    private val historyRepository: TransferHistoryRepository
) {
    companion object {
        const val DEFAULT_PORT = 8988
        private const val CHUNK_SIZE = 64 * 1024
        private const val MAGIC = 0x53574654 // "SWFT"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _queue = MutableStateFlow<List<TransferQueueItem>>(emptyList())
    val queue: StateFlow<List<TransferQueueItem>> = _queue.asStateFlow()

    private val _sessionStats = MutableStateFlow(TransferSessionStats())
    val sessionStats: StateFlow<TransferSessionStats> = _sessionStats.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var sendJob: Job? = null

    fun getReceiveRootFolder(): File {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val root = File(downloads, "SwitchClone")
        if (!root.exists()) root.mkdirs()
        return root
    }

    fun startServer(
        port: Int = DEFAULT_PORT,
        peerName: String = "Connected Sender",
        isPhoneClone: Boolean = false,
        onCloneItemImported: (String) -> Unit = {}
    ) {
        stopServer()
        _queue.value = emptyList()
        _sessionStats.value = TransferSessionStats(
            isActive = true,
            connectedPeerName = peerName,
            statusMessage = "Waiting for incoming files on port $port..."
        )

        serverJob = scope.launch {
            try {
                val ss = ServerSocket(port)
                serverSocket = ss
                val totalReceivedBytes = AtomicLong(0L)
                val sessionStartMs = System.currentTimeMillis()

                while (!ss.isClosed) {
                    val client = ss.accept()
                    launch {
                        handleIncomingClient(
                            socket = client,
                            peerName = peerName,
                            isPhoneClone = isPhoneClone,
                            totalReceivedCounter = totalReceivedBytes,
                            sessionStartMs = sessionStartMs,
                            onCloneItemImported = onCloneItemImported
                        )
                    }
                }
            } catch (_: CancellationException) {
                // Normal shutdown
            } catch (e: Exception) {
                _sessionStats.update {
                    it.copy(isActive = false, statusMessage = "Receiver stopped: ${e.message}")
                }
            }
        }
    }

    private suspend fun handleIncomingClient(
        socket: Socket,
        peerName: String,
        isPhoneClone: Boolean,
        totalReceivedCounter: AtomicLong,
        sessionStartMs: Long,
        onCloneItemImported: (String) -> Unit
    ) {
        socket.use { sock ->
            val input = DataInputStream(BufferedInputStream(sock.getInputStream(), CHUNK_SIZE))
            val output = DataOutputStream(BufferedOutputStream(sock.getOutputStream()))

            val magic = input.readInt()
            if (magic != MAGIC) return

            val headerBytesCount = input.readInt()
            if (headerBytesCount <= 0 || headerBytesCount > 1_000_000) return
            val headerBytes = ByteArray(headerBytesCount)
            input.readFully(headerBytes)
            val header = json.decodeFromString<TransferFileHeader>(headerBytes.decodeToString())

            val itemId = UUID.randomUUID().toString()
            val queueItem = TransferQueueItem(
                id = itemId,
                fileName = header.fileName,
                categoryLabel = header.category,
                totalBytes = header.totalBytes,
                status = TransferStatus.TRANSFERRING,
                sha256Checksum = header.sha256,
                isApk = header.isApk
            )
            _queue.update { it + queueItem }
            _sessionStats.update {
                it.copy(
                    isActive = true,
                    totalBytes = it.totalBytes + header.totalBytes,
                    statusMessage = "Receiving ${header.fileName}..."
                )
            }

            val targetDir = File(getReceiveRootFolder(), header.category.replace(" ", "_"))
            if (!targetDir.exists()) targetDir.mkdirs()
            val destFile = resolveUniqueFile(targetDir, header.fileName)

            val digest = MessageDigest.getInstance("SHA-256")
            var receivedForFile = 0L
            val buffer = ByteArray(CHUNK_SIZE)

            FileOutputStream(destFile).use { fos ->
                BufferedOutputStream(fos, CHUNK_SIZE).use { bos ->
                    while (receivedForFile < header.totalBytes) {
                        val toRead = minOf(CHUNK_SIZE.toLong(), header.totalBytes - receivedForFile).toInt()
                        val read = input.read(buffer, 0, toRead)
                        if (read == -1) break
                        bos.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        receivedForFile += read

                        val sessionTotalNow = totalReceivedCounter.addAndGet(read.toLong())
                        val elapsedSec = ((System.currentTimeMillis() - sessionStartMs) / 1000.0).coerceAtLeast(0.5)
                        val speed = (sessionTotalNow / elapsedSec).toLong()

                        _queue.update { list ->
                            list.map { item ->
                                if (item.id == itemId) {
                                    item.copy(bytesTransferred = receivedForFile)
                                } else {
                                    item
                                }
                            }
                        }
                        _sessionStats.update {
                            it.copy(
                                transferredBytes = sessionTotalNow,
                                speedBytesPerSec = speed
                            )
                        }
                    }
                    bos.flush()
                }
            }

            _queue.update { list ->
                list.map { if (it.id == itemId) it.copy(status = TransferStatus.VERIFYING_SHA256) else it }
            }

            val computedSha = digest.digest().joinToString("") { "%02x".format(it) }
            val verified = computedSha.equals(header.sha256, ignoreCase = true)

            if (verified) {
                output.writeUTF("ACK_OK")
                output.flush()
                // Run clone import helpers if applicable
                when (header.cloneImportKind) {
                    "CONTACTS" -> {
                        CloneDataHelpers.importContactsFromJson(context, destFile)
                        onCloneItemImported("Contacts")
                    }
                    "CALL_LOGS" -> {
                        CloneDataHelpers.importCallLogsFromJson(context, destFile)
                        onCloneItemImported("Call Logs")
                    }
                    "SMS" -> {
                        onCloneItemImported("SMS Backup")
                    }
                }
            } else {
                output.writeUTF("ACK_HASH_MISMATCH")
                output.flush()
            }

            val finalStatus = if (verified) TransferStatus.COMPLETED else TransferStatus.FAILED
            _queue.update { list ->
                list.map {
                    if (it.id == itemId) {
                        it.copy(
                            status = finalStatus,
                            checksumVerified = verified,
                            savedPath = destFile.absolutePath,
                            errorMessage = if (verified) null else "SHA-256 verification failed"
                        )
                    } else it
                }
            }

            historyRepository.recordTransfer(
                TransferHistoryEntity(
                    fileName = header.fileName,
                    category = header.category,
                    direction = TransferDirection.RECEIVE.name,
                    sizeBytes = header.totalBytes,
                    status = finalStatus.name,
                    peerName = peerName,
                    sha256Short = computedSha.take(12),
                    savedPath = destFile.absolutePath,
                    isPhoneClone = isPhoneClone
                )
            )
        }
    }

    fun startSending(
        hostIp: String,
        port: Int = DEFAULT_PORT,
        payloads: List<OutgoingPayload>,
        peerName: String,
        parallelThreads: Int = 3,
        isPhoneClone: Boolean = false,
        onComplete: () -> Unit = {}
    ) {
        sendJob?.cancel()
        val items = payloads.map { payload ->
            TransferQueueItem(
                id = UUID.randomUUID().toString(),
                fileName = payload.fileName,
                categoryLabel = payload.category,
                totalBytes = payload.sizeBytes,
                status = TransferStatus.QUEUED,
                isApk = payload.isApk
            )
        }
        val totalBytes = payloads.sumOf { it.sizeBytes }
        _queue.value = items
        _sessionStats.value = TransferSessionStats(
            isActive = true,
            totalBytes = totalBytes,
            connectedPeerName = peerName,
            statusMessage = "Connecting to $peerName ($hostIp)..."
        )

        sendJob = scope.launch {
            val semaphore = Semaphore(parallelThreads.coerceIn(1, 6))
            val sentCounter = AtomicLong(0L)
            val startMs = System.currentTimeMillis()

            val jobs = payloads.zip(items).map { (payload, queueItem) ->
                async {
                    semaphore.withPermit {
                        sendSinglePayloadWithRetry(
                            hostIp = hostIp,
                            port = port,
                            payload = payload,
                            queueItemId = queueItem.id,
                            peerName = peerName,
                            isPhoneClone = isPhoneClone,
                            totalBytes = totalBytes,
                            sentCounter = sentCounter,
                            startMs = startMs
                        )
                    }
                }
            }

            jobs.awaitAll()
            _sessionStats.update {
                it.copy(
                    isActive = false,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    statusMessage = "Transfer finished"
                )
            }
            onComplete()
        }
    }

    private suspend fun sendSinglePayloadWithRetry(
        hostIp: String,
        port: Int,
        payload: OutgoingPayload,
        queueItemId: String,
        peerName: String,
        isPhoneClone: Boolean,
        totalBytes: Long,
        sentCounter: AtomicLong,
        startMs: Long
    ) {
        var attempt = 0
        val maxRetries = 5
        var lastError: String? = null

        while (attempt < maxRetries) {
            // Respect pause state
            while (_sessionStats.value.isPaused) {
                _queue.update { list ->
                    list.map { if (it.id == queueItemId) it.copy(status = TransferStatus.PAUSED) else it }
                }
                delay(250)
            }

            val currentItem = _queue.value.firstOrNull { it.id == queueItemId }
            if (currentItem?.status == TransferStatus.CANCELLED) return

            try {
                if (attempt > 0) {
                    _sessionStats.update {
                        it.copy(
                            isReconnecting = true,
                            reconnectAttempt = attempt,
                            statusMessage = "Wi-Fi dropped. Reconnecting (attempt $attempt/$maxRetries)..."
                        )
                    }
                    delay(1200L * attempt)
                }

                val sha256 = openPayloadStream(payload.pathOrUri)?.use { Formatters.sha256(it) }
                    ?: throw IllegalStateException("Cannot read file ${payload.fileName}")

                _queue.update { list ->
                    list.map {
                        if (it.id == queueItemId) {
                            it.copy(
                                status = TransferStatus.TRANSFERRING,
                                sha256Checksum = sha256
                            )
                        } else it
                    }
                }

                Socket(hostIp, port).use { sock ->
                    sock.soTimeout = 15_000
                    val output = DataOutputStream(BufferedOutputStream(sock.getOutputStream(), CHUNK_SIZE))
                    val input = DataInputStream(BufferedInputStream(sock.getInputStream()))

                    val header = TransferFileHeader(
                        fileName = payload.fileName,
                        category = payload.category,
                        totalBytes = payload.sizeBytes,
                        sha256 = sha256,
                        isApk = payload.isApk,
                        cloneImportKind = payload.cloneImportKind
                    )
                    val headerBytes = json.encodeToString(header).encodeToByteArray()

                    output.writeInt(MAGIC)
                    output.writeInt(headerBytes.size)
                    output.write(headerBytes)

                    var bytesSentForFile = 0L
                    val buffer = ByteArray(CHUNK_SIZE)
                    openPayloadStream(payload.pathOrUri)?.use { fis ->
                        var read = fis.read(buffer)
                        while (read != -1) {
                            while (_sessionStats.value.isPaused) {
                                delay(250)
                            }
                            if (_queue.value.firstOrNull { it.id == queueItemId }?.status == TransferStatus.CANCELLED) {
                                return
                            }
                            output.write(buffer, 0, read)
                            bytesSentForFile += read

                            val totalNow = sentCounter.addAndGet(read.toLong())
                            val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000.0).coerceAtLeast(0.5)
                            val speed = (totalNow / elapsedSec).toLong()
                            val remainingBytes = (totalBytes - totalNow).coerceAtLeast(0L)
                            val eta = if (speed > 0L) remainingBytes / speed else 0L

                            _queue.update { list ->
                                list.map { item ->
                                    if (item.id == queueItemId) item.copy(bytesTransferred = bytesSentForFile) else item
                                }
                            }
                            _sessionStats.update {
                                it.copy(
                                    isReconnecting = false,
                                    reconnectAttempt = 0,
                                    transferredBytes = totalNow,
                                    speedBytesPerSec = speed,
                                    etaSeconds = eta,
                                    statusMessage = "Sending ${payload.fileName}"
                                )
                            }

                            read = fis.read(buffer)
                        }
                    }
                    output.flush()

                    _queue.update { list ->
                        list.map {
                            if (it.id == queueItemId) it.copy(status = TransferStatus.VERIFYING_SHA256) else it
                        }
                    }
                    val ack = input.readUTF()
                    val verified = ack == "ACK_OK"
                    val finalStatus = if (verified) TransferStatus.COMPLETED else TransferStatus.FAILED

                    _queue.update { list ->
                        list.map {
                            if (it.id == queueItemId) {
                                it.copy(
                                    status = finalStatus,
                                    checksumVerified = verified,
                                    errorMessage = if (verified) null else "Checksum mismatch on receiver"
                                )
                            } else it
                        }
                    }

                    historyRepository.recordTransfer(
                        TransferHistoryEntity(
                            fileName = payload.fileName,
                            category = payload.category,
                            direction = TransferDirection.SEND.name,
                            sizeBytes = payload.sizeBytes,
                            status = finalStatus.name,
                            peerName = peerName,
                            sha256Short = sha256.take(12),
                            savedPath = payload.pathOrUri,
                            isPhoneClone = isPhoneClone
                        )
                    )
                    return
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.message ?: "Connection interrupted"
                attempt++
            }
        }

        _queue.update { list ->
            list.map {
                if (it.id == queueItemId) {
                    it.copy(status = TransferStatus.FAILED, errorMessage = lastError ?: "Transfer failed")
                } else it
            }
        }
        historyRepository.recordTransfer(
            TransferHistoryEntity(
                fileName = payload.fileName,
                category = payload.category,
                direction = TransferDirection.SEND.name,
                sizeBytes = payload.sizeBytes,
                status = TransferStatus.FAILED.name,
                peerName = peerName,
                sha256Short = "failed",
                isPhoneClone = isPhoneClone
            )
        )
    }

    fun togglePause() {
        _sessionStats.update {
            val nextPaused = !it.isPaused
            it.copy(
                isPaused = nextPaused,
                statusMessage = if (nextPaused) "Transfer paused" else "Resuming transfer..."
            )
        }
    }

    fun cancelAll() {
        sendJob?.cancel()
        stopServer()
        _queue.update { list ->
            list.map {
                if (it.status == TransferStatus.COMPLETED) it else it.copy(status = TransferStatus.CANCELLED)
            }
        }
        _sessionStats.update {
            it.copy(
                isActive = false,
                isPaused = false,
                isReconnecting = false,
                speedBytesPerSec = 0L,
                statusMessage = "Transfer cancelled"
            )
        }
    }

    fun stopServer() {
        serverJob?.cancel()
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun openPayloadStream(pathOrUri: String): InputStream? {
        return if (pathOrUri.startsWith("content://")) {
            context.contentResolver.openInputStream(Uri.parse(pathOrUri))
        } else {
            val file = File(pathOrUri)
            if (file.exists() && file.canRead()) FileInputStream(file) else null
        }
    }

    private fun resolveUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.', fileName)
        val ext = fileName.substringAfterLast('.', "")
        var index = 1
        while (candidate.exists()) {
            val nextName = if (ext.isNotEmpty()) "${base}_$index.$ext" else "${base}_$index"
            candidate = File(dir, nextName)
            index++
        }
        return candidate
    }
}
