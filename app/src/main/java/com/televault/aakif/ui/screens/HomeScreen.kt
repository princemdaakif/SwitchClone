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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.data.local.CloudBackupRunEntity
import com.televault.aakif.data.local.CloudRestoreRunEntity
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.data.model.ThemeMode
import com.televault.aakif.ui.components.CloudLiveProgressBanner
import com.televault.aakif.ui.components.DriveEmptyState
import com.televault.aakif.ui.components.SectionHeading
import com.televault.aakif.ui.components.TactileCard
import com.televault.aakif.ui.components.TactileStampPill
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class RecentActivityEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val isRestore: Boolean,
    val isSuccess: Boolean,
    val timestampMillis: Long
)

@Composable
fun HomeScreen(
    deviceName: String,
    telegramLinked: Boolean,
    telegramChatLabel: String,
    shizukuStatus: ShizukuEngineStatus,
    cloudStorageUsedBytes: Long,
    lastBackupTimestampMillis: Long,
    lastBackupSummary: String,
    backupRuns: List<CloudBackupRunEntity>,
    restoreRuns: List<CloudRestoreRunEntity>,
    cloudProgress: CloudBackupProgressState,
    themeMode: ThemeMode,
    missingCorePermissionsCount: Int,
    photoBackupSchedule: PhotoBackupSchedule = PhotoBackupSchedule.OFF,
    onBackUpNowClick: () -> Unit,
    onOpenDriveClick: () -> Unit,
    onOpenPhotosClick: () -> Unit = {},
    onOpenBackupsClick: () -> Unit,
    onConnectTelegramClick: () -> Unit,
    onOpenPermissionsClick: () -> Unit,
    onToggleThemeQuick: () -> Unit,
    onTogglePauseCloud: () -> Unit,
    onCancelCloud: () -> Unit
) {
    val tokens = LocalAppDesignTokens.current
    val accessMode = shizukuStatus.activeMode

    val lastBackupText = remember(lastBackupTimestampMillis) {
        if (lastBackupTimestampMillis > 0L) {
            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastBackupTimestampMillis))
        } else {
            "Never backed up"
        }
    }

    val recentActivity = remember(backupRuns, restoreRuns) {
        val b = backupRuns.map {
            RecentActivityEntry(
                id = "b_${it.backupId}",
                title = it.originalFileName.ifBlank { it.backupId },
                subtitle = "${it.itemCount} item(s) • ${Formatters.formatBytes(it.encryptedSizeBytes)}",
                badge = if (it.status == "COMPLETED") "Backed up" else it.status,
                isRestore = false,
                isSuccess = it.status == "COMPLETED",
                timestampMillis = it.createdAtMillis
            )
        }
        val r = restoreRuns.map {
            RecentActivityEntry(
                id = "r_${it.id}",
                title = "Restored ${it.backupId}",
                subtitle = it.summaryText,
                badge = "Restored",
                isRestore = true,
                isSuccess = it.failedCount == 0,
                timestampMillis = it.restoredAtMillis
            )
        }
        (b + r).sortedByDescending { it.timestampMillis }.take(10)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = tokens.horizontalPadding, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Google Drive-style clean top header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TeleVault",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "$deviceName • Unlimited Telegram Cloud",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onToggleThemeQuick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_theme_quick_button")
                    ) {
                        Icon(
                            imageVector = if (themeMode == ThemeMode.DARK || themeMode == ThemeMode.AMOLED) {
                                Icons.Rounded.LightMode
                            } else {
                                Icons.Rounded.DarkMode
                            },
                            contentDescription = "Switch Theme"
                        )
                    }
                }
            }

            // Live Cloud Status Hero Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(tokens.accentStart, tokens.accentEnd)))
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.20f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (telegramLinked) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = if (telegramLinked) "Saved Messages Connected" else "Connect Telegram Cloud",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = if (telegramLinked) telegramChatLabel else "Sign in with phone + OTP (no API keys)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.88f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White.copy(alpha = 0.22f)
                                ) {
                                    Text(
                                        text = accessMode.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Encrypted Cloud Used",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.80f)
                                    )
                                    Text(
                                        text = Formatters.formatBytes(cloudStorageUsedBytes),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Unlimited via Telegram",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.90f)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Last Backup",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.80f)
                                    )
                                    Text(
                                        text = lastBackupText,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = lastBackupSummary.ifBlank { "AES-256-GCM encrypted" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.90f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = tokens.accentStart
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("home_backup_now_button")
                                ) {
                                    Icon(
                                        imageVector = if (telegramLinked) Icons.Rounded.CloudUpload else Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (telegramLinked) "Back Up Now" else "Sign In",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenDriveClick,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("home_open_drive_button")
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Files")
                                }
                            }
                        }
                    }
                }
            }

            // Daily Photo Auto-Backup Status Pill
            item {
                TactileCard(
                    onClick = onOpenPhotosClick,
                    modifier = Modifier.testTag("home_daily_photo_backup_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Daily Photo Auto-Backup",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (photoBackupSchedule == PhotoBackupSchedule.OFF) {
                                    "Tap to open Photos timeline & enable daily sync"
                                } else {
                                    "Active: ${photoBackupSchedule.label} • SHA-256 dedup enabled"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TactileStampPill(
                            text = if (photoBackupSchedule == PhotoBackupSchedule.OFF) "Off" else photoBackupSchedule.label,
                            backgroundColor = if (photoBackupSchedule == PhotoBackupSchedule.OFF) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else MintSuccess.copy(alpha = 0.14f),
                            contentColor = if (photoBackupSchedule == PhotoBackupSchedule.OFF) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else MintSuccess
                        )
                    }
                }
            }

            if (cloudProgress.isRunning) {
                item {
                    CloudLiveProgressBanner(
                        state = cloudProgress,
                        onTogglePause = onTogglePauseCloud,
                        onCancel = onCancelCloud
                    )
                }
            }

            if (missingCorePermissionsCount > 0) {
                item {
                    TactileCard(
                        onClick = onOpenPermissionsClick,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                        modifier = Modifier.testTag("home_permissions_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "$missingCorePermissionsCount core permission(s) pending",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Tap to review Storage, Contacts & System Settings access",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Engine & Encryption Snapshot Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TactileCard(
                        onClick = onOpenBackupsClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Backup Engine",
                                tint = if (accessMode == BackupAccessMode.STANDARD_NON_ROOT) AmberBadge else MintSuccess,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(accessMode.badge, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = shizukuStatus.summaryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    TactileCard(
                        onClick = onOpenDriveClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = "Encryption",
                                tint = MintSuccess,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("AES-256-GCM", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Local encryption • SHA-256 verified parts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Recent Activity / Snapshots Feed
            item {
                SectionHeading(
                    title = "Recent Activity",
                    trailingText = "${recentActivity.size} event(s)"
                )
            }

            if (recentActivity.isEmpty()) {
                item {
                    DriveEmptyState(
                        title = "No cloud snapshots yet",
                        subtitle = "Tap Back Up Now to create your first AES-256-GCM encrypted snapshot in Telegram Saved Messages.",
                        icon = Icons.Rounded.Backup,
                        actionLabel = if (telegramLinked) "Back Up Now" else "Connect Telegram",
                        onActionClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick
                    )
                }
            } else {
                items(recentActivity, key = { it.id }) { entry ->
                    TactileCard(onClick = onOpenDriveClick) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (entry.isRestore) MaterialTheme.colorScheme.secondaryContainer
                                        else MintSuccess.copy(alpha = 0.14f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (entry.isRestore) Icons.Rounded.Restore else Icons.Rounded.CloudDone,
                                    contentDescription = entry.badge,
                                    tint = if (entry.isRestore) MaterialTheme.colorScheme.primary else MintSuccess,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            TactileStampPill(
                                text = entry.badge,
                                backgroundColor = if (entry.isSuccess) MintSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer,
                                contentColor = if (entry.isSuccess) MintSuccess else MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
