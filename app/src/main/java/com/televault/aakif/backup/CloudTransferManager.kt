package com.televault.aakif.backup

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class TransferDirection {
    BACKUP,
    RESTORE
}

enum class TransferQueueStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    FAILED,
    COMPLETED
}

data class RestoreQueueEntry(
    val backupId: String,
    val title: String,
    val manifest: CloudBackupManifest,
    val selectedCategories: Set<CloudBackupCategory>,
    val specificEntryPaths: Set<String>? = null,
    val settingsSelection: SystemSettingsRestoreSelection? = null,
    val status: TransferQueueStatus = TransferQueueStatus.QUEUED,
    val completedParts: Int = 0,
    val totalParts: Int = manifest.parts.size,
    val processedBytes: Long = 0L,
    val totalBytes: Long = manifest.totalEncryptedBytes,
    val progressFraction: Float = 0f,
    val errorMessage: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class TransferActionCapabilities(
    val canPause: Boolean,
    val canResume: Boolean,
    val canRetry: Boolean,
    val canCancel: Boolean
)

interface TransferCommandHandler {
    fun pauseActive()
    fun resumeActive()
    fun togglePauseActive()
    fun retryTransfer(id: String, direction: TransferDirection)
    fun retryAll()
    fun cancelActive()
}

/**
 * Unified coordinator for active backup & restore transfer queues, progress checkpointing,
 * and background notification action dispatch (Pause, Resume, Retry, Cancel).
 */
object CloudTransferManager {
    const val ACTION_PAUSE = "com.televault.aakif.action.TRANSFER_PAUSE"
    const val ACTION_RESUME = "com.televault.aakif.action.TRANSFER_RESUME"
    const val ACTION_RETRY = "com.televault.aakif.action.TRANSFER_RETRY"
    const val ACTION_CANCEL = "com.televault.aakif.action.TRANSFER_CANCEL"
    const val EXTRA_TRANSFER_ID = "extra_transfer_id"
    const val EXTRA_TRANSFER_DIRECTION = "extra_transfer_direction"

    private val _restoreQueue = MutableStateFlow<List<RestoreQueueEntry>>(emptyList())
    val restoreQueue: StateFlow<List<RestoreQueueEntry>> = _restoreQueue.asStateFlow()

    @Volatile
    private var commandHandler: TransferCommandHandler? = null

    fun registerHandler(handler: TransferCommandHandler) {
        commandHandler = handler
    }

    fun dispatchNotificationAction(
        action: String,
        transferId: String = "",
        directionName: String = ""
    ) {
        val handler = commandHandler ?: return
        val direction = TransferDirection.entries.firstOrNull { it.name == directionName }
            ?: TransferDirection.BACKUP
        when (action) {
            ACTION_PAUSE -> handler.pauseActive()
            ACTION_RESUME -> handler.resumeActive()
            ACTION_RETRY -> {
                if (transferId.isNotBlank()) {
                    handler.retryTransfer(transferId, direction)
                } else {
                    handler.retryAll()
                }
            }
            ACTION_CANCEL -> handler.cancelActive()
        }
    }

    fun enqueueOrActivateRestore(
        manifest: CloudBackupManifest,
        selectedCategories: Set<CloudBackupCategory>,
        specificEntryPaths: Set<String>?,
        settingsSelection: SystemSettingsRestoreSelection?
    ) {
        val now = System.currentTimeMillis()
        val displayTitle = manifest.originalFileName.ifBlank { manifest.backupId }
        _restoreQueue.update { current ->
            val existing = current.firstOrNull { it.backupId == manifest.backupId }
            val updated = if (existing != null) {
                existing.copy(
                    title = displayTitle,
                    manifest = manifest,
                    selectedCategories = selectedCategories,
                    specificEntryPaths = specificEntryPaths,
                    settingsSelection = settingsSelection,
                    status = TransferQueueStatus.RUNNING,
                    errorMessage = null,
                    updatedAtMillis = now
                )
            } else {
                RestoreQueueEntry(
                    backupId = manifest.backupId,
                    title = displayTitle,
                    manifest = manifest,
                    selectedCategories = selectedCategories,
                    specificEntryPaths = specificEntryPaths,
                    settingsSelection = settingsSelection,
                    status = TransferQueueStatus.RUNNING,
                    completedParts = 0,
                    totalParts = manifest.parts.size,
                    processedBytes = 0L,
                    totalBytes = manifest.totalEncryptedBytes,
                    progressFraction = 0f,
                    errorMessage = null,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            }
            listOf(updated) + current.filterNot { it.backupId == manifest.backupId }
        }
    }

    fun updateRestoreFromProgress(state: CloudBackupProgressState) {
        if (state.backupId.isBlank()) return
        val now = System.currentTimeMillis()
        _restoreQueue.update { current ->
            current.map { entry ->
                if (entry.backupId != state.backupId) {
                    entry
                } else {
                    val nextStatus = when {
                        state.stage == CloudTransferStage.COMPLETED -> TransferQueueStatus.COMPLETED
                        state.stage == CloudTransferStage.FAILED -> TransferQueueStatus.FAILED
                        state.isPaused || state.stage == CloudTransferStage.PAUSED -> TransferQueueStatus.PAUSED
                        state.isRunning -> TransferQueueStatus.RUNNING
                        else -> entry.status
                    }
                    entry.copy(
                        status = nextStatus,
                        completedParts = maxOf(entry.completedParts, state.completedParts),
                        totalParts = if (state.totalParts > 0) state.totalParts else entry.totalParts,
                        processedBytes = maxOf(entry.processedBytes, state.processedBytes),
                        totalBytes = if (state.totalBytes > 0L) state.totalBytes else entry.totalBytes,
                        progressFraction = state.progressFraction.coerceIn(0f, 1f),
                        errorMessage = if (state.isPaused) {
                            "Paused — tap Resume to continue"
                        } else if (state.stage == CloudTransferStage.FAILED) {
                            state.errorMessage
                        } else {
                            null
                        },
                        updatedAtMillis = now
                    )
                }
            }
        }
    }

    fun markRestorePaused(backupId: String, reason: String? = null) {
        if (backupId.isBlank()) return
        val now = System.currentTimeMillis()
        _restoreQueue.update { current ->
            current.map { entry ->
                if (entry.backupId == backupId && entry.status != TransferQueueStatus.COMPLETED) {
                    entry.copy(
                        status = TransferQueueStatus.PAUSED,
                        errorMessage = reason ?: "Paused — tap Resume to continue",
                        updatedAtMillis = now
                    )
                } else {
                    entry
                }
            }
        }
    }

    fun markRestoreFailed(backupId: String, errorMessage: String?) {
        if (backupId.isBlank()) return
        val now = System.currentTimeMillis()
        _restoreQueue.update { current ->
            current.map { entry ->
                if (entry.backupId == backupId && entry.status != TransferQueueStatus.COMPLETED) {
                    entry.copy(
                        status = TransferQueueStatus.FAILED,
                        errorMessage = errorMessage?.takeIf { it.isNotBlank() } ?: "Restore interrupted — tap Retry to resume",
                        updatedAtMillis = now
                    )
                } else {
                    entry
                }
            }
        }
    }

    fun markRestoreCompleted(backupId: String) {
        if (backupId.isBlank()) return
        val now = System.currentTimeMillis()
        _restoreQueue.update { current ->
            current.map { entry ->
                if (entry.backupId == backupId) {
                    entry.copy(
                        status = TransferQueueStatus.COMPLETED,
                        completedParts = entry.totalParts,
                        processedBytes = entry.totalBytes,
                        progressFraction = 1f,
                        errorMessage = null,
                        updatedAtMillis = now
                    )
                } else {
                    entry
                }
            }
        }
    }

    fun getRestoreEntry(backupId: String): RestoreQueueEntry? {
        return _restoreQueue.value.firstOrNull { it.backupId == backupId }
    }

    fun removeRestore(backupId: String) {
        _restoreQueue.update { current -> current.filterNot { it.backupId == backupId } }
    }

    fun clearAllForTests() {
        _restoreQueue.value = emptyList()
        commandHandler = null
    }

    fun capabilitiesForProgress(state: CloudBackupProgressState): TransferActionCapabilities {
        val isFailed = state.stage == CloudTransferStage.FAILED
        return TransferActionCapabilities(
            canPause = state.isRunning && !state.isPaused && !isFailed,
            canResume = state.isRunning && state.isPaused && !isFailed,
            canRetry = !state.isRunning && isFailed,
            canCancel = state.isRunning
        )
    }
}
