package com.televault.aakif.backup

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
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
        TeleVaultChunkPrefetchCoordinator.cancelSession(backupId)
        sessions.remove(backupId)?.password?.fill('\u0000')
    }

    fun clearAll() {
        TeleVaultChunkPrefetchCoordinator.cancelAll()
        sessions.values.forEach { it.password.fill('\u0000') }
        sessions.clear()
    }
}

/**
 * Computes a prioritized sliding window of chunk indices to prefetch around [currentChunkIndex].
 *
 * - Forward playback/seek prioritizes upcoming chunks (`+1, +2, +3`) plus the trailing chunk (`-1`).
 * - Backward seeks (e.g., `-10s` scrub) prioritize preceding chunks (`-1, -2`) plus `+1`.
 * - Opening at chunk 0 of a multi-part file also warms the final chunk so MP4 `moov` tail probes
 *   resolve without stalling playback.
 */
internal fun computeSlidingPrefetchWindow(
    currentChunkIndex: Int,
    totalChunks: Int,
    seekingBackward: Boolean,
    aheadCount: Int = 3,
    behindCount: Int = 1
): List<Int> {
    if (totalChunks <= 1 || currentChunkIndex !in 0 until totalChunks) return emptyList()
    val ordered = LinkedHashSet<Int>()

    if (seekingBackward) {
        for (delta in 1..behindCount.coerceAtLeast(2)) {
            val prev = currentChunkIndex - delta
            if (prev in 0 until totalChunks) ordered.add(prev)
        }
        val next = currentChunkIndex + 1
        if (next in 0 until totalChunks) ordered.add(next)
    } else {
        for (delta in 1..aheadCount) {
            val next = currentChunkIndex + delta
            if (next in 0 until totalChunks) ordered.add(next)
        }
        for (delta in 1..behindCount) {
            val prev = currentChunkIndex - delta
            if (prev in 0 until totalChunks) ordered.add(prev)
        }
    }

    // Warm the final chunk when opening at the start so MP4 tail moov-atom seeks feel instant
    if (currentChunkIndex == 0 && totalChunks > 1) {
        ordered.add(totalChunks - 1)
    }

    ordered.remove(currentChunkIndex)
    return ordered.toList()
}

/**
 * Shared coordinator that manages bounded concurrent downloads, per-chunk in-flight deduplication,
 * and sliding-window prefetching across Media3 [DataSource] instances during rapid seeks.
 *
 * Key guarantees:
 * - Foreground seeks NEVER block behind an unrelated background chunk download.
 * - If a user seeks onto a chunk already being prefetched, playback joins that exact in-flight
 *   download instead of aborting and restarting from byte 0.
 * - In-flight prefetches that fall outside the new sliding window are cancelled cooperatively so
 *   bandwidth immediately shifts to the new playback position.
 */
