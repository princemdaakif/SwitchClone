package com.example.data.device

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Telephony
import com.example.data.model.CloneCategorySummary
import com.example.data.model.CloneCategoryType
import com.example.data.model.DeviceFileItem
import com.example.data.model.FileCategoryTab
import com.example.permissions.PermissionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class DeviceDataScanner(private val context: Context) {

    suspend fun scanInstalledApps(): List<DeviceFileItem> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val apps = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        apps.asSequence()
            .filter { app ->
                val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isUpdatedSystem = (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                (!isSystem || isUpdatedSystem) && app.packageName != context.packageName
            }
            .mapNotNull { app ->
                val apkFile = File(app.sourceDir ?: return@mapNotNull null)
                if (!apkFile.exists()) return@mapNotNull null
                val label = pm.getApplicationLabel(app).toString()
                val versionName = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0L)).versionName
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(app.packageName, 0).versionName
                    }
                }.getOrNull() ?: "1.0"

                DeviceFileItem(
                    id = "app_${app.packageName}",
                    name = "$label.apk",
                    pathOrUri = apkFile.absolutePath,
                    sizeBytes = apkFile.length(),
                    mimeType = "application/vnd.android.package-archive",
                    category = FileCategoryTab.APPS,
                    dateModified = apkFile.lastModified(),
                    packageName = app.packageName,
                    versionName = versionName,
                    subtitle = "$label • v$versionName"
                )
            }
            .sortedBy { it.name.lowercase() }
            .toList()
    }

    suspend fun scanMediaFiles(tab: FileCategoryTab): List<DeviceFileItem> = withContext(Dispatchers.IO) {
        if (tab == FileCategoryTab.APPS) return@withContext scanInstalledApps()

        val uri = when (tab) {
            FileCategoryTab.PHOTOS -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            FileCategoryTab.VIDEOS -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            FileCategoryTab.MUSIC -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            FileCategoryTab.FILES -> MediaStore.Files.getContentUri("external")
            FileCategoryTab.APPS -> return@withContext emptyList()
        }

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )

        val selection = if (tab == FileCategoryTab.FILES) {
            "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ? AND ${MediaStore.MediaColumns.SIZE} > 0"
        } else {
            "${MediaStore.MediaColumns.SIZE} > 0"
        }

        val selectionArgs = if (tab == FileCategoryTab.FILES) {
            arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_NONE.toString())
        } else {
            null
        }

        val results = mutableListOf<DeviceFileItem>()
        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)

                while (cursor.moveToNext() && results.size < 500) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "file_$id"
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val mime = cursor.getString(mimeCol) ?: "application/octet-stream"
                    val dateMod = cursor.getLong(dateCol) * 1000L
                    val contentUri = ContentUris.withAppendedId(uri, id)

                    results += DeviceFileItem(
                        id = "${tab.name}_$id",
                        name = name,
                        pathOrUri = contentUri.toString(),
                        sizeBytes = size,
                        mimeType = mime,
                        category = tab,
                        dateModified = dateMod,
                        subtitle = mime.substringAfter('/').uppercase()
                    )
                }
            }
        }
        results
    }

    suspend fun listDirectory(directory: File): List<DeviceFileItem> = withContext(Dispatchers.IO) {
        val children = runCatching { directory.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
        children
            .filter { !it.name.startsWith(".") }
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            .map { file ->
                DeviceFileItem(
                    id = "fs_${file.absolutePath}",
                    name = file.name,
                    pathOrUri = file.absolutePath,
                    sizeBytes = if (file.isDirectory) 0L else file.length(),
                    mimeType = if (file.isDirectory) "inode/directory" else "application/octet-stream",
                    category = FileCategoryTab.FILES,
                    dateModified = file.lastModified(),
                    isDirectory = file.isDirectory,
                    subtitle = if (file.isDirectory) {
                        val count = file.listFiles()?.size ?: 0
                        "$count items"
                    } else {
                        file.extension.uppercase().ifEmpty { "FILE" }
                    }
                )
            }
    }

    fun getRootStorageDirectory(): File = Environment.getExternalStorageDirectory()

    suspend fun scanPhoneCloneCategories(): List<CloneCategorySummary> = withContext(Dispatchers.IO) {
        val contactsCount = queryCount(
            hasPermission = PermissionManager.hasRuntimePermission(context, Manifest.permission.READ_CONTACTS),
            uri = ContactsContract.Contacts.CONTENT_URI
        )
        val smsCount = queryCount(
            hasPermission = PermissionManager.hasRuntimePermission(context, Manifest.permission.READ_SMS),
            uri = Telephony.Sms.CONTENT_URI
        )
        val callLogCount = queryCount(
            hasPermission = PermissionManager.hasRuntimePermission(context, Manifest.permission.READ_CALL_LOG),
            uri = CallLog.Calls.CONTENT_URI
        )

        val photos = scanMediaFiles(FileCategoryTab.PHOTOS)
        val videos = scanMediaFiles(FileCategoryTab.VIDEOS)
        val music = scanMediaFiles(FileCategoryTab.MUSIC)
        val docs = scanMediaFiles(FileCategoryTab.FILES)
        val apps = scanInstalledApps()
        val appDataFiles = scanAccessibleAppDataFiles()

        listOf(
            CloneCategorySummary(
                type = CloneCategoryType.CONTACTS,
                itemCount = contactsCount,
                totalBytes = contactsCount * 1024L,
                isSelected = contactsCount > 0
            ),
            CloneCategorySummary(
                type = CloneCategoryType.SMS,
                itemCount = smsCount,
                totalBytes = smsCount * 512L,
                isSelected = smsCount > 0
            ),
            CloneCategorySummary(
                type = CloneCategoryType.CALL_LOGS,
                itemCount = callLogCount,
                totalBytes = callLogCount * 256L,
                isSelected = callLogCount > 0
            ),
            CloneCategorySummary(
                type = CloneCategoryType.PHOTOS,
                itemCount = photos.size,
                totalBytes = photos.sumOf { it.sizeBytes },
                isSelected = photos.isNotEmpty()
            ),
            CloneCategorySummary(
                type = CloneCategoryType.VIDEOS,
                itemCount = videos.size,
                totalBytes = videos.sumOf { it.sizeBytes },
                isSelected = videos.isNotEmpty()
            ),
            CloneCategorySummary(
                type = CloneCategoryType.MUSIC,
                itemCount = music.size,
                totalBytes = music.sumOf { it.sizeBytes },
                isSelected = music.isNotEmpty()
            ),
            CloneCategorySummary(
                type = CloneCategoryType.DOCUMENTS,
                itemCount = docs.size,
                totalBytes = docs.sumOf { it.sizeBytes },
                isSelected = docs.isNotEmpty()
            ),
            CloneCategorySummary(
                type = CloneCategoryType.APPS,
                itemCount = apps.size,
                totalBytes = apps.sumOf { it.sizeBytes },
                isSelected = apps.isNotEmpty()
            ),
            CloneCategorySummary(
                type = CloneCategoryType.APP_DATA,
                itemCount = appDataFiles.size,
                totalBytes = appDataFiles.sumOf { it.length() },
                isSelected = false
            )
        )
    }

    fun scanAccessibleAppDataFiles(): List<File> {
        val result = mutableListOf<File>()
        val roots = listOf(
            File(Environment.getExternalStorageDirectory(), "Android/media"),
            File(Environment.getExternalStorageDirectory(), "Android/data")
        )
        for (root in roots) {
            if (root.exists() && root.canRead()) {
                runCatching {
                    root.walkTopDown()
                        .maxDepth(4)
                        .filter { it.isFile && it.canRead() }
                        .take(150)
                        .forEach { result += it }
                }
            }
        }
        return result
    }

    private fun queryCount(hasPermission: Boolean, uri: android.net.Uri): Int {
        if (!hasPermission) return 0
        return runCatching {
            context.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { it.count } ?: 0
        }.getOrDefault(0)
    }
}
