package com.televault.aakif.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.CloudTransferStage
import com.televault.aakif.backup.RestoreQueueEntry
import com.televault.aakif.backup.TransferQueueStatus
import com.televault.aakif.data.local.CloudBackupRunEntity
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.data.model.MediaSyncState
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.ui.components.BackupQueueBottomSheet
import com.televault.aakif.ui.components.CloudLiveProgressBanner
import com.televault.aakif.ui.components.GoogleSearchAvatarTopBar
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.AppUpdateInfo
import com.televault.aakif.util.Formatters
import com.televault.aakif.util.SearchQueryMatcher
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed class HomeSearchResultItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val timestampMillis: Long,
    val mimeType: String,
    val thumbModel: Any?
) {
    class FileItem(val entry: CloudVaultEntryEntity, thumb: Any?) : HomeSearchResultItem(
        id = "file_${entry.backupId}",
        title = entry.originalFileName,
        subtitle = "${Formatters.formatBytes(entry.totalPlainSizeBytes)} • ${Formatters.formatTimestamp(entry.dateModifiedMillis)}",
        timestampMillis = entry.dateModifiedMillis,
        mimeType = entry.mimeType,
        thumbModel = thumb
    )

    class PhotoItem(val media: GalleryMediaEntity, thumb: Any?) : HomeSearchResultItem(
        id = "photo_${media.mediaKey}",
        title = media.displayName,
        subtitle = "${Formatters.formatBytes(media.sizeBytes)} • ${media.bucketName}",
        timestampMillis = media.dateTakenMillis,
        mimeType = media.mimeType,
        thumbModel = thumb
    )
}