internal object TeleVaultChunkPrefetchCoordinator {
    private const val MAX_CONCURRENT_DOWNLOADS = 2
    private const val MAX_FLOOD_WAIT_ATTEMPTS = 4

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadSemaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)
    private val inFlight = ConcurrentHashMap<String, Deferred<File>>()
    private val chunkMutexes = ConcurrentHashMap<String, Mutex>()
    private val lastActiveChunk = ConcurrentHashMap<String, Int>()
    private val foregroundChunks = ConcurrentHashMap.newKeySet<String>()

    private fun chunkKey(backupId: String, chunkIndex: Int): String = "$backupId::$chunkIndex"

    fun isCached(context: Context, backupId: String, chunk: SeekableChunkDescriptor): Boolean {
        val plainFile = VaultCacheManager.getDecryptedChunkFile(context, backupId, chunk.chunkIndex)
        return plainFile.exists() && plainFile.length() == chunk.plainLength
    }

    /**
     * Ensures [chunk] is downloaded and decrypted to local cache at foreground priority.
     * Reuses an existing in-flight prefetch if one is already running for the exact same chunk.
     */
    suspend fun getOrFetchChunk(
        context: Context,
        telegramClient: TelegramCloudClient,
        session: TeleVaultStreamSession,
        chunk: SeekableChunkDescriptor,
        isForeground: Boolean
    ): File {
        val key = chunkKey(session.backupId, chunk.chunkIndex)
        val plainFile = VaultCacheManager.getDecryptedChunkFile(context, session.backupId, chunk.chunkIndex)
        if (plainFile.exists() && plainFile.length() == chunk.plainLength) {
            plainFile.setLastModified(System.currentTimeMillis())
            return plainFile
        }

        if (isForeground) foregroundChunks.add(key)
        return try {
            val deferred = startOrJoin(
                context = context,
                telegramClient = telegramClient,
                session = session,
                chunk = chunk,
                useSemaphore = !isForeground
            )
            deferred.await()
        } finally {
            if (isForeground) foregroundChunks.remove(key)
        }
    }

    /**
     * Shifts the sliding-window prefetch around [activeChunkIndex], cancelling stale prefetches
     * that lie outside the new window while preserving active foreground or still-relevant chunks.
     */
    fun updateSlidingWindow(
        context: Context,
        telegramClient: TelegramCloudClient,
        session: TeleVaultStreamSession,
        activeChunkIndex: Int
    ) {
        val prevChunk = lastActiveChunk.put(session.backupId, activeChunkIndex)
        val seekingBackward = prevChunk != null && activeChunkIndex < prevChunk

        val aheadCount = NetworkAdaptationEngine.currentPrefetchAheadChunks(context)
        val windowIndices = computeSlidingPrefetchWindow(
            currentChunkIndex = activeChunkIndex,
            totalChunks = session.chunks.size,
            seekingBackward = seekingBackward,
            aheadCount = aheadCount
        )
        val keepKeys = HashSet<String>(windowIndices.size + 1).apply {
            add(chunkKey(session.backupId, activeChunkIndex))
            windowIndices.forEach { idx ->
                add(chunkKey(session.backupId, session.chunks[idx].chunkIndex))
            }
        }

        // Cooperatively cancel background prefetches outside the active sliding window
        val prefix = "${session.backupId}::"
        inFlight.entries.forEach { (key, deferred) ->
            if (key.startsWith(prefix) && key !in keepKeys && key !in foregroundChunks) {
                deferred.cancel()
                inFlight.remove(key, deferred)
            }
        }

        // Launch prioritized prefetch for uncached chunks inside the window
        for (idx in windowIndices) {
            val chunk = session.chunks[idx]
            if (isCached(context, session.backupId, chunk)) continue
            startOrJoin(
                context = context,
                telegramClient = telegramClient,
                session = session,
                chunk = chunk,
                useSemaphore = true
            )
        }
    }

    fun cancelSession(backupId: String) {
        lastActiveChunk.remove(backupId)
        val prefix = "$backupId::"
        inFlight.entries.forEach { (key, deferred) ->
            if (key.startsWith(prefix)) {
                deferred.cancel()
                inFlight.remove(key, deferred)
                foregroundChunks.remove(key)
            }
        }
        chunkMutexes.keys.removeIf { it.startsWith(prefix) }
    }

    fun cancelAll() {
        lastActiveChunk.clear()
        foregroundChunks.clear()
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
        chunkMutexes.clear()
    }

    private fun startOrJoin(
        context: Context,
        telegramClient: TelegramCloudClient,
        session: TeleVaultStreamSession,
        chunk: SeekableChunkDescriptor,
        useSemaphore: Boolean
    ): Deferred<File> {
        val key = chunkKey(session.backupId, chunk.chunkIndex)
        inFlight[key]?.takeIf { it.isActive }?.let { return it }

        val created = scope.async {
            val mutex = chunkMutexes.computeIfAbsent(key) { Mutex() }
            mutex.withLock {
                val plainFile = VaultCacheManager.getDecryptedChunkFile(context, session.backupId, chunk.chunkIndex)
                if (plainFile.exists() && plainFile.length() == chunk.plainLength) {
                    plainFile.setLastModified(System.currentTimeMillis())
                    return@withLock plainFile
                }

                val work: suspend () -> File = {
                    val encFile = VaultCacheManager.getEncryptedChunkTempFile(context, session.backupId, chunk.chunkIndex)
                    try {
                        val fetchStartMs = System.currentTimeMillis()
                        val result = FloodWaitHelper.withFloodWaitRetry(maxAttempts = MAX_FLOOD_WAIT_ATTEMPTS) {
                            telegramClient.downloadFileByIdWithRetry(
                                backendBaseUrl = session.backendUrl,
                                sessionToken = session.sessionToken,
                                fileId = chunk.telegramFileId,
                                outFile = encFile,
                                expectedSha256 = chunk.encryptedSha256.takeIf { it.isNotBlank() }
                            )
                        }
                        result.getOrElse { err ->
                            throw IOException("Failed to fetch chunk #${chunk.chunkIndex + 1}: ${err.message}", err)
                        }
                        NetworkAdaptationEngine.recordTransferSample(
                            bytesTransferred = chunk.encryptedSizeBytes.coerceAtLeast(encFile.length()),
                            durationMs = (System.currentTimeMillis() - fetchStartMs).coerceAtLeast(1L)
                        )
                        SeekableChunkCrypto.decryptSingleChunkToFile(encFile, session.password, plainFile)
                        VaultCacheManager.trimCachesToLimit(context, session.maxCacheBytes)
                        plainFile
                    } finally {
                        runCatching { encFile.delete() }
                    }
                }

                if (useSemaphore) downloadSemaphore.withPermit { work() } else work()
            }
        }

        val existing = inFlight.putIfAbsent(key, created)
        if (existing != null && existing.isActive) {
            created.cancel()
            return existing
        }
        created.invokeOnCompletion {
            inFlight.remove(key, created)
        }
        return created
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
 * - Non-blocking per-chunk decryption into [VaultCacheManager] bounded LRU cache
 * - Seek-direction-aware sliding-window prefetching with in-flight deduplication
 * - Early MP4 tail (`moov`) warm-up on stream open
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
    private var activeLocalOffset: Long = -1L
    private var activeRaf: RandomAccessFile? = null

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

        val resolvedSession = session.copy(chunks = ordered, totalPlainSizeBytes = totalLen)
        currentSession = resolvedSession
        currentPosition = startPos
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length.coerceAtMost(totalLen - startPos)
        } else {
            totalLen - startPos
        }
        opened = true
        transferStarted(dataSpec)

        // Immediately warm the sliding window at open() so adjacent chunks start fetching before first read()
        val initialChunkIdx = SeekableChunkCrypto.findChunkIndex(ordered, startPos)
        if (initialChunkIdx >= 0) {
            TeleVaultChunkPrefetchCoordinator.updateSlidingWindow(
                context = context,
                telegramClient = telegramClient,
                session = resolvedSession,
                activeChunkIndex = initialChunkIdx
            )
        }
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!opened) throw IOException("Stream closed")
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val session = currentSession ?: throw IOException("Stream closed")
        val chunkIdx = SeekableChunkCrypto.findChunkIndex(session.chunks, currentPosition)
        if (chunkIdx < 0) return C.RESULT_END_OF_INPUT

        val chunk = session.chunks[chunkIdx]
        val localOffset = currentPosition - chunk.plainOffset

        if (activeChunkIndex != chunkIdx || activeRaf == null) {
            closeActiveChunk()
            // Shift sliding window immediately so next chunks prefetch in parallel while this chunk resolves
            TeleVaultChunkPrefetchCoordinator.updateSlidingWindow(
                context = context,
                telegramClient = telegramClient,
                session = session,
                activeChunkIndex = chunkIdx
            )
            val plainFile = try {
                runBlocking {
                    TeleVaultChunkPrefetchCoordinator.getOrFetchChunk(
                        context = context,
                        telegramClient = telegramClient,
                        session = session,
                        chunk = chunk,
                        isForeground = true
                    )
                }
            } catch (ce: CancellationException) {
                throw IOException("Stream read cancelled", ce)
            }
            activeRaf = RandomAccessFile(plainFile, "r")
            activeChunkIndex = chunkIdx
            activeLocalOffset = 0L
        }

        val raf = activeRaf ?: throw IOException("Failed to open decrypted chunk #$chunkIdx")
        if (activeLocalOffset != localOffset) {
            raf.seek(localOffset)
            activeLocalOffset = localOffset
        }

        val chunkRemaining = (chunk.plainLength - localOffset).coerceAtLeast(0L)
        val toRead = minOf(length.toLong(), bytesRemaining, chunkRemaining).toInt()
        if (toRead <= 0) return C.RESULT_END_OF_INPUT

        val readCount = raf.read(buffer, offset, toRead)
        if (readCount <= 0) return C.RESULT_END_OF_INPUT

        currentPosition += readCount
        activeLocalOffset += readCount
        bytesRemaining -= readCount
        bytesTransferred(readCount)
        return readCount
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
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
        activeLocalOffset = -1L
    }

    class Factory(
        private val context: Context,
        private val telegramClient: TelegramCloudClient = TelegramCloudClient()
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            TeleVaultStreamDataSource(context.applicationContext, telegramClient)
    }
}
