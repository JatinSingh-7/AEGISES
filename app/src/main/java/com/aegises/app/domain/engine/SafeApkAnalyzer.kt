package com.aegises.app.domain.engine

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.aegises.app.domain.model.ApkScanReport
import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.domain.model.ThreatReason
import com.aegises.app.domain.model.VerdictLevel
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Static, non-executing analyzer for user-picked APK files.
 *
 * Hardened against malicious archives:
 * - NEVER installs, loads (DexClassLoader), or executes the APK.
 * - Enforces hard file size cap (150 MB).
 * - Enforces ZIP bomb guards: max 10,000 entries, max 300 MB cumulative uncompressed bytes,
 *   and max 100:1 compression ratio per entry.
 * - Rejects ZIP path traversal (`../`, leading `/`, backslash traversal).
 */
class SafeApkAnalyzer(private val context: Context? = null) {

    companion object {
        const val MAX_APK_SIZE_BYTES = 150L * 1024L * 1024L
        const val MAX_UNCOMPRESSED_BYTES = 300L * 1024L * 1024L
        const val MAX_ZIP_ENTRIES = 10_000
        const val MAX_COMPRESSION_RATIO = 100.0
    }

    fun analyzeUri(uri: Uri, displayName: String = "selected.apk"): ApkScanReport {
        val ctx = context ?: error("Context required for URI scanning")
        val tempFile = File(ctx.cacheDir, "apk_inspect_${System.currentTimeMillis()}.apk")
        try {
            var copiedBytes = 0L
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        copiedBytes += read
                        if (copiedBytes > MAX_APK_SIZE_BYTES) {
                            return buildGuardFailure(
                                fileName = displayName,
                                fileSizeBytes = copiedBytes,
                                guardTitle = "APK exceeds 150 MB safety limit",
                                guardDetail = "AEGISES stopped reading after 150 MB to prevent storage or memory exhaustion.",
                            )
                        }
                        out.write(buf, 0, read)
                    }
                }
            } ?: return buildGuardFailure(
                fileName = displayName,
                fileSizeBytes = 0L,
                guardTitle = "Could not open selected APK file",
                guardDetail = "Android did not provide read access to the selected file.",
            )

            val streamReport = tempFile.inputStream().use { analyzeStream(it, displayName, copiedBytes) }
            if (streamReport.safetyGuardTriggered != null) {
                return streamReport
            }

            // Enrich with PackageManager archive parser (pure static metadata read, never executes code)
            val pm = ctx.packageManager
            val flags = PackageManager.GET_PERMISSIONS or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    PackageManager.GET_SIGNING_CERTIFICATES
                } else {
                    @Suppress("DEPRECATION")
                    PackageManager.GET_SIGNATURES
                }
            val pkgInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(tempFile.absolutePath, flags)
                }
            }.getOrNull()

            if (pkgInfo == null) return streamReport

            val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
            val targetSdk = pkgInfo.applicationInfo?.targetSdkVersion
            val certSha = runCatching {
                val bytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                } else {
                    @Suppress("DEPRECATION")
                    pkgInfo.signatures?.firstOrNull()?.toByteArray()
                }
                bytes?.let { b ->
                    MessageDigest.getInstance("SHA-256").digest(b).joinToString(":") { "%02X".format(it) }
                }
            }.getOrNull()

            val extraReasons = streamReport.reasons.toMutableList()
            var score = streamReport.riskScore
            val hasSms = perms.any { it.endsWith("READ_SMS") || it.endsWith("RECEIVE_SMS") || it.endsWith("SEND_SMS") }
            val hasAccessibilityOrInstall = perms.any {
                it.endsWith("BIND_ACCESSIBILITY_SERVICE") || it.endsWith("REQUEST_INSTALL_PACKAGES") || it.endsWith("SYSTEM_ALERT_WINDOW")
            }
            if (hasSms && hasAccessibilityOrInstall) {
                score += 40
                extraReasons += ThreatReason(
                    code = "APK_TROJAN_PERMISSION_COMBO",
                    title = "Uninstalled APK requests SMS + Accessibility/Overlay/Install permissions",
                    detail = "This sideloaded APK combines OTP-reading permissions with device control/overlay permissions — a hallmark of Indian banking/RTO/KYC trojans.",
                    severity = ReasonSeverity.CRITICAL,
                    weight = 40,
                )
            } else if (hasSms) {
                score += 20
                extraReasons += ThreatReason(
                    code = "APK_SMS_PERMISSION",
                    title = "APK requests SMS access",
                    detail = "Requests SMS permissions outside the Play Store. Be cautious of fake KYC, courier, or e-Challan APKs.",
                    severity = ReasonSeverity.WARNING,
                    weight = 20,
                )
            }
            if (targetSdk != null && targetSdk in 1..28) {
                score += 18
                extraReasons += ThreatReason(
                    code = "APK_OUTDATED_SDK",
                    title = "Targets outdated Android SDK ($targetSdk)",
                    detail = "Older targetSdk levels bypass newer Android security restrictions.",
                    severity = ReasonSeverity.WARNING,
                    weight = 18,
                )
            }

            val finalScore = score.coerceIn(0, 100)
            return streamReport.copy(
                packageName = pkgInfo.packageName,
                appLabel = pkgInfo.applicationInfo?.nonLocalizedLabel?.toString() ?: pkgInfo.packageName,
                versionName = pkgInfo.versionName,
                targetSdk = targetSdk,
                signingCertSha256 = certSha,
                permissions = perms,
                riskScore = finalScore,
                verdict = scoreToVerdict(finalScore),
                reasons = extraReasons.sortedByDescending { it.severity.ordinal },
            )
        } finally {
            tempFile.delete()
        }
    }

    /**
     * Pure-JVM stream validator (directly unit-testable with crafted ZIP bombs and path traversal entries).
     */
    fun analyzeStream(
        inputStream: InputStream,
        fileName: String,
        fileSizeBytes: Long,
    ): ApkScanReport {
        if (fileSizeBytes > MAX_APK_SIZE_BYTES) {
            return buildGuardFailure(
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                guardTitle = "APK exceeds 150 MB safety limit",
                guardDetail = "File size ($fileSizeBytes bytes) exceeded AEGISES's safe inspection threshold.",
            )
        }

        val nativeLibs = mutableSetOf<String>()
        val miningHits = mutableSetOf<String>()
        var hasAndroidManifest = false
        var hasDex = false
        var hasMetaInfSig = false
        var entryCount = 0
        var totalUncompressed = 0L

        val buffer = ByteArray(8192)
        ZipInputStream(inputStream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    return buildGuardFailure(
                        fileName = fileName,
                        fileSizeBytes = fileSizeBytes,
                        guardTitle = "ZIP bomb guard triggered: too many entries",
                        guardDetail = "Archive contains more than $MAX_ZIP_ENTRIES entries. Inspection aborted safely.",
                    )
                }

                val name = entry.name
                if (isPathTraversal(name)) {
                    return buildGuardFailure(
                        fileName = fileName,
                        fileSizeBytes = fileSizeBytes,
                        guardTitle = "Path traversal attack blocked in APK archive",
                        guardDetail = "Malicious archive entry '$name' attempts directory traversal (Zip Slip). Do not install this file.",
                        score = 95,
                    )
                }

                val lower = name.lowercase()
                if (lower == "androidmanifest.xml") hasAndroidManifest = true
                if (lower.endsWith(".dex")) hasDex = true
                if (lower.startsWith("meta-inf/") && (lower.endsWith(".rsa") || lower.endsWith(".dsa") || lower.endsWith(".ec"))) {
                    hasMetaInfSig = true
                }
                if (lower.startsWith("lib/") && lower.endsWith(".so")) {
                    nativeLibs += name.substringAfterLast('/')
                }
                for (indicator in AppScannerEngine.MINING_INDICATORS) {
                    if (lower.contains(indicator)) {
                        miningHits += "$indicator ($name)"
                    }
                }

                var entryUncompressed = 0L
                while (true) {
                    val read = zis.read(buffer)
                    if (read <= 0) break
                    entryUncompressed += read
                    totalUncompressed += read
                    if (totalUncompressed > MAX_UNCOMPRESSED_BYTES) {
                        return buildGuardFailure(
                            fileName = fileName,
                            fileSizeBytes = fileSizeBytes,
                            guardTitle = "ZIP bomb guard triggered: excessive uncompressed size",
                            guardDetail = "Uncompressed payload exceeded 300 MB limit. Inspection halted safely without writing to disk.",
                            score = 90,
                        )
                    }
                }

                val compressed = entry.compressedSize
                if (compressed > 0 && entryUncompressed > 1024 * 1024) {
                    val ratio = entryUncompressed.toDouble() / compressed.toDouble()
                    if (ratio > MAX_COMPRESSION_RATIO) {
                        return buildGuardFailure(
                            fileName = fileName,
                            fileSizeBytes = fileSizeBytes,
                            guardTitle = "ZIP bomb guard triggered: extreme compression ratio",
                            guardDetail = "Entry '$name' expanded at %.0f:1 ratio (limit ${MAX_COMPRESSION_RATIO.toInt()}:1).".format(ratio),
                            score = 90,
                        )
                    }
                }
                zis.closeEntry()
            }
        }

        val reasons = mutableListOf<ThreatReason>()
        var score = 20 // Baseline caution because user-picked APK is sideloaded outside Play Store

        reasons += ThreatReason(
            code = "APK_SIDELOAD_BASE",
            title = "Static inspection of sideloaded APK (never executed)",
            detail = "APKs shared via WhatsApp, Telegram, or SMS bypass Play Protect. Install only if you fully trust the developer.",
            severity = ReasonSeverity.INFO,
            weight = 20,
        )

        if (!hasAndroidManifest) {
            score += 25
            reasons += ThreatReason(
                code = "APK_NO_MANIFEST",
                title = "Not a valid Android APK (missing AndroidManifest.xml)",
                detail = "Archive lacks AndroidManifest.xml; it may be a disguised or corrupted file.",
                severity = ReasonSeverity.WARNING,
                weight = 25,
            )
        }

        if (!hasMetaInfSig && hasAndroidManifest) {
            score += 20
            reasons += ThreatReason(
                code = "APK_UNSIGNED_V1",
                title = "No v1 signature block found in META-INF",
                detail = "Archive may rely solely on v2/v3 signing or be unsigned.",
                severity = ReasonSeverity.INFO,
                weight = 10,
            )
        }

        if (miningHits.isNotEmpty()) {
            score += 55
            reasons += ThreatReason(
                code = "APK_MINING_INDICATOR",
                title = "Crypto-mining indicator detected inside APK",
                detail = "Found suspicious entries: ${miningHits.take(4).joinToString()}.",
                severity = ReasonSeverity.CRITICAL,
                weight = 55,
            )
        }

        val finalScore = score.coerceIn(0, 100)
        return ApkScanReport(
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            packageName = null,
            appLabel = null,
            versionName = null,
            targetSdk = null,
            signingCertSha256 = null,
            permissions = emptyList(),
            nativeLibraries = nativeLibs.sorted().take(30),
            miningIndicators = miningHits.toList(),
            zipEntryCount = entryCount,
            totalUncompressedBytes = totalUncompressed,
            safetyGuardTriggered = null,
            riskScore = finalScore,
            verdict = scoreToVerdict(finalScore),
            reasons = reasons.sortedByDescending { it.severity.ordinal },
        )
    }

    fun isPathTraversal(entryName: String): Boolean {
        val normalized = entryName.replace('\\', '/')
        if (normalized.startsWith("/") || normalized.startsWith("~")) return true
        if (Regex("^[a-zA-Z]:/").containsMatchIn(normalized)) return true
        return normalized.split('/').any { it == ".." }
    }

    private fun buildGuardFailure(
        fileName: String,
        fileSizeBytes: Long,
        guardTitle: String,
        guardDetail: String,
        score: Int = 85,
    ): ApkScanReport {
        return ApkScanReport(
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            packageName = null,
            appLabel = null,
            versionName = null,
            targetSdk = null,
            signingCertSha256 = null,
            permissions = emptyList(),
            nativeLibraries = emptyList(),
            miningIndicators = emptyList(),
            zipEntryCount = 0,
            totalUncompressedBytes = 0L,
            safetyGuardTriggered = guardTitle,
            riskScore = score,
            verdict = VerdictLevel.LIKELY_SCAM,
            reasons = listOf(
                ThreatReason(
                    code = "APK_SAFETY_GUARD",
                    title = guardTitle,
                    detail = guardDetail,
                    severity = ReasonSeverity.CRITICAL,
                    weight = score,
                ),
            ),
        )
    }

    private fun scoreToVerdict(score: Int): VerdictLevel = when {
        score >= 65 -> VerdictLevel.LIKELY_SCAM
        score >= 35 -> VerdictLevel.SUSPICIOUS
        score >= 20 -> VerdictLevel.SPAM
        else -> VerdictLevel.LOW_RISK
    }
}
