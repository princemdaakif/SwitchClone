package com.televault.aakif.backup

import android.content.Context
import android.util.Base64
import com.televault.aakif.data.local.SettingsRepository
import com.televault.aakif.data.model.NetworkPerformanceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.spec.GCMParameterSpec

/**
 * Per-chunk seekable manifest descriptor enabling O(log N) random-access byte-range seeking
 * into multi-gigabyte AES-256-GCM split files without downloading earlier chunks.
 */
@Serializable
data class SeekableChunkDescriptor(
    val chunkIndex: Int, // 0-based index
    val plainOffset: Long,
    val plainLength: Long,
    val encryptedSizeBytes: Long,
    val saltBase64: String = "",
    val ivBase64: String = "",
    val iterations: Int = 120_000,
    val encryptedSha256: String = "",
    val telegramFileId: String = "",
    val telegramMessageId: Long = 0L
)

object FloodWaitHelper {
    private val FLOOD_REGEX = Regex("""(?:FLOOD_WAIT_|wait\s+of\s+)(\d+)""", RegexOption.IGNORE_CASE)

    fun parseWaitSeconds(errorMessage: String?): Long? {
        if (errorMessage.isNullOrBlank()) return null
        val match = FLOOD_REGEX.find(errorMessage) ?: return null
        return match.groupValues.getOrNull(1)?.toLongOrNull()?.coerceIn(1L, 120L)
    }

    suspend fun <T> withFloodWaitRetry(
        maxAttempts: Int = 4,
        onWaiting: (waitSeconds: Long) -> Unit = {},
        block: suspend () -> Result<T>
    ): Result<T> {
        var attempt = 0
        var lastErr: Throwable? = null
        while (attempt < maxAttempts) {
            attempt++
            val res = block()
            if (res.isSuccess) return res
            val err = res.exceptionOrNull()
            lastErr = err
            val floodSec = parseWaitSeconds(err?.message)
            val waitMs = if (floodSec != null) {
                onWaiting(floodSec)
                (floodSec + 1L) * 1000L
            } else {
                (attempt * 1500L).coerceAtMost(8000L)
            }
            if (attempt < maxAttempts) delay(waitMs)
        }
        return Result.failure(lastErr ?: IllegalStateException("Operation failed after $maxAttempts attempts"))
    }
}

