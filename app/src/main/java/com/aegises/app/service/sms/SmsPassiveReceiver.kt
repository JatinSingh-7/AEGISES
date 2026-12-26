package com.aegises.app.service.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.HybridDetectionEngine
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.service.notification.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Passive SMS scanner (`SMS_RECEIVED`) active when the user grants RECEIVE_SMS
 * without setting AEGISES as the default SMS app.
 */
@AndroidEntryPoint
class SmsPassiveReceiver : BroadcastReceiver() {

    @Inject lateinit var detectionEngine: HybridDetectionEngine
    @Inject lateinit var repository: AegisesRepository
    @Inject lateinit var smsHelper: SmsManagerHelper
    @Inject lateinit var settingsDataStore: SettingsDataStore
    @Inject lateinit var notificationHelper: NotificationHelper

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        // Avoid double-scanning when AEGISES is already handling SMS_DELIVER as Default SMS App
        if (smsHelper.isDefaultSmsApp()) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val grouped = LinkedHashMap<String, StringBuilder>()
        for (msg in messages) {
            val sender = msg.displayOriginatingAddress ?: msg.originatingAddress ?: "Unknown"
            grouped.getOrPut(sender) { StringBuilder() }.append(msg.displayMessageBody ?: "")
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = settingsDataStore.settingsFlow.first()
                if (!settings.smsAutoScanEnabled) return@launch

                for ((sender, bodyBuilder) in grouped) {
                    val body = bodyBuilder.toString()
                    val trusted = repository.isSenderTrusted(sender)
                    val result = detectionEngine.analyzeMessage(
                        text = body,
                        sender = sender,
                        source = ScanSource.SMS_INCOMING,
                        isSenderUserTrusted = trusted,
                        allowNetworkLinkCheck = false,
                    )
                    val scanId = repository.saveScanResult(result)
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
