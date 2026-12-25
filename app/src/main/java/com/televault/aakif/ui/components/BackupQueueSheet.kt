package com.televault.aakif.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupQueueBottomSheet(
    cloudProgress: CloudBackupProgressState,
    backupRuns: List<CloudBackupRunEntity>,
    restoreQueue: List<RestoreQueueEntry> = emptyList(),
    onTogglePause: () -> Unit,
    onCancelActive: () -> Unit,
    onRetryAll: () -> Unit,
    onRetryRun: (CloudBackupRunEntity) -> Unit,
    onDismissRun: (CloudBackupRunEntity) -> Unit,
    onRestoreRun: (CloudBackupRunEntity) -> Unit = {},
    onRetryRestore: (RestoreQueueEntry) -> Unit = {},
    onDismissRestore: (RestoreQueueEntry) -> Unit = {},
    onRetryFailedBanner: () -> Unit = onRetryAll,
    onDismissFailedBanner: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val activeId = cloudProgress.backupId
    val attentionRestores = restoreQueue.filter {
        (it.status == TransferQueueStatus.FAILED ||
            it.status == TransferQueueStatus.PAUSED ||
            it.status == TransferQueueStatus.QUEUED) &&
            (!cloudProgress.isRunning || it.backupId != activeId)
    }
    val completedRestores = restoreQueue.filter { it.status == TransferQueueStatus.COMPLETED }.take(4)

    val attentionRuns = backupRuns.filter {
        (it.status == "FAILED" || it.status == "PAUSED" || it.status == "IN_PROGRESS") &&
            (!cloudProgress.isRunning || it.backupId != activeId)
    }
    val completedRuns = backupRuns.filter { it.status == "COMPLETED" }.take(6)

    val totalAttentionCount = attentionRestores.size + attentionRuns.size
    val showBanner = cloudProgress.isRunning || cloudProgress.stage == CloudTransferStage.FAILED

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Transfer Queue & Restore",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            cloudProgress.isRunning && cloudProgress.isPaused ->
                                "Paused • Tap Resume to continue"
                            cloudProgress.isRunning && cloudProgress.etaSeconds > 0L ->
                                "${cloudProgress.stage.label} • ETA ${Formatters.formatEta(cloudProgress.etaSeconds)}"
                            cloudProgress.isRunning -> "Transfer in progress"
                            totalAttentionCount > 0 -> "$totalAttentionCount transfer(s) paused or need retry"
                            else -> "All backups & restores up to date"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!cloudProgress.isRunning && totalAttentionCount > 0) {
                    Button(
                        onClick = onRetryAll,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("queue_retry_all_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry All", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (showBanner) {
                CloudLiveProgressBanner(
                    state = cloudProgress,
                    onTogglePause = onTogglePause,
                    onCancel = onCancelActive,
                    onRetry = onRetryFailedBanner,
                    onDismiss = onDismissFailedBanner
                )
            }

            if (totalAttentionCount == 0 && completedRuns.isEmpty() && completedRestores.isEmpty() && !showBanner) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No queued backups or restores yet. Tap Back Up Now or pick any cloud backup to restore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                ) {
                    if (attentionRestores.isNotEmpty()) {
                        item(key = "hdr_restore_attention") {
                            Text(
                                text = "Restore Queue (Paused & Retry)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(attentionRestores, key = { "rest_${it.backupId}" }) { item ->
                            val isFailed = item.status == TransferQueueStatus.FAILED
                            val tint = if (isFailed) MaterialTheme.colorScheme.error else AmberBadge
                            val totalParts = item.totalParts.coerceAtLeast(1)
                            val frac = item.progressFraction.coerceIn(0f, 1f)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = tint.copy(alpha = 0.1f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(tint.copy(alpha = 0.18f))
                                        ) {
                                            Icon(
                                                imageVector = if (isFailed) Icons.Rounded.ErrorOutline else Icons.Rounded.CloudDownload,
                                                contentDescription = null,
                                                tint = tint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Restore • ${item.title}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = item.errorMessage?.takeIf { it.isNotBlank() }
                                                    ?: "${item.completedParts}/$totalParts parts • ${Formatters.formatBytes(item.totalBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TextButton(
                                            onClick = { onRetryRestore(item) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("queue_retry_restore_${item.backupId}")
                                        ) {
                                            Text(
                                                text = if (isFailed) "Retry" else "Resume",
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDismissRestore(item) },
                                            modifier = Modifier.testTag("queue_dismiss_restore_${item.backupId}")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Remove restore from queue",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { frac },
                                        color = tint,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        strokeCap = StrokeCap.Round,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(end = 8.dp)
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                }
                            }
                        }
                    }

                    if (attentionRuns.isNotEmpty()) {
                        item(key = "hdr_attention") {
                            Text(
                                text = "Backup Queue (Paused & Needs Retry)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(attentionRuns, key = { "att_${it.backupId}" }) { run ->
                            val isFailed = run.status == "FAILED"
                            val tint = if (isFailed) MaterialTheme.colorScheme.error else AmberBadge
                            val totalParts = run.totalPartsCount.coerceAtLeast(1)
                            val partFraction = (run.uploadedPartsCount.toFloat() / totalParts.toFloat()).coerceIn(0f, 1f)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = tint.copy(alpha = 0.1f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(tint.copy(alpha = 0.18f))
                                        ) {
                                            Icon(
                                                imageVector = if (isFailed) Icons.Rounded.ErrorOutline else Icons.Rounded.PauseCircleOutline,
                                                contentDescription = null,
                                                tint = tint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = run.originalFileName.ifBlank { run.backupId },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = run.errorMessage?.takeIf { it.isNotBlank() }
                                                    ?: "${run.uploadedPartsCount}/$totalParts parts uploaded • ${Formatters.formatBytes(run.plainSizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TextButton(
                                            onClick = { onRetryRun(run) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("queue_retry_run_${run.backupId}")
                                        ) {
                                            Text(
                                                text = if (isFailed) "Retry" else "Resume",
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        IconButton(onClick = { onDismissRun(run) }) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Remove from queue",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { partFraction },
                                        color = tint,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        strokeCap = StrokeCap.Round,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(end = 8.dp)
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                }
                            }
                        }
                    }

                    if (completedRestores.isNotEmpty()) {
                        item(key = "hdr_completed_restores") {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Recent Restores",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(completedRestores, key = { "done_rest_${it.backupId}" }) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MintSuccess,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Restored • ${item.title}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${Formatters.formatBytes(item.totalBytes)} • ${Formatters.formatTimestamp(item.updatedAtMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDismissRestore(item) }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Clear completed restore",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (completedRuns.isNotEmpty()) {
                        item(key = "hdr_completed") {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Recent Completed Backups",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(completedRuns, key = { "done_${it.backupId}" }) { run ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MintSuccess,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = run.originalFileName.ifBlank { "Device Backup" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${Formatters.formatBytes(run.plainSizeBytes)} • ${Formatters.formatTimestamp(run.createdAtMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = { onRestoreRun(run) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("queue_restore_run_${run.backupId}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.SettingsBackupRestore,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Restore", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