object SeekableChunkCrypto {
    private const val STREAM_BUFFER_SIZE = 128 * 1024
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'C'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())

    /**
     * Reads only the 36-byte SCB1 header from [partFile] to capture per-chunk salt/IV/iterations
     * without loading the encrypted chunk into RAM.
     */
    fun inspectPartHeader(partFile: File): Triple<String, String, Int>? {
        if (!partFile.exists() || partFile.length() < 37L) return null
        return runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(partFile), 256)).use { dis ->
                val magic = ByteArray(4)
                dis.readFully(magic)
                if (!magic.contentEquals(MAGIC)) return@use null
                dis.readByte() // version
                val salt = ByteArray(SALT_LEN).also { dis.readFully(it) }
                val iv = ByteArray(IV_LEN).also { dis.readFully(it) }
                val iterations = dis.readInt()
                Triple(
                    Base64.encodeToString(salt, Base64.NO_WRAP),
                    Base64.encodeToString(iv, Base64.NO_WRAP),
                    iterations
                )
            }
        }.getOrNull()
    }

    /**
     * Builds seekable descriptors with exact cumulative byte offsets from ordered [CloudPartDescriptor]s.
     */
    fun buildFromParts(parts: List<CloudPartDescriptor>): List<SeekableChunkDescriptor> {
        var offset = 0L
        return parts.sortedBy { it.partIndex }.mapIndexed { idx, p ->
            val plainLen = p.plainSizeBytes.takeIf { it > 0L }
                ?: (p.encryptedSizeBytes - 64L).coerceAtLeast(1L)
            val desc = SeekableChunkDescriptor(
                chunkIndex = idx,
                plainOffset = offset,
                plainLength = plainLen,
                encryptedSizeBytes = p.encryptedSizeBytes,
                encryptedSha256 = p.encryptedSha256,
                telegramFileId = p.telegramFileId,
                telegramMessageId = p.telegramMessageId
            )
            offset += plainLen
            desc
        }
    }

    /**
     * Finds the chunk index containing [bytePosition] using binary search.
     */
    fun findChunkIndex(chunks: List<SeekableChunkDescriptor>, bytePosition: Long): Int {
        if (chunks.isEmpty()) return -1
        var lo = 0
        var hi = chunks.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = chunks[mid]
            val endExclusive = c.plainOffset + c.plainLength
            when {
                bytePosition < c.plainOffset -> hi = mid - 1
                bytePosition >= endExclusive -> lo = mid + 1
                else -> return mid
            }
        }
        return -1
    }

    /**
     * Decrypts a single SCB1 encrypted chunk file into [outPlainFile] using 128 KB streaming buffers.
     */
    fun decryptSingleChunkToFile(
        encryptedPartFile: File,
        password: CharArray,
        outPlainFile: File
    ): Long {
        require(encryptedPartFile.exists()) { "Missing encrypted chunk: ${encryptedPartFile.name}" }
        val tmp = File(outPlainFile.parentFile, "${outPlainFile.name}.tmp")
        var totalWritten = 0L
        val buffer = ByteArray(STREAM_BUFFER_SIZE)

        BufferedInputStream(FileInputStream(encryptedPartFile), STREAM_BUFFER_SIZE).use { rawIn ->
            val dis = DataInputStream(rawIn)
            val magic = ByteArray(4)
            dis.readFully(magic)
            require(magic.contentEquals(MAGIC)) { "Invalid chunk encryption header" }
            val version = dis.readByte()
            require(version.toInt() == 1) { "Unsupported chunk format version: $version" }
            val salt = ByteArray(SALT_LEN).also { dis.readFully(it) }
            val iv = ByteArray(IV_LEN).also { dis.readFully(it) }
            val iterations = dis.readInt()
            require(iterations in 10_000..1_000_000) { "Invalid PBKDF2 iterations" }

            val key = BackupCryptoEngine.deriveAesKey(password, salt, iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

            BufferedOutputStream(FileOutputStream(tmp), STREAM_BUFFER_SIZE).use { out ->
                CipherInputStream(rawIn, cipher).use { cis ->
                    var n = cis.read(buffer)
                    while (n != -1) {
                        out.write(buffer, 0, n)
                        totalWritten += n
                        n = cis.read(buffer)
                    }
                }
                out.flush()
            }
        }
        if (outPlainFile.exists()) outPlainFile.delete()
        if (!tmp.renameTo(outPlainFile)) {
            tmp.copyTo(outPlainFile, overwrite = true)
            tmp.delete()
        }
        outPlainFile.setLastModified(System.currentTimeMillis())
        return totalWritten
    }
}

