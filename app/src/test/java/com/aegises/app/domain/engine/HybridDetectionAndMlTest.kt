package com.aegises.app.domain.engine

import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.VerdictLevel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HybridDetectionAndMlTest {

    private fun loadBundledMeta(): String {
        val candidates = listOf(
            File("src/main/assets/scam_classifier_meta.json"),
            File("app/src/main/assets/scam_classifier_meta.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("scam_classifier_meta.json not found in assets")
        return file.readText()
    }

    @Test
    fun bundledTfliteAssetHasValidTfl3Header() {
        val candidates = listOf(
            File("src/main/assets/scam_classifier.tflite"),
            File("app/src/main/assets/scam_classifier.tflite"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("scam_classifier.tflite not found in assets")
        val bytes = file.readBytes()
        assertTrue("Expected non-trivial tflite model", bytes.size > 4000)
        assertEquals("TFL3", String(bytes, 4, 4, Charsets.US_ASCII))
    }

    @Test
    fun genuineTraiHeaderNeverSkipsContentAndLinkChecks() = runTest {
        val classifier = OnDeviceMlClassifier(context = null, preloadedMetaJson = loadBundledMeta())
        val engine = HybridDetectionEngine(mlClassifier = classifier)

        // Genuine SBI header paired with phishing KYC link & OTP request MUST STILL be flagged Likely Scam
        val res = engine.analyzeMessage(
            text = "Urgent: Your SBI YONO KYC expired. Share OTP and update at https://sbi-kyc-update.xyz immediately.",
            sender = "AD-SBIINB-S",
            source = ScanSource.SMS_INCOMING,
        )
        assertEquals(VerdictLevel.LIKELY_SCAM, res.verdict)
        assertTrue(res.strongEvidenceOverride)
        assertTrue(res.score >= 72)
        assertTrue(res.reasons.any { it.code == "HEADER_MATCHED_ORG" })
        assertTrue(res.reasons.any { it.code == "KYC_BLOCK_SCAM" || it.code == "OTP_PIN_HARVEST" })
    }

    @Test
    fun mlClassifierDistinguishesEnglishSpamFromHam() {
        val classifier = OnDeviceMlClassifier(context = null, preloadedMetaJson = loadBundledMeta())
        val scamPred = classifier.predict(
            "WINNER!! As a valued network customer you have been selected to receive a £900 prize reward! To claim call 09061701461.",
            isDevanagari = false,
            isHinglish = false,
        )
        val hamPred = classifier.predict(
            "Ok lar... Joking wif u oni... I will reach home by 7 pm.",
            isDevanagari = false,
            isHinglish = false,
        )
        assertTrue("Expected scam prob > 0.7, got ${scamPred.scamProbability}", scamPred.scamProbability > 0.7f)
        assertTrue("Expected ham prob < 0.3, got ${hamPred.scamProbability}", hamPred.scamProbability < 0.3f)
    }

    @Test
    fun fraudIntelligenceLinksWithoutDoubleCounting() {
        val intel = FraudIntelligenceEngine()
        val scan1 = MessageScanResult(
            id = 1,
            source = ScanSource.SMS_INCOMING,
            sender = "+919876543210",
            contentPreview = "Update KYC at sbi-kyc-update.xyz",
            score = 84,
            verdict = VerdictLevel.LIKELY_SCAM,
            reasons = emptyList(),
            extractedIndicators = listOf("domain:sbi-kyc-update.xyz", "domain:sbi-kyc-update.xyz"), // duplicate in same scan
        )
        val scan2 = MessageScanResult(
            id = 2,
            source = ScanSource.NOTIFICATION,
            sender = "WhatsApp Unknown",
            contentPreview = "Click sbi-kyc-update.xyz now",
            score = 78,
            verdict = VerdictLevel.LIKELY_SCAM,
            reasons = emptyList(),
            extractedIndicators = listOf("domain:sbi-kyc-update.xyz"),
        )
        val clusters = intel.buildClusters(listOf(scan1, scan2), emptyList())
        assertEquals(1, clusters.size)
        val cluster = clusters.first()
        assertEquals(2, cluster.occurrenceCount)
        assertEquals(84, cluster.highestScore) // MAX, never 84+78 double-counted
        assertEquals(2, cluster.linkedSources.size)
    }
}
