package com.televault.aakif

import com.televault.aakif.backup.AppDataBackupManager
import com.televault.aakif.backup.AppDataBackupTarget
import com.televault.aakif.backup.LocalDeviceMediaScanner
import com.televault.aakif.backup.WhatsAppInstallationInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AppDataAndScannerTest {

    @Test
    fun targetsSerializationRoundTripPreservesFields() {
        val input = listOf(
            AppDataBackupTarget(
                id = "wa_1",
                label = "Notes App",
                packageName = "com.example.notes",
                folderPath = "/storage/emulated/0/Android/media/com.example.notes",
                requiresShizuku = false,
                lastBackupMillis = 1_700_000_000_000L,
                lastBackupBytes = 4096L,
                lastBackupId = "bkp_123"
            )
        )
        val encoded = AppDataBackupManager.encodeTargets(input)
        val decoded = AppDataBackupManager.decodeTargets(encoded)
        assertEquals(input, decoded)
    }

    @Test
    fun whatsappEstimatedSizeRespectsIncludeVideosToggle() {
        val info = WhatsAppInstallationInfo(
            packageName = "com.whatsapp",
            displayName = "WhatsApp",
            isInstalled = true,
            rootDirPath = "/tmp/WhatsApp",
            hasReadableData = true,
            dbAndBackupsBytes = 1000L,
            mediaWithoutVideoBytes = 2500L,
            videoBytes = 9000L,
            fileCount = 12
        )
        assertEquals(3500L, info.estimatedBackupBytes(includeVideos = false))
        assertEquals(12500L, info.estimatedBackupBytes(includeVideos = true))
    }

    @Test
    fun restoreWhatsAppZipPreventsZipSlipAndExtractsValidFiles() = runTest {
        val tempRoot = Files.createTempDirectory("televault_wa_test").toFile()
        try {
            val zipFile = File(tempRoot, "backup.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry("WhatsApp/Databases/msgstore.db.crypt14"))
                zos.write("db_payload".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("../../escaped.txt"))
                zos.write("evil".toByteArray())
                zos.closeEntry()
            }

            val waDir = File(tempRoot, "restored/WhatsApp")
            val info = WhatsAppInstallationInfo(
                packageName = "com.whatsapp",
                displayName = "WhatsApp",
                isInstalled = true,
                rootDirPath = waDir.absolutePath,
                hasReadableData = false,
                dbAndBackupsBytes = 0L,
                mediaWithoutVideoBytes = 0L,
                videoBytes = 0L,
                fileCount = 0
            )
            val result = AppDataBackupManager.restoreWhatsAppZipArchive(zipFile, info)
            assertTrue(result.isSuccess)
            assertEquals(1, result.getOrNull())
            assertTrue(File(waDir, "Databases/msgstore.db.crypt14").exists())
            assertFalse(File(tempRoot, "escaped.txt").exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun deviceDirectoryLoaderListsFoldersFirstWithItemCounts() = runTest {
        val tempRoot = Files.createTempDirectory("televault_dir_test").toFile()
        try {
            val subDir = File(tempRoot, "DCIM")
            subDir.mkdirs()
            File(subDir, "photo1.jpg").writeBytes(ByteArray(128))
            File(subDir, "photo2.jpg").writeBytes(ByteArray(256))
            File(tempRoot, "readme.pdf").writeBytes(ByteArray(64))

            val items = LocalDeviceMediaScanner.loadDeviceDirectoryItems(tempRoot.absolutePath)
            assertEquals(2, items.size)
            assertTrue(items[0].isDirectory)
            assertEquals("DCIM", items[0].name)
            assertEquals(2, items[0].folderItemCount)
            assertEquals(384L, items[0].sizeBytes)
            assertFalse(items[1].isDirectory)
            assertEquals("readme.pdf", items[1].name)
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
