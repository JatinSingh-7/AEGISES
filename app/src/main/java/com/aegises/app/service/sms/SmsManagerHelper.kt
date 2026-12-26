package com.aegises.app.service.sms

import android.Manifest
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.aegises.app.domain.model.SmsMessageItem
import com.aegises.app.domain.model.SmsThreadSummary
import com.aegises.app.domain.model.VerdictLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SmsInactiveReason {
    NO_TELEPHONY_HARDWARE,
    RECEIVE_SMS_DENIED,
    READ_SMS_DENIED,
    AUTO_SCAN_DISABLED_IN_SETTINGS,
    NOTIFICATIONS_DENIED,
}

data class SmsProtectionStatus(
    val hasTelephonyHardware: Boolean,
    val isDefaultSmsApp: Boolean,
    val hasReceiveSmsPermission: Boolean,
    val hasReadSmsPermission: Boolean,
    val hasSendSmsPermission: Boolean,
    val hasNotificationPermission: Boolean,
    val autoScanEnabled: Boolean,
    val inactiveReasons: List<SmsInactiveReason>,
) {
    val isScanningActive: Boolean
        get() = hasTelephonyHardware &&
            (isDefaultSmsApp || (hasReceiveSmsPermission && autoScanEnabled))
}

/**
 * Handles Default SMS App role checking/requesting, reading Android's Telephony SMS provider,
 * persisting incoming/outgoing SMS when AEGISES is the default SMS app (so zero messages are lost),
 * and sending multipart SMS messages.
 */
class SmsManagerHelper(private val context: Context) {

    fun isDefaultSmsApp(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm != null && rm.isRoleHeld(RoleManager.ROLE_SMS)
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
    }

