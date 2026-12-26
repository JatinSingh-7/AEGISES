package com.aegises.app.service.notification

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.HybridDetectionEngine
import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.ThreatReason
import com.aegises.app.domain.model.VerdictLevel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Monitors notifications from user-selected apps (e.g. WhatsApp, Telegram, Messages, Gmail)
 * for scam and phishing messages.
 *
 * Gracefully handles notifications whose content Android hides (lock-screen redaction,
 * `VISIBILITY_PRIVATE`, Android 15 OTP redaction, or "Sensitive notification content hidden")
 * without crashing or falsely claiming the message was safe.
 */
@AndroidEntryPoint
class AegisesNotificationListener : NotificationListenerService() {

    @Inject lateinit var detectionEngine: HybridDetectionEngine
    @Inject lateinit var repository: AegisesRepository
    @Inject lateinit var settingsDataStore: SettingsDataStore
    @Inject lateinit var notificationHelper: NotificationHelper

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentFingerprints = LinkedHashMap<Int, Long>()

    companion object {
        private val HIDDEN_CONTENT_MARKERS = listOf(
            "sensitive notification content hidden",
            "contents hidden",
            "content hidden",
            "new message",
            "new messages",
            "checking for new messages",
        )

        fun isNotificationAccessGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                ?: return false
            val expected = ComponentName(context, AegisesNotificationListener::class.java).flattenToString()
            return flat.split(':').any { it.equals(expected, ignoreCase = true) || it.contains(context.packageName) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        val notif = sbn.notification ?: return
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val body = bigText.ifBlank { text }

        if (title.isBlank() && body.isBlank()) return

        val fingerprint = "$pkg|$title|$body".hashCode()
        val now = System.currentTimeMillis()
        synchronized(recentFingerprints) {
            val prev = recentFingerprints[fingerprint]
            if (prev != null && now - prev < 60_000L) return
            recentFingerprints[fingerprint] = now
            if (recentFingerprints.size > 150) {
                val oldest = recentFingerprints.keys.firstOrNull()
                if (oldest != null) recentFingerprints.remove(oldest)
            }
        }

        scope.launch {
            val settings = settingsDataStore.settingsFlow.first()
            if (pkg !in settings.monitoredNotificationPackages) return@launch

            val lowerBody = body.lowercase()
            val isHiddenByAndroid = body.isBlank() ||
                HIDDEN_CONTENT_MARKERS.any { lowerBody == it || lowerBody.contains("sensitive notification content hidden") } ||
                (notif.visibility == Notification.VISIBILITY_SECRET && body.length < 4)

            if (isHiddenByAndroid) {
                // Record transparently without pretending the hidden notification was safe
                if (lowerBody.contains("sensitive notification content hidden") || lowerBody.contains("content hidden")) {
                    val hiddenResult = com.aegises.app.domain.model.MessageScanResult(
                        source = ScanSource.NOTIFICATION,
                        sender = "$title ($pkg)",
                        contentPreview = "Android hid this notification's text (privacy/OTP protection). Open the app or paste the text into AEGISES to scan.",
                        score = 0,
                        verdict = VerdictLevel.LOW_RISK,
                        reasons = listOf(
                            ThreatReason(
                                code = "NOTIF_CONTENT_HIDDEN",
                                title = "Notification text hidden by Android",
                                detail = "Android concealed the body of this notification from $pkg (lock-screen privacy or Android 15 sensitive-notification protection). Use manual paste or screenshot OCR if it looks suspicious.",
                                severity = ReasonSeverity.INFO,
                            ),
                        ),
                        recommendedActions = listOf("If the message inside $pkg asks for money, KYC, or links, copy-paste it into AEGISES."),
                    )
                    repository.saveScanResult(hiddenResult)
                }
                return@launch
            }

            val senderLabel = title.ifBlank { pkg }
            val trusted = repository.isSenderTrusted(senderLabel)
            val result = detectionEngine.analyzeMessage(
                text = body,
                sender = senderLabel,
                source = ScanSource.NOTIFICATION,
                isSenderUserTrusted = trusted,
                allowNetworkLinkCheck = false,
            )

            // Save suspicious/spam/scam notifications to history (and avoid cluttering DB with every normal chat)
            if (result.verdict.severityRank >= VerdictLevel.SPAM.severityRank || result.linkAnalyses.isNotEmpty()) {
                val scanId = repository.saveScanResult(result)
                if (result.verdict.severityRank >= VerdictLevel.SUSPICIOUS.severityRank) {
                    notificationHelper.postThreatAlert(scanId, result)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
