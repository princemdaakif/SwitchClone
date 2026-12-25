package com.televault.aakif.system

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import com.televault.aakif.BuildConfig
import com.televault.aakif.R
import com.televault.aakif.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileNotFoundException

/**
 * Exposes TeleVault Cloud Drive files natively inside Android's system file picker (SAF),
 * allowing apps like WhatsApp, Gmail, and browsers to attach pinned/offline cloud files directly.
 */
class TeleVaultDocumentsProvider : DocumentsProvider() {

    companion object {
        const val AUTHORITY = "${BuildConfig.APPLICATION_ID}.documents"
        private const val ROOT_ID = "televault_root"
        private const val DOC_ROOT = "root"

        private val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_FLAGS,
            Root.COLUMN_ICON,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_DOCUMENT_ID
        )

        private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
            Document.COLUMN_SIZE
        )
    }

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        result.newRow().apply {
            add(Root.COLUMN_ROOT_ID, ROOT_ID)
            add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY)
            add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
            add(Root.COLUMN_TITLE, "TeleVault")
            add(Root.COLUMN_SUMMARY, "Cloud Drive")
            add(Root.COLUMN_DOCUMENT_ID, DOC_ROOT)
        }
        return result
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        if (documentId == DOC_ROOT) {
            result.newRow().apply {
                add(Document.COLUMN_DOCUMENT_ID, DOC_ROOT)
                add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
                add(Document.COLUMN_DISPLAY_NAME, "TeleVault")
                add(Document.COLUMN_LAST_MODIFIED, System.currentTimeMillis())
                add(Document.COLUMN_FLAGS, 0)
                add(Document.COLUMN_SIZE, 0L)
            }
            return result
        }
        val ctx = context ?: return result
        val entry = runBlocking {
            AppDatabase.getInstance(ctx).cloudVaultDao().getById(documentId)
        } ?: return result
        addEntryRow(result, entry.backupId, entry.originalFileName, entry.mimeType, entry.dateModifiedMillis, entry.totalPlainSizeBytes)
        return result
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        if (parentDocumentId != DOC_ROOT) return result
        val ctx = context ?: return result
        val entries = runBlocking {
            AppDatabase.getInstance(ctx).cloudVaultDao().getActiveEntriesList()
        }.filter { it.isAvailableOffline && it.offlineLocalPath.isNotBlank() && File(it.offlineLocalPath).exists() }
        entries.forEach { entry ->
            addEntryRow(result, entry.backupId, entry.originalFileName, entry.mimeType, entry.dateModifiedMillis, entry.totalPlainSizeBytes)
        }
        return result
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?
    ): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException("Context unavailable")
        val entry = runBlocking {
            AppDatabase.getInstance(ctx).cloudVaultDao().getById(documentId)
        } ?: throw FileNotFoundException("Cloud entry not found: $documentId")
        val file = File(entry.offlineLocalPath)
        if (!file.exists()) {
            throw FileNotFoundException("Pin this file offline inside TeleVault before opening externally.")
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun addEntryRow(
        cursor: MatrixCursor,
        docId: String,
        name: String,
        mime: String,
        modified: Long,
        size: Long
    ) {
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, docId)
            add(Document.COLUMN_MIME_TYPE, mime.ifBlank { "application/octet-stream" })
            add(Document.COLUMN_DISPLAY_NAME, name)
            add(Document.COLUMN_LAST_MODIFIED, modified)
            add(Document.COLUMN_FLAGS, 0)
            add(Document.COLUMN_SIZE, size)
        }
    }
}
