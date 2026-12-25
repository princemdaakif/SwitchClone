package com.televault.aakif.backup

import com.televault.aakif.util.Formatters
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedArchivePart(
    val partIndex: Int,
    val totalParts: Int,
    val file: File,
    val plainSizeBytes: Long,
    val sizeBytes: Long,
    val encryptedSha256: String
)

object BackupCryptoEngine {

    private val MAGIC = byteArrayOf('S'.code.toByte(), 'C'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())
    private const val FORMAT_VERSION: Byte = 1
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 120_000
    private const val AES_KEY_BITS = 256
    private const val BUFFER_SIZE = 64 * 1024
    private const val CRYPTO_OVERHEAD_BYTES = 64L

    // Direct MTProto allows up to 2 GB (2000 MB) per document for standard accounts.
    // Default part size is 1.9 GB (1900 MB) so files under 1.9 GB upload as 1 single Telegram file
    // and larger files split cleanly into 1.9 GB parts (e.g., 3.5 GB -> 1.9 GB + 1.6 GB).
    const val BOT_API_HOSTED_UPLOAD_LIMIT = 50L * 1024L * 1024L
    const val BOT_API_HOSTED_DOWNLOAD_LIMIT = 20L * 1024L * 1024L
    const val TELEGRAM_MTPROTO_MAX_PART_BYTES = 1900L * 1024L * 1024L
    const val DEFAULT_MAX_PART_BYTES = TELEGRAM_MTPROTO_MAX_PART_BYTES

    private val secureRandom = SecureRandom()

    fun generateRandomSalt(): ByteArray = ByteArray(SALT_LEN).also { secureRandom.nextBytes(it) }

