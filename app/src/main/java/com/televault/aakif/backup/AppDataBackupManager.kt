package com.televault.aakif.backup

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.televault.aakif.data.local.AppDatabase
import com.televault.aakif.data.model.WhatsAppBackupSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class WhatsAppInstallationInfo(
    val packageName: String,
    val displayName: String,
    val isInstalled: Boolean,
    val rootDirPath: String,
    val hasReadableData: Boolean,
    val dbAndBackupsBytes: Long,
    val mediaWithoutVideoBytes: Long,
    val videoBytes: Long,
    val fileCount: Int
) {
    fun estimatedBackupBytes(includeVideos: Boolean): Long {
        return dbAndBackupsBytes + mediaWithoutVideoBytes + if (includeVideos) videoBytes else 0L
    }
}

@Serializable
data class AppDataBackupTarget(
    val id: String,
    val label: String,
    val packageName: String = "",
    val folderPath: String = "",
    val treeUri: String = "",
    val requiresShizuku: Boolean = false,
    val lastBackupMillis: Long = 0L,
    val lastBackupBytes: Long = 0L,
    val lastBackupId: String = ""
)

data class InstalledAppCandidate(
    val packageName: String,
    val appName: String,
    val mediaFolderPath: String,
    val hasMediaFolder: Boolean,
    val dataFolderPath: String,
    val hasDataFolder: Boolean
)

@Serializable
data class PerAppBackupConfig(
    val packageName: String,
    val label: String = "",
    val enabled: Boolean = false,
    val schedule: WhatsAppBackupSchedule = WhatsAppBackupSchedule.MANUAL_ONLY,
    val includeVideosMedia: Boolean = true,
    val wifiOnly: Boolean = true,
    val includeAppDataWhenShizuku: Boolean = true,
    val lastBackupMillis: Long = 0L,
    val lastBackupBytes: Long = 0L,
    val lastBackupId: String = ""
)

data class UnifiedAppBackupCandidate(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val isPopular: Boolean,
    val isWhatsApp: Boolean,
    val apkPaths: List<String>,
    val apkSizeBytes: Long,
    val mediaFolderPath: String,
    val hasMediaFolder: Boolean,
    val mediaBytes: Long,
    val dataFolderPath: String,
    val hasDataFolder: Boolean,
    val dataBytes: Long
) {
    fun estimatedTotalBytes(includeMedia: Boolean = true, includeData: Boolean = false): Long {
        return apkSizeBytes + (if (includeMedia) mediaBytes else 0L) + (if (includeData) dataBytes else 0L)
    }
}

/**
 * Real Android WhatsApp (Google Drive style) + Third-Party App Data & Custom Folder Backup Engine.
 * Runs all directory scans, SHA-256 staging, and restore extractions strictly on [Dispatchers.IO].
 */
object AppDataBackupManager {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun decodeTargets(jsonText: String): List<AppDataBackupTarget> {
        if (jsonText.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AppDataBackupTarget>>(jsonText) }.getOrDefault(emptyList())
    }

    fun encodeTargets(targets: List<AppDataBackupTarget>): String {
        return json.encodeToString(targets)
    }

    fun decodePerAppConfigs(jsonText: String): Map<String, PerAppBackupConfig> {
        if (jsonText.isBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, PerAppBackupConfig>>(jsonText)
        }.getOrDefault(emptyMap())
    }

    fun encodePerAppConfigs(configs: Map<String, PerAppBackupConfig>): String {
        return json.encodeToString(configs)
    }

