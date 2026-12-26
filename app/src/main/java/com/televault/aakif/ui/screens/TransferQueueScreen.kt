package com.televault.aakif.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.CloudTransferStage
import com.televault.aakif.backup.RestoreQueueEntry
import com.televault.aakif.backup.TransferQueueStatus
import com.televault.aakif.data.local.CloudBackupRunEntity
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters

/**
 * Dedicated full-screen live transfer queue with real-time throughput tracking,
 * rolling sparkline, explicit Pause/Resume/Cancel controls, and queued/completed history.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferQueueScreen(
    cloudProgress: CloudBackupProgressState,
    backupRuns: List<CloudBackupRunEntity>,
    restoreQueue: List<RestoreQueueEntry>,
    onTogglePause: () -> Unit,
    onCancelActive: () -> Unit,
    onRetryAll: () -> Unit,
    onRetryRun: (CloudBackupRunEntity) -> Unit,
    onDismissRun: (CloudBackupRunEntity) -> Unit,
    onRestoreRun: (CloudBackupRunEntity) -> Unit,
    onRetryRestore: (RestoreQueueEntry) -> Unit,
    onDismissRestore: (RestoreQueueEntry) -> Unit,
    onRetryFailedBanner: () -> Unit,
    onDismissFailedBanner: () -> Unit,
    onBack: () -> Unit
) {
    val activeId = cloudProgress.backupId
    val attentionRestores = remember(restoreQueue, cloudProgress.isRunning, activeId) {
        restoreQueue.filter {
            (it.status == TransferQueueStatus.FAILED ||
                it.status == TransferQueueStatus.PAUSED ||
                it.status == TransferQueueStatus.QUEUED) &&
                (!cloudProgress.isRunning || it.backupId != activeId)
        }
    }
    val completedRestores = remember(restoreQueue) {
        restoreQueue.filter { it.status == TransferQueueStatus.COMPLETED }.take(12)
    }
    val attentionRuns = remember(backupRuns, cloudProgress.isRunning, activeId) {
        backupRuns.filter {
            (it.status == "FAILED" || it.status == "PAUSED" || it.status == "IN_PROGRESS") &&
                (!cloudProgress.isRunning || it.backupId != activeId)
        }
    }
    val completedRuns = remember(backupRuns) {
        backupRuns.filter { it.status == "COMPLETED" }.take(15)
    }

    val totalAttentionCount = attentionRestores.size + attentionRuns.size
    val hasActiveOrFailed = cloudProgress.isRunning || cloudProgress.stage == CloudTransferStage.FAILED

    val speedSamples = remember { mutableStateListOf<Float>() }
    LaunchedEffect(
        cloudProgress.isRunning,
        cloudProgress.isPaused,
        cloudProgress.speedBytesPerSec,
        cloudProgress.processedBytes
    ) {
        if (cloudProgress.isRunning) {
            val sample = if (cloudProgress.isPaused) 0f else cloudProgress.speedBytesPerSec.coerceAtLeast(0L).toFloat()
            if (speedSamples.isEmpty() || sample > 0f || cloudProgress.isPaused) {
                speedSamples.add(sample)
                if (speedSamples.size > 32) {
                    speedSamples.removeAt(0)
                }
            }
        }
    }

    val hairlineBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("transfer_queue_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Transfer Queue",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                cloudProgress.isRunning && cloudProgress.isPaused -> "Paused"
                                cloudProgress.isRunning && cloudProgress.etaSeconds > 0L ->
                                    "${cloudProgress.stage.label} • ETA ${Formatters.formatEta(cloudProgress.etaSeconds)}"
                                cloudProgress.isRunning -> "Active transfer"
                                totalAttentionCount > 0 -> "$totalAttentionCount waiting or paused"
                                else -> "Idle"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (!cloudProgress.isRunning && totalAttentionCount > 0) {
                        TextButton(
                            onClick = onRetryAll,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("transfer_queue_retry_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Retry All", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .navigationBarsPadding()
            ) {
                // 1. Live Speed Tracking & Active Controls Card
                item(key = "active_speed_card") {
                    ActiveTransferSpeedCard(
                        state = cloudProgress,
                        samples = speedSamples.toList(),
                        queuedCount = totalAttentionCount,
                        hasActiveOrFailed = hasActiveOrFailed,
                        border = hairlineBorder,
                        onTogglePause = onTogglePause,
                        onCancel = onCancelActive,
                        onRetry = onRetryFailedBanner,
                        onDismissFailed = onDismissFailedBanner
                    )
                }

                // 2. Restore Queue (Paused / Failed / Queued)
                if (attentionRestores.isNotEmpty()) {
                    item(key = "hdr_pending_restores") {
                        SectionLabel("Restores needing attention (${attentionRestores.size})")
                    }
                    item(key = "list_pending_restores") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = hairlineBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                attentionRestores.forEachIndexed { idx, entry ->
                                    PendingRestoreRow(
                                        entry = entry,
                                        onRetry = { onRetryRestore(entry) },
                                        onDismiss = { onDismissRestore(entry) }
                                    )
                                    if (idx < attentionRestores.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                            modifier = Modifier.padding(start = 58.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Backup Queue (Paused / Failed / In Progress)
                if (attentionRuns.isNotEmpty()) {
                    item(key = "hdr_pending_backups") {
                        SectionLabel("Backups needing attention (${attentionRuns.size})")
                    }
                    item(key = "list_pending_backups") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = hairlineBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                attentionRuns.forEachIndexed { idx, run ->
                                    PendingBackupRow(
                                        run = run,
                                        onRetry = { onRetryRun(run) },
                                        onDismiss = { onDismissRun(run) }
                                    )
                                    if (idx < attentionRuns.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                            modifier = Modifier.padding(start = 58.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Empty queue hint when nothing is queued or completed
                if (!hasActiveOrFailed && totalAttentionCount == 0 && completedRestores.isEmpty() && completedRuns.isEmpty()) {
                    item(key = "queue_empty_hint") {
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
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "No queued transfers",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Uploads and restores will appear here with live speed, pause, and cancel controls.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 5. Completed Restores
                if (completedRestores.isNotEmpty()) {
                    item(key = "hdr_completed_restores") {
                        SectionLabel("Completed restores")
                    }
                    itemsIndexed(completedRestores, key = { _, item -> "done_rest_${item.backupId}" }) { idx, item ->
                        CompletedRowCard(
                            title = item.title,
                            subtitle = "${Formatters.formatBytes(item.totalBytes)} • ${Formatters.formatTimestamp(item.updatedAtMillis)}",
                            border = hairlineBorder,
                            trailingContent = {
                                IconButton(
                                    onClick = { onDismissRestore(item) },
                                    modifier = Modifier.testTag("tq_clear_restore_${item.backupId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        )
                    }
                }

                // 6. Completed Backups
                if (completedRuns.isNotEmpty()) {
                    item(key = "hdr_completed_backups") {
                        SectionLabel("Completed backups")
                    }
                    itemsIndexed(completedRuns, key = { _, run -> "done_run_${run.backupId}" }) { idx, run ->
                        CompletedRowCard(
                            title = run.originalFileName.ifBlank { "Device Backup" },
                            subtitle = "${Formatters.formatBytes(run.plainSizeBytes)} • ${Formatters.formatTimestamp(run.createdAtMillis)}",
                            border = hairlineBorder,
                            trailingContent = {
                                TextButton(
                                    onClick = { onRestoreRun(run) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tq_restore_run_${run.backupId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SettingsBackupRestore,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restore", fontWeight = FontWeight.Medium)
                                }
                            }
                        )
                    }
                }

                item(key = "tq_bottom_spacer") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun ActiveTransferSpeedCard(
    state: CloudBackupProgressState,
    samples: List<Float>,
    queuedCount: Int,
    hasActiveOrFailed: Boolean,
    border: BorderStroke,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDismissFailed: () -> Unit
) {
    val isFailed = state.stage == CloudTransferStage.FAILED && !state.isRunning
    val accent = when {
        isFailed -> MaterialTheme.colorScheme.error
        state.isPaused -> AmberBadge
        state.isRunning -> MaterialTheme.colorScheme.primary
        else -> MintSuccess
    }
    val peakBps = samples.maxOrNull()?.toLong() ?: state.speedBytesPerSec
    val speedLabel = when {
        state.isRunning && state.isPaused -> "Paused"
        state.isRunning && state.speedBytesPerSec > 0L -> "${Formatters.formatBytes(state.speedBytesPerSec)}/s"
        state.isRunning -> "Measuring…"
        else -> "0 B/s"
    }
    val etaLabel = when {
        state.isRunning && state.isPaused -> "Hold"
        state.isRunning && state.etaSeconds > 0L -> Formatters.formatEta(state.etaSeconds)
        state.isRunning -> "Calculating…"
        else -> "—"
    }
    val partsLabel = if (state.totalParts > 0) {
        "${state.completedParts}/${state.totalParts}"
    } else if (queuedCount > 0) {
        "$queuedCount queued"
    } else {
        "—"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transfer_queue_speed_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            // Speed Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = when {
                                isFailed -> Icons.Rounded.ErrorOutline
                                state.isRunning -> Icons.Rounded.Speed
                                else -> Icons.Rounded.CloudDone
                            },
                            contentDescription = "Transfer speed",
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                peakBps > 0L && state.isRunning -> "Peak ${Formatters.formatBytes(peakBps)}/s • 4× MTProto"
                                isFailed -> "Transfer interrupted"
                                state.isRunning -> "4× parallel MTProto streams"
                                else -> "Ready for transfers"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = when {
                        state.isRunning -> "${(state.progressFraction * 100f).toInt().coerceIn(0, 100)}%"
                        isFailed -> "Failed"
                        else -> "Idle"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }

            // Rolling Speed Sparkline
            val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    drawLine(gridColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
                    drawLine(gridColor, Offset(0f, h), Offset(w, h), strokeWidth = 1f)

                    val chartValues = when {
                        samples.size >= 2 -> samples
                        samples.size == 1 -> listOf(0f, samples[0])
                        else -> listOf(0f, 0f)
                    }
                    val maxVal = (chartValues.maxOrNull() ?: 0f).coerceAtLeast(1f)
                    val stepX = if (chartValues.size > 1) w / (chartValues.size - 1) else w

                    val linePath = Path()
                    val fillPath = Path()
                    var peakOffset = Offset(0f, h)
                    var peakValue = -1f

                    chartValues.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val norm = (v / maxVal).coerceIn(0f, 1f)
                        val y = h - (norm * (h * 0.88f))
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            val prevX = (idx - 1) * stepX
                            val prevNorm = (chartValues[idx - 1] / maxVal).coerceIn(0f, 1f)
                            val prevY = h - (prevNorm * (h * 0.88f))
                            val midX = (prevX + x) * 0.5f
                            linePath.cubicTo(midX, prevY, midX, y, x, y)
                            fillPath.cubicTo(midX, prevY, midX, y, x, y)
                        }
                        if (v >= peakValue && v > 0f) {
                            peakValue = v
                            peakOffset = Offset(x, y)
                        }
                    }
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.01f))
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = accent,
                        style = Stroke(width = 2.2f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    if (peakValue > 0f) {
                        drawCircle(color = accent.copy(alpha = 0.22f), radius = 5.5.dp.toPx(), center = peakOffset)
                        drawCircle(color = accent, radius = 2.75.dp.toPx(), center = peakOffset)
                    }
                }
            }

            // Metrics Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MetricCell("ETA", etaLabel, Modifier.weight(1f))
                MetricCell("Parts", partsLabel, Modifier.weight(1f))
                MetricCell(
                    "Transferred",
                    if (state.totalBytes > 0L) "${Formatters.formatBytes(state.processedBytes)} / ${Formatters.formatBytes(state.totalBytes)}" else "—",
                    Modifier.weight(1.4f)
                )
            }

            if (hasActiveOrFailed) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Active file info
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isDownload = state.operationLabel.contains("download", ignoreCase = true) ||
                            state.operationLabel.contains("restore", ignoreCase = true)
                        Icon(
                            imageVector = if (isDownload) Icons.Rounded.CloudDownload else Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = state.originalFileName.ifBlank { state.operationLabel.ifBlank { "Active transfer" } },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!state.errorMessage.isNullOrBlank()) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (state.phaseLabel.isNotBlank() || state.operationLabel.isNotBlank()) {
                        Text(
                            text = state.phaseLabel.ifBlank { state.operationLabel },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LinearProgressIndicator(
                        progress = { state.progressFraction.coerceIn(0f, 1f) },
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }

                // Explicit Pause / Resume & Cancel controls (or Retry / Dismiss when failed)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isFailed) {
                        Button(
                            onClick = onRetry,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("transfer_queue_retry_active_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onDismissFailed,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("transfer_queue_dismiss_failed_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dismiss", fontWeight = FontWeight.Medium)
                        }
                    } else {
                        Button(
                            onClick = onTogglePause,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isPaused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = if (state.isPaused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("transfer_queue_pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state.isPaused) "Resume" else "Pause",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("transfer_queue_cancel_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PendingRestoreRow(
    entry: RestoreQueueEntry,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val isFailed = entry.status == TransferQueueStatus.FAILED
    val tint = if (isFailed) MaterialTheme.colorScheme.error else AmberBadge
    val totalParts = entry.totalParts.coerceAtLeast(1)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (isFailed) Icons.Rounded.ErrorOutline else Icons.Rounded.CloudDownload,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.errorMessage?.takeIf { it.isNotBlank() }
                        ?: "Restore • ${entry.completedParts}/$totalParts parts • ${Formatters.formatBytes(entry.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tq_retry_restore_${entry.backupId}")
            ) {
                Text(if (isFailed) "Retry" else "Resume", fontWeight = FontWeight.SemiBold)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("tq_dismiss_restore_${entry.backupId}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove restore",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        LinearProgressIndicator(
            progress = { entry.progressFraction.coerceIn(0f, 1f) },
            color = tint,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
        )
    }
}

@Composable
private fun PendingBackupRow(
    run: CloudBackupRunEntity,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val isFailed = run.status == "FAILED"
    val tint = if (isFailed) MaterialTheme.colorScheme.error else AmberBadge
    val totalParts = run.totalPartsCount.coerceAtLeast(1)
    val frac = (run.uploadedPartsCount.toFloat() / totalParts.toFloat()).coerceIn(0f, 1f)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (isFailed) Icons.Rounded.ErrorOutline else Icons.Rounded.Pause,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = run.originalFileName.ifBlank { run.backupId },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = run.errorMessage?.takeIf { it.isNotBlank() }
                        ?: "${run.uploadedPartsCount}/$totalParts parts • ${Formatters.formatBytes(run.plainSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tq_retry_run_${run.backupId}")
            ) {
                Text(if (isFailed) "Retry" else "Resume", fontWeight = FontWeight.SemiBold)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("tq_dismiss_run_${run.backupId}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove backup",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        LinearProgressIndicator(
            progress = { frac },
            color = tint,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
        )
    }
}

@Composable
private fun CompletedRowCard(
    title: String,
    subtitle: String,
    border: BorderStroke,
    trailingContent: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = border,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MintSuccess,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            trailingContent()
        }
    }
}
