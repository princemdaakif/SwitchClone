package com.televault.aakif.ui.screens

import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.LocalDeviceMediaScanner
import com.televault.aakif.backup.MediaIndexSyncEngine
import com.televault.aakif.backup.SeekableChunkDescriptor
import com.televault.aakif.data.local.CloudFolderEntity
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.model.FileCategoryFilter
import com.televault.aakif.data.model.FileManagerSource
import com.televault.aakif.data.model.FileSortField
import com.televault.aakif.permissions.PermissionManager
import com.televault.aakif.ui.components.FilesListShimmerSkeleton
import com.televault.aakif.ui.components.VaultTintedIconBox
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters
import com.televault.aakif.util.SearchQueryMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LocalStorageItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val mimeType: String,
    val contentUri: String = "",
    val folderItemCount: Int = 0,
    val folderTag: String = ""
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FilesManagerScreen(
    telegramLinked: Boolean,
    cloudEntries: List<CloudVaultEntryEntity>,
    virtualFolders: List<CloudFolderEntity>,
    isLoadingCloud: Boolean,
    onRefreshCloud: () -> Unit,
    onConnectTelegramClick: () -> Unit,
    onOpenCloudEntry: (CloudVaultEntryEntity) -> Unit,
    onDownloadCloudEntry: (CloudVaultEntryEntity) -> Unit,
    onRenameCloudEntry: (CloudVaultEntryEntity, String) -> Unit,
    onMoveCloudEntry: (CloudVaultEntryEntity, String) -> Unit,
    onToggleCloudFavorite: (CloudVaultEntryEntity) -> Unit,
    onDeleteCloudEntries: (List<CloudVaultEntryEntity>) -> Unit,
    onCreateVirtualFolder: (displayName: String, parentPath: String) -> Unit,
    onUploadSingleFileUri: (Uri) -> Unit,
    onAddSafFolder: (Uri) -> Unit,
    onOpenLocalFile: (LocalStorageItem) -> Unit,
    onUploadLocalFile: (LocalStorageItem) -> Unit,
    onDeleteLocalItems: (List<LocalStorageItem>) -> Unit,
    onMoveLocalItemsToLocked: (List<LocalStorageItem>) -> Unit = {},
    onPinOffline: (CloudVaultEntryEntity) -> Unit = {},
    onMoveToLocked: (CloudVaultEntryEntity) -> Unit = {},
    onMoveToTrash: (List<CloudVaultEntryEntity>) -> Unit = onDeleteCloudEntries,
    onBulkMoveCloudEntries: (List<CloudVaultEntryEntity>, String) -> Unit = { list, folder ->
        list.forEach { onMoveCloudEntry(it, folder) }
    },
    onBulkMoveToLocked: (List<CloudVaultEntryEntity>) -> Unit = { list -> list.forEach(onMoveToLocked) },
    onBulkToggleFavorite: (List<CloudVaultEntryEntity>) -> Unit = { list -> list.forEach(onToggleCloudFavorite) },
    onBulkDownloadCloudEntries: (List<CloudVaultEntryEntity>) -> Unit = { list -> list.firstOrNull()?.let(onDownloadCloudEntry) },
    onBulkUploadLocalItems: (List<LocalStorageItem>) -> Unit = { list -> list.firstOrNull()?.let(onUploadLocalFile) },
    initialSource: FileManagerSource? = null,
    initialCategory: FileCategoryFilter? = null,
    initialNavNonce: Int = 0,
    cloudProgress: CloudBackupProgressState = CloudBackupProgressState()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var activeSource by remember { mutableStateOf(initialSource ?: FileManagerSource.CLOUD) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(initialCategory ?: FileCategoryFilter.ALL) }
    var sortField by remember { mutableStateOf(FileSortField.DATE) }
    var sortAscending by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    LaunchedEffect(initialNavNonce) {
        if (initialNavNonce > 0) {
            initialSource?.let { activeSource = it }
            initialCategory?.let { selectedCategory = it }
        }
    }

    // Breadcrumb paths
    var currentCloudFolder by remember { mutableStateOf("/") }
    val rootStorageDir = remember { Environment.getExternalStorageDirectory() }
    var currentLocalDirPath by remember { mutableStateOf(rootStorageDir.absolutePath) }
    var localItems by remember { mutableStateOf<List<LocalStorageItem>>(emptyList()) }
    var localRefreshTick by remember { mutableIntStateOf(0) }
    var localPageOffset by remember { mutableIntStateOf(0) }
    var localHasMore by remember { mutableStateOf(false) }
    var isLoadingLocal by remember { mutableStateOf(false) }
    var hasAllFilesAccess by remember { mutableStateOf(PermissionManager.isAllFilesAccessGranted(context)) }
    var hasMediaAccess by remember { mutableStateOf(PermissionManager.isMediaStorageGranted(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess = PermissionManager.isAllFilesAccessGranted(context)
                hasMediaAccess = PermissionManager.isMediaStorageGranted(context)
                localRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val grantSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasAllFilesAccess = PermissionManager.isAllFilesAccessGranted(context)
        hasMediaAccess = PermissionManager.isMediaStorageGranted(context)
        localRefreshTick++
    }

    val grantRuntimeMediaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasMediaAccess = PermissionManager.isMediaStorageGranted(context)
        hasAllFilesAccess = PermissionManager.isAllFilesAccessGranted(context)
        localRefreshTick++
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasAllFilesAccess) {
            runCatching {
                grantSettingsLauncher.launch(PermissionManager.buildAllFilesAccessIntent(context))
            }
        }
    }

    // Selection state
    var selectedCloudIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedLocalPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Modals
    var showFabSheet by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<CloudVaultEntryEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var moveTarget by remember { mutableStateOf<CloudVaultEntryEntity?>(null) }
    var bulkMoveTargets by remember { mutableStateOf<List<CloudVaultEntryEntity>>(emptyList()) }
    var showBulkTrashConfirm by remember { mutableStateOf(false) }
    var actionsTarget by remember { mutableStateOf<CloudVaultEntryEntity?>(null) }
    var propertiesTarget by remember { mutableStateOf<CloudVaultEntryEntity?>(null) }

    val pickFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onUploadSingleFileUri(uri)
    }
    val pickFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onAddSafFolder(uri)
    }

    var debouncedSearchQuery by remember { mutableStateOf("") }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedSearchQuery = ""
        } else {
            kotlinx.coroutines.delay(250)
            debouncedSearchQuery = searchQuery
        }
    }

    val usingMediaStoreQuery = activeSource == FileManagerSource.DEVICE &&
        (selectedCategory != FileCategoryFilter.ALL || debouncedSearchQuery.isNotBlank() || !hasAllFilesAccess)

    LaunchedEffect(activeSource, currentLocalDirPath, selectedCategory, debouncedSearchQuery, localRefreshTick, hasAllFilesAccess, hasMediaAccess) {
        if (activeSource == FileManagerSource.DEVICE) {
            isLoadingLocal = true
            localPageOffset = 0
            try {
                if (usingMediaStoreQuery) {
                    val page = LocalDeviceMediaScanner.loadMediaStoreCategoryPage(
                        context = context,
                        category = selectedCategory,
                        query = debouncedSearchQuery,
                        offset = 0,
                        limit = 50
                    )
                    localItems = page.items
                    localHasMore = page.hasMore
                    localPageOffset = page.items.size
                } else {
                    val dirItems = LocalDeviceMediaScanner.loadDeviceDirectoryItems(currentLocalDirPath)
                    if (dirItems.isNotEmpty() || hasAllFilesAccess) {
                        localItems = dirItems
                        localHasMore = false
                    } else {
                        val page = LocalDeviceMediaScanner.loadMediaStoreCategoryPage(
                            context = context,
                            category = FileCategoryFilter.ALL,
                            query = "",
                            offset = 0,
                            limit = 50
                        )
                        localItems = page.items
                        localHasMore = page.hasMore
                        localPageOffset = page.items.size
                    }
                }
            } finally {
                isLoadingLocal = false
            }
        }
    }

    var loadMoreTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(loadMoreTrigger) {
        if (loadMoreTrigger > 0 && activeSource == FileManagerSource.DEVICE && localHasMore && !isLoadingLocal) {
            isLoadingLocal = true
            try {
                val page = LocalDeviceMediaScanner.loadMediaStoreCategoryPage(
                    context = context,
                    category = selectedCategory,
                    query = debouncedSearchQuery,
                    offset = localPageOffset,
                    limit = 50
                )
                val existingKeys = localItems.map { it.path }.toHashSet()
                localItems = localItems + page.items.filter { it.path !in existingKeys }
                localHasMore = page.hasMore
                localPageOffset += page.items.size
            } finally {
                isLoadingLocal = false
            }
        }
    }

    val childVirtualFolders = remember(virtualFolders, currentCloudFolder, debouncedSearchQuery, selectedCategory) {
        if (debouncedSearchQuery.isNotBlank() || selectedCategory != FileCategoryFilter.ALL) emptyList()
        else virtualFolders.filter { it.parentPath == currentCloudFolder }
    }

    val filteredCloudEntries = remember(
        cloudEntries, currentCloudFolder, debouncedSearchQuery, selectedCategory, sortField, sortAscending
    ) {
        val list = cloudEntries.filter { entry ->
            val matchFolder = if (debouncedSearchQuery.isNotBlank() || selectedCategory != FileCategoryFilter.ALL) true
            else entry.virtualFolderPath == currentCloudFolder
            val matchQuery = SearchQueryMatcher.matches(
                query = debouncedSearchQuery,
                fileName = entry.originalFileName,
                mimeType = entry.mimeType,
                timestampMillis = entry.dateModifiedMillis,
                extraText = "${entry.backupId} ${entry.categoryId} ${entry.virtualFolderPath}"
            )
            val matchCat = matchesCategory(entry.originalFileName, entry.mimeType, entry.categoryId, selectedCategory)
            matchFolder && matchQuery && matchCat
        }
        val sorted = when (sortField) {
            FileSortField.DATE -> list.sortedBy { it.dateModifiedMillis }
            FileSortField.NAME -> list.sortedBy { it.originalFileName.lowercase() }
            FileSortField.SIZE -> list.sortedBy { it.totalPlainSizeBytes }
            FileSortField.TYPE -> list.sortedBy { it.mimeType.lowercase() }
        }
        if (sortAscending) sorted else sorted.reversed()
    }

    val filteredLocalItems = remember(localItems, debouncedSearchQuery, selectedCategory, sortField, sortAscending) {
        val list = localItems.filter { item ->
            val matchQuery = SearchQueryMatcher.matches(
                query = debouncedSearchQuery,
                fileName = item.name,
                mimeType = item.mimeType,
                timestampMillis = item.lastModifiedMillis,
                extraText = item.folderTag
            )
            val matchCat = if (item.isDirectory && debouncedSearchQuery.isBlank()) {
                selectedCategory == FileCategoryFilter.ALL
            } else {
                matchesCategory(item.name, item.mimeType, "", selectedCategory)
            }
            matchQuery && matchCat
        }
        val dirs = list.filter { it.isDirectory }
        val files = list.filter { !it.isDirectory }
        val sortedDirs = dirs.sortedBy { it.name.lowercase() }
        val sortedFiles = when (sortField) {
            FileSortField.DATE -> files.sortedBy { it.lastModifiedMillis }
            FileSortField.NAME -> files.sortedBy { it.name.lowercase() }
            FileSortField.SIZE -> files.sortedBy { it.sizeBytes }
            FileSortField.TYPE -> files.sortedBy { it.mimeType.lowercase() }
        }
        val finalFiles = if (sortAscending) sortedFiles else sortedFiles.reversed()
        sortedDirs + finalFiles
    }

    val inSelectionMode = if (activeSource == FileManagerSource.CLOUD) {
        selectedCloudIds.isNotEmpty()
    } else selectedLocalPaths.isNotEmpty()

    val selectedCloudEntries = remember(cloudEntries, selectedCloudIds) {
        cloudEntries.filter { it.backupId in selectedCloudIds }
    }
    val selectedLocalEntries = remember(localItems, selectedLocalPaths) {
        localItems.filter { it.path in selectedLocalPaths }
    }
    val selectedTotalBytes = remember(activeSource, selectedCloudEntries, selectedLocalEntries) {
        if (activeSource == FileManagerSource.CLOUD) {
            selectedCloudEntries.sumOf { it.totalPlainSizeBytes.coerceAtLeast(0L) }
        } else {
            selectedLocalEntries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        }
    }

    BackHandler(enabled = inSelectionMode) {
        selectedCloudIds = emptySet()
        selectedLocalPaths = emptySet()
    }

    val tokens = LocalAppDesignTokens.current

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
            // Contextual Selection Toolbar OR Normal Header
            if (inSelectionMode) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("files_selection_toolbar")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        IconButton(onClick = {
                            selectedCloudIds = emptySet()
                            selectedLocalPaths = emptySet()
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                        val count = if (activeSource == FileManagerSource.CLOUD) selectedCloudIds.size else selectedLocalPaths.size
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$count selected",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = Formatters.formatBytes(selectedTotalBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        TextButton(
                            onClick = {
                                if (activeSource == FileManagerSource.CLOUD) {
                                    val allIds = filteredCloudEntries.map { it.backupId }.toSet()
                                    selectedCloudIds = if (selectedCloudIds.size == allIds.size && allIds.isNotEmpty()) emptySet() else allIds
                                } else {
                                    val allPaths = filteredLocalItems.filter { !it.isDirectory }.map { it.path }.toSet()
                                    selectedLocalPaths = if (selectedLocalPaths.size == allPaths.size && allPaths.isNotEmpty()) emptySet() else allPaths
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("files_select_all_button")
                        ) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            val allSelected = if (activeSource == FileManagerSource.CLOUD) {
                                filteredCloudEntries.isNotEmpty() && selectedCloudIds.size == filteredCloudEntries.size
                            } else {
                                val fileCount = filteredLocalItems.count { !it.isDirectory }
                                fileCount > 0 && selectedLocalPaths.size == fileCount
                            }
                            Text(if (allSelected) "Clear" else "Select All", fontWeight = FontWeight.SemiBold)
                        }
                        if (activeSource == FileManagerSource.CLOUD && selectedCloudIds.size == 1) {
                            val single = filteredCloudEntries.firstOrNull { it.backupId in selectedCloudIds }
                            if (single != null) {
                                IconButton(onClick = {
                                    renameTarget = single
                                    renameText = single.originalFileName
                                }) {
                                    Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename")
                                }
                                IconButton(onClick = { propertiesTarget = single }) {
                                    Icon(Icons.Rounded.Info, contentDescription = "Details")
                                }
                                IconButton(onClick = {
                                    onDownloadCloudEntry(single)
                                    selectedCloudIds = emptySet()
                                }) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Download")
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp)
                ) {
                    Text(
                        text = "Files",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("files_sort_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = "Sort files",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            FileSortField.entries.forEach { field ->
                                DropdownMenuItem(
                                    text = {
                                        val dirArrow = if (sortField == field) {
                                            if (sortAscending) " ↑" else " ↓"
                                        } else ""
                                        Text("${field.label}$dirArrow")
                                    },
                                    onClick = {
                                        if (sortField == field) sortAscending = !sortAscending
                                        else {
                                            sortField = field
                                            sortAscending = field == FileSortField.NAME
                                        }
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { isGridView = !isGridView },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("files_view_toggle")
                    ) {
                        Icon(
                            imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = "Toggle grid/list view",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            if (activeSource == FileManagerSource.CLOUD) onRefreshCloud()
                            else localRefreshTick++
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("files_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Pill Cloud / Phone Switcher
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface,
                border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp)
                ) {
                    FileManagerSource.entries.forEach { src ->
                        val isSelected = activeSource == src
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                                )
                                .clickable {
                                    activeSource = src
                                    selectedCloudIds = emptySet()
                                    selectedLocalPaths = emptySet()
                                }
                                .testTag("files_tab_${src.name.lowercase()}")
                        ) {
                            Text(
                                text = src.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Rounded Pill Search Bar
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface,
                border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .heightIn(min = 52.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = if (activeSource == FileManagerSource.CLOUD) "Search name, date or type"
                                else "Search name, date or type",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("files_search_input")
                        )
                    }
                    if (searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Pill Category Filter Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                FileCategoryFilter.entries.forEach { cat ->
                    val isCatSelected = selectedCategory == cat
                    FilterChip(
                        selected = isCatSelected,
                        onClick = { selectedCategory = cat },
                        shape = RoundedCornerShape(999.dp),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        label = {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isCatSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            // Interactive Breadcrumb Trail
            BreadcrumbBar(
                source = activeSource,
                cloudPath = currentCloudFolder,
                localPath = currentLocalDirPath,
                localRootPath = rootStorageDir.absolutePath,
                onNavigateCloud = { currentCloudFolder = it },
                onNavigateLocal = { currentLocalDirPath = it }
            )

            // File Content Area
            if (activeSource == FileManagerSource.CLOUD) {
                if (!telegramLinked && cloudEntries.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(28.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("Connect Telegram", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Your backed-up files appear here neatly organized and ready to open anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onConnectTelegramClick) { Text("Sign In to Telegram") }
                        }
                    }
                } else if (childVirtualFolders.isEmpty() && filteredCloudEntries.isEmpty()) {
                    if (isLoadingCloud) {
                        FilesListShimmerSkeleton(modifier = Modifier.weight(1f))
                    } else {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                    modifier = Modifier.size(46.dp)
                                )
                                Text(
                                    text = if (debouncedSearchQuery.isNotBlank()) "No matching cloud files" else "No files in this folder yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (debouncedSearchQuery.isNotBlank()) "Try clearing your search filter." else "Upload a file to encrypt and store it in Saved Messages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = {
                                        if (debouncedSearchQuery.isNotBlank()) searchQuery = ""
                                        else pickFileLauncher.launch(arrayOf("*/*"))
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("files_cloud_empty_cta")
                                ) {
                                    Text(
                                        text = if (debouncedSearchQuery.isNotBlank()) "Clear Search" else "Upload File",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                } else if (isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(140.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp, top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(childVirtualFolders, key = { "fld_${it.folderPath}" }, contentType = { "folder_grid" }) { folder ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { currentCloudFolder = folder.folderPath }
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VaultTintedIconBox(icon = Icons.Rounded.Folder)
                                    Text(folder.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        items(filteredCloudEntries, key = { it.backupId }, contentType = { "file_grid" }) { entry ->
                            val isSelected = entry.backupId in selectedCloudIds
                            CloudEntryGridCard(
                                entry = entry,
                                selected = isSelected,
                                onClick = {
                                    if (selectedCloudIds.isNotEmpty()) {
                                        selectedCloudIds = if (isSelected) selectedCloudIds - entry.backupId else selectedCloudIds + entry.backupId
                                    } else onOpenCloudEntry(entry)
                                },
                                onLongClick = {
                                    selectedCloudIds = selectedCloudIds + entry.backupId
                                },
                                onMoreClick = { actionsTarget = entry }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp, top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(childVirtualFolders, key = { "fld_${it.folderPath}" }, contentType = { "folder_row" }) { folder ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { currentCloudFolder = folder.folderPath }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                ) {
                                    VaultTintedIconBox(icon = Icons.Rounded.Folder)
                                    Spacer(Modifier.width(14.dp))
                                    Text(
                                        text = folder.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        items(filteredCloudEntries, key = { it.backupId }, contentType = { "file_row" }) { entry ->
                            val isSelected = entry.backupId in selectedCloudIds
                            CloudEntryListRow(
                                entry = entry,
                                selected = isSelected,
                                onClick = {
                                    if (selectedCloudIds.isNotEmpty()) {
                                        selectedCloudIds = if (isSelected) selectedCloudIds - entry.backupId else selectedCloudIds + entry.backupId
                                    } else onOpenCloudEntry(entry)
                                },
                                onLongClick = { selectedCloudIds = selectedCloudIds + entry.backupId },
                                onMoreClick = { actionsTarget = entry }
                            )
                        }
                    }
                }
            } else {
                // Device Storage Browser (MediaStore categories + real /storage/emulated/0 directories)
                if (isLoadingLocal && localItems.isEmpty()) {
                    FilesListShimmerSkeleton(modifier = Modifier.weight(1f))
                } else if (filteredLocalItems.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (!hasAllFilesAccess && !hasMediaAccess) {
                                    "Storage access needed"
                                } else {
                                    "No matching files found"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (!hasAllFilesAccess) {
                                    "Grant storage access to browse device folders, PDFs, APKs, and WhatsApp files."
                                } else {
                                    "Try another category chip or folder."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (!hasAllFilesAccess || !hasMediaAccess) {
                                Button(
                                    onClick = {
                                        val mediaPerms = PermissionManager.runtimeMediaPermissionsForDevice()
                                        val missingRuntime = mediaPerms.any { !PermissionManager.hasRuntimePermission(context, it) }
                                        if (missingRuntime) {
                                            grantRuntimeMediaLauncher.launch(mediaPerms.toTypedArray())
                                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                            runCatching {
                                                grantSettingsLauncher.launch(PermissionManager.buildAllFilesAccessIntent(context))
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("files_grant_storage_button")
                                ) {
                                    Text("Grant Storage Access", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp, top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(filteredLocalItems, key = { it.path }) { item ->
                            val isSelected = item.path in selectedLocalPaths
                            val isImageOrVideo = !item.isDirectory && (item.mimeType.startsWith("image/") || item.mimeType.startsWith("video/"))
                            val thumbModel: Any? = if (isImageOrVideo) {
                                if (item.contentUri.isNotBlank()) Uri.parse(item.contentUri)
                                else File(item.path).takeIf { it.exists() }
                            } else null

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface,
                                border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (item.isDirectory) {
                                                currentLocalDirPath = item.path
                                            } else if (selectedLocalPaths.isNotEmpty()) {
                                                selectedLocalPaths = if (isSelected) selectedLocalPaths - item.path else selectedLocalPaths + item.path
                                            } else onOpenLocalFile(item)
                                        },
                                        onLongClick = {
                                            if (!item.isDirectory) selectedLocalPaths = selectedLocalPaths + item.path
                                        }
                                    )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                ) {
                                    if (!isSelected && thumbModel != null) {
                                        AsyncImage(
                                            model = thumbModel,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                    } else {
                                        VaultTintedIconBox(
                                            icon = if (isSelected) Icons.Rounded.CheckCircle
                                            else if (item.isDirectory) Icons.Rounded.Folder
                                            else iconForMime(item.mimeType, item.name),
                                            boxSize = 42.dp
                                        )
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = if (item.isDirectory) {
                                                buildString {
                                                    append("${item.folderItemCount} item")
                                                    if (item.folderItemCount != 1) append("s")
                                                    if (item.sizeBytes > 0L) append(" • ${Formatters.formatBytes(item.sizeBytes)}")
                                                }
                                            } else {
                                                buildString {
                                                    append(Formatters.formatBytes(item.sizeBytes))
                                                    if (item.folderTag.isNotBlank()) append(" • ${item.folderTag}")
                                                    else append(" • ${Formatters.formatTimestamp(item.lastModifiedMillis)}")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (item.isDirectory) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        val isItemUploading = cloudProgress.isRunning &&
                                            cloudProgress.originalFileName.isNotBlank() &&
                                            cloudProgress.originalFileName.equals(item.name, ignoreCase = true)
                                        val isItemBackedUp = !isItemUploading && cloudEntries.any { ce ->
                                            !ce.isTrashed &&
                                                ce.originalFileName.equals(item.name, ignoreCase = true) &&
                                                (item.sizeBytes <= 0L || ce.totalPlainSizeBytes == item.sizeBytes || ce.totalEncryptedSizeBytes >= item.sizeBytes)
                                        }
                                        if (isItemUploading) {
                                            val pct = (cloudProgress.progressFraction * 100f).toInt().coerceIn(0, 100)
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("file_row_progress_ring")
                                            ) {
                                                CircularProgressIndicator(
                                                    progress = { cloudProgress.progressFraction.coerceIn(0.02f, 1f) },
                                                    strokeWidth = 3.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                                Text(
                                                    text = "$pct",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else {
                                            IconButton(
                                                onClick = { onUploadLocalFile(item) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag(
                                                        if (isItemBackedUp) "file_row_backed_up" else "file_row_upload"
                                                    )
                                            ) {
                                                Icon(
                                                    imageVector = if (isItemBackedUp) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload,
                                                    contentDescription = if (isItemBackedUp) "Backed up" else "Upload to cloud",
                                                    tint = if (isItemBackedUp) MintSuccess else MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (localHasMore) {
                            item(key = "local_load_more") {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { loadMoreTrigger++ },
                                        enabled = !isLoadingLocal,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(if (isLoadingLocal) "Loading..." else "Load more files")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Primary Pill "+ Add" FAB (hidden while multi-selecting)
        AnimatedVisibility(
            visible = !inSelectionMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp)
        ) {
            ExtendedFloatingActionButton(
                onClick = { showFabSheet = true },
                shape = RoundedCornerShape(999.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add", fontWeight = FontWeight.SemiBold) },
                modifier = Modifier.testTag("files_fab_add")
            )
        }

        // Docked Floating Bulk Action Bar
        AnimatedVisibility(
            visible = inSelectionMode,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("files_bulk_action_bar")
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    if (activeSource == FileManagerSource.CLOUD) {
                        BulkActionPill(
                            icon = Icons.Rounded.Download,
                            label = "Download",
                            onClick = {
                                onBulkDownloadCloudEntries(selectedCloudEntries)
                                selectedCloudIds = emptySet()
                            },
                            modifier = Modifier.testTag("bulk_download_button")
                        )
                        BulkActionPill(
                            icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                            label = "Move",
                            onClick = { bulkMoveTargets = selectedCloudEntries },
                            modifier = Modifier.testTag("bulk_move_button")
                        )
                        BulkActionPill(
                            icon = Icons.Rounded.FavoriteBorder,
                            label = "Star",
                            onClick = {
                                onBulkToggleFavorite(selectedCloudEntries)
                                selectedCloudIds = emptySet()
                            },
                            modifier = Modifier.testTag("bulk_favorite_button")
                        )
                        BulkActionPill(
                            icon = Icons.Rounded.Lock,
                            label = "Lock",
                            onClick = {
                                onBulkMoveToLocked(selectedCloudEntries)
                                selectedCloudIds = emptySet()
                            },
                            modifier = Modifier.testTag("bulk_lock_button")
                        )
                        BulkActionPill(
                            icon = Icons.Rounded.Delete,
                            label = "Trash",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { showBulkTrashConfirm = true },
                            modifier = Modifier.testTag("bulk_trash_button")
                        )
                    } else {
                        val selectedFiles = selectedLocalEntries.filter { !it.isDirectory }
                        if (selectedFiles.isNotEmpty()) {
                            BulkActionPill(
                                icon = Icons.Rounded.CloudUpload,
                                label = if (selectedFiles.size == 1) "Back Up" else "Back Up (${selectedFiles.size})",
                                onClick = {
                                    onBulkUploadLocalItems(selectedFiles)
                                    selectedLocalPaths = emptySet()
                                },
                                modifier = Modifier.testTag("bulk_upload_button")
                            )
                            BulkActionPill(
                                icon = Icons.Rounded.Lock,
                                label = "Lock",
                                onClick = {
                                    onMoveLocalItemsToLocked(selectedFiles)
                                    selectedLocalPaths = emptySet()
                                },
                                modifier = Modifier.testTag("bulk_lock_local_button")
                            )
                        }
                        BulkActionPill(
                            icon = Icons.Rounded.Delete,
                            label = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { showBulkTrashConfirm = true },
                            modifier = Modifier.testTag("bulk_delete_local_button")
                        )
                    }
                }
            }
        }
    }

    // FAB Action Sheet
    if (showFabSheet) {
        ModalBottomSheet(onDismissRequest = { showFabSheet = false }) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Add to TeleVault", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                SheetActionRow(Icons.Rounded.UploadFile, "Upload Files", "Save any file safely to your cloud") {
                    showFabSheet = false
                    pickFileLauncher.launch(arrayOf("*/*"))
                }
                SheetActionRow(Icons.Rounded.Folder, "Upload Folder", "Include an entire folder in your cloud") {
                    showFabSheet = false
                    pickFolderLauncher.launch(null)
                }
                SheetActionRow(Icons.Rounded.CreateNewFolder, "New Folder", "Organize your cloud files") {
                    showFabSheet = false
                    newFolderName = ""
                    showCreateFolderDialog = true
                }
            }
        }
    }

    // Unified 3-Dot File Actions Sheet
    val aTarget = actionsTarget
    if (aTarget != null) {
        ModalBottomSheet(onDismissRequest = { actionsTarget = null }) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = aTarget.originalFileName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                SheetActionRow(Icons.Rounded.Download, "Download", "Save a copy to your phone") {
                    actionsTarget = null
                    onDownloadCloudEntry(aTarget)
                }
                SheetActionRow(
                    Icons.Rounded.OfflinePin,
                    if (aTarget.isAvailableOffline) "Remove Offline Copy" else "Make Available Offline",
                    if (aTarget.isAvailableOffline) "Pinned on this phone" else "Access without internet"
                ) {
                    actionsTarget = null
                    onPinOffline(aTarget)
                }
                SheetActionRow(
                    if (aTarget.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (aTarget.isFavorite) "Remove from Favorites" else "Add to Favorites",
                    "Quickly find important files"
                ) {
                    actionsTarget = null
                    onToggleCloudFavorite(aTarget)
                }
                SheetActionRow(Icons.Rounded.Lock, "Move to Locked Folder", "Hide behind your app lock") {
                    actionsTarget = null
                    onMoveToLocked(aTarget)
                }
                SheetActionRow(Icons.AutoMirrored.Rounded.DriveFileMove, "Move", "Move to another folder") {
                    actionsTarget = null
                    moveTarget = aTarget
                }
                SheetActionRow(Icons.Rounded.DriveFileRenameOutline, "Rename", "Change the display name") {
                    actionsTarget = null
                    renameTarget = aTarget
                    renameText = aTarget.originalFileName
                }
                SheetActionRow(Icons.Rounded.Info, "Details", "Size, date & security info") {
                    actionsTarget = null
                    propertiesTarget = aTarget
                }
                SheetActionRow(Icons.Rounded.Delete, "Move to Trash", "Kept in Trash for 30 days") {
                    actionsTarget = null
                    onMoveToTrash(listOf(aTarget))
                }
            }
        }
    }

    // New Folder Dialog
    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            onCreateVirtualFolder(newFolderName.trim(), currentCloudFolder)
                        }
                        showCreateFolderDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Rename Dialog
    val rTarget = renameTarget
    if (rTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Vault File") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("File name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (renameText.isNotBlank()) onRenameCloudEntry(rTarget, renameText.trim())
                    renameTarget = null
                    selectedCloudIds = emptySet()
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Move to Virtual Folder Dialog (Single or Bulk)
    val effectiveMoveTargets = when {
        bulkMoveTargets.isNotEmpty() -> bulkMoveTargets
        moveTarget != null -> listOfNotNull(moveTarget)
        else -> emptyList()
    }
    if (effectiveMoveTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = {
                moveTarget = null
                bulkMoveTargets = emptyList()
            },
            title = {
                Text(
                    if (effectiveMoveTargets.size == 1) "Move to Folder"
                    else "Move ${effectiveMoveTargets.size} items"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        onBulkMoveCloudEntries(effectiveMoveTargets, "/")
                        moveTarget = null
                        bulkMoveTargets = emptyList()
                        selectedCloudIds = emptySet()
                    }) { Text("/ (Root Vault)") }
                    virtualFolders.forEach { f ->
                        TextButton(onClick = {
                            onBulkMoveCloudEntries(effectiveMoveTargets, f.folderPath)
                            moveTarget = null
                            bulkMoveTargets = emptyList()
                            selectedCloudIds = emptySet()
                        }) { Text(f.folderPath) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    moveTarget = null
                    bulkMoveTargets = emptyList()
                }) { Text("Close") }
            }
        )
    }

    // Bulk Trash / Delete Confirmation Dialog
    if (showBulkTrashConfirm) {
        val isCloud = activeSource == FileManagerSource.CLOUD
        val count = if (isCloud) selectedCloudEntries.size else selectedLocalEntries.size
        AlertDialog(
            onDismissRequest = { showBulkTrashConfirm = false },
            title = { Text(if (isCloud) "Move $count item(s) to Trash?" else "Delete $count local item(s)?") },
            text = {
                Text(
                    if (isCloud) "Selected files (${Formatters.formatBytes(selectedTotalBytes)}) stay recoverable in Trash for 30 days."
                    else "This permanently deletes ${Formatters.formatBytes(selectedTotalBytes)} from this device."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isCloud) {
                            onMoveToTrash(selectedCloudEntries)
                            selectedCloudIds = emptySet()
                        } else {
                            onDeleteLocalItems(selectedLocalEntries)
                            selectedLocalPaths = emptySet()
                            localRefreshTick++
                        }
                        showBulkTrashConfirm = false
                    },
                    modifier = Modifier.testTag("bulk_confirm_delete_button")
                ) {
                    Text(if (isCloud) "Move to Trash" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkTrashConfirm = false }) { Text("Cancel") }
            }
        )
    }

    // Properties Sheet (with Split-Chunk Transparency Breakdown!)
    val pTarget = propertiesTarget
    if (pTarget != null) {
        val chunks = remember(pTarget.chunkManifestJson) {
            MediaIndexSyncEngine.decodeSeekableChunks(pTarget.chunkManifestJson)
        }
        ModalBottomSheet(
            onDismissRequest = { propertiesTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(pTarget.originalFileName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                PropRow("Backup ID", pTarget.backupId)
                PropRow("Virtual Folder", pTarget.virtualFolderPath)
                PropRow("MIME Type", pTarget.mimeType)
                PropRow("Original Size", Formatters.formatBytes(pTarget.totalPlainSizeBytes))
                PropRow("Encrypted Cloud Size", Formatters.formatBytes(pTarget.totalEncryptedSizeBytes))
                PropRow("Encryption", "AES-256-GCM (PBKDF2 120k)")
                PropRow("Verification", pTarget.verificationStatus)
                if (pTarget.sha256.isNotBlank()) {
                    PropRow("SHA-256", pTarget.sha256.take(28) + "…")
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Split Chunks (${chunks.size.coerceAtLeast(1)} part(s))",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                chunks.take(12).forEach { c: SeekableChunkDescriptor ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Part ${c.chunkIndex + 1}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                            Text(Formatters.formatBytes(c.plainLength), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (chunks.size > 12) {
                    Text("+ ${chunks.size - 12} more encrypted chunk(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            propertiesTarget = null
                            onPinOffline(pTarget)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.OfflinePin, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (pTarget.isAvailableOffline) "Pinned" else "Offline", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            propertiesTarget = null
                            onMoveToLocked(pTarget)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lock", maxLines = 1)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { propertiesTarget = null }, modifier = Modifier.weight(1f)) { Text("Close") }
                    Button(
                        onClick = {
                            propertiesTarget = null
                            onDownloadCloudEntry(pTarget)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Download") }
                }
            }
        }
    }
}

@Composable
private fun BreadcrumbBar(
    source: FileManagerSource,
    cloudPath: String,
    localPath: String,
    localRootPath: String,
    onNavigateCloud: (String) -> Unit,
    onNavigateLocal: (String) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        if (source == FileManagerSource.CLOUD) {
            Text(
                text = "Vault",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (cloudPath == "/") FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onNavigateCloud("/") }
            )
            val segments = cloudPath.split('/').filter { it.isNotBlank() }
            var acc = ""
            segments.forEach { seg ->
                acc += "/$seg"
                val target = acc
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = seg,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (target == cloudPath) FontWeight.Bold else FontWeight.Medium,
                    color = if (target == cloudPath) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onNavigateCloud(target) }
                )
            }
        } else {
            val isRoot = localPath == localRootPath
            if (!isRoot) {
                IconButton(
                    onClick = {
                        val parent = File(localPath).parentFile
                        if (parent != null && parent.absolutePath.startsWith(localRootPath)) {
                            onNavigateLocal(parent.absolutePath)
                        } else onNavigateLocal(localRootPath)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Parent folder", modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = "Device",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isRoot) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onNavigateLocal(localRootPath) }
            )
            val rel = localPath.removePrefix(localRootPath).trim('/')
            if (rel.isNotBlank()) {
                var acc = localRootPath
                rel.split('/').forEach { seg ->
                    acc += "/$seg"
                    val target = acc
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = seg,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (target == localPath) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.clickable { onNavigateLocal(target) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CloudEntryListRow(
    entry: CloudVaultEntryEntity,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val tokens = LocalAppDesignTokens.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
        ) {
            VaultTintedIconBox(
                icon = if (selected) Icons.Rounded.CheckCircle else iconForMime(entry.mimeType, entry.originalFileName),
                boxSize = 42.dp
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.originalFileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatters.formatBytes(entry.totalPlainSizeBytes)} • ${Formatters.formatTimestamp(entry.dateModifiedMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entry.isAvailableOffline) {
                Icon(
                    imageVector = Icons.Rounded.OfflinePin,
                    contentDescription = "Available offline",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(2.dp))
            }
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More actions", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CloudEntryGridCard(
    entry: CloudVaultEntryEntity,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val tokens = LocalAppDesignTokens.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                VaultTintedIconBox(
                    icon = if (selected) Icons.Rounded.CheckCircle else iconForMime(entry.mimeType, entry.originalFileName),
                    boxSize = 40.dp
                )
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "More actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(entry.originalFileName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(Formatters.formatBytes(entry.totalPlainSizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SheetActionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val tokens = LocalAppDesignTokens.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = Modifier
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

@Composable
private fun PropRow(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun iconForMime(mimeType: String, name: String): ImageVector {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        mimeType.startsWith("image/") -> Icons.Rounded.Image
        mimeType.startsWith("video/") -> Icons.Rounded.VideoFile
        mimeType.startsWith("audio/") -> Icons.Rounded.AudioFile
        ext == "apk" || ext == "apks" || ext == "xapk" -> Icons.Rounded.Android
        ext == "pdf" || mimeType.startsWith("text/") -> Icons.Rounded.Description
        ext in setOf("zip", "rar", "7z", "tar", "gz") -> Icons.Rounded.FolderZip
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }
}

private fun matchesCategory(name: String, mime: String, categoryId: String, filter: FileCategoryFilter): Boolean {
    if (filter == FileCategoryFilter.ALL) return true
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (filter) {
        FileCategoryFilter.ALL -> true
        FileCategoryFilter.IMAGES -> mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "heic", "gif")
        FileCategoryFilter.VIDEOS -> mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "avi", "3gp")
        FileCategoryFilter.AUDIO -> mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "flac", "ogg", "aac", "opus")
        FileCategoryFilter.DOCUMENTS -> ext in setOf("pdf", "doc", "docx", "txt", "md", "json", "xml", "csv", "log", "ppt", "pptx", "xls", "xlsx")
        FileCategoryFilter.APKS -> ext in setOf("apk", "apks", "xapk")
        FileCategoryFilter.ARCHIVES -> ext in setOf("zip", "rar", "7z", "tar", "gz")
        FileCategoryFilter.BACKUPS -> categoryId.contains("BACKUP", ignoreCase = true) || name.startsWith("BKP_")
    }
}

@Composable
private fun BulkActionPill(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1
        )
    }
}
