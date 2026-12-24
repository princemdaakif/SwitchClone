package com.televault.aakif.backup

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory descriptor registry used by [TeleVaultStreamDataSource] so Media3 URIs
 * never leak encryption passwords or session tokens into logs or intent extras.
 */
data class TeleVaultStreamSession(
    val backupId: String,
    val originalFileName: String,
    val mimeType: String,
    val totalPlainSizeBytes: Long,
    val chunks: List<SeekableChunkDescriptor>,
    val backendUrl: String,
    val sessionToken: String,
    val password: CharArray,
    val maxCacheBytes: Long
)

object TeleVaultStreamRegistry {
    private val sessions = ConcurrentHashMap<String, TeleVaultStreamSession>()

    fun register(session: TeleVaultStreamSession): Uri {
        sessions[session.backupId] = session
        return Uri.Builder()
            .scheme("televault")
            .authority("stream")
            .appendPath(session.backupId)
            .build()
    }

    fun get(backupId: String): TeleVaultStreamSession? = sessions[backupId]

    fun clearSession(backupId: String) {
        sessions.remove(backupId)?.password?.fill('\u0000')
    }

    fun clearAll() {
        sessions.values.forEach { it.password.fill('\u0000') }
        sessions.clear()
    }
}

/**
 * Helper for non-Media3 built-in viewers (Photo, PDF, Text/Code) to transparently download,
 * decrypt, and cache a single or split cloud file into a bounded local cache file.
 */
