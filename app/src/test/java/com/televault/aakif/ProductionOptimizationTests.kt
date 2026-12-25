package com.televault.aakif

import com.televault.aakif.backup.CircuitState
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupManifest
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.CloudPartDescriptor
import com.televault.aakif.backup.CloudTransferManager
import com.televault.aakif.backup.CloudTransferStage
import com.televault.aakif.backup.DiagnosticLogBuffer
import com.televault.aakif.backup.MasterIndexRecoveryEngine
import com.televault.aakif.backup.SavedMessagesCaptionFormatter
import com.televault.aakif.backup.SettingsRollbackTracker
import com.televault.aakif.backup.TelegramCircuitBreaker
import com.televault.aakif.backup.ThumbnailHelper
import com.televault.aakif.backup.TransferCommandHandler
import com.televault.aakif.backup.TransferDirection
import com.televault.aakif.backup.TransferQueueStatus
import com.televault.aakif.backup.VaultCacheManager
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.data.local.PinCryptoHelper
import com.televault.aakif.data.model.PhotoAlbumFilter
import androidx.compose.ui.geometry.Offset
import com.televault.aakif.ui.screens.PhotoZoomTransformMath
import com.televault.aakif.ui.screens.filterMediaForAlbum
import com.televault.aakif.util.PhotoExifHelper
import com.televault.aakif.util.PhotoExifInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductionOptimizationTests {

    @Test
    fun diagnosticLogBuffer_scrubsSensitiveTokensPathsAndPhones_andCapsAt300() {
        DiagnosticLogBuffer.clear()
        DiagnosticLogBuffer.recordError(
            module = "AUTH",
            code = "ERR_TEST",
            message = "Bearer abc123SECRETtoken failed for +919876543210 file /storage/emulated/0/DCIM/secret_photo.jpg session=xyz987"
        )
        val entries = DiagnosticLogBuffer.snapshot()
        assertEquals(1, entries.size)
        val line = entries.first().formatLine()
        assertFalse(line.contains("abc123SECRETtoken"))
        assertFalse(line.contains("+919876543210"))
        assertFalse(line.contains("secret_photo.jpg"))
        assertFalse(line.contains("xyz987"))

        repeat(350) { idx ->
            DiagnosticLogBuffer.recordInfo("SYNC", "BATCH_$idx", "Processed batch $idx")
        }
        assertEquals(300, DiagnosticLogBuffer.snapshot().size)
        DiagnosticLogBuffer.clear()
    }

    @Test
    fun telegramCircuitBreaker_tripsOnThreshold_andRecoversAfterCooldown() {
        var fakeNow = 1_000_000L
        val breaker = TelegramCircuitBreaker(
            failureThreshold = 3,
            baseCooldownMs = 15_000L,
            maxCooldownMs = 120_000L,
            clockMs = { fakeNow }
        )

        breaker.ensureCanExecute()
        breaker.recordFailure(IllegalStateException("timeout 1"))
        breaker.recordFailure(IllegalStateException("timeout 2"))
        breaker.recordFailure(IllegalStateException("timeout 3"))

        assertEquals(CircuitState.OPEN, breaker.currentState())
        val blockedResult = breaker.ensureCanExecute()
        assertTrue("Open circuit breaker must block immediate calls", blockedResult.isFailure)

        fakeNow += 16_000L
        assertTrue(breaker.ensureCanExecute().isSuccess)
        assertEquals(CircuitState.HALF_OPEN, breaker.currentState())

        breaker.recordSuccess()
        assertEquals(CircuitState.CLOSED, breaker.currentState())
    }

    @Test
    fun telegramCircuitBreaker_honorsFloodWaitCooldown() {
        var fakeNow = 50_000L
        val breaker = TelegramCircuitBreaker(
            failureThreshold = 3,
            baseCooldownMs = 15_000L,
            clockMs = { fakeNow }
        )
        breaker.recordFailure(IllegalStateException("FLOOD_WAIT_45"))
        assertEquals(CircuitState.OPEN, breaker.currentState())
        assertTrue(breaker.remainingCooldownMs() >= 44_000L)
    }

    @Test
    fun masterIndexRecoveryEngine_gzipCompressionReducesEncryptedSize_andRoundTrips() {
        val sampleJson = buildString {
            append("""{"exportedAt":1700000000,"entries":[""")
            repeat(80) { idx ->
                if (idx > 0) append(',')
                append("""{"backupId":"BKP_2026_$idx","originalFileName":"Vacation_Photo_$idx.jpg","virtualFolderPath":"/Photos/2026","mimeType":"image/jpeg","totalPlainSizeBytes":4096000,"sha256":"abcdef0123456789abcdef0123456789"}""")
            }
            append("""],"folders":[]}""")
        }
        val encrypted = MasterIndexRecoveryEngine.compressAndEncryptPayload(
            sampleJson.toByteArray(Charsets.UTF_8),
            "VaultSecret#99"
        )
        assertTrue("Compressed encrypted payload must shrink repetitive JSON substantially", encrypted.size < sampleJson.length)
        val decrypted = MasterIndexRecoveryEngine.decryptAndDecompressPayload(encrypted, "VaultSecret#99")
        assertEquals(sampleJson, decrypted)
    }

    @Test
    fun pinCryptoHelper_usesPbkdf2V1_verifiesCorrectPin_andRejectsWrongPin() {
        val (salt, hash) = PinCryptoHelper.hashPinPbkdf2("4829".toCharArray())
        assertTrue(hash.startsWith("pbkdf2v1:"))
        assertTrue(PinCryptoHelper.verifyPin("4829".toCharArray(), salt, hash))
        assertFalse(PinCryptoHelper.verifyPin("9999".toCharArray(), salt, hash))
    }

    @Test
    fun thumbnailHelper_usesCompact360pxWebpTargets() {
        assertEquals(360, ThumbnailHelper.MAX_DIM_PX)
        assertEquals(64, ThumbnailHelper.WEBP_QUALITY)
        assertEquals(16 * 1024L, ThumbnailHelper.TARGET_MAX_THUMB_BYTES)
    }

    @Test
    fun settingsRollbackTracker_revertsSettingsAndVolumesInReverseOrder() {
        val state = linkedMapOf("system:screen_off_timeout" to "30000", "system:font_scale" to "1.0")
        val volumes = linkedMapOf(3 to 7)
        val tracker = SettingsRollbackTracker()

        tracker.recordSettingBeforeWrite("system", "screen_off_timeout", state["system:screen_off_timeout"])
        state["system:screen_off_timeout"] = "60000"
        tracker.recordSettingBeforeWrite("system", "font_scale", state["system:font_scale"])
        state["system:font_scale"] = "1.2"
        tracker.recordAudioBeforeWrite(3, volumes[3]!!)
        volumes[3] = 12

        val reverted = tracker.rollback(
            applySetting = { ns, k, v ->
                state["$ns:$k"] = v
                true
            },
            applyVolume = { stream, vol ->
                volumes[stream] = vol
            }
        )

        assertEquals(3, reverted)
        assertEquals("30000", state["system:screen_off_timeout"])
        assertEquals("1.0", state["system:font_scale"])
        assertEquals(7, volumes[3])
    }

    @Test
    fun smartAlbums_accuratelyFilterVideosScreenshotsAndWhatsAppAcrossPaths() {
        val sample = listOf(
            GalleryMediaEntity(
                mediaKey = "cam1",
                displayName = "PXL_2026.jpg",
                bucketName = "Camera",
                localPath = "/storage/emulated/0/DCIM/Camera/PXL_2026.jpg",
                mimeType = "image/jpeg",
                isVideo = false
            ),
            GalleryMediaEntity(
                mediaKey = "vid1",
                displayName = "clip.mp4",
                bucketName = "Movies",
                localPath = "/storage/emulated/0/Movies/clip.mp4",
                mimeType = "video/mp4",
                isVideo = true
            ),
            GalleryMediaEntity(
                mediaKey = "ss1",
                displayName = "Screenshot_20260101.png",
                bucketName = "Pictures",
                localPath = "/storage/emulated/0/Pictures/Screenshots/Screenshot_20260101.png",
                mimeType = "image/png",
                isVideo = false
            ),
            GalleryMediaEntity(
                mediaKey = "wa1",
                displayName = "IMG-20260101-WA0002.jpg",
                bucketName = "Images",
                localPath = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/IMG-20260101-WA0002.jpg",
                mimeType = "image/jpeg",
                isVideo = false
            )
        )

        assertEquals(listOf("vid1"), filterMediaForAlbum(sample, PhotoAlbumFilter.VIDEOS).map { it.mediaKey })
        assertEquals(listOf("ss1"), filterMediaForAlbum(sample, PhotoAlbumFilter.SCREENSHOTS).map { it.mediaKey })
        assertEquals(listOf("wa1"), filterMediaForAlbum(sample, PhotoAlbumFilter.WHATSAPP).map { it.mediaKey })
        assertEquals(listOf("cam1"), filterMediaForAlbum(sample, PhotoAlbumFilter.CAMERA).map { it.mediaKey })
    }

    @Test
    fun masterIndexCaption_roundTripsViaParserForAutoDetection() {
        val caption = SavedMessagesCaptionFormatter.formatMasterIndexCaption(
            deviceId = "DEV_Pixel",
            totalEntries = 142,
            fileSizeBytes = 24576L
        )
        val parsed = SavedMessagesCaptionFormatter.parseCaptionMetadata(caption)
        assertEquals(SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID, parsed["BACKUP_ID"])
        assertEquals("142", parsed["ENTRY_COUNT"])
        assertEquals("24576", parsed["FILE_SIZE"])
        assertEquals("DEV_Pixel", parsed["DEVICE_ID"])
    }

    @Test
    fun offlineFavoritesSmartCap_enforcesTotalAndPerFileBudget() {
        val budget500Mb = 500L * 1024L * 1024L
        assertTrue(VaultCacheManager.canAutoPinWithinCap(25L * 1024L * 1024L, 100L * 1024L * 1024L, budget500Mb))
        // Rejects single giant file >40% of cap (e.g. 250 MB in 500 MB cap)
        assertFalse(VaultCacheManager.canAutoPinWithinCap(250L * 1024L * 1024L, 0L, budget500Mb))
        // Rejects when adding file would exceed total budget
        assertFalse(VaultCacheManager.canAutoPinWithinCap(60L * 1024L * 1024L, 470L * 1024L * 1024L, budget500Mb))
    }

    @Test
    fun photoExifHelper_formatsExposureApertureShutterAndResolutionCleanly() {
        assertEquals("f/1.8", PhotoExifHelper.formatAperture("1.8"))
        assertEquals("f/2", PhotoExifHelper.formatAperture("2.0"))
        assertEquals("1/125s", PhotoExifHelper.formatShutterSpeed("0.008"))
        assertEquals("2.5s", PhotoExifHelper.formatShutterSpeed("2.5"))
        assertEquals("24mm", PhotoExifHelper.formatFocalLength("24/1"))
        assertEquals("4.8mm", PhotoExifHelper.formatFocalLength("4.76"))

        val info = PhotoExifInfo(
            width = 4032,
            height = 3024,
            cameraMakeModel = "Google Pixel 9",
            aperture = "f/1.7",
            shutterSpeed = "1/120s",
            iso = "ISO 100",
            focalLength = "24mm"
        )
        assertEquals("4032 × 3024", info.resolutionLabel)
        assertEquals("12.2 MP", info.megapixelsLabel)
        assertEquals("f/1.7 • 1/120s • ISO 100 • 24mm", info.exposureSummary)
        assertTrue(info.hasAnyExifDetails)
    }

    @Test
    fun cloudTransferManager_tracksRestoreLifecycle_pauseResumeFailRetryCompleteAndDismiss() {
        CloudTransferManager.clearAllForTests()
        val manifest = CloudBackupManifest(
            backupId = "BKP_20261225_010203",
            originalFileName = "Complete_Backup.zip",
            createdAtMillis = 1_700_000_000L,
            deviceManufacturer = "Google",
            deviceModel = "Pixel",
            androidVersion = "15",
            sdkInt = 35,
            backupMode = "SELECTIVE",
            categoriesIncluded = listOf(CloudBackupCategory.PHOTOS.id),
            itemCount = 12,
            skippedUnchangedCount = 0,
            deduplicatedCount = 0,
            savedDuplicateBytes = 0L,
            plainArchiveSizeBytes = 64_000_000L,
            plainArchiveSha256 = "abc123",
            totalEncryptedBytes = 64_000_000L,
            parts = listOf(
                CloudPartDescriptor(1, 4, fileName = "p1", telegramFileId = "f1", encryptedSizeBytes = 16_000_000L, encryptedSha256 = "s1"),
                CloudPartDescriptor(2, 4, fileName = "p2", telegramFileId = "f2", encryptedSizeBytes = 16_000_000L, encryptedSha256 = "s2"),
                CloudPartDescriptor(3, 4, fileName = "p3", telegramFileId = "f3", encryptedSizeBytes = 16_000_000L, encryptedSha256 = "s3"),
                CloudPartDescriptor(4, 4, fileName = "p4", telegramFileId = "f4", encryptedSizeBytes = 16_000_000L, encryptedSha256 = "s4")
            )
        )

        CloudTransferManager.enqueueOrActivateRestore(
            manifest = manifest,
            selectedCategories = setOf(CloudBackupCategory.PHOTOS),
            specificEntryPaths = null,
            settingsSelection = null
        )
        assertEquals(TransferQueueStatus.RUNNING, CloudTransferManager.getRestoreEntry(manifest.backupId)?.status)

        val pausedProgress = CloudBackupProgressState(
            isRunning = true,
            isPaused = true,
            backupId = manifest.backupId,
            originalFileName = manifest.originalFileName,
            stage = CloudTransferStage.PAUSED,
            processedBytes = 32_000_000L,
            totalBytes = 64_000_000L,
            currentPart = 3,
            totalParts = 4,
            completedParts = 2,
            progressFraction = 0.28f
        )
        CloudTransferManager.updateRestoreFromProgress(pausedProgress)
        val pausedEntry = CloudTransferManager.getRestoreEntry(manifest.backupId)!!
        assertEquals(TransferQueueStatus.PAUSED, pausedEntry.status)
        assertEquals(2, pausedEntry.completedParts)

        val pausedCaps = CloudTransferManager.capabilitiesForProgress(pausedProgress)
        assertFalse(pausedCaps.canPause)
        assertTrue(pausedCaps.canResume)
        assertTrue(pausedCaps.canCancel)
        assertFalse(pausedCaps.canRetry)

        CloudTransferManager.markRestoreFailed(manifest.backupId, "Network timeout on part 3")
        val failedEntry = CloudTransferManager.getRestoreEntry(manifest.backupId)!!
        assertEquals(TransferQueueStatus.FAILED, failedEntry.status)
        assertEquals("Network timeout on part 3", failedEntry.errorMessage)

        val failedCaps = CloudTransferManager.capabilitiesForProgress(
            pausedProgress.copy(isRunning = false, isPaused = false, stage = CloudTransferStage.FAILED)
        )
        assertTrue(failedCaps.canRetry)
        assertFalse(failedCaps.canPause)

        CloudTransferManager.enqueueOrActivateRestore(
            manifest = manifest,
            selectedCategories = setOf(CloudBackupCategory.PHOTOS),
            specificEntryPaths = null,
            settingsSelection = null
        )
        val retriedEntry = CloudTransferManager.getRestoreEntry(manifest.backupId)!!
        assertEquals(TransferQueueStatus.RUNNING, retriedEntry.status)
        assertEquals(2, retriedEntry.completedParts)
        assertEquals(null, retriedEntry.errorMessage)

        CloudTransferManager.markRestoreCompleted(manifest.backupId)
        val doneEntry = CloudTransferManager.getRestoreEntry(manifest.backupId)!!
        assertEquals(TransferQueueStatus.COMPLETED, doneEntry.status)
        assertEquals(4, doneEntry.completedParts)
        assertEquals(1f, doneEntry.progressFraction)

        CloudTransferManager.removeRestore(manifest.backupId)
        assertTrue(CloudTransferManager.restoreQueue.value.isEmpty())
    }

    @Test
    fun cloudTransferManager_dispatchesNotificationActionsToRegisteredHandler() {
        CloudTransferManager.clearAllForTests()
        val calls = mutableListOf<String>()
        CloudTransferManager.registerHandler(object : TransferCommandHandler {
            override fun pauseActive() { calls += "PAUSE" }
            override fun resumeActive() { calls += "RESUME" }
            override fun togglePauseActive() { calls += "TOGGLE" }
            override fun retryTransfer(id: String, direction: TransferDirection) {
                calls += "RETRY:${direction.name}:$id"
            }
            override fun retryAll() { calls += "RETRY_ALL" }
            override fun cancelActive() { calls += "CANCEL" }
        })

        CloudTransferManager.dispatchNotificationAction(CloudTransferManager.ACTION_PAUSE)
        CloudTransferManager.dispatchNotificationAction(CloudTransferManager.ACTION_RESUME)
        CloudTransferManager.dispatchNotificationAction(
            CloudTransferManager.ACTION_RETRY,
            transferId = "BKP_99",
            directionName = TransferDirection.RESTORE.name
        )
        CloudTransferManager.dispatchNotificationAction(
            CloudTransferManager.ACTION_RETRY,
            transferId = "",
            directionName = TransferDirection.BACKUP.name
        )
        CloudTransferManager.dispatchNotificationAction(CloudTransferManager.ACTION_CANCEL)

        assertEquals(
            listOf("PAUSE", "RESUME", "RETRY:RESTORE:BKP_99", "RETRY_ALL", "CANCEL"),
            calls
        )
        CloudTransferManager.clearAllForTests()
    }

    @Test
    fun photoZoomTransformMath_doubleTapZoomsAroundTapAndResetsTo1x() {
        val (zoomScale, zoomOffset) = PhotoZoomTransformMath.computeDoubleTapTarget(
            currentScale = 1f,
            tapOffset = Offset(300f, 600f),
            containerWidth = 1000f,
            containerHeight = 2000f,
            zoomInScale = 2.5f
        )
        assertEquals(2.5f, zoomScale, 0.001f)
        assertEquals(300f, zoomOffset.x, 0.001f)
        assertEquals(600f, zoomOffset.y, 0.001f)

        val (edgeScale, edgeOffset) = PhotoZoomTransformMath.computeDoubleTapTarget(
            currentScale = 1f,
            tapOffset = Offset(-500f, -500f),
            containerWidth = 1000f,
            containerHeight = 2000f,
            zoomInScale = 2.5f
        )
        assertEquals(2.5f, edgeScale, 0.001f)
        assertEquals(750f, edgeOffset.x, 0.001f)
        assertEquals(1500f, edgeOffset.y, 0.001f)

        val (resetScale, resetOffset) = PhotoZoomTransformMath.computeDoubleTapTarget(
            currentScale = 2.5f,
            tapOffset = Offset(500f, 1000f),
            containerWidth = 1000f,
            containerHeight = 2000f
        )
        assertEquals(1f, resetScale, 0.001f)
        assertEquals(Offset.Zero, resetOffset)
    }

    @Test
    fun photoZoomTransformMath_pinchPanAnchorsCentroidAndClampsBounds() {
        val (scale1, offset1) = PhotoZoomTransformMath.computePinchPanTransform(
            currentScale = 1f,
            currentOffset = Offset.Zero,
            zoomChange = 2f,
            panChange = Offset.Zero,
            centroid = Offset(700f, 1200f),
            containerWidth = 1000f,
            containerHeight = 2000f
        )
        assertEquals(2f, scale1, 0.001f)
        assertEquals(-200f, offset1.x, 0.001f)
        assertEquals(-200f, offset1.y, 0.001f)

        val (maxScale, clampedOffset) = PhotoZoomTransformMath.computePinchPanTransform(
            currentScale = 2f,
            currentOffset = offset1,
            zoomChange = 3f,
            panChange = Offset(9000f, -9000f),
            centroid = Offset(500f, 1000f),
            containerWidth = 1000f,
            containerHeight = 2000f
        )
        assertEquals(4.5f, maxScale, 0.001f)
        assertEquals(1750f, clampedOffset.x, 0.001f)
        assertEquals(-3500f, clampedOffset.y, 0.001f)

        val (pinchOutScale, pinchOutOffset) = PhotoZoomTransformMath.computePinchPanTransform(
            currentScale = 2f,
            currentOffset = offset1,
            zoomChange = 0.45f,
            panChange = Offset(20f, 20f),
            centroid = Offset(500f, 1000f),
            containerWidth = 1000f,
            containerHeight = 2000f
        )
        assertEquals(1f, pinchOutScale, 0.001f)
        assertEquals(Offset.Zero, pinchOutOffset)
    }
}
