package com.televault.aakif

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.room.Room
import com.televault.aakif.backup.AppDataBackupManager
import com.televault.aakif.backup.EncryptedVaultPrefs
import com.televault.aakif.backup.MasterIndexRecoveryEngine
import com.televault.aakif.backup.MediaIndexSyncEngine
import com.televault.aakif.backup.NetworkAdaptationEngine
import com.televault.aakif.backup.PendingCloudActionQueue
import com.televault.aakif.backup.PerAppBackupConfig
import com.televault.aakif.backup.SavedMessagesCaptionFormatter
import com.televault.aakif.backup.TelegramRemoteBackupSummary
import com.televault.aakif.data.local.AppDatabase
import com.televault.aakif.data.local.CloudBackupRunEntity
import com.televault.aakif.data.local.CloudFolderEntity
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.model.NetworkPerformanceMode
import com.televault.aakif.data.model.WhatsAppBackupSchedule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VaultUpgradeTests {

    @Test
    fun encryptedVaultPrefs_deriveDeterministicAccountId_isStableAndDistinct() {
        val id1 = EncryptedVaultPrefs.deriveDeterministicAccountId("  +1 555-0100 ")
        val id2 = EncryptedVaultPrefs.deriveDeterministicAccountId("+1 555-0100")
        val idOther = EncryptedVaultPrefs.deriveDeterministicAccountId("+1 555-0199")

        assertTrue(id1.startsWith("tg_"))
        assertEquals(id1, id2)
        assertNotEquals(id1, idOther)
        assertEquals("", EncryptedVaultPrefs.deriveDeterministicAccountId("   "))
    }

    @Test
    fun networkAdaptationEngine_lowDataModeUses2MbAndSingleStream() {
        val profile = NetworkAdaptationEngine.computeAdaptiveProfile(
            mode = NetworkPerformanceMode.AUTO,
            lowDataMode = true,
            isWifi = true,
            isMetered = false,
            downstreamKbps = 50_000,
            ewmaThroughputBytesPerSec = 5_000_000L,
            requestedChunkBytes = NetworkAdaptationEngine.CHUNK_32MB,
            configuredStreams = 4
        )
        assertEquals(NetworkAdaptationEngine.CHUNK_2MB, profile.chunkSizeBytes)
        assertEquals(1, profile.parallelStreams)
        assertEquals(1, profile.prefetchAheadChunks)
        assertTrue(profile.isSlowLink)
    }

    @Test
    fun networkAdaptationEngine_lowSpeedFriendlyModeUses4MbAndSingleStream() {
        val profile = NetworkAdaptationEngine.computeAdaptiveProfile(
            mode = NetworkPerformanceMode.LOW_SPEED_FRIENDLY,
            lowDataMode = false,
            isWifi = true,
            isMetered = false,
            downstreamKbps = 100_000,
            ewmaThroughputBytesPerSec = 10_000_000L
        )
        assertEquals(NetworkAdaptationEngine.CHUNK_4MB, profile.chunkSizeBytes)
        assertEquals(1, profile.parallelStreams)
        assertEquals(1, profile.prefetchAheadChunks)
        assertTrue(profile.isSlowLink)
    }

    @Test
    fun networkAdaptationEngine_meteredOrSlowEwmaAdaptsDownTo2To4MbAndSingleStream() {
        val slowMeasured = NetworkAdaptationEngine.computeAdaptiveProfile(
            mode = NetworkPerformanceMode.AUTO,
            lowDataMode = false,
            isWifi = true,
            isMetered = false,
            downstreamKbps = 10_000,
            ewmaThroughputBytesPerSec = 200_000L
        )
        assertEquals(NetworkAdaptationEngine.CHUNK_1900MB, slowMeasured.chunkSizeBytes)
        assertEquals(1, slowMeasured.parallelStreams)
        assertTrue(slowMeasured.isSlowLink)

        val meteredCellular = NetworkAdaptationEngine.computeAdaptiveProfile(
            mode = NetworkPerformanceMode.AUTO,
            lowDataMode = false,
            isWifi = false,
            isMetered = true,
            downstreamKbps = 20_000,
            ewmaThroughputBytesPerSec = 0L
        )
        assertEquals(NetworkAdaptationEngine.CHUNK_1900MB, meteredCellular.chunkSizeBytes)
        assertEquals(1, meteredCellular.parallelStreams)
        assertTrue(meteredCellular.isSlowLink)
    }

    @Test
    fun networkAdaptationEngine_fastWifiUses16To32MbAndParallelStreams() {
        val profile = NetworkAdaptationEngine.computeAdaptiveProfile(
            mode = NetworkPerformanceMode.AUTO,
            lowDataMode = false,
            isWifi = true,
            isMetered = false,
            downstreamKbps = 50_000,
            ewmaThroughputBytesPerSec = 4_000_000L,
            requestedChunkBytes = NetworkAdaptationEngine.CHUNK_1900MB,
            configuredStreams = 3
        )
        assertEquals(NetworkAdaptationEngine.CHUNK_1900MB, profile.chunkSizeBytes)
        assertEquals(3, profile.parallelStreams)
        assertEquals(3, profile.prefetchAheadChunks)
        assertFalse(profile.isSlowLink)
    }

    @Test
    fun networkAdaptationEngine_recordTransferSample_appliesEwmaSmoothing() {
        NetworkAdaptationEngine.resetSamplesForTest()
        assertEquals(0L, NetworkAdaptationEngine.getEwmaBytesPerSec())

        // First sample: 1,000,000 bytes in 1,000 ms -> 1,000,000 B/s
        NetworkAdaptationEngine.recordTransferSample(1_000_000L, 1_000L)
        assertEquals(1_000_000L, NetworkAdaptationEngine.getEwmaBytesPerSec())

        // Second sample: 2,000,000 bytes in 1,000 ms -> 0.7 * 1,000,000 + 0.3 * 2,000,000 = 1,300,000 B/s
        NetworkAdaptationEngine.recordTransferSample(2_000_000L, 1_000L)
        assertEquals(1_300_000L, NetworkAdaptationEngine.getEwmaBytesPerSec())
        NetworkAdaptationEngine.resetSamplesForTest()
    }

    @Test
    fun perAppBackupConfig_encodeDecodeRoundTrip_preservesEntries() {
        val input = mapOf(
            "com.whatsapp" to PerAppBackupConfig(
                packageName = "com.whatsapp",
                label = "WhatsApp",
                enabled = true,
                schedule = WhatsAppBackupSchedule.DAILY,
                includeVideosMedia = false,
                wifiOnly = true,
                includeAppDataWhenShizuku = true,
                lastBackupMillis = 1_700_000_123_456L,
                lastBackupBytes = 12_345_678L,
                lastBackupId = "BKP_20261224_120000"
            ),
            "org.telegram.messenger" to PerAppBackupConfig(
                packageName = "org.telegram.messenger",
                label = "Telegram",
                enabled = true,
                schedule = WhatsAppBackupSchedule.WEEKLY
            )
        )
        val jsonText = AppDataBackupManager.encodePerAppConfigs(input)
        val decoded = AppDataBackupManager.decodePerAppConfigs(jsonText)
        assertEquals(input, decoded)
    }

    @Test
    fun pendingCloudActionQueue_enqueueAndLoad_deduplicatesByBackupId() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PendingCloudActionQueue.queueFile(context).delete()

        PendingCloudActionQueue.enqueueDelete(context, "BKP_001", listOf(101L, 102L))
        PendingCloudActionQueue.enqueueDelete(context, "BKP_001", listOf(101L, 102L))
        PendingCloudActionQueue.enqueueDelete(context, "BKP_002", listOf(201L))

        val loaded = PendingCloudActionQueue.loadQueue(context)
        assertEquals(2, loaded.size)
        assertEquals(listOf("BKP_001", "BKP_002"), loaded.map { it.backupId })
        assertEquals(listOf(101L, 102L), loaded.first().messageIds)

        PendingCloudActionQueue.queueFile(context).delete()
    }

    @Test
    fun searchQueryMatcher_matchesNameDateAndType() {
        val dec2026Millis = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 25, 12, 0, 0)
        }.timeInMillis

        assertTrue(
            com.televault.aakif.util.SearchQueryMatcher.matches(
                query = "dec 2026 video whatsapp",
                fileName = "VID-20261225-WA0001.mp4",
                mimeType = "video/mp4",
                timestampMillis = dec2026Millis
            )
        )
        assertTrue(
            com.televault.aakif.util.SearchQueryMatcher.matches(
                query = "pdf document",
                fileName = "Tax_Receipt.pdf",
                mimeType = "application/pdf",
                timestampMillis = dec2026Millis
            )
        )
        assertFalse(
            com.televault.aakif.util.SearchQueryMatcher.matches(
                query = "january video",
                fileName = "VID-20261225-WA0001.mp4",
                mimeType = "video/mp4",
                timestampMillis = dec2026Millis
            )
        )
    }

    @Test
    fun mediaIndexSyncEngine_excludesAndPurgesMasterIndexFromVaultEntriesAndRuns() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val vaultDao = db.cloudVaultDao()
            val backupDao = db.cloudBackupDao()

            // Simulate legacy 0 B TV_MASTER_INDEX rows left over from earlier app versions
            vaultDao.upsert(
                CloudVaultEntryEntity(
                    backupId = SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID,
                    originalFileName = "televault_master_index.tvidx",
                    totalPlainSizeBytes = 0L,
                    totalEncryptedSizeBytes = 0L
                )
            )
            backupDao.upsertBackupRun(
                CloudBackupRunEntity(
                    backupId = SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID,
                    originalFileName = "televault_master_index.tvidx",
                    createdAtMillis = 1_700_000_000_000L,
                    backupMode = "INDEX",
                    categoriesCsv = "",
                    itemCount = 1,
                    skippedUnchangedCount = 0,
                    deduplicatedCount = 0,
                    plainSizeBytes = 0L,
                    encryptedSizeBytes = 0L,
                    plainArchiveSha256 = "",
                    manifestFileId = "",
                    manifestMessageId = 0L,
                    partsJson = "[]",
                    manifestJson = "",
                    status = "COMPLETED"
                )
            )

            val syncedCount = MediaIndexSyncEngine.syncVaultEntries(
                db = db,
                localRuns = listOf(
                    CloudBackupRunEntity(
                        backupId = "BKP_USER_01",
                        originalFileName = "Notes.pdf",
                        createdAtMillis = 1_700_000_100_000L,
                        backupMode = "SELECTIVE",
                        categoriesCsv = "DOCUMENTS",
                        itemCount = 1,
                        skippedUnchangedCount = 0,
                        deduplicatedCount = 0,
                        plainSizeBytes = 4096L,
                        encryptedSizeBytes = 4124L,
                        plainArchiveSha256 = "sha_notes",
                        manifestFileId = "",
                        manifestMessageId = 10L,
                        partsJson = "[]",
                        manifestJson = "",
                        status = "COMPLETED"
                    )
                ),
                remoteBackups = listOf(
                    TelegramRemoteBackupSummary(
                        backupId = SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID,
                        originalFileName = "televault_master_index.tvidx",
                        createdAtMillis = 1_700_000_200_000L,
                        deviceName = "Test Device",
                        backupMode = "INDEX",
                        categories = emptyList(),
                        itemCount = 1,
                        plainArchiveSizeBytes = 0L,
                        plainArchiveSha256 = "",
                        totalEncryptedBytes = 0L,
                        manifestFileId = "",
                        manifestMessageId = 99L,
                        parts = emptyList()
                    ),
                    TelegramRemoteBackupSummary(
                        backupId = "BKP_USER_02",
                        originalFileName = "Holiday.jpg",
                        createdAtMillis = 1_700_000_300_000L,
                        deviceName = "Test Device",
                        backupMode = "MEDIA",
                        categories = listOf("PHOTOS"),
                        itemCount = 1,
                        plainArchiveSizeBytes = 123_456L,
                        plainArchiveSha256 = "sha_holiday",
                        totalEncryptedBytes = 123_484L,
                        manifestFileId = "",
                        manifestMessageId = 100L,
                        parts = emptyList(),
                        libraryCategoryId = "PHOTOS"
                    )
                )
            )

            assertEquals(2, syncedCount)
            assertNull(vaultDao.getById(SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID))
            assertNull(backupDao.getBackupRun(SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID))
            val activeIds = vaultDao.getActiveEntriesList().map { it.backupId }.toSet()
            assertEquals(setOf("BKP_USER_01", "BKP_USER_02"), activeIds)
        } finally {
            db.close()
        }
    }

    @Test
    fun masterIndexRecoveryEngine_exportsNonZeroEncryptedTvidx_andRestoresAfterReinstall() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MasterIndexRecoveryEngine.getLocalIndexFile(context).delete()

        val dbBeforeReinstall = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dbAfterReinstall = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val vaultDao1 = dbBeforeReinstall.cloudVaultDao()
            vaultDao1.upsertFolder(
                CloudFolderEntity(
                    folderPath = "/Docs",
                    displayName = "Docs",
                    parentPath = "/",
                    createdAtMillis = 1_700_000_000_000L
                )
            )
            vaultDao1.upsert(
                CloudVaultEntryEntity(
                    backupId = "BKP_RESTORE_1",
                    originalFileName = "Passport_Scan.pdf",
                    virtualFolderPath = "/Docs",
                    mimeType = "application/pdf",
                    categoryId = "DOCUMENTS",
                    totalPlainSizeBytes = 512_000L,
                    totalEncryptedSizeBytes = 512_028L,
                    sha256 = "abc_passport_sha",
                    createdAtMillis = 1_700_000_050_000L,
                    dateModifiedMillis = 1_700_000_050_000L
                )
            )
            // Even if a stray master index entry existed, export must never embed it
            vaultDao1.upsert(
                CloudVaultEntryEntity(
                    backupId = SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID,
                    originalFileName = "televault_master_index.tvidx",
                    totalPlainSizeBytes = 0L
                )
            )

            val secret = "correct-horse-battery-staple"
            val exportResult = MasterIndexRecoveryEngine.exportEncryptedIndex(context, dbBeforeReinstall, secret)
            assertTrue("Export should succeed", exportResult.isSuccess)
            val exportedFile = exportResult.getOrThrow()
            assertTrue("televault_master_index.tvidx must exist", exportedFile.exists())
            assertTrue("televault_master_index.tvidx must not be 0 B", exportedFile.length() > 35L)

            // Wrong recovery secret must fail decryption
            val wrongSecretImport = MasterIndexRecoveryEngine.importEncryptedIndex(
                exportedFile,
                dbAfterReinstall,
                "wrong-secret"
            )
            assertTrue("Wrong key should reject decryption", wrongSecretImport.isFailure)

            // Correct secret restores folders and entries cleanly after reinstall
            val restoreResult = MasterIndexRecoveryEngine.importEncryptedIndex(
                exportedFile,
                dbAfterReinstall,
                secret
            )
            assertTrue("Restore should succeed", restoreResult.isSuccess)
            assertEquals(1, restoreResult.getOrThrow())

            val restoredFolders = dbAfterReinstall.cloudVaultDao().getFoldersList()
            val restoredEntries = dbAfterReinstall.cloudVaultDao().getActiveEntriesList()
            assertEquals(listOf("/Docs"), restoredFolders.map { it.folderPath })
            assertEquals(1, restoredEntries.size)
            assertEquals("BKP_RESTORE_1", restoredEntries.first().backupId)
            assertEquals("Passport_Scan.pdf", restoredEntries.first().originalFileName)
            assertEquals(512_000L, restoredEntries.first().totalPlainSizeBytes)
        } finally {
            dbBeforeReinstall.close()
            dbAfterReinstall.close()
            MasterIndexRecoveryEngine.getLocalIndexFile(context).delete()
        }
    }
}
