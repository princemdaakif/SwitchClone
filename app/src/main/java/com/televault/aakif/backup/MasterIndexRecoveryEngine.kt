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
import java.io.File
import java.security.SecureRandom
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
    val version: Int = 1,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
    val folders: List<MasterIndexFolderRecord> = emptyList(),
    val entries: List<MasterIndexEntryRecord> = emptyList()
)

/**
 * Maintains a tiny AES-256-GCM encrypted metadata index mirror locally and optionally
 * uploads it for pinned Saved Messages auto-recovery on a new device or fresh install.
 */
object MasterIndexRecoveryEngine {
    private const val MAGIC = "TVIDX1:"
    private const val LOCAL_FILE = "televault_master_index.tvidx"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun getLocalIndexFile(context: Context): File = File(context.filesDir, LOCAL_FILE)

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
            val entries = vaultDao.getActiveEntriesList().map {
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
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val keyBytes = RecoveryPhraseManager.deriveMasterKeyBytes(recoverySecret, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val ct = cipher.doFinal(plain)
            keyBytes.fill(0)

            val out = getLocalIndexFile(context)
            val magicBytes = MAGIC.toByteArray(Charsets.US_ASCII)
            out.outputStream().use { fos ->
                fos.write(magicBytes)
                fos.write(salt)
                fos.write(iv)
                fos.write(ct)
            }
            out
        }
    }

    suspend fun importEncryptedIndex(
        file: File,
        db: AppDatabase,
        recoverySecret: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val all = file.readBytes()
            val magicBytes = MAGIC.toByteArray(Charsets.US_ASCII)
            require(all.size > magicBytes.size + 28) { "Invalid index file." }
            val header = String(all.copyOfRange(0, magicBytes.size), Charsets.US_ASCII)
            require(header == MAGIC) { "Unrecognized TeleVault index format." }

            val saltStart = magicBytes.size
            val salt = all.copyOfRange(saltStart, saltStart + 16)
            val iv = all.copyOfRange(saltStart + 16, saltStart + 28)
            val ct = all.copyOfRange(saltStart + 28, all.size)

            val keyBytes = RecoveryPhraseManager.deriveMasterKeyBytes(recoverySecret, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(ct)
            keyBytes.fill(0)

            val payload = json.decodeFromString<MasterVaultIndexPayload>(String(plain, Charsets.UTF_8))
            val vaultDao = db.cloudVaultDao()
            if (payload.folders.isNotEmpty()) {
                vaultDao.upsertFolders(
                    payload.folders.map {
                        CloudFolderEntity(it.folderPath, it.displayName, it.parentPath, it.createdAtMillis)
                    }
                )
            }
            if (payload.entries.isNotEmpty()) {
                vaultDao.upsertAll(
                    payload.entries.map {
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
            payload.entries.size
        }
    }
}
