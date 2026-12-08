package com.example

import com.example.backup.BackupCryptoEngine
import com.example.util.Formatters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val plain = "SwitchClone | Developed by AAKIF - Telegram Cloud Backup Payload".toByteArray()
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
            password = "SwitchClonePassword!".toCharArray(),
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
            password = "SwitchClonePassword!".toCharArray(),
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
}
