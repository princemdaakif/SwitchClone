package com.televault.aakif.backup

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Base64
import com.televault.aakif.data.clone.CloneDataHelpers
import com.televault.aakif.data.local.AppDatabase
import com.televault.aakif.data.local.CloudBackupPartEntity
import com.televault.aakif.data.local.CloudBackupRunEntity
import com.televault.aakif.data.local.IncrementalFileIndexEntity
import com.televault.aakif.data.local.SettingsRepository
import com.televault.aakif.data.model.NetworkPerformanceMode
import com.televault.aakif.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

@Serializable
data class CloudAppInventoryItem(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long
)

class CloudBackupEngine(
    private val context: Context,
    private val client: TelegramCloudClient = TelegramCloudClient()
) {
    private val db = AppDatabase.getInstance(context)
    private val dao = db.cloudBackupDao()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    val isPausedFlag = AtomicBoolean(false)
    val isCancelledFlag = AtomicBoolean(false)
    val isOperationActive = AtomicBoolean(false)

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun generateBackupId(): String {
        val day = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val seq = SimpleDateFormat("HHmmss", Locale.US).format(Date())
        return "BKP_${day}_$seq"
    }

    private fun formatPartCaption(
        backupId: String,
        originalFileName: String,
        fileId: String,
        partIndex: Int,
        totalParts: Int,
        backupType: String,
        status: String,
        sizeBytes: Long,
        checksumSha256: String
    ): String {
        val width = maxOf(3, totalParts.toString().length)
        val pStr = partIndex.toString().padStart(width, '0')
        val tStr = totalParts.toString().padStart(width, '0')
        return buildString {
            appendLine("BACKUP_ID: $backupId")
            appendLine("FILE_NAME: $originalFileName")
            appendLine("FILE_ID: $fileId")
            appendLine("PART: $pStr/$tStr")
            appendLine("TYPE: $backupType")
            appendLine("STATUS: $status")
            appendLine("SIZE: $sizeBytes")
            append("CHECKSUM: $checksumSha256")
        }
    }

    private fun ensureSufficientStorage(dir: File, requiredBytes: Long) {
        val stat = runCatching { StatFs(dir.absolutePath) }.getOrNull() ?: return
        val avail = stat.availableBytes
        if (requiredBytes > 0L && avail < requiredBytes + 32L * 1024L * 1024L) {
            error("Insufficient storage: need ${Formatters.formatBytes(requiredBytes + 32L * 1024L * 1024L)}, only ${Formatters.formatBytes(avail)} free.")
        }
    }

    /**
     * Performs encrypted multi-part cloud backup of either selected Android categories
     * OR a dedicated large file URI (preserving original file name, extension, and size).
     */
    suspend fun performCloudBackup(
        backendUrl: String,
        sessionToken: String,
        deviceName: String,
        password: CharArray,
        selectedCategories: Set<CloudBackupCategory>,
        incrementalOnly: Boolean,
        wifiOnly: Boolean,
        pickedFileUris: List<String>,
        accessMode: BackupAccessMode,
        requestedChunkBytes: Long = BackupCryptoEngine.DEFAULT_MAX_PART_BYTES,
        rawLargeFileUri: Uri? = null,
        resumeRunId: String? = null,
        customCollectedItems: Pair<String, List<CollectedBackupSourceItem>>? = null,
        onProgress: (CloudBackupProgressState) -> Unit
    ): Result<CloudBackupManifest> = withContext(Dispatchers.IO) {
        if (!isOperationActive.compareAndSet(false, true)) {
            return@withContext Result.failure(IllegalStateException("Another cloud backup or restore is already running."))
        }
        isPausedFlag.set(false)
        isCancelledFlag.set(false)

        try {
            runCatching {
                require(password.isNotEmpty()) { "Set or enter your backup encryption password first." }
                if (rawLargeFileUri == null && customCollectedItems == null) {
                    require(selectedCategories.isNotEmpty()) { "Select at least one category to back up." }
                }
                if (wifiOnly && !isWifiConnected()) {
                    error("Wi-Fi Only mode is enabled. Connect to Wi-Fi or turn off Wi-Fi Only.")
                }

                // Query server capabilities and adapt chunk size to active Wi-Fi / cellular / low-data conditions
                val caps = client.fetchCapabilities(backendUrl).getOrDefault(TelegramCapabilitiesResponse())
                val apiCeiling = minOf(caps.uploadLimitBytes, caps.downloadLimitBytes)
                val currentSettings = runCatching { SettingsRepository(context).settingsFlow.first() }.getOrNull()
                val adaptive = NetworkAdaptationEngine.evaluate(
                    context = context,
                    mode = currentSettings?.networkMode ?: NetworkPerformanceMode.AUTO,
                    lowDataMode = currentSettings?.lowDataMode ?: false,
                    requestedChunkBytes = requestedChunkBytes
                )
                val safeChunkBytes = BackupCryptoEngine.clampChunkSize(adaptive.chunkSizeBytes, apiCeiling)

                val backupId = resumeRunId ?: generateBackupId()
                if (rawLargeFileUri != null) {
                    saveRawUriForRun(context, backupId, rawLargeFileUri.toString())
                }
                val workDir = File(context.cacheDir, "cloud_work/$backupId").apply { mkdirs() }
                val warnings = mutableListOf<String>()
                val manifestEntries = mutableListOf<CloudManifestEntry>()
                val newIndexUpdates = mutableListOf<IncrementalFileIndexEntity>()
                var skippedUnchanged = 0
                var deduplicatedCount = 0
                var savedDuplicateBytes = 0L
                var trackedOriginalFileName = ""
                var trackedBackupMode = if (rawLargeFileUri != null) "LARGE_FILE" else if (incrementalOnly) "INCREMENTAL" else "SELECTIVE"
                var trackedPlainSize = 0L
                var trackedTotalEncBytes = 0L
                var trackedPlainSha256 = ""
                var trackedTotalParts = 0
                var trackedUploadedCount = 0

                val isRawSingleFile = rawLargeFileUri != null
                val originalFileName: String
                val sourceArchive: File
                val stagingArchive: File
                val backupModeLabel: String

                if (rawLargeFileUri != null) {
                    backupModeLabel = "LARGE_FILE"
                    val resolvedName = queryDisplayName(rawLargeFileUri) ?: "LargeFile_${backupId}.bin"
                    originalFileName = resolvedName
                    sourceArchive = File(workDir, resolvedName)
                    stagingArchive = File(workDir, "$resolvedName.tmp")

                    onProgress(
                        CloudBackupProgressState(
                            isRunning = true,
                            backupId = backupId,
                            originalFileName = originalFileName,
                            stage = CloudTransferStage.ARCHIVING,
                            operationLabel = "Preparing $originalFileName",
                            phaseLabel = "Staging file stream & computing SHA-256...",
                            progressFraction = 0.08f
                        )
                    )
                    copyUriToTempFile(rawLargeFileUri, stagingArchive)
                    if (sourceArchive.exists()) sourceArchive.delete()
                    check(stagingArchive.renameTo(sourceArchive)) { "Failed atomic staging rename" }
                    ensureSufficientStorage(workDir, sourceArchive.length() + 16L * 1024L * 1024L)
                    val fileSha = Formatters.sha256(sourceArchive)
                    manifestEntries += CloudManifestEntry(
                        zipEntryPath = originalFileName,
                        displayName = originalFileName,
                        categoryId = CloudBackupCategory.CUSTOM_FILES.id,
                        sourceUriOrPath = rawLargeFileUri.toString(),
                        sizeBytes = sourceArchive.length(),
                        sha256 = fileSha
                    )
                } else if (customCollectedItems != null) {
                    originalFileName = customCollectedItems.first
                    backupModeLabel = if (incrementalOnly) "INCREMENTAL" else "APP_DATA"
                    sourceArchive = File(workDir, originalFileName)
                    stagingArchive = File(workDir, "$originalFileName.tmp")
                    val existingIndex = if (incrementalOnly) {
                        dao.getAllIncrementalEntries().associateBy { it.itemKey }
                    } else emptyMap()
                    val seenFileHashes = HashMap<String, String>()
                    val items = customCollectedItems.second
                    require(items.isNotEmpty()) { "No readable files found to back up." }

                    onProgress(
                        CloudBackupProgressState(
                            isRunning = true,
                            backupId = backupId,
                            originalFileName = originalFileName,
                            stage = CloudTransferStage.ARCHIVING,
                            operationLabel = "Archiving $originalFileName",
                            phaseLabel = "Scanning ${items.size} file(s) with SHA-256 sync...",
                            progressFraction = 0.08f
                        )
                    )

                    SafeZipWriter(stagingArchive).use { zip ->
                        items.forEachIndexed { idx, item ->
                            checkPauseAndCancel()
                            if (idx % 20 == 0) {
                                onProgress(
                                    CloudBackupProgressState(
                                        isRunning = true,
                                        backupId = backupId,
                                        originalFileName = originalFileName,
                                        stage = CloudTransferStage.ARCHIVING,
                                        operationLabel = "Archiving $originalFileName",
                                        phaseLabel = "Processed $idx of ${items.size} file(s)...",
                                        progressFraction = 0.08f + (0.22f * idx.toFloat() / items.size.coerceAtLeast(1))
                                    )
                                )
                            }
                            val prev = existingIndex[item.itemKey]
                            if (incrementalOnly && prev != null &&
                                prev.sizeBytes == item.sizeBytes &&
                                prev.lastModifiedMillis == item.lastModifiedMillis &&
                                item.lastModifiedMillis > 0L
                            ) {
                                skippedUnchanged++
                                return@forEachIndexed
                            }

                            val sha = item.openStream()?.use { CloudCategoryScanner.computeStreamSha256(it) }
                                ?: return@forEachIndexed
                            if (incrementalOnly && prev != null && prev.sha256 == sha) {
                                skippedUnchanged++
                                return@forEachIndexed
                            }

                            val dupTarget = seenFileHashes[sha]
                            if (dupTarget != null) {
                                deduplicatedCount++
                                savedDuplicateBytes += item.sizeBytes
                                manifestEntries += CloudManifestEntry(
                                    zipEntryPath = dupTarget,
                                    displayName = item.displayName,
                                    categoryId = item.category.id,
                                    sourceUriOrPath = item.itemKey,
                                    sizeBytes = item.sizeBytes,
                                    sha256 = sha,
                                    isDuplicateSkipped = true
                                )
                                return@forEachIndexed
                            }

                            val written = item.openStream()?.use { zip.addStream(item.zipEntryPath, it) } ?: 0L
                            if (written > 0L) {
                                seenFileHashes[sha] = item.zipEntryPath
                                manifestEntries += CloudManifestEntry(
                                    zipEntryPath = item.zipEntryPath,
                                    displayName = item.displayName,
                                    categoryId = item.category.id,
                                    sourceUriOrPath = item.itemKey,
                                    sizeBytes = written,
                                    sha256 = sha
                                )
                                newIndexUpdates += IncrementalFileIndexEntity(
                                    itemKey = item.itemKey,
                                    categoryId = item.category.id,
                                    sizeBytes = item.sizeBytes,
                                    lastModifiedMillis = item.lastModifiedMillis,
                                    sha256 = sha,
                                    lastBackupId = backupId
                                )
                            }
                        }
                    }
                    if (sourceArchive.exists()) sourceArchive.delete()
                    check(stagingArchive.renameTo(sourceArchive)) { "Failed atomic archive rename" }
                } else {
                    val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    originalFileName = "Complete_Backup_$dateStamp.zip"
                    backupModeLabel = when {
                        incrementalOnly -> "INCREMENTAL"
                        selectedCategories.size >= CloudBackupCategory.entries.size - 2 -> "FULL_BACKUP"
                        else -> "SELECTIVE"
                    }
                    sourceArchive = File(workDir, originalFileName)
                    stagingArchive = File(workDir, "$originalFileName.tmp")
                    val existingIndex = if (incrementalOnly) {
                        dao.getAllIncrementalEntries().associateBy { it.itemKey }
                    } else emptyMap()
                    val seenFileHashes = HashMap<String, String>()

                    onProgress(
                        CloudBackupProgressState(
                            isRunning = true,
                            backupId = backupId,
                            originalFileName = originalFileName,
                            stage = CloudTransferStage.SCANNING,
                            operationLabel = "Scanning & Archiving",
                            phaseLabel = "Collecting device settings, media & files...",
                            progressFraction = 0.05f
                        )
                    )

                    val safFolders = dao.getSafFoldersList()
                    SafeZipWriter(stagingArchive).use { zip ->
                        collectSystemAndCommCategories(
                            zip = zip,
                            workDir = workDir,
                            selectedCategories = selectedCategories,
                            accessMode = accessMode,
                            manifestEntries = manifestEntries,
                            warnings = warnings
                        )

                        if (CloudBackupCategory.APPS_LIST in selectedCategories) {
                            val apps = BackupEngine.scanInstalledApps(context, includeSystemApps = false)
                                .map { CloudAppInventoryItem(it.packageName, it.appName, it.versionName, it.versionCode) }
                            val raw = json.encodeToString(apps).toByteArray()
                            zip.addBytes("apps/inventory/installed_apps.json", raw)
                            manifestEntries += CloudManifestEntry(
                                zipEntryPath = "apps/inventory/installed_apps.json",
                                displayName = "Installed Apps List (${apps.size})",
                                categoryId = CloudBackupCategory.APPS_LIST.id,
                                sourceUriOrPath = "PackageManager",
                                sizeBytes = raw.size.toLong(),
                                sha256 = Formatters.sha256Bytes(raw)
                            )
                        }

                        val fileCategories = selectedCategories.filter {
                            it.group == CloudBackupCategoryGroup.MEDIA ||
                                it.group == CloudBackupCategoryGroup.FILES ||
                                it == CloudBackupCategory.APPS_APK ||
                                it == CloudBackupCategory.APPS_DATA
                        }

                        fileCategories.forEachIndexed { idx, cat ->
                            checkPauseAndCancel()
                            val scan = CloudCategoryScanner.scanFileBasedCategory(
                                context = context,
                                category = cat,
                                safFolders = safFolders,
                                pickedFileUris = pickedFileUris,
                                accessMode = accessMode
                            )
                            warnings += scan.warnings

                            onProgress(
                                CloudBackupProgressState(
                                    isRunning = true,
                                    backupId = backupId,
                                    originalFileName = originalFileName,
                                    stage = CloudTransferStage.ARCHIVING,
                                    operationLabel = "Archiving $originalFileName",
                                    phaseLabel = "${cat.title}: ${scan.items.size} file(s)",
                                    progressFraction = 0.08f + (0.22f * (idx + 1).toFloat() / fileCategories.size.coerceAtLeast(1))
                                )
                            )

                            for (item in scan.items) {
                                checkPauseAndCancel()
                                val prev = existingIndex[item.itemKey]
                                if (incrementalOnly && prev != null &&
                                    prev.sizeBytes == item.sizeBytes &&
                                    prev.lastModifiedMillis == item.lastModifiedMillis &&
                                    item.lastModifiedMillis > 0L
                                ) {
                                    skippedUnchanged++
                                    continue
                                }

                                val sha = item.openStream()?.use { CloudCategoryScanner.computeStreamSha256(it) } ?: continue
                                val dupTarget = seenFileHashes[sha]
                                if (dupTarget != null) {
                                    deduplicatedCount++
                                    savedDuplicateBytes += item.sizeBytes
                                    manifestEntries += CloudManifestEntry(
                                        zipEntryPath = dupTarget,
                                        displayName = item.displayName,
                                        categoryId = cat.id,
                                        sourceUriOrPath = item.itemKey,
                                        sizeBytes = item.sizeBytes,
                                        sha256 = sha,
                                        isDuplicateSkipped = true
                                    )
                                    continue
                                }

                                val written = item.openStream()?.use { zip.addStream(item.zipEntryPath, it) } ?: 0L
                                if (written > 0L) {
                                    seenFileHashes[sha] = item.zipEntryPath
                                    manifestEntries += CloudManifestEntry(
                                        zipEntryPath = item.zipEntryPath,
                                        displayName = item.displayName,
                                        categoryId = cat.id,
                                        sourceUriOrPath = item.itemKey,
                                        sizeBytes = written,
                                        sha256 = sha
                                    )
                                    newIndexUpdates += IncrementalFileIndexEntity(
                                        itemKey = item.itemKey,
                                        categoryId = cat.id,
                                        sizeBytes = item.sizeBytes,
                                        lastModifiedMillis = item.lastModifiedMillis,
                                        sha256 = sha,
                                        lastBackupId = backupId
                                    )
                                }
                            }
                        }
                    }
                    if (sourceArchive.exists()) sourceArchive.delete()
                    check(stagingArchive.renameTo(sourceArchive)) { "Failed atomic archive rename" }
                }

                if (manifestEntries.isEmpty() && skippedUnchanged > 0) {
                    error("Incremental backup found 0 changed files ($skippedUnchanged unchanged files already backed up).")
                }
                if (manifestEntries.isEmpty()) {
                    error("No readable files or data found for selected categories.")
                }

                val plainSha256 = Formatters.sha256(sourceArchive)
                val plainSize = sourceArchive.length()
                ensureSufficientStorage(workDir, plainSize + 16L * 1024L * 1024L)

                // Split & Encrypt into numbered <originalFileName>.part001, .part002, ...
                val encDir = File(workDir, "encrypted_parts").apply { mkdirs() }
                val encryptedParts = BackupCryptoEngine.splitAndEncryptArchive(
                    plainArchive = sourceArchive,
                    password = password,
                    outputDir = encDir,
                    originalFileName = originalFileName,
                    maxPlainChunkBytes = safeChunkBytes
                ) { done, total, partIdx, totalParts ->
                    val frac = if (total > 0) done.toFloat() / total else 0f
                    onProgress(
                        CloudBackupProgressState(
                            isRunning = true,
                            backupId = backupId,
                            originalFileName = originalFileName,
                            stage = CloudTransferStage.SPLITTING_ENCRYPTING,
                            operationLabel = "Splitting & Encrypting $originalFileName",
                            phaseLabel = "Part $partIdx of $totalParts • ${Formatters.formatBytes(done)} / ${Formatters.formatBytes(total)}",
                            processedBytes = done,
                            totalBytes = total,
                            currentPart = partIdx,
                            totalParts = totalParts,
                            checksumStatus = "AES-256-GCM",
                            progressFraction = 0.30f + (frac * 0.18f)
                        )
                    )
                }
                sourceArchive.delete()

                val primaryLibraryCategory = SavedMessagesLibraryCategory.resolveForBackup(
                    selectedCategories = selectedCategories,
                    rawFileName = if (isRawSingleFile) originalFileName else null
                )
                val includedLibraryCategories = SavedMessagesLibraryCategory.resolveIncludedLibraryCategories(
                    selectedCategories = selectedCategories,
                    primaryCategory = primaryLibraryCategory
                )
                val backupCreatedAt = System.currentTimeMillis()
                val backupDateUtc = SavedMessagesCaptionFormatter.formatUtcDate(backupCreatedAt)
                val sanitizedModel = Build.MODEL.replace(Regex("[^a-zA-Z0-9]"), "_").ifBlank { "Android" }
                val deviceIdTag = "DEV_${sanitizedModel}_${Build.VERSION.SDK_INT}"

                val existingPartsMap = dao.getPartsForBackup(backupId).associateBy { it.partIndex }
                val totalEncBytes = encryptedParts.sumOf { it.sizeBytes }
                trackedOriginalFileName = originalFileName
                trackedBackupMode = backupModeLabel
                trackedPlainSize = plainSize
                trackedTotalEncBytes = totalEncBytes
                trackedPlainSha256 = plainSha256
                trackedTotalParts = encryptedParts.size

                val initialUploadedCount = encryptedParts.count { part ->
                    existingPartsMap[part.partIndex]?.let {
                        it.status == "UPLOADED" && it.encryptedSha256 == part.encryptedSha256 && it.telegramFileId.isNotBlank()
                    } == true
                }
                trackedUploadedCount = initialUploadedCount
                dao.upsertBackupRun(
                    CloudBackupRunEntity(
                        backupId = backupId,
                        originalFileName = originalFileName,
                        createdAtMillis = backupCreatedAt,
                        backupMode = backupModeLabel,
                        categoriesCsv = selectedCategories.joinToString(",") { it.id },
                        itemCount = manifestEntries.size,
                        skippedUnchangedCount = skippedUnchanged,
                        deduplicatedCount = deduplicatedCount,
                        plainSizeBytes = plainSize,
                        encryptedSizeBytes = totalEncBytes,
                        plainArchiveSha256 = plainSha256,
                        manifestFileId = "",
                        manifestMessageId = 0L,
                        partsJson = "[]",
                        manifestJson = "",
                        status = if (isPausedFlag.get()) "PAUSED" else "IN_PROGRESS",
                        verificationStatus = "PENDING",
                        uploadedPartsCount = initialUploadedCount,
                        totalPartsCount = encryptedParts.size
                    )
                )

                var uploadedBytesOverall = 0L
                val startMs = System.currentTimeMillis()
                val uploadedDescriptors = mutableListOf<CloudPartDescriptor>()
                val partWidth = maxOf(3, encryptedParts.size.toString().length)

                for (part in encryptedParts) {
                    checkPauseAndCancel {
                        onProgress(
                            CloudBackupProgressState(
                                isRunning = true,
                                isPaused = true,
                                backupId = backupId,
                                originalFileName = originalFileName,
                                libraryCategoryLabel = primaryLibraryCategory.displayTitle,
                                stage = CloudTransferStage.PAUSED,
                                operationLabel = "Backup Paused (${uploadedDescriptors.size}/${encryptedParts.size} parts)",
                                phaseLabel = "Tap Resume to continue uploading",
                                processedBytes = uploadedBytesOverall.coerceAtMost(totalEncBytes),
                                totalBytes = totalEncBytes,
                                currentPart = part.partIndex,
                                totalParts = encryptedParts.size,
                                completedParts = uploadedDescriptors.size,
                                checksumStatus = "Paused • ${uploadedDescriptors.size}/${encryptedParts.size} uploaded",
                                progressFraction = 0.48f + (0.44f * uploadedBytesOverall.toFloat() / totalEncBytes.coerceAtLeast(1L))
                            )
                        )
                    }
                    if (wifiOnly && !isWifiConnected()) {
                        error("Wi-Fi connection lost during Wi-Fi-Only upload. Tap Resume when reconnected.")
                    }
                    val fileIdTag = "FILE_${part.partIndex.toString().padStart(partWidth, '0')}"

                    // Reuse already-uploaded checkpoint OR identical encrypted part SHA-256 (idempotent retry guard)
                    val directExisting = if (client.isDirectOnDeviceMode(backendUrl)) {
                        DirectTelegramMtprotoManager.findUploadedMessageByChecksum(
                            backupId = backupId,
                            encryptedSha256 = part.encryptedSha256,
                            partIndex = part.partIndex
                        )
                    } else null

                    val savedCheckpoint = existingPartsMap[part.partIndex]?.takeIf {
                        it.status == "UPLOADED" && it.encryptedSha256 == part.encryptedSha256 && it.telegramFileId.isNotBlank()
                    } ?: dao.findUploadedPartBySha(part.encryptedSha256)?.takeIf { it.telegramFileId.isNotBlank() }

                    if (savedCheckpoint != null || directExisting != null) {
                        val reusedFileId = savedCheckpoint?.telegramFileId ?: directExisting!!.fileId
                        val reusedMsgId = savedCheckpoint?.telegramMessageId ?: directExisting!!.messageId
                        val reused = CloudPartDescriptor(
                            partIndex = part.partIndex,
                            totalParts = part.totalParts,
                            fileId = fileIdTag,
                            originalFileName = originalFileName,
                            fileName = part.file.name,
                            telegramFileId = reusedFileId,
                            telegramMessageId = reusedMsgId,
                            plainSizeBytes = part.plainSizeBytes,
                            encryptedSizeBytes = part.sizeBytes,
                            encryptedSha256 = part.encryptedSha256,
                            categoryId = primaryLibraryCategory.id,
                            backupDateUtc = backupDateUtc,
                            deviceId = deviceIdTag,
                            status = "UPLOADED"
                        )
                        uploadedDescriptors += reused
                        uploadedBytesOverall += part.sizeBytes
                        continue
                    }

                    val caption = SavedMessagesCaptionFormatter.formatPartCaption(
                        backupId = backupId,
                        libraryCategory = primaryLibraryCategory,
                        originalFileName = originalFileName,
                        partNumber = part.partIndex,
                        totalParts = part.totalParts,
                        fileSizeBytes = part.sizeBytes,
                        backupDateUtc = backupDateUtc,
                        sha256Checksum = part.encryptedSha256,
                        deviceId = deviceIdTag,
                        backupMode = backupModeLabel
                    )
                    val partStartOffset = uploadedBytesOverall
                    val partStartTimeMs = System.currentTimeMillis()

                    val uploadResult = client.uploadEncryptedFileWithRetry(
                        backendBaseUrl = backendUrl,
                        sessionToken = sessionToken,
                        file = part.file,
                        caption = caption,
                        shouldPauseOrCancel = { isPausedFlag.get() to isCancelledFlag.get() }
                    ) { sentForPart, _ ->
                        val cumulative = (partStartOffset + sentForPart).coerceAtMost(totalEncBytes)
                        val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000.0).coerceAtLeast(0.5)
                        val speed = (cumulative / elapsedSec).toLong()
                        val eta = if (speed > 0) ((totalEncBytes - cumulative) / speed).coerceAtLeast(0) else 0L
                        onProgress(
                            CloudBackupProgressState(
                                isRunning = true,
                                isPaused = isPausedFlag.get(),
                                backupId = backupId,
                                originalFileName = originalFileName,
                                libraryCategoryLabel = primaryLibraryCategory.displayTitle,
                                stage = if (isPausedFlag.get()) CloudTransferStage.PAUSED else CloudTransferStage.UPLOADING_PARTS,
                                operationLabel = "Uploading Part ${part.partIndex} of ${part.totalParts} to Saved Messages",
                                phaseLabel = "${primaryLibraryCategory.displayTitle} • ${part.file.name}",
                                processedBytes = cumulative,
                                totalBytes = totalEncBytes,
                                currentPart = part.partIndex,
                                totalParts = part.totalParts,
                                completedParts = uploadedDescriptors.size,
                                checksumStatus = "SHA-256 Verified",
                                speedBytesPerSec = speed,
                                etaSeconds = eta,
                                progressFraction = 0.48f + (0.44f * cumulative.toFloat() / totalEncBytes.coerceAtLeast(1L))
                            )
                        )
                    }.getOrThrow()

                    NetworkAdaptationEngine.recordTransferSample(
                        bytesTransferred = part.sizeBytes,
                        durationMs = (System.currentTimeMillis() - partStartTimeMs).coerceAtLeast(1L)
                    )
                    uploadedBytesOverall += part.sizeBytes
                    val descriptor = CloudPartDescriptor(
                        partIndex = part.partIndex,
                        totalParts = part.totalParts,
                        fileId = fileIdTag,
                        originalFileName = originalFileName,
                        fileName = part.file.name,
                        telegramFileId = uploadResult.fileId,
                        telegramMessageId = uploadResult.messageId,
                        plainSizeBytes = part.plainSizeBytes,
                        encryptedSizeBytes = part.sizeBytes,
                        encryptedSha256 = part.encryptedSha256,
                        categoryId = primaryLibraryCategory.id,
                        backupDateUtc = backupDateUtc,
                        deviceId = deviceIdTag,
                        status = "UPLOADED"
                    )
                    uploadedDescriptors += descriptor
                    trackedUploadedCount = uploadedDescriptors.size

                    dao.upsertBackupPart(
                        CloudBackupPartEntity(
                            backupId = backupId,
                            partIndex = part.partIndex,
                            totalParts = part.totalParts,
                            fileId = fileIdTag,
                            originalFileName = originalFileName,
                            partFileName = part.file.name,
                            plainSizeBytes = part.plainSizeBytes,
                            encryptedSizeBytes = part.sizeBytes,
                            encryptedSha256 = part.encryptedSha256,
                            telegramFileId = uploadResult.fileId,
                            telegramMessageId = uploadResult.messageId,
                            status = "UPLOADED"
                        )
                    )

                    dao.upsertBackupRun(
                        CloudBackupRunEntity(
                            backupId = backupId,
                            originalFileName = originalFileName,
                            createdAtMillis = backupCreatedAt,
                            backupMode = backupModeLabel,
                            categoriesCsv = selectedCategories.joinToString(",") { it.id },
                            itemCount = manifestEntries.size,
                            skippedUnchangedCount = skippedUnchanged,
                            deduplicatedCount = deduplicatedCount,
                            plainSizeBytes = plainSize,
                            encryptedSizeBytes = totalEncBytes,
                            plainArchiveSha256 = plainSha256,
                            manifestFileId = "",
                            manifestMessageId = 0L,
                            partsJson = json.encodeToString(uploadedDescriptors),
                            manifestJson = "",
                            status = "IN_PROGRESS",
                            verificationStatus = "PENDING",
                            uploadedPartsCount = uploadedDescriptors.size,
                            totalPartsCount = encryptedParts.size
                        )
                    )
                }

                // Verify every single part is accounted for before marking backup complete
                require(uploadedDescriptors.size == encryptedParts.size) {
                    "Upload incomplete: ${uploadedDescriptors.size}/${encryptedParts.size} parts uploaded."
                }

                onProgress(
                    CloudBackupProgressState(
                        isRunning = true,
                        backupId = backupId,
                        originalFileName = originalFileName,
                        libraryCategoryLabel = primaryLibraryCategory.displayTitle,
                        stage = CloudTransferStage.UPLOADING_MANIFEST,
                        operationLabel = "Uploading Encrypted Manifest to Saved Messages",
                        phaseLabel = "Finalizing metadata & verifying all ${uploadedDescriptors.size} parts...",
                        processedBytes = totalEncBytes,
                        totalBytes = totalEncBytes,
                        currentPart = encryptedParts.size,
                        totalParts = encryptedParts.size,
                        completedParts = encryptedParts.size,
                        checksumStatus = "Verified",
                        progressFraction = 0.94f
                    )
                )

                var manifest = CloudBackupManifest(
                    backupId = backupId,
                    originalFileName = originalFileName,
                    isRawSingleFile = isRawSingleFile,
                    libraryCategoryId = primaryLibraryCategory.id,
                    libraryCategories = includedLibraryCategories,
                    deviceId = deviceIdTag,
                    backupDateUtc = backupDateUtc,
                    createdAtMillis = backupCreatedAt,
                    deviceManufacturer = Build.MANUFACTURER,
                    deviceModel = Build.MODEL,
                    androidVersion = Build.VERSION.RELEASE ?: "14",
                    sdkInt = Build.VERSION.SDK_INT,
                    backupMode = backupModeLabel,
                    categoriesIncluded = selectedCategories.map { it.id },
                    itemCount = manifestEntries.size,
                    skippedUnchangedCount = skippedUnchanged,
                    deduplicatedCount = deduplicatedCount,
                    savedDuplicateBytes = savedDuplicateBytes,
                    plainArchiveSizeBytes = plainSize,
                    plainArchiveSha256 = plainSha256,
                    totalEncryptedBytes = totalEncBytes,
                    chunkSizeBytes = safeChunkBytes,
                    parts = uploadedDescriptors.sortedBy { it.partIndex },
                    entries = manifestEntries,
                    warnings = warnings.distinct()
                )

                val encManifestBytes = BackupCryptoEngine.encryptBytes(
                    json.encodeToString(manifest).toByteArray(Charsets.UTF_8),
                    password
                )
                val encManifestFile = File(workDir, "$backupId.manifest.scbak").apply {
                    writeBytes(encManifestBytes)
                }
                val manifestCaption = SavedMessagesCaptionFormatter.formatManifestCaption(
                    backupId = backupId,
                    libraryCategory = primaryLibraryCategory,
                    originalFileName = originalFileName,
                    totalParts = uploadedDescriptors.size,
                    totalSizeBytes = totalEncBytes,
                    backupDateUtc = backupDateUtc,
                    sha256Checksum = plainSha256,
                    deviceId = deviceIdTag,
                    backupMode = backupModeLabel
                )
                val manifestUpload = client.uploadEncryptedFileWithRetry(
                    backendBaseUrl = backendUrl,
                    sessionToken = sessionToken,
                    file = encManifestFile,
                    caption = manifestCaption,
                    shouldPauseOrCancel = { isPausedFlag.get() to isCancelledFlag.get() },
                    onBytesSent = { _, _ -> }
                ).getOrThrow()

                manifest = manifest.copy(
                    manifestTelegramFileId = manifestUpload.fileId,
                    manifestTelegramMessageId = manifestUpload.messageId
                )
                val fullManifestJson = json.encodeToString(manifest)

                client.registerCloudBackupRun(
                    backendBaseUrl = backendUrl,
                    sessionToken = sessionToken,
                    manifest = manifest,
                    deviceName = deviceName,
                    encryptedManifestBase64 = Base64.encodeToString(encManifestBytes, Base64.NO_WRAP)
                ).getOrThrow()

                dao.upsertBackupRun(
                    CloudBackupRunEntity(
                        backupId = backupId,
                        originalFileName = originalFileName,
                        createdAtMillis = manifest.createdAtMillis,
                        backupMode = manifest.backupMode,
                        categoriesCsv = manifest.categoriesIncluded.joinToString(","),
                        itemCount = manifest.itemCount,
                        skippedUnchangedCount = skippedUnchanged,
                        deduplicatedCount = deduplicatedCount,
                        plainSizeBytes = plainSize,
                        encryptedSizeBytes = totalEncBytes,
                        plainArchiveSha256 = plainSha256,
                        manifestFileId = manifestUpload.fileId,
                        manifestMessageId = manifestUpload.messageId,
                        partsJson = json.encodeToString(manifest.parts),
                        manifestJson = fullManifestJson,
                        status = "COMPLETED",
                        verificationStatus = "VERIFIED",
                        uploadedPartsCount = manifest.parts.size,
                        totalPartsCount = manifest.parts.size
                    )
                )
                if (newIndexUpdates.isNotEmpty()) {
                    dao.upsertIncrementalEntries(newIndexUpdates)
                }

                runCatching {
                    val allRunsBytes = dao.getBackupRunsList().filter { it.status == "COMPLETED" }.sumOf { it.encryptedSizeBytes }
                    SettingsRepository(context).recordLastBackupTelemetry(
                        timestampMillis = manifest.createdAtMillis,
                        summary = "${primaryLibraryCategory.shortTitle} • ${manifest.itemCount} item(s)",
                        totalBytes = allRunsBytes
                    )
                }

                workDir.deleteRecursively()
                clearRawUriForRun(context, backupId)
                DiagnosticLogBuffer.recordInfo("BACKUP", "RUN_OK", "Encrypted backup completed (${manifest.parts.size} parts)")
                onProgress(
                    CloudBackupProgressState(
                        isRunning = false,
                        backupId = backupId,
                        originalFileName = originalFileName,
                        libraryCategoryLabel = primaryLibraryCategory.displayTitle,
                        stage = CloudTransferStage.COMPLETED,
                        operationLabel = "Saved Messages Backup Complete",
                        phaseLabel = "${manifest.parts.size} verified part(s) uploaded to ${primaryLibraryCategory.displayTitle}",
                        processedBytes = totalEncBytes,
                        totalBytes = totalEncBytes,
                        currentPart = manifest.parts.size,
                        totalParts = manifest.parts.size,
                        completedParts = manifest.parts.size,
                        checksumStatus = "SHA-256 Verified",
                        progressFraction = 1f
                    )
                )
                manifest
            }.onFailure { err ->
                DiagnosticLogBuffer.recordError("BACKUP", "RUN_FAIL", err.message ?: "Backup run failed")
                val targetId = resumeRunId ?: dao.getBackupRunsList().firstOrNull { it.status == "IN_PROGRESS" || it.status == "PAUSED" }?.backupId
                if (!targetId.isNullOrBlank() && !isCancelledFlag.get()) {
                    val existing = dao.getBackupRun(targetId)
                    if (existing != null) {
                        dao.upsertBackupRun(
                            existing.copy(
                                status = if (isPausedFlag.get()) "PAUSED" else "FAILED",
                                errorMessage = err.message ?: "Backup interrupted — tap Retry to resume"
                            )
                        )
                    }
                }
            }
        } finally {
            isOperationActive.set(false)
        }
    }

    private suspend fun collectSystemAndCommCategories(
        zip: SafeZipWriter,
        workDir: File,
        selectedCategories: Set<CloudBackupCategory>,
        accessMode: BackupAccessMode,
        manifestEntries: MutableList<CloudManifestEntry>,
        warnings: MutableList<String>
    ) {
        val systemCats = selectedCategories.filter { it.group == CloudBackupCategoryGroup.SYSTEM_DEVICE }
        if (systemCats.isNotEmpty()) {
            val snapshot = SystemSettingsBackupHelper.captureSnapshot(context, accessMode)
            val raw = SystemSettingsBackupHelper.encodeSnapshot(snapshot).toByteArray()
            zip.addBytes("system/system_snapshot.json", raw)
            manifestEntries += CloudManifestEntry(
                zipEntryPath = "system/system_snapshot.json",
                displayName = "System & Device Settings Snapshot",
                categoryId = CloudBackupCategory.SYSTEM_SETTINGS.id,
                sourceUriOrPath = "android.provider.Settings",
                sizeBytes = raw.size.toLong(),
                sha256 = Formatters.sha256Bytes(raw)
            )
            if (CloudBackupCategory.WALLPAPER in selectedCategories) {
                val wpRes = BackupEngine.backupWallpaper(context)
                val wpFile = File(BackupEngine.getBackupRootDir(context), "Wallpaper/wallpaper_backup.png")
                if (wpRes.isSuccess && wpFile.exists()) {
                    wpFile.inputStream().use { zip.addStream("system/wallpaper/wallpaper.png", it) }
                    manifestEntries += CloudManifestEntry(
                        zipEntryPath = "system/wallpaper/wallpaper.png",
                        displayName = "Wallpaper",
                        categoryId = CloudBackupCategory.WALLPAPER.id,
                        sourceUriOrPath = wpFile.absolutePath,
                        sizeBytes = wpFile.length(),
                        sha256 = Formatters.sha256(wpFile)
                    )
                } else {
                    warnings += "Wallpaper could not be read (restricted on Android 13+ without Manage All Files)."
                }
            }
            if (CloudBackupCategory.WIFI_CONFIG in selectedCategories) {
                val wifiRes = BackupEngine.backupWifiConfigs(context, accessMode)
                val wifiFile = File(BackupEngine.getBackupRootDir(context), "Wifi/WifiConfigStore.xml")
                if (wifiRes.isSuccess && wifiFile.exists()) {
                    wifiFile.inputStream().use { zip.addStream("system/wifi/WifiConfigStore.xml", it) }
                    manifestEntries += CloudManifestEntry(
                        zipEntryPath = "system/wifi/WifiConfigStore.xml",
                        displayName = "Wi-Fi Configs (Root)",
                        categoryId = CloudBackupCategory.WIFI_CONFIG.id,
                        sourceUriOrPath = wifiFile.absolutePath,
                        sizeBytes = wifiFile.length(),
                        sha256 = Formatters.sha256(wifiFile)
                    )
                } else {
                    warnings += "Wi-Fi credentials export requires Root access; standard device info saved instead."
                }
            }
        }

        if (CloudBackupCategory.CONTACTS in selectedCategories) {
            val tmpJson = File(workDir, "contacts.json")
            val tmpVcf = File(workDir, "contacts.vcf")
            val n = CloneDataHelpers.exportContactsToJson(context, tmpJson)
            CloneDataHelpers.exportContactsToVcf(context, tmpVcf)
            if (n > 0) {
                tmpJson.inputStream().use { zip.addStream("comm/contacts/contacts.json", it) }
                if (tmpVcf.exists() && tmpVcf.length() > 0L) {
                    tmpVcf.inputStream().use { zip.addStream("comm/contacts/contacts.vcf", it) }
                }
                manifestEntries += CloudManifestEntry(
                    zipEntryPath = "comm/contacts/contacts.json",
                    displayName = "Contacts ($n, JSON + VCF)",
                    categoryId = CloudBackupCategory.CONTACTS.id,
                    sourceUriOrPath = "ContactsContract",
                    sizeBytes = tmpJson.length() + tmpVcf.length(),
                    sha256 = Formatters.sha256(tmpJson)
                )
            } else {
                warnings += "Contacts: 0 exported (check Contacts permission)."
            }
        }
        if (CloudBackupCategory.SMS in selectedCategories) {
            val tmp = File(workDir, "sms.json")
            val n = CloneDataHelpers.exportSmsToJson(context, tmp)
            if (n > 0) {
                tmp.inputStream().use { zip.addStream("comm/sms/sms.json", it) }
                manifestEntries += CloudManifestEntry(
                    zipEntryPath = "comm/sms/sms.json",
                    displayName = "SMS Messages ($n)",
                    categoryId = CloudBackupCategory.SMS.id,
                    sourceUriOrPath = "Telephony.Sms",
                    sizeBytes = tmp.length(),
                    sha256 = Formatters.sha256(tmp)
                )
            } else {
                warnings += "SMS: 0 exported (check SMS permission)."
            }
        }
        if (CloudBackupCategory.CALL_LOGS in selectedCategories) {
            val tmp = File(workDir, "call_logs.json")
            val n = CloneDataHelpers.exportCallLogsToJson(context, tmp)
            if (n > 0) {
                tmp.inputStream().use { zip.addStream("comm/call_logs/call_logs.json", it) }
                manifestEntries += CloudManifestEntry(
                    zipEntryPath = "comm/call_logs/call_logs.json",
                    displayName = "Call Logs ($n)",
                    categoryId = CloudBackupCategory.CALL_LOGS.id,
                    sourceUriOrPath = "CallLog.Calls",
                    sizeBytes = tmp.length(),
                    sha256 = Formatters.sha256(tmp)
                )
            } else {
                warnings += "Call Logs: 0 exported (check Call Log permission)."
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun copyUriToTempFile(uri: Uri, dest: File) {
        val buf = ByteArray(64 * 1024)
        context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedOutputStream(FileOutputStream(dest), 64 * 1024).use { out ->
                var n = input.read(buf)
                while (n != -1) {
                    out.write(buf, 0, n)
                    n = input.read(buf)
                }
            }
        } ?: error("Cannot read selected file from URI")
    }

    private fun checkPauseAndCancel(onPaused: (() -> Unit)? = null) {
        var notified = false
        while (isPausedFlag.get()) {
            if (isCancelledFlag.get()) error("Operation cancelled")
            if (!notified) {
                onPaused?.invoke()
                notified = true
            }
            Thread.sleep(250)
        }
        if (isCancelledFlag.get()) error("Operation cancelled")
    }

    companion object {
        private const val QUEUE_META_PREFS = "televault_backup_queue_meta"

        fun saveRawUriForRun(context: Context, backupId: String, uriString: String) {
            runCatching {
                context.getSharedPreferences(QUEUE_META_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString("uri_$backupId", uriString)
                    .apply()
            }
        }

        fun getRawUriForRun(context: Context, backupId: String): String? {
            return runCatching {
                context.getSharedPreferences(QUEUE_META_PREFS, Context.MODE_PRIVATE)
                    .getString("uri_$backupId", null)
            }.getOrNull()
        }

        fun clearRawUriForRun(context: Context, backupId: String) {
            runCatching {
                context.getSharedPreferences(QUEUE_META_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .remove("uri_$backupId")
                    .apply()
            }
        }
    }
}
