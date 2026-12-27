package com.televault.aakif.backup

import android.content.Context
import android.os.Build
import com.televault.aakif.data.local.AppDatabase
import com.televault.aakif.data.local.CloudFolderEntity
import com.televault.aakif.data.local.CloudVaultEntryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class MasterIndexFolderRecord(
    val folderPath: String,
    val displayName: String,
    val parentPath: String = "/",
    val createdAtMillis: Long = 0L
)

@Serializable
data class MasterIndexEntryRecord(
    val backupId: String,
    val originalFileName: String,
    val virtualFolderPath: String = "/",
    val mimeType: String = "application/octet-stream",
    val categoryId: String = "FULL_DEVICE_BACKUP",
    val totalPlainSizeBytes: Long = 0L,
    val totalEncryptedSizeBytes: Long = 0L,
    val sha256: String = "",
    val chunkCount: Int = 1,
    val chunkManifestJson: String = "[]",
    val isFavorite: Boolean = false,
    val isLocked: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAtMillis: Long = 0L,
    val createdAtMillis: Long = 0L,
    val dateModifiedMillis: Long = 0L,
    val deviceId: String = "",
    val deviceModel: String = ""
)

@Serializable
data class MasterVaultIndexPayload(
    val version: Int = 2,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
    val folders: List<MasterIndexFolderRecord> = emptyList(),
    val entries: List<MasterIndexEntryRecord> = emptyList()
)

/**
 * Maintains a Gzip-compressed, AES-256-GCM encrypted metadata index mirror locally and optionally
 * uploads it for pinned Saved Messages auto-recovery on a new device or fresh install.
 */
object MasterIndexRecoveryEngine {
    private const val MAGIC_V1 = "TVIDX1:"
    private const val MAGIC_V2_GZIP = "TVIDX2:"
    private const val LOCAL_FILE = "televault_master_index.tvidx"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun getLocalIndexFile(context: Context): File = File(context.filesDir, LOCAL_FILE)

