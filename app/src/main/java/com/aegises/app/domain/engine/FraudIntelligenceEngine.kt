package com.aegises.app.domain.engine

import com.aegises.app.domain.model.AppAuditReport
import com.aegises.app.domain.model.FraudCluster
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.VerdictLevel

/**
 * Correlates findings across Messages, Links, Contacted Domains, and Installed Apps into unified
 * Fraud Clusters WITHOUT double counting scores or inflating alert totals.
 */
class FraudIntelligenceEngine {

    fun buildClusters(
        scans: List<MessageScanResult>,
        apps: List<AppAuditReport>,
        suspiciousDomains: List<String> = emptyList(),
    ): List<FraudCluster> {
        data class Acc(
            val type: String,
            val value: String,
            val sources: MutableSet<ScanSource> = mutableSetOf(),
            val scanIds: MutableSet<Long> = mutableSetOf(),
            var highestScore: Int = 0,
            var highestVerdict: VerdictLevel = VerdictLevel.LOW_RISK,
            var lastSeenMs: Long = 0L,
            var extraAppMatch: String? = null,
        )

        val buckets = LinkedHashMap<String, Acc>()

        for (scan in scans) {
            if (scan.verdict == VerdictLevel.LOW_RISK && scan.score < 25) continue
            // Deduplicate indicators within a single scan so one message never double-counts itself
            for (raw in scan.extractedIndicators.distinct()) {
                val type = raw.substringBefore(':').uppercase()
                val value = raw.substringAfter(':')
                if (value.isBlank()) continue
                val key = "$type:$value"
                val acc = buckets.getOrPut(key) { Acc(type = type, value = value) }
                acc.sources += scan.source
                acc.scanIds += scan.id
                // Use MAX score (never additive) to prevent double counting
                if (scan.score > acc.highestScore) {
                    acc.highestScore = scan.score
                    acc.highestVerdict = scan.verdict
                }
                if (scan.timestampMs > acc.lastSeenMs) {
                    acc.lastSeenMs = scan.timestampMs
                }
            }
        }

        // Cross-link suspicious contacted domains from Local VPN with message links
        for (domain in suspiciousDomains.distinct()) {
            val key = "DOMAIN:${domain.lowercase()}"
            val acc = buckets[key]
            if (acc != null) {
                acc.sources += ScanSource.APP_SCAN
                acc.lastSeenMs = maxOf(acc.lastSeenMs, System.currentTimeMillis())
            }
        }

        // Cross-link risky sideloaded apps mentioning matching tokens or domains
        val riskyApps = apps.filter { it.verdict.severityRank >= VerdictLevel.SUSPICIOUS.severityRank }
        for (app in riskyApps) {
            val pkgLower = app.packageName.lowercase()
            for ((_, acc) in buckets) {
                if (acc.type == "DOMAIN" && pkgLower.contains(acc.value.substringBefore('.'))) {
                    acc.sources += ScanSource.APP_SCAN
                    acc.extraAppMatch = app.appName
                    acc.highestScore = maxOf(acc.highestScore, app.riskScore)
                    if (app.verdict.severityRank > acc.highestVerdict.severityRank) {
                        acc.highestVerdict = app.verdict
                    }
                }
            }
        }

        return buckets.values
            .filter { it.sources.size >= 2 || it.scanIds.size >= 2 }
            .map { acc ->
                val summary = buildString {
                    append("${acc.type.lowercase().replaceFirstChar { it.uppercase() }} '${acc.value}' appeared across ")
                    append("${acc.scanIds.size} unique finding(s) (${acc.sources.joinToString(", ") { it.displayName }}).")
                    if (acc.extraAppMatch != null) {
                        append(" Also linked to app ${acc.extraAppMatch}.")
                    }
                    append(" Combined without double counting (peak risk ${acc.highestScore}/100).")
                }
                FraudCluster(
                    clusterKey = "${acc.type}:${acc.value}",
                    indicatorType = acc.type,
                    indicatorValue = acc.value,
                    linkedSources = acc.sources.toList(),
                    occurrenceCount = acc.scanIds.size,
                    highestScore = acc.highestScore,
                    highestVerdict = acc.highestVerdict,
                    summary = summary,
                    lastSeenMs = acc.lastSeenMs,
                )
            }
            .sortedByDescending { it.highestScore }
    }
}
