package com.example.backup

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.data.local.SafFolderEntity
import com.example.util.Formatters
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

data class CollectedBackupSourceItem(
    val itemKey: String,
    val category: CloudBackupCategory,
    val zipEntryPath: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val openStream: () -> InputStream?
)

data class CategoryScanResult(
    val items: List<CollectedBackupSourceItem>,
    val warnings: List<String>
)

object CloudCategoryScanner {

    fun scanFileBasedCategory(
        context: Context,
        category: CloudBackupCategory,
        safFolders: List<SafFolderEntity>,
        pickedFileUris: List<String>,
        accessMode: BackupAccessMode
    ): CategoryScanResult {
        val items = mutableListOf<CollectedBackupSourceItem>()
        val warnings = mutableListOf<String>()

        when (category) {
            CloudBackupCategory.PHOTOS -> queryMediaStore(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, category, items)
            CloudBackupCategory.VIDEOS -> queryMediaStore(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, category, items)
            CloudBackupCategory.MUSIC -> queryMediaStore(
                context,
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                category,
                items,
                filterPredicate = { name, _ -> !isLikelyVoiceRecording(name) }
            )
            CloudBackupCategory.AUDIO_RECORDINGS -> queryAudioRecordings(context, items)
            CloudBackupCategory.DOWNLOADS -> scanDownloads(context, items, warnings)
            CloudBackupCategory.DOCUMENTS -> queryDocumentsByExtensions(
                context,
                category,
                setOf("doc", "docx", "txt", "rtf", "odt", "xls", "xlsx", "csv", "ppt", "pptx", "md"),
                items
            )
            CloudBackupCategory.PDFS -> queryDocumentsByExtensions(context, category, setOf("pdf"), items)
            CloudBackupCategory.ARCHIVES -> queryDocumentsByExtensions(context, category, setOf("zip", "rar", "7z", "tar", "gz"), items)
            CloudBackupCategory.CUSTOM_FILES -> scanPickedUris(context, pickedFileUris, items, warnings)
            CloudBackupCategory.SAF_FOLDERS -> scanSafTrees(context, safFolders, items, warnings)
            CloudBackupCategory.APPS_APK -> scanAppApks(context, items)
            CloudBackupCategory.APPS_DATA -> scanPermittedAppData(context, accessMode, items, warnings)
            else -> Unit
        }
        return CategoryScanResult(items, warnings)
    }

