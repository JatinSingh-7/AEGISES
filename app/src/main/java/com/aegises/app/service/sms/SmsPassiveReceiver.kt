package com.aegises.app.service.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Passive SMS scanner (`SMS_RECEIVED`) active when RECEIVE_SMS is granted without making AEGISES
 * the default SMS app. Delegates directly to the shared [IncomingSmsProcessor].
 */
@AndroidEntryPoint
class SmsPassiveReceiver : BroadcastReceiver() {

    @Inject lateinit var incomingSmsProcessor: IncomingSmsProcessor
    @Inject lateinit var smsHelper: SmsManagerHelper

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        // Avoid double-scanning when AEGISES is already handling SMS_DELIVER as Default SMS App
        if (smsHelper.isDefaultSmsApp()) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val grouped = LinkedHashMap<String, StringBuilder>()
        var timestamp = System.currentTimeMillis()
        for (msg in messages) {
            val sender = msg.displayOriginatingAddress ?: msg.originatingAddress ?: "Unknown"
            grouped.getOrPut(sender) { StringBuilder() }.append(msg.displayMessageBody ?: "")
            if (msg.timestampMillis > 0L) timestamp = msg.timestampMillis
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for ((sender, bodyBuilder) in grouped) {
                    incomingSmsProcessor.processIncomingSms(
                        sender = sender,
                        body = bodyBuilder.toString(),
                        timestampMs = timestamp,
                        isSimulated = false,
                        persistToTelephonyInbox = false,
                        respectAutoScanToggle = true,
                        postNotifications = true,
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