object TeleVaultStreamHelper {
    suspend fun materializeToCacheFile(
        context: Context,
        telegramClient: TelegramCloudClient,
        backendUrl: String,
        sessionToken: String,
        backupId: String,
        originalFileName: String,
        chunks: List<SeekableChunkDescriptor>,
        password: CharArray,
        expectedSha256: String = "",
        parallelStreams: Int = 3,
        maxCacheBytes: Long = 500L * 1024L * 1024L,
        onProgress: (completed: Int, total: Int, status: String) -> Unit = { _, _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeName = originalFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file.bin" }
        val targetDir = File(VaultCacheManager.getStreamDir(context), "viewers").apply { mkdirs() }
        val outFile = File(targetDir, "${backupId}_$safeName")
        val expectedPlainSize = chunks.sumOf { it.plainLength }
        if (outFile.exists() && outFile.length() > 0L && (expectedPlainSize <= 0L || outFile.length() == expectedPlainSize)) {
            outFile.setLastModified(System.currentTimeMillis())
            return@withContext Result.success(outFile)
        }
        ParallelChunkDownloader.downloadDecryptAndMerge(
            context = context,
            telegramClient = telegramClient,
            backendUrl = backendUrl,
            sessionToken = sessionToken,
            backupId = backupId,
            chunks = chunks,
            password = password,
            outputFile = outFile,
            expectedPlainSha256 = expectedSha256,
            parallelStreams = parallelStreams,
            maxCacheBytes = maxCacheBytes,
            onProgress = onProgress
        )
    }
}

/**
 * Custom Media3 [DataSource] that enables direct in-app Video/Audio streaming and arbitrary
 * byte-range seeking over single or multi-part AES-256-GCM encrypted files stored in
 * Telegram Saved Messages.
 *
 * Features:
 * - O(log N) chunk lookup via [SeekableChunkCrypto.findChunkIndex]
 * - On-the-fly chunk decryption into [VaultCacheManager] bounded LRU cache
 * - Background sliding-window prefetcher (next 1–2 chunks ahead)
 * - Automatic Telegram FloodWait retry backoff
 */
@OptIn(UnstableApi::class)
class TeleVaultStreamDataSource(
    private val context: Context,
    private val telegramClient: TelegramCloudClient = TelegramCloudClient()
) : BaseDataSource(/* isNetwork = */ true) {

    private var currentUri: Uri? = null
    private var currentSession: TeleVaultStreamSession? = null
    private var currentPosition: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened: Boolean = false

    private var activeChunkIndex: Int = -1
    private var activeRaf: RandomAccessFile? = null

    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var prefetchJob: Job? = null

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        currentUri = uri
        val backupId = uri.lastPathSegment
            ?: throw IOException("Missing backupId in TeleVault stream URI: $uri")
        val session = TeleVaultStreamRegistry.get(backupId)
            ?: throw IOException("Stream session expired for $backupId. Re-open to decrypt.")

        if (session.chunks.isEmpty()) {
            throw IOException("No seekable chunks found for $backupId")
        }

        val ordered = session.chunks.sortedBy { it.chunkIndex }
        val totalLen = session.totalPlainSizeBytes.takeIf { it > 0L }
            ?: ordered.sumOf { it.plainLength }

        val startPos = dataSpec.position
        if (startPos < 0L || startPos > totalLen) {
            throw IOException("Invalid seek position $startPos for size $totalLen")
        }

        currentSession = session.copy(chunks = ordered, totalPlainSizeBytes = totalLen)
        currentPosition = startPos
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length.coerceAtMost(totalLen - startPos)
        } else {
            totalLen - startPos
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val session = currentSession ?: throw IOException("Stream closed")
        val chunkIdx = SeekableChunkCrypto.findChunkIndex(session.chunks, currentPosition)
        if (chunkIdx < 0) return C.RESULT_END_OF_INPUT

        val chunk = session.chunks[chunkIdx]
        val localOffset = currentPosition - chunk.plainOffset

        if (activeChunkIndex != chunkIdx || activeRaf == null) {
            closeActiveChunk()
            val plainFile = ensureChunkDecrypted(session, chunk)
            activeRaf = RandomAccessFile(plainFile, "r")
            activeChunkIndex = chunkIdx
            schedulePrefetch(session, chunkIdx)
        }

        val raf = activeRaf ?: throw IOException("Failed to open decrypted chunk #$chunkIdx")
        raf.seek(localOffset)

        val chunkRemaining = (chunk.plainLength - localOffset).coerceAtLeast(0L)
        val toRead = minOf(length.toLong(), bytesRemaining, chunkRemaining).toInt()
        if (toRead <= 0) return C.RESULT_END_OF_INPUT

        val readCount = raf.read(buffer, offset, toRead)
        if (readCount <= 0) return C.RESULT_END_OF_INPUT

        currentPosition += readCount
        bytesRemaining -= readCount
        bytesTransferred(readCount)
        return readCount
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        prefetchJob?.cancel()
        prefetchJob = null
        closeActiveChunk()
        currentSession = null
        currentUri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun closeActiveChunk() {
        runCatching { activeRaf?.close() }
        activeRaf = null
        activeChunkIndex = -1
    }

    private fun ensureChunkDecrypted(
        session: TeleVaultStreamSession,
        chunk: SeekableChunkDescriptor
    ): File {
        val plainFile = VaultCacheManager.getDecryptedChunkFile(context, session.backupId, chunk.chunkIndex)
        if (plainFile.exists() && plainFile.length() == chunk.plainLength) {
            plainFile.setLastModified(System.currentTimeMillis())
            return plainFile
        }
        synchronized(TeleVaultStreamDataSource::class.java) {
            if (plainFile.exists() && plainFile.length() == chunk.plainLength) {
                plainFile.setLastModified(System.currentTimeMillis())
                return plainFile
            }
            val encFile = VaultCacheManager.getEncryptedChunkTempFile(context, session.backupId, chunk.chunkIndex)
            val result = runBlocking {
                FloodWaitHelper.withFloodWaitRetry(maxAttempts = 4) {
                    telegramClient.downloadFileByIdWithRetry(
                        backendBaseUrl = session.backendUrl,
                        sessionToken = session.sessionToken,
                        fileId = chunk.telegramFileId,
                        outFile = encFile,
                        expectedSha256 = chunk.encryptedSha256.takeIf { it.isNotBlank() }
                    )
                }
            }
            result.getOrElse { err ->
                throw IOException("Failed to fetch chunk #${chunk.chunkIndex + 1}: ${err.message}", err)
            }
            SeekableChunkCrypto.decryptSingleChunkToFile(encFile, session.password, plainFile)
            runCatching { encFile.delete() }
            VaultCacheManager.trimCachesToLimit(context, session.maxCacheBytes)
            return plainFile
        }
    }

    private fun schedulePrefetch(session: TeleVaultStreamSession, currentChunkIndex: Int) {
        prefetchJob?.cancel()
        val ahead = listOf(currentChunkIndex + 1, currentChunkIndex + 2)
            .filter { it in session.chunks.indices }
        if (ahead.isEmpty()) return

        prefetchJob = prefetchScope.launch {
            for (nextIdx in ahead) {
                val chunk = session.chunks[nextIdx]
                val plainFile = VaultCacheManager.getDecryptedChunkFile(context, session.backupId, chunk.chunkIndex)
                if (plainFile.exists() && plainFile.length() == chunk.plainLength) continue
                runCatching {
                    ensureChunkDecrypted(session, chunk)
                }
            }
        }
    }

    class Factory(
        private val context: Context,
        private val telegramClient: TelegramCloudClient = TelegramCloudClient()
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            TeleVaultStreamDataSource(context.applicationContext, telegramClient)
    }
}
