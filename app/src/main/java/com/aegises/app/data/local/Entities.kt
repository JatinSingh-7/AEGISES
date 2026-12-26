package com.aegises.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "scan_records",
    indices = [Index("timestampMs"), Index("verdict"), Index("source"), Index("isSimulated")],
)
data class ScanRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val source: String,
    val sender: String?,
    val contentPreview: String, // Privacy-minimized snippet (max 240 chars)
    val score: Int,
    val verdict: String,
    val reasonsJson: String,
    val indicatorsCsv: String,
    val headerSummary: String?,
    val mlSummary: String?,
    val recommendedActionsJson: String,
    val strongEvidenceOverride: Boolean,
    val userFeedback: String? = null, // SAFE, SCAM, null
    val isSimulated: Boolean = false,
)

@Entity(tableName = "trusted_senders")
data class TrustedSenderEntity(
    @PrimaryKey val normalizedSender: String,
    val displaySender: String,
    val note: String,
    val addedAtMs: Long,
)

@Entity(tableName = "app_audits")
data class AppAuditEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val versionName: String,
    val isSystemApp: Boolean,
    val isSideloaded: Boolean,
    val installerLabel: String,
    val targetSdk: Int,
    val signingCertSha256: String,
    val grantedDangerousCsv: String,
    val unusualPermissionsCsv: String,
    val miningIndicatorsCsv: String,
    val inferredCategory: String,
    val riskScore: Int,
    val verdict: String,
    val reasonsJson: String,
    val scannedAtMs: Long,
)

@Entity(
    tableName = "permission_changes",
    indices = [Index("detectedAtMs"), Index("packageName")],
)
data class PermissionChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val permission: String,
    val changeType: String,
    val previousRiskScore: Int,
    val newRiskScore: Int,
    val detectedAtMs: Long,
)

@Entity(
    tableName = "behaviour_events",
    indices = [Index("detectedAtMs"), Index("source")],
)
data class BehaviourEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String?,
    val appName: String,
    val signalType: String,
    val summary: String,
    val evidence: String,
    val severity: String,
    val source: String,
    val detectedAtMs: Long,
)

@Entity(
    tableName = "contacted_domains",
    indices = [Index("lastSeenMs")],
)
data class ContactedDomainEntity(
    @PrimaryKey val domain: String,
    val hitCount: Int,
    val protocol: String, // DNS or TLS_SNI
    val isSuspicious: Boolean,
    val reason: String?,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
)
