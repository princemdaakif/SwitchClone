package com.example.data.clone

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.core.content.FileProvider
import com.example.permissions.PermissionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CloneContact(
    val displayName: String,
    val phones: List<String> = emptyList(),
    val emails: List<String> = emptyList()
)

@Serializable
data class CloneCallLogEntry(
    val number: String,
    val date: Long,
    val duration: Long,
    val type: Int,
    val cachedName: String? = null
)

@Serializable
data class CloneSmsEntry(
    val address: String,
    val body: String,
    val date: Long,
    val type: Int
)

object CloneDataHelpers {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    suspend fun exportContactsToJson(context: Context, outFile: File): Int = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasRuntimePermission(context, Manifest.permission.READ_CONTACTS)) {
            outFile.writeText("[]")
            return@withContext 0
        }

        val contacts = mutableListOf<CloneContact>()
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.Contacts._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            while (cursor.moveToNext()) {
                val contactId = cursor.getString(idIdx)
                val name = cursor.getString(nameIdx) ?: "Unnamed"
                val phones = mutableListOf<String>()
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                    "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                    arrayOf(contactId),
                    null
                )?.use { pCursor ->
                    val numIdx = pCursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (pCursor.moveToNext()) {
                        pCursor.getString(numIdx)?.let { phones += it }
                    }
                }
                val emails = mutableListOf<String>()
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
                    "${ContactsContract.CommonDataKinds.Email.CONTACT_ID} = ?",
                    arrayOf(contactId),
                    null
                )?.use { eCursor ->
                    val emailIdx = eCursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.ADDRESS)
                    while (eCursor.moveToNext()) {
                        eCursor.getString(emailIdx)?.let { emails += it }
                    }
                }
                contacts += CloneContact(name, phones.distinct(), emails.distinct())
            }
        }
        outFile.parentFile?.mkdirs()
        outFile.writeText(json.encodeToString(contacts))
        contacts.size
    }

    suspend fun importContactsFromJson(context: Context, inFile: File): Int = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasRuntimePermission(context, Manifest.permission.WRITE_CONTACTS)) {
            return@withContext 0
        }
        val contacts = runCatching {
            json.decodeFromString<List<CloneContact>>(inFile.readText())
        }.getOrDefault(emptyList())

        var imported = 0
        for (contact in contacts) {
            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build()
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(
                        ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                        contact.displayName
                    )
                    .build()
            )
            for (phone in contact.phones) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                        .withValue(
                            ContactsContract.CommonDataKinds.Phone.TYPE,
                            ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                        )
                        .build()
                )
            }
            for (email in contact.emails) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                        .build()
                )
            }
            runCatching {
                context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                imported++
            }
        }
        imported
    }

    suspend fun exportCallLogsToJson(context: Context, outFile: File): Int = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasRuntimePermission(context, Manifest.permission.READ_CALL_LOG)) {
            outFile.writeText("[]")
            return@withContext 0
        }
        val logs = mutableListOf<CloneCallLogEntry>()
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(
                CallLog.Calls.NUMBER,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION,
                CallLog.Calls.TYPE,
                CallLog.Calls.CACHED_NAME
            ),
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            val numIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
            val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
            val durIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
            val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
            val nameIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)

            while (cursor.moveToNext() && logs.size < 1000) {
                logs += CloneCallLogEntry(
                    number = cursor.getString(numIdx) ?: "",
                    date = cursor.getLong(dateIdx),
                    duration = cursor.getLong(durIdx),
                    type = cursor.getInt(typeIdx),
                    cachedName = cursor.getString(nameIdx)
                )
            }
        }
        outFile.parentFile?.mkdirs()
        outFile.writeText(json.encodeToString(logs))
        logs.size
    }

    suspend fun importCallLogsFromJson(context: Context, inFile: File): Int = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasRuntimePermission(context, Manifest.permission.WRITE_CALL_LOG)) {
            return@withContext 0
        }
        val logs = runCatching {
            json.decodeFromString<List<CloneCallLogEntry>>(inFile.readText())
        }.getOrDefault(emptyList())

        var imported = 0
        for (entry in logs) {
            val values = ContentValues().apply {
                put(CallLog.Calls.NUMBER, entry.number)
                put(CallLog.Calls.DATE, entry.date)
                put(CallLog.Calls.DURATION, entry.duration)
                put(CallLog.Calls.TYPE, entry.type)
                put(CallLog.Calls.NEW, 0)
                if (!entry.cachedName.isNullOrBlank()) {
                    put(CallLog.Calls.CACHED_NAME, entry.cachedName)
                }
            }
            runCatching {
                context.contentResolver.insert(CallLog.Calls.CONTENT_URI, values)
                imported++
            }
        }
        imported
    }

    suspend fun exportSmsToJson(context: Context, outFile: File): Int = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasRuntimePermission(context, Manifest.permission.READ_SMS)) {
            outFile.writeText("[]")
            return@withContext 0
        }
        val messages = mutableListOf<CloneSmsEntry>()
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE
            ),
            null,
            null,
            "${Telephony.Sms.DATE} DESC"
        )?.use { cursor ->
            val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)

            while (cursor.moveToNext() && messages.size < 2000) {
                messages += CloneSmsEntry(
                    address = cursor.getString(addrIdx) ?: "Unknown",
                    body = cursor.getString(bodyIdx) ?: "",
                    date = cursor.getLong(dateIdx),
                    type = cursor.getInt(typeIdx)
                )
            }
        }
        outFile.parentFile?.mkdirs()
        outFile.writeText(json.encodeToString(messages))
        messages.size
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
