package com.televault.aakif.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.BrandBlue
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.ui.theme.VioletAccent
import com.televault.aakif.util.Formatters
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Immutable
data class StorageBreakdown(
    val videosBytes: Long = 0L,
    val photosBytes: Long = 0L,
    val documentsBytes: Long = 0L,
    val backupsBytes: Long = 0L
) {
    val totalBytes: Long
        get() = videosBytes + photosBytes + documentsBytes + backupsBytes
}

private enum class StorageSlice(
    val label: String,
    val color: Color,
    val icon: ImageVector
) {
    VIDEOS("Videos", VioletAccent, Icons.Rounded.Videocam),
    PHOTOS("Photos", MintSuccess, Icons.Rounded.Image),
    DOCUMENTS("Documents", AmberBadge, Icons.Rounded.Description),
    BACKUPS("System Backups", BrandBlue, Icons.Rounded.Backup)
}

private val VIDEO_EXTS = setOf("mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v")
private val PHOTO_EXTS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "dng", "raw")
private val DOC_EXTS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml", "epub", "rtf")

fun computeStorageBreakdown(
    cloudEntries: List<CloudVaultEntryEntity>,
    localBackupBytes: Long
): StorageBreakdown {
    var videos = 0L
    var photos = 0L
    var documents = 0L
    var backups = localBackupBytes.coerceAtLeast(0L)

    cloudEntries.forEach { entry ->
        if (entry.isTrashed) return@forEach
        val size = entry.totalPlainSizeBytes.coerceAtLeast(0L)
        if (size == 0L) return@forEach
        val mime = entry.mimeType.lowercase()
        val ext = entry.originalFileName.substringAfterLast('.', "").lowercase()
        val cat = entry.categoryId.uppercase()

        when {
            mime.startsWith("video/") || ext in VIDEO_EXTS || cat.contains("VIDEO") -> videos += size
            mime.startsWith("image/") || ext in PHOTO_EXTS || cat.contains("PHOTO") || cat.contains("IMAGE") -> photos += size
            mime.startsWith("text/") ||
                mime == "application/pdf" ||
                mime.contains("word") ||
                mime.contains("spreadsheet") ||
                mime.contains("presentation") ||
                mime.contains("document") ||
                ext in DOC_EXTS ||
                cat.contains("DOC") -> documents += size
            else -> backups += size
        }
    }

    return StorageBreakdown(
        videosBytes = videos,
        photosBytes = photos,
        documentsBytes = documents,
        backupsBytes = backups
    )
}

private fun formatExactPercent(bytes: Long, total: Long): String {
    if (total <= 0L || bytes <= 0L) return "0.0%"
    val pct = bytes.toDouble() * 100.0 / total.toDouble()
    return String.format(Locale.US, "%.1f%%", pct)
}

private fun formatExactBytes(bytes: Long): String =
    "${NumberFormat.getIntegerInstance().format(bytes.coerceAtLeast(0L))} bytes"

