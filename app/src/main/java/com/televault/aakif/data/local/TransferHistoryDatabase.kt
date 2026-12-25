package com.televault.aakif.data.local

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "transfer_history")
data class TransferHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val category: String,
    val direction: String, // "SEND" or "RECEIVE"
    val sizeBytes: Long,
    val status: String, // "COMPLETED", "FAILED", "CANCELLED"
    val peerName: String,
    val sha256Short: String,
    val savedPath: String = "",
    val isPhoneClone: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "cloud_backup_runs")
data class CloudBackupRunEntity(
    @PrimaryKey val backupId: String,
    val originalFileName: String = "",
    val createdAtMillis: Long,
    val backupMode: String, // FULL_BACKUP, SELECTIVE, INCREMENTAL, LARGE_FILE, SCHEDULED
    val categoriesCsv: String,
    val itemCount: Int,
    val skippedUnchangedCount: Int,
    val deduplicatedCount: Int,
    val plainSizeBytes: Long,
    val encryptedSizeBytes: Long,
    val plainArchiveSha256: String,
    val manifestFileId: String,
    val manifestMessageId: Long,
    val partsJson: String,
    val manifestJson: String,
    val status: String, // COMPLETED, PAUSED, FAILED, IN_PROGRESS
    val verificationStatus: String = "VERIFIED",
    val uploadedPartsCount: Int = 0,
    val totalPartsCount: Int = 0,
    val errorMessage: String? = null
)

@Entity(
    tableName = "cloud_backup_parts",
    primaryKeys = ["backupId", "partIndex"]
)
data class CloudBackupPartEntity(
    val backupId: String,
    val partIndex: Int,
    val totalParts: Int,
    val fileId: String,
    val originalFileName: String,
    val partFileName: String,
    val plainSizeBytes: Long,
    val encryptedSizeBytes: Long,
    val encryptedSha256: String,
    val telegramFileId: String,
    val telegramMessageId: Long,
    val status: String, // PENDING, UPLOADED, FAILED
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "cloud_restore_runs")
data class CloudRestoreRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val backupId: String,
    val restoredAtMillis: Long = System.currentTimeMillis(),
    val restoredCount: Int,
    val partialCount: Int,
    val skippedPermissionCount: Int,
    val failedCount: Int,
    val summaryText: String
)

@Entity(tableName = "backup_file_index")
data class IncrementalFileIndexEntity(
    @PrimaryKey val itemKey: String,
    val categoryId: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val sha256: String,
    val lastBackupId: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "saf_folders")
data class SafFolderEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val addedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cloud_vault_entries",
    indices = [
        Index(value = ["virtualFolderPath"]),
        Index(value = ["categoryId"]),
        Index(value = ["dateModifiedMillis"]),
        Index(value = ["sha256"])
    ]
)
data class CloudVaultEntryEntity(
    @PrimaryKey val backupId: String,
    val originalFileName: String,
    val virtualFolderPath: String = "/",
    val mimeType: String = "application/octet-stream",
    val categoryId: String = "FULL_DEVICE_BACKUP",
    val totalPlainSizeBytes: Long = 0L,
    val totalEncryptedSizeBytes: Long = 0L,
    val sha256: String = "",
    val chunkCount: Int = 1,
    val chunkManifestJson: String = "[]",
    val thumbnailLocalPath: String = "",
    val thumbnailTelegramFileId: String = "",
    val mediaDurationMs: Long = 0L,
    val mediaWidth: Int = 0,
    val mediaHeight: Int = 0,
    val isFavorite: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val dateModifiedMillis: Long = System.currentTimeMillis(),
    val deviceId: String = "",
    val deviceModel: String = "",
    val isTrashed: Boolean = false,
    val trashedAtMillis: Long = 0L,
    val isLocked: Boolean = false,
    val isAvailableOffline: Boolean = false,
    val offlineLocalPath: String = "",
    val verificationStatus: String = "VERIFIED"
)

@Entity(
    tableName = "gallery_media_index",
    indices = [
        Index(value = ["dateTakenMillis"]),
        Index(value = ["bucketName"]),
        Index(value = ["syncState"]),
        Index(value = ["sha256"])
    ]
)
data class GalleryMediaEntity(
    @PrimaryKey val mediaKey: String,
    val displayName: String,
    val bucketName: String = "Camera",
    val localUri: String = "",
    val localPath: String = "",
    val cloudBackupId: String = "",
    val mimeType: String = "image/jpeg",
    val isVideo: Boolean = false,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val dateTakenMillis: Long = 0L,
    val sha256: String = "",
    val syncState: String = "LOCAL_ONLY", // LOCAL_ONLY, UPLOADING, BACKED_UP, CLOUD_ONLY
    val thumbnailPath: String = "",
    val isFavorite: Boolean = false,
    val isLocked: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAtMillis: Long = 0L
)

