package com.televault.aakif.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupManifest
import com.televault.aakif.backup.RestoreReportSummary
import com.televault.aakif.backup.SavedMessagesLibraryCategory
import com.televault.aakif.backup.TelegramMtprotoAuthStage
import com.televault.aakif.backup.TelegramMtprotoAuthUiState
import com.televault.aakif.permissions.PermissionManager
import com.televault.aakif.ui.components.TactileActionButton
import com.televault.aakif.ui.components.TactilePillChip
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters

@Composable
fun TelegramConnectDialog(
    initialBackendUrl: String,
    authState: TelegramMtprotoAuthUiState,
    onSendCode: (backendUrl: String, phoneNumber: String, apiId: String, apiHash: String) -> Unit,
    onVerifyOtp: (otpCode: String) -> Unit,
    onVerify2fa: (password2fa: String) -> Unit,
    onResetFlow: () -> Unit,
    onDismiss: () -> Unit
) {
    var phoneNumber by remember { mutableStateOf("+") }

    // Transient in-memory UI state for OTP & 2FA password — immediately cleared after submission
    var otpCode by remember { mutableStateOf("") }
    var twoFactorPassword by remember { mutableStateOf("") }

    LaunchedEffect(authState.stage) {
        if (authState.stage == TelegramMtprotoAuthStage.AUTHENTICATED) {
            otpCode = ""
            twoFactorPassword = ""
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = {
            otpCode = ""
            twoFactorPassword = ""
            onDismiss()
        },
        icon = {
            Icon(
                imageVector = when (authState.stage) {
                    TelegramMtprotoAuthStage.OTP_ENTRY,
                    TelegramMtprotoAuthStage.VERIFYING_OTP -> Icons.Rounded.Sms
                    TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY,
                    TelegramMtprotoAuthStage.VERIFYING_2FA -> Icons.Rounded.Key
                    else -> Icons.Rounded.PhoneAndroid
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Column {
                Text(
                    text = when (authState.stage) {
                        TelegramMtprotoAuthStage.OTP_ENTRY,
                        TelegramMtprotoAuthStage.VERIFYING_OTP -> "Enter Telegram Login Code"
                        TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY,
                        TelegramMtprotoAuthStage.VERIFYING_2FA -> "Two-Step Verification (2FA)"
                        else -> "Direct Telegram Login"
                    },
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Personal Saved Messages Cloud Storage",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Sign in directly with your Telegram phone number. Your encrypted backups are stored privately in your personal Saved Messages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val isDialogBusy = authState.stage == TelegramMtprotoAuthStage.SENDING_CODE ||
                    authState.stage == TelegramMtprotoAuthStage.VERIFYING_OTP ||
                    authState.stage == TelegramMtprotoAuthStage.VERIFYING_2FA

                if (!authState.errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = authState.errorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            if (!isDialogBusy && authState.stage == TelegramMtprotoAuthStage.PHONE_ENTRY) {
                                TextButton(
                                    onClick = {
                                        onSendCode(
                                            com.televault.aakif.backup.DirectTelegramMtprotoManager.DIRECT_MODE_MARKER,
                                            phoneNumber,
                                            "",
                                            ""
                                        )
                                    }
                                ) {
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                when (authState.stage) {
                    TelegramMtprotoAuthStage.PHONE_ENTRY,
                    TelegramMtprotoAuthStage.SENDING_CODE -> {
                        OutlinedTextField(
                            value = phoneNumber,
                            onValueChange = { phoneNumber = it },
                            label = { Text("Telegram Phone Number (+CountryCode)") },
                            placeholder = { Text("+919876543210") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            enabled = authState.stage != TelegramMtprotoAuthStage.SENDING_CODE,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("telegram_phone_number_input")
                        )

                        if (authState.stage == TelegramMtprotoAuthStage.SENDING_CODE) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        authState.progressMessage.ifBlank { "Connecting to Telegram..." },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }

                    TelegramMtprotoAuthStage.OTP_ENTRY,
                    TelegramMtprotoAuthStage.VERIFYING_OTP -> {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Code sent to ${authState.phoneMasked}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Delivery: ${authState.codeDeliveryType}. Enter the 5-digit code from Telegram or SMS.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { input -> otpCode = input.filter { it.isDigit() }.take(8) },
                            label = { Text("Telegram OTP Code (never stored)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("telegram_otp_code_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                otpCode = ""
                                onResetFlow()
                            }) {
                                Text("Change Phone Number")
                            }
                            if (authState.stage == TelegramMtprotoAuthStage.VERIFYING_OTP) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        authState.progressMessage.ifBlank { "Signing in & syncing vault..." },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        if (authState.stage == TelegramMtprotoAuthStage.VERIFYING_OTP) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }

                    TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY,
                    TelegramMtprotoAuthStage.VERIFYING_2FA -> {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Two-Step Verification Enabled",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                if (authState.passwordHint.isNotBlank()) {
                                    Text(
                                        text = "Hint: ${authState.passwordHint}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = twoFactorPassword,
                            onValueChange = { twoFactorPassword = it },
                            label = { Text("Telegram 2FA Cloud Password (never stored)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("telegram_2fa_password_input")
                        )

                        if (authState.stage == TelegramMtprotoAuthStage.VERIFYING_2FA) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        authState.progressMessage.ifBlank { "Signing in & syncing vault..." },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }

                    TelegramMtprotoAuthStage.AUTHENTICATED -> {
                        Text(
                            text = "Connected to Telegram Saved Messages!",
                            style = MaterialTheme.typography.titleSmall,
                            color = MintSuccess,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (authState.stage) {
                TelegramMtprotoAuthStage.PHONE_ENTRY,
                TelegramMtprotoAuthStage.SENDING_CODE -> {
                    TactileActionButton(
                        text = "Send OTP Code",
                        enabled = authState.stage != TelegramMtprotoAuthStage.SENDING_CODE &&
                            phoneNumber.filter { it.isDigit() }.length >= 7,
                        onClick = {
                            onSendCode(
                                com.televault.aakif.backup.DirectTelegramMtprotoManager.DIRECT_MODE_MARKER,
                                phoneNumber,
                                "",
                                ""
                            )
                        },
                        modifier = Modifier.testTag("telegram_send_code_button")
                    )
                }

                TelegramMtprotoAuthStage.OTP_ENTRY,
                TelegramMtprotoAuthStage.VERIFYING_OTP -> {
                    TactileActionButton(
                        text = "Verify & Sign In",
                        enabled = authState.stage != TelegramMtprotoAuthStage.VERIFYING_OTP && otpCode.length >= 4,
                        onClick = {
                            val submitted = otpCode
                            otpCode = ""
                            onVerifyOtp(submitted)
                        },
                        modifier = Modifier.testTag("telegram_verify_otp_button")
                    )
                }

                TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY,
                TelegramMtprotoAuthStage.VERIFYING_2FA -> {
                    TactileActionButton(
                        text = "Unlock & Connect",
                        enabled = authState.stage != TelegramMtprotoAuthStage.VERIFYING_2FA && twoFactorPassword.isNotEmpty(),
                        onClick = {
                            val submitted = twoFactorPassword
                            twoFactorPassword = ""
                            onVerify2fa(submitted)
                        },
                        modifier = Modifier.testTag("telegram_verify_2fa_button")
                    )
                }

                TelegramMtprotoAuthStage.AUTHENTICATED -> Unit
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    otpCode = ""
                    twoFactorPassword = ""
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
    var fileMode by remember(manifest) { mutableStateOf(includedCats.isEmpty() && manifest.entries.isNotEmpty()) }
    var fileQuery by remember { mutableStateOf("") }
    var selectedEntries by remember(manifest) { mutableStateOf<Set<String>>(emptySet()) }

    val statsByCat = remember(manifest.entries) {
        manifest.entries.groupBy { it.categoryId }.mapValues { (_, list) ->
            list.size to list.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        }
    }
    val visibleEntries = remember(manifest, fileQuery) {
        val q = fileQuery.trim()
        if (q.isBlank()) manifest.entries
        else manifest.entries.filter {
            it.displayName.contains(q, ignoreCase = true) ||
                it.categoryId.contains(q, ignoreCase = true) ||
                it.zipEntryPath.contains(q, ignoreCase = true)
        }
    }
    val libCat = remember(manifest.libraryCategoryId) {
        SavedMessagesLibraryCategory.fromId(manifest.libraryCategoryId)
    }

    val selectedScopeCount = if (fileMode) {
        selectedEntries.size
    } else {
        manifest.entries.count { entry -> selectedCats.any { it.id == entry.categoryId } }
            .takeIf { it > 0 } ?: selectedCats.size
    }
    val selectedScopeBytes = if (fileMode) {
        manifest.entries.filter { it.zipEntryPath in selectedEntries }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    } else {
        manifest.entries.filter { entry -> selectedCats.any { it.id == entry.categoryId } }
            .sumOf { it.sizeBytes.coerceAtLeast(0L) }
            .takeIf { it > 0L } ?: manifest.plainArchiveSizeBytes
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Restore Picker", fontWeight = FontWeight.Bold)
                Text(
                    "${libCat.displayTitle} • ${manifest.deviceModel} • ${Formatters.formatTimestamp(manifest.createdAtMillis)}",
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
                        placeholder = { Text("Search files, apps, or paths...") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_picker_search")
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { selectedEntries = selectedEntries + visibleEntries.map { it.zipEntryPath } }
                        ) { Text("Select Matching (${visibleEntries.size})") }
                        if (selectedEntries.isNotEmpty()) {
                            TextButton(onClick = { selectedEntries = emptySet() }) { Text("Clear") }
                        }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(visibleEntries, key = { "${it.zipEntryPath}_${it.displayName}" }) { entry ->
                            val checked = entry.zipEntryPath in selectedEntries
                            val icon = restoreCategoryIcon(entry.categoryId)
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
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.displayName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${Formatters.formatBytes(entry.sizeBytes)} • ${entry.categoryId.lowercase().replace('_', ' ')}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { selectedCats = includedCats }) { Text("Select All") }
                        TextButton(onClick = { selectedCats = emptySet() }) { Text("Clear") }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(includedCats.toList(), key = { it.id }) { cat ->
                            val checked = cat in selectedCats
                            val catStats = statsByCat[cat.id]
                            val countSuffix = if (catStats != null) {
                                " • ${catStats.first} item(s) • ${Formatters.formatBytes(catStats.second)}"
                            } else ""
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
                                Icon(
                                    imageVector = restoreCategoryIcon(cat.id),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${cat.title}$countSuffix",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(cat.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if ((fileMode && selectedEntries.isEmpty()) || (!fileMode && selectedCats.isEmpty())) {
                            "Select categories or individual files to restore"
                        } else {
                            "Selected: $selectedScopeCount item(s) • ${Formatters.formatBytes(selectedScopeBytes)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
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

private fun restoreCategoryIcon(categoryId: String) = when (categoryId.lowercase()) {
    CloudBackupCategory.PHOTOS.id -> Icons.Rounded.PhotoLibrary
    CloudBackupCategory.VIDEOS.id -> Icons.Rounded.VideoLibrary
    CloudBackupCategory.MUSIC.id, CloudBackupCategory.AUDIO_RECORDINGS.id -> Icons.Rounded.MusicNote
    CloudBackupCategory.PDFS.id -> Icons.Rounded.PictureAsPdf
    CloudBackupCategory.DOCUMENTS.id, CloudBackupCategory.CUSTOM_FILES.id -> Icons.Rounded.Description
    CloudBackupCategory.ARCHIVES.id -> Icons.Rounded.FolderZip
    CloudBackupCategory.DOWNLOADS.id -> Icons.Rounded.Download
    CloudBackupCategory.SAF_FOLDERS.id -> Icons.Rounded.Folder
    CloudBackupCategory.CONTACTS.id -> Icons.Rounded.Contacts
    CloudBackupCategory.CALL_LOGS.id -> Icons.Rounded.Call
    CloudBackupCategory.SMS.id -> Icons.Rounded.Sms
    CloudBackupCategory.APPS_LIST.id, CloudBackupCategory.APPS_APK.id, CloudBackupCategory.APPS_DATA.id -> Icons.Rounded.Apps
    CloudBackupCategory.SYSTEM_SETTINGS.id,
    CloudBackupCategory.DISPLAY_SETTINGS.id,
    CloudBackupCategory.SOUND_SETTINGS.id,
    CloudBackupCategory.LANGUAGE_REGION.id,
    CloudBackupCategory.ACCESSIBILITY.id,
    CloudBackupCategory.WALLPAPER.id,
    CloudBackupCategory.WIFI_CONFIG.id,
    CloudBackupCategory.DEVICE_INFO.id -> Icons.Rounded.Settings
    else -> Icons.AutoMirrored.Rounded.InsertDriveFile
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
        title = { Text("Saved Messages Restore Report", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (report.libraryCategoryTitle.isNotBlank()) {
                    item {
                        Text(
                            "${report.libraryCategoryTitle} • ${report.backupId} (${report.originalFileName})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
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
    libraryCategoryId: String,
    deviceId: String,
    backupDateUtc: String,
    backupMode: String,
    totalBytes: Long,
    plainSha256: String,
    parts: List<com.televault.aakif.backup.CloudPartDescriptor>,
    onOneTapRestore: () -> Unit,
    onDismiss: () -> Unit
) {
    val libCategory = remember(libraryCategoryId) {
        SavedMessagesLibraryCategory.fromId(libraryCategoryId)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Saved Messages Parts (${parts.size})", fontWeight = FontWeight.Bold)
                Text(
                    "${libCategory.displayTitle} • $backupId",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "ORIGINAL_FILENAME: ${originalFileName.ifBlank { "$backupId.zip" }}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "TYPE: $backupMode • TOTAL_PARTS: ${parts.size} • FILE_SIZE: ${Formatters.formatBytes(totalBytes)}",
                    style = MaterialTheme.typography.labelSmall
                )
                if (deviceId.isNotBlank() || backupDateUtc.isNotBlank()) {
                    Text(
                        "DEVICE_ID: ${deviceId.ifBlank { "Android" }} • BACKUP_DATE: ${backupDateUtc.ifBlank { "Verified" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (plainSha256.isNotBlank()) {
                    Text(
                        "SHA256_CHECKSUM: ${plainSha256.take(16)}...${plainSha256.takeLast(8)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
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
                                        "PART_NUMBER: ${part.partIndex.toString().padStart(3, '0')}/${part.totalParts.toString().padStart(3, '0')} • ${part.fileName}",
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
                                    "FILE_SIZE: ${Formatters.formatBytes(part.encryptedSizeBytes)} • FILE_ID: ${part.fileId} • Msg #${part.telegramMessageId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "SHA256_CHECKSUM: ${part.encryptedSha256.take(22)}...",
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
                text = "Search, Verify, Merge & Restore",
                onClick = onOneTapRestore,
                modifier = Modifier.testTag("inspector_restore_complete_button")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
