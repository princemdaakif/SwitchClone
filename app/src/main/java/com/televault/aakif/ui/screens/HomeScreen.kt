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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Description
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
import com.televault.aakif.ui.components.VaultGroupedCard
import com.televault.aakif.ui.components.VaultSectionTitle
import com.televault.aakif.ui.components.VaultTintedIconBox
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.LocalAppDesignTokens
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
    val tokens = LocalAppDesignTokens.current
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
                placeholder = "Search in TeleVault",
                telegramLinked = telegramLinked,
                accountLabel = telegramChatLabel,
                onAvatarClick = onAvatarClick,
                onMenuClick = onMenuClick
            )

            LazyColumn(
                contentPadding = PaddingValues(horizontal = tokens.horizontalPadding, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (searchQuery.isNotBlank()) {
                    item(key = "home_search_hdr") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VaultSectionTitle(title = "Results (${searchResults.size})")
                            TextButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Clear", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    if (searchResults.isEmpty()) {
                        item(key = "home_search_empty") {
                            VaultGroupedCard {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp)
                                ) {
                                    Text(
                                        text = "No matching files found",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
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
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 66.dp)
                                    .clip(RoundedCornerShape(18.dp))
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
                                    if (item.thumbModel != null) {
                                        AsyncImage(
                                            model = item.thumbModel,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                    } else {
                                        val icon = when {
                                            item.mimeType.startsWith("image/") -> Icons.Rounded.Image
                                            item.mimeType.startsWith("video/") -> Icons.Rounded.VideoLibrary
                                            else -> Icons.Rounded.Description
                                        }
                                        VaultTintedIconBox(icon = icon, boxSize = 42.dp)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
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
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // 1. TeleVault Cloud Status Card
                    item(key = "home_status_card") {
                        val hasAttention = telegramLinked && !cloudProgress.isRunning &&
                            (attentionRuns.isNotEmpty() || attentionRestores.isNotEmpty())
                        val statusText = when {
                            !telegramLinked -> "Not connected"
                            hasAttention -> {
                                val count = attentionRuns.size + attentionRestores.size
                                if (count == 1) "1 transfer paused" else "$count transfers paused"
                            }
                            cloudProgress.isRunning -> buildString {
                                append("Syncing ${(cloudProgress.progressFraction * 100f).toInt()}%")
                                if (cloudProgress.etaSeconds > 0L) {
                                    append(" • ETA ${Formatters.formatEta(cloudProgress.etaSeconds)}")
                                }
                            }
                            cloudStorageUsedBytes > 0L -> "Ready. ${Formatters.formatBytes(cloudStorageUsedBytes)} stored"
                            lastBackupTimestampMillis > 0L -> "Synced • $lastBackupText"
                            else -> "Ready"
                        }

                        VaultGroupedCard(
                            modifier = Modifier.testTag("home_status_card")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.padding(18.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    VaultTintedIconBox(
                                        icon = if (telegramLinked) Icons.Rounded.Cloud else Icons.Rounded.CloudOff,
                                        boxSize = 44.dp,
                                        cornerRadius = 12.dp,
                                        iconSize = 22.dp
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "TeleVault Cloud",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (telegramLinked) {
                                        TextButton(
                                            onClick = {
                                                if (onOpenQueueClick != null) onOpenQueueClick()
                                                else showBackupQueueSheet = true
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("home_queue_button")
                                        ) {
                                            Text(
                                                text = "Queue",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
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
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AmberBadge,
                                            contentColor = Color.Black
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("home_retry_queue_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Resume backup", fontWeight = FontWeight.SemiBold)
                                    }
                                } else {
                                    Button(
                                        onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("home_backup_now_button")
                                    ) {
                                        Text(
                                            text = if (telegramLinked) "Back up now" else "Connect Telegram",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                Text(
                                    text = "Encrypted on your phone, stored in your Telegram account",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 2. Subtle In-App Update Strip (when newer release is available)
                    if (availableUpdate?.hasUpdate == true) {
                        item(key = "home_update_banner") {
                            VaultGroupedCard(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(tokens.cardCorner))
                                    .clickable(onClick = onOpenUpdateClick)
                                    .testTag("home_update_available_row")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 60.dp)
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    VaultTintedIconBox(icon = Icons.Rounded.SystemUpdate)
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Update available • v${availableUpdate.latestVersion}",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Tap to view what's new and install",
                                            style = MaterialTheme.typography.bodySmall,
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

                    // 3. My Library Section
                    item(key = "home_library_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            VaultSectionTitle(title = "My library")
                            VaultGroupedCard {
                                val photosSubtitle = when {
                                    totalMediaCount == 0 -> "Gallery timeline and auto-backup"
                                    totalVideosCount > 0 -> "$totalPhotosCount photos, $totalVideosCount videos"
                                    else -> "$totalPhotosCount photos"
                                }
                                LibraryListRow(
                                    icon = Icons.Rounded.PhotoLibrary,
                                    title = "Photos and videos",
                                    subtitle = photosSubtitle,
                                    onClick = onOpenPhotosClick,
                                    testTag = "home_tile_photos"
                                )
                                LibraryRowDivider()

                                val filesSubtitle = if (totalFilesCount > 0) {
                                    val unit = if (totalFilesCount == 1) "file" else "files"
                                    "$totalFilesCount $unit, ${Formatters.formatBytes(cloudStorageUsedBytes)}"
                                } else {
                                    "Browse cloud and phone files"
                                }
                                LibraryListRow(
                                    icon = Icons.Rounded.Description,
                                    title = "Files and documents",
                                    subtitle = filesSubtitle,
                                    onClick = onOpenFilesClick,
                                    testTag = "home_tile_documents"
                                )
                                LibraryRowDivider()

                                val vaultSubtitle = if (lockedItemsCount > 0) {
                                    val unit = if (lockedItemsCount == 1) "item" else "items"
                                    "$lockedItemsCount private $unit • PIN and fingerprint lock"
                                } else {
                                    "PIN and fingerprint lock"
                                }
                                LibraryListRow(
                                    icon = Icons.Rounded.Lock,
                                    title = "Private vault",
                                    subtitle = vaultSubtitle,
                                    onClick = onOpenVaultClick,
                                    testTag = "home_tile_vault"
                                )
                                LibraryRowDivider()

                                val backupSubtitle = when {
                                    photoBackupSchedule != PhotoBackupSchedule.OFF ->
                                        "Auto-backup: ${photoBackupSchedule.label}"
                                    lastBackupTimestampMillis > 0L -> "Apps, WhatsApp, settings • $lastBackupText"
                                    else -> "Apps, WhatsApp, settings"
                                }
                                LibraryListRow(
                                    icon = Icons.Rounded.ArrowUpward,
                                    title = "Phone and app backup",
                                    subtitle = backupSubtitle,
                                    onClick = onOpenAppBackupsClick,
                                    testTag = "home_tile_app_backups"
                                )
                            }
                        }
                    }

                    // 4. Media Backup Progress Card
                    if (totalMediaCount > 0) {
                        item(key = "home_backup_coverage") {
                            VaultGroupedCard(
                                modifier = Modifier.testTag("home_insights_card")
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        VaultTintedIconBox(
                                            icon = Icons.Rounded.Check,
                                            tint = if (pendingMediaCount == 0) MintSuccess else MaterialTheme.colorScheme.primary,
                                            containerColor = if (pendingMediaCount == 0) {
                                                MintSuccess.copy(alpha = 0.14f)
                                            } else {
                                                tokens.iconBoxBg
                                            }
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Media backup",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "$backedUpMediaCount of $totalMediaCount backed up",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (pendingMediaCount > 0) {
                                            TextButton(
                                                onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("home_insights_backup_pending_cta")
                                            ) {
                                                Text(
                                                    text = "Back up",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = "Up to date",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MintSuccess
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { mediaFraction },
                                        color = if (pendingMediaCount == 0) MintSuccess else MaterialTheme.colorScheme.primary,
                                        trackColor = tokens.iconBoxBg,
                                        strokeCap = StrokeCap.Round,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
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
private fun LibraryRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(start = 70.dp, end = 16.dp)
    )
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
        VaultTintedIconBox(
            icon = icon,
            contentDescription = title
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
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
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
    }
}