@Entity(tableName = "cloud_virtual_folders")
data class CloudFolderEntity(
    @PrimaryKey val folderPath: String,
    val displayName: String,
    val parentPath: String = "/",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface TransferHistoryDao {
    @Query("SELECT * FROM transfer_history ORDER BY timestampMillis DESC")
    fun getAllHistory(): Flow<List<TransferHistoryEntity>>

    @Query("SELECT * FROM transfer_history WHERE direction = :direction ORDER BY timestampMillis DESC")
    fun getHistoryByDirection(direction: String): Flow<List<TransferHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: TransferHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<TransferHistoryEntity>)

    @Query("DELETE FROM transfer_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transfer_history")
    suspend fun clearAll()
}

@Dao
interface CloudBackupDao {
    @Query("SELECT * FROM cloud_backup_runs ORDER BY createdAtMillis DESC")
    fun observeBackupRuns(): Flow<List<CloudBackupRunEntity>>

    @Query("SELECT * FROM cloud_backup_runs ORDER BY createdAtMillis DESC")
    suspend fun getBackupRunsList(): List<CloudBackupRunEntity>

    @Query("SELECT * FROM cloud_backup_runs WHERE backupId = :backupId LIMIT 1")
    suspend fun getBackupRun(backupId: String): CloudBackupRunEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBackupRun(run: CloudBackupRunEntity)

    @Query("DELETE FROM cloud_backup_runs WHERE backupId = :backupId")
    suspend fun deleteBackupRun(backupId: String)

    @Query("SELECT * FROM cloud_backup_parts WHERE backupId = :backupId ORDER BY partIndex ASC")
    suspend fun getPartsForBackup(backupId: String): List<CloudBackupPartEntity>

    @Query("SELECT * FROM cloud_backup_parts WHERE encryptedSha256 = :sha AND status = 'UPLOADED' LIMIT 1")
    suspend fun findUploadedPartBySha(sha: String): CloudBackupPartEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBackupPart(part: CloudBackupPartEntity)

    @Query("DELETE FROM cloud_backup_parts WHERE backupId = :backupId")
    suspend fun deletePartsForBackup(backupId: String)

    @Query("SELECT * FROM cloud_restore_runs ORDER BY restoredAtMillis DESC LIMIT 50")
    fun observeRestoreRuns(): Flow<List<CloudRestoreRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRestoreRun(run: CloudRestoreRunEntity)

    @Query("SELECT * FROM backup_file_index")
    suspend fun getAllIncrementalEntries(): List<IncrementalFileIndexEntity>

    @Query("SELECT * FROM backup_file_index WHERE itemKey = :key LIMIT 1")
    suspend fun getIncrementalEntry(key: String): IncrementalFileIndexEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncrementalEntries(entries: List<IncrementalFileIndexEntity>)

    @Query("DELETE FROM backup_file_index")
    suspend fun clearIncrementalIndex()

    @Query("SELECT * FROM saf_folders ORDER BY addedAtMillis DESC")
    fun observeSafFolders(): Flow<List<SafFolderEntity>>

    @Query("SELECT * FROM saf_folders")
    suspend fun getSafFoldersList(): List<SafFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSafFolder(folder: SafFolderEntity)

    @Query("DELETE FROM saf_folders WHERE treeUri = :treeUri")
    suspend fun deleteSafFolder(treeUri: String)
}

@Dao
interface CloudVaultDao {
    @Query("SELECT * FROM cloud_vault_entries WHERE isTrashed = 0 AND isLocked = 0 ORDER BY dateModifiedMillis DESC")
    fun observeAll(): Flow<List<CloudVaultEntryEntity>>

    @Query("SELECT * FROM cloud_vault_entries WHERE isTrashed = 0 AND isLocked = 1 ORDER BY dateModifiedMillis DESC")
    fun observeLocked(): Flow<List<CloudVaultEntryEntity>>

    @Query("SELECT * FROM cloud_vault_entries WHERE isTrashed = 1 ORDER BY trashedAtMillis DESC")
    fun observeTrashed(): Flow<List<CloudVaultEntryEntity>>

    @Query("SELECT * FROM cloud_vault_entries WHERE isTrashed = 0 AND isAvailableOffline = 1 ORDER BY dateModifiedMillis DESC")
    fun observeOffline(): Flow<List<CloudVaultEntryEntity>>