@Serializable
data class DownloadCheckpoint(
    val backupId: String,
    val completedChunkIndices: Set<Int> = emptySet(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Downloads split encrypted chunks in parallel (adapted 1–4 concurrent streams) with FloodWait backoff,
 * resumable chunk checkpoints, decrypts each chunk to bounded cache, merges sequentially, and verifies whole-file SHA-256.
 */
object ParallelChunkDownloader {
    private const val MERGE_BUFFER_SIZE = 128 * 1024
    private val checkpointJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun checkpointFile(context: Context, backupId: String): File {
        val safe = backupId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dir = File(VaultCacheManager.getStreamDir(context), "checkpoints").apply { mkdirs() }
        return File(dir, "$safe.json")
    }

    private fun loadCheckpoint(file: File): DownloadCheckpoint? {
        if (!file.exists() || file.length() == 0L) return null
        return runCatching { checkpointJson.decodeFromString<DownloadCheckpoint>(file.readText()) }.getOrNull()
    }

    private fun saveCheckpointAtomic(file: File, checkpoint: DownloadCheckpoint) {
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(checkpointJson.encodeToString(checkpoint))
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    suspend fun downloadDecryptAndMerge(
        context: Context,
        telegramClient: TelegramCloudClient,
        backendUrl: String,
        sessionToken: String,
        backupId: String,
        chunks: List<SeekableChunkDescriptor>,
        password: CharArray,
        outputFile: File,
        expectedPlainSha256: String = "",
        parallelStreams: Int = 3,
        maxCacheBytes: Long = 500L * 1024L * 1024L,
        onProgress: (completedChunks: Int, totalChunks: Int, statusText: String) -> Unit = { _, _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(chunks.isNotEmpty()) { "No cloud chunks available for $backupId" }
            val ordered = chunks.sortedBy { it.chunkIndex }
            val currentSettings = runCatching { SettingsRepository(context).settingsFlow.first() }.getOrNull()
            val adaptive = NetworkAdaptationEngine.evaluate(
                context = context,
                mode = currentSettings?.networkMode ?: NetworkPerformanceMode.AUTO,
                lowDataMode = currentSettings?.lowDataMode ?: false,
                configuredStreams = parallelStreams
            )
            val effectiveStreams = minOf(parallelStreams, adaptive.parallelStreams).coerceIn(1, 4)
            val semaphore = Semaphore(effectiveStreams)
            val cpFile = checkpointFile(context, backupId)
            val completedSet = (loadCheckpoint(cpFile)?.completedChunkIndices ?: emptySet()).toMutableSet()
            var completed = 0

            val decryptedFiles = coroutineScope {
                ordered.map { chunk ->
                    async(Dispatchers.IO) {
                        val plainCacheFile = VaultCacheManager.getDecryptedChunkFile(context, backupId, chunk.chunkIndex)
                        if (plainCacheFile.exists() && plainCacheFile.length() == chunk.plainLength) {
                            plainCacheFile.setLastModified(System.currentTimeMillis())
                            synchronized(this@ParallelChunkDownloader) {
                                completedSet.add(chunk.chunkIndex)
                                completed++
                                onProgress(completed, ordered.size, "Resumed chunk $completed/${ordered.size}")
                            }
                            return@async plainCacheFile
                        }
                        semaphore.withPermit {
                            val encFile = VaultCacheManager.getEncryptedChunkTempFile(context, backupId, chunk.chunkIndex)
                            val chunkStartMs = System.currentTimeMillis()
                            val dl = FloodWaitHelper.withFloodWaitRetry(
                                maxAttempts = 4,
                                onWaiting = { sec ->
                                    onProgress(completed, ordered.size, "Telegram rate limit — resuming in ${sec}s...")
                                }
                            ) {
                                telegramClient.downloadFileByIdWithRetry(
                                    backendBaseUrl = backendUrl,
                                    sessionToken = sessionToken,
                                    fileId = chunk.telegramFileId,
                                    outFile = encFile,
                                    expectedSha256 = chunk.encryptedSha256.takeIf { it.isNotBlank() }
                                )
                            }
                            dl.getOrThrow()
                            val dlDurationMs = (System.currentTimeMillis() - chunkStartMs).coerceAtLeast(1L)
                            NetworkAdaptationEngine.recordTransferSample(
                                bytesTransferred = chunk.encryptedSizeBytes.coerceAtLeast(encFile.length()),
                                durationMs = dlDurationMs
                            )
                            SeekableChunkCrypto.decryptSingleChunkToFile(encFile, password, plainCacheFile)
                            runCatching { encFile.delete() }
                            synchronized(this@ParallelChunkDownloader) {
                                completedSet.add(chunk.chunkIndex)
                                saveCheckpointAtomic(
                                    cpFile,
                                    DownloadCheckpoint(
                                        backupId = backupId,
                                        completedChunkIndices = completedSet.toSet()
                                    )
                                )
                                completed++
                                onProgress(completed, ordered.size, "Downloaded & decrypted $completed/${ordered.size}")
                            }
                            plainCacheFile
                        }
                    }
                }.awaitAll()
            }

            onProgress(ordered.size, ordered.size, "Auto-merging ${ordered.size} part(s) & verifying SHA-256...")
            outputFile.parentFile?.mkdirs()
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(MERGE_BUFFER_SIZE)
            BufferedOutputStream(FileOutputStream(outputFile), MERGE_BUFFER_SIZE).use { fos ->
                decryptedFiles.forEach { chunkFile ->
                    BufferedInputStream(FileInputStream(chunkFile), MERGE_BUFFER_SIZE).use { fis ->
                        var n = fis.read(buffer)
                        while (n != -1) {
                            fos.write(buffer, 0, n)
                            digest.update(buffer, 0, n)
                            n = fis.read(buffer)
                        }
                    }
                }
                fos.flush()
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (expectedPlainSha256.isNotBlank() && !actualSha.equals(expectedPlainSha256, ignoreCase = true)) {
                outputFile.delete()
                error("Merged file SHA-256 verification failed!")
            }
            runCatching { cpFile.delete() }
            VaultCacheManager.trimCachesToLimit(context, maxCacheBytes)
            outputFile
        }
    }
}