    fun compressAndEncryptPayload(plainJsonBytes: ByteArray, recoverySecret: String): ByteArray {
        val compressed = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { gzip -> gzip.write(plainJsonBytes) }
            baos.toByteArray()
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val keyBytes = RecoveryPhraseManager.deriveMasterKeyBytes(recoverySecret, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(compressed)
        keyBytes.fill(0)

        val magicBytes = MAGIC_V2_GZIP.toByteArray(Charsets.US_ASCII)
        return ByteArrayOutputStream(magicBytes.size + 28 + ct.size).use { out ->
            out.write(magicBytes)
            out.write(salt)
            out.write(iv)
            out.write(ct)
            out.toByteArray()
        }
    }

    fun decryptAndDecompressPayload(all: ByteArray, recoverySecret: String): String {
        val magicLen = MAGIC_V2_GZIP.length
        require(all.size > magicLen + 28) { "Invalid index file." }
        val header = String(all.copyOfRange(0, magicLen), Charsets.US_ASCII)
        require(header == MAGIC_V2_GZIP || header == MAGIC_V1) { "Unrecognized TeleVault index format." }

        val salt = all.copyOfRange(magicLen, magicLen + 16)
        val iv = all.copyOfRange(magicLen + 16, magicLen + 28)
        val ct = all.copyOfRange(magicLen + 28, all.size)

        val keyBytes = RecoveryPhraseManager.deriveMasterKeyBytes(recoverySecret, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val plainBytes = cipher.doFinal(ct)
        keyBytes.fill(0)

        val rawJsonBytes = if (header == MAGIC_V2_GZIP) {
            GZIPInputStream(ByteArrayInputStream(plainBytes)).use { it.readBytes() }
        } else {
            plainBytes
        }
        return String(rawJsonBytes, Charsets.UTF_8)
    }

    suspend fun exportEncryptedIndex(
        context: Context,
        db: AppDatabase,
        recoverySecret: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val vaultDao = db.cloudVaultDao()
            val folders = vaultDao.getFoldersList().map {
                MasterIndexFolderRecord(it.folderPath, it.displayName, it.parentPath, it.createdAtMillis)
            }
            val entries = vaultDao.getActiveEntriesList()
                .filter { it.backupId != SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID && it.backupId.isNotBlank() }
                .map {
                MasterIndexEntryRecord(
                    backupId = it.backupId,
                    originalFileName = it.originalFileName,
                    virtualFolderPath = it.virtualFolderPath,
                    mimeType = it.mimeType,
                    categoryId = it.categoryId,
                    totalPlainSizeBytes = it.totalPlainSizeBytes,
                    totalEncryptedSizeBytes = it.totalEncryptedSizeBytes,
                    sha256 = it.sha256,
                    chunkCount = it.chunkCount,
                    chunkManifestJson = it.chunkManifestJson,
                    isFavorite = it.isFavorite,
                    isLocked = it.isLocked,
                    isTrashed = it.isTrashed,
                    trashedAtMillis = it.trashedAtMillis,
                    createdAtMillis = it.createdAtMillis,
                    dateModifiedMillis = it.dateModifiedMillis,
                    deviceId = it.deviceId,
                    deviceModel = it.deviceModel
                )
            }
            val payload = MasterVaultIndexPayload(
                folders = folders,
                entries = entries
            )
            val plain = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
            val encoded = compressAndEncryptPayload(plain, recoverySecret)
            check(encoded.isNotEmpty()) { "Encrypted index payload was empty." }

            val out = getLocalIndexFile(context)
            val tmp = File(out.parentFile, "${out.name}.tmp")
            tmp.writeBytes(encoded)
            if (out.exists()) out.delete()
            check(tmp.renameTo(out) && out.length() > 0L) { "Atomic index save failed." }
            DiagnosticLogBuffer.info("INDEX", "EXPORT_OK", "Exported compressed index (${entries.size} entries, ${encoded.size} bytes)")
            out
        }.onFailure { err ->
            DiagnosticLogBuffer.error("INDEX", "EXPORT_ERR", err.message ?: "Master index export failed")
        }
    }

    suspend fun importEncryptedIndex(
        file: File,
        db: AppDatabase,
        recoverySecret: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val all = file.readBytes()
            val jsonText = decryptAndDecompressPayload(all, recoverySecret)
            val payload = json.decodeFromString<MasterVaultIndexPayload>(jsonText)
            val vaultDao = db.cloudVaultDao()
            if (payload.folders.isNotEmpty()) {
                vaultDao.upsertFolders(
                    payload.folders.map {
                        CloudFolderEntity(it.folderPath, it.displayName, it.parentPath, it.createdAtMillis)
                    }
                )
            }
            val validEntries = payload.entries.filter {
                it.backupId.isNotBlank() && it.backupId != SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID
            }
            if (validEntries.isNotEmpty()) {
                vaultDao.upsertAll(
                    validEntries.map {
                        CloudVaultEntryEntity(
                            backupId = it.backupId,
                            originalFileName = it.originalFileName,
                            virtualFolderPath = it.virtualFolderPath,
                            mimeType = it.mimeType,
                            categoryId = it.categoryId,
                            totalPlainSizeBytes = it.totalPlainSizeBytes,
                            totalEncryptedSizeBytes = it.totalEncryptedSizeBytes,
                            sha256 = it.sha256,
                            chunkCount = it.chunkCount,
                            chunkManifestJson = it.chunkManifestJson,
                            isFavorite = it.isFavorite,
                            isLocked = it.isLocked,
                            isTrashed = it.isTrashed,
                            trashedAtMillis = it.trashedAtMillis,
                            createdAtMillis = it.createdAtMillis,
                            dateModifiedMillis = it.dateModifiedMillis,
                            deviceId = it.deviceId,
                            deviceModel = it.deviceModel
                        )
                    }
                )
            }
            DiagnosticLogBuffer.info("INDEX", "IMPORT_OK", "Imported ${validEntries.size} entries")
            validEntries.size
        }.onFailure { err ->
            DiagnosticLogBuffer.error("INDEX", "IMPORT_ERR", err.message ?: "Master index import failed")
        }
    }
}
