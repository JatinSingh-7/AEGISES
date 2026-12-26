package com.aegises.app.domain.model

enum class VerdictLevel(val displayName: String, val severityRank: Int) {
    LOW_RISK("Low risk", 0),
    SPAM("Spam", 1),
    SUSPICIOUS("Suspicious", 2),
    LIKELY_SCAM("Likely scam", 3),
}

enum class ScanSource(val displayName: String) {
    MANUAL_TEXT("Manual scan"),
    SHARED_TEXT("Shared text"),
    SCREENSHOT_OCR("Screenshot OCR"),
    LINK_CHECK("Link check"),
    SMS_INCOMING("SMS"),
    NOTIFICATION("Notification"),
    APP_SCAN("Installed app"),
    APK_FILE("APK file"),
}

enum class ReasonSeverity { INFO, WARNING, CRITICAL }

data class ThreatReason(
    val code: String,
    val title: String,
    val detail: String,
    val severity: ReasonSeverity,
    val weight: Int = 0,
)

enum class TraiSuffix(val code: String, val label: String) {
    PROMOTIONAL("P", "Promotional"),
    SERVICE("S", "Service"),
    TRANSACTIONAL("T", "Transactional"),
    GOVERNMENT("G", "Government"),
    NONE("", "Unspecified"),
}

data class SenderHeaderAnalysis(
    val rawSender: String,
    val isTraiHeader: Boolean,
    val operatorCode: String? = null,
    val circleCode: String? = null,
    val headerEntity: String? = null,
    val suffix: TraiSuffix = TraiSuffix.NONE,
    val matchedOrganisation: String? = null,
    val organisationCategory: String? = null,
    val isPersonalMobileNumber: Boolean = false,
    val impersonationWarning: String? = null,
)

data class TlsCertificateInfo(
    val subjectCommonName: String?,
    val issuerCommonName: String?,
    val validFromEpochMs: Long?,
    val validUntilEpochMs: Long?,
    val isExpired: Boolean = false,
    val isSelfSignedLikely: Boolean = false,
)

data class LinkAnalysis(
    val rawUrl: String,
    val normalizedUrl: String,
    val host: String,
    val riskScore: Int,
    val verdict: VerdictLevel,
    val isHttps: Boolean,
    val isPunycode: Boolean,
    val isLookalike: Boolean,
    val lookalikeTarget: String? = null,
    val isIpAddress: Boolean,
    val isShortener: Boolean,
    val hasSuspiciousTld: Boolean,
    val isApkDownloadLink: Boolean,
    val redirectChain: List<String> = emptyList(),
    val ssrfBlockedTarget: String? = null,
    val tlsCertificate: TlsCertificateInfo? = null,
    val onlineChecked: Boolean = false,
    val reasons: List<ThreatReason> = emptyList(),
)

data class MlPrediction(
    val scamProbability: Float,
    val detectedLanguage: String,
    val runtimeEngine: String, // "LiteRT" or "JVM-Fallback"
    val weightApplied: Float,
    val note: String? = null,
)

data class MessageScanResult(
    val id: Long = 0,
    val timestampMs: Long = System.currentTimeMillis(),
    val source: ScanSource,
    val sender: String?,
    val contentPreview: String,
    val score: Int,
    val verdict: VerdictLevel,
    val reasons: List<ThreatReason>,
    val headerAnalysis: SenderHeaderAnalysis? = null,
    val linkAnalyses: List<LinkAnalysis> = emptyList(),
    val mlPrediction: MlPrediction? = null,
    val strongEvidenceOverride: Boolean = false,
    val recommendedActions: List<String> = emptyList(),
    val extractedIndicators: List<String> = emptyList(),
    val userFeedback: String? = null, // "SAFE" or "SCAM" or null
    val isSimulated: Boolean = false,
)

data class AppAuditReport(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val isSystemApp: Boolean,
    val installerPackage: String?,
    val installerLabel: String,
    val isSideloaded: Boolean,
    val targetSdk: Int,
    val minSdk: Int,
    val signingCertSha256: String,
    val isDebugSigned: Boolean,
    val requestedPermissions: List<String>,
    val grantedDangerousPermissions: List<String>,
    val exportedComponentsCount: Int,
    val exportedComponentsSample: List<String>,
    val nativeLibraries: List<String>,
    val miningIndicators: List<String>,
    val inferredCategory: String,
    val baselineSourceLabel: String,
    val baselineCollectionDate: String,
    val unusualPermissionsVsBaseline: List<String>,
    val riskScore: Int,
    val verdict: VerdictLevel,
    val reasons: List<ThreatReason>,
    val scannedAtMs: Long = System.currentTimeMillis(),
)

data class ApkScanReport(
    val fileName: String,
    val fileSizeBytes: Long,
    val packageName: String?,
    val appLabel: String?,
    val versionName: String?,
    val targetSdk: Int?,
    val signingCertSha256: String?,
    val permissions: List<String>,
    val nativeLibraries: List<String>,
    val miningIndicators: List<String>,
    val zipEntryCount: Int,
    val totalUncompressedBytes: Long,
    val safetyGuardTriggered: String? = null,
    val riskScore: Int,
    val verdict: VerdictLevel,
    val reasons: List<ThreatReason>,
)

data class PermissionChangeEvent(
    val id: Long = 0,
    val packageName: String,
    val appName: String,
    val permission: String,
    val changeType: String, // "GRANTED", "REVOKED", "RISK_INCREASED", "RISK_DECREASED"
    val previousRiskScore: Int,
    val newRiskScore: Int,
    val detectedAtMs: Long,
)

data class BehaviourSignal(
    val id: Long = 0,
    val packageName: String?,
    val appName: String,
    val signalType: String, // "DATA_SPIKE", "BACKGROUND_ACTIVITY", "CONTACTED_DOMAIN", "SHIZUKU_CPU", "SHIZUKU_SENSOR_OP"
    val summary: String,
    val evidence: String,
    val severity: ReasonSeverity,
    val detectedAtMs: Long,
    val source: String, // "BASIC_STATS", "LOCAL_VPN", "SHIZUKU"
)

data class FraudCluster(
    val clusterKey: String,
    val indicatorType: String, // "DOMAIN", "PHONE", "SENDER", "PACKAGE"
    val indicatorValue: String,
    val linkedSources: List<ScanSource>,
    val occurrenceCount: Int,
    val highestScore: Int,
    val highestVerdict: VerdictLevel,
    val summary: String,
    val lastSeenMs: Long,
)

data class SmsThreadSummary(
    val threadId: Long,
    val address: String,
    val snippet: String,
    val timestampMs: Long,
    val unreadCount: Int,
    val messageCount: Int,
    val latestVerdict: VerdictLevel? = null,
    val latestScore: Int? = null,
)

data class SmsMessageItem(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val timestampMs: Long,
    val isIncoming: Boolean,
    val isMms: Boolean = false,
    val verdict: VerdictLevel? = null,
    val score: Int? = null,
)

data class WeeklyReportSummary(
    val periodStartMs: Long,
    val periodEndMs: Long,
    val totalScans: Int,
    val likelyScamCount: Int,
    val suspiciousCount: Int,
    val spamCount: Int,
    val lowRiskCount: Int,
    val topReasons: List<Pair<String, Int>>,
    val fraudClustersCount: Int,
)
