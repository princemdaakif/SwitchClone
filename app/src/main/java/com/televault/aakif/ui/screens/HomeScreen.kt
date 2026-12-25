package com.televault.aakif.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.data.local.CloudBackupRunEntity
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.ui.components.BackupQueueBottomSheet
import com.televault.aakif.ui.components.CloudLiveProgressBanner
import com.televault.aakif.ui.components.GoogleSearchAvatarTopBar
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Clean, spacious Google Drive & Google One style Home screen:
 * - Rounded pill search bar with Profile Avatar
 * - Single status card (Backup Up to Date / Daily Auto-Backup active) + one-tap "Back Up Now" pill button
 * - Recent Photos strip + Recent Files list (zero technical jargon)
 */
@Composable
fun HomeScreen(
    telegramLinked: Boolean,
    telegramChatLabel: String,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    onAvatarClick: () -> Unit = {},
    onMenuClick: () -> Unit = {},
    cloudStorageUsedBytes: Long,
    lastBackupTimestampMillis: Long,
    photoBackupSchedule: PhotoBackupSchedule = PhotoBackupSchedule.OFF,
    recentPhotos: List<GalleryMediaEntity> = emptyList(),
    recentFiles: List<CloudVaultEntryEntity> = emptyList(),
    cloudProgress: CloudBackupProgressState,
    backupRuns: List<CloudBackupRunEntity> = emptyList(),
    onBackUpNowClick: () -> Unit,
    onRetryQueueClick: () -> Unit = {},
    onRetryRunClick: (CloudBackupRunEntity) -> Unit = {},
    onDismissRunClick: (CloudBackupRunEntity) -> Unit = {},
    onOpenPhotosClick: () -> Unit,
    onOpenFilesClick: () -> Unit,
    onOpenPhotoItem: (GalleryMediaEntity) -> Unit = {},
    onOpenFileItem: (CloudVaultEntryEntity) -> Unit = {},
    onConnectTelegramClick: () -> Unit,
    onTogglePauseCloud: () -> Unit,
    onCancelCloud: () -> Unit
) {
    var showBackupQueueSheet by remember { mutableStateOf(false) }

    val attentionRuns = remember(backupRuns) {
        backupRuns.filter { it.status == "FAILED" || it.status == "PAUSED" || it.status == "IN_PROGRESS" }
    }

    val lastBackupText = remember(lastBackupTimestampMillis) {
        if (lastBackupTimestampMillis > 0L) {
            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastBackupTimestampMillis))
        } else {
            "Not backed up yet"
        }
    }

    val filteredFiles = remember(recentFiles, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) recentFiles.take(8)
        else recentFiles.filter { it.originalFileName.contains(q, ignoreCase = true) }.take(20)
    }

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
                .widthIn(max = 760.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            GoogleSearchAvatarTopBar(
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                telegramLinked = telegramLinked,
                accountLabel = telegramChatLabel,
                onAvatarClick = onAvatarClick,
                onMenuClick = onMenuClick
            )

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Single minimal Google-Style Smart Status Card (Zero jargon)
                item(key = "home_status_card", contentType = "status_card") {
                    val hasAttention = telegramLinked && !cloudProgress.isRunning && attentionRuns.isNotEmpty()
                    val statusTint = when {
                        hasAttention -> AmberBadge
                        telegramLinked && lastBackupTimestampMillis > 0L -> MintSuccess
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_status_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                hasAttention -> AmberBadge.copy(alpha = 0.16f)
                                                telegramLinked && lastBackupTimestampMillis > 0L -> MintSuccess.copy(alpha = 0.16f)
                                                else -> MaterialTheme.colorScheme.primaryContainer
                                            }
                                        )
                                ) {
                                    Icon(
                                        imageVector = when {
                                            !telegramLinked -> Icons.Rounded.CloudOff
                                            hasAttention -> Icons.Rounded.ErrorOutline
                                            else -> Icons.Rounded.CloudDone
                                        },
                                        contentDescription = null,
                                        tint = statusTint,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            !telegramLinked -> "Connect Telegram"
                                            cloudProgress.isRunning -> cloudProgress.operationLabel.ifBlank { "Uploading..." }
                                            hasAttention -> {
                                                val count = attentionRuns.size
                                                if (count == 1) "1 backup paused or failed"
                                                else "$count backups paused or failed"
                                            }
                                            lastBackupTimestampMillis > 0L -> "All backed up"
                                            else -> "Ready to back up"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            !telegramLinked -> "Unlimited cloud storage, private to you"
                                            cloudProgress.isRunning -> buildString {
                                                append("${(cloudProgress.progressFraction * 100f).toInt()}%")
                                                if (cloudProgress.etaSeconds > 0L) {
                                                    append(" • ETA ${Formatters.formatEta(cloudProgress.etaSeconds)}")
                                                }
                                                append(" • Encrypted & Private")
                                            }
                                            hasAttention -> "Tap Retry to resume where it stopped"
                                            lastBackupTimestampMillis > 0L -> buildString {
                                                append(lastBackupText)
                                                append(" • Encrypted & Private")
                                                if (photoBackupSchedule != PhotoBackupSchedule.OFF) {
                                                    append(" • Auto")
                                                }
                                            }
                                            else -> "Encrypted & Private • Unlimited storage"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (telegramLinked && backupRuns.isNotEmpty()) {
                                    TextButton(
                                        onClick = { showBackupQueueSheet = true },
                                        modifier = Modifier.testTag("home_queue_button")
                                    ) {
                                        Text("Queue", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            if (cloudProgress.isRunning) {
                                CloudLiveProgressBanner(
                                    state = cloudProgress,
                                    onTogglePause = onTogglePauseCloud,
                                    onCancel = onCancelCloud
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        Text(
                                            text = if (telegramLinked) Formatters.formatBytes(cloudStorageUsedBytes) else "Unlimited",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (telegramLinked) "Stored privately" else "Via Telegram",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (hasAttention) {
                                        Button(
                                            onClick = onRetryQueueClick,
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = AmberBadge,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("home_retry_queue_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(text = "Retry", fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Button(
                                            onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier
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
                                    }
                                }
                            }
                        }
                    }
                }

                // Recent Photos Strip
                if (recentPhotos.isNotEmpty() && searchQuery.isBlank()) {
                    item(key = "home_recent_photos_hdr") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Recent Photos",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "See all",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenPhotosClick)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    item(key = "home_recent_photos_strip") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(recentPhotos.take(12), key = { it.mediaKey }) { item ->
                                val model: Any = when {
                                    item.thumbnailPath.isNotBlank() && File(item.thumbnailPath).exists() -> File(item.thumbnailPath)
                                    item.localUri.isNotBlank() -> Uri.parse(item.localUri)
                                    else -> ""
                                }
                                Box(
                                    modifier = Modifier
                                        .size(92.dp)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { onOpenPhotoItem(item) }
                                ) {
                                    if (model != "") {
                                        AsyncImage(
                                            model = model,
                                            contentDescription = item.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    if (item.isVideo) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Video",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(6.dp)
                                                .size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Recent Files Section
                item(key = "home_recent_files_hdr") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (searchQuery.isBlank()) "Recent Files" else "Search Results",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (searchQuery.isBlank()) {
                            Text(
                                text = "Open Files",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenFilesClick)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (filteredFiles.isEmpty()) {
                    item(key = "home_empty_files") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Backup,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = if (searchQuery.isBlank()) "Your recent files will appear here" else "No matching files found",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Back up your device or upload a file from the Files tab.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredFiles, key = { it.backupId }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenFileItem(entry) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                ) {
                                    val icon = when {
                                        entry.mimeType.startsWith("image/") -> Icons.Rounded.Image
                                        entry.mimeType.startsWith("video/") -> Icons.Rounded.VideoFile
                                        else -> Icons.Rounded.Description
                                    }
                                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.originalFileName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.formatBytes(entry.totalPlainSizeBytes)} • ${Formatters.formatTimestamp(entry.dateModifiedMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "home_spacer") { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    if (showBackupQueueSheet) {
        BackupQueueBottomSheet(
            cloudProgress = cloudProgress,
            backupRuns = backupRuns,
            onTogglePause = onTogglePauseCloud,
            onCancelActive = onCancelCloud,
            onRetryAll = {
                onRetryQueueClick()
                showBackupQueueSheet = false
            },
            onRetryRun = { run ->
                onRetryRunClick(run)
                showBackupQueueSheet = false
            },
            onDismissRun = onDismissRunClick,
            onDismiss = { showBackupQueueSheet = false }
        )
    }
}