/**
 * Clean, restrained, native-feeling Home hub:
 * - Search bar with drawer menu & account avatar
 * - Single bordered Cloud Status card with grounded Back Up Now action & transfer queue access
 * - Grouped Library navigation list (Photos & Videos, Files & Documents, Private Vault, Device & App Backup)
 * - Compact Backup Status strip when gallery items exist (no Recent list clutter)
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
    totalPhotosCount: Int = recentPhotos.count { !it.isVideo },
    totalVideosCount: Int = recentPhotos.count { it.isVideo },
    backedUpMediaCount: Int = recentPhotos.count {
        it.syncState == MediaSyncState.BACKED_UP || it.syncState == MediaSyncState.CLOUD_ONLY
    },
    totalFilesCount: Int = recentFiles.size,
    lockedItemsCount: Int = 0,
    availableUpdate: AppUpdateInfo? = null,
    onOpenUpdateClick: () -> Unit = {},
    cloudProgress: CloudBackupProgressState,
    backupRuns: List<CloudBackupRunEntity> = emptyList(),
    restoreQueue: List<RestoreQueueEntry> = emptyList(),
    onBackUpNowClick: () -> Unit,
    onRetryQueueClick: () -> Unit = {},
    onRetryRunClick: (CloudBackupRunEntity) -> Unit = {},
    onDismissRunClick: (CloudBackupRunEntity) -> Unit = {},
    onRestoreRunClick: (CloudBackupRunEntity) -> Unit = {},
    onRetryRestoreClick: (RestoreQueueEntry) -> Unit = {},
    onDismissRestoreClick: (RestoreQueueEntry) -> Unit = {},
    onRetryFailedTransfer: () -> Unit = onRetryQueueClick,
    onDismissFailedTransfer: () -> Unit = {},
    onOpenPhotosClick: () -> Unit,
    onOpenVaultClick: () -> Unit = {},
    onOpenAppBackupsClick: () -> Unit = {},
    onOpenFilesClick: () -> Unit,
    onOpenPhotoItem: (GalleryMediaEntity) -> Unit = {},
    onOpenFileItem: (CloudVaultEntryEntity) -> Unit = {},
    onConnectTelegramClick: () -> Unit,
    onTogglePauseCloud: () -> Unit,
    onCancelCloud: () -> Unit,
    onOpenQueueClick: (() -> Unit)? = null
) {
    var showBackupQueueSheet by remember { mutableStateOf(false) }

    val attentionRuns = remember(backupRuns) {
        backupRuns.filter { it.status == "FAILED" || it.status == "PAUSED" || it.status == "IN_PROGRESS" }
    }
    val attentionRestores = remember(restoreQueue) {
        restoreQueue.filter {
            it.status == TransferQueueStatus.FAILED ||
                it.status == TransferQueueStatus.PAUSED ||
                it.status == TransferQueueStatus.QUEUED
        }
    }

    val lastBackupText = remember(lastBackupTimestampMillis) {
        if (lastBackupTimestampMillis > 0L) {
            val date = Date(lastBackupTimestampMillis)
            val nowCal = java.util.Calendar.getInstance()
            val targetCal = java.util.Calendar.getInstance().apply { time = date }
            val sameDay = nowCal.get(java.util.Calendar.YEAR) == targetCal.get(java.util.Calendar.YEAR) &&
                nowCal.get(java.util.Calendar.DAY_OF_YEAR) == targetCal.get(java.util.Calendar.DAY_OF_YEAR)
            if (sameDay) {
                "Today, ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)}"
            } else {
                SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(date)
            }
        } else {
            "Not backed up yet"
        }
    }

    val searchResults = remember(recentFiles, recentPhotos, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) return@remember emptyList()
        val fileHits = recentFiles
            .filter {
                SearchQueryMatcher.matches(
                    query = q,
                    fileName = it.originalFileName,
                    mimeType = it.mimeType,
                    timestampMillis = it.dateModifiedMillis,
                    extraText = "${it.categoryId} ${it.virtualFolderPath} ${it.backupId}"
                )
            }
            .map { entry ->
                val thumb: Any? = entry.thumbnailLocalPath.takeIf { it.isNotBlank() }
                    ?.let(::File)
                    ?.takeIf { it.exists() }
                HomeSearchResultItem.FileItem(entry, thumb)
            }
        val photoHits = recentPhotos
            .filter {
                SearchQueryMatcher.matches(
                    query = q,
                    fileName = it.displayName,
                    mimeType = it.mimeType,
                    timestampMillis = it.dateTakenMillis,
                    extraText = "${it.bucketName} ${if (it.isVideo) "video" else "photo"}"
                )
            }
            .filter { media -> fileHits.none { it.entry.backupId == media.cloudBackupId } }
            .map { media ->
                val thumb: Any? = when {
                    media.thumbnailPath.isNotBlank() && File(media.thumbnailPath).exists() -> File(media.thumbnailPath)
                    media.localUri.isNotBlank() -> Uri.parse(media.localUri)
                    else -> null
                }
                HomeSearchResultItem.PhotoItem(media, thumb)
            }
        (fileHits + photoHits).sortedByDescending { it.timestampMillis }.take(30)
    }

    val totalMediaCount = (totalPhotosCount + totalVideosCount).coerceAtLeast(0)
    val pendingMediaCount = (totalMediaCount - backedUpMediaCount).coerceAtLeast(0)
    val mediaFraction = if (totalMediaCount > 0) {
        (backedUpMediaCount.toFloat() / totalMediaCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val hairlineBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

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
                .widthIn(max = 680.dp)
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (searchQuery.isNotBlank()) {
                    // Active Search Results
                    item(key = "home_search_hdr") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Results (${searchResults.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Clear")
                            }
                        }
                    }

                    if (searchResults.isEmpty()) {
                        item(key = "home_search_empty") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = hairlineBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Text(
                                        text = "No matching files found",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Try searching by filename, type (pdf, video, apk), or month.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(searchResults, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = hairlineBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        when (item) {
                                            is HomeSearchResultItem.FileItem -> onOpenFileItem(item.entry)
                                            is HomeSearchResultItem.PhotoItem -> onOpenPhotoItem(item.media)
                                        }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        if (item.thumbModel != null) {
                                            AsyncImage(
                                                model = item.thumbModel,
                                                contentDescription = item.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            val icon = when {
                                                item.mimeType.startsWith("image/") -> Icons.Rounded.Image
                                                item.mimeType.startsWith("video/") -> Icons.Rounded.VideoLibrary
                                                else -> Icons.Rounded.Description
                                            }
                                            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // 1. Calm Cloud Storage Status Card
                    item(key = "home_status_card") {
                        val hasAttention = telegramLinked && !cloudProgress.isRunning &&
                            (attentionRuns.isNotEmpty() || attentionRestores.isNotEmpty())
                        val statusDotColor = when {
                            !telegramLinked -> MaterialTheme.colorScheme.outline
                            hasAttention -> AmberBadge
                            cloudProgress.isRunning -> MaterialTheme.colorScheme.primary
                            else -> MintSuccess
                        }
                        val statusLabel = when {
                            !telegramLinked -> "Not connected"
                            hasAttention -> {
                                val count = attentionRuns.size + attentionRestores.size
                                if (count == 1) "1 transfer paused" else "$count transfers paused"
                            }
                            cloudProgress.isRunning -> "Syncing…"
                            lastBackupTimestampMillis > 0L -> "Synced"
                            else -> "Ready"
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = hairlineBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_status_card")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.padding(18.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(statusDotColor)
                                            )
                                            Text(
                                                text = "TeleVault Cloud",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = statusLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = statusDotColor,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Text(
                                            text = when {
                                                !telegramLinked -> "Connect your Telegram account for private encrypted storage."
                                                cloudProgress.isRunning -> buildString {
                                                    append("${(cloudProgress.progressFraction * 100f).toInt()}%")
                                                    if (cloudProgress.etaSeconds > 0L) {
                                                        append(" • ETA ${Formatters.formatEta(cloudProgress.etaSeconds)}")
                                                    }
                                                    if (cloudProgress.operationLabel.isNotBlank()) {
                                                        append(" • ${cloudProgress.operationLabel}")
                                                    }
                                                }
                                                cloudStorageUsedBytes > 0L -> "${Formatters.formatBytes(cloudStorageUsedBytes)} stored • $lastBackupText"
                                                else -> lastBackupText
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (telegramLinked && (backupRuns.isNotEmpty() || restoreQueue.isNotEmpty() || cloudProgress.isRunning || cloudProgress.stage == CloudTransferStage.FAILED)) {
                                        TextButton(
                                            onClick = {
                                                if (onOpenQueueClick != null) onOpenQueueClick()
                                                else showBackupQueueSheet = true
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("home_queue_button")
                                        ) {
                                            Text("Queue", fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }

                                if (cloudProgress.isRunning || cloudProgress.stage == CloudTransferStage.FAILED) {
                                    CloudLiveProgressBanner(
                                        state = cloudProgress,
                                        onTogglePause = onTogglePauseCloud,
                                        onCancel = onCancelCloud,
                                        onRetry = onRetryFailedTransfer,
                                        onDismiss = onDismissFailedTransfer
                                    )
                                } else if (hasAttention) {
                                    Button(
                                        onClick = onRetryQueueClick,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AmberBadge,
                                            contentColor = Color.Black
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("home_retry_queue_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Resume Backup", fontWeight = FontWeight.SemiBold)
                                    }
                                } else {
                                    Button(
                                        onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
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
                                            text = if (telegramLinked) "Back Up Now" else "Connect Telegram",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Subtle In-App Update Strip (only when a newer release exists)
                    if (availableUpdate?.hasUpdate == true) {
                        item(key = "home_update_banner") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onOpenUpdateClick)
                                    .testTag("home_update_available_row")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Update available • v${availableUpdate.latestVersion}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Tap to view what's new and install in-place",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = "Open update",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // 3. Clean Grouped Library Navigation (gives 1-tap access to Photos, Files, Vault & Backup)
                    item(key = "home_library_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Library",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = hairlineBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    val photosSubtitle = when {
                                        totalMediaCount == 0 -> "Gallery timeline & auto-backup"
                                        totalVideosCount > 0 -> "$totalPhotosCount photos • $totalVideosCount videos"
                                        else -> "$totalPhotosCount photos"
                                    }
                                    LibraryListRow(
                                        icon = Icons.Rounded.PhotoLibrary,
                                        title = "Photos & Videos",
                                        subtitle = photosSubtitle,
                                        onClick = onOpenPhotosClick,
                                        testTag = "home_tile_photos"
                                    )
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(start = 58.dp)
                                    )
                                    val filesSubtitle = if (totalFilesCount > 0) {
                                        "$totalFilesCount backed-up file(s) • ${Formatters.formatBytes(cloudStorageUsedBytes)}"
                                    } else {
                                        "Browse cloud and device files"
                                    }
                                    LibraryListRow(
                                        icon = Icons.Rounded.Folder,
                                        title = "Files & Documents",
                                        subtitle = filesSubtitle,
                                        onClick = onOpenFilesClick,
                                        testTag = "home_tile_documents"
                                    )
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(start = 58.dp)
                                    )
                                    val vaultSubtitle = if (lockedItemsCount > 0) {
                                        "$lockedItemsCount private item(s) • PIN & biometric"
                                    } else {
                                        "PIN & biometric protected folder"
                                    }
                                    LibraryListRow(
                                        icon = Icons.Rounded.Lock,
                                        title = "Private Vault",
                                        subtitle = vaultSubtitle,
                                        onClick = onOpenVaultClick,
                                        testTag = "home_tile_vault"
                                    )
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(start = 58.dp)
                                    )
                                    val backupSubtitle = when {
                                        photoBackupSchedule != PhotoBackupSchedule.OFF ->
                                            "Auto-backup: ${photoBackupSchedule.label}"
                                        lastBackupTimestampMillis > 0L -> "Apps, WhatsApp & settings • $lastBackupText"
                                        else -> "Apps, WhatsApp & device settings"
                                    }
                                    LibraryListRow(
                                        icon = Icons.Rounded.Backup,
                                        title = "Device & App Backup",
                                        subtitle = backupSubtitle,
                                        onClick = onOpenAppBackupsClick,
                                        testTag = "home_tile_app_backups"
                                    )
                                }
                            }
                        }
                    }

                    // 4. Calm Inline Backup Coverage Bar (only when device gallery has items)
                    if (totalMediaCount > 0) {
                        item(key = "home_backup_coverage") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = hairlineBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_insights_card")
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Media backup status",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "$backedUpMediaCount / $totalMediaCount",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (pendingMediaCount == 0) MintSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { mediaFraction },
                                        color = if (pendingMediaCount == 0) MintSuccess else MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        strokeCap = StrokeCap.Round,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = when {
                                                pendingMediaCount == 0 -> "All photos and videos are backed up"
                                                else -> "$pendingMediaCount item(s) not backed up yet"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (pendingMediaCount > 0) {
                                            TextButton(
                                                onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("home_insights_backup_pending_cta")
                                            ) {
                                                Text("Back up", fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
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
            restoreQueue = restoreQueue,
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
            onRestoreRun = { run ->
                showBackupQueueSheet = false
                onRestoreRunClick(run)
            },
            onRetryRestore = { item ->
                onRetryRestoreClick(item)
                showBackupQueueSheet = false
            },
            onDismissRestore = onDismissRestoreClick,
            onRetryFailedBanner = {
                onRetryFailedTransfer()
                showBackupQueueSheet = false
            },
            onDismissFailedBanner = onDismissFailedTransfer,
            onDismiss = { showBackupQueueSheet = false }
        )
    }
}

@Composable
private fun LibraryListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}