@Composable
fun StorageBreakdownChart(
    breakdown: StorageBreakdown,
    animationsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    var selectedSlice by remember { mutableStateOf<StorageSlice?>(null) }

    val sweepProgress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    LaunchedEffect(breakdown.totalBytes, animationsEnabled) {
        if (!animationsEnabled) {
            sweepProgress.snapTo(1f)
        } else {
            sweepProgress.snapTo(0f)
            sweepProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 520,
                    easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
                )
            )
        }
    }

    val total = breakdown.totalBytes
    val values = remember(breakdown) {
        mapOf(
            StorageSlice.VIDEOS to breakdown.videosBytes,
            StorageSlice.PHOTOS to breakdown.photosBytes,
            StorageSlice.DOCUMENTS to breakdown.documentsBytes,
            StorageSlice.BACKUPS to breakdown.backupsBytes
        )
    }
    val nonZeroSlices = remember(values) {
        StorageSlice.entries.filter { (values[it] ?: 0L) > 0L }
    }
    val sliceAngles = remember(nonZeroSlices, values, total) {
        if (total <= 0L || nonZeroSlices.isEmpty()) emptyList()
        else {
            var cursor = -90f
            nonZeroSlices.map { slice ->
                val sweep = ((values[slice] ?: 0L).toFloat() / total.toFloat()) * 360f
                val start = cursor
                cursor += sweep
                Triple(slice, start, sweep)
            }
        }
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val surfaceColor = MaterialTheme.colorScheme.surface

    val accessibilitySummary = remember(breakdown, total) {
        if (total == 0L) "Storage usage pie chart: no data recorded yet"
        else "Storage breakdown pie chart: Videos ${Formatters.formatBytes(breakdown.videosBytes)}, " +
            "Photos ${Formatters.formatBytes(breakdown.photosBytes)}, " +
            "Documents ${Formatters.formatBytes(breakdown.documentsBytes)}, " +
            "System Backups ${Formatters.formatBytes(breakdown.backupsBytes)}"
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("storage_breakdown_chart")
            .semantics { contentDescription = accessibilitySummary }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Storage Breakdown",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (total > 0L) "Tap a pie slice or category for exact usage" else "No backed-up files yet",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            ) {
                Text(
                    text = Formatters.formatBytes(total),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Interactive native Pie Chart with slice pop-out on tap
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .size(176.dp)
                    .pointerInput(sliceAngles) {
                        detectTapGestures { tap ->
                            if (sliceAngles.isEmpty()) return@detectTapGestures
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = tap.x - cx
                            val dy = tap.y - cy
                            val radius = minOf(size.width, size.height) / 2f
                            if (hypot(dx, dy) > radius) {
                                selectedSlice = null
                                return@detectTapGestures
                            }
                            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            // Normalize to [-90, 270) matching our startAngle = -90f
                            if (angle < -90f) angle += 360f
                            val hit = sliceAngles.firstOrNull { (_, start, sweep) ->
                                angle >= start && angle < start + sweep
                            }?.first
                            selectedSlice = if (hit == selectedSlice) null else hit
                        }
                    }
            ) {
                val popOut = 8.dp.toPx()
                val pieDiameter = minOf(size.width, size.height) - popOut * 2f
                val baseTopLeft = Offset(
                    (size.width - pieDiameter) / 2f,
                    (size.height - pieDiameter) / 2f
                )
                val pieSize = Size(pieDiameter, pieDiameter)

                if (total <= 0L || sliceAngles.isEmpty()) {
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = true,
                        topLeft = baseTopLeft,
                        size = pieSize
                    )
                } else {
                    val progress = sweepProgress.value
                    val maxAngle = 360f * progress
                    val dividerWidth = 2.dp.toPx()

                    sliceAngles.forEach { (slice, startAngle, fullSweep) ->
                        val relativeStart = startAngle - (-90f)
                        if (relativeStart >= maxAngle) return@forEach
                        val animatedSweep = (maxAngle - relativeStart).coerceAtMost(fullSweep)
                        if (animatedSweep <= 0.2f) return@forEach

                        val isSelected = selectedSlice == slice
                        val isHighlighted = selectedSlice == null || isSelected
                        val midRad = ((startAngle + fullSweep / 2f) * (PI / 180.0))
                        val offset = if (isSelected && sliceAngles.size > 1) {
                            Offset(
                                x = (cos(midRad) * popOut).toFloat(),
                                y = (sin(midRad) * popOut).toFloat()
                            )
                        } else Offset.Zero
                        val sliceTopLeft = baseTopLeft + offset

                        drawArc(
                            color = if (isHighlighted) slice.color else slice.color.copy(alpha = 0.28f),
                            startAngle = startAngle,
                            sweepAngle = animatedSweep,
                            useCenter = true,
                            topLeft = sliceTopLeft,
                            size = pieSize
                        )

                        if (sliceAngles.size > 1) {
                            drawArc(
                                color = surfaceColor,
                                startAngle = startAngle,
                                sweepAngle = animatedSweep,
                                useCenter = true,
                                topLeft = sliceTopLeft,
                                size = pieSize,
                                style = Stroke(width = dividerWidth)
                            )
                        }
                    }
                }
            }
        }

        // Exact detail callout pill when a slice is selected
        AnimatedVisibility(visible = selectedSlice != null) {
            selectedSlice?.let { slice ->
                val bytes = values[slice] ?: 0L
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = slice.color.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("storage_selected_callout")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(slice.color)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = slice.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = formatExactBytes(bytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatBytes(bytes),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = slice.color
                            )
                            Text(
                                text = formatExactPercent(bytes, total),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Compact proportional stacked bar
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(trackColor)
        ) {
            if (total > 0L) {
                val p = sweepProgress.value
                nonZeroSlices.forEach { slice ->
                    val weight = ((values[slice] ?: 0L).toFloat() / total.toFloat()).coerceAtLeast(0.01f)
                    val alpha = if (selectedSlice == null || selectedSlice == slice) 1f else 0.25f
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .height(8.dp)
                            .background(slice.color.copy(alpha = alpha * (0.4f + 0.6f * p)))
                    )
                }
            }
        }

        // Interactive 2x2 legend grid with exact size & percentage
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StorageSlice.entries.chunked(2).forEach { pair ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    pair.forEach { slice ->
                        val bytes = values[slice] ?: 0L
                        val percentText = formatExactPercent(bytes, total)
                        val isSelected = selectedSlice == slice
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                slice.color.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedSlice = if (isSelected) null else slice
                                }
                                .testTag("storage_slice_${slice.name.lowercase()}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(slice.color.copy(alpha = 0.16f))
                                ) {
                                    Icon(
                                        imageVector = slice.icon,
                                        contentDescription = null,
                                        tint = slice.color,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = slice.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.formatBytes(bytes)} • $percentText",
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
            }
        }
    }
}