    private fun queryMediaStore(
        context: Context,
        uri: Uri,
        category: CloudBackupCategory,
        out: MutableList<CollectedBackupSourceItem>,
        filterPredicate: (name: String, relPath: String) -> Boolean = { _, _ -> true }
    ) {
        val relPathColName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.MediaColumns.RELATIVE_PATH else null
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            if (relPathColName != null) add(relPathColName)
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                "${MediaStore.MediaColumns.SIZE} > 0",
                null,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val relCol = relPathColName?.let { cursor.getColumnIndex(it) } ?: -1

                var count = 0
                while (cursor.moveToNext() && count < 400) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "file_$id"
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val dateMs = cursor.getLong(dateCol) * 1000L
                    val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                    if (!filterPredicate(name, rel)) continue
                    val contentUri = ContentUris.withAppendedId(uri, id)
                    val cleanRel = rel.trim('/').ifBlank { "root" }
                    out += CollectedBackupSourceItem(
                        itemKey = "${category.id}:$contentUri",
                        category = category,
                        zipEntryPath = "${category.zipPrefix}/$cleanRel/${id}_$name",
                        displayName = name,
                        sizeBytes = size,
                        lastModifiedMillis = dateMs,
                        openStream = { runCatching { context.contentResolver.openInputStream(contentUri) }.getOrNull() }
                    )
                    count++
                }
            }
        }
    }

    private fun queryAudioRecordings(context: Context, out: MutableList<CollectedBackupSourceItem>) {
        queryMediaStore(
            context,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            CloudBackupCategory.AUDIO_RECORDINGS,
            out
        ) { name, relPath ->
            isLikelyVoiceRecording(name) ||
                relPath.contains("Record", ignoreCase = true) ||
                relPath.contains("Voice", ignoreCase = true)
        }
        val recDirs = listOfNotNull(
            File(Environment.getExternalStorageDirectory(), "Recordings"),
            File(Environment.getExternalStorageDirectory(), "Sounds"),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RECORDINGS)
            else null
        )
        recDirs.filter { it.exists() && it.canRead() }.forEach { dir ->
            collectDirectoryFiles(dir, CloudBackupCategory.AUDIO_RECORDINGS, out, limit = 150)
        }
    }

    private fun scanDownloads(
        context: Context,
        out: MutableList<CollectedBackupSourceItem>,
        warnings: MutableList<String>
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStore(context, MediaStore.Downloads.EXTERNAL_CONTENT_URI, CloudBackupCategory.DOWNLOADS, out)
        }
        val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (dlDir.exists() && dlDir.canRead()) {
            collectDirectoryFiles(dlDir, CloudBackupCategory.DOWNLOADS, out, limit = 250)
        } else if (out.none { it.category == CloudBackupCategory.DOWNLOADS }) {
            warnings += "Downloads folder needs All Files permission or SAF folder access for non-media downloads."
        }
    }

    private fun queryDocumentsByExtensions(
        context: Context,
        category: CloudBackupCategory,
        extensions: Set<String>,
        out: MutableList<CollectedBackupSourceItem>
    ) {
        queryMediaStore(
            context,
            MediaStore.Files.getContentUri("external"),
            category,
            out
        ) { name, _ ->
            name.substringAfterLast('.', "").lowercase() in extensions
        }
        val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        if (docsDir.exists() && docsDir.canRead()) {
            docsDir.walkTopDown()
                .filter { it.isFile && it.canRead() && it.extension.lowercase() in extensions }
                .take(200)
                .forEach { file ->
                    val key = "${category.id}:${file.absolutePath}"
                    if (out.none { it.itemKey == key }) {
                        out += CollectedBackupSourceItem(
                            itemKey = key,
                            category = category,
                            zipEntryPath = "${category.zipPrefix}/${file.name}",
                            displayName = file.name,
                            sizeBytes = file.length(),
                            lastModifiedMillis = file.lastModified(),
                            openStream = { runCatching { FileInputStream(file) }.getOrNull() }
                        )
                    }
                }
        }
    }

    private fun scanPickedUris(
        context: Context,
        uris: List<String>,
        out: MutableList<CollectedBackupSourceItem>,
        warnings: MutableList<String>
    ) {
        uris.forEachIndexed { idx, uriStr ->
            val uri = Uri.parse(uriStr)
            val meta = queryUriMeta(context, uri)
            if (meta != null) {
                out += CollectedBackupSourceItem(
                    itemKey = "picked:$uriStr",
                    category = CloudBackupCategory.CUSTOM_FILES,
                    zipEntryPath = "${CloudBackupCategory.CUSTOM_FILES.zipPrefix}/${idx}_${meta.first}",
                    displayName = meta.first,
                    sizeBytes = meta.second,
                    lastModifiedMillis = System.currentTimeMillis(),
                    openStream = { runCatching { context.contentResolver.openInputStream(uri) }.getOrNull() }
                )
            } else {
                warnings += "Picked file URI no longer readable: $uriStr"
            }
        }
    }

    private fun scanSafTrees(
        context: Context,
        folders: List<SafFolderEntity>,
        out: MutableList<CollectedBackupSourceItem>,
        warnings: MutableList<String>
    ) {
        for (folder in folders) {
            val treeUri = Uri.parse(folder.treeUri)
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            if (rootDocId == null) {
                warnings += "Invalid SAF folder permission: ${folder.displayName}"
                continue
            }
            walkSafNode(context, treeUri, rootDocId, folder.displayName, out, depth = 0)
        }
    }

    private fun walkSafNode(
        context: Context,
        treeUri: Uri,
        docId: String,
        relFolder: String,
        out: MutableList<CollectedBackupSourceItem>,
        depth: Int
    ) {
        if (depth > 4 || out.size > 1200) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (c.moveToNext() && out.size < 1200) {
                    val childId = c.getString(idCol)
                    val name = c.getString(nameCol) ?: "doc"
                    val mime = c.getString(mimeCol) ?: ""
                    val size = c.getLong(sizeCol).coerceAtLeast(0L)
                    val mod = c.getLong(modCol)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walkSafNode(context, treeUri, childId, "$relFolder/$name", out, depth + 1)
                    } else if (size > 0L) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        out += CollectedBackupSourceItem(
                            itemKey = "saf:$docUri",
                            category = CloudBackupCategory.SAF_FOLDERS,
                            zipEntryPath = "${CloudBackupCategory.SAF_FOLDERS.zipPrefix}/$relFolder/$name",
                            displayName = name,
                            sizeBytes = size,
                            lastModifiedMillis = mod,
                            openStream = { runCatching { context.contentResolver.openInputStream(docUri) }.getOrNull() }
                        )
                    }
                }
            }
        }
    }

    private fun scanAppApks(context: Context, out: MutableList<CollectedBackupSourceItem>) {
        val pm = context.packageManager
        val packages = pm.getInstalledPackages(0)
        packages.forEach { pkg ->
            val appInfo = pkg.applicationInfo ?: return@forEach
            val isSystem = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (isSystem || pkg.packageName == context.packageName) return@forEach
            val src = appInfo.sourceDir?.let(::File) ?: return@forEach
            if (!src.exists() || !src.canRead()) return@forEach
            val appName = appInfo.loadLabel(pm).toString().replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            out += CollectedBackupSourceItem(
                itemKey = "apk:${pkg.packageName}",
                category = CloudBackupCategory.APPS_APK,
                zipEntryPath = "${CloudBackupCategory.APPS_APK.zipPrefix}/${pkg.packageName}/${appName}.apk",
                displayName = "$appName.apk",
                sizeBytes = src.length(),
                lastModifiedMillis = src.lastModified(),
                openStream = { runCatching { FileInputStream(src) }.getOrNull() }
            )
        }
    }

    private fun scanPermittedAppData(
        context: Context,
        accessMode: BackupAccessMode,
        out: MutableList<CollectedBackupSourceItem>,
        warnings: MutableList<String>
    ) {
        val appsRoot = File(BackupEngine.getBackupRootDir(context), "Apps")
        if (appsRoot.exists() && appsRoot.canRead()) {
            appsRoot.listFiles()?.forEach { pkgDir ->
                val dataTar = File(pkgDir, "data.tar.gz")
                if (dataTar.exists() && dataTar.canRead()) {
                    out += CollectedBackupSourceItem(
                        itemKey = "rootdata:${pkgDir.name}",
                        category = CloudBackupCategory.APPS_DATA,
                        zipEntryPath = "${CloudBackupCategory.APPS_DATA.zipPrefix}/${pkgDir.name}/data.tar.gz",
                        displayName = "${pkgDir.name} (Root App Data)",
                        sizeBytes = dataTar.length(),
                        lastModifiedMillis = dataTar.lastModified(),
                        openStream = { runCatching { FileInputStream(dataTar) }.getOrNull() }
                    )
                }
            }
        }
        val extMedia = File(Environment.getExternalStorageDirectory(), "Android/media")
        if (extMedia.exists() && extMedia.canRead()) {
            collectDirectoryFiles(extMedia, CloudBackupCategory.APPS_DATA, out, limit = 150)
        }
        if (accessMode != BackupAccessMode.ROOT) {
            warnings += "Private app data (/data/data) of third-party apps cannot be read without Root/Shizuku; shared Android/media & exported local app data included where permitted."
        }
    }

    private fun collectDirectoryFiles(
        dir: File,
        category: CloudBackupCategory,
        out: MutableList<CollectedBackupSourceItem>,
        limit: Int
    ) {
        var added = 0
        dir.walkTopDown().maxDepth(3).forEach { file ->
            if (added >= limit) return
            if (file.isFile && file.canRead() && file.length() > 0 &&
                !file.absolutePath.contains("SwitchClone/Backups") &&
                !file.absolutePath.contains("SwiftClone/Backups")
            ) {
                val rel = file.relativeTo(dir).path.replace('\\', '/')
                val key = "${category.id}:${file.absolutePath}"
                if (out.none { it.itemKey == key }) {
                    out += CollectedBackupSourceItem(
                        itemKey = key,
                        category = category,
                        zipEntryPath = "${category.zipPrefix}/$rel",
                        displayName = file.name,
                        sizeBytes = file.length(),
                        lastModifiedMillis = file.lastModified(),
                        openStream = { runCatching { FileInputStream(file) }.getOrNull() }
                    )
                    added++
                }
            }
        }
    }

    private fun queryUriMeta(context: Context, uri: Uri): Pair<String, Long>? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0) ?: "selected_file"
                    val size = c.getLong(1).coerceAtLeast(1L)
                    name to size
                } else null
            }
        }.getOrNull()
    }

    private fun isLikelyVoiceRecording(name: String): Boolean {
        val lower = name.lowercase()
        return lower.contains("rec") || lower.contains("voice") || lower.contains("memo") || lower.contains("call")
    }

    fun computeStreamSha256(stream: InputStream): String = Formatters.sha256(stream)
}
