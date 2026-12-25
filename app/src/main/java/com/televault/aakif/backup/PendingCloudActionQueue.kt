package com.televault.aakif.backup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class PendingCloudAction(
    val id: String = UUID.randomUUID().toString(),
    val actionType: String = TYPE_DELETE_BACKUP,
    val backupId: String,
    val messageIds: List<Long> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        const val TYPE_DELETE_BACKUP = "DELETE_CLOUD_BACKUP"
    }
}

/**
 * Lightweight atomic JSON-backed queue for cloud deletes/mutations initiated while offline
 * or during transient network drops, replayed silently once connectivity resumes.
 */
object PendingCloudActionQueue {
    private const val FILE_NAME = "pending_cloud_actions.json"
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    internal fun queueFile(context: Context): File = File(context.filesDir, FILE_NAME)

    suspend fun enqueueDelete(
        context: Context,
        backupId: String,
        messageIds: List<Long>
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = queueFile(context)
            val current = readListLocked(file).toMutableList()
            if (current.none { it.actionType == PendingCloudAction.TYPE_DELETE_BACKUP && it.backupId == backupId }) {
                current += PendingCloudAction(
                    actionType = PendingCloudAction.TYPE_DELETE_BACKUP,
                    backupId = backupId,
                    messageIds = messageIds
                )
                writeListAtomicLocked(file, current)
            }
        }
    }

    suspend fun loadQueue(context: Context): List<PendingCloudAction> = withContext(Dispatchers.IO) {
        mutex.withLock { readListLocked(queueFile(context)) }
    }

    suspend fun flush(
        context: Context,
        telegramClient: TelegramCloudClient,
        backendUrl: String,
        sessionToken: String
    ): Int = withContext(Dispatchers.IO) {
        if (sessionToken.isBlank()) return@withContext 0
        val pending = mutex.withLock { readListLocked(queueFile(context)) }
        if (pending.isEmpty()) return@withContext 0

        val remaining = mutableListOf<PendingCloudAction>()
        var succeeded = 0
        for (action in pending) {
            when (action.actionType) {
                PendingCloudAction.TYPE_DELETE_BACKUP -> {
                    val res = telegramClient.deleteCloudBackup(
                        backendBaseUrl = backendUrl,
                        sessionToken = sessionToken,
                        backupId = action.backupId,
                        messageIds = action.messageIds
                    )
                    if (res.isSuccess) {
                        succeeded++
                    } else {
                        remaining += action
                    }
                }
            }
        }
        mutex.withLock {
            writeListAtomicLocked(queueFile(context), remaining)
        }
        succeeded
    }

    private fun readListLocked(file: File): List<PendingCloudAction> {
        if (!file.exists() || file.length() == 0L) return emptyList()
        return runCatching {
            json.decodeFromString<List<PendingCloudAction>>(file.readText())
        }.getOrDefault(emptyList())
    }

    private fun writeListAtomicLocked(file: File, items: List<PendingCloudAction>) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(items))
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
