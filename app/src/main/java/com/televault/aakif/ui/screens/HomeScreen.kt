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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.televault.aakif.ui.components.HomeRecentShimmerSkeleton
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters
import com.televault.aakif.util.SearchQueryMatcher
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed class HomeRecentItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val timestampMillis: Long,
    val mimeType: String,
    val thumbModel: Any?
) {
    class FileItem(val entry: CloudVaultEntryEntity, thumb: Any?) : HomeRecentItem(
        id = "file_${entry.backupId}",
        title = entry.originalFileName,
        subtitle = "${Formatters.formatBytes(entry.totalPlainSizeBytes)} • ${Formatters.formatTimestamp(entry.dateModifiedMillis)}",
        timestampMillis = entry.dateModifiedMillis,
        mimeType = entry.mimeType,
        thumbModel = thumb
    )

    class PhotoItem(val media: GalleryMediaEntity, thumb: Any?) : HomeRecentItem(
        id = "photo_${media.mediaKey}",
        title = media.displayName,
        subtitle = "${Formatters.formatBytes(media.sizeBytes)} • ${media.bucketName}",
        timestampMillis = media.dateTakenMillis,
        mimeType = media.mimeType,
        thumbModel = thumb
    )
}

/**
 * Clean, spacious Google Drive / MEGA / TeraBox style Home screen:
 * - Pill search bar ("Search in TeleVault") + Profile Avatar
 * - Single clean tonal Cloud Hero Card ("TeleVault Cloud • Unlimited", last backup time, subtle progress, Back Up Now)
 * - 1 compact row of 4 Quick Tiles (Photos, Videos, Documents, App Backups)
 * - Clean Recent section (latest 6–8 backed-up items with thumbnails + "See all" link)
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
    onOpenVideosClick: () -> Unit = onOpenPhotosClick,
    onOpenDocumentsClick: () -> Unit = {},
    onOpenAppBackupsClick: () -> Unit = {},
    onOpenFilesClick: () -> Unit,
    onOpenPhotoItem: (GalleryMediaEntity) -> Unit = {},
    onOpenFileItem: (CloudVaultEntryEntity) -> Unit = {},
    onConnectTelegramClick: () -> Unit,
    onTogglePauseCloud: () -> Unit,
    onCancelCloud: () -> Unit,
    isLoading: Boolean = false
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

    val recentItems = remember(recentFiles, recentPhotos, searchQuery) {
        val q = searchQuery.trim()
        val fileRecents = recentFiles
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
                HomeRecentItem.FileItem(entry, thumb)
            }
        val photoRecents = recentPhotos
            .filter {
                SearchQueryMatcher.matches(
                    query = q,
                    fileName = it.displayName,
                    mimeType = it.mimeType,
                    timestampMillis = it.dateTakenMillis,
                    extraText = "${it.bucketName} ${if (it.isVideo) "video" else "photo"}"
                )
            }
            .filter { media ->
                fileRecents.none { it.entry.backupId == media.cloudBackupId }
            }
            .map { media ->
                val thumb: Any? = when {
                    media.thumbnailPath.isNotBlank() && File(media.thumbnailPath).exists() -> File(media.thumbnailPath)
                    media.localUri.isNotBlank() -> Uri.parse(media.localUri)
                    else -> null
                }
                HomeRecentItem.PhotoItem(media, thumb)
            }
        val merged = (fileRecents + photoRecents).sortedByDescending { it.timestampMillis }
        if (q.isEmpty()) merged.take(8) else merged.take(24)
    }

    val insights = remember(recentFiles, recentPhotos, cloudStorageUsedBytes) {
        var photosBytes = 0L
        var videosBytes = 0L
        var docsBytes = 0L
        var appsBytes = 0L
        var otherBytes = 0L
        recentFiles.forEach { entry ->
            val size = entry.totalPlainSizeBytes.coerceAtLeast(0L)
            val ext = entry.originalFileName.substringAfterLast('.', "").lowercase(Locale.US)
            val mime = entry.mimeType.lowercase(Locale.US)
            when {
                mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "heic", "gif") -> photosBytes += size
                mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "avi", "webm") -> videosBytes += size
                ext == "apk" || entry.categoryId.contains("APP", ignoreCase = true) -> appsBytes += size
                mime.startsWith("text/") || ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv") -> docsBytes += size
                else -> otherBytes += size
            }
        }
        val totalGallery = recentPhotos.size
        val backedUpGallery = recentPhotos.count {
            it.syncState == MediaSyncState.BACKED_UP || it.syncState == MediaSyncState.CLOUD_ONLY
        }
        val pendingGallery = (totalGallery - backedUpGallery).coerceAtLeast(0)
        val pct = if (totalGallery > 0) (backedUpGallery * 100) / totalGallery else if (recentFiles.isNotEmpty()) 100 else 0
        val breakdownTotal = (photosBytes + videosBytes + docsBytes + appsBytes + otherBytes).coerceAtLeast(1L)
        HomeInsightsSummary(
            protectionPercent = pct,
            backedUpGalleryCount = backedUpGallery,
            totalGalleryCount = totalGallery,
            pendingGalleryCount = pendingGallery,
            totalFilesCount = recentFiles.size,
            photosBytes = photosBytes,
            videosBytes = videosBytes,
            docsBytes = docsBytes,
            appsBytes = appsBytes,
            otherBytes = otherBytes,
            breakdownTotalBytes = breakdownTotal
        )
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
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // 1 Clean Cloud Hero Card
                item(key = "home_status_card", contentType = "status_card") {
                    val hasAttention = telegramLinked && !cloudProgress.isRunning &&
                        (attentionRuns.isNotEmpty() || attentionRestores.isNotEmpty())
                    val statusTint = when {
                        hasAttention -> AmberBadge
                        telegramLinked && lastBackupTimestampMillis > 0L -> MintSuccess
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        tonalElevation = 1.dp,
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
                                        .size(46.dp)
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
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "TeleVault Cloud • Unlimited",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            !telegramLinked -> "Connect Telegram for private unlimited backup"
                                            cloudProgress.isRunning -> buildString {
                                                append("${(cloudProgress.progressFraction * 100f).toInt()}%")
                                                if (cloudProgress.etaSeconds > 0L) {
                                                    append(" • ETA ${Formatters.formatEta(cloudProgress.etaSeconds)}")
                                                }
                                                append(" • ${cloudProgress.operationLabel.ifBlank { "Syncing" }}")
                                            }
                                            hasAttention -> {
                                                val count = attentionRuns.size + attentionRestores.size
                                                if (count == 1) "1 transfer paused • Tap Retry to resume"
                                                else "$count transfers paused • Tap Retry to resume"
                                            }
                                            lastBackupTimestampMillis > 0L -> buildString {
                                                append("All backed up • $lastBackupText")
                                                if (cloudStorageUsedBytes > 0L) {
                                                    append(" • ${Formatters.formatBytes(cloudStorageUsedBytes)}")
                                                }
                                            }
                                            else -> buildString {
                                                append("Ready to back up")
                                                if (photoBackupSchedule != PhotoBackupSchedule.OFF) append(" • Auto on")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (telegramLinked && (backupRuns.isNotEmpty() || restoreQueue.isNotEmpty() || cloudProgress.isRunning || cloudProgress.stage == CloudTransferStage.FAILED)) {
                                    TextButton(
                                        onClick = { showBackupQueueSheet = true },
                                        modifier = Modifier.testTag("home_queue_button")
                                    ) {
                                        Text("Queue", fontWeight = FontWeight.SemiBold)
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
                            } else {
                                if (hasAttention) {
                                    Button(
                                        onClick = onRetryQueueClick,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AmberBadge,
                                            contentColor = Color.Black
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("home_retry_queue_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(text = "Retry Backup", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Button(
                                        onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                        shape = RoundedCornerShape(999.dp),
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
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4 Simple Quick Tiles (1 Compact Row)
                if (searchQuery.isBlank()) {
                    item(key = "home_quick_tiles", contentType = "quick_tiles") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HomeQuickTile(
                                icon = Icons.Rounded.PhotoLibrary,
                                label = "Photos",
                                onClick = onOpenPhotosClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_tile_photos")
                            )
                            HomeQuickTile(
                                icon = Icons.Rounded.VideoLibrary,
                                label = "Videos",
                                onClick = onOpenVideosClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_tile_videos")
                            )
                            HomeQuickTile(
                                icon = Icons.Rounded.Description,
                                label = "Documents",
                                onClick = onOpenDocumentsClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_tile_documents")
                            )
                            HomeQuickTile(
                                icon = Icons.Rounded.Chat,
                                label = "App Backups",
                                onClick = onOpenAppBackupsClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_tile_app_backups")
                            )
                        }
                    }
                }

                // Richer Backup Insights Card (protection ring + segmented storage bar)
                if (searchQuery.isBlank() && (recentFiles.isNotEmpty() || recentPhotos.isNotEmpty())) {
                    item(key = "home_backup_insights", contentType = "insights_card") {
                        HomeBackupInsightsCard(
                            insights = insights,
                            autoBackupEnabled = photoBackupSchedule != PhotoBackupSchedule.OFF,
                            onBackUpPendingClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                            onOpenStorageClick = onOpenFilesClick
                        )
                    }
                }

                // Clean Recent Section (latest 6–8 items + "See all")
                item(key = "home_recent_hdr") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (searchQuery.isBlank()) "Recent" else "Search Results",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (searchQuery.isBlank()) {
                            Text(
                                text = "See all",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenFilesClick)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("home_recent_see_all")
                            )
                        }
                    }
                }

                if (recentItems.isEmpty() && isLoading) {
                    item(key = "home_loading_recent") {
                        HomeRecentShimmerSkeleton(itemCount = 4)
                    }
                } else if (recentItems.isEmpty()) {
                    item(key = "home_empty_recent") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Backup,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = if (searchQuery.isBlank()) "No recent backups yet" else "No matching items found",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Back up photos and files to access them anytime.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (searchQuery.isNotBlank()) {
                                    Button(
                                        onClick = { onSearchQueryChange("") },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("home_empty_cta_button")
                                    ) {
                                        Text("Clear Search", fontWeight = FontWeight.SemiBold)
                                    }
                                } else {
                                    Button(
                                        onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("home_empty_cta_button")
                                    ) {
                                        Text(
                                            text = if (telegramLinked) "Back Up Now" else "Connect Telegram",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(recentItems, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    when (item) {
                                        is HomeRecentItem.FileItem -> onOpenFileItem(item.entry)
                                        is HomeRecentItem.PhotoItem -> onOpenPhotoItem(item.media)
                                    }
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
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
                                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
private fun HomeQuickTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
            .heightIn(min = 78.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class HomeInsightsSummary(
    val protectionPercent: Int,
    val backedUpGalleryCount: Int,
    val totalGalleryCount: Int,
    val pendingGalleryCount: Int,
    val totalFilesCount: Int,
    val photosBytes: Long,
    val videosBytes: Long,
    val docsBytes: Long,
    val appsBytes: Long,
    val otherBytes: Long,
    val breakdownTotalBytes: Long
)

@Composable
private fun HomeBackupInsightsCard(
    insights: HomeInsightsSummary,
    autoBackupEnabled: Boolean,
    onBackUpPendingClick: () -> Unit,
    onOpenStorageClick: () -> Unit
) {
    val photoColor = Color(0xFF3B82F6)
    val videoColor = Color(0xFF8B5CF6)
    val docsColor = Color(0xFF10B981)
    val appsColor = Color(0xFFF59E0B)
    val otherColor = Color(0xFF64748B)
    val ringColor = when {
        insights.protectionPercent >= 80 -> MintSuccess
        insights.protectionPercent >= 40 -> AmberBadge
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenStorageClick)
            .testTag("home_insights_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(58.dp)) {
                    CircularProgressIndicator(
                        progress = { (insights.protectionPercent / 100f).coerceIn(0.03f, 1f) },
                        strokeWidth = 6.dp,
                        color = ringColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        text = "${insights.protectionPercent}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = ringColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Backup Insights",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (insights.totalGalleryCount > 0) {
                            "${insights.backedUpGalleryCount} of ${insights.totalGalleryCount} photos & videos backed up"
                        } else {
                            "${insights.totalFilesCount} encrypted cloud file(s) stored"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (autoBackupEnabled) "Auto-backup active • AES-256 encrypted" else "Manual backup mode • AES-256 encrypted",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (autoBackupEnabled) MintSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Segmented Storage Breakdown Bar
            if (insights.totalFilesCount > 0) {
                val segments = listOf(
                    photoColor to insights.photosBytes,
                    videoColor to insights.videosBytes,
                    docsColor to insights.docsBytes,
                    appsColor to insights.appsBytes,
                    otherColor to insights.otherBytes
                ).filter { it.second > 0L }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    segments.forEach { (color, bytes) ->
                        val weight = (bytes.toFloat() / insights.breakdownTotalBytes.toFloat()).coerceAtLeast(0.04f)
                        Box(
                            modifier = Modifier
                                .weight(weight)
                                .fillMaxSize()
                                .background(color)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    InsightLegendDot("Photos", insights.photosBytes, photoColor)
                    InsightLegendDot("Videos", insights.videosBytes, videoColor)
                    InsightLegendDot("Docs", insights.docsBytes, docsColor)
                    InsightLegendDot("Apps", insights.appsBytes, appsColor)
                }
            }

            if (insights.pendingGalleryCount > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onBackUpPendingClick)
                        .testTag("home_insights_backup_pending_cta")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "${insights.pendingGalleryCount} item(s) waiting for backup",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Back up",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightLegendDot(label: String, bytes: Long, color: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = Formatters.formatBytes(bytes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