    suspend fun detectWhatsAppInstallations(context: Context): List<WhatsAppInstallationInfo> = withContext(Dispatchers.IO) {
        val ext = Environment.getExternalStorageDirectory()
        val defs = listOf(
            Triple(
                "com.whatsapp",
                "WhatsApp",
                listOf(
                    File(ext, "Android/media/com.whatsapp/WhatsApp"),
                    File(ext, "WhatsApp")
                )
            ),
            Triple(
                "com.whatsapp.w4b",
                "WhatsApp Business",
                listOf(
                    File(ext, "Android/media/com.whatsapp.w4b/WhatsApp Business"),
                    File(ext, "WhatsApp Business")
                )
            )
        )

        defs.map { (pkg, title, candidates) ->
            val installed = runCatching {
                context.packageManager.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
            val resolvedDir = candidates.firstOrNull { it.exists() && it.isDirectory }
                ?: candidates.first()

            var dbBytes = 0L
            var mediaNoVideoBytes = 0L
            var videoBytes = 0L
            var fileCount = 0
            val readable = resolvedDir.exists() && resolvedDir.canRead()

            if (readable) {
                listOf("Databases", "Backups").forEach { subName ->
                    val sub = File(resolvedDir, subName)
                    if (sub.exists() && sub.canRead()) {
                        sub.walkTopDown().maxDepth(3).forEach { f ->
                            if (f.isFile) {
                                dbBytes += f.length()
                                fileCount++
                            }
                        }
                    }
                }
                val mediaDir = File(resolvedDir, "Media")
                if (mediaDir.exists() && mediaDir.canRead()) {
                    mediaDir.walkTopDown().maxDepth(4).forEach { f ->
                        if (f.isFile && !f.name.equals(".nomedia", ignoreCase = true) && !f.absolutePath.contains(".Statuses")) {
                            fileCount++
                            if (f.absolutePath.contains("WhatsApp Video") || f.absolutePath.contains("WhatsApp Business Video")) {
                                videoBytes += f.length()
                            } else {
                                mediaNoVideoBytes += f.length()
                            }
                        }
                    }
                }
            }

            WhatsAppInstallationInfo(
                packageName = pkg,
                displayName = title,
                isInstalled = installed || resolvedDir.exists(),
                rootDirPath = resolvedDir.absolutePath,
                hasReadableData = readable && fileCount > 0,
                dbAndBackupsBytes = dbBytes,
                mediaWithoutVideoBytes = mediaNoVideoBytes,
                videoBytes = videoBytes,
                fileCount = fileCount
            )
        }
    }

    fun collectWhatsAppItems(
        info: WhatsAppInstallationInfo,
        includeVideos: Boolean
    ): List<CollectedBackupSourceItem> {
        val rootDir = File(info.rootDirPath)
        if (!rootDir.exists() || !rootDir.canRead()) return emptyList()
        val rootFolderName = rootDir.name.ifBlank { info.displayName }
        val out = mutableListOf<CollectedBackupSourceItem>()

        listOf("Databases", "Backups", "Media").forEach { subName ->
            val subDir = File(rootDir, subName)
            if (!subDir.exists() || !subDir.canRead()) return@forEach
            subDir.walkTopDown().maxDepth(4).forEach { f ->
                if (!f.isFile || !f.canRead() || f.length() <= 0L) return@forEach
                if (f.name.equals(".nomedia", ignoreCase = true) || f.absolutePath.contains(".Shared")) return@forEach
                val isWaVideo = f.absolutePath.contains("WhatsApp Video") || f.absolutePath.contains("WhatsApp Business Video")
                if (!includeVideos && isWaVideo) return@forEach

                val rel = f.relativeTo(rootDir).path.replace('\\', '/')
                out += CollectedBackupSourceItem(
                    itemKey = "wa:${info.packageName}:$rel",
                    category = CloudBackupCategory.APPS_DATA,
                    zipEntryPath = "$rootFolderName/$rel",
                    displayName = "$rootFolderName/$rel",
                    sizeBytes = f.length(),
                    lastModifiedMillis = f.lastModified(),
                    openStream = { runCatching { FileInputStream(f) }.getOrNull() }
                )
            }
        }
        return out
    }

    /**
     * Restores a decrypted WhatsApp backup ZIP back into the exact WhatsApp directory
     * (e.g., Android/media/com.whatsapp/WhatsApp or Android/media/com.whatsapp.w4b/WhatsApp Business).
     */
    suspend fun restoreWhatsAppZipArchive(
        zipFile: File,
        targetInfo: WhatsAppInstallationInfo
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val targetRoot = File(targetInfo.rootDirPath).apply { mkdirs() }
            val canonicalRoot = targetRoot.canonicalFile
            var restoredCount = 0

            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                val buffer = ByteArray(64 * 1024)
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val rawPath = entry.name.replace('\\', '/').trimStart('/')
                        val strippedPath = when {
                            rawPath.startsWith("WhatsApp Business/") -> rawPath.removePrefix("WhatsApp Business/")
                            rawPath.startsWith("WhatsApp/") -> rawPath.removePrefix("WhatsApp/")
                            else -> rawPath
                        }
                        if (strippedPath.isNotBlank()) {
                            val outFile = File(canonicalRoot, strippedPath).canonicalFile
                            if (outFile.path.startsWith(canonicalRoot.path + File.separator)) {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).buffered().use { fos ->
                                    while (true) {
                                        val r = zis.read(buffer)
                                        if (r <= 0) break
                                        fos.write(buffer, 0, r)
                                    }
                                }
                                restoredCount++
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            restoredCount
        }
    }

    suspend fun listThirdPartyAppCandidates(context: Context): List<InstalledAppCandidate> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val ext = Environment.getExternalStorageDirectory()
        val packages = pm.getInstalledPackages(PackageManager.GET_META_DATA)

        packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            if (pkgInfo.packageName == context.packageName) return@mapNotNull null
            if (pkgInfo.packageName == "com.whatsapp" || pkgInfo.packageName == "com.whatsapp.w4b") return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (isSystem) return@mapNotNull null

            val mediaDir = File(ext, "Android/media/${pkgInfo.packageName}")
            val dataDir = File(ext, "Android/data/${pkgInfo.packageName}")
            InstalledAppCandidate(
                packageName = pkgInfo.packageName,
                appName = appInfo.loadLabel(pm).toString(),
                mediaFolderPath = mediaDir.absolutePath,
                hasMediaFolder = mediaDir.exists() && mediaDir.canRead(),
                dataFolderPath = dataDir.absolutePath,
                hasDataFolder = dataDir.exists()
            )
        }.sortedWith(
            compareByDescending<InstalledAppCandidate> { it.hasMediaFolder || it.hasDataFolder }
                .thenBy { it.appName.lowercase() }
        )
    }

    suspend fun collectAppDataTargetItems(
        context: Context,
        target: AppDataBackupTarget,
        accessMode: BackupAccessMode
    ): Result<List<CollectedBackupSourceItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val out = mutableListOf<CollectedBackupSourceItem>()

            // 1. Custom SAF folder (Normal Mode via fast DocumentsContract query)
            if (target.treeUri.isNotBlank()) {
                val uri = Uri.parse(target.treeUri)
                val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
                    ?: error("Folder access expired. Re-pick ${target.label}.")
                collectDocumentTreeRecursive(context, uri, rootDocId, target.label, out, maxFiles = 500)
                return@runCatching out
            }

            // 2. Direct external folder (e.g., Android/media/<pkg> or public custom directory)
            if (!target.requiresShizuku && target.folderPath.isNotBlank()) {
                val dir = File(target.folderPath)
                if (!dir.exists() || !dir.canRead()) {
                    error("Folder is empty or permission is needed: ${dir.name}")
                }
                dir.walkTopDown().maxDepth(4).forEach { f ->
                    if (out.size >= 500) return@forEach
                    if (f.isFile && f.canRead() && f.length() > 0L) {
                        val rel = f.relativeTo(dir).path.replace('\\', '/')
                        out += CollectedBackupSourceItem(
                            itemKey = "appdata:${target.id}:$rel",
                            category = CloudBackupCategory.APPS_DATA,
                            zipEntryPath = "${target.label}/$rel",
                            displayName = f.name,
                            sizeBytes = f.length(),
                            lastModifiedMillis = f.lastModified(),
                            openStream = { runCatching { FileInputStream(f) }.getOrNull() }
                        )
                    }
                }
                return@runCatching out
            }

            // 3. Protected Android/data/<pkg> (Requires Shizuku or Root)
            if (target.requiresShizuku) {
                if (accessMode == BackupAccessMode.STANDARD_NON_ROOT) {
                    error("${target.label} uses Android/data/${target.packageName}, which requires Shizuku to read.")
                }
                val ext = Environment.getExternalStorageDirectory()
                val stageArchive = File(context.cacheDir, "shizuku_stage_${target.packageName}.tar.gz")
                stageArchive.delete()
                val dataRel = "Android/data/${target.packageName}"
                val cmd = "if [ -d '${ext.absolutePath}/$dataRel' ]; then " +
                    "tar -czf '${stageArchive.absolutePath}' -C '${ext.absolutePath}/Android/data' '${target.packageName}' && " +
                    "chmod 644 '${stageArchive.absolutePath}'; fi"
                val (ok, err) = BackupEngine.executePrivilegedCommand(cmd, accessMode, timeoutSec = 90L)
                if (!ok || !stageArchive.exists() || stageArchive.length() == 0L) {
                    error("Could not stage ${target.packageName} via Shizuku: ${err.ifBlank { "no data found" }}")
                }
                out += CollectedBackupSourceItem(
                    itemKey = "appdata_shizuku:${target.packageName}",
                    category = CloudBackupCategory.APPS_DATA,
                    zipEntryPath = "Android/data/${target.packageName}/app_external_data.tar.gz",
                    displayName = "${target.label} (Android/data)",
                    sizeBytes = stageArchive.length(),
                    lastModifiedMillis = stageArchive.lastModified(),
                    openStream = { runCatching { FileInputStream(stageArchive) }.getOrNull() }
                )
                return@runCatching out
            }

            out
        }
    }

    private fun collectDocumentTreeRecursive(
        context: Context,
        treeUri: Uri,
        parentDocumentId: String,
        prefix: String,
        out: MutableList<CollectedBackupSourceItem>,
        maxFiles: Int
    ) {
        if (out.size >= maxFiles) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val subDirs = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext() && out.size < maxFiles) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                val childName = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
                if (childName.isNullOrBlank()) continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    subDirs += docId to childName
                } else {
                    val sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    if (sizeBytes > 0L) {
                        val lastMod = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                        val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        out += CollectedBackupSourceItem(
                            itemKey = "saf:$fileUri",
                            category = CloudBackupCategory.SAF_FOLDERS,
                            zipEntryPath = "$prefix/$childName",
                            displayName = childName,
                            sizeBytes = sizeBytes,
                            lastModifiedMillis = lastMod,
                            openStream = { runCatching { context.contentResolver.openInputStream(fileUri) }.getOrNull() }
                        )
                    }
                }
            }
        }
        for ((subId, subName) in subDirs) {
            if (out.size >= maxFiles) break
            collectDocumentTreeRecursive(context, treeUri, subId, "$prefix/$subName", out, maxFiles)
        }
    }

    private val POPULAR_PRIORITY_PACKAGES = listOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "com.instagram.android",
        "com.android.chrome",
        "com.snapchat.android",
        "com.spotify.music",
        "com.google.android.keep",
        "md.obsidian"
    )

    private fun fastFolderSizeBytes(dir: File, maxDepth: Int = 3, maxFiles: Int = 250): Long {
        if (!dir.exists() || !dir.canRead()) return 0L
        var total = 0L
        var count = 0
        runCatching {
            dir.walkTopDown().maxDepth(maxDepth).forEach { f ->
                if (count >= maxFiles) return@forEach
                if (f.isFile) {
                    total += f.length()
                    count++
                }
            }
        }
        return total
    }

    /**
     * Scans ALL installed user apps (including WhatsApp, WhatsApp Business, Telegram, Instagram,
     * Chrome, games, notes) on [Dispatchers.IO] without loading Drawables eagerly so LazyColumn
     * scrolling stays locked at 120Hz.
     */
    suspend fun listUnifiedApps(context: Context): List<UnifiedAppBackupCandidate> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val ext = Environment.getExternalStorageDirectory()
        val packages = pm.getInstalledPackages(PackageManager.GET_META_DATA)

        packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            if (pkgInfo.packageName == context.packageName) return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (isSystem) return@mapNotNull null

            val apkList = buildList {
                appInfo.sourceDir?.takeIf { it.isNotBlank() }?.let { add(it) }
                appInfo.splitSourceDirs?.forEach { split ->
                    if (split.isNotBlank()) add(split)
                }
            }
            val apkSize = apkList.sumOf { p -> runCatching { File(p).length() }.getOrDefault(0L) }

            val isWa = pkgInfo.packageName == "com.whatsapp" || pkgInfo.packageName == "com.whatsapp.w4b"
            val mediaDir = when (pkgInfo.packageName) {
                "com.whatsapp" -> listOf(
                    File(ext, "Android/media/com.whatsapp/WhatsApp"),
                    File(ext, "WhatsApp"),
                    File(ext, "Android/media/com.whatsapp")
                ).firstOrNull { it.exists() } ?: File(ext, "Android/media/com.whatsapp/WhatsApp")
                "com.whatsapp.w4b" -> listOf(
                    File(ext, "Android/media/com.whatsapp.w4b/WhatsApp Business"),
                    File(ext, "WhatsApp Business"),
                    File(ext, "Android/media/com.whatsapp.w4b")
                ).firstOrNull { it.exists() } ?: File(ext, "Android/media/com.whatsapp.w4b/WhatsApp Business")
                else -> File(ext, "Android/media/${pkgInfo.packageName}")
            }
            val hasMedia = mediaDir.exists() && mediaDir.canRead()
            val mediaSize = if (hasMedia) fastFolderSizeBytes(mediaDir) else 0L

            val dataDir = File(ext, "Android/data/${pkgInfo.packageName}")
            val hasData = dataDir.exists()
            val dataSize = if (hasData && dataDir.canRead()) fastFolderSizeBytes(dataDir, maxDepth = 2, maxFiles = 120) else 0L

            val popRank = POPULAR_PRIORITY_PACKAGES.indexOf(pkgInfo.packageName)
            UnifiedAppBackupCandidate(
                packageName = pkgInfo.packageName,
                appName = appInfo.loadLabel(pm).toString(),
                versionName = pkgInfo.versionName ?: "1.0",
                isPopular = popRank >= 0,
                isWhatsApp = isWa,
                apkPaths = apkList,
                apkSizeBytes = apkSize,
                mediaFolderPath = mediaDir.absolutePath,
                hasMediaFolder = hasMedia,
                mediaBytes = mediaSize,
                dataFolderPath = dataDir.absolutePath,
                hasDataFolder = hasData,
                dataBytes = dataSize
            )
        }.sortedWith(
            compareBy<UnifiedAppBackupCandidate> {
                val idx = POPULAR_PRIORITY_PACKAGES.indexOf(it.packageName)
                if (idx >= 0) idx else Int.MAX_VALUE
            }.thenByDescending { it.hasMediaFolder }
                .thenBy { it.appName.lowercase() }
        )
    }

    suspend fun collectUnifiedAppBackupItems(
        context: Context,
        candidate: UnifiedAppBackupCandidate,
        config: PerAppBackupConfig,
        accessMode: BackupAccessMode
    ): Result<List<CollectedBackupSourceItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val out = mutableListOf<CollectedBackupSourceItem>()

            // 1. Base APK + Split APKs (Normal Mode)
            candidate.apkPaths.forEach { apkPath ->
                val f = File(apkPath)
                if (f.exists() && f.canRead() && f.length() > 0L) {
                    val fileName = if (f.name == "base.apk") "${candidate.packageName}.apk" else f.name
                    out += CollectedBackupSourceItem(
                        itemKey = "app_apk:${candidate.packageName}:${f.name}",
                        category = CloudBackupCategory.APPS_APK,
                        zipEntryPath = "APK/${candidate.packageName}/$fileName",
                        displayName = fileName,
                        sizeBytes = f.length(),
                        lastModifiedMillis = f.lastModified(),
                        openStream = { runCatching { FileInputStream(f) }.getOrNull() }
                    )
                }
            }

            // 2. App media / WhatsApp folder (Normal Mode)
            if (candidate.hasMediaFolder && config.includeVideosMedia) {
                val mediaRoot = File(candidate.mediaFolderPath)
                if (mediaRoot.exists() && mediaRoot.canRead()) {
                    val maxMediaFiles = 600
                    mediaRoot.walkTopDown().maxDepth(4).forEach { f ->
                        if (out.size >= maxMediaFiles) return@forEach
                        if (!f.isFile || !f.canRead() || f.length() <= 0L) return@forEach
                        if (f.name.equals(".nomedia", ignoreCase = true) || f.absolutePath.contains(".Shared")) return@forEach
                        val rel = f.relativeTo(mediaRoot).path.replace('\\', '/')
                        out += CollectedBackupSourceItem(
                            itemKey = "app_media:${candidate.packageName}:$rel",
                            category = CloudBackupCategory.APPS_DATA,
                            zipEntryPath = "Media/$rel",
                            displayName = f.name,
                            sizeBytes = f.length(),
                            lastModifiedMillis = f.lastModified(),
                            openStream = { runCatching { FileInputStream(f) }.getOrNull() }
                        )
                    }
                }
            } else if (candidate.isWhatsApp) {
                // Even if videos are excluded, still capture WhatsApp Databases, Backups & Photos/Audio!
                val waRoot = File(candidate.mediaFolderPath)
                if (waRoot.exists() && waRoot.canRead()) {
                    listOf("Databases", "Backups", "Media").forEach { sub ->
                        val subDir = File(waRoot, sub)
                        if (subDir.exists() && subDir.canRead()) {
                            subDir.walkTopDown().maxDepth(4).forEach { f ->
                                if (!f.isFile || !f.canRead() || f.length() <= 0L) return@forEach
                                if (f.name.equals(".nomedia", ignoreCase = true)) return@forEach
                                val isVideo = f.absolutePath.contains("WhatsApp Video") || f.absolutePath.contains("WhatsApp Business Video")
                                if (!config.includeVideosMedia && isVideo) return@forEach
                                val rel = f.relativeTo(waRoot).path.replace('\\', '/')
                                out += CollectedBackupSourceItem(
                                    itemKey = "app_media:${candidate.packageName}:$rel",
                                    category = CloudBackupCategory.APPS_DATA,
                                    zipEntryPath = "Media/$rel",
                                    displayName = f.name,
                                    sizeBytes = f.length(),
                                    lastModifiedMillis = f.lastModified(),
                                    openStream = { runCatching { FileInputStream(f) }.getOrNull() }
                                )
                            }
                        }
                    }
                }
            }

            // 3. Optional Android/data/<pkg> when Shizuku/Root active
            if (candidate.hasDataFolder && config.includeAppDataWhenShizuku && accessMode != BackupAccessMode.STANDARD_NON_ROOT) {
                val ext = Environment.getExternalStorageDirectory()
                val stageArchive = File(context.cacheDir, "shizuku_stage_${candidate.packageName}.tar.gz")
                stageArchive.delete()
                val cmd = "if [ -d '${ext.absolutePath}/Android/data/${candidate.packageName}' ]; then " +
                    "tar -czf '${stageArchive.absolutePath}' -C '${ext.absolutePath}/Android/data' '${candidate.packageName}' && " +
                    "chmod 644 '${stageArchive.absolutePath}'; fi"
                val (ok, _) = BackupEngine.executePrivilegedCommand(cmd, accessMode, timeoutSec = 90L)
                if (ok && stageArchive.exists() && stageArchive.length() > 0L) {
                    out += CollectedBackupSourceItem(
                        itemKey = "app_data:${candidate.packageName}",
                        category = CloudBackupCategory.APPS_DATA,
                        zipEntryPath = "AppData/${candidate.packageName}.tar.gz",
                        displayName = "${candidate.appName} App Data",
                        sizeBytes = stageArchive.length(),
                        lastModifiedMillis = stageArchive.lastModified(),
                        openStream = { runCatching { FileInputStream(stageArchive) }.getOrNull() }
                    )
                }
            }

            out
        }
    }

    suspend fun restoreUnifiedAppArchive(
        context: Context,
        zipFile: File,
        candidate: UnifiedAppBackupCandidate,
        accessMode: BackupAccessMode
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val mediaRoot = File(candidate.mediaFolderPath).apply { mkdirs() }.canonicalFile
            val apkTempDir = File(context.cacheDir, "restore_apks_${candidate.packageName}").apply {
                deleteRecursively()
                mkdirs()
            }
            val extractedApks = mutableListOf<File>()
            var restoredMediaCount = 0

            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                val buffer = ByteArray(64 * 1024)
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val raw = entry.name.replace('\\', '/').trimStart('/')
                        when {
                            raw.startsWith("APK/") -> {
                                val apkFile = File(apkTempDir, raw.substringAfterLast('/'))
                                FileOutputStream(apkFile).buffered().use { fos ->
                                    while (true) {
                                        val r = zis.read(buffer)
                                        if (r <= 0) break
                                        fos.write(buffer, 0, r)
                                    }
                                }
                                extractedApks += apkFile
                            }
                            raw.startsWith("Media/") -> {
                                val rel = raw.removePrefix("Media/")
                                val outFile = File(mediaRoot, rel).canonicalFile
                                if (outFile.path.startsWith(mediaRoot.path + File.separator)) {
                                    outFile.parentFile?.mkdirs()
                                    FileOutputStream(outFile).buffered().use { fos ->
                                        while (true) {
                                            val r = zis.read(buffer)
                                            if (r <= 0) break
                                            fos.write(buffer, 0, r)
                                        }
                                    }
                                    restoredMediaCount++
                                }
                            }
                            raw.startsWith("AppData/") && accessMode != BackupAccessMode.STANDARD_NON_ROOT -> {
                                val tarGz = File(apkTempDir, "app_data.tar.gz")
                                FileOutputStream(tarGz).buffered().use { fos ->
                                    while (true) {
                                        val r = zis.read(buffer)
                                        if (r <= 0) break
                                        fos.write(buffer, 0, r)
                                    }
                                }
                                val ext = Environment.getExternalStorageDirectory()
                                val cmd = "mkdir -p '${ext.absolutePath}/Android/data' && " +
                                    "tar -xzf '${tarGz.absolutePath}' -C '${ext.absolutePath}/Android/data'"
                                BackupEngine.executePrivilegedCommand(cmd, accessMode, timeoutSec = 90L)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            var apkStatus = ""
            if (extractedApks.isNotEmpty()) {
                if (accessMode != BackupAccessMode.STANDARD_NON_ROOT) {
                    val (ok, msg) = BackupEngine.installApkSetSilently(extractedApks, accessMode)
                    apkStatus = if (ok) "APK installed silently" else msg
                } else {
                    val mainApk = extractedApks.firstOrNull { it.name.endsWith(".apk") }
                    if (mainApk != null) {
                        withContext(Dispatchers.Main) {
                            com.televault.aakif.data.clone.CloneDataHelpers.launchApkInstaller(context, mainApk)
                        }
                        apkStatus = "Opened APK installer"
                    }
                }
            }

            listOfNotNull(
                if (restoredMediaCount > 0) "Restored $restoredMediaCount media/data file(s)" else null,
                apkStatus.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { "Restored ${candidate.appName}" }
        }
    }
}
