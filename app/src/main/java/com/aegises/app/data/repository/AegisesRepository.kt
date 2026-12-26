package com.aegises.app.data.repository

import android.content.Context
import com.aegises.app.core.security.KeystorePassphraseManager
import com.aegises.app.data.local.AegisesDatabase
import com.aegises.app.data.local.AppAuditEntity
import com.aegises.app.data.local.BehaviourEventEntity
import com.aegises.app.data.local.ContactedDomainEntity
import com.aegises.app.data.local.PermissionChangeEntity
import com.aegises.app.data.local.ScanRecordEntity
import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.local.TrustedSenderEntity
import com.aegises.app.domain.model.AppAuditReport
import com.aegises.app.domain.model.BehaviourSignal
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.PermissionChangeEvent
import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.ThreatReason
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.domain.model.WeeklyReportSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class AegisesRepository(
    private val context: Context,
    private val db: AegisesDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val passphraseManager: KeystorePassphraseManager,
) {
    private val scanDao = db.scanRecordDao()
    private val trustedDao = db.trustedSenderDao()
    private val appDao = db.appAuditDao()
    private val permChangeDao = db.permissionChangeDao()
    private val behaviourDao = db.behaviourEventDao()
    private val domainDao = db.contactedDomainDao()

    fun observeAllScans(): Flow<List<MessageScanResult>> =
        scanDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeRealScans(): Flow<List<MessageScanResult>> =
        scanDao.observeRealOnly().map { list -> list.map { it.toDomain() } }

    fun observeSimulatedScans(): Flow<List<MessageScanResult>> =
        scanDao.observeSimulatedOnly().map { list -> list.map { it.toDomain() } }

    fun observeRecentScans(limit: Int = 15): Flow<List<MessageScanResult>> =
        scanDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    suspend fun getScanById(id: Long): MessageScanResult? =
        scanDao.getById(id)?.toDomain()

    suspend fun saveScanResult(result: MessageScanResult): Long {
        val entity = ScanRecordEntity(
            timestampMs = result.timestampMs,
            source = result.source.name,
            sender = result.sender,
            contentPreview = result.contentPreview.take(240), // strict data minimization
            score = result.score,
            verdict = result.verdict.name,
            reasonsJson = encodeReasons(result.reasons),
            indicatorsCsv = result.extractedIndicators.joinToString("|"),
            headerSummary = result.headerAnalysis?.let { h ->
                buildString {
                    append(h.rawSender)
                    h.matchedOrganisation?.let { append(" • $it") }
                    if (h.suffix.code.isNotEmpty()) append(" (-${h.suffix.code} ${h.suffix.label})")
                }
            },
            mlSummary = result.mlPrediction?.let { ml ->
                "${ml.runtimeEngine} (${ml.detectedLanguage}): ${(ml.scamProbability * 100).toInt()}%"
            },
            recommendedActionsJson = JSONArray(result.recommendedActions).toString(),
            strongEvidenceOverride = result.strongEvidenceOverride,
            userFeedback = result.userFeedback,
            isSimulated = result.isSimulated,
        )
        return scanDao.insert(entity)
    }

    suspend fun setFeedback(scanId: Long, feedback: String?) {
        scanDao.updateFeedback(scanId, feedback)
    }

    suspend fun deleteScan(scanId: Long) {
        scanDao.deleteById(scanId)
    }

    suspend fun clearSimulatedScans() {
        scanDao.deleteAllSimulated()
    }

    suspend fun clearScanHistory() {
        scanDao.deleteAll()
    }

    fun observeTrustedSenders(): Flow<List<TrustedSenderEntity>> = trustedDao.observeAll()

    suspend fun isSenderTrusted(sender: String?): Boolean {
        val norm = normalizeSender(sender) ?: return false
        return trustedDao.isTrusted(norm)
    }

    suspend fun addTrustedSender(sender: String, note: String = "Marked safe by user") {
        val norm = normalizeSender(sender) ?: return
        trustedDao.upsert(
            TrustedSenderEntity(
                normalizedSender = norm,
                displaySender = sender.trim(),
                note = note,
                addedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeTrustedSender(normalizedSender: String) {
        trustedDao.remove(normalizedSender)
    }

    fun observeAppAudits(): Flow<List<AppAuditReport>> =
        appDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observePermissionChanges(): Flow<List<PermissionChangeEvent>> =
        permChangeDao.observeAll().map { list -> list.map { it.toDomain() } }

    /**
     * Persists a fresh app scan and computes real permission-grant, revoke, and risk-delta events
     * against the previous snapshot stored in Room.
     */
    suspend fun saveAppAuditsAndTrackChanges(reports: List<AppAuditReport>) {
        withContext(Dispatchers.IO) {
            val previousByPkg = appDao.getAllSnapshot().associateBy { it.packageName }
            val now = System.currentTimeMillis()
            val changes = mutableListOf<PermissionChangeEntity>()

            for (report in reports) {
                val prev = previousByPkg[report.packageName]
                if (prev != null) {
                    val prevPerms = prev.grantedDangerousCsv.split('|').filter { it.isNotBlank() }.toSet()
                    val currPerms = report.grantedDangerousPermissions.toSet()

                    for (added in currPerms - prevPerms) {
                        changes += PermissionChangeEntity(
                            packageName = report.packageName,
                            appName = report.appName,
                            permission = added,
                            changeType = "GRANTED",
                            previousRiskScore = prev.riskScore,
                            newRiskScore = report.riskScore,
                            detectedAtMs = now,
                        )
                    }
                    for (removed in prevPerms - currPerms) {
                        changes += PermissionChangeEntity(
                            packageName = report.packageName,
                            appName = report.appName,
                            permission = removed,
                            changeType = "REVOKED",
                            previousRiskScore = prev.riskScore,
                            newRiskScore = report.riskScore,
                            detectedAtMs = now,
                        )
                    }
                    if (kotlin.math.abs(report.riskScore - prev.riskScore) >= 10) {
                        changes += PermissionChangeEntity(
                            packageName = report.packageName,
                            appName = report.appName,
                            permission = "OVERALL_RISK_SCORE",
                            changeType = if (report.riskScore > prev.riskScore) "RISK_INCREASED" else "RISK_DECREASED",
                            previousRiskScore = prev.riskScore,
                            newRiskScore = report.riskScore,
                            detectedAtMs = now,
                        )
                    }
                }
            }

            appDao.upsertAll(reports.map { it.toEntity() })
            if (changes.isNotEmpty()) {
                permChangeDao.insertAll(changes)
            }
        }
    }

    fun observeBehaviourSignals(): Flow<List<BehaviourSignal>> =
        behaviourDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun recordBehaviourSignals(signals: List<BehaviourSignal>) {
        if (signals.isEmpty()) return
        behaviourDao.insertAll(
            signals.map {
                BehaviourEventEntity(
                    packageName = it.packageName,
                    appName = it.appName,
                    signalType = it.signalType,
                    summary = it.summary,
                    evidence = it.evidence,
                    severity = it.severity.name,
                    source = it.source,
                    detectedAtMs = it.detectedAtMs,
                )
            },
        )
    }

    fun observeContactedDomains(): Flow<List<ContactedDomainEntity>> = domainDao.observeAll()

    suspend fun recordContactedDomain(
        domain: String,
        protocol: String,
        isSuspicious: Boolean,
        reason: String?,
    ) {
        val clean = domain.trim().lowercase()
        if (clean.isBlank()) return
        val now = System.currentTimeMillis()
        val existing = domainDao.getByDomain(clean)
        domainDao.upsert(
            ContactedDomainEntity(
                domain = clean,
                hitCount = (existing?.hitCount ?: 0) + 1,
                protocol = protocol,
                isSuspicious = isSuspicious || (existing?.isSuspicious == true),
                reason = reason ?: existing?.reason,
                firstSeenMs = existing?.firstSeenMs ?: now,
                lastSeenMs = now,
            ),
        )
    }

    suspend fun buildWeeklyReport(fraudClustersCount: Int): WeeklyReportSummary {
        val now = System.currentTimeMillis()
        val weekAgo = now - 7L * 24L * 60L * 60L * 1000L
        val records = scanDao.getRealSince(weekAgo).map { it.toDomain() }
        val reasonCounts = LinkedHashMap<String, Int>()
        for (rec in records) {
            for (r in rec.reasons) {
                if (r.severity != ReasonSeverity.INFO) {
                    reasonCounts[r.title] = (reasonCounts[r.title] ?: 0) + 1
                }
            }
        }
        return WeeklyReportSummary(
            periodStartMs = weekAgo,
            periodEndMs = now,
            totalScans = records.size,
            likelyScamCount = records.count { it.verdict == VerdictLevel.LIKELY_SCAM },
            suspiciousCount = records.count { it.verdict == VerdictLevel.SUSPICIOUS },
            spamCount = records.count { it.verdict == VerdictLevel.SPAM },
            lowRiskCount = records.count { it.verdict == VerdictLevel.LOW_RISK },
            topReasons = reasonCounts.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
            fraudClustersCount = fraudClustersCount,
        )
    }

    /**
     * Complete local Delete-All: wipes all Room tables, DataStore settings, temporary APK/OCR caches.
     */
    suspend fun deleteAllUserData() {
        withContext(Dispatchers.IO) {
            scanDao.deleteAll()
            trustedDao.deleteAll()
            appDao.deleteAll()
            permChangeDao.deleteAll()
            behaviourDao.deleteAll()
            domainDao.deleteAll()
            settingsDataStore.clearAll()
            context.cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("apk_inspect_") || f.name.startsWith("ocr_")) {
                    f.deleteRecursively()
                }
            }
        }
    }

    private fun normalizeSender(sender: String?): String? {
        val s = sender?.trim()?.lowercase()?.replace(" ", "") ?: return null
        return s.ifBlank { null }
    }

    private fun encodeReasons(reasons: List<ThreatReason>): String {
        val arr = JSONArray()
        for (r in reasons) {
            arr.put(
                JSONObject().apply {
                    put("code", r.code)
                    put("title", r.title)
                    put("detail", r.detail)
                    put("severity", r.severity.name)
                    put("weight", r.weight)
                },
            )
        }
        return arr.toString()
    }

    private fun decodeReasons(json: String): List<ThreatReason> {
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ThreatReason(
                            code = o.optString("code"),
                            title = o.optString("title"),
                            detail = o.optString("detail"),
                            severity = runCatching { ReasonSeverity.valueOf(o.optString("severity")) }
                                .getOrDefault(ReasonSeverity.INFO),
                            weight = o.optInt("weight", 0),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun ScanRecordEntity.toDomain(): MessageScanResult {
        val actions = runCatching {
            val arr = JSONArray(recommendedActionsJson)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
        return MessageScanResult(
            id = id,
            timestampMs = timestampMs,
            source = runCatching { ScanSource.valueOf(source) }.getOrDefault(ScanSource.MANUAL_TEXT),
            sender = sender,
            contentPreview = contentPreview,
            score = score,
            verdict = runCatching { VerdictLevel.valueOf(verdict) }.getOrDefault(VerdictLevel.LOW_RISK),
            reasons = decodeReasons(reasonsJson),
            strongEvidenceOverride = strongEvidenceOverride,
            recommendedActions = actions,
            extractedIndicators = indicatorsCsv.split('|').filter { it.isNotBlank() },
            userFeedback = userFeedback,
            isSimulated = isSimulated,
        )
    }

    private fun AppAuditReport.toEntity(): AppAuditEntity = AppAuditEntity(
        packageName = packageName,
        appName = appName,
        versionName = versionName,
        isSystemApp = isSystemApp,
        isSideloaded = isSideloaded,
        installerLabel = installerLabel,
        targetSdk = targetSdk,
        signingCertSha256 = signingCertSha256,
        grantedDangerousCsv = grantedDangerousPermissions.joinToString("|"),
        unusualPermissionsCsv = unusualPermissionsVsBaseline.joinToString("|"),
        miningIndicatorsCsv = miningIndicators.joinToString("|"),
        inferredCategory = inferredCategory,
        riskScore = riskScore,
        verdict = verdict.name,
        reasonsJson = encodeReasons(reasons),
        scannedAtMs = scannedAtMs,
    )

    private fun AppAuditEntity.toDomain(): AppAuditReport = AppAuditReport(
        packageName = packageName,
        appName = appName,
        versionName = versionName,
        versionCode = 0L,
        isSystemApp = isSystemApp,
        installerPackage = null,
        installerLabel = installerLabel,
        isSideloaded = isSideloaded,
        targetSdk = targetSdk,
        minSdk = 0,
        signingCertSha256 = signingCertSha256,
        isDebugSigned = false,
        requestedPermissions = emptyList(),
        grantedDangerousPermissions = grantedDangerousCsv.split('|').filter { it.isNotBlank() },
        exportedComponentsCount = 0,
        exportedComponentsSample = emptyList(),
        nativeLibraries = emptyList(),
        miningIndicators = miningIndicatorsCsv.split('|').filter { it.isNotBlank() },
        inferredCategory = inferredCategory,
        baselineSourceLabel = "AEGISES Curated Category Profiles (Hand-Built)",
        baselineCollectionDate = "2026-12-26",
        unusualPermissionsVsBaseline = unusualPermissionsCsv.split('|').filter { it.isNotBlank() },
        riskScore = riskScore,
        verdict = runCatching { VerdictLevel.valueOf(verdict) }.getOrDefault(VerdictLevel.LOW_RISK),
        reasons = decodeReasons(reasonsJson),
        scannedAtMs = scannedAtMs,
    )

    private fun PermissionChangeEntity.toDomain() = PermissionChangeEvent(
        id = id,
        packageName = packageName,
        appName = appName,
        permission = permission,
        changeType = changeType,
        previousRiskScore = previousRiskScore,
        newRiskScore = newRiskScore,
        detectedAtMs = detectedAtMs,
    )

    private fun BehaviourEventEntity.toDomain() = BehaviourSignal(
        id = id,
        packageName = packageName,
        appName = appName,
        signalType = signalType,
        summary = summary,
        evidence = evidence,
        severity = runCatching { ReasonSeverity.valueOf(severity) }.getOrDefault(ReasonSeverity.INFO),
        detectedAtMs = detectedAtMs,
        source = source,
    )
}
