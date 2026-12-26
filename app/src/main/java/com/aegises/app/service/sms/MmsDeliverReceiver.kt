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
 * Default SMS App MMS (`WAP_PUSH_DELIVER`) receiver.
 * Parses readable UTF-8 metadata (sender/subject/URLs) from incoming MMS push notifications,
 * records a notice in Android's SMS inbox & notifies the user so MMS events are never silently lost.
 */
@AndroidEntryPoint
class MmsDeliverReceiver : BroadcastReceiver() {

    @Inject lateinit var detectionEngine: HybridDetectionEngine
    @Inject lateinit var repository: AegisesRepository
    @Inject lateinit var smsHelper: SmsManagerHelper
    @Inject lateinit var notificationHelper: NotificationHelper

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val pduBytes = intent.getByteArrayExtra("data")
        val readableText = extractReadablePduMetadata(pduBytes)
        val summaryBody = if (readableText.isNotBlank()) {
            "[MMS received] $readableText"
        } else {
            "[MMS notification received — open carrier/MMS viewer to inspect media attachment]"
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                smsHelper.persistIncomingSmsToProvider("MMS", summaryBody, now)
                val result = detectionEngine.analyzeMessage(
                    text = summaryBody,
                    sender = "MMS",
                    source = ScanSource.SMS_INCOMING,
                    allowNetworkLinkCheck = false,
                )
                val scanId = repository.saveScanResult(result)
                notificationHelper.postIncomingSmsNotification(
                    sender = "MMS Message",
                    body = summaryBody,
                    verdict = result.verdict,
                    score = result.score,
                    scanId = scanId,
                )
                if (result.verdict.severityRank >= VerdictLevel.SUSPICIOUS.severityRank) {
                    notificationHelper.postThreatAlert(scanId, result)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun extractReadablePduMetadata(pdu: ByteArray?): String {
        if (pdu == null || pdu.isEmpty()) return ""
        val sb = StringBuilder()
        for (b in pdu) {
            val c = b.toInt() and 0xFF
            if (c in 32..126) sb.append(c.toChar()) else sb.append(' ')
        }
        return sb.toString()
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(180)
    }
}
