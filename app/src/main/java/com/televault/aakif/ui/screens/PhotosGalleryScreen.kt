package com.televault.aakif.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import androidx.compose.material3.CircularProgressIndicator
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.data.local.AppSettings
import com.televault.aakif.data.model.MediaSyncState
import com.televault.aakif.data.model.PhotoAlbumFilter
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.ui.components.PhotosGridShimmerSkeleton
import com.televault.aakif.ui.components.VaultTintedIconBox
import com.televault.aakif.util.Formatters
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed class TimelineSlot {
    data class Header(val label: String, val count: Int, val mediaKeys: List<String>) : TimelineSlot()
    data class MediaTile(val entity: GalleryMediaEntity, val indexInFiltered: Int) : TimelineSlot()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PhotosGalleryScreen(
    settings: AppSettings,
    mediaItems: List<GalleryMediaEntity>,
    isSyncing: Boolean,
    albumFilter: PhotoAlbumFilter,
    onSelectAlbum: (PhotoAlbumFilter) -> Unit,
    onRefreshGallery: () -> Unit,
    onOpenMedia: (GalleryMediaEntity, List<GalleryMediaEntity>) -> Unit,
    onTriggerBackupNow: () -> Unit,
    onUpdatePhotoSchedule: (PhotoBackupSchedule) -> Unit,
    onUpdatePhotoWifiOnly: (Boolean) -> Unit,
    onUpdatePhotoChargingOnly: (Boolean) -> Unit,
    onUpdatePhotoBatteryNotLow: (Boolean) -> Unit,
    onUpdatePhotoFolders: (String) -> Unit,
    onRequestFreeUpSpace: (List<GalleryMediaEntity>) -> Unit,
    onBulkMoveToLocked: (List<GalleryMediaEntity>) -> Unit = {},
    onBulkToggleFavorite: (List<GalleryMediaEntity>) -> Unit = {},
    onBulkDownload: (List<GalleryMediaEntity>) -> Unit = {},
    onBulkBackup: (List<GalleryMediaEntity>) -> Unit = {},
    onBulkDelete: (List<GalleryMediaEntity>) -> Unit = {},
    cloudProgress: CloudBackupProgressState = CloudBackupProgressState(),
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var columnCount by remember { mutableIntStateOf(3) }
    var rawPinchScale by remember { mutableFloatStateOf(1f) }
    var showZoomBadge by remember { mutableStateOf(false) }
    var showAutoBackupSheet by remember { mutableStateOf(false) }
    var showFreeSpaceSheet by remember { mutableStateOf(false) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var selectedMediaKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    val gridState = rememberLazyGridState()
    val animatedPinchScale by animateFloatAsState(
        targetValue = rawPinchScale,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
        label = "photos_pinch_scale"
    )
    LaunchedEffect(columnCount, showZoomBadge) {
        if (showZoomBadge) {
            delay(950)
            showZoomBadge = false
        }
    }

    val albumCounts = remember(mediaItems) {
        PhotoAlbumFilter.entries.associateWith { filter ->
            filterMediaForAlbum(mediaItems, filter).size
        }
    }
    val filtered = remember(mediaItems, albumFilter) {
        filterMediaForAlbum(mediaItems, albumFilter)
    }
    val selectedItems = remember(filtered, selectedMediaKeys) {
        if (selectedMediaKeys.isEmpty()) emptyList()
        else filtered.filter { it.mediaKey in selectedMediaKeys }
    }
    val inSelectionMode = selectedMediaKeys.isNotEmpty()

    val timelineSlots = remember(filtered) {
        buildTimelineSlots(filtered)
    }

    val backedUpLocalItems = remember(mediaItems) {
        mediaItems.filter { it.syncState == MediaSyncState.BACKED_UP && it.localUri.isNotBlank() }
    }
    val recoverableBytes = remember(backedUpLocalItems) { backedUpLocalItems.sumOf { it.sizeBytes } }

    val backedUpCount = remember(mediaItems) {
        mediaItems.count { it.syncState == MediaSyncState.BACKED_UP || it.syncState == MediaSyncState.CLOUD_ONLY }
    }

    val currentScrubMonth by remember {
        derivedStateOf {
            val firstVisible = gridState.firstVisibleItemIndex
            timelineSlots.getOrNull(firstVisible)?.let { slot ->
                when (slot) {
                    is TimelineSlot.Header -> slot.label
                    is TimelineSlot.MediaTile -> {
                        val ts = slot.entity.dateTakenMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                        SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(ts))
                    }
                }
            }.orEmpty()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Minimal Google Photos Header Bar (switches cleanly to multi-select header when active)
        if (inSelectionMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = { selectedMediaKeys = emptySet() },
                    modifier = Modifier.testTag("photos_clear_selection_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                }
                Text(
                    text = "${selectedItems.size} selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                val allPhotosSelected = filtered.isNotEmpty() && selectedMediaKeys.size == filtered.size
                TextButton(
                    onClick = {
                        selectedMediaKeys = if (allPhotosSelected) {
                            emptySet()
                        } else {
                            filtered.map { it.mediaKey }.toSet()
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("photos_select_all_button")
                ) {
                    Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (allPhotosSelected) "Clear" else "Select All", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (onBack != null) 4.dp else 16.dp, end = 6.dp, top = 8.dp, bottom = 4.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("photos_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Photos",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "$backedUpCount backed up" + if (settings.photoBackupSchedule != PhotoBackupSchedule.OFF) " • Auto on" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showFreeSpaceSheet = true },
                    modifier = Modifier.testTag("photos_free_space_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CleaningServices,
                        contentDescription = "Free up space",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showAutoBackupSheet = true },
                    modifier = Modifier.testTag("photos_auto_backup_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoMode,
                        contentDescription = "Auto-backup settings",
                        tint = if (settings.photoBackupSchedule != PhotoBackupSchedule.OFF) {
                            MaterialTheme.colorScheme.primary
                        } else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { columnCount = if (columnCount >= 5) 2 else columnCount + 1 },
                    modifier = Modifier.testTag("photos_grid_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = "Change grid columns ($columnCount)",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefreshGallery,
                    modifier = Modifier.testTag("photos_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh gallery",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Smart Albums Filter Bar with live counts
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            PhotoAlbumFilter.entries.forEach { album ->
                val count = albumCounts[album] ?: 0
                val chipIcon = when (album) {
                    PhotoAlbumFilter.CAMERA -> Icons.Rounded.PhotoCamera
                    PhotoAlbumFilter.VIDEOS -> Icons.Rounded.Videocam
                    PhotoAlbumFilter.SCREENSHOTS -> Icons.Rounded.Screenshot
                    PhotoAlbumFilter.WHATSAPP -> Icons.Rounded.Chat
                    PhotoAlbumFilter.FAVORITES -> Icons.Rounded.Favorite
                    PhotoAlbumFilter.CLOUD_ONLY -> Icons.Rounded.CloudQueue
                    PhotoAlbumFilter.ALL -> null
                }
                val labelText = if (album != PhotoAlbumFilter.ALL && count > 0) {
                    "${album.label} ($count)"
                } else {
                    album.label
                }
                FilterChip(
                    selected = album == albumFilter,
                    onClick = { onSelectAlbum(album) },
                    leadingIcon = chipIcon?.let { ic ->
                        { Icon(ic, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    },
                    label = { Text(labelText, maxLines = 1) },
                    modifier = Modifier.testTag("photo_album_${album.name.lowercase()}")
                )
            }
        }

        // Compact Smart Album Insight Strip for Videos, Screenshots & WhatsApp
        if (albumFilter in setOf(PhotoAlbumFilter.VIDEOS, PhotoAlbumFilter.SCREENSHOTS, PhotoAlbumFilter.WHATSAPP) && filtered.isNotEmpty()) {
            val totalBytes = remember(filtered) { filtered.sumOf { it.sizeBytes } }
            val pendingInAlbum = remember(filtered) { filtered.count { it.syncState == MediaSyncState.LOCAL_ONLY } }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("smart_album_summary_strip")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${albumFilter.label} • ${filtered.size} item(s)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "${Formatters.formatBytes(totalBytes)} total" +
                                if (pendingInAlbum > 0) " • $pendingInAlbum pending upload" else " • All backed up",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                        )
                    }
                    if (pendingInAlbum > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onTriggerBackupNow)
                                .testTag("smart_album_backup_cta")
                        ) {
                            Text(
                                text = "Back up",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }

        // Timeline Grid with Pinch-to-Zoom Columns + Smooth Scaling + Scrub Indicator
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    var cumulativeZoom = 1f
                    detectTransformGestures { _, _, zoom, _ ->
                        if (kotlin.math.abs(zoom - 1f) > 0.005f) {
                            cumulativeZoom *= zoom
                            rawPinchScale = cumulativeZoom.coerceIn(0.88f, 1.12f)
                            if (cumulativeZoom > 1.24f) {
                                if (columnCount > 2) {
                                    columnCount -= 1
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showZoomBadge = true
                                }
                                cumulativeZoom = 1f
                                rawPinchScale = 1f
                            } else if (cumulativeZoom < 0.78f) {
                                if (columnCount < 5) {
                                    columnCount += 1
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showZoomBadge = true
                                }
                                cumulativeZoom = 1f
                                rawPinchScale = 1f
                            }
                        }
                    }
                }
        ) {
            AnimatedContent(
                targetState = albumFilter,
                transitionSpec = {
                    if (settings.animationsEnabled) {
                        val easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
                        (fadeIn(tween(220, easing = easing)) +
                            scaleIn(initialScale = 0.94f, animationSpec = tween(240, easing = easing))) togetherWith
                            (fadeOut(tween(130, easing = easing)) +
                                scaleOut(targetScale = 0.97f, animationSpec = tween(140, easing = easing)))
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "album_filter_transition",
                modifier = Modifier.fillMaxSize()
            ) { targetAlbum ->
                val activeFiltered = remember(mediaItems, targetAlbum) {
                    filterMediaForAlbum(mediaItems, targetAlbum)
                }
                val activeSlots = remember(activeFiltered) {
                    buildTimelineSlots(activeFiltered)
                }
                if (activeFiltered.isEmpty()) {
                    if (isSyncing) {
                        PhotosGridShimmerSkeleton(columns = columnCount)
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(28.dp)
                            ) {
                                VaultTintedIconBox(
                                    icon = Icons.Rounded.PhotoLibrary,
                                    boxSize = 64.dp,
                                    cornerRadius = 18.dp,
                                    iconSize = 30.dp
                                )
                                Text(
                                    text = "No photos or videos here",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Grant media access or connect Telegram Saved Messages to view local and cloud memories together.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onRefreshGallery,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Scan Timeline", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        state = if (targetAlbum == albumFilter) gridState else rememberLazyGridState(),
                        columns = GridCells.Fixed(columnCount),
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedPinchScale
                                scaleY = animatedPinchScale
                            }
                    ) {
                        items(
                            items = activeSlots,
                            key = { slot ->
                                when (slot) {
                                    is TimelineSlot.Header -> "hdr_${slot.label}"
                                    is TimelineSlot.MediaTile -> slot.entity.mediaKey
                                }
                            },
                            contentType = { slot ->
                                when (slot) {
                                    is TimelineSlot.Header -> "hdr"
                                    is TimelineSlot.MediaTile -> "tile"
                                }
                            },
                        span = { slot ->
                            when (slot) {
                                is TimelineSlot.Header -> GridItemSpan(maxLineSpan)
                                is TimelineSlot.MediaTile -> GridItemSpan(1)
                            }
                        }
                    ) { slot ->
                        when (slot) {
                            is TimelineSlot.Header -> {
                                val allMonthSelected = slot.mediaKeys.isNotEmpty() &&
                                    slot.mediaKeys.all { it in selectedMediaKeys }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (inSelectionMode || allMonthSelected) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedMediaKeys = if (allMonthSelected) {
                                                    selectedMediaKeys - slot.mediaKeys.toSet()
                                                } else {
                                                    selectedMediaKeys + slot.mediaKeys
                                                }
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("photos_month_header_${slot.label.lowercase().replace(" ", "_")}")
                                ) {
                                    if (inSelectionMode) {
                                        Icon(
                                            imageVector = if (allMonthSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = if (allMonthSelected) "Deselect ${slot.label}" else "Select ${slot.label}",
                                            tint = if (allMonthSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(end = 8.dp)
                                                .size(20.dp)
                                        )
                                    }
                                    Text(
                                        text = slot.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${slot.count} ${if (slot.count == 1) "item" else "items"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            is TimelineSlot.MediaTile -> {
                                val entity = slot.entity
                                val thumbModel: Any = when {
                                    entity.thumbnailPath.isNotBlank() && File(entity.thumbnailPath).exists() -> File(entity.thumbnailPath)
                                    entity.localUri.isNotBlank() -> Uri.parse(entity.localUri)
                                    else -> ""
                                }
                                val entryProgress = remember(entity.mediaKey) {
                                    Animatable(if (settings.animationsEnabled) 0f else 1f)
                                }
                                LaunchedEffect(entity.mediaKey, settings.animationsEnabled) {
                                    if (!settings.animationsEnabled) {
                                        entryProgress.snapTo(1f)
                                    } else if (entryProgress.value < 1f) {
                                        entryProgress.animateTo(
                                            targetValue = 1f,
                                            animationSpec = tween(
                                                durationMillis = 220,
                                                easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
                                            )
                                        )
                                    }
                                }
                                val isTileSelected = entity.mediaKey in selectedMediaKeys
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .graphicsLayer {
                                            val p = entryProgress.value
                                            val scale = (0.86f + (0.14f * p)) * (if (isTileSelected) 0.92f else 1f)
                                            scaleX = scale
                                            scaleY = scale
                                            alpha = p
                                        }
                                        .clip(RoundedCornerShape(if (isTileSelected) 10.dp else 4.dp))
                                        .then(
                                            if (isTileSelected) {
                                                Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                            } else Modifier
                                        )
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .combinedClickable(
                                            onClick = {
                                                if (inSelectionMode) {
                                                    selectedMediaKeys = if (isTileSelected) {
                                                        selectedMediaKeys - entity.mediaKey
                                                    } else {
                                                        selectedMediaKeys + entity.mediaKey
                                                    }
                                                } else {
                                                    onOpenMedia(entity, activeFiltered)
                                                }
                                            },
                                            onLongClick = {
                                                selectedMediaKeys = if (isTileSelected) {
                                                    selectedMediaKeys - entity.mediaKey
                                                } else {
                                                    selectedMediaKeys + entity.mediaKey
                                                }
                                            }
                                        )
                                ) {
                                    if (thumbModel != "") {
                                        val proxySizePx = when {
                                            columnCount >= 5 -> 180
                                            columnCount == 4 -> 240
                                            columnCount == 3 -> 320
                                            else -> 480
                                        }
                                        val proxyRequest = remember(thumbModel, proxySizePx) {
                                            ImageRequest.Builder(context)
                                                .data(thumbModel)
                                                .size(proxySizePx, proxySizePx)
                                                .precision(Precision.INEXACT)
                                                .memoryCacheKey("proxy_${entity.mediaKey}_$proxySizePx")
                                                .diskCacheKey("proxy_${entity.mediaKey}_$proxySizePx")
                                                .crossfade(120)
                                                .allowHardware(true)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = proxyRequest,
                                            contentDescription = entity.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.CloudQueue,
                                                contentDescription = "Cloud media",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    if (isTileSelected) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(6.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Color.White)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    // Video duration badge
                                    if (entity.isVideo) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(alpha = 0.62f))
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            if (entity.durationMs > 0L) {
                                                Text(
                                                    text = formatMediaDuration(entity.durationMs),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    // Favorite heart badge
                                    if (entity.isFavorite) {
                                        Icon(
                                            imageVector = Icons.Rounded.Favorite,
                                            contentDescription = "Favorite",
                                            tint = Color(0xFFFF4D6D),
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(4.dp)
                                                .size(14.dp)
                                        )
                                    }

                                    // Sync Status Badge (Live Ring / Backed Up / Cloud-Only)
                                    val isTileUploading = entity.syncState == MediaSyncState.UPLOADING || (
                                        cloudProgress.isRunning &&
                                            cloudProgress.originalFileName.isNotBlank() &&
                                            cloudProgress.originalFileName.equals(entity.displayName, ignoreCase = true)
                                        )
                                    if (isTileUploading) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(4.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.62f))
                                        ) {
                                            CircularProgressIndicator(
                                                progress = { cloudProgress.progressFraction.coerceIn(0.05f, 1f) },
                                                strokeWidth = 2.dp,
                                                color = Color(0xFF38BDF8),
                                                trackColor = Color.White.copy(alpha = 0.25f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else {
                                        val badgeIcon = when (entity.syncState) {
                                            MediaSyncState.BACKED_UP -> Icons.Outlined.CloudDone
                                            MediaSyncState.CLOUD_ONLY -> Icons.Rounded.CloudQueue
                                            else -> Icons.Outlined.CloudOff
                                        }
                                        val badgeTint = when (entity.syncState) {
                                            MediaSyncState.BACKED_UP -> Color(0xFF4ADE80)
                                            MediaSyncState.CLOUD_ONLY -> Color(0xFF60A5FA)
                                            else -> Color.White.copy(alpha = 0.65f)
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(4.dp)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.48f))
                                        ) {
                                            Icon(
                                                imageVector = badgeIcon,
                                                contentDescription = entity.syncState,
                                                tint = badgeTint,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pinch-to-Zoom Timeline Density Badge
            androidx.compose.animation.AnimatedVisibility(
                visible = showZoomBadge,
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.9f),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                val densityLabel = when (columnCount) {
                    2 -> "Cozy • 2 columns"
                    3 -> "Grid • 3 columns"
                    4 -> "Compact • 4 columns"
                    else -> "Month • 5 columns"
                }
                Surface(
                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(999.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier.testTag("photos_zoom_density_badge")
                ) {
                    Text(
                        text = densityLabel,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Fast scroll month pill indicator
            androidx.compose.animation.AnimatedVisibility(
                    visible = gridState.isScrollInProgress && currentScrubMonth.isNotBlank(),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = currentScrubMonth,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

            // Floating Multi-Select Bulk Action Bar (Move to Locked Folder & Favorite)
            androidx.compose.animation.AnimatedVisibility(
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
                        .testTag("photos_bulk_action_bar")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        val localPendingSelected = selectedItems.filter {
                            it.localUri.isNotBlank() && it.syncState == MediaSyncState.LOCAL_ONLY
                        }
                        if (localPendingSelected.isNotEmpty()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onBulkBackup(localPendingSelected)
                                        selectedMediaKeys = emptySet()
                                    }
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("photos_bulk_backup_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = "Back up selected items",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Back Up",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                        }
                        val cloudBackedSelected = selectedItems.filter { it.cloudBackupId.isNotBlank() }
                        if (cloudBackedSelected.isNotEmpty()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onBulkDownload(cloudBackedSelected)
                                        selectedMediaKeys = emptySet()
                                    }
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("photos_bulk_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Download selected originals",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Download",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onBulkMoveToLocked(selectedItems)
                                    selectedMediaKeys = emptySet()
                                }
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("photos_bulk_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Move to Locked Folder",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Lock",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onBulkToggleFavorite(selectedItems)
                                    selectedMediaKeys = emptySet()
                                }
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("photos_bulk_favorite_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FavoriteBorder,
                                contentDescription = "Toggle Favorite",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Favorite",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showBulkDeleteConfirm = true }
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("photos_bulk_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete selected items",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Delete",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            }
        }
    }

    if (showBulkDeleteConfirm && selectedItems.isNotEmpty()) {
        val localCount = selectedItems.count { it.localUri.isNotBlank() }
        val cloudCount = selectedItems.count { it.cloudBackupId.isNotBlank() }
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Delete ${selectedItems.size} item(s)?") },
            text = {
                Text(
                    buildString {
                        if (localCount > 0) append("$localCount phone copy(s) will be removed via Android MediaStore. ")
                        if (cloudCount > 0) append("$cloudCount cloud backup(s) will move to Trash (30 days).")
                    }.trim()
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        val toDelete = selectedItems.toList()
                        showBulkDeleteConfirm = false
                        selectedMediaKeys = emptySet()
                        onBulkDelete(toDelete)
                    },
                    modifier = Modifier.testTag("photos_bulk_delete_confirm")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Daily Auto-Backup Rules Bottom Sheet
    if (showAutoBackupSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAutoBackupSheet = false },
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
                Text(
                    text = "Daily Photo Auto-Backup",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Automatically save new photos & videos privately in the background without creating duplicates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val isNightlyPresetActive =
                    settings.photoBackupSchedule == PhotoBackupSchedule.DAILY &&
                        settings.photoBackupWifiOnly &&
                        settings.photoBackupChargingOnly &&
                        settings.photoBackupBatteryNotLow
                Surface(
                    onClick = {
                        onUpdatePhotoSchedule(PhotoBackupSchedule.DAILY)
                        onUpdatePhotoWifiOnly(true)
                        onUpdatePhotoChargingOnly(true)
                        onUpdatePhotoBatteryNotLow(true)
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isNightlyPresetActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photos_nightly_preset_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = if (isNightlyPresetActive) Icons.Rounded.CheckCircle else Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Nightly • Wi-Fi + Charging",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Set-and-forget daily backup while plugged in on Wi-Fi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (isNightlyPresetActive) "Active" else "Apply",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text("Schedule", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    PhotoBackupSchedule.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.photoBackupSchedule == preset,
                            onClick = { onUpdatePhotoSchedule(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }

                RuleToggleRow("Wi-Fi only", "Pause uploads on metered cellular data", settings.photoBackupWifiOnly, onUpdatePhotoWifiOnly)
                RuleToggleRow("While charging only", "Protect battery during large video uploads", settings.photoBackupChargingOnly, onUpdatePhotoChargingOnly)
                RuleToggleRow("Battery not low", "Pause when battery saver level is reached", settings.photoBackupBatteryNotLow, onUpdatePhotoBatteryNotLow)

                val activeFolders = remember(settings.photoBackupFoldersCsv) {
                    settings.photoBackupFoldersCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                }
                val availableFolders = listOf("Camera", "Screenshots", "Pictures", "Movies", "WhatsApp", "Download")
                Text("Included Folders", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    availableFolders.forEach { folder ->
                        val isOn = activeFolders.any { it.equals(folder, ignoreCase = true) }
                        FilterChip(
                            selected = isOn,
                            onClick = {
                                val next = activeFolders.toMutableSet()
                                if (isOn) next.removeAll { it.equals(folder, ignoreCase = true) } else next.add(folder)
                                onUpdatePhotoFolders(next.joinToString(","))
                            },
                            label = { Text(folder) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showAutoBackupSheet = false },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Done") }
                    Button(
                        onClick = {
                            showAutoBackupSheet = false
                            onTriggerBackupNow()
                        },
                        enabled = settings.telegramLinked,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Back Up Now") }
                }
            }
        }
    }

    // Safe "Free Up Space" Bottom Sheet
    if (showFreeSpaceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFreeSpaceSheet = false },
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
                Text(
                    text = "Free Up Device Space",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Removes phone copies of photos and videos already safely backed up. You can still view them anytime from the cloud.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = Formatters.formatBytes(recoverableBytes),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${backedUpLocalItems.size} verified backed-up item(s) eligible to remove locally",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showFreeSpaceSheet = false },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            showFreeSpaceSheet = false
                            onRequestFreeUpSpace(backedUpLocalItems)
                        },
                        enabled = backedUpLocalItems.isNotEmpty(),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Free Up Space") }
                }
            }
        }
    }
}

@Composable
private fun RuleToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

fun filterMediaForAlbum(
    mediaItems: List<GalleryMediaEntity>,
    albumFilter: PhotoAlbumFilter
): List<GalleryMediaEntity> = when (albumFilter) {
    PhotoAlbumFilter.ALL -> mediaItems
    PhotoAlbumFilter.CAMERA -> mediaItems.filter { item ->
        val isScreenshot = isScreenshotMedia(item)
        !isScreenshot && (
            item.bucketName.contains("camera", ignoreCase = true) ||
                item.localPath.contains("/dcim/camera", ignoreCase = true)
            )
    }
    PhotoAlbumFilter.VIDEOS -> mediaItems.filter { item ->
        item.isVideo || item.mimeType.startsWith("video/", ignoreCase = true)
    }
    PhotoAlbumFilter.SCREENSHOTS -> mediaItems.filter(::isScreenshotMedia)
    PhotoAlbumFilter.WHATSAPP -> mediaItems.filter(::isWhatsAppMedia)
    PhotoAlbumFilter.FAVORITES -> mediaItems.filter { it.isFavorite }
    PhotoAlbumFilter.CLOUD_ONLY -> mediaItems.filter { it.syncState == MediaSyncState.CLOUD_ONLY }
}

private fun isScreenshotMedia(item: GalleryMediaEntity): Boolean {
    return item.bucketName.contains("screenshot", ignoreCase = true) ||
        item.localPath.contains("screenshot", ignoreCase = true) ||
        item.displayName.startsWith("Screenshot", ignoreCase = true) ||
        item.displayName.startsWith("Screen_Recording", ignoreCase = true)
}

private fun isWhatsAppMedia(item: GalleryMediaEntity): Boolean {
    return item.bucketName.contains("whatsapp", ignoreCase = true) ||
        item.localPath.contains("whatsapp", ignoreCase = true) ||
        item.displayName.contains("-WA", ignoreCase = true)
}

private fun buildTimelineSlots(filtered: List<GalleryMediaEntity>): List<TimelineSlot> {
    val fmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    val todayFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
    val todayKey = todayFmt.format(Date())
    val grouped = filtered.groupBy { entity ->
        val ts = entity.dateTakenMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        if (todayFmt.format(Date(ts)) == todayKey) "Today" else fmt.format(Date(ts))
    }
    val slots = ArrayList<TimelineSlot>(filtered.size + grouped.size)
    var runningIndex = 0
    for ((header, items) in grouped) {
        slots += TimelineSlot.Header(header, items.size, items.map { it.mediaKey })
        for (item in items) {
            slots += TimelineSlot.MediaTile(item, runningIndex++)
        }
    }
    return slots
}
