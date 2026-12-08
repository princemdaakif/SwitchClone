package com.example.backup

import android.app.WallpaperManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Environment
import com.example.data.clone.CloneDataHelpers
import com.example.data.model.DeviceFileItem
import com.example.data.model.FileCategoryTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

enum class BackupAccessMode(val label: String, val badge: String) {
    ROOT("Root Mode (Full App + Private Data)", "ROOT"),
    SHIZUKU("Shizuku / ADB Mode", "SHIZUKU"),
    STANDARD_NON_ROOT("Non-Root Mode (APK + Media + Shared Data)", "NON-ROOT")
}

@Serializable
data class AppBackupMetadata(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val backedUpAtMillis: Long,
    val apkFiles: List<String>,
    val hasRootData: Boolean,
    val hasExternalData: Boolean,
    val totalBackupBytes: Long
)

data class BackupAppEntry(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val isSystemApp: Boolean,
    val apkPaths: List<String>,
    val apkSizeBytes: Long,
    val externalDataBytes: Long,
    val hasBackup: Boolean,
    val hasRootDataBackup: Boolean,
    val hasExternalDataBackup: Boolean,
    val backupSizeBytes: Long,
    val lastBackupMillis: Long?
)

data class PersonalBackupSummary(
    val contactsDeviceCount: Int = 0,
    val contactsBackupExists: Boolean = false,
    val contactsBackupBytes: Long = 0L,
    val contactsBackupTime: Long? = null,
    val smsDeviceCount: Int = 0,
    val smsBackupExists: Boolean = false,
    val smsBackupBytes: Long = 0L,
    val smsBackupTime: Long? = null,
    val callLogsDeviceCount: Int = 0,
    val callLogsBackupExists: Boolean = false,
    val callLogsBackupBytes: Long = 0L,
    val callLogsBackupTime: Long? = null
)

data class ExtrasBackupSummary(
    val wallpaperBackupExists: Boolean = false,
    val wallpaperBackupBytes: Long = 0L,
    val wallpaperBackupTime: Long? = null,
    val wifiBackupExists: Boolean = false,
    val wifiBackupBytes: Long = 0L,
    val wifiBackupTime: Long? = null
)

