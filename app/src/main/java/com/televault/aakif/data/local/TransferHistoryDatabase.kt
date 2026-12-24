package com.televault.aakif.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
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

@Database(
    entities = [
        TransferHistoryEntity::class,
        CloudBackupRunEntity::class,
        CloudBackupPartEntity::class,
        CloudRestoreRunEntity::class,
        IncrementalFileIndexEntity::class,
        SafFolderEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transferHistoryDao(): TransferHistoryDao
    abstract fun cloudBackupDao(): CloudBackupDao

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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "televault_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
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
