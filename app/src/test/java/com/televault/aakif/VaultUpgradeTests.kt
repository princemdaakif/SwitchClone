package com.televault.aakif

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.televault.aakif.backup.AppDataBackupManager
import com.televault.aakif.backup.EncryptedVaultPrefs
import com.televault.aakif.backup.NetworkAdaptationEngine
import com.televault.aakif.backup.PendingCloudActionQueue
import com.televault.aakif.backup.PerAppBackupConfig
import com.televault.aakif.data.model.NetworkPerformanceMode
import com.televault.aakif.data.model.WhatsAppBackupSchedule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
}
