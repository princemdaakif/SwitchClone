package com.televault.aakif.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WifiPassword
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.BackupAppEntry
import com.televault.aakif.backup.ExtrasBackupSummary
import com.televault.aakif.backup.PersonalBackupSummary
import com.televault.aakif.ui.components.DriveEmptyState
import com.televault.aakif.ui.components.ShimmerPlaceholderCard
import com.televault.aakif.ui.components.TactileActionButton
import com.televault.aakif.ui.components.TactileCard
import com.televault.aakif.ui.components.TactilePillChip
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters

@Composable
fun LocalAppsBackupTabContent(
    apps: List<BackupAppEntry>,
    searchQuery: String,
    includeSystemApps: Boolean,
    includeDataInBackup: Boolean,
    selectedPackages: Set<String>,
    onSearchChange: (String) -> Unit,
    onToggleSystemApps: () -> Unit,
    onToggleIncludeData: (Boolean) -> Unit,
    onToggleSelectApp: (String) -> Unit,
    onBackupSingle: (BackupAppEntry) -> Unit,
    onRestoreSingle: (String) -> Unit,
    onDeleteSingle: (String) -> Unit,
    isScanning: Boolean = false
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search apps (${apps.size})...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TactilePillChip(
                text = if (includeSystemApps) "User + System" else "User Apps",
                selected = includeSystemApps,
                onClick = onToggleSystemApps
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = includeDataInBackup, onCheckedChange = onToggleIncludeData)
                Text(text = "Include App Data", style = MaterialTheme.typography.labelMedium)
            }
        }

        if (isScanning && apps.isEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(5) { ShimmerPlaceholderCard(heightDp = 96) }
            }
        } else if (apps.isEmpty()) {
            DriveEmptyState(
                title = if (searchQuery.isNotBlank()) "No matching apps" else "No apps scanned yet",
                subtitle = if (searchQuery.isNotBlank()) {
                    "Try clearing your search filter or enabling System Apps."
                } else {
                    "Tap refresh to scan installed applications for APK & data backups."
                },
                icon = Icons.Rounded.Apps
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(apps, key = { it.packageName }) { app ->
                val isSelected = app.packageName in selectedPackages
                TactileCard(
                    onClick = { onToggleSelectApp(app.packageName) },
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    else MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (app.hasBackup) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = "Backed up",
                                            tint = MintSuccess,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "v${app.versionName} • APK ${Formatters.formatBytes(app.apkSizeBytes)}" +
                                        if (app.externalDataBytes > 0) " • Data ${Formatters.formatBytes(app.externalDataBytes)}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (app.hasBackup) {
                                    val tags = buildList {
                                        add("APK")
                                        if (app.hasRootDataBackup) add("Root Data")
                                        if (app.hasExternalDataBackup) add("Shared Data")
                                    }.joinToString(" + ")
                                    Text(
                                        text = "Backed up ($tags) • ${Formatters.formatBytes(app.backupSizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MintSuccess
                                    )
                                }
                            }
                            IconButton(onClick = { onToggleSelectApp(app.packageName) }) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                    contentDescription = "Select app",
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onBackupSingle(app) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (app.hasBackup) "Update" else "Backup")
                            }
                            if (app.hasBackup) {
                                OutlinedButton(
                                    onClick = { onRestoreSingle(app.packageName) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Restore")
                                }
                                IconButton(onClick = { onDeleteSingle(app.packageName) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete backup")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
fun LocalPersonalAndExtrasTabContent(
    accessMode: BackupAccessMode,
    personalSummary: PersonalBackupSummary,
    extrasSummary: ExtrasBackupSummary,
    onBackupAllPersonal: () -> Unit,
    onBackupPersonal: (String) -> Unit,
    onRestorePersonal: (String) -> Unit,
    onBackupWallpaper: () -> Unit,
    onRestoreWallpaper: () -> Unit,
    onBackupWifi: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TactileActionButton(
                text = "Backup All (Contacts, SMS & Call Logs)",
                icon = Icons.Rounded.Backup,
                onClick = onBackupAllPersonal,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            LocalPersonalItemCard(
                title = "Contacts",
                deviceCountLabel = "${personalSummary.contactsDeviceCount} contacts on phone",
                backupStatusLabel = if (personalSummary.contactsBackupExists)
                    "Backed up (${Formatters.formatBytes(personalSummary.contactsBackupBytes)})"
                else "Not backed up yet",
                hasBackup = personalSummary.contactsBackupExists,
                icon = Icons.Rounded.Contacts,
                onBackup = { onBackupPersonal("CONTACTS") },
                onRestore = { onRestorePersonal("CONTACTS") }
            )
        }
        item {
            LocalPersonalItemCard(
                title = "SMS Messages",
                deviceCountLabel = "${personalSummary.smsDeviceCount} messages on phone",
                backupStatusLabel = if (personalSummary.smsBackupExists)
                    "Backed up (${Formatters.formatBytes(personalSummary.smsBackupBytes)})"
                else "Not backed up yet",
                hasBackup = personalSummary.smsBackupExists,
                icon = Icons.Rounded.Sms,
                onBackup = { onBackupPersonal("SMS") },
                onRestore = { onRestorePersonal("SMS") }
            )
        }
        item {
            LocalPersonalItemCard(
                title = "Call Logs",
                deviceCountLabel = "${personalSummary.callLogsDeviceCount} call entries on phone",
                backupStatusLabel = if (personalSummary.callLogsBackupExists)
                    "Backed up (${Formatters.formatBytes(personalSummary.callLogsBackupBytes)})"
                else "Not backed up yet",
                hasBackup = personalSummary.callLogsBackupExists,
                icon = Icons.Rounded.Call,
                onBackup = { onBackupPersonal("CALL_LOGS") },
                onRestore = { onRestorePersonal("CALL_LOGS") }
            )
        }
        item {
            LocalPersonalItemCard(
                title = "Wallpaper",
                deviceCountLabel = "Works on Root & Non-Root devices",
                backupStatusLabel = if (extrasSummary.wallpaperBackupExists)
                    "Saved (${Formatters.formatBytes(extrasSummary.wallpaperBackupBytes)})"
                else "No wallpaper backup saved",
                hasBackup = extrasSummary.wallpaperBackupExists,
                icon = Icons.Rounded.Wallpaper,
                onBackup = onBackupWallpaper,
                onRestore = onRestoreWallpaper
            )
        }
        item {
            TactileCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.WifiPassword, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Saved Wi-Fi Networks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = when (accessMode) {
                                    BackupAccessMode.ROOT -> "Root ready: exports WifiConfigStore.xml"
                                    BackupAccessMode.SHIZUKU -> "Shizuku/ADB active: attempts privileged Wi-Fi config export"
                                    BackupAccessMode.STANDARD_NON_ROOT -> "Requires Root or Shizuku/ADB for system Wi-Fi password store"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    TactileActionButton(
                        text = "Backup Wi-Fi Configs",
                        isPrimary = accessMode != BackupAccessMode.STANDARD_NON_ROOT,
                        onClick = onBackupWifi,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalPersonalItemCard(
    title: String,
    deviceCountLabel: String,
    backupStatusLabel: String,
    hasBackup: Boolean,
    icon: ImageVector,
    onBackup: () -> Unit,
    onRestore: () -> Unit
) {
    TactileCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(deviceCountLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = backupStatusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasBackup) MintSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TactileActionButton(text = "Backup", onClick = onBackup, modifier = Modifier.weight(1f))
                TactileActionButton(
                    text = "Restore",
                    isPrimary = false,
                    enabled = hasBackup,
                    onClick = onRestore,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
