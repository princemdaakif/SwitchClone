package com.televault.aakif

import com.televault.aakif.backup.BackupCryptoEngine
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.SavedMessagesCaptionFormatter
import com.televault.aakif.backup.SavedMessagesLibraryCategory
import com.televault.aakif.util.Formatters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupCryptoAndThemeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `encryptBytes and decryptBytes roundtrip succeeds and rejects wrong password`() {
        val plain = "TeleVault | Developed by AAKIF - Telegram Cloud Backup Payload".toByteArray()
        val encrypted = BackupCryptoEngine.encryptBytes(plain, "StrongPass#2026".toCharArray())
        val decrypted = BackupCryptoEngine.decryptBytes(encrypted, "StrongPass#2026".toCharArray())
        assertArrayEquals(plain, decrypted)

        var failedWithWrongPass = false
        try {
            BackupCryptoEngine.decryptBytes(encrypted, "WrongPass".toCharArray())
        } catch (_: Exception) {
            failedWithWrongPass = true
        }
        assertTrue("Decryption with wrong password must fail GCM authentication", failedWithWrongPass)
    }

    @Test
    fun `splitAndEncryptArchive splits into numbered part001 files and decryptAndReassembleParts merges accurately`() {
        val sourceFile = tempFolder.newFile("Complete_Backup.zip")
        val rawBytes = ByteArray(1_350_000)
        Random(42L).nextBytes(rawBytes)
        sourceFile.writeBytes(rawBytes)

        val expectedSha256 = Formatters.sha256(sourceFile)
        val partsDir = tempFolder.newFolder("split_parts")

        val parts = BackupCryptoEngine.splitAndEncryptArchive(
            plainArchive = sourceFile,
            password = "TeleVaultPassword!".toCharArray(),
            outputDir = partsDir,
            originalFileName = "Complete_Backup.zip",
            maxPlainChunkBytes = 512 * 1024L
        )

        assertEquals(3, parts.size)
        assertEquals("Complete_Backup.zip.part001", parts[0].file.name)
        assertEquals("Complete_Backup.zip.part002", parts[1].file.name)
        assertEquals("Complete_Backup.zip.part003", parts[2].file.name)

        val mergedFile = File(tempFolder.root, "Merged_Complete_Backup.zip")
        val mergedSha256 = BackupCryptoEngine.decryptAndReassembleParts(
            partFiles = parts.map { it.file },
            password = "TeleVaultPassword!".toCharArray(),
            outPlainArchive = mergedFile,
            expectedPlainSha256 = expectedSha256
        )

        assertEquals(expectedSha256, mergedSha256)
        assertArrayEquals(rawBytes, mergedFile.readBytes())
    }

    @Test
    fun `extractZipSafely blocks Zip-Slip path traversal entries`() {
        val maliciousZip = tempFolder.newFile("malicious.zip")
        ZipOutputStream(FileOutputStream(maliciousZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../../outside_target.txt"))
            zos.write("escape".toByteArray())
            zos.closeEntry()
        }

        val extractDir = tempFolder.newFolder("safe_extract")
        var blocked = false
        try {
            BackupCryptoEngine.extractZipSafely(maliciousZip, extractDir)
        } catch (_: SecurityException) {
            blocked = true
        }
        assertTrue("Zip-Slip traversal entry must throw SecurityException", blocked)
    }

    @Test
    fun `computeLocalPasswordVerifier produces deterministic verifier and rejects wrong passphrase`() {
        val salt = BackupCryptoEngine.generateRandomSalt()
        val verifier1 = BackupCryptoEngine.computeLocalPasswordVerifier("482600".toCharArray(), salt)
        val verifier2 = BackupCryptoEngine.computeLocalPasswordVerifier("482600".toCharArray(), salt)
        val wrongVerifier = BackupCryptoEngine.computeLocalPasswordVerifier("000000".toCharArray(), salt)
        assertEquals(verifier1, verifier2)
        assertFalse(verifier1 == wrongVerifier)
    }

    @Test
    fun `SavedMessagesCaptionFormatter formats and parses all 9 required Saved Messages fields`() {
        val caption = SavedMessagesCaptionFormatter.formatPartCaption(
            backupId = "BKP_20261207_210000_ABCD",
            libraryCategory = SavedMessagesLibraryCategory.VIDEOS,
            originalFileName = "Family_4K_Video.mp4",
            partNumber = 2,
            totalParts = 5,
            fileSizeBytes = 16_777_216L,
            backupDateUtc = "2026-12-07 21:00:00 UTC",
            sha256Checksum = "a1b2c3d4e5f60123456789abcdefa1b2c3d4e5f60123456789abcdef01234567",
            deviceId = "DEV_VIVO_T2PRO",
            backupMode = "SINGLE_LARGE_FILE"
        )

        assertTrue(caption.contains("BACKUP_ID: BKP_20261207_210000_ABCD"))
        assertTrue(caption.contains("CATEGORY: 🎬 Videos (VIDEOS)"))
        assertTrue(caption.contains("ORIGINAL_FILENAME: Family_4K_Video.mp4"))
        assertTrue(caption.contains("PART_NUMBER: 002"))
        assertTrue(caption.contains("TOTAL_PARTS: 005"))
        assertTrue(caption.contains("FILE_SIZE: 16777216"))
        assertTrue(caption.contains("BACKUP_DATE: 2026-12-07 21:00:00 UTC"))
        assertTrue(caption.contains("SHA256_CHECKSUM: a1b2c3d4e5f60123456789abcdefa1b2c3d4e5f60123456789abcdef01234567"))
        assertTrue(caption.contains("DEVICE_ID: DEV_VIVO_T2PRO"))

        val parsed = SavedMessagesCaptionFormatter.parseCaptionMetadata(caption)
        assertEquals("BKP_20261207_210000_ABCD", parsed["BACKUP_ID"])
        assertEquals("🎬 Videos (VIDEOS)", parsed["CATEGORY"])
        assertEquals("Family_4K_Video.mp4", parsed["ORIGINAL_FILENAME"])
        assertEquals("002", parsed["PART_NUMBER"])
        assertEquals("005", parsed["TOTAL_PARTS"])
        assertEquals("16777216", parsed["FILE_SIZE"])
        assertEquals("2026-12-07 21:00:00 UTC", parsed["BACKUP_DATE"])
        assertEquals("a1b2c3d4e5f60123456789abcdefa1b2c3d4e5f60123456789abcdef01234567", parsed["SHA256_CHECKSUM"])
        assertEquals("DEV_VIVO_T2PRO", parsed["DEVICE_ID"])
    }

    @Test
    fun `SavedMessagesLibraryCategory maps all 10 official TeleVault backup categories`() {
        assertEquals(10, SavedMessagesLibraryCategory.entries.size)
        assertEquals(
            SavedMessagesLibraryCategory.PHOTOS,
            SavedMessagesLibraryCategory.resolveForBackup(setOf(CloudBackupCategory.PHOTOS), null)
        )
        assertEquals(
            SavedMessagesLibraryCategory.SMS_CALL_LOGS,
            SavedMessagesLibraryCategory.resolveForBackup(
                setOf(CloudBackupCategory.SMS, CloudBackupCategory.CALL_LOGS),
                null
            )
        )
        assertEquals(
            SavedMessagesLibraryCategory.APK_APPLICATIONS,
            SavedMessagesLibraryCategory.resolveForBackup(
                setOf(CloudBackupCategory.APPS_APK, CloudBackupCategory.APPS_LIST),
                null
            )
        )
        assertEquals(
            SavedMessagesLibraryCategory.FULL_DEVICE_BACKUP,
            SavedMessagesLibraryCategory.resolveForBackup(
                setOf(
                    CloudBackupCategory.PHOTOS,
                    CloudBackupCategory.CONTACTS,
                    CloudBackupCategory.APPS_APK,
                    CloudBackupCategory.SYSTEM_SETTINGS
                ),
                null
            )
        )
    }
}
