package com.televault.aakif.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.ui.components.VaultSectionTitle
import com.televault.aakif.ui.components.VaultTintedIconBox
import com.televault.aakif.ui.theme.LocalAppDesignTokens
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
            VaultTintedIconBox(icon = icon)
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedFolderScreen(
    hasPinConfigured: Boolean,
    biometricPreferred: Boolean,
    lockedFiles: List<CloudVaultEntryEntity>,
    lockedPhotos: List<GalleryMediaEntity>,
    unlockedCloudFiles: List<CloudVaultEntryEntity> = emptyList(),
    onVerifyPin: (String) -> Boolean,
    onOpenFile: (CloudVaultEntryEntity) -> Unit,
    onOpenPhoto: (GalleryMediaEntity) -> Unit = {},
    onUnlockFile: (CloudVaultEntryEntity) -> Unit,
    onUnlockPhoto: (GalleryMediaEntity) -> Unit,
    onImportPhotos: (List<Uri>) -> Unit = {},
    onImportDocuments: (List<Uri>) -> Unit = {},
    onLockCloudEntries: (List<CloudVaultEntryEntity>) -> Unit = {},
    onRequestDeleteOriginalUris: (List<Uri>) -> Unit = {},
    onBack: () -> Unit
) {
    // Exclusive biometric authentication gate for Secure Locked Folder;
    // never blocks standard TeleVault navigation and auto-relocks when backgrounded.
    var unlocked by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showMoveFromCloudSheet by remember { mutableStateOf(false) }
    var selectedCloudIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteOriginals by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    val pickPhotosLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportPhotos(uris)
            pendingDeleteOriginals = uris
        }
    }

    val pickDocumentsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportDocuments(uris)
        }
    }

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
            biometricPreferred = biometricPreferred || true,
            hasPinConfigured = hasPinConfigured,
            onVerifyPin = { pin ->
                val ok = onVerifyPin(pin)
                if (ok) unlocked = true
                ok
            },
            onBiometricSuccess = { unlocked = true },
            title = "Private Vault",
            subtitle = if (hasPinConfigured) {
                "Enter your PIN or use biometrics to access private files"
            } else {
                "Authenticate with fingerprint, face, or screen lock to unlock private items"
            },
            onCancel = onBack,
            biometricOnly = !hasPinConfigured
        )
        return
    }

    if (pendingDeleteOriginals.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteOriginals = emptyList() },
            icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Remove original from phone gallery?") },
            text = {
                Text(
                    "${pendingDeleteOriginals.size} item(s) have been copied into your private Locked Folder. " +
                        "Would you like to remove the original copies from your public phone gallery?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uris = pendingDeleteOriginals
                        pendingDeleteOriginals = emptyList()
                        onRequestDeleteOriginalUris(uris)
                    },
                    modifier = Modifier.testTag("locked_remove_original_confirm")
                ) {
                    Text("Remove Original")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteOriginals = emptyList() },
                    modifier = Modifier.testTag("locked_remove_original_keep")
                ) {
                    Text("Keep Original")
                }
            }
        )
    }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text("Add to Locked Folder", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = "Files imported here stay hidden from your public gallery and protected behind your screen lock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                LockedSheetActionRow(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = "Add Photos & Videos",
                    subtitle = "Choose private photos or videos using Android Photo Picker",
                    modifier = Modifier.testTag("locked_add_photos_option")
                ) {
                    showAddSheet = false
                    pickPhotosLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                }
                LockedSheetActionRow(
                    icon = Icons.Rounded.Description,
                    title = "Add Phone Files",
                    subtitle = "Import PDFs, documents, APKs, or archives safely",
                    modifier = Modifier.testTag("locked_add_docs_option")
                ) {
                    showAddSheet = false
                    pickDocumentsLauncher.launch(arrayOf("*/*"))
                }
                LockedSheetActionRow(
                    icon = Icons.Rounded.CloudQueue,
                    title = "Move from Cloud Drive",
                    subtitle = if (unlockedCloudFiles.isEmpty()) {
                        "No unlocked cloud files available"
                    } else {
                        "${unlockedCloudFiles.size} file(s) available to hide"
                    },
                    modifier = Modifier.testTag("locked_add_cloud_option")
                ) {
                    showAddSheet = false
                    selectedCloudIds = emptySet()
                    showMoveFromCloudSheet = true
                }
            }
        }
    }

    if (showMoveFromCloudSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoveFromCloudSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text("Move from Cloud Drive", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (unlockedCloudFiles.isEmpty()) {
                    Text(
                        text = "All your Cloud Drive files are either already locked or none have been uploaded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        items(unlockedCloudFiles, key = { it.backupId }) { entry ->
                            val isSelected = entry.backupId in selectedCloudIds
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedCloudIds = if (isSelected) {
                                            selectedCloudIds - entry.backupId
                                        } else {
                                            selectedCloudIds + entry.backupId
                                        }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.originalFileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(Formatters.formatBytes(entry.totalPlainSizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showMoveFromCloudSheet = false },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Cancel") }
                        Button(
                            onClick = {
                                val targets = unlockedCloudFiles.filter { it.backupId in selectedCloudIds }
                                showMoveFromCloudSheet = false
                                onLockCloudEntries(targets)
                            },
                            enabled = selectedCloudIds.isNotEmpty(),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Lock (${selectedCloudIds.size})") }
                    }
                }
            }
        }
    }

    DrawerSubScreenScaffold(
        title = "Secure Locked Folder",
        subtitle = "Biometric-protected & hidden from Photos and Android gallery",
        icon = Icons.Rounded.Lock,
        onBack = onBack
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (lockedFiles.isEmpty() && lockedPhotos.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        VaultTintedIconBox(
                            icon = Icons.Rounded.Lock,
                            boxSize = 64.dp,
                            cornerRadius = 18.dp,
                            iconSize = 30.dp
                        )
                        Text(
                            text = "Locked Folder is empty",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Add private photos, videos, or files here to keep them hidden behind your PIN or biometric lock.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { showAddSheet = true },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("locked_empty_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Add Files", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(lockedFiles, key = { "lf_${it.backupId}" }) { entry ->
                        VaultSimpleItemRow(
                            title = entry.originalFileName,
                            subtitle = "${Formatters.formatBytes(entry.totalPlainSizeBytes)} • ${if (entry.verificationStatus == "LOCAL_LOCKED") "Private on device" else "Encrypted in cloud"}",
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
                        val tokens = LocalAppDesignTokens.current
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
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

            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 20.dp)
                    .testTag("locked_folder_fab_add")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add files to Locked Folder")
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
                subtitle = "Deleted cloud files stay here for 30 days so you can easily restore them.",
                actionLabel = "Go Back",
                actionTestTag = "trash_empty_cta_button",
                onAction = onBack
            )
        } else {
            val tokens = LocalAppDesignTokens.current
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                items(trashedEntries, key = { it.backupId }) { entry ->
                    val elapsedDays = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - entry.trashedAtMillis).coerceAtLeast(0L))
                    val daysLeft = (30L - elapsedDays).coerceAtLeast(0L)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
                        ) {
                            VaultTintedIconBox(icon = Icons.Rounded.DeleteOutline)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.originalFileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
 * Cloud files pinned for instant offline access with automatic Favorites pinning & smart cache cap.
 */
@Composable
fun OfflineFilesScreen(
    offlineEntries: List<CloudVaultEntryEntity>,
    autoPinFavoritesEnabled: Boolean = true,
    offlineBudgetBytes: Long = 500L * 1024L * 1024L,
    onToggleAutoPinFavorites: (Boolean) -> Unit = {},
    onOpenEntry: (CloudVaultEntryEntity) -> Unit,
    onUnpinEntry: (CloudVaultEntryEntity) -> Unit,
    onBack: () -> Unit
) {
    val totalPinnedBytes = remember(offlineEntries) { offlineEntries.sumOf { it.totalPlainSizeBytes } }
    val capRatio = if (offlineBudgetBytes > 0L) {
        (totalPinnedBytes.toFloat() / offlineBudgetBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    DrawerSubScreenScaffold(
        title = "Offline Files",
        subtitle = if (offlineEntries.isEmpty()) "Auto-pin Favorites or manual files for offline use"
        else "${offlineEntries.size} pinned • ${Formatters.formatBytes(totalPinnedBytes)} / ${Formatters.formatBytes(offlineBudgetBytes)}",
        icon = Icons.Rounded.OfflinePin,
        onBack = onBack
    ) {
        val tokens = LocalAppDesignTokens.current
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-pin Favorites offline",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Automatically caches starred files up to your ${Formatters.formatBytes(offlineBudgetBytes)} cap",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoPinFavoritesEnabled,
                            onCheckedChange = onToggleAutoPinFavorites,
                            modifier = Modifier.testTag("offline_autopin_favorites_switch")
                        )
                    }
                    LinearProgressIndicator(
                        progress = { capRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                    Text(
                        text = "${Formatters.formatBytes(totalPinnedBytes)} used of ${Formatters.formatBytes(offlineBudgetBytes)} offline budget",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (offlineEntries.isEmpty()) {
                EmptyVaultState(
                    icon = Icons.Rounded.OfflinePin,
                    title = "No offline files yet",
                    subtitle = if (autoPinFavoritesEnabled) {
                        "Star any cloud file or choose Make available offline to cache it automatically."
                    } else {
                        "Pin a cloud file from Files to access it even without internet."
                    },
                    actionLabel = "Browse Files",
                    actionTestTag = "offline_empty_cta_button",
                    onAction = onBack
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
                            subtitle = "${Formatters.formatBytes(entry.totalPlainSizeBytes)} • " +
                                if (entry.isFavorite) "Auto-pinned Favorite" else "Pinned offline",
                            leadingIcon = if (entry.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.OfflinePin,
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
                        subtitle = "Your Cloud Drive has zero exact duplicate SHA-256 files.",
                        actionLabel = "Scan Again",
                        actionTestTag = "cleaner_dup_empty_cta_button",
                        onAction = onRefresh
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        grouped.forEach { (sha, files) ->
                            item(key = "hdr_$sha") {
                                VaultSectionTitle(
                                    title = "${files.size} identical copies • ${Formatters.formatBytes(files.first().totalPlainSizeBytes)} each"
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
                        subtitle = "Back up files to inspect the largest items stored in Telegram.",
                        actionLabel = "Refresh Scan",
                        actionTestTag = "cleaner_largest_empty_cta_button",
                        onAction = onRefresh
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
    val tokens = LocalAppDesignTokens.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
        ) {
            VaultTintedIconBox(icon = leadingIcon)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    subtitle: String,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            VaultTintedIconBox(
                icon = icon,
                boxSize = 64.dp,
                cornerRadius = 18.dp,
                iconSize = 30.dp
            )
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun LockedSheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalAppDesignTokens.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (tokens.isAmoled) MaterialTheme.colorScheme.outlineVariant
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            VaultTintedIconBox(icon = icon)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
