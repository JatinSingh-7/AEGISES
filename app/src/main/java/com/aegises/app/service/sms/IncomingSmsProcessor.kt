package com.aegises.app.service.sms

import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.HybridDetectionEngine
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.service.notification.NotificationHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first

/**
 * Single shared incoming-SMS processing pipeline used identically by:
 * 1. `SmsDeliverReceiver` (Default SMS App `SMS_DELIVER`)
 * 2. `SmsPassiveReceiver` (Passive `SMS_RECEIVED`)
 * 3. Debug-only `SMS Lab` simulator (`isSimulated = true`)
 *
 * Guarantees simulated messages exercise the exact same TRAI header check, multilingual rules,
 * link inspection, on-device LiteRT ML inference, encrypted Room save, and threat notification path
 * — with zero hard-coded verdicts, while keeping simulated records isolated from the real SMS inbox
 * and production statistics.
 */
class IncomingSmsProcessor(
    private val detectionEngine: HybridDetectionEngine,
    private val repository: AegisesRepository,
    private val smsHelper: SmsManagerHelper,
    private val settingsDataStore: SettingsDataStore,
    private val notificationHelper: NotificationHelper,
) {
    data class ProcessedSmsOutcome(
        val scanId: Long,
        val result: MessageScanResult,
        val persistedToTelephonyInbox: Boolean,
        val notificationPosted: Boolean,
        val skippedBecauseAutoScanDisabled: Boolean = false,
    )

    private val _smsProcessedEvents = MutableSharedFlow<Long>(extraBufferCapacity = 32)
    val smsProcessedEvents: SharedFlow<Long> = _smsProcessedEvents.asSharedFlow()

    suspend fun processIncomingSms(
        sender: String,
        body: String,
        timestampMs: Long = System.currentTimeMillis(),
        isSimulated: Boolean = false,
        persistToTelephonyInbox: Boolean = false,
        respectAutoScanToggle: Boolean = false,
        postNotifications: Boolean = true,
    ): ProcessedSmsOutcome {
        val persistedInbox = if (!isSimulated && persistToTelephonyInbox) {
            // Persist to Android Telephony Inbox FIRST so no real message can ever be lost
            smsHelper.persistIncomingSmsToProvider(sender, body, timestampMs)
        } else {
            false
        }

        if (!isSimulated && respectAutoScanToggle) {
            val settings = settingsDataStore.settingsFlow.first()
            if (!settings.smsAutoScanEnabled) {
                val emptyResult = MessageScanResult(
                    timestampMs = timestampMs,
                    source = ScanSource.SMS_INCOMING,
                    sender = sender,
                    contentPreview = body.take(240),
                    score = 0,
                    verdict = VerdictLevel.LOW_RISK,
                    reasons = emptyList(),
                    isSimulated = false,
                )
                return ProcessedSmsOutcome(
                    scanId = -1L,
                    result = emptyResult,
                    persistedToTelephonyInbox = persistedInbox,
                    notificationPosted = false,
                    skippedBecauseAutoScanDisabled = true,
                )
            }
        }

        val trusted = repository.isSenderTrusted(sender)
        val analyzed = detectionEngine.analyzeMessage(
            text = body,
            sender = sender,
            source = ScanSource.SMS_INCOMING,
            isSenderUserTrusted = trusted,
            allowNetworkLinkCheck = false,
        ).copy(
            timestampMs = timestampMs,
            isSimulated = isSimulated,
        )

        val scanId = repository.saveScanResult(analyzed)
        val saved = analyzed.copy(id = scanId)

        var posted = false
        if (postNotifications) {
            if (!isSimulated && persistToTelephonyInbox) {
                notificationHelper.postIncomingSmsNotification(
                    sender = sender,
                    body = body,
                    verdict = saved.verdict,
                    score = saved.score,
                    scanId = scanId,
                )
                posted = true
            }
            if (saved.verdict.severityRank >= VerdictLevel.SUSPICIOUS.severityRank) {
                notificationHelper.postThreatAlert(
                    scanId = scanId,
                    result = saved,
                )
                posted = true
            }
        }

        _smsProcessedEvents.tryEmit(scanId)
        return ProcessedSmsOutcome(
            scanId = scanId,
            result = saved,
            persistedToTelephonyInbox = persistedInbox,
            notificationPosted = posted,
        )
    }
}
