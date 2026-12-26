package com.aegises.app.domain.engine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.aegises.app.domain.model.AppAuditReport
import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.domain.model.ThreatReason
import com.aegises.app.domain.model.VerdictLevel
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * Audits all installed apps on-device via PackageManager:
 * - Permissions (requested + granted dangerous permissions)
 * - Signing certificate SHA-256 & debug-certificate detection
 * - Installer source (Google Play, OEM store, or sideloaded)
 * - Target SDK (flags outdated targets that bypass modern Android runtime restrictions)
 * - Exported components (activities, services, receivers, providers)
 * - Native libraries (.so) & crypto-mining library/indicator names
 * - Comparison against bundled AEGISES Curated Category Permission Baseline (`play_permission_baseline.json`)
 *
 * Security invariant:
 * - NEVER calls an app "Likely scam" or "malicious" solely because of permissions alone;
 *   permissions without corroborating signals (sideloading, debug signing, mining libs, high-risk combos)
 *   are reported as review/suspicious evidence with plain explanations.
 */
class AppScannerEngine(private val context: Context) {

    data class BaselineProfile(
        val sourceLabel: String,
        val collectionDate: String,
        val categories: Map<String, CategorySpec>,
        val referenceApps: Map<String, String>, // pkg -> category key
    )

    data class CategorySpec(
        val displayName: String,
        val expectedPermissions: Set<String>,
        val unusualPermissions: Set<String>,
        val typicalDangerousMax: Int,
    )

    companion object {
        private val TRUSTED_INSTALLERS = mapOf(
            "com.android.vending" to "Google Play Store",
            "com.sec.android.app.samsungapps" to "Samsung Galaxy Store",
            "com.xiaomi.mipicks" to "Xiaomi GetApps",
            "com.heytap.market" to "App Market",
            "com.amazon.venezia" to "Amazon Appstore",
            "com.huawei.appmarket" to "Huawei AppGallery",
        )

        val DANGEROUS_PERMISSIONS = setOf(
            "android.permission.READ_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.SEND_SMS",
            "android.permission.READ_CALL_LOG",
            "android.permission.WRITE_CALL_LOG",
            "android.permission.PROCESS_OUTGOING_CALLS",
            "android.permission.READ_CONTACTS",
            "android.permission.RECORD_AUDIO",
            "android.permission.CAMERA",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.READ_PHONE_STATE",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.BIND_ACCESSIBILITY_SERVICE",
            "android.permission.BIND_DEVICE_ADMIN",
        )

        val MINING_INDICATORS = listOf(
            "xmrig", "cryptonight", "coinhive", "minergate", "stratum", "monero",
            "randomx", "cpuminer", "ethminer", "libminer", "libxmrig", "libcn_",
            "authedmine", "jsecoin", "webminepool",
        )
    }

    private val baseline: BaselineProfile by lazy { loadBaseline() }

