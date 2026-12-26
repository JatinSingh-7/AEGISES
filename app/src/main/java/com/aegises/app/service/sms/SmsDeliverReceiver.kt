package com.aegises.app.service.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.HybridDetectionEngine
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.service.notification.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Default SMS App receiver (`Telephony.SMS_DELIVER`).
 *
 * Persists EVERY delivered SMS into Android's Telephony.Sms.Inbox FIRST so no message is ever lost,
 * then runs AEGISES on-device scam detection and posts both inbox and threat notifications.
 */
@AndroidEntryPoint
class SmsDeliverReceiver : BroadcastReceiver() {

    @Inject lateinit var detectionEngine: HybridDetectionEngine
    @Inject lateinit var repository: AegisesRepository
    @Inject lateinit var smsHelper: SmsManagerHelper
    @Inject lateinit var notificationHelper: NotificationHelper

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Group multipart SMS segments by sender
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
                    val body = bodyBuilder.toString()
                    // Step 1: Persist to Android Telephony Inbox immediately so zero messages are lost
                    smsHelper.persistIncomingSmsToProvider(sender, body, timestamp)

                    // Step 2: Run full on-device hybrid detection (offline, zero network leak)
                    val trusted = repository.isSenderTrusted(sender)
                    val result = detectionEngine.analyzeMessage(
                        text = body,
                        sender = sender,
                        source = ScanSource.SMS_INCOMING,
                        isSenderUserTrusted = trusted,
                        allowNetworkLinkCheck = false,
                    )
                    val scanId = repository.saveScanResult(result)

                    // Step 3: Notify user with risk badge + dedicated high-priority alert if dangerous
                    notificationHelper.postIncomingSmsNotification(
                        sender = sender,
                        body = body,
                        verdict = result.verdict,
                        score = result.score,
                        scanId = scanId,
                    )
                    if (result.verdict.severityRank >= VerdictLevel.SUSPICIOUS.severityRank) {
                        notificationHelper.postThreatAlert(scanId, result)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