    @Query("SELECT * FROM cloud_vault_entries WHERE isTrashed = 0 ORDER BY dateModifiedMillis DESC")
    suspend fun getActiveEntriesList(): List<CloudVaultEntryEntity>

    @Query("SELECT * FROM cloud_vault_entries WHERE isTrashed = 1 AND trashedAtMillis > 0 AND trashedAtMillis < :cutoffMillis")
    suspend fun getExpiredTrashedEntries(cutoffMillis: Long): List<CloudVaultEntryEntity>

    @Query("SELECT * FROM cloud_vault_entries WHERE isTrashed = 0 AND isLocked = 0 AND sha256 IN (SELECT sha256 FROM cloud_vault_entries WHERE isTrashed = 0 AND sha256 != '' GROUP BY sha256 HAVING COUNT(*) > 1) ORDER BY sha256, totalPlainSizeBytes DESC")
    suspend fun findDuplicateEntries(): List<CloudVaultEntryEntity>

    @Query("SELECT * FROM cloud_vault_entries WHERE isTrashed = 0 ORDER BY totalPlainSizeBytes DESC LIMIT :limit")
    suspend fun getLargestActiveEntries(limit: Int = 50): List<CloudVaultEntryEntity>

    @Query("SELECT * FROM cloud_vault_entries WHERE isTrashed = 0 AND isLocked = 0 ORDER BY dateModifiedMillis DESC")
    fun pagingAll(): PagingSource<Int, CloudVaultEntryEntity>

    @Query("SELECT * FROM cloud_vault_entries WHERE backupId = :backupId LIMIT 1")
    suspend fun getById(backupId: String): CloudVaultEntryEntity?

