package com.televault.aakif.data.clone

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.core.content.FileProvider
import com.televault.aakif.permissions.PermissionManager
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

    suspend fun readDeviceContacts(context: Context): List<CloneContact> = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasRuntimePermission(context, Manifest.permission.READ_CONTACTS)) {
            return@withContext emptyList()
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
        contacts
    }

    suspend fun exportContactsToJson(context: Context, outFile: File): Int = withContext(Dispatchers.IO) {
        val contacts = readDeviceContacts(context)
        outFile.parentFile?.mkdirs()
        outFile.writeText(json.encodeToString(contacts))
        contacts.size
    }

    suspend fun exportContactsToVcf(context: Context, outFile: File): Int = withContext(Dispatchers.IO) {
        val contacts = readDeviceContacts(context)
        outFile.parentFile?.mkdirs()
        val vcf = buildString {
            for (c in contacts) {
                val escapedName = escapeVcfValue(c.displayName)
                appendLine("BEGIN:VCARD")
                appendLine("VERSION:3.0")
                appendLine("FN:$escapedName")
                appendLine("N:;$escapedName;;;")
                c.phones.forEach { phone ->
                    appendLine("TEL;TYPE=CELL:${phone.trim()}")
                }
                c.emails.forEach { email ->
                    appendLine("EMAIL;TYPE=INTERNET:${email.trim()}")
                }
                appendLine("END:VCARD")
            }
        }
        outFile.writeText(vcf)
        contacts.size
    }

    suspend fun importContactsFromJson(context: Context, inFile: File): Int = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasRuntimePermission(context, Manifest.permission.WRITE_CONTACTS)) {
            return@withContext 0
        }
        val contacts = runCatching {
            json.decodeFromString<List<CloneContact>>(inFile.readText())
        }.getOrDefault(emptyList())
        importContactList(context, contacts)
    }

    suspend fun importContactsFromVcf(context: Context, inFile: File): Int = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasRuntimePermission(context, Manifest.permission.WRITE_CONTACTS)) {
            return@withContext 0
        }
        val contacts = parseVcf(inFile.readText())
        importContactList(context, contacts)
    }

    internal fun parseVcf(rawVcf: String): List<CloneContact> {
        val result = mutableListOf<CloneContact>()
        var inCard = false
        var name = ""
        val phones = mutableListOf<String>()
        val emails = mutableListOf<String>()

        rawVcf.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.equals("BEGIN:VCARD", ignoreCase = true) -> {
                    inCard = true
                    name = ""
                    phones.clear()
                    emails.clear()
                }
                line.equals("END:VCARD", ignoreCase = true) && inCard -> {
                    inCard = false
                    if (name.isNotBlank() || phones.isNotEmpty() || emails.isNotEmpty()) {
                        result += CloneContact(
                            displayName = name.ifBlank { phones.firstOrNull() ?: "Unnamed" },
                            phones = phones.distinct(),
                            emails = emails.distinct()
                        )
                    }
                }
                inCard && line.startsWith("FN:", ignoreCase = true) -> {
                    name = unescapeVcfValue(line.substringAfter(':'))
                }
                inCard && line.startsWith("FN;", ignoreCase = true) -> {
                    name = unescapeVcfValue(line.substringAfter(':'))
                }
                inCard && line.startsWith("TEL", ignoreCase = true) && line.contains(':') -> {
                    val value = line.substringAfter(':').trim()
                    if (value.isNotEmpty()) phones += value
                }
                inCard && line.startsWith("EMAIL", ignoreCase = true) && line.contains(':') -> {
                    val value = line.substringAfter(':').trim()
                    if (value.isNotEmpty()) emails += value
                }
            }
        }
        return result
    }

    private fun importContactList(context: Context, contacts: List<CloneContact>): Int {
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
        return imported
    }

    private fun escapeVcfValue(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace(";", "\\;")
            .replace(",", "\\,")

    private fun unescapeVcfValue(raw: String): String =
        raw.replace("\\n", "\n")
            .replace("\\;", ";")
            .replace("\\,", ",")
            .replace("\\\\", "\\")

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
        val status = com.televault.aakif.backup.BackupEngine.inspectEngineStatus(context)
        val mode = status.activeMode
        val messages = mutableListOf<CloneSmsEntry>()

        if (mode != com.televault.aakif.backup.BackupAccessMode.STANDARD_NON_ROOT) {
            val (ok, output) = com.televault.aakif.backup.BackupEngine.executePrivilegedCommand(
                command = "content query --uri content://sms --projection address:body:date:type",
                accessMode = mode,
                timeoutSec = 45L
            )
            if (ok && output.isNotBlank()) {
                val rowRegex = Regex("""address=(.*?),\s*body=(.*?),\s*date=(\d+),\s*type=(\d+)""")
                for (line in output.lineSequence()) {
                    if (messages.size >= 2000) break
                    val match = rowRegex.find(line) ?: continue
                    val addr = match.groupValues[1].trim().ifBlank { "Unknown" }
                    val body = match.groupValues[2]
                    val date = match.groupValues[3].toLongOrNull() ?: 0L
                    val type = match.groupValues[4].toIntOrNull() ?: 1
                    messages += CloneSmsEntry(
                        address = addr,
                        body = body,
                        date = date,
                        type = type
                    )
                }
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