    fun createRequestDefaultSmsIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS)) {
                rm.createRequestRoleIntent(RoleManager.ROLE_SMS)
            } else {
                null
            }
        } else {
            @Suppress("DEPRECATION")
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
            }
        }
    }

    fun hasReadSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED ||
            isDefaultSmsApp()

    fun hasReceiveSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED ||
            isDefaultSmsApp()

    fun hasSendSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED ||
            isDefaultSmsApp()

    fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun hasTelephonyHardware(): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    fun evaluateProtectionStatus(autoScanEnabled: Boolean): SmsProtectionStatus {
        val hasTelephony = hasTelephonyHardware()
        val isDefault = isDefaultSmsApp()
        val hasReceive = hasReceiveSmsPermission()
        val hasRead = hasReadSmsPermission()
        val hasSend = hasSendSmsPermission()
        val hasNotif = hasNotificationPermission()

        val reasons = buildList {
            if (!hasTelephony) add(SmsInactiveReason.NO_TELEPHONY_HARDWARE)
            if (!isDefault && !hasReceive) add(SmsInactiveReason.RECEIVE_SMS_DENIED)
            if (!isDefault && !hasRead) add(SmsInactiveReason.READ_SMS_DENIED)
            if (!isDefault && !autoScanEnabled) add(SmsInactiveReason.AUTO_SCAN_DISABLED_IN_SETTINGS)
            if (!hasNotif) add(SmsInactiveReason.NOTIFICATIONS_DENIED)
        }
        return SmsProtectionStatus(
            hasTelephonyHardware = hasTelephony,
            isDefaultSmsApp = isDefault,
            hasReceiveSmsPermission = hasReceive,
            hasReadSmsPermission = hasRead,
            hasSendSmsPermission = hasSend,
            hasNotificationPermission = hasNotif,
            autoScanEnabled = autoScanEnabled,
            inactiveReasons = reasons,
        )
    }

    suspend fun loadConversations(
        verdictsBySender: Map<String, Pair<VerdictLevel, Int>> = emptyMap(),
    ): List<SmsThreadSummary> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) return@withContext emptyList()
        val threads = LinkedHashMap<Long, MutableList<SmsMessageItem>>()
        val unreadCounts = HashMap<Long, Int>()

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
        )

        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val threadIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                val readIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.READ)

                var count = 0
                while (cursor.moveToNext() && count < 500) {
                    count++
                    val tid = cursor.getLong(threadIdx)
                    val addr = cursor.getString(addrIdx).orEmpty().ifBlank { "Unknown" }
                    val body = cursor.getString(bodyIdx).orEmpty()
                    val date = cursor.getLong(dateIdx)
                    val type = cursor.getInt(typeIdx)
                    val read = cursor.getInt(readIdx)
                    if (read == 0 && type == Telephony.Sms.MESSAGE_TYPE_INBOX) {
                        unreadCounts[tid] = (unreadCounts[tid] ?: 0) + 1
                    }
                    val list = threads.getOrPut(tid) { mutableListOf() }
                    list += SmsMessageItem(
                        id = cursor.getLong(idIdx),
                        threadId = tid,
                        address = addr,
                        body = body,
                        timestampMs = date,
                        isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX,
                    )
                }
            }
        }

        threads.entries.map { (tid, msgs) ->
            val latest = msgs.first()
            val verdictPair = verdictsBySender[latest.address.trim().lowercase()]
            SmsThreadSummary(
                threadId = tid,
                address = latest.address,
                snippet = latest.body.take(120),
                timestampMs = latest.timestampMs,
                unreadCount = unreadCounts[tid] ?: 0,
                messageCount = msgs.size,
                latestVerdict = verdictPair?.first,
                latestScore = verdictPair?.second,
            )
        }.sortedByDescending { it.timestampMs }
    }

    suspend fun loadMessagesForThread(threadId: Long): List<SmsMessageItem> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) return@withContext emptyList()
        val result = mutableListOf<SmsMessageItem>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
        )
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                "${Telephony.Sms.THREAD_ID} = ?",
                arrayOf(threadId.toString()),
                "${Telephony.Sms.DATE} ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val threadIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                while (cursor.moveToNext()) {
                    result += SmsMessageItem(
                        id = cursor.getLong(idIdx),
                        threadId = cursor.getLong(threadIdx),
                        address = cursor.getString(addrIdx).orEmpty(),
                        body = cursor.getString(bodyIdx).orEmpty(),
                        timestampMs = cursor.getLong(dateIdx),
                        isIncoming = cursor.getInt(typeIdx) == Telephony.Sms.MESSAGE_TYPE_INBOX,
                    )
                }
            }
        }
        // Mark thread read when default SMS app
        if (isDefaultSmsApp()) {
            runCatching {
                val cv = ContentValues().apply { put(Telephony.Sms.READ, 1) }
                context.contentResolver.update(
                    Telephony.Sms.Inbox.CONTENT_URI,
                    cv,
                    "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
                    arrayOf(threadId.toString()),
                )
            }
        }
        result
    }

    fun persistIncomingSmsToProvider(address: String, body: String, timestampMs: Long): Boolean {
        return runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestampMs)
                put(Telephony.Sms.DATE_SENT, timestampMs)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            }
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values) != null
        }.getOrDefault(false)
    }

    fun sendSms(destinationAddress: String, messageBody: String): Result<Unit> {
        val cleanDest = destinationAddress.trim()
        val cleanBody = messageBody.trim()
        if (cleanDest.isBlank() || cleanBody.isBlank()) {
            return Result.failure(IllegalArgumentException("Recipient and message cannot be empty"))
        }
        if (!hasSendSmsPermission()) {
            return Result.failure(SecurityException("SEND_SMS permission is required to send messages"))
        }
        return runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: error("SMS service unavailable on this device")

            val parts = smsManager.divideMessage(cleanBody)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(cleanDest, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(cleanDest, null, cleanBody, null, null)
            }

            // When AEGISES is the default SMS app, Android requires us to insert sent messages into Telephony.Sms.Sent
            if (isDefaultSmsApp()) {
                val cv = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, cleanDest)
                    put(Telephony.Sms.BODY, cleanBody)
                    put(Telephony.Sms.DATE, System.currentTimeMillis())
                    put(Telephony.Sms.READ, 1)
                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                }
                context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, cv)
            }
        }
    }
}
