package com.televault.aakif.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.SystemSettingsRestoreSelection

@Composable
fun SystemSettingsRestoreChecklistDialog(
    accessMode: BackupAccessMode,
    onConfirm: (SystemSettingsRestoreSelection) -> Unit,
    onDismiss: () -> Unit
) {
    var sel by remember { mutableStateOf(SystemSettingsRestoreSelection.FULL_SAFE) }
    val privileged = accessMode == BackupAccessMode.ROOT || accessMode == BackupAccessMode.SHIZUKU

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("System Settings Restore Checklist", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Choose what to restore safely. Hardware-bound and security-critical keys (android_id, bluetooth_address, device_provisioned, lockscreen, IMEI) are automatically protected by the safety denylist.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { sel = SystemSettingsRestoreSelection.DISPLAY_ONLY },
                        modifier = Modifier.weight(1f)
                    ) { Text("Display", maxLines = 1) }
                    OutlinedButton(
                        onClick = { sel = SystemSettingsRestoreSelection.SOUND_ONLY },
                        modifier = Modifier.weight(1f)
                    ) { Text("Sound", maxLines = 1) }
                    OutlinedButton(
                        onClick = { sel = SystemSettingsRestoreSelection.FULL_SAFE },
                        modifier = Modifier.weight(1f)
                    ) { Text("Full Safe", maxLines = 1) }
                }

                ChecklistToggle("Display, brightness, timeout & dark mode", sel.restoreDisplay) {
                    sel = sel.copy(restoreDisplay = it)
                }
                ChecklistToggle("Sound volumes, vibration & touch tones", sel.restoreSoundAndVibration) {
                    sel = sel.copy(restoreSoundAndVibration = it)
                }
                ChecklistToggle(
                    "System namespace keys${if (!privileged) " (Shizuku/Root)" else ""}",
                    sel.restoreSystemTable
                ) { sel = sel.copy(restoreSystemTable = it) }
                ChecklistToggle(
                    "Safe Secure & Global keys${if (!privileged) " (Shizuku/Root)" else ""}",
                    sel.restoreSecureGlobalSafe && privileged
                ) { sel = sel.copy(restoreSecureGlobalSafe = it) }
                ChecklistToggle("Show Accessibility manual restore guide", sel.restoreAccessibilityHint) {
                    sel = sel.copy(restoreAccessibilityHint = it)
                }

                if (!privileged) {
                    Spacer(Modifier.height(2.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            "Standard mode active: Dark Mode and Secure/Global keys require Shizuku/ADB or Root. Standard Display & Sound settings restore smoothly.",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(sel) },
                modifier = Modifier.testTag("confirm_settings_restore_button")
            ) {
                Text("Restore Selected")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ChecklistToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}
