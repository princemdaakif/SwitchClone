package com.televault.aakif.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.util.Formatters
import java.io.File
import java.util.concurrent.TimeUnit

@Composable
private fun DrawerSubScreenScaffold(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onBack: () -> Unit,
    trailingAction: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailingAction?.invoke()
        }
        content()
    }
}

/**
 * PIN / Biometric gated Locked Folder hiding private cloud files & photos from main timelines.
 */
@Composable
fun LockedFolderScreen(
    hasPinConfigured: Boolean,
    biometricPreferred: Boolean,
    lockedFiles: List<CloudVaultEntryEntity>,
    lockedPhotos: List<GalleryMediaEntity>,
    onVerifyPin: (String) -> Boolean,
    onOpenFile: (CloudVaultEntryEntity) -> Unit,
    onOpenPhoto: (GalleryMediaEntity) -> Unit = {},
    onUnlockFile: (CloudVaultEntryEntity) -> Unit,
    onUnlockPhoto: (GalleryMediaEntity) -> Unit,
    onBack: () -> Unit
) {
    // Exclusive biometric authentication gate for Secure Locked Folder;
    // never blocks standard TeleVault navigation and auto-relocks when backgrounded.
    var unlocked by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val activity = context.findActivity()
                if (activity?.isChangingConfigurations != true) {
                    unlocked = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unlocked = false
        }
    }

    if (!unlocked) {
        AppLockScreen(
            biometricPreferred = true,
            hasPinConfigured = hasPinConfigured,
            onVerifyPin = { pin ->
                val ok = onVerifyPin(pin)
                if (ok) unlocked = true
                ok
            },
            onBiometricSuccess = { unlocked = true },
            title = "Secure Locked Folder",
            subtitle = "Authenticate with fingerprint, face, or screen lock to unlock private items",
            onCancel = onBack,
            biometricOnly = true
        )
        return
    }

    DrawerSubScreenScaffold(
        title = "Secure Locked Folder",
        subtitle = "Biometric-protected & hidden from Photos and Android gallery",
        icon = Icons.Rounded.Lock,
        onBack = onBack
    ) {
        if (lockedFiles.isEmpty() && lockedPhotos.isEmpty()) {
            EmptyVaultState(
                icon = Icons.Rounded.Lock,
                title = "Locked Folder is empty",
                subtitle = "Move sensitive files or photos here to keep them hidden behind your PIN or biometric lock."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(lockedFiles, key = { "lf_${it.backupId}" }) { entry ->
                    VaultSimpleItemRow(
                        title = entry.originalFileName,
                        subtitle = Formatters.formatBytes(entry.totalPlainSizeBytes),
                        leadingIcon = Icons.Rounded.Lock,
                        actionIcon = Icons.Rounded.LockOpen,
                        actionDesc = "Move out of Locked Folder",
                        onClick = { onOpenFile(entry) },
                        onAction = { onUnlockFile(entry) }
                    )
                }
                items(lockedPhotos, key = { "lp_${it.mediaKey}" }) { media ->
                    val thumbModel: Any? = when {
                        media.thumbnailPath.isNotBlank() && File(media.thumbnailPath).exists() -> File(media.thumbnailPath)
                        media.localUri.isNotBlank() -> Uri.parse(media.localUri)
                        else -> null
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenPhoto(media) }
                            .testTag("locked_photo_row_${media.mediaKey}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                if (thumbModel != null) {
                                    AsyncImage(
                                        model = thumbModel,
                                        contentDescription = media.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(2.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = media.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Formatters.formatBytes(media.sizeBytes)} • Tap to view",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onUnlockPhoto(media) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = "Move photo back to Photos",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 30-Day Soft-Delete Trash with one-tap Restore and permanent delete.
 */
@Composable
fun TrashScreen(
    trashedEntries: List<CloudVaultEntryEntity>,
    onRestore: (CloudVaultEntryEntity) -> Unit,
    onDeleteForever: (CloudVaultEntryEntity) -> Unit,
    onEmptyTrash: () -> Unit,
    onBack: () -> Unit
) {
    DrawerSubScreenScaffold(
        title = "Trash",
        subtitle = "Items are automatically removed after 30 days",
        icon = Icons.Rounded.DeleteOutline,
        onBack = onBack,
        trailingAction = {
            if (trashedEntries.isNotEmpty()) {
                TextButton(
                    onClick = onEmptyTrash,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("trash_empty_button")
                ) {
                    Text("Empty")
                }
            }
        }
    ) {
        if (trashedEntries.isEmpty()) {
            EmptyVaultState(
                icon = Icons.Rounded.DeleteOutline,
                title = "Trash is empty",
                subtitle = "Deleted cloud files stay here for 30 days so you can easily restore them."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(trashedEntries, key = { it.backupId }) { entry ->
                    val elapsedDays = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - entry.trashedAtMillis).coerceAtLeast(0L))
                    val daysLeft = (30L - elapsedDays).coerceAtLeast(0L)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.originalFileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${Formatters.formatBytes(entry.totalPlainSizeBytes)} • $daysLeft days left",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRestore(entry) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onDeleteForever(entry) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete forever", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Cloud files pinned for instant offline access.
 */
@Composable
fun OfflineFilesScreen(
    offlineEntries: List<CloudVaultEntryEntity>,
    onOpenEntry: (CloudVaultEntryEntity) -> Unit,
    onUnpinEntry: (CloudVaultEntryEntity) -> Unit,
    onBack: () -> Unit
) {
    val totalPinnedBytes = remember(offlineEntries) { offlineEntries.sumOf { it.totalPlainSizeBytes } }
    DrawerSubScreenScaffold(
        title = "Offline Files",
        subtitle = if (offlineEntries.isEmpty()) "Pin any cloud file for access without internet"
        else "${offlineEntries.size} pinned • ${Formatters.formatBytes(totalPinnedBytes)}",
        icon = Icons.Rounded.OfflinePin,
        onBack = onBack
    ) {
        if (offlineEntries.isEmpty()) {
            EmptyVaultState(
                icon = Icons.Rounded.OfflinePin,
                title = "No offline files yet",
                subtitle = "Open a file menu in Cloud Drive and select 'Make Available Offline'."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(offlineEntries, key = { it.backupId }) { entry ->
                    VaultSimpleItemRow(
                        title = entry.originalFileName,
                        subtitle = "${Formatters.formatBytes(entry.totalPlainSizeBytes)} • Available offline",
                        leadingIcon = Icons.Rounded.OfflinePin,
                        actionIcon = Icons.Rounded.DeleteOutline,
                        actionDesc = "Remove offline copy",
                        onClick = { onOpenEntry(entry) },
                        onAction = { onUnpinEntry(entry) }
                    )
                }
            }
        }
    }
}

/**
 * Instant Room DB Duplicate & Large-File Cleaner over SHA-256 hashes.
 */
@Composable
fun DuplicateCleanerScreen(
    duplicateEntries: List<CloudVaultEntryEntity>,
    largestEntries: List<CloudVaultEntryEntity>,
    onOpenEntry: (CloudVaultEntryEntity) -> Unit,
    onMoveToTrash: (CloudVaultEntryEntity) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val grouped = remember(duplicateEntries) { duplicateEntries.groupBy { it.sha256 } }
    val reclaimableBytes = remember(grouped) {
        grouped.values.sumOf { list -> list.drop(1).sumOf { it.totalPlainSizeBytes } }
    }

    DrawerSubScreenScaffold(
        title = "Cleaner",
        subtitle = if (reclaimableBytes > 0L) "Save ${Formatters.formatBytes(reclaimableBytes)} from duplicates"
        else "Exact SHA-256 duplicate & large-file scan",
        icon = Icons.Rounded.CleaningServices,
        onBack = onBack,
        trailingAction = {
            TextButton(onClick = onRefresh) { Text("Scan") }
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("Duplicates (${grouped.size})") }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("Largest (${largestEntries.size})") }
            }

            if (selectedTab == 0) {
                if (grouped.isEmpty()) {
                    EmptyVaultState(
                        icon = Icons.Rounded.CleaningServices,
                        title = "No duplicate files found",
                        subtitle = "Your Cloud Drive has zero exact duplicate SHA-256 files."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        grouped.forEach { (sha, files) ->
                            item(key = "hdr_$sha") {
                                Text(
                                    text = "${files.size} identical copies • ${Formatters.formatBytes(files.first().totalPlainSizeBytes)} each",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(files, key = { "dup_${it.backupId}" }) { entry ->
                                VaultSimpleItemRow(
                                    title = entry.originalFileName,
                                    subtitle = Formatters.formatBytes(entry.totalPlainSizeBytes),
                                    leadingIcon = Icons.Rounded.FolderOpen,
                                    actionIcon = Icons.Rounded.DeleteOutline,
                                    actionDesc = "Move duplicate to Trash",
                                    onClick = { onOpenEntry(entry) },
                                    onAction = { onMoveToTrash(entry) }
                                )
                            }
                        }
                    }
                }
            } else {
                if (largestEntries.isEmpty()) {
                    EmptyVaultState(
                        icon = Icons.Rounded.CleaningServices,
                        title = "No files indexed yet",
                        subtitle = "Back up files to inspect the largest items stored in Telegram."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(largestEntries, key = { "lg_${it.backupId}" }) { entry ->
                            VaultSimpleItemRow(
                                title = entry.originalFileName,
                                subtitle = Formatters.formatBytes(entry.totalPlainSizeBytes),
                                leadingIcon = Icons.Rounded.FolderOpen,
                                actionIcon = Icons.Rounded.DeleteOutline,
                                actionDesc = "Move to Trash",
                                onClick = { onOpenEntry(entry) },
                                onAction = { onMoveToTrash(entry) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultSimpleItemRow(
    title: String,
    subtitle: String,
    leadingIcon: ImageVector,
    actionIcon: ImageVector,
    actionDesc: String,
    onClick: () -> Unit,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(leadingIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onAction, modifier = Modifier.size(48.dp)) {
                Icon(actionIcon, contentDescription = actionDesc, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EmptyVaultState(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