    @Query("SELECT * FROM cloud_vault_entries WHERE sha256 = :sha AND sha256 != '' AND isTrashed = 0 LIMIT 1")
    suspend fun findBySha256(sha: String): CloudVaultEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<CloudVaultEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: CloudVaultEntryEntity)

    @Query("UPDATE cloud_vault_entries SET originalFileName = :newName, dateModifiedMillis = :now WHERE backupId = :backupId")
    suspend fun rename(backupId: String, newName: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE cloud_vault_entries SET virtualFolderPath = :folderPath WHERE backupId = :backupId")
    suspend fun moveToFolder(backupId: String, folderPath: String)

    @Query("UPDATE cloud_vault_entries SET isFavorite = :favorite WHERE backupId = :backupId")
    suspend fun setFavorite(backupId: String, favorite: Boolean)

    @Query("UPDATE cloud_vault_entries SET isLocked = :locked WHERE backupId = :backupId")
    suspend fun setLocked(backupId: String, locked: Boolean)

    @Query("UPDATE cloud_vault_entries SET isTrashed = 1, trashedAtMillis = :now WHERE backupId = :backupId")
    suspend fun moveToTrash(backupId: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE cloud_vault_entries SET isTrashed = 0, trashedAtMillis = 0 WHERE backupId = :backupId")
    suspend fun restoreFromTrash(backupId: String)

    @Query("UPDATE cloud_vault_entries SET isAvailableOffline = :pinned, offlineLocalPath = :localPath WHERE backupId = :backupId")
    suspend fun setOfflinePinned(backupId: String, pinned: Boolean, localPath: String)

    @Query("UPDATE cloud_vault_entries SET thumbnailLocalPath = :path WHERE backupId = :backupId")
    suspend fun updateThumbnailPath(backupId: String, path: String)

    @Query("DELETE FROM cloud_vault_entries WHERE backupId = :backupId")
    suspend fun deleteById(backupId: String)

    @Query("SELECT * FROM cloud_virtual_folders ORDER BY displayName ASC")
    fun observeFolders(): Flow<List<CloudFolderEntity>>

    @Query("SELECT * FROM cloud_virtual_folders ORDER BY displayName ASC")
    suspend fun getFoldersList(): List<CloudFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: CloudFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolders(folders: List<CloudFolderEntity>)

    @Query("DELETE FROM cloud_virtual_folders WHERE folderPath = :path")
    suspend fun deleteFolder(path: String)
}

@Dao
interface GalleryMediaDao {
    @Query("SELECT * FROM gallery_media_index WHERE isLocked = 0 AND isTrashed = 0 ORDER BY dateTakenMillis DESC")
    fun observeAll(): Flow<List<GalleryMediaEntity>>

    @Query("SELECT * FROM gallery_media_index WHERE isLocked = 1 AND isTrashed = 0 ORDER BY dateTakenMillis DESC")
    fun observeLocked(): Flow<List<GalleryMediaEntity>>

    @Query("SELECT * FROM gallery_media_index WHERE isLocked = 0 AND isTrashed = 0 ORDER BY dateTakenMillis DESC")
    fun pagingAll(): PagingSource<Int, GalleryMediaEntity>

    @Query("SELECT * FROM gallery_media_index WHERE isLocked = 0 AND isTrashed = 0 AND sha256 IN (SELECT sha256 FROM gallery_media_index WHERE isTrashed = 0 AND sha256 != '' GROUP BY sha256 HAVING COUNT(*) > 1) ORDER BY sha256, sizeBytes DESC")
    suspend fun findDuplicateMedia(): List<GalleryMediaEntity>

    @Query("SELECT * FROM gallery_media_index WHERE isTrashed = 0 ORDER BY sizeBytes DESC LIMIT :limit")
    suspend fun getLargestMedia(limit: Int = 50): List<GalleryMediaEntity>

    @Query("SELECT * FROM gallery_media_index WHERE syncState = 'BACKED_UP' AND localUri != '' AND isLocked = 0 AND isTrashed = 0 ORDER BY dateTakenMillis ASC")
    suspend fun getVerifiedBackedUpLocalItems(): List<GalleryMediaEntity>

    @Query("SELECT * FROM gallery_media_index WHERE syncState = 'LOCAL_ONLY' AND isTrashed = 0 ORDER BY dateTakenMillis DESC")
    suspend fun getPendingUploadItems(): List<GalleryMediaEntity>

    @Query("SELECT * FROM gallery_media_index WHERE mediaKey = :key LIMIT 1")
    suspend fun getByKey(key: String): GalleryMediaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<GalleryMediaEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: GalleryMediaEntity)

    @Query("UPDATE gallery_media_index SET syncState = :state, cloudBackupId = :backupId, sha256 = :sha WHERE mediaKey = :key")
    suspend fun updateSyncStatus(key: String, state: String, backupId: String, sha: String)

    @Query("UPDATE gallery_media_index SET thumbnailPath = :path WHERE mediaKey = :key")
    suspend fun updateThumbnail(key: String, path: String)

    @Query("UPDATE gallery_media_index SET isFavorite = :fav WHERE mediaKey = :key")
    suspend fun setFavorite(key: String, fav: Boolean)

    @Query("UPDATE gallery_media_index SET isLocked = :locked WHERE mediaKey = :key")
    suspend fun setLocked(key: String, locked: Boolean)

    @Query("UPDATE gallery_media_index SET localUri = '', localPath = '', syncState = 'CLOUD_ONLY' WHERE mediaKey = :key")
    suspend fun markCloudOnly(key: String)

    @Query("DELETE FROM gallery_media_index WHERE mediaKey = :key")
    suspend fun deleteByKey(key: String)
}

