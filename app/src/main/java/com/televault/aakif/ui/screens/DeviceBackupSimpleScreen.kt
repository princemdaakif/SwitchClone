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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.ui.components.CloudLiveProgressBanner
import com.televault.aakif.ui.components.GoogleSearchAvatarTopBar
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters

/**
 * Google One-style clean Device Backup screen with simple toggle switches for:
 * System Settings, Apps & Split APKs, Contacts, SMS, and Call Logs —
 * plus just two clear actions: "Back Up Now" and "Restore".
 */
@Composable
fun DeviceBackupSimpleScreen(
    deviceName: String,
    telegramLinked: Boolean,
    accountLabel: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onAvatarClick: () -> Unit,
    onMenuClick: () -> Unit = {},
    deviceModels: List<String> = emptyList(),
    selectedDeviceModel: String = deviceName,
    onSelectDeviceModel: (String) -> Unit = {},
    shizukuStatus: ShizukuEngineStatus,
    lastBackupTimestampMillis: Long,
    selectedCategories: Set<CloudBackupCategory>,
    cloudProgress: CloudBackupProgressState,
    onToggleGroup: (List<CloudBackupCategory>, Boolean) -> Unit,
    onBackUpNowClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onConnectTelegramClick: () -> Unit,
    onTogglePauseCloud: () -> Unit,
    onCancelCloud: () -> Unit
) {
    val systemCats = listOf(
        CloudBackupCategory.SYSTEM_SETTINGS,
        CloudBackupCategory.DISPLAY_SETTINGS,
        CloudBackupCategory.SOUND_SETTINGS,
        CloudBackupCategory.ACCESSIBILITY,
        CloudBackupCategory.WALLPAPER,
        CloudBackupCategory.LANGUAGE_REGION
    )
    val appCats = listOf(CloudBackupCategory.APPS_LIST, CloudBackupCategory.APPS_APK)
    val contactCats = listOf(CloudBackupCategory.CONTACTS)
    val smsCats = listOf(CloudBackupCategory.SMS)
    val callLogCats = listOf(CloudBackupCategory.CALL_LOGS)

    val systemEnabled = systemCats.any { it in selectedCategories }
    val appsEnabled = appCats.any { it in selectedCategories }
    val contactsEnabled = contactCats.any { it in selectedCategories }
    val smsEnabled = smsCats.any { it in selectedCategories }
    val callLogsEnabled = callLogCats.any { it in selectedCategories }
    val shizukuActive = shizukuStatus.activeMode != BackupAccessMode.STANDARD_NON_ROOT

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            GoogleSearchAvatarTopBar(
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                telegramLinked = telegramLinked,
                accountLabel = accountLabel,
                onAvatarClick = onAvatarClick,
                onMenuClick = onMenuClick
            )

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (deviceModels.isNotEmpty()) {
                    item(key = "backup_device_chips") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            deviceModels.forEach { model ->
                                FilterChip(
                                    selected = selectedDeviceModel == model,
                                    onClick = { onSelectDeviceModel(model) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.PhoneAndroid,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(model, maxLines = 1) }
                                )
                            }
                        }
                    }
                }

                // Status Hero Card (Google One Style)
                item(key = "backup_hero") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = if (lastBackupTimestampMillis > 0L) MintSuccess else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (lastBackupTimestampMillis > 0L) "Backup is up to date" else "Back up $selectedDeviceModel",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (lastBackupTimestampMillis > 0L) {
                                            "Last backup: ${Formatters.formatTimestamp(lastBackupTimestampMillis)}"
                                        } else {
                                            "Save your phone settings, apps, and messages safely."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (shizukuActive) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MintSuccess.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "Full restore ready (Shizuku active)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MintSuccess,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("backup_tab_now_button")
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (telegramLinked) "Back Up Now" else "Sign In", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onRestoreClick,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("backup_tab_restore_button")
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Restore", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                if (cloudProgress.isRunning) {
                    item(key = "backup_progress") {
                        CloudLiveProgressBanner(
                            state = cloudProgress,
                            onTogglePause = onTogglePauseCloud,
                            onCancel = onCancelCloud
                        )
                    }
                }

                // Simple Device Backup Toggles Card
                item(key = "backup_toggles_card") {
                    Text(
                        text = "Backup details",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            BackupToggleItem(
                                icon = Icons.Rounded.Settings,
                                title = "System Settings",
                                subtitle = "Display, sound, accessibility & wallpaper",
                                checked = systemEnabled,
                                onCheckedChange = { onToggleGroup(systemCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            BackupToggleItem(
                                icon = Icons.Rounded.Apps,
                                title = "Apps & Split APKs",
                                subtitle = "Installed apps ready for quick reinstall",
                                checked = appsEnabled,
                                onCheckedChange = { onToggleGroup(appCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            BackupToggleItem(
                                icon = Icons.Rounded.Contacts,
                                title = "Contacts",
                                subtitle = "Phone numbers, names & email addresses",
                                checked = contactsEnabled,
                                onCheckedChange = { onToggleGroup(contactCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            BackupToggleItem(
                                icon = Icons.Rounded.Sms,
                                title = "SMS",
                                subtitle = "Text message conversations",
                                checked = smsEnabled,
                                onCheckedChange = { onToggleGroup(smsCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            BackupToggleItem(
                                icon = Icons.Rounded.Call,
                                title = "Call Logs",
                                subtitle = "Recent incoming, outgoing & missed calls",
                                checked = callLogsEnabled,
                                onCheckedChange = { onToggleGroup(callLogCats, it) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupToggleItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