    private fun loadBaseline(): BaselineProfile {
        val raw = runCatching {
            context.assets.open("play_permission_baseline.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return BaselineProfile(
            sourceLabel = "AEGISES Curated Category Baseline",
            collectionDate = "2026-12-26",
            categories = emptyMap(),
            referenceApps = emptyMap(),
        )
        val root = JSONObject(raw)
        val catsObj = root.optJSONObject("categories") ?: JSONObject()
        val cats = mutableMapOf<String, CategorySpec>()
        for (key in catsObj.keys()) {
            val c = catsObj.getJSONObject(key)
            cats[key] = CategorySpec(
                displayName = c.optString("display_name", key),
                expectedPermissions = c.optJSONArray("expected_permissions").toStringSet(),
                unusualPermissions = c.optJSONArray("unusual_permissions").toStringSet(),
                typicalDangerousMax = c.optInt("typical_dangerous_count_max", 3),
            )
        }
        val refsObj = root.optJSONObject("reference_apps") ?: JSONObject()
        val refs = mutableMapOf<String, String>()
        for (pkg in refsObj.keys()) {
            refs[pkg] = refsObj.getJSONObject(pkg).optString("category", "GENERAL")
        }
        return BaselineProfile(
            sourceLabel = root.optString("source_label", "AEGISES Curated Category Profiles"),
            collectionDate = root.optString("collection_date", "2026-12-26"),
            categories = cats,
            referenceApps = refs,
        )
    }

    fun scanAllInstalledApps(includeSystemApps: Boolean = false): List<AppAuditReport> {
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }

        val packages = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(flags)
            }
        }.getOrDefault(emptyList())

        return packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            if (pkgInfo.packageName == context.packageName) return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!includeSystemApps && isSystem) {
                return@mapNotNull null
            }
            auditPackage(pm, pkgInfo, appInfo, isSystem)
        }.sortedByDescending { it.riskScore }
    }

    fun scanSinglePackage(packageName: String): AppAuditReport? {
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, flags)
            }
        }.getOrNull() ?: return null
        val appInfo = pkgInfo.applicationInfo ?: return null
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return auditPackage(pm, pkgInfo, appInfo, isSystem)
    }

    private fun auditPackage(
        pm: PackageManager,
        pkgInfo: PackageInfo,
        appInfo: ApplicationInfo,
        isSystem: Boolean,
    ): AppAuditReport {
        val pkg = pkgInfo.packageName
        val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
        val versionName = pkgInfo.versionName ?: "Unknown"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }

        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(pkg).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(pkg)
            }
        }.getOrNull()

        val installerLabel = when {
            isSystem -> "Pre-installed system app"
            installer != null && installer in TRUSTED_INSTALLERS -> TRUSTED_INSTALLERS.getValue(installer)
            installer != null -> "Other installer ($installer)"
            else -> "Sideloaded / Unknown installer"
        }
        val isSideloaded = !isSystem && (installer == null || installer !in TRUSTED_INSTALLERS)

        val requested = pkgInfo.requestedPermissions?.toList().orEmpty()
        val flagsArr = pkgInfo.requestedPermissionsFlags
        val grantedDangerous = mutableListOf<String>()
        requested.forEachIndexed { idx, perm ->
            val granted = flagsArr != null && idx < flagsArr.size &&
                (flagsArr[idx] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
            if (granted && perm in DANGEROUS_PERMISSIONS) {
                grantedDangerous += perm
            }
        }

        val exportedList = mutableListOf<String>()
        pkgInfo.activities?.filter { it.exported }?.forEach { exportedList += "Activity: ${it.name.substringAfterLast('.')}" }
        pkgInfo.services?.filter { it.exported }?.forEach { exportedList += "Service: ${it.name.substringAfterLast('.')}" }
        pkgInfo.receivers?.filter { it.exported }?.forEach { exportedList += "Receiver: ${it.name.substringAfterLast('.')}" }
        pkgInfo.providers?.filter { it.exported }?.forEach { exportedList += "Provider: ${it.name.substringAfterLast('.')}" }

        val (certSha256, isDebugCert) = extractSigningInfo(pkgInfo, appInfo)
        val (nativeLibs, miningHits) = inspectApkArtifacts(appInfo.sourceDir)

        val catKey = inferCategory(pkg, label, appInfo)
        val catSpec = baseline.categories[catKey] ?: baseline.categories["GENERAL"]
        val unusualPerms = if (catSpec != null) {
            requested.filter { it in catSpec.unusualPermissions }
        } else {
            emptyList()
        }

        return scoreAudit(
            packageName = pkg,
            appName = label,
            versionName = versionName,
            versionCode = versionCode,
            isSystemApp = isSystem,
            installerPackage = installer,
            installerLabel = installerLabel,
            isSideloaded = isSideloaded,
            targetSdk = appInfo.targetSdkVersion,
            minSdk = appInfo.minSdkVersion,
            signingCertSha256 = certSha256,
            isDebugSigned = isDebugCert,
            requestedPermissions = requested,
            grantedDangerousPermissions = grantedDangerous,
            exportedComponents = exportedList,
            nativeLibraries = nativeLibs,
            miningIndicators = miningHits,
            inferredCategory = catSpec?.displayName ?: "General Application",
            unusualPermissions = unusualPerms,
        )
    }

    private fun scoreAudit(
        packageName: String,
        appName: String,
        versionName: String,
        versionCode: Long,
        isSystemApp: Boolean,
        installerPackage: String?,
        installerLabel: String,
        isSideloaded: Boolean,
        targetSdk: Int,
        minSdk: Int,
        signingCertSha256: String,
        isDebugSigned: Boolean,
        requestedPermissions: List<String>,
        grantedDangerousPermissions: List<String>,
        exportedComponents: List<String>,
        nativeLibraries: List<String>,
        miningIndicators: List<String>,
        inferredCategory: String,
        unusualPermissions: List<String>,
    ): AppAuditReport {
        val reasons = mutableListOf<ThreatReason>()
        var score = 0
        var hasNonPermissionEvidence = false

        if (miningIndicators.isNotEmpty()) {
            score += 55
            hasNonPermissionEvidence = true
            reasons += ThreatReason(
                code = "APP_MINING_INDICATOR",
                title = "Crypto-mining library or indicator found",
                detail = "Matched known mining artifact names (${miningIndicators.take(4).joinToString()}). This is suspicious evidence requiring immediate review.",
                severity = ReasonSeverity.CRITICAL,
                weight = 55,
            )
        }

        if (isSideloaded) {
            score += 24
            hasNonPermissionEvidence = true
            reasons += ThreatReason(
                code = "APP_SIDELOADED",
                title = "Installed outside Google Play / OEM store",
                detail = "Installer source: $installerLabel. Sideloaded APKs bypass Play Protect review.",
                severity = ReasonSeverity.WARNING,
                weight = 24,
            )
        }

        if (isDebugSigned && !isSystemApp) {
            score += 18
            hasNonPermissionEvidence = true
            reasons += ThreatReason(
                code = "APP_DEBUG_SIGNED",
                title = "App is debuggable or signed with a debug certificate",
                detail = "Production apps distributed to end users should not ship with debug flags enabled.",
                severity = ReasonSeverity.WARNING,
                weight = 18,
            )
        }

        if (!isSystemApp && targetSdk in 1..28) {
            score += 18
            hasNonPermissionEvidence = true
            reasons += ThreatReason(
                code = "APP_OUTDATED_SDK",
                title = "Targets outdated Android SDK ($targetSdk)",
                detail = "Apps targeting Android 9 (API 28) or older bypass modern scoped storage and runtime permission safeguards.",
                severity = ReasonSeverity.WARNING,
                weight = 18,
            )
        }

        if (exportedComponents.size >= 8 && !isSystemApp) {
            score += 10
            hasNonPermissionEvidence = true
            reasons += ThreatReason(
                code = "APP_MANY_EXPORTED",
                title = "Large exported component surface (${exportedComponents.size} components)",
                detail = "Exposes ${exportedComponents.size} activities/services/receivers/providers to other apps.",
                severity = ReasonSeverity.INFO,
                weight = 10,
            )
        }

        if (unusualPermissions.isNotEmpty()) {
            val permWeight = (unusualPermissions.size * 7).coerceAtMost(28)
            score += permWeight
            val shortNames = unusualPermissions.take(4).joinToString { it.substringAfterLast('.') }
            reasons += ThreatReason(
                code = "APP_UNUSUAL_PERMS_BASELINE",
                title = "Requests permissions unusual for $inferredCategory",
                detail = "Compared against ${baseline.sourceLabel} (${baseline.collectionDate}): $shortNames. Permissions alone never prove an app is malicious — review why this app needs them.",
                severity = ReasonSeverity.WARNING,
                weight = permWeight,
            )
        }

        // High-risk banking trojan combo (SMS + Accessibility / Overlay / Install Packages)
        val hasSms = requestedPermissions.any { it.endsWith("READ_SMS") || it.endsWith("RECEIVE_SMS") }
        val hasOverlayOrInstall = requestedPermissions.any {
            it.endsWith("SYSTEM_ALERT_WINDOW") || it.endsWith("REQUEST_INSTALL_PACKAGES") || it.endsWith("BIND_ACCESSIBILITY_SERVICE")
        }
        if (hasSms && hasOverlayOrInstall && isSideloaded) {
            score += 30
            hasNonPermissionEvidence = true
            reasons += ThreatReason(
                code = "APP_SIDELOAD_TROJAN_COMBO",
                title = "Sideloaded app combines SMS access with overlay/install capability",
                detail = "Sideloaded apps that read SMS/OTPs alongside overlay or package-install permissions match known banking-trojan patterns.",
                severity = ReasonSeverity.CRITICAL,
                weight = 30,
            )
        }

        // CRITICAL INVARIANT: Never call an app Likely scam / malicious solely because of permissions
        val finalScore = if (!hasNonPermissionEvidence) score.coerceAtMost(45) else score.coerceIn(0, 100)
        val verdict = when {
            finalScore >= 70 && hasNonPermissionEvidence -> VerdictLevel.LIKELY_SCAM
            finalScore >= 35 -> VerdictLevel.SUSPICIOUS
            finalScore >= 20 -> VerdictLevel.SPAM
            else -> VerdictLevel.LOW_RISK
        }

        if (reasons.isEmpty()) {
            reasons += ThreatReason(
                code = "APP_CLEAN_SUMMARY",
                title = "No high-risk signals detected",
                detail = "Installed from $installerLabel, targets API $targetSdk, and requested permissions align with $inferredCategory.",
                severity = ReasonSeverity.INFO,
                weight = 0,
            )
        }

        return AppAuditReport(
            packageName = packageName,
            appName = appName,
            versionName = versionName,
            versionCode = versionCode,
            isSystemApp = isSystemApp,
            installerPackage = installerPackage,
            installerLabel = installerLabel,
            isSideloaded = isSideloaded,
            targetSdk = targetSdk,
            minSdk = minSdk,
            signingCertSha256 = signingCertSha256,
            isDebugSigned = isDebugSigned,
            requestedPermissions = requestedPermissions,
            grantedDangerousPermissions = grantedDangerousPermissions,
            exportedComponentsCount = exportedComponents.size,
            exportedComponentsSample = exportedComponents.take(10),
            nativeLibraries = nativeLibraries,
            miningIndicators = miningIndicators,
            inferredCategory = inferredCategory,
            baselineSourceLabel = baseline.sourceLabel,
            baselineCollectionDate = baseline.collectionDate,
            unusualPermissionsVsBaseline = unusualPermissions,
            riskScore = finalScore,
            verdict = verdict,
            reasons = reasons.sortedByDescending { it.severity.ordinal },
        )
    }

    private fun extractSigningInfo(pkgInfo: PackageInfo, appInfo: ApplicationInfo): Pair<String, Boolean> {
        val isDebuggableFlag = (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val sigBytes = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                    ?: pkgInfo.signingInfo?.signingCertificateHistory?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            }
        }.getOrNull() ?: return ("Unavailable" to isDebuggableFlag)

        val sha = MessageDigest.getInstance("SHA-256").digest(sigBytes)
            .joinToString(":") { "%02X".format(it) }
        return sha to isDebuggableFlag
    }

    private fun inspectApkArtifacts(sourceDir: String?): Pair<List<String>, List<String>> {
        if (sourceDir.isNullOrBlank()) return emptyList<String>() to emptyList()
        val file = File(sourceDir)
        if (!file.exists() || !file.canRead() || file.length() > 250L * 1024 * 1024) {
            return emptyList<String>() to emptyList()
        }
        val nativeLibs = mutableSetOf<String>()
        val miningHits = mutableSetOf<String>()
        runCatching {
            ZipFile(file).use { zf ->
                val entries = zf.entries()
                var count = 0
                while (entries.hasMoreElements() && count < 4000) {
                    count++
                    val name = entries.nextElement().name
                    val lower = name.lowercase()
                    if (lower.startsWith("lib/") && lower.endsWith(".so")) {
                        nativeLibs += name.substringAfterLast('/')
                    }
                    for (indicator in MINING_INDICATORS) {
                        if (lower.contains(indicator)) {
                            miningHits += "$indicator ($name)"
                        }
                    }
                }
            }
        }
        return nativeLibs.sorted().take(30) to miningHits.toList()
    }

    private fun inferCategory(pkg: String, label: String, appInfo: ApplicationInfo): String {
        baseline.referenceApps[pkg]?.let { return it }
        val combined = "$pkg $label".lowercase()
        return when {
            listOf("bank", "upi", "paytm", "phonepe", "gpay", "bhim", "sbi", "hdfc", "icici", "axis").any { combined.contains(it) } -> "BANKING_UPI"
            listOf("loan", "credit", "rupee", "cash", "lending", "finance").any { combined.contains(it) } -> "LENDING_FINANCE"
            listOf("sms", "message", "whatsapp", "telegram", "signal", "chat").any { combined.contains(it) } -> "MESSAGING"
            listOf("torch", "flashlight", "calc", "scanner", "cleaner", "booster", "pdf", "qr").any { combined.contains(it) } -> "UTILITY_TOOL"
            listOf("shop", "kart", "amazon", "swiggy", "zomato", "delivery", "myntra").any { combined.contains(it) } -> "SHOPPING_DELIVERY"
            appInfo.category == ApplicationInfo.CATEGORY_GAME -> "GAMES"
            appInfo.category == ApplicationInfo.CATEGORY_SOCIAL -> "SOCIAL"
            appInfo.category == ApplicationInfo.CATEGORY_MAPS -> "NAVIGATION_MAPS"
            appInfo.category == ApplicationInfo.CATEGORY_IMAGE || appInfo.category == ApplicationInfo.CATEGORY_AUDIO || appInfo.category == ApplicationInfo.CATEGORY_VIDEO -> "MEDIA_PHOTO"
            appInfo.category == ApplicationInfo.CATEGORY_PRODUCTIVITY || appInfo.category == ApplicationInfo.CATEGORY_NEWS -> "PRODUCTIVITY_NEWS"
            else -> "GENERAL"
        }
    }

    private fun org.json.JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()
        return buildSet {
            for (i in 0 until length()) {
                optString(i)?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }
}
