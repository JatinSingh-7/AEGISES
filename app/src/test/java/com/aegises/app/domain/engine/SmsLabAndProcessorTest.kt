package com.aegises.app.domain.engine

import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.service.sms.SmsInactiveReason
import com.aegises.app.service.sms.SmsProtectionStatus
import com.aegises.app.ui.smslab.SmsLabSamples
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SmsLabAndProcessorTest {

    private fun loadBundledMeta(): String {
        val candidates = listOf(
            File("src/main/assets/scam_classifier_meta.json"),
            File("app/src/main/assets/scam_classifier_meta.json"),
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun smsLabHasAtLeast40SyntheticSamplesUsingOnlyMadeUpNumbersAndExampleOrTestDomains() {
        assertTrue("Expected >= 40 samples, got ${SmsLabSamples.ALL.size}", SmsLabSamples.ALL.size >= 40)
        assertEquals("Sample IDs must be unique", SmsLabSamples.ALL.size, SmsLabSamples.ALL.map { it.id }.toSet().size)

        val urlRegex = Regex("https?://([^/\\s]+)", RegexOption.IGNORE_CASE)
        val phoneRegex = Regex("(?:\\+91)?([6-9]\\d{9})\\b")

        for (sample in SmsLabSamples.ALL) {
            for (match in urlRegex.findAll(sample.body)) {
                val host = match.groupValues[1].lowercase()
                assertTrue(
                    "Sample #${sample.id} URL must use .example or .test domain, found $host",
                    host.endsWith(".example") || host.endsWith(".test"),
                )
            }
            for (match in phoneRegex.findAll(sample.sender + " " + sample.body)) {
                val tenDigits = match.groupValues[1]
                assertTrue(
                    "Sample #${sample.id} must use made-up 900001xxxx phone number, found $tenDigits",
                    tenDigits.startsWith("900001"),
                )
            }
        }
    }

    @Test
    fun smsLabSamplesEvaluateThroughRealHybridDetectionEngine() = runTest {
        val classifier = OnDeviceMlClassifier(context = null, preloadedMetaJson = loadBundledMeta())
        val engine = HybridDetectionEngine(mlClassifier = classifier)

        val failures = mutableListOf<String>()
        for (sample in SmsLabSamples.ALL) {
            val res = engine.analyzeMessage(
                text = sample.body,
                sender = sample.sender,
                source = ScanSource.SMS_INCOMING,
                isSenderUserTrusted = false,
                allowNetworkLinkCheck = false,
            )
            if (res.verdict != sample.expectedVerdict) {
                failures += "#${sample.id} [${sample.category}]: expected=${sample.expectedVerdict}, actual=${res.verdict} (score=${res.score}, reasons=${res.reasons.map { it.code }})"
            }
        }

        assertTrue(
            "SMS Lab mismatches (${failures.size}/${SmsLabSamples.ALL.size}):\n${failures.joinToString("\n")}",
            failures.isEmpty(),
        )
    }

    @Test
    fun smsProtectionStatusAccuratelyReportsActiveAndInactiveStates() {
        val activeDefault = SmsProtectionStatus(
            hasTelephonyHardware = true,
            isDefaultSmsApp = true,
            hasReceiveSmsPermission = true,
            hasReadSmsPermission = true,
            hasSendSmsPermission = true,
            hasNotificationPermission = true,
            autoScanEnabled = false,
            inactiveReasons = emptyList(),
        )
        assertTrue(activeDefault.isScanningActive)

        val passiveActive = SmsProtectionStatus(
            hasTelephonyHardware = true,
            isDefaultSmsApp = false,
            hasReceiveSmsPermission = true,
            hasReadSmsPermission = true,
            hasSendSmsPermission = false,
            hasNotificationPermission = false,
            autoScanEnabled = true,
            inactiveReasons = listOf(SmsInactiveReason.NOTIFICATIONS_DENIED),
        )
        assertTrue(passiveActive.isScanningActive)
        assertFalse(passiveActive.hasNotificationPermission)

        val receiveDenied = SmsProtectionStatus(
            hasTelephonyHardware = true,
            isDefaultSmsApp = false,
            hasReceiveSmsPermission = false,
            hasReadSmsPermission = false,
            hasSendSmsPermission = false,
            hasNotificationPermission = true,
            autoScanEnabled = true,
            inactiveReasons = listOf(SmsInactiveReason.RECEIVE_SMS_DENIED, SmsInactiveReason.READ_SMS_DENIED),
        )
        assertFalse(receiveDenied.isScanningActive)

        val autoScanOff = SmsProtectionStatus(
            hasTelephonyHardware = true,
            isDefaultSmsApp = false,
            hasReceiveSmsPermission = true,
            hasReadSmsPermission = true,
            hasSendSmsPermission = true,
            hasNotificationPermission = true,
            autoScanEnabled = false,
            inactiveReasons = listOf(SmsInactiveReason.AUTO_SCAN_DISABLED_IN_SETTINGS),
        )
        assertFalse(autoScanOff.isScanningActive)

        val noTelephony = SmsProtectionStatus(
            hasTelephonyHardware = false,
            isDefaultSmsApp = false,
            hasReceiveSmsPermission = true,
            hasReadSmsPermission = true,
            hasSendSmsPermission = true,
            hasNotificationPermission = true,
            autoScanEnabled = true,
            inactiveReasons = listOf(SmsInactiveReason.NO_TELEPHONY_HARDWARE),
        )
        assertFalse(noTelephony.isScanningActive)
    }

    @Test
    fun normalPersonalChatsMentioningBanksScoreLowRiskEndToEnd() = runTest {
        val classifier = OnDeviceMlClassifier(context = null, preloadedMetaJson = loadBundledMeta())
        val engine = HybridDetectionEngine(mlClassifier = classifier)

        val chats = listOf(
            "Hey Rohan, I am standing outside the SBI branch near MG Road. Let me know once you reach.",
            "Can you recharge my Airtel prepaid number after dinner? I left my wallet at home.",
            "Bhai HDFC ATM metro station ke paas kharab pada hai, dusre ATM chalte hain.",
            "Yaar Jio ka network subah se thoda slow chal raha hai, shaam ko call karta hoon.",
            "कल सुबह 10 बजे आईसीआईसीआई बैंक के पास मिलते हैं, वहीं चाय पिएंगे।",
        )
        for (chat in chats) {
            val res = engine.analyzeMessage(
                text = chat,
                sender = "+919000010088",
                source = ScanSource.SMS_INCOMING,
            )
            assertEquals("Expected LOW_RISK for benign chat: $chat (got ${res.verdict} score=${res.score})", VerdictLevel.LOW_RISK, res.verdict)
        }
    }
}