object BackupEngine {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun getBackupRootDir(context: Context): File {
        val publicDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "SwitchClone/Backups"
        )
        return runCatching {
            if (!publicDir.exists()) publicDir.mkdirs()
            if (publicDir.canWrite()) publicDir else File(context.getExternalFilesDir(null), "Backups").apply { mkdirs() }
        }.getOrElse {
            File(context.filesDir, "Backups").apply { mkdirs() }
        }
    }

    private fun getAppsBackupDir(context: Context): File =
        File(getBackupRootDir(context), "Apps").apply { mkdirs() }

    private fun getPersonalBackupDir(context: Context): File =
        File(getBackupRootDir(context), "Personal").apply { mkdirs() }

    private fun getWallpaperBackupFile(context: Context): File =
        File(File(getBackupRootDir(context), "Wallpaper").apply { mkdirs() }, "wallpaper_backup.png")

    private fun getWifiBackupFile(context: Context): File =
        File(File(getBackupRootDir(context), "Wifi").apply { mkdirs() }, "WifiConfigStore.xml")

    suspend fun detectAccessMode(context: Context): BackupAccessMode = withContext(Dispatchers.IO) {
        if (checkRootAvailable()) {
            return@withContext BackupAccessMode.ROOT
        }
        val hasShizuku = runCatching {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        }.getOrDefault(false)
        if (hasShizuku) BackupAccessMode.SHIZUKU else BackupAccessMode.STANDARD_NON_ROOT
    }

    fun checkRootAvailable(): Boolean {
        return runCatching {
            val process = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val finished = process.waitFor(2, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return false
            }
            val output = process.inputStream.bufferedReader().readText()
            process.exitValue() == 0 && output.contains("uid=0")
        }.getOrDefault(false)
    }

    private fun runSuCommand(command: String, timeoutSec: Long = 90L): Pair<Boolean, String> {
        return runCatching {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val done = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!done) {
                process.destroyForcibly()
                return false to "Root command timed out"
            }
            val output = process.inputStream.bufferedReader().readText().trim()
            (process.exitValue() == 0) to output
        }.getOrElse { false to (it.message ?: "Root execution error") }
    }

    suspend fun scanInstalledApps(
        context: Context,
        includeSystemApps: Boolean
    ): List<BackupAppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val appsRoot = getAppsBackupDir(context)
        val packages = pm.getInstalledPackages(PackageManager.GET_META_DATA)
        val extStorage = Environment.getExternalStorageDirectory()

        packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            if (pkgInfo.packageName == context.packageName) return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (!includeSystemApps && isSystem) return@mapNotNull null

            val apkPaths = buildList {
                appInfo.sourceDir?.let { add(it) }
                appInfo.splitSourceDirs?.forEach { add(it) }
            }.distinct()
            if (apkPaths.isEmpty()) return@mapNotNull null

            val apkSize = apkPaths.sumOf { p -> runCatching { File(p).length() }.getOrDefault(0L) }
            val extDataDir = File(extStorage, "Android/data/${pkgInfo.packageName}")
            val extObbDir = File(extStorage, "Android/obb/${pkgInfo.packageName}")
            val extBytes = dirSizeLimited(extDataDir, maxFiles = 200) + dirSizeLimited(extObbDir, maxFiles = 50)

            val appBackupDir = File(appsRoot, pkgInfo.packageName)
            val metaFile = File(appBackupDir, "backup_meta.json")
            val meta = if (metaFile.exists()) {
                runCatching { json.decodeFromString<AppBackupMetadata>(metaFile.readText()) }.getOrNull()
            } else null

            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }

            BackupAppEntry(
                packageName = pkgInfo.packageName,
                appName = appInfo.loadLabel(pm).toString(),
                versionName = pkgInfo.versionName ?: "1.0",
                versionCode = versionCode,
                isSystemApp = isSystem,
                apkPaths = apkPaths,
                apkSizeBytes = apkSize,
                externalDataBytes = extBytes,
                hasBackup = meta != null || File(appBackupDir, "base.apk").exists(),
                hasRootDataBackup = meta?.hasRootData == true || File(appBackupDir, "data.tar.gz").exists(),
                hasExternalDataBackup = meta?.hasExternalData == true || File(appBackupDir, "external_data").exists(),
                backupSizeBytes = meta?.totalBackupBytes ?: dirSizeLimited(appBackupDir, maxFiles = 400),
                lastBackupMillis = meta?.backedUpAtMillis
            )
        }.sortedWith(compareByDescending<BackupAppEntry> { it.hasBackup }.thenBy { it.appName.lowercase() })
    }

    suspend fun backupApp(
        context: Context,
        app: BackupAppEntry,
        accessMode: BackupAccessMode,
        includeAppData: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appDir = File(getAppsBackupDir(context), app.packageName).apply { mkdirs() }
            val copiedApks = mutableListOf<String>()

            app.apkPaths.forEachIndexed { index, srcPath ->
                val srcFile = File(srcPath)
                if (srcFile.exists() && srcFile.canRead()) {
                    val outName = if (index == 0) "base.apk" else "split_${index}_${srcFile.name}"
                    srcFile.copyTo(File(appDir, outName), overwrite = true)
                    copiedApks += outName
                }
            }

            if (copiedApks.isEmpty()) {
                error("Could not read APK for ${app.appName}")
            }

            var hasExternalData = false
            var hasRootData = false

            if (includeAppData) {
                // Non-root accessible external Android/data & obb backup
                val extStorage = Environment.getExternalStorageDirectory()
                val extOut = File(appDir, "external_data")
                listOf(
                    "data" to File(extStorage, "Android/data/${app.packageName}"),
                    "obb" to File(extStorage, "Android/obb/${app.packageName}")
                ).forEach { (sub, srcDir) ->
                    if (srcDir.exists() && srcDir.canRead()) {
                        val copied = copyDirectorySafe(srcDir, File(extOut, sub), maxBytes = 250L * 1024 * 1024)
                        if (copied > 0) hasExternalData = true
                    }
                }

                // Root private /data/user/0/<pkg> backup
                if (accessMode == BackupAccessMode.ROOT) {
                    val tarFile = File(appDir, "data.tar.gz")
                    val cmd = "if [ -d /data/user/0/${app.packageName} ]; then " +
                        "tar -czf '${tarFile.absolutePath}' --exclude='cache/*' --exclude='code_cache/*' " +
                        "-C /data/user/0 '${app.packageName}' && chmod 644 '${tarFile.absolutePath}'; fi"
                    val (ok, _) = runSuCommand(cmd)
                    if (ok && tarFile.exists() && tarFile.length() > 0) {
                        hasRootData = true
                    }
                }
            }

            val totalBytes = dirSizeLimited(appDir, maxFiles = 1000)
            val meta = AppBackupMetadata(
                packageName = app.packageName,
                appName = app.appName,
                versionName = app.versionName,
                versionCode = app.versionCode,
                backedUpAtMillis = System.currentTimeMillis(),
                apkFiles = copiedApks,
                hasRootData = hasRootData,
                hasExternalData = hasExternalData,
                totalBackupBytes = totalBytes
            )
            File(appDir, "backup_meta.json").writeText(json.encodeToString(meta))

            buildString {
                append("Backed up ${app.appName}")
                if (hasRootData) append(" (APK + Root Private Data)")
                else if (hasExternalData) append(" (APK + Shared Data)")
                else append(" (APK)")
            }
        }
    }

    suspend fun restoreApp(
        context: Context,
        packageName: String,
        accessMode: BackupAccessMode
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appDir = File(getAppsBackupDir(context), packageName)
            if (!appDir.exists()) error("No backup found for $packageName")

            val apkFiles = appDir.listFiles()?.filter { it.extension.equals("apk", ignoreCase = true) }
                ?.sortedBy { if (it.name == "base.apk") "" else it.name }
                .orEmpty()
            if (apkFiles.isEmpty()) error("Backup APK files missing")

            // Restore accessible external data (works in both Root & Non-Root when granted)
            val extOut = File(appDir, "external_data")
            var restoredExternal = false
            if (extOut.exists()) {
                val extStorage = Environment.getExternalStorageDirectory()
                val dataSrc = File(extOut, "data")
                val obbSrc = File(extOut, "obb")
                if (dataSrc.exists()) {
                    copyDirectorySafe(dataSrc, File(extStorage, "Android/data/$packageName"), maxBytes = 250L * 1024 * 1024)
                    restoredExternal = true
                }
                if (obbSrc.exists()) {
                    copyDirectorySafe(obbSrc, File(extStorage, "Android/obb/$packageName"), maxBytes = 250L * 1024 * 1024)
                    restoredExternal = true
                }
            }

            if (accessMode == BackupAccessMode.ROOT) {
                val installCmd = if (apkFiles.size == 1) {
                    "pm install -r '${apkFiles.first().absolutePath}'"
                } else {
                    val paths = apkFiles.joinToString(" ") { "'${it.absolutePath}'" }
                    "pm install -r $paths"
                }
                val (installed, err) = runSuCommand(installCmd, timeoutSec = 120L)
                if (!installed) error("Root APK install failed: $err")

                val dataTar = File(appDir, "data.tar.gz")
                var restoredRootData = false
                if (dataTar.exists()) {
                    val dataCmd = "am force-stop '$packageName'; " +
                        "UID=\$(stat -c %u /data/user/0/$packageName 2>/dev/null); " +
                        "tar -xzf '${dataTar.absolutePath}' -C /data/user/0 && " +
                        "if [ -n \"\$UID\" ]; then chown -R \$UID:\$UID /data/user/0/$packageName; fi && " +
                        "restorecon -R /data/user/0/$packageName 2>/dev/null || true"
                    val (dataOk, _) = runSuCommand(dataCmd, timeoutSec = 120L)
                    restoredRootData = dataOk
                }
                if (restoredRootData) "Restored $packageName + private app data (Root)"
                else "Installed $packageName silently (Root)"
            } else {
                val baseApk = File(appDir, "base.apk").takeIf { it.exists() } ?: apkFiles.first()
                val launched = CloneDataHelpers.launchApkInstaller(context, baseApk)
                if (!launched) {
                    error("Enable 'Install Unknown Apps' in Permissions to install APKs.")
                }
                if (restoredExternal) "Opened installer for $packageName & restored shared data"
                else "Opened installer for $packageName"
            }
        }
    }

    suspend fun deleteAppBackup(context: Context, packageName: String) = withContext(Dispatchers.IO) {
        File(getAppsBackupDir(context), packageName).deleteRecursively()
    }

    suspend fun scanPersonalSummary(context: Context): PersonalBackupSummary = withContext(Dispatchers.IO) {
        val personalDir = getPersonalBackupDir(context)
        val contactsFile = File(personalDir, "contacts_backup.json")
        val smsFile = File(personalDir, "sms_backup.json")
        val callsFile = File(personalDir, "call_logs_backup.json")

        val tempDir = File(context.cacheDir, "count_probe").apply { mkdirs() }
        val contactsCount = CloneDataHelpers.exportContactsToJson(context, File(tempDir, "c.json"))
        val smsCount = CloneDataHelpers.exportSmsToJson(context, File(tempDir, "s.json"))
        val callsCount = CloneDataHelpers.exportCallLogsToJson(context, File(tempDir, "l.json"))
        tempDir.deleteRecursively()

        PersonalBackupSummary(
            contactsDeviceCount = contactsCount,
            contactsBackupExists = contactsFile.exists() && contactsFile.length() > 2,
            contactsBackupBytes = contactsFile.takeIf { it.exists() }?.length() ?: 0L,
            contactsBackupTime = contactsFile.takeIf { it.exists() }?.lastModified(),
            smsDeviceCount = smsCount,
            smsBackupExists = smsFile.exists() && smsFile.length() > 2,
            smsBackupBytes = smsFile.takeIf { it.exists() }?.length() ?: 0L,
            smsBackupTime = smsFile.takeIf { it.exists() }?.lastModified(),
            callLogsDeviceCount = callsCount,
            callLogsBackupExists = callsFile.exists() && callsFile.length() > 2,
            callLogsBackupBytes = callsFile.takeIf { it.exists() }?.length() ?: 0L,
            callLogsBackupTime = callsFile.takeIf { it.exists() }?.lastModified()
        )
    }

    suspend fun backupPersonalCategory(context: Context, kind: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = getPersonalBackupDir(context)
            when (kind) {
                "CONTACTS" -> {
                    val count = CloneDataHelpers.exportContactsToJson(context, File(dir, "contacts_backup.json"))
                    "Backed up $count contact(s)"
                }
                "SMS" -> {
                    val count = CloneDataHelpers.exportSmsToJson(context, File(dir, "sms_backup.json"))
                    "Backed up $count SMS message(s)"
                }
                "CALL_LOGS" -> {
                    val count = CloneDataHelpers.exportCallLogsToJson(context, File(dir, "call_logs_backup.json"))
                    "Backed up $count call log(s)"
                }
                else -> error("Unknown category")
            }
        }
    }

    suspend fun restorePersonalCategory(
        context: Context,
        kind: String,
        accessMode: BackupAccessMode
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = getPersonalBackupDir(context)
            when (kind) {
                "CONTACTS" -> {
                    val f = File(dir, "contacts_backup.json")
                    if (!f.exists()) error("No contacts backup found")
                    val n = CloneDataHelpers.importContactsFromJson(context, f)
                    "Restored $n contact(s)"
                }
                "CALL_LOGS" -> {
                    val f = File(dir, "call_logs_backup.json")
                    if (!f.exists()) error("No call log backup found")
                    val n = CloneDataHelpers.importCallLogsFromJson(context, f)
                    "Restored $n call log(s)"
                }
                "SMS" -> {
                    val f = File(dir, "sms_backup.json")
                    if (!f.exists()) error("No SMS backup found")
                    if (accessMode == BackupAccessMode.ROOT) {
                        val (ok, _) = runSuCommand("cmd role add-role-holder android.app.role.SMS ${context.packageName} 2>/dev/null || true")
                        if (ok) "SMS backup ready (${f.length()} bytes). Use Phone Clone or default SMS role to import."
                        else "SMS JSON backup ready at ${f.absolutePath}"
                    } else {
                        "Android requires default SMS app permission for direct SMS writes; backup JSON preserved at ${f.name}"
                    }
                }
                else -> error("Unknown category")
            }
        }
    }

    suspend fun scanExtrasSummary(context: Context): ExtrasBackupSummary = withContext(Dispatchers.IO) {
        val wpFile = getWallpaperBackupFile(context)
        val wifiFile = getWifiBackupFile(context)
        ExtrasBackupSummary(
            wallpaperBackupExists = wpFile.exists() && wpFile.length() > 0,
            wallpaperBackupBytes = wpFile.takeIf { it.exists() }?.length() ?: 0L,
            wallpaperBackupTime = wpFile.takeIf { it.exists() }?.lastModified(),
            wifiBackupExists = wifiFile.exists() && wifiFile.length() > 0,
            wifiBackupBytes = wifiFile.takeIf { it.exists() }?.length() ?: 0L,
            wifiBackupTime = wifiFile.takeIf { it.exists() }?.lastModified()
        )
    }

    suspend fun backupWallpaper(context: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            val drawable = wm.drawable ?: error("Could not read current wallpaper")
            val bitmap = drawableToBitmap(drawable)
            val outFile = getWallpaperBackupFile(context)
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            "Wallpaper saved (${outFile.length() / 1024} KB)"
        }
    }

    suspend fun restoreWallpaper(context: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val inFile = getWallpaperBackupFile(context)
            if (!inFile.exists()) error("No wallpaper backup found")
            val bitmap = BitmapFactory.decodeFile(inFile.absolutePath) ?: error("Invalid wallpaper image")
            WallpaperManager.getInstance(context).setBitmap(bitmap)
            "Wallpaper restored successfully"
        }
    }

    suspend fun backupWifiConfigs(context: Context, accessMode: BackupAccessMode): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (accessMode != BackupAccessMode.ROOT) {
                error("Backing up saved Wi-Fi passwords requires Root access")
            }
            val outFile = getWifiBackupFile(context)
            val cmd = "SRC=/data/misc/apexdata/com.android.wifi/WifiConfigStore.xml; " +
                "if [ ! -f \"\$SRC\" ]; then SRC=/data/misc/wifi/WifiConfigStore.xml; fi; " +
                "if [ -f \"\$SRC\" ]; then cp \"\$SRC\" '${outFile.absolutePath}' && chmod 644 '${outFile.absolutePath}'; else exit 1; fi"
            val (ok, _) = runSuCommand(cmd)
            if (!ok || !outFile.exists()) error("Could not locate WifiConfigStore.xml")
            "Saved Wi-Fi networks backed up"
        }
    }

    suspend fun collectShareableBackupItems(context: Context): List<DeviceFileItem> = withContext(Dispatchers.IO) {
        val root = getBackupRootDir(context)
        val result = mutableListOf<DeviceFileItem>()
        root.walkTopDown()
            .filter { it.isFile && it.length() > 0 }
            .take(500)
            .forEach { file ->
                val isApk = file.extension.equals("apk", ignoreCase = true)
                result += DeviceFileItem(
                    id = "backup_${file.absolutePath}",
                    name = file.name,
                    pathOrUri = file.absolutePath,
                    sizeBytes = file.length(),
                    mimeType = if (isApk) "application/vnd.android.package-archive" else "application/octet-stream",
                    category = if (isApk) FileCategoryTab.APPS else FileCategoryTab.FILES,
                    dateModified = file.lastModified(),
                    subtitle = file.parentFile?.name ?: "Backup"
                )
            }
        result
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = drawable.intrinsicWidth.coerceAtLeast(1080)
        val height = drawable.intrinsicHeight.coerceAtLeast(1920)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun dirSizeLimited(dir: File, maxFiles: Int): Long {
        if (!dir.exists() || !dir.canRead()) return 0L
        var count = 0
        var sum = 0L
        dir.walkTopDown().forEach { f ->
            if (count >= maxFiles) return sum
            if (f.isFile) {
                sum += f.length()
                count++
            }
        }
        return sum
    }

    private fun copyDirectorySafe(srcDir: File, dstDir: File, maxBytes: Long): Long {
        if (!srcDir.exists() || !srcDir.canRead()) return 0L
        var total = 0L
        srcDir.walkTopDown().forEach { src ->
            val rel = src.relativeTo(srcDir).path
            val dst = File(dstDir, rel)
            if (src.isDirectory) {
                dst.mkdirs()
            } else if (src.isFile && src.canRead()) {
                if (total + src.length() > maxBytes) return total
                runCatching {
                    dst.parentFile?.mkdirs()
                    src.copyTo(dst, overwrite = true)
                    total += src.length()
                }
            }
        }
        return total
    }
}