@Database(
    entities = [
        TransferHistoryEntity::class,
        CloudBackupRunEntity::class,
        CloudBackupPartEntity::class,
        CloudRestoreRunEntity::class,
        IncrementalFileIndexEntity::class,
        SafFolderEntity::class,
        CloudVaultEntryEntity::class,
        GalleryMediaEntity::class,
        CloudFolderEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transferHistoryDao(): TransferHistoryDao
    abstract fun cloudBackupDao(): CloudBackupDao
    abstract fun cloudVaultDao(): CloudVaultDao
    abstract fun galleryMediaDao(): GalleryMediaDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cloud_backup_runs` (
                        `backupId` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `backupMode` TEXT NOT NULL,
                        `categoriesCsv` TEXT NOT NULL,
                        `itemCount` INTEGER NOT NULL,
                        `skippedUnchangedCount` INTEGER NOT NULL,
                        `deduplicatedCount` INTEGER NOT NULL,
                        `plainSizeBytes` INTEGER NOT NULL,
                        `encryptedSizeBytes` INTEGER NOT NULL,
                        `plainArchiveSha256` TEXT NOT NULL,
                        `manifestFileId` TEXT NOT NULL,
                        `manifestMessageId` INTEGER NOT NULL,
                        `partsJson` TEXT NOT NULL,
                        `manifestJson` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `uploadedPartsCount` INTEGER NOT NULL,
                        `totalPartsCount` INTEGER NOT NULL,
                        `errorMessage` TEXT,
                        PRIMARY KEY(`backupId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cloud_restore_runs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `backupId` TEXT NOT NULL,
                        `restoredAtMillis` INTEGER NOT NULL,
                        `restoredCount` INTEGER NOT NULL,
                        `partialCount` INTEGER NOT NULL,
                        `skippedPermissionCount` INTEGER NOT NULL,
                        `failedCount` INTEGER NOT NULL,
                        `summaryText` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `backup_file_index` (
                        `itemKey` TEXT NOT NULL,
                        `categoryId` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `lastModifiedMillis` INTEGER NOT NULL,
                        `sha256` TEXT NOT NULL,
                        `lastBackupId` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`itemKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saf_folders` (
                        `treeUri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `addedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`treeUri`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `cloud_backup_runs` ADD COLUMN `originalFileName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `cloud_backup_runs` ADD COLUMN `verificationStatus` TEXT NOT NULL DEFAULT 'VERIFIED'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cloud_backup_parts` (
                        `backupId` TEXT NOT NULL,
                        `partIndex` INTEGER NOT NULL,
                        `totalParts` INTEGER NOT NULL,
                        `fileId` TEXT NOT NULL,
                        `originalFileName` TEXT NOT NULL,
                        `partFileName` TEXT NOT NULL,
                        `plainSizeBytes` INTEGER NOT NULL,
                        `encryptedSizeBytes` INTEGER NOT NULL,
                        `encryptedSha256` TEXT NOT NULL,
                        `telegramFileId` TEXT NOT NULL,
                        `telegramMessageId` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`backupId`, `partIndex`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cloud_vault_entries` (
                        `backupId` TEXT NOT NULL,
                        `originalFileName` TEXT NOT NULL,
                        `virtualFolderPath` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `categoryId` TEXT NOT NULL,
                        `totalPlainSizeBytes` INTEGER NOT NULL,
                        `totalEncryptedSizeBytes` INTEGER NOT NULL,
                        `sha256` TEXT NOT NULL,
                        `chunkCount` INTEGER NOT NULL,
                        `chunkManifestJson` TEXT NOT NULL,
                        `thumbnailLocalPath` TEXT NOT NULL,
                        `thumbnailTelegramFileId` TEXT NOT NULL,
                        `mediaDurationMs` INTEGER NOT NULL,
                        `mediaWidth` INTEGER NOT NULL,
                        `mediaHeight` INTEGER NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `dateModifiedMillis` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `verificationStatus` TEXT NOT NULL,
                        PRIMARY KEY(`backupId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cloud_vault_entries_virtualFolderPath` ON `cloud_vault_entries` (`virtualFolderPath`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cloud_vault_entries_categoryId` ON `cloud_vault_entries` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cloud_vault_entries_dateModifiedMillis` ON `cloud_vault_entries` (`dateModifiedMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cloud_vault_entries_sha256` ON `cloud_vault_entries` (`sha256`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `gallery_media_index` (
                        `mediaKey` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `bucketName` TEXT NOT NULL,
                        `localUri` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `cloudBackupId` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `isVideo` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `dateTakenMillis` INTEGER NOT NULL,
                        `sha256` TEXT NOT NULL,
                        `syncState` TEXT NOT NULL,
                        `thumbnailPath` TEXT NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        PRIMARY KEY(`mediaKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gallery_media_index_dateTakenMillis` ON `gallery_media_index` (`dateTakenMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gallery_media_index_bucketName` ON `gallery_media_index` (`bucketName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gallery_media_index_syncState` ON `gallery_media_index` (`syncState`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gallery_media_index_sha256` ON `gallery_media_index` (`sha256`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cloud_virtual_folders` (
                        `folderPath` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `parentPath` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`folderPath`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `cloud_vault_entries` ADD COLUMN `deviceModel` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `cloud_vault_entries` ADD COLUMN `isTrashed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `cloud_vault_entries` ADD COLUMN `trashedAtMillis` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `cloud_vault_entries` ADD COLUMN `isLocked` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `cloud_vault_entries` ADD COLUMN `isAvailableOffline` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `cloud_vault_entries` ADD COLUMN `offlineLocalPath` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `gallery_media_index` ADD COLUMN `isLocked` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `gallery_media_index` ADD COLUMN `isTrashed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `gallery_media_index` ADD COLUMN `trashedAtMillis` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "televault_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class TransferHistoryRepository(private val dao: TransferHistoryDao) {
    val allHistory: Flow<List<TransferHistoryEntity>> = dao.getAllHistory()

    suspend fun recordTransfer(entry: TransferHistoryEntity) = dao.insert(entry)

    suspend fun recordBatch(entries: List<TransferHistoryEntity>) = dao.insertAll(entries)

    suspend fun deleteEntry(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
