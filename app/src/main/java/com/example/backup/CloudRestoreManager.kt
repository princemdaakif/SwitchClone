package com.example.backup

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.util.Base64
import com.example.data.clone.CloneDataHelpers
import com.example.data.local.AppDatabase
import com.example.data.local.CloudRestoreRunEntity
import com.example.util.Formatters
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
                require(remote.manifestFileId.isNotBlank()) { "Manifest file missing on Telegram" }
                val tmp = File(context.cacheDir, "manifest_dl_${remote.backupId}.scbak")
                client.downloadFileByIdWithRetry(backendUrl, sessionToken, remote.manifestFileId, tmp).getOrThrow()
                tmp.readBytes().also { tmp.delete() }
            }
            val plain = BackupCryptoEngine.decryptBytes(bytes, password).toString(Charsets.UTF_8)
            json.decodeFromString<CloudBackupManifest>(plain)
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
                val workDir = File(context.cacheDir, "cloud_restore/${manifest.backupId}").apply { mkdirs() }
                val partsDir = File(workDir, "parts").apply { mkdirs() }
                val mergedFile = File(workDir, originalName)
                val extractedDir = File(workDir, "extracted").apply { mkdirs() }

                onProgress(
                    CloudBackupProgressState(
                        isRunning = true,
                        backupId = manifest.backupId,
                        originalFileName = originalName,
                        stage = CloudTransferStage.FINDING_BACKUP,
                        operationLabel = "Finding & Verifying Backup Parts",
                        phaseLabel = "Ordering ${manifest.parts.size} part(s) by metadata...",
                        progressFraction = 0.03f
                    )
                )

                // Always sort strictly by metadata partIndex and verify completeness before downloading
                val orderedParts = manifest.parts.sortedBy { it.partIndex }
                val expectedTotal = orderedParts.firstOrNull()?.totalParts ?: orderedParts.size
                require(orderedParts.isNotEmpty()) { "Backup manifest contains zero parts." }
                require(orderedParts.size == expectedTotal) {
                    "Missing parts detected: found ${orderedParts.size} of $expectedTotal parts."
                }
                orderedParts.forEachIndexed { idx, p ->
                    require(p.partIndex == idx + 1) { "Gap in backup parts at index ${idx + 1}" }
                    require(p.telegramFileId.isNotBlank()) { "Part ${p.partIndex} is missing a Telegram file ID." }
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
                                stage = if (isPausedFlag.get()) CloudTransferStage.PAUSED else CloudTransferStage.DOWNLOADING_PARTS,
                                operationLabel = "Downloading Part ${part.partIndex} of ${part.totalParts}",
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
                }

                // Buffered streaming decryption & merge into originalFileName
                onProgress(
                    CloudBackupProgressState(
                        isRunning = true,
                        backupId = manifest.backupId,
                        originalFileName = originalName,
                        stage = CloudTransferStage.MERGING_FILES,
                        operationLabel = "Merging & Decrypting $originalName",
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
                    outPlainArchive = mergedFile,
                    expectedPlainSha256 = manifest.plainArchiveSha256
                ) { partIdx, totalParts, mergedBytes, totalMerged ->
                    val mFrac = (mergedBytes.toFloat() / totalMerged.coerceAtLeast(1L)).coerceIn(0f, 1f)
                    onProgress(
                        CloudBackupProgressState(
                            isRunning = true,
                            backupId = manifest.backupId,
                            originalFileName = originalName,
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

                // Only delete temp downloaded part chunks AFTER merged SHA-256 verification succeeds!
                partsDir.deleteRecursively()

                val restoredRoot = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "SwitchClone/Restored/${manifest.backupId}"
                ).apply { mkdirs() }

                val restoredItems = mutableListOf<String>()
                val partialItems = mutableListOf<String>()
                val skippedPermissions = mutableListOf<String>()
                val failedItems = mutableListOf<String>()
                val pendingApks = mutableListOf<String>()

                if (manifest.isRawSingleFile) {
                    val destFile = File(restoredRoot, originalName).canonicalFile
                    require(destFile.path.startsWith(restoredRoot.canonicalFile.path + File.separator)) {
                        "Unsafe destination path"
                    }
                    mergedFile.copyTo(destFile, overwrite = true)
                    restoredItems += "${destFile.name} (${Formatters.formatBytes(destFile.length())})"
                } else {
                    val wantedPrefixes = selectedCategories.map { it.zipPrefix }
                    val extractedFiles = BackupCryptoEngine.extractZipSafely(
                        zipFile = mergedFile,
                        targetDir = extractedDir,
                        entryFilter = { entryName ->
                            if (specificEntryPaths != null) {
                                entryName in specificEntryPaths
                            } else {
                                wantedPrefixes.any { prefix -> entryName.startsWith(prefix) } ||
                                    (entryName == "system/system_snapshot.json" && selectedCategories.any { it.group == CloudBackupCategoryGroup.SYSTEM_DEVICE })
                            }
                        },
                        onFileExtracted = { count, entryName ->
                            if (count % 5 == 0) {
                                onProgress(
                                    CloudBackupProgressState(
                                        isRunning = true,
                                        backupId = manifest.backupId,
                                        originalFileName = originalName,
                                        stage = CloudTransferStage.EXTRACTING_ARCHIVE,
                                        operationLabel = "Extracting Archive",
                                        phaseLabel = "Extracted $count file(s): ${entryName.substringAfterLast('/')}",
                                        mergeProgress = 1f,
                                        extractProgress = (count.toFloat() / manifest.itemCount.coerceAtLeast(1)).coerceIn(0f, 1f),
                                        checksumStatus = "Complete File SHA-256 Verified",
                                        progressFraction = 0.74f + (0.14f * (count.toFloat() / manifest.itemCount.coerceAtLeast(1)).coerceIn(0f, 1f))
                                    )
                                )
                            }
                        }
                    )

                    restoreExtractedCategories(
                        extractedDir = extractedDir,
                        extractedFiles = extractedFiles,
                        restoredRoot = restoredRoot,
                        selectedCategories = selectedCategories,
                        accessMode = accessMode,
                        restoredItems = restoredItems,
                        partialItems = partialItems,
                        skippedPermissions = skippedPermissions,
                        failedItems = failedItems,
                        pendingApks = pendingApks,
                        onProgressUpdate = { idx, total ->
                            onProgress(
                                CloudBackupProgressState(
                                    isRunning = true,
                                    backupId = manifest.backupId,
                                    originalFileName = originalName,
                                    stage = CloudTransferStage.RESTORING_DATA,
                                    operationLabel = "Restoring Verified Data",
                                    phaseLabel = "Restored ${idx + 1}/$total item(s)",
                                    mergeProgress = 1f,
                                    extractProgress = 1f,
                                    checksumStatus = "Archive SHA-256 Verified",
                                    progressFraction = 0.88f + (0.10f * (idx + 1).toFloat() / total.coerceAtLeast(1))
                                )
                            )
                        }
                    )
                }

                val report = RestoreReportSummary(
                    backupId = manifest.backupId,
                    originalFileName = originalName,
                    mergedFileVerified = true,
                    totalRequested = restoredItems.size + partialItems.size + skippedPermissions.size + failedItems.size,
                    restoredItems = restoredItems,
                    partialItems = partialItems,
                    skippedPermissions = skippedPermissions,
                    failedItems = failedItems,
                    pendingApkPaths = pendingApks
                )

                dao.insertRestoreRun(
                    CloudRestoreRunEntity(
                        backupId = manifest.backupId,
                        restoredCount = restoredItems.size,
                        partialCount = partialItems.size,
                        skippedPermissionCount = skippedPermissions.size,
                        failedCount = failedItems.size,
                        summaryText = "$originalName • Restored ${restoredItems.size} • Partial ${partialItems.size} • Missing Perm ${skippedPermissions.size}"
                    )
                )

                workDir.deleteRecursively()
                onProgress(
                    CloudBackupProgressState(
                        isRunning = false,
                        backupId = manifest.backupId,
                        originalFileName = originalName,
                        stage = CloudTransferStage.COMPLETED,
                        operationLabel = "Restore Completed",
                        phaseLabel = "Merged & verified $originalName (${restoredItems.size} restored)",
                        mergeProgress = 1f,
                        extractProgress = 1f,
                        checksumStatus = "Verified SHA-256",
                        progressFraction = 1f
                    )
                )
                report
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
                val detail = SystemSettingsBackupHelper.restoreSnapshot(context, snapshot, selectedCategories)
                restoredItems += detail.restored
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

        val contactsFile = File(extractedDir, "comm/contacts/contacts.json")
        if (contactsFile.exists() && CloudBackupCategory.CONTACTS in selectedCategories) {
            val n = CloneDataHelpers.importContactsFromJson(context, contactsFile)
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
            val savedSms = File(BackupEngine.getBackupRootDir(context), "Personal/sms_backup.json").apply {
                parentFile?.mkdirs()
            }
            smsFile.copyTo(savedSms, overwrite = true)
            skippedPermissions += "SMS messages saved locally to ${savedSms.name}; Android requires SwitchClone as default SMS app to write SMS directly."
        }

        extractedFiles.forEachIndexed { idx, file ->
            val rel = file.relativeTo(extractedDir).path.replace('\\', '/')
            if (rel.startsWith("system/") || rel.startsWith("comm/")) return@forEachIndexed
            val dest = File(restoredRoot, rel).canonicalFile
            if (!dest.path.startsWith(restoredRoot.canonicalFile.path + File.separator)) return@forEachIndexed
            dest.parentFile?.mkdirs()
            file.copyTo(dest, overwrite = true)

            if (dest.extension.equals("apk", ignoreCase = true)) {
                if (accessMode == BackupAccessMode.ROOT) {
                    val pkg = rel.substringAfter("apps/apks/").substringBefore('/')
                    val res = BackupEngine.restoreApp(context, pkg, accessMode)
                    if (res.isSuccess) restoredItems += "Installed APK: ${dest.name}"
                    else pendingApks += dest.absolutePath
                } else {
                    pendingApks += dest.absolutePath
                }
            } else {
                restoredItems += dest.name
            }
            if (idx % 8 == 0) {
                onProgressUpdate(idx, extractedFiles.size)
            }
        }

        if (pendingApks.isNotEmpty()) {
            partialItems += "${pendingApks.size} APK(s) extracted and ready for official PackageInstaller tap-to-install"
        }
    }
}