    fun deriveAesKey(password: CharArray, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password, salt, iterations, AES_KEY_BITS)
        val keyBytes = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return SecretKeySpec(keyBytes, "AES")
    }

    /**
     * Enforces an upper bound below the active Telegram API upload/download ceiling.
     */
    fun clampChunkSize(requestedBytes: Long, maxAllowedApiBytes: Long): Long {
        val safeCeiling = (maxAllowedApiBytes - 256L * 1024L).coerceAtLeast(1L * 1024L * 1024L)
        return requestedBytes.coerceIn(1L * 1024L * 1024L, safeCeiling)
    }

    fun computeLocalPasswordVerifier(password: CharArray, salt: ByteArray): String {
        val key = deriveAesKey(password, salt)
        val digest = MessageDigest.getInstance("SHA-256").digest(key.encoded)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun encryptBytes(plainBytes: ByteArray, password: CharArray): ByteArray {
        val salt = generateRandomSalt()
        val iv = ByteArray(IV_LEN).also { secureRandom.nextBytes(it) }
        val key = deriveAesKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plainBytes)

        val baos = java.io.ByteArrayOutputStream()
        DataOutputStream(baos).use { dos ->
            dos.write(MAGIC)
            dos.writeByte(FORMAT_VERSION.toInt())
            dos.write(salt)
            dos.write(iv)
            dos.writeInt(PBKDF2_ITERATIONS)
            dos.write(encrypted)
        }
        return baos.toByteArray()
    }

    fun decryptBytes(cipherData: ByteArray, password: CharArray): ByteArray {
        DataInputStream(cipherData.inputStream()).use { dis ->
            val magic = ByteArray(4)
            dis.readFully(magic)
            require(magic.contentEquals(MAGIC)) { "Invalid backup encryption header" }
            val version = dis.readByte()
            require(version == FORMAT_VERSION) { "Unsupported encryption format version: $version" }
            val salt = ByteArray(SALT_LEN).also { dis.readFully(it) }
            val iv = ByteArray(IV_LEN).also { dis.readFully(it) }
            val iterations = dis.readInt()
            require(iterations in 10_000..1_000_000) { "Invalid key derivation iteration count" }
            val payload = dis.readBytes()
            val key = deriveAesKey(password, salt, iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            return cipher.doFinal(payload)
        }
    }

    /**
     * Splits [plainArchive] into numbered parts named `<originalName>.part001`, `.part002`, ...
     * and encrypts each part via streaming AES-256-GCM without loading the archive into RAM.
     */
    fun splitAndEncryptArchive(
        plainArchive: File,
        password: CharArray,
        outputDir: File,
        originalFileName: String = plainArchive.name,
        maxPlainChunkBytes: Long = DEFAULT_MAX_PART_BYTES,
        onProgress: (processedPlainBytes: Long, totalPlainBytes: Long, partIndex: Int, totalParts: Int) -> Unit = { _, _, _, _ -> }
    ): List<EncryptedArchivePart> {
        require(plainArchive.exists() && plainArchive.length() > 0) { "Source archive is missing or empty" }
        require(password.isNotEmpty()) { "Backup encryption password cannot be empty" }
        outputDir.mkdirs()

        val safeChunkLimit = (maxPlainChunkBytes - CRYPTO_OVERHEAD_BYTES).coerceAtLeast(512L * 1024L)
        val totalSize = plainArchive.length()
        val totalParts = ((totalSize + safeChunkLimit - 1L) / safeChunkLimit).toInt().coerceAtLeast(1)
        val width = maxOf(3, totalParts.toString().length)
        val parts = mutableListOf<EncryptedArchivePart>()
        val buffer = ByteArray(BUFFER_SIZE)
        var totalRead = 0L

        val safeBaseName = originalFileName.replace('/', '_').replace('\\', '_').ifBlank { "Backup.zip" }

        BufferedInputStream(FileInputStream(plainArchive), BUFFER_SIZE).use { input ->
            for (partIdx in 1..totalParts) {
                val partSuffix = "part${partIdx.toString().padStart(width, '0')}"
                val partFile = File(outputDir, "$safeBaseName.$partSuffix")
                val salt = generateRandomSalt()
                val iv = ByteArray(IV_LEN).also { secureRandom.nextBytes(it) }
                val key = deriveAesKey(password, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

                var chunkWritten = 0L
                BufferedOutputStream(FileOutputStream(partFile), BUFFER_SIZE).use { rawOut ->
                    val dos = DataOutputStream(rawOut)
                    dos.write(MAGIC)
                    dos.writeByte(FORMAT_VERSION.toInt())
                    dos.write(salt)
                    dos.write(iv)
                    dos.writeInt(PBKDF2_ITERATIONS)
                    dos.flush()

                    CipherOutputStream(rawOut, cipher).use { cipherOut ->
                        while (chunkWritten < safeChunkLimit) {
                            val toRead = minOf(buffer.size.toLong(), safeChunkLimit - chunkWritten).toInt()
                            val n = input.read(buffer, 0, toRead)
                            if (n == -1) break
                            cipherOut.write(buffer, 0, n)
                            chunkWritten += n
                            totalRead += n
                            onProgress(totalRead, totalSize, partIdx, totalParts)
                        }
                        cipherOut.flush()
                    }
                }

                val encSha = Formatters.sha256(partFile)
                parts += EncryptedArchivePart(
                    partIndex = partIdx,
                    totalParts = totalParts,
                    file = partFile,
                    plainSizeBytes = chunkWritten,
                    sizeBytes = partFile.length(),
                    encryptedSha256 = encSha
                )
            }
        }
        return parts
    }

    /**
     * Decrypts each ordered encrypted part via buffered 64 KB streaming, merges them
     * back into [outPlainArchive], and verifies whole-file SHA-256 before returning.
     */
    fun decryptAndReassembleParts(
        partFiles: List<File>,
        password: CharArray,
        outPlainArchive: File,
        expectedPlainSha256: String? = null,
        onProgress: (partIndex: Int, totalParts: Int, mergedBytes: Long, totalEncryptedBytes: Long) -> Unit = { _, _, _, _ -> }
    ): String {
        require(partFiles.isNotEmpty()) { "No encrypted backup parts provided" }
        require(password.isNotEmpty()) { "Decryption password cannot be empty" }
        outPlainArchive.parentFile?.mkdirs()

        val buffer = ByteArray(BUFFER_SIZE)
        val digest = MessageDigest.getInstance("SHA-256")
        val totalEncBytes = partFiles.sumOf { it.length() }.coerceAtLeast(1L)
        var mergedBytes = 0L

        BufferedOutputStream(FileOutputStream(outPlainArchive), BUFFER_SIZE).use { plainOut ->
            partFiles.forEachIndexed { idx, partFile ->
                require(partFile.exists()) { "Missing backup part: ${partFile.name}" }
                BufferedInputStream(FileInputStream(partFile), BUFFER_SIZE).use { rawIn ->
                    val dis = DataInputStream(rawIn)
                    val magic = ByteArray(4)
                    dis.readFully(magic)
                    require(magic.contentEquals(MAGIC)) { "Corrupt part header in ${partFile.name}" }
                    val version = dis.readByte()
                    require(version == FORMAT_VERSION) { "Unsupported part version $version" }
                    val salt = ByteArray(SALT_LEN).also { dis.readFully(it) }
                    val iv = ByteArray(IV_LEN).also { dis.readFully(it) }
                    val iterations = dis.readInt()
                    require(iterations in 10_000..1_000_000) { "Invalid PBKDF2 iterations in ${partFile.name}" }

                    val key = deriveAesKey(password, salt, iterations)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

                    CipherInputStream(rawIn, cipher).use { cipherIn ->
                        var read = cipherIn.read(buffer)
                        while (read != -1) {
                            plainOut.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            mergedBytes += read
                            onProgress(idx + 1, partFiles.size, mergedBytes, totalEncBytes)
                            read = cipherIn.read(buffer)
                        }
                    }
                }
            }
            plainOut.flush()
        }

        val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
        if (!expectedPlainSha256.isNullOrBlank() && !actualSha256.equals(expectedPlainSha256, ignoreCase = true)) {
            outPlainArchive.delete()
            error("Merged file SHA-256 integrity verification failed!")
        }
        return actualSha256
    }

    /**
     * Merges arbitrary ordered file parts into [outFile] using buffered streaming and optional SHA-256 check.
     */
    fun mergePartsBuffered(
        partFiles: List<File>,
        outFile: File,
        expectedSha256: String? = null,
        onProgress: (partIndex: Int, totalParts: Int, writtenBytes: Long) -> Unit = { _, _, _ -> }
    ): String {
        require(partFiles.isNotEmpty()) { "No parts to merge" }
        outFile.parentFile?.mkdirs()
        val buffer = ByteArray(BUFFER_SIZE)
        val digest = MessageDigest.getInstance("SHA-256")
        var totalWritten = 0L

        BufferedOutputStream(FileOutputStream(outFile), BUFFER_SIZE).use { fos ->
            partFiles.forEachIndexed { idx, part ->
                require(part.exists()) { "Missing part ${part.name}" }
                BufferedInputStream(FileInputStream(part), BUFFER_SIZE).use { fis ->
                    var n = fis.read(buffer)
                    while (n != -1) {
                        fos.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        totalWritten += n
                        n = fis.read(buffer)
                    }
                }
                onProgress(idx + 1, partFiles.size, totalWritten)
            }
            fos.flush()
        }

        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        if (!expectedSha256.isNullOrBlank() && !sha.equals(expectedSha256, ignoreCase = true)) {
            outFile.delete()
            error("Merged file checksum mismatch")
        }
        return sha
    }

    /**
     * Extracts a ZIP archive into [targetDir] while strictly enforcing Zip-Slip canonical path confinement.
     */
    fun extractZipSafely(
        zipFile: File,
        targetDir: File,
        entryFilter: (String) -> Boolean = { true },
        onFileExtracted: (extractedCount: Int, entryName: String) -> Unit = { _, _ -> }
    ): List<File> {
        targetDir.mkdirs()
        val canonicalRoot = targetDir.canonicalFile
        val extracted = mutableListOf<File>()
        val buffer = ByteArray(BUFFER_SIZE)

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile), BUFFER_SIZE)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name.replace('\\', '/')
                if (!entry.isDirectory && entryFilter(entryName)) {
                    val outFile = File(canonicalRoot, entryName).canonicalFile
                    if (!outFile.path.startsWith(canonicalRoot.path + File.separator)) {
                        throw SecurityException("Blocked unsafe ZIP entry path: $entryName")
                    }
                    outFile.parentFile?.mkdirs()
                    BufferedOutputStream(FileOutputStream(outFile), BUFFER_SIZE).use { fos ->
                        var n = zis.read(buffer)
                        while (n != -1) {
                            fos.write(buffer, 0, n)
                            n = zis.read(buffer)
                        }
                    }
                    extracted += outFile
                    onFileExtracted(extracted.size, entryName)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return extracted
    }
}

class SafeZipWriter(outFile: File) : AutoCloseable {
    private val zos = ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile), 64 * 1024))
    private val seenEntries = HashSet<String>()
    private val buffer = ByteArray(64 * 1024)

    fun addBytes(entryPath: String, bytes: ByteArray): Boolean {
        val clean = sanitizeEntryPath(entryPath)
        if (!seenEntries.add(clean)) return false
        zos.putNextEntry(ZipEntry(clean))
        zos.write(bytes)
        zos.closeEntry()
        return true
    }

    fun addStream(entryPath: String, input: InputStream): Long {
        val clean = sanitizeEntryPath(entryPath)
        if (!seenEntries.add(clean)) return 0L
        zos.putNextEntry(ZipEntry(clean))
        var total = 0L
        var n = input.read(buffer)
        while (n != -1) {
            zos.write(buffer, 0, n)
            total += n
            n = input.read(buffer)
        }
        zos.closeEntry()
        return total
    }

    private fun sanitizeEntryPath(raw: String): String {
        return raw.replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("/")
            .ifBlank { "item_${seenEntries.size}" }
    }

    override fun close() {
        zos.close()
    }
}
