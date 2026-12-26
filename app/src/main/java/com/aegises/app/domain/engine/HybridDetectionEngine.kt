package com.aegises.app.domain.engine

import com.aegises.app.domain.model.LinkAnalysis
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.ThreatReason
import com.aegises.app.domain.model.TraiSuffix
import com.aegises.app.domain.model.VerdictLevel
import kotlin.math.roundToInt

/**
 * Combines:
 * 1. Deterministic multilingual scam & spam rules (EN / Hindi Devanagari / Hinglish)
 * 2. Indian TRAI sender header analysis (-P / -S / -T / -G, org match, personal-number impersonation)
 * 3. Link analysis (Punycode, lookalikes, IP URLs, shorteners, APK downloads, opt-in redirects/TLS)
 * 4. On-device LiteRT ML classifier
 * 5. Local user trusted senders (only softens borderline spam, NEVER suppresses strong scam evidence)
 *
 * Non-negotiable security invariants:
 * - Strong deterministic evidence ALWAYS overrides a low ML probability.
 * - A genuine TRAI header NEVER skips content, link, or ML checks.
 * - HTTPS alone NEVER marks a link or message safe.
 */
class HybridDetectionEngine(
    private val headerParser: IndianSenderHeaderParser = IndianSenderHeaderParser(),
    private val rulesEngine: ScamRulesEngine = ScamRulesEngine(),
    private val linkAnalyzer: LinkAnalyzer = LinkAnalyzer(),
    private val mlClassifier: OnDeviceMlClassifier = OnDeviceMlClassifier(),
) {

    companion object {
        private val PHONE_EXTRACT_RE = Regex("(?:\\+91[\\s-]?)?[6-9]\\d{9}\\b")
    }

    suspend fun analyzeMessage(
        text: String,
        sender: String? = null,
        source: ScanSource = ScanSource.MANUAL_TEXT,
        isSenderUserTrusted: Boolean = false,
        allowNetworkLinkCheck: Boolean = false,
    ): MessageScanResult {
        val cleanedText = text.trim()
        val header = if (!sender.isNullOrBlank()) headerParser.parse(sender, cleanedText) else null
        val rules = rulesEngine.evaluate(cleanedText)

        // Extract and inspect URLs (offline always; online only when user opted in)
        val urls = linkAnalyzer.extractUrls(cleanedText)
        val linkResults: List<LinkAnalysis> = urls.map { url ->
            linkAnalyzer.analyzeWithOptionalNetwork(url, allowNetwork = allowNetworkLinkCheck)
        }

        // Run on-device ML classifier (LiteRT)
        val ml = mlClassifier.predict(
            text = cleanedText,
            isDevanagari = rules.isDevanagari,
            isHinglish = rules.isHinglish,
        )

        val reasons = mutableListOf<ThreatReason>()
        reasons += rules.reasons

        var score = rules.totalScore
        var strongOverride = rules.hasStrongScamEvidence

        // Header signals (note: genuine matched header NEVER skips content check)
        if (header != null) {
            if (header.impersonationWarning != null) {
                score += 45
                strongOverride = true
                reasons += ThreatReason(
                    code = "HEADER_IMPERSONATION",
                    title = "Sender impersonation warning",
                    detail = header.impersonationWarning,
                    severity = ReasonSeverity.CRITICAL,
                    weight = 45,
                )
            } else if (header.isTraiHeader && header.matchedOrganisation != null) {
                val suffixNote = if (header.suffix != TraiSuffix.NONE) " (${header.suffix.label} -${header.suffix.code})" else ""
                reasons += ThreatReason(
                    code = "HEADER_MATCHED_ORG",
                    title = "Matches registered header: ${header.matchedOrganisation}$suffixNote",
                    detail = "Header format matches ${header.matchedOrganisation}. AEGISES still ran full content and link checks because genuine headers do not guarantee safety.",
                    severity = ReasonSeverity.INFO,
                    weight = 0,
                )
            } else if (header.isTraiHeader && header.suffix == TraiSuffix.PROMOTIONAL) {
                score += 12
                reasons += ThreatReason(
                    code = "HEADER_PROMOTIONAL",
                    title = "Promotional TRAI header (-P)",
                    detail = "The '-P' suffix identifies a promotional/marketing sender under TRAI rules.",
                    severity = ReasonSeverity.INFO,
                    weight = 12,
                )
            }
        }

        // Link signals
        val highestLink = linkResults.maxByOrNull { it.riskScore }
        if (highestLink != null) {
            val linkBoost = (highestLink.riskScore * 0.75).roundToInt()
            score = maxOf(score, highestLink.riskScore) + if (score > 0 && highestLink.riskScore >= 35) 15 else 0
            if (highestLink.isLookalike || highestLink.isPunycode || highestLink.isApkDownloadLink || highestLink.ssrfBlockedTarget != null) {
                strongOverride = true
            }
            for (lr in highestLink.reasons) {
                if (lr.severity != ReasonSeverity.INFO && reasons.none { it.code == lr.code }) {
                    reasons += lr
                }
            }
            if (linkBoost > 0 && reasons.none { it.code.startsWith("LINK_") }) {
                reasons += ThreatReason(
                    code = "LINK_RISK",
                    title = "Suspicious link detected (${highestLink.host})",
                    detail = "Embedded link scored ${highestLink.riskScore}/100 risk.",
                    severity = if (highestLink.riskScore >= 65) ReasonSeverity.CRITICAL else ReasonSeverity.WARNING,
                    weight = linkBoost,
                )
            }
        }

        // Combine ML probability with calibrated language weight.
        // Note: Genuine non-promotional TRAI headers (-T/-S/-G) STILL run full rules, link, and ML checks above.
        // When ZERO scam rules matched and ZERO links exist on a known non-promotional TRAI header, cap
        // standalone ML-only boost because UCI-trained spam priors over-score routine Indian numeric service alerts
        // (such as IRCTC PNR, UIDAI SRN, or Jio data quota notices).
        val isCleanRegisteredNonPromoHeader = header != null &&
            header.isTraiHeader &&
            header.matchedOrganisation != null &&
            header.suffix != TraiSuffix.PROMOTIONAL &&
            header.impersonationWarning == null &&
            rules.totalScore == 0 &&
            highestLink == null

        val mlScoreContribution = (ml.scamProbability * 100f * ml.weightApplied).roundToInt()
        if (ml.scamProbability >= 0.72f) {
            if (isCleanRegisteredNonPromoHeader) {
                score = maxOf(score, minOf(mlScoreContribution, 15))
                reasons += ThreatReason(
                    code = "ML_CLASSIFIER_NOTE",
                    title = "Automated service-style text noted by ML (${(ml.scamProbability * 100).roundToInt()}%)",
                    detail = "Evaluated locally via ${ml.runtimeEngine} (${ml.detectedLanguage}). No phishing rules or suspicious links matched this registered ${header.matchedOrganisation} alert.",
                    severity = ReasonSeverity.INFO,
                    weight = minOf(mlScoreContribution, 15),
                )
            } else {
                score = maxOf(score, mlScoreContribution + (if (rules.totalScore > 0) 15 else 0))
                reasons += ThreatReason(
                    code = "ML_CLASSIFIER_HIGH",
                    title = "On-device ML flagged scam language (${(ml.scamProbability * 100).roundToInt()}%)",
                    detail = buildString {
                        append("Evaluated locally via ${ml.runtimeEngine} (${ml.detectedLanguage}). ")
                        if (ml.note != null) append(ml.note)
                    },
                    severity = if (ml.scamProbability >= 0.88f) ReasonSeverity.WARNING else ReasonSeverity.INFO,
                    weight = mlScoreContribution,
                )
            }
        } else if (strongOverride && ml.scamProbability < 0.5f) {
            reasons += ThreatReason(
                code = "STRONG_EVIDENCE_OVERRIDE",
                title = "Strong security evidence overrode ML score",
                detail = "Explicit scam indicators (such as OTP harvesting, impersonation, or lookalike links) take priority over the ML text model.",
                severity = ReasonSeverity.WARNING,
                weight = 0,
            )
        }

        // User-trusted sender softens only borderline non-critical spam
        if (isSenderUserTrusted && !strongOverride && score < 60) {
            score = (score * 0.4).roundToInt()
            reasons += ThreatReason(
                code = "USER_TRUSTED_SENDER",
                title = "Sender is in your local Trusted Senders list",
                detail = "Score reduced because you marked this sender trusted. Strong scam signals would still trigger a warning.",
                severity = ReasonSeverity.INFO,
                weight = 0,
            )
        }

        if (strongOverride && score < 72) {
            score = 72
        }

        val finalScore = score.coerceIn(0, 100)
        val verdict = when {
            finalScore >= 70 || strongOverride -> VerdictLevel.LIKELY_SCAM
            finalScore >= 40 -> VerdictLevel.SUSPICIOUS
            finalScore >= 20 || (header?.suffix == TraiSuffix.PROMOTIONAL && finalScore >= 12) -> VerdictLevel.SPAM
            else -> VerdictLevel.LOW_RISK
        }

        if (reasons.isEmpty()) {
            reasons += ThreatReason(
                code = "NO_SIGNALS_FOUND",
                title = "No scam patterns detected",
                detail = "No known phishing rules, lookalike links, or sender impersonation cues matched. Stay cautious with unexpected money or OTP requests.",
                severity = ReasonSeverity.INFO,
                weight = 0,
            )
        }

        val actions = buildRecommendedActions(verdict, highestLink != null, rules.detectedCategories)
        val indicators = buildList {
            if (!sender.isNullOrBlank()) add("sender:${sender.trim().lowercase()}")
            linkResults.forEach { if (it.host.isNotBlank()) add("domain:${it.host}") }
            PHONE_EXTRACT_RE.findAll(cleanedText).forEach { match ->
                val digits = match.value.filter { it.isDigit() }.takeLast(10)
                if (digits.length == 10) add("phone:$digits")
            }
        }.distinct()

        return MessageScanResult(
            source = source,
            sender = sender?.trim()?.ifBlank { null },
            contentPreview = cleanedText.take(240),
            score = finalScore,
            verdict = verdict,
            reasons = reasons.sortedByDescending { it.severity.ordinal },
            headerAnalysis = header,
            linkAnalyses = linkResults,
            mlPrediction = ml,
            strongEvidenceOverride = strongOverride,
            recommendedActions = actions,
            extractedIndicators = indicators,
        )
    }

    private fun buildRecommendedActions(
        verdict: VerdictLevel,
        hasLinks: Boolean,
        categories: Set<String>,
    ): List<String> = when (verdict) {
        VerdictLevel.LIKELY_SCAM -> buildList {
            add("Do not reply, call back, share OTP/PIN, or send any money.")
            if (hasLinks) add("Do not tap the link or download any APK file.")
            if ("BANK_KYC" in categories || "UPI_FRAUD" in categories) {
                add("Check your account only inside your official bank or UPI app.")
            }
            add("If you already clicked or paid, open Emergency Help and call 1930 immediately.")
        }
        VerdictLevel.SUSPICIOUS -> listOf(
            "Verify independently using the official number on the back of your bank card or official website.",
            "Never enter a UPI PIN or OTP to receive money or a refund.",
            "Mark as Scam or Safe below to improve your local history.",
        )
        VerdictLevel.SPAM -> listOf(
            "This looks like unsolicited marketing or spam. Ignore or block the sender.",
            "Avoid clicking shortened promotional links.",
        )
        VerdictLevel.LOW_RISK -> listOf(
            "No known scam indicators were found, but always verify unexpected payment or OTP requests.",
        )
    }
}
