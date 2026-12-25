package com.televault.aakif.backup

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.util.Base64
import com.televault.aakif.data.clone.CloneDataHelpers
import com.televault.aakif.data.local.AppDatabase
import com.televault.aakif.data.local.CloudRestoreRunEntity
import com.televault.aakif.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class CloudRestoreManager(
    private val context: Context,
    private val client: TelegramCloudClient = TelegramCloudClient()
) {
    private val db = AppDatabase.getInstance(context)
    private val dao = db.cloudBackupDao()
    private val json = Json { ignoreUnknownKeys = true }

    val isPausedFlag = AtomicBoolean(false)
    val isCancelledFlag = AtomicBoolean(false)
    val isRestoreActive = AtomicBoolean(false)

    private fun checkPauseAndCancel(
        onPaused: (() -> Unit)? = null
    ) {
        var notifiedPause = false
        while (isPausedFlag.get()) {
            if (isCancelledFlag.get()) error("Restore cancelled by user")
            if (!notifiedPause) {
                onPaused?.invoke()
                notifiedPause = true
            }
            Thread.sleep(250)
        }
        if (isCancelledFlag.get()) error("Restore cancelled by user")
    }

    suspend fun decryptRemoteManifest(
        remote: TelegramRemoteBackupSummary,
        backendUrl: String,
        sessionToken: String,
        password: CharArray
    ): Result<CloudBackupManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = if (remote.encryptedManifestBase64.isNotBlank()) {
                Base64.decode(remote.encryptedManifestBase64, Base64.DEFAULT)
            } else {
                require(remote.manifestFileId.isNotBlank()) { "Manifest file missing in Telegram Saved Messages" }
                val tmp = File(context.cacheDir, "manifest_dl_${remote.backupId}.scbak")
                client.downloadFileByIdWithRetry(backendUrl, sessionToken, remote.manifestFileId, tmp).getOrThrow()
                tmp.readBytes().also { tmp.delete() }
            }
            val plain = BackupCryptoEngine.decryptBytes(bytes, password).toString(Charsets.UTF_8)
            json.decodeFromString<CloudBackupManifest>(plain)
        }
    }

    /**
     * Ensures existing restored files on disk are NEVER overwritten by appending a unique counter suffix
     * whenever a destination file already exists.
     */
    private fun resolveNonOverwritingDestination(baseDir: File, relativePath: String): File {
        val candidate = File(baseDir, relativePath).canonicalFile
        require(candidate.path.startsWith(baseDir.canonicalFile.path + File.separator)) {
            "Path traversal blocked: $relativePath"
        }
        if (!candidate.exists()) return candidate

        val parent = candidate.parentFile ?: baseDir
        val nameWithoutExt = candidate.nameWithoutExtension
        val ext = candidate.extension
        var counter = 1
        while (true) {
            val nextName = if (ext.isNotEmpty()) "${nameWithoutExt}_($counter).$ext" else "${nameWithoutExt}_($counter)"
            val nextFile = File(parent, nextName)
            if (!nextFile.exists()) return nextFile
            counter++
        }
    }

    suspend fun performCloudRestore(
        backendUrl: String,
        sessionToken: String,
        manifest: CloudBackupManifest,
        password: CharArray,
        selectedCategories: Set<CloudBackupCategory>,
        specificEntryPaths: Set<String>?,
        accessMode: BackupAccessMode,
        settingsSelection: SystemSettingsRestoreSelection? = null,
        onProgress: (CloudBackupProgressState) -> Unit
    ): Result<RestoreReportSummary> = withContext(Dispatchers.IO) {
        if (!isRestoreActive.compareAndSet(false, true)) {
            return@withContext Result.failure(IllegalStateException("A restore operation is already in progress."))
        }
        isPausedFlag.set(false)
        isCancelledFlag.set(false)

        try {
            runCatching {
                require(password.isNotEmpty()) { "Enter your decryption password." }

                val originalName = manifest.originalFileName.ifBlank { "${manifest.backupId}.zip" }
                val libraryCategory = SavedMessagesLibraryCategory.fromId(manifest.libraryCategoryId)
                val workDir = File(context.cacheDir, "cloud_restore/${manifest.backupId}").apply { mkdirs() }
                val partsDir = File(workDir, "parts").apply { mkdirs() }
                val mergedTmpFile = File(workDir, "$originalName.tmp")
                val mergedFile = File(workDir, originalName)
                val extractedDir = File(workDir, "extracted").apply { mkdirs() }

                onProgress(
                    CloudBackupProgressState(
                        isRunning = true,
                        backupId = manifest.backupId,
                        originalFileName = originalName,
                        libraryCategoryLabel = libraryCategory.displayTitle,
                        stage = CloudTransferStage.FINDING_BACKUP,
                        operationLabel = "Searching Saved Messages for ${manifest.backupId}",
                        phaseLabel = "${libraryCategory.displayTitle} • Locating & ordering ${manifest.parts.size} part(s)...",
                        progressFraction = 0.03f
                    )
                )

                // Search Saved Messages by BACKUP_ID to discover and verify all matching parts,
                // guaranteeing different backups are never mixed.
                val searchResponse = client.searchSavedMessagesByBackupId(
                    backendBaseUrl = backendUrl,
                    sessionToken = sessionToken,
                    backupId = manifest.backupId
                ).getOrNull()

                val searchedPartsByIndex = searchResponse?.messages
                    ?.filter { it.backupId == manifest.backupId && it.partNumber > 0 }
                    ?.associateBy { it.partNumber }
                    .orEmpty()

                // Reconcile manifest parts with Saved Messages search metadata and sort strictly by partIndex
                val orderedParts = manifest.parts
                    .map { part ->
                        val matchedMsg = searchedPartsByIndex[part.partIndex]
                        if (matchedMsg != null && matchedMsg.fileId.isNotBlank()) {
                            part.copy(
                                telegramFileId = matchedMsg.fileId,
                                telegramMessageId = if (matchedMsg.messageId > 0L) matchedMsg.messageId else part.telegramMessageId
                            )
                        } else {
                            part
                        }
                    }
                    .sortedBy { it.partIndex }

                val expectedTotal = orderedParts.firstOrNull()?.totalParts ?: orderedParts.size
                require(orderedParts.isNotEmpty()) { "Backup manifest contains zero parts." }
                require(orderedParts.size == expectedTotal) {
                    "Missing parts in Saved Messages for ${manifest.backupId}: found ${orderedParts.size} of $expectedTotal parts."
                }
                orderedParts.forEachIndexed { idx, p ->
                    require(p.partIndex == idx + 1) { "Gap in backup parts at index ${idx + 1}" }
                    require(p.telegramFileId.isNotBlank()) { "Part ${p.partIndex} is missing a Saved Messages file ID." }
                }

                // Check free device space before downloading & merging
                val stat = runCatching { StatFs(workDir.absolutePath) }.getOrNull()
                val requiredFree = manifest.totalEncryptedBytes + manifest.plainArchiveSizeBytes + 32L * 1024L * 1024L
                if (stat != null && stat.availableBytes < requiredFree) {
                    error("Insufficient storage to restore: need ${Formatters.formatBytes(requiredFree)}, free ${Formatters.formatBytes(stat.availableBytes)}.")
                }

                val totalEnc = manifest.totalEncryptedBytes.coerceAtLeast(1L)
                var downloadedSoFar = 0L
                val dlStartMs = System.currentTimeMillis()
                val partFiles = mutableListOf<File>()

                orderedParts.forEachIndexed { idx, part ->
                    checkPauseAndCancel {
                        onProgress(
                            CloudBackupProgressState(
                                isRunning = true,
                                isPaused = true,
                                backupId = manifest.backupId,
                                originalFileName = originalName,
                                libraryCategoryLabel = libraryCategory.displayTitle,
                                stage = CloudTransferStage.PAUSED,
                                operationLabel = "Restore Paused ($idx/${orderedParts.size} parts)",
                                phaseLabel = "Tap Resume to continue downloading ${part.fileName}",
                                processedBytes = downloadedSoFar,
                                totalBytes = totalEnc,
                                currentPart = part.partIndex,
                                totalParts = part.totalParts,
                                completedParts = idx,
                                checksumStatus = "Paused • ${idx}/${orderedParts.size} verified",
                                progressFraction = 0.05f + (0.45f * downloadedSoFar.toFloat() / totalEnc)
                            )
                        )
                    }
                    val outPart = File(partsDir, part.fileName.ifBlank { "${originalName}.part${part.partIndex}" })
                    val baseOffset = downloadedSoFar

                    client.downloadFileByIdWithRetry(
                        backendBaseUrl = backendUrl,
                        sessionToken = sessionToken,
                        fileId = part.telegramFileId,
                        outFile = outPart,
                        expectedSha256 = part.encryptedSha256,
                        shouldPauseOrCancel = { isPausedFlag.get() to isCancelledFlag.get() }
                    ) { read, _ ->
                        val totalNow = (baseOffset + read).coerceAtMost(totalEnc)
                        val elapsedSec = ((System.currentTimeMillis() - dlStartMs) / 1000.0).coerceAtLeast(0.5)
                        val speed = (totalNow / elapsedSec).toLong()
                        val eta = if (speed > 0) ((totalEnc - totalNow) / speed).coerceAtLeast(0L) else 0L
                        onProgress(
                            CloudBackupProgressState(
                                isRunning = true,
                                isPaused = isPausedFlag.get(),
                                backupId = manifest.backupId,
                                originalFileName = originalName,
                                libraryCategoryLabel = libraryCategory.displayTitle,
                                stage = if (isPausedFlag.get()) CloudTransferStage.PAUSED else CloudTransferStage.DOWNLOADING_PARTS,
                                operationLabel = "Downloading Part ${part.partIndex} of ${part.totalParts} from Saved Messages",
                                phaseLabel = "${part.fileName} • Verified per-part SHA-256",
                                processedBytes = totalNow,
                                totalBytes = totalEnc,
                                currentPart = part.partIndex,
                                totalParts = part.totalParts,
                                completedParts = idx,
                                checksumStatus = "Verifying Part ${part.partIndex}/${part.totalParts}",
                                speedBytesPerSec = speed,
                                etaSeconds = eta,
                                progressFraction = 0.05f + (0.45f * totalNow.toFloat() / totalEnc)
                            )
                        )
                    }.getOrThrow()

                    downloadedSoFar += part.encryptedSizeBytes
                    partFiles += outPart
                    onProgress(
                        CloudBackupProgressState(
                            isRunning = true,
                            isPaused = isPausedFlag.get(),
                            backupId = manifest.backupId,
                            originalFileName = originalName,
                            libraryCategoryLabel = libraryCategory.displayTitle,
                            stage = if (isPausedFlag.get()) CloudTransferStage.PAUSED else CloudTransferStage.DOWNLOADING_PARTS,
                            operationLabel = "Verified Part ${part.partIndex} of ${part.totalParts}",
                            phaseLabel = "${part.fileName} • SHA-256 verified",
                            processedBytes = downloadedSoFar.coerceAtMost(totalEnc),
                            totalBytes = totalEnc,
                            currentPart = part.partIndex,
                            totalParts = part.totalParts,
                            completedParts = idx + 1,
                            checksumStatus = "Verified ${idx + 1}/${part.totalParts} parts",
                            progressFraction = 0.05f + (0.45f * downloadedSoFar.coerceAtMost(totalEnc).toFloat() / totalEnc)
                        )
                    )
                }

                checkPauseAndCancel {
                    onProgress(
                        CloudBackupProgressState(
                            isRunning = true,
                            isPaused = true,
                            backupId = manifest.backupId,
                            originalFileName = originalName,
                            libraryCategoryLabel = libraryCategory.displayTitle,
                            stage = CloudTransferStage.PAUSED,
                            operationLabel = "Restore Paused (Ready to Merge)",
                            phaseLabel = "All ${partFiles.size} part(s) verified • Tap Resume",
                            processedBytes = totalEnc,
                            totalBytes = totalEnc,
                            currentPart = partFiles.size,
                            totalParts = partFiles.size,
                            completedParts = partFiles.size,
                            checksumStatus = "Parts Verified",
                            progressFraction = 0.50f
                        )
                    )
                }

                // Buffered streaming decryption & merge into originalFileName
                onProgress(
                    CloudBackupProgressState(
                        isRunning = true,
                        backupId = manifest.backupId,
                        originalFileName = originalName,
                        libraryCategoryLabel = libraryCategory.displayTitle,
                        stage = CloudTransferStage.MERGING_FILES,
                        operationLabel = "Auto-Merging & Decrypting $originalName",
                        phaseLabel = "Streaming ${partFiles.size} part(s) cleanly...",
                        processedBytes = totalEnc,
                        totalBytes = totalEnc,
                        currentPart = partFiles.size,
                        totalParts = partFiles.size,
                        completedParts = partFiles.size,
                        mergeProgress = 0.05f,
                        checksumStatus = "Checking AES-GCM Tags",
                        progressFraction = 0.52f
                    )
                )

                BackupCryptoEngine.decryptAndReassembleParts(
                    partFiles = partFiles,
                    password = password,
                    outPlainArchive = mergedTmpFile,
                    expectedPlainSha256 = manifest.plainArchiveSha256
                ) { partIdx, totalParts, mergedBytes, totalMerged ->
                    val mFrac = (mergedBytes.toFloat() / totalMerged.coerceAtLeast(1L)).coerceIn(0f, 1f)
                    onProgress(
                        CloudBackupProgressState(
                            isRunning = true,
                            backupId = manifest.backupId,
                            originalFileName = originalName,
                            libraryCategoryLabel = libraryCategory.displayTitle,
                            stage = CloudTransferStage.MERGING_FILES,
                            operationLabel = "Merging Part $partIdx of $totalParts",
                            phaseLabel = "Merging into $originalName...",
                            processedBytes = mergedBytes,
                            totalBytes = manifest.plainArchiveSizeBytes.coerceAtLeast(totalMerged),
                            currentPart = partIdx,
                            totalParts = totalParts,
                            completedParts = totalParts,
                            mergeProgress = mFrac,
                            checksumStatus = "Verifying Complete File SHA-256",
                            progressFraction = 0.52f + (0.20f * mFrac)
                        )
                    )
                }

                if (mergedFile.exists()) mergedFile.delete()
                check(mergedTmpFile.renameTo(mergedFile)) { "Atomic merge rename failed" }
                DiagnosticLogBuffer.recordInfo("RESTORE", "MERGE_VERIFIED", "Merged archive SHA-256 verified")

                // Only delete temp downloaded part chunks AFTER merged SHA-256 verification succeeds!
                partsDir.deleteRecursively()

                val restoredRoot = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "TeleVault/Restored/${manifest.backupId}"
                ).apply { mkdirs() }

                val restoredItems = mutableListOf<String>()
                val partialItems = mutableListOf<String>()
                val skippedPermissions = mutableListOf<String>()
                val failedItems = mutableListOf<String>()
                val pendingApks = mutableListOf<String>()

                if (manifest.isRawSingleFile) {
                    val destFile = resolveNonOverwritingDestination(restoredRoot, originalName)
                    destFile.parentFile?.mkdirs()
                    mergedFile.copyTo(destFile, overwrite = false)
                    restoredItems += "${destFile.name} (${Formatters.formatBytes(destFile.length())})"
                    if (destFile.extension.equals("apk", ignoreCase = true)) {
                        pendingApks += destFile.absolutePath
                    }
                } else {
                    val allowedPrefixes = CloudBackupCategory.entries
                        .filter { it in selectedCategories }
                        .map { it.zipPrefix }

                    checkPauseAndCancel()
                    onProgress(
                        CloudBackupProgressState(
                            isRunning = true,
                            backupId = manifest.backupId,
                            originalFileName = originalName,
                            libraryCategoryLabel = libraryCategory.displayTitle,
                            stage = CloudTransferStage.EXTRACTING_ARCHIVE,
                            operationLabel = "Extracting Verified Archive",
                            phaseLabel = "Validating Zip-Slip safety & extracting files...",
                            mergeProgress = 1f,
                            extractProgress = 0.1f,
                            checksumStatus = "Complete File SHA-256 Verified",
                            progressFraction = 0.74f
                        )
                    )

                    val extractedFiles = BackupCryptoEngine.extractZipSafely(
                        zipFile = mergedFile,
                        targetDir = extractedDir,
                        entryFilter = { entryName ->
                            if (specificEntryPaths != null) {
                                entryName in specificEntryPaths
                            } else {
                                allowedPrefixes.any { prefix ->
                                    entryName.startsWith(prefix) ||
                                        (prefix.startsWith("system/") && entryName == "system/system_snapshot.json")
                                }
                            }
                        }
                    ) { count, entryName ->
                        val eFrac = (count.toFloat() / manifest.entries.size.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onProgress(
                            CloudBackupProgressState(
                                isRunning = true,
                                backupId = manifest.backupId,
                                originalFileName = originalName,
                                libraryCategoryLabel = libraryCategory.displayTitle,
                                stage = CloudTransferStage.EXTRACTING_ARCHIVE,
                                operationLabel = "Extracting Files ($count extracted)",
                                phaseLabel = "Extracting $entryName...",
                                mergeProgress = 1f,
                                extractProgress = eFrac,
                                checksumStatus = "SHA-256 Verified",
                                progressFraction = 0.74f + (0.14f * eFrac)
                            )
                        )
                    }

                    restoreExtractedCategories(
                        extractedDir = extractedDir,
                        extractedFiles = extractedFiles,
                        restoredRoot = restoredRoot,
                        selectedCategories = selectedCategories,
                        accessMode = accessMode,
                        settingsSelection = settingsSelection,
                        restoredItems = restoredItems,
                        partialItems = partialItems,
                        skippedPermissions = skippedPermissions,
                        failedItems = failedItems,
                        pendingApks = pendingApks
                    ) { idx, total ->
                        val rFrac = (idx.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onProgress(
                            CloudBackupProgressState(
                                isRunning = true,
                                backupId = manifest.backupId,
                                originalFileName = originalName,
                                libraryCategoryLabel = libraryCategory.displayTitle,
                                stage = CloudTransferStage.RESTORING_DATA,
                                operationLabel = "Restoring Data (${idx + 1}/$total)",
                                phaseLabel = "Applying restored files & settings...",
                                mergeProgress = 1f,
                                extractProgress = 1f,
                                checksumStatus = "SHA-256 Verified",
                                progressFraction = 0.88f + (0.11f * rFrac)
                            )
                        )
                    }
                }

                workDir.deleteRecursively()
                val report = RestoreReportSummary(
                    backupId = manifest.backupId,
                    originalFileName = originalName,
                    libraryCategoryTitle = libraryCategory.displayTitle,
                    mergedFileVerified = true,
                    totalRequested = restoredItems.size + partialItems.size + skippedPermissions.size + failedItems.size,
                    restoredItems = restoredItems,
                    partialItems = partialItems,
                    skippedPermissions = skippedPermissions,
                    failedItems = failedItems,
                    pendingApkPaths = pendingApks
                )

                onProgress(
                    CloudBackupProgressState(
                        isRunning = false,
                        backupId = manifest.backupId,
                        originalFileName = originalName,
                        libraryCategoryLabel = libraryCategory.displayTitle,
                        stage = CloudTransferStage.COMPLETED,
                        operationLabel = "Merge & Restore Complete",
                        phaseLabel = "Restored ${restoredItems.size} item(s) to Downloads/TeleVault/Restored/${manifest.backupId}",
                        mergeProgress = 1f,
                        extractProgress = 1f,
                        checksumStatus = "Complete File SHA-256 Verified",
                        progressFraction = 1f
                    )
                )

                dao.insertRestoreRun(
                    CloudRestoreRunEntity(
                        backupId = manifest.backupId,
                        restoredAtMillis = System.currentTimeMillis(),
                        restoredCount = restoredItems.size,
                        partialCount = partialItems.size,
                        skippedPermissionCount = skippedPermissions.size,
                        failedCount = failedItems.size,
                        summaryText = "Restored ${restoredItems.size} from ${libraryCategory.displayTitle}, partial ${partialItems.size}, skipped ${skippedPermissions.size}"
                    )
                )
                DiagnosticLogBuffer.recordInfo("RESTORE", "RUN_OK", "Restore completed (${restoredItems.size} items)")
                report
            }.onFailure { err ->
                DiagnosticLogBuffer.recordError("RESTORE", "RUN_FAIL", err.message ?: "Restore failed")
            }
        } finally {
            isRestoreActive.set(false)
        }
    }

    private suspend fun restoreExtractedCategories(
        extractedDir: File,
        extractedFiles: List<File>,
        restoredRoot: File,
        selectedCategories: Set<CloudBackupCategory>,
        accessMode: BackupAccessMode,
        settingsSelection: SystemSettingsRestoreSelection?,
        restoredItems: MutableList<String>,
        partialItems: MutableList<String>,
        skippedPermissions: MutableList<String>,
        failedItems: MutableList<String>,
        pendingApks: MutableList<String>,
        onProgressUpdate: (Int, Int) -> Unit
    ) {
        val sysFile = File(extractedDir, "system/system_snapshot.json")
        if (sysFile.exists()) {
            runCatching {
                val snapshot = SystemSettingsBackupHelper.decodeSnapshot(sysFile.readText())
                val detail = SystemSettingsBackupHelper.restoreSnapshot(
                    context = context,
                    snapshot = snapshot,
                    selectedCategories = selectedCategories,
                    accessMode = accessMode,
                    selection = settingsSelection
                )
                restoredItems += detail.restored
                if (detail.unchanged.isNotEmpty()) {
                    partialItems += detail.unchanged.map { "Unchanged: $it" }
                }
                skippedPermissions += detail.skippedPermissions
                partialItems += detail.unsupportedOrReadOnly
            }.onFailure { failedItems += "System settings: ${it.message}" }
        }

        val wpFile = File(extractedDir, "system/wallpaper/wallpaper.png")
        if (wpFile.exists() && CloudBackupCategory.WALLPAPER in selectedCategories) {
            val localWp = File(File(BackupEngine.getBackupRootDir(context), "Wallpaper").apply { mkdirs() }, "wallpaper_backup.png")
            wpFile.copyTo(localWp, overwrite = true)
            BackupEngine.restoreWallpaper(context)
                .onSuccess { restoredItems += "Wallpaper" }
                .onFailure { failedItems += "Wallpaper: ${it.message}" }
        }

        val contactsVcf = File(extractedDir, "comm/contacts/contacts.vcf")
        val contactsJson = File(extractedDir, "comm/contacts/contacts.json")
        if ((contactsVcf.exists() || contactsJson.exists()) && CloudBackupCategory.CONTACTS in selectedCategories) {
            val n = if (contactsVcf.exists() && contactsVcf.length() > 10L) {
                CloneDataHelpers.importContactsFromVcf(context, contactsVcf)
            } else {
                CloneDataHelpers.importContactsFromJson(context, contactsJson)
            }
            if (n > 0) restoredItems += "Contacts ($n imported)"
            else skippedPermissions += "Contacts (grant Write Contacts permission or empty backup)"
        }
        val callLogsFile = File(extractedDir, "comm/call_logs/call_logs.json")
        if (callLogsFile.exists() && CloudBackupCategory.CALL_LOGS in selectedCategories) {
            val n = CloneDataHelpers.importCallLogsFromJson(context, callLogsFile)
            if (n > 0) restoredItems += "Call Logs ($n imported)"
            else skippedPermissions += "Call Logs (grant Write Call Log permission or empty backup)"
        }
        val smsFile = File(extractedDir, "comm/sms/sms.json")
        if (smsFile.exists() && CloudBackupCategory.SMS in selectedCategories) {
            val savedSms = resolveNonOverwritingDestination(restoredRoot, "comm/sms_backup.json")
            savedSms.parentFile?.mkdirs()
            smsFile.copyTo(savedSms, overwrite = false)
            skippedPermissions += "SMS messages exported to ${savedSms.name}; Android requires TeleVault as default SMS app to write SMS directly."
        }

        val apksByPackage = linkedMapOf<String, MutableList<File>>()
        extractedFiles.forEachIndexed { idx, file ->
            val rel = file.relativeTo(extractedDir).path.replace('\\', '/')
            if (rel.startsWith("system/") || rel.startsWith("comm/")) return@forEachIndexed
            val dest = resolveNonOverwritingDestination(restoredRoot, rel)
            dest.parentFile?.mkdirs()
            file.copyTo(dest, overwrite = false)

            if (dest.extension.equals("apk", ignoreCase = true)) {
                val pkgKey = if (rel.startsWith("apps/apks/")) {
                    rel.substringAfter("apps/apks/").substringBefore('/').ifBlank { dest.nameWithoutExtension }
                } else {
                    dest.nameWithoutExtension
                }
                apksByPackage.getOrPut(pkgKey) { mutableListOf() }.add(dest)
            } else {
                restoredItems += dest.name
            }
            if (idx % 8 == 0) {
                onProgressUpdate(idx, extractedFiles.size)
            }
        }

        // Attempt silent batch / split-APK install via Root or Shizuku; otherwise leave ready for PackageInstaller
        apksByPackage.forEach { (pkgKey, files) ->
            if (accessMode == BackupAccessMode.ROOT || accessMode == BackupAccessMode.SHIZUKU) {
                val (ok, _) = BackupEngine.installApkSetSilently(files, accessMode)
                if (ok) {
                    val modeTag = if (accessMode == BackupAccessMode.ROOT) "Root" else "Shizuku"
                    restoredItems += "Installed $pkgKey (${files.size} APK part(s), $modeTag)"
                } else {
                    pendingApks += files.map { it.absolutePath }
                }
            } else {
                pendingApks += files.map { it.absolutePath }
            }
        }

        if (pendingApks.isNotEmpty()) {
            partialItems += "${pendingApks.size} APK(s) extracted and ready for PackageInstaller tap-to-install"
        }
    }
}
