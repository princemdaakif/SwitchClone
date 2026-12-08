package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.backup.CloudBackupCategory
import com.example.backup.CloudBackupManifest
import com.example.backup.RestoreReportSummary
import com.example.backup.TelegramLinkStartResponse
import com.example.permissions.PermissionManager
import com.example.ui.components.TactileActionButton
import com.example.ui.components.TactilePillChip
import com.example.ui.theme.AmberBadge
import com.example.ui.theme.MintSuccess
import com.example.util.Formatters

@Composable
fun TelegramConnectDialog(
    initialBackendUrl: String,
    activeLinkSession: TelegramLinkStartResponse?,
    onStartLinking: (String) -> Unit,
    onCancelLinking: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var backendUrl by remember(initialBackendUrl) {
        mutableStateOf(initialBackendUrl.ifBlank { "https://" })
    }

    AlertDialog(
        onDismissRequest = {
            onCancelLinking()
            onDismiss()
        },
        title = {
            Text("Connect Telegram Cloud", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Backups are encrypted locally (AES-256-GCM) before upload. Your Telegram bot token stays on your relay server — never inside the APK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = backendUrl,
                    onValueChange = { backendUrl = it },
                    label = { Text("HTTPS Relay Backend URL") },
                    placeholder = { Text("https://relay.yourdomain.com") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("telegram_backend_url_input")
                )

                if (activeLinkSession != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Waiting for @${activeLinkSession.botUsername}...",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "Link Code: ${activeLinkSession.linkCode}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(activeLinkSession.deepLinkUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Telegram Bot")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeLinkSession == null) {
                TactileActionButton(
                    text = "Generate Link",
                    onClick = { onStartLinking(backendUrl) },
                    modifier = Modifier.testTag("telegram_start_link_button")
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onCancelLinking()
                    onDismiss()
                }
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
fun BackupPasswordPromptDialog(
    title: String,
    subtitle: String,
    showScheduleStoreOption: Boolean,
    confirmLabel: String,
    onConfirm: (password: String, storeForSchedule: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var storeInKeystore by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Encryption Password (min 6 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloud_backup_password_input")
                )
                if (showScheduleStoreOption) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable unattended scheduled sync", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "Wraps key inside Android KeyStore locally (never sent to Telegram)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = storeInKeystore, onCheckedChange = { storeInKeystore = it })
                    }
                }
            }
        },
        confirmButton = {
            TactileActionButton(
                text = confirmLabel,
                enabled = password.length >= 6,
                onClick = { onConfirm(password, storeInKeystore) },
                modifier = Modifier.testTag("cloud_password_confirm_button")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SmartRestorePickerDialog(
    manifest: CloudBackupManifest,
    onRestore: (selectedCategories: Set<CloudBackupCategory>, specificFiles: Set<String>?) -> Unit,
    onDismiss: () -> Unit
) {
    val includedCats = remember(manifest) {
        CloudBackupCategory.entries.filter { it.id in manifest.categoriesIncluded }.toSet()
    }
    var selectedCats by remember(manifest) { mutableStateOf(includedCats) }
    var fileMode by remember { mutableStateOf(false) }
    var fileQuery by remember { mutableStateOf("") }
    var selectedEntries by remember(manifest) { mutableStateOf<Set<String>>(emptySet()) }

    val visibleEntries = remember(manifest, fileQuery) {
        if (fileQuery.isBlank()) manifest.entries
        else manifest.entries.filter { it.displayName.contains(fileQuery, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Smart Restore", fontWeight = FontWeight.Bold)
                Text(
                    "${manifest.deviceModel} • ${Formatters.formatTimestamp(manifest.createdAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TactilePillChip(
                        text = "Categories (${selectedCats.size})",
                        selected = !fileMode,
                        onClick = { fileMode = false }
                    )
                    TactilePillChip(
                        text = "Individual Files (${manifest.entries.size})",
                        selected = fileMode,
                        onClick = { fileMode = true }
                    )
                }

                if (fileMode) {
                    OutlinedTextField(
                        value = fileQuery,
                        onValueChange = { fileQuery = it },
                        placeholder = { Text("Search backup files...") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(visibleEntries, key = { "${it.zipEntryPath}_${it.displayName}" }) { entry ->
                            val checked = entry.zipEntryPath in selectedEntries
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedEntries = if (checked) selectedEntries - entry.zipEntryPath
                                        else selectedEntries + entry.zipEntryPath
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.displayName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(Formatters.formatBytes(entry.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { selectedCats = includedCats }) { Text("Select All Supported") }
                        TextButton(onClick = { selectedCats = emptySet() }) { Text("Clear") }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(includedCats.toList(), key = { it.id }) { cat ->
                            val checked = cat in selectedCats
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedCats = if (checked) selectedCats - cat else selectedCats + cat
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(cat.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TactileActionButton(
                text = if (fileMode) "Restore Files (${selectedEntries.size})" else "Restore (${selectedCats.size})",
                enabled = if (fileMode) selectedEntries.isNotEmpty() else selectedCats.isNotEmpty(),
                onClick = {
                    onRestore(
                        if (fileMode) includedCats else selectedCats,
                        if (fileMode) selectedEntries else null
                    )
                },
                modifier = Modifier.testTag("smart_restore_execute_button")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RestoreReportDialog(
    report: RestoreReportSummary,
    onInstallApk: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Security, contentDescription = null, tint = MintSuccess) },
        title = { Text("Restore Verification Report", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    ReportBadgeRow(
                        icon = Icons.Rounded.CheckCircle,
                        tint = MintSuccess,
                        label = "Restored (${report.restoredItems.size})"
                    )
                    report.restoredItems.take(8).forEach {
                        Text("• $it", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (report.skippedPermissions.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        ReportBadgeRow(
                            icon = Icons.Rounded.WarningAmber,
                            tint = AmberBadge,
                            label = "Missing Permissions (${report.skippedPermissions.size})"
                        )
                        report.skippedPermissions.forEach {
                            Text("• $it", style = MaterialTheme.typography.bodySmall)
                        }
                        if (!PermissionManager.isWriteSettingsGranted(context)) {
                            TextButton(onClick = {
                                runCatching { context.startActivity(PermissionManager.buildWriteSettingsIntent(context)) }
                            }) {
                                Text("Grant Modify System Settings")
                            }
                        }
                    }
                }
                if (report.partialItems.isNotEmpty()) {
                    item {
                        ReportBadgeRow(
                            icon = Icons.Rounded.WarningAmber,
                            tint = MaterialTheme.colorScheme.primary,
                            label = "OS Restrictions & Partial (${report.partialItems.size})"
                        )
                        report.partialItems.forEach {
                            Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (report.failedItems.isNotEmpty()) {
                    item {
                        ReportBadgeRow(
                            icon = Icons.Rounded.ErrorOutline,
                            tint = MaterialTheme.colorScheme.error,
                            label = "Failed (${report.failedItems.size})"
                        )
                        report.failedItems.forEach {
                            Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                if (report.pendingApkPaths.isNotEmpty()) {
                    item {
                        Text("Install Restored APKs", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    items(report.pendingApkPaths.take(15)) { apkPath ->
                        OutlinedButton(
                            onClick = { onInstallApk(apkPath) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(apkPath.substringAfterLast('/'))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TactileActionButton(text = "Done", onClick = onDismiss)
        }
    )
}

@Composable
private fun ReportBadgeRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    label: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = tint)
    }
}

@Composable
fun BackupPartsInspectorDialog(
    backupId: String,
    originalFileName: String,
    backupMode: String,
    totalBytes: Long,
    plainSha256: String,
    parts: List<com.example.backup.CloudPartDescriptor>,
    onOneTapRestore: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Inspect Split Parts (${parts.size})", fontWeight = FontWeight.Bold)
                Text(
                    "$backupId • ${originalFileName.ifBlank { "$backupId.zip" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Type: $backupMode • Total Size: ${Formatters.formatBytes(totalBytes)}",
                    style = MaterialTheme.typography.labelMedium
                )
                if (plainSha256.isNotBlank()) {
                    Text(
                        "Whole-File SHA-256: ${plainSha256.take(16)}...${plainSha256.takeLast(8)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(parts.sortedBy { it.partIndex }, key = { it.partIndex }) { part ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Part ${part.partIndex.toString().padStart(3, '0')}/${part.totalParts.toString().padStart(3, '0')} • ${part.fileName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        part.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MintSuccess,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    "Size: ${Formatters.formatBytes(part.encryptedSizeBytes)} • FILE_ID: ${part.fileId} • Msg #${part.telegramMessageId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "CHECKSUM: ${part.encryptedSha256.take(20)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TactileActionButton(
                text = "Restore Complete Backup",
                onClick = onOneTapRestore,
                modifier = Modifier.testTag("inspector_restore_complete_button")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

