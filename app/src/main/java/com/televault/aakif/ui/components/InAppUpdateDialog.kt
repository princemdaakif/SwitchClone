package com.televault.aakif.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.ApkInstallState
import com.televault.aakif.util.AppUpdateInfo
import com.televault.aakif.util.Formatters

/**
 * Automatic in-app update dialog that pops up when a newer version is available,
 * downloads the APK directly inside TeleVault with live progress, and triggers
 * Android's silent in-place [PackageInstaller] update without uninstalling the old app.
 */
@Composable
fun InAppUpdatePopupDialog(
    update: AppUpdateInfo,
    installState: ApkInstallState,
    onUpdateNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isBusy = installState is ApkInstallState.Downloading || installState is ApkInstallState.Installing

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = "App update",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        },
        title = {
            Text(
                text = if (update.hasUpdate) "Update Available • v${update.latestVersion}"
                else "TeleVault is Up to Date",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (update.hasUpdate) {
                        val sizePart = if (update.apkSizeBytes > 0L) " • ${Formatters.formatBytes(update.apkSizeBytes)}" else ""
                        "v${update.currentVersion} → v${update.latestVersion}$sizePart"
                    } else {
                        "You are already running the latest version (v${update.currentVersion})."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )

                if (update.hasUpdate) {
                    Surface(
                        color = MintSuccess.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MintSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Updates in-place without uninstalling or losing your data.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (update.changelog.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = update.changelog.take(500),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                when (installState) {
                    is ApkInstallState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (installState.totalBytes > 0L) {
                                    "Downloading update… ${installState.percent}% (${Formatters.formatBytes(installState.downloadedBytes)} / ${Formatters.formatBytes(installState.totalBytes)})"
                                } else {
                                    "Downloading update… ${installState.percent}%"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LinearProgressIndicator(
                                progress = { (installState.percent / 100f).coerceIn(0.02f, 1f) },
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }

                    ApkInstallState.Installing -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Installing update silently in-place…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LinearProgressIndicator(
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }

                    ApkInstallState.AwaitingConfirmation -> {
                        Text(
                            text = "Confirm the in-place update prompt from Android to finish.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    ApkInstallState.Installed -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MintSuccess, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Update installed successfully!",
                                style = MaterialTheme.typography.labelMedium,
                                color = MintSuccess,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    is ApkInstallState.Error -> {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = installState.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    ApkInstallState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            if (update.hasUpdate) {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        if (update.isDirectApk) {
                            onUpdateNow()
                        } else {
                            onDismiss()
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        }
                    },
                    modifier = Modifier.testTag("in_app_update_now_button")
                ) {
                    Text(
                        when {
                            isBusy -> "Updating…"
                            update.isDirectApk -> "Update Now"
                            else -> "Open Release"
                        }
                    )
                }
            } else {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("in_app_update_ok_button")
                ) {
                    Text("OK")
                }
            }
        },
        dismissButton = if (update.hasUpdate && !isBusy) {
            {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("in_app_update_later_button")
                ) {
                    Text("Later")
                }
            }
        } else null
    )
}
