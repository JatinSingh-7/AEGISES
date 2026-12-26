package com.aegises.app.service.advanced

import android.content.Context
import android.content.pm.PackageManager
import com.aegises.app.domain.model.BehaviourSignal
import com.aegises.app.domain.model.ReasonSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

enum class ShizukuStatus(val label: String) {
    NOT_INSTALLED("Shizuku app not installed"),
    STOPPED("Shizuku installed, service not running"),
    PERMISSION_REQUIRED("Shizuku running — permission needed"),
    READY("Shizuku active (Advanced checks ready)"),
}

/**
 * Safe, lifecycle-aware wrapper around Shizuku API 13.1.5.
 *
 * - Detects install status, binder liveness, and permission state.
 * - Listens to binder-dead events and gracefully falls back to Basic mode whenever Shizuku stops.
 * - Executes strictly read-only inspection queries (`dumpsys cpuinfo`, `dumpsys appops`) for
 *   suspicious CPU spikes and recent camera/mic/location access, always reporting "suspicious" with
 *   evidence, NEVER proof of malware.
 */
class ShizukuBridge(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val REQUEST_CODE_SHIZUKU = 4201
    }

    private val _status = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    val statusFlow: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { refreshStatus() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        _status.value = if (isShizukuInstalled()) ShizukuStatus.STOPPED else ShizukuStatus.NOT_INSTALLED
    }
    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
        if (requestCode == REQUEST_CODE_SHIZUKU) {
            refreshStatus()
        }
    }

    fun register() {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refreshStatus()
    }

    fun unregister() {
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
    }

    fun isShizukuInstalled(): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun refreshStatus(): ShizukuStatus {
        val st = when {
            !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> {
                if (isShizukuInstalled()) ShizukuStatus.STOPPED else ShizukuStatus.NOT_INSTALLED
            }
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false) -> {
                ShizukuStatus.READY
            }
            else -> ShizukuStatus.PERMISSION_REQUIRED
        }
        _status.value = st
        return st
    }

    fun requestPermission() {
        if (refreshStatus() == ShizukuStatus.PERMISSION_REQUIRED) {
            runCatching { Shizuku.requestPermission(REQUEST_CODE_SHIZUKU) }
        }
    }

    /**
     * Collects bounded read-only CPU & sensor AppOps evidence via Shizuku when READY;
     * returns empty list gracefully if Shizuku is stopped or unavailable.
     */
    suspend fun collectAdvancedBehaviourSignals(): List<BehaviourSignal> = withContext(Dispatchers.IO) {
        if (refreshStatus() != ShizukuStatus.READY) return@withContext emptyList()
        val signals = mutableListOf<BehaviourSignal>()
        val now = System.currentTimeMillis()

        // 1. High CPU usage check (possible background crypto-mining / runaway process)
        val cpuLines = runShizukuCommand(arrayOf("sh", "-c", "dumpsys cpuinfo | head -n 40"))
        val cpuRegex = Regex("(\\d+(?:\\.\\d+)?)%\\s+\\d+/([a-zA-Z0-9._]+):")
        for (line in cpuLines) {
            val match = cpuRegex.find(line) ?: continue
            val pct = match.groupValues[1].toFloatOrNull() ?: continue
            val pkg = match.groupValues[2]
            if (pct >= 35f && !pkg.startsWith("com.android.") && pkg != "system_server" && pkg != context.packageName) {
                signals += BehaviourSignal(
                    packageName = pkg,
                    appName = pkg.substringAfterLast('.'),
                    signalType = "SHIZUKU_CPU",
                    summary = "Elevated CPU usage (${pct.toInt()}%) observed",
                    evidence = "Suspicious evidence (not proof): dumpsys cpuinfo reported ${pct}% CPU for $pkg. Could be legitimate media/game work or unwanted background computation.",
                    severity = if (pct >= 65f) ReasonSeverity.WARNING else ReasonSeverity.INFO,
                    detectedAtMs = now,
                    source = "SHIZUKU",
                )
            }
        }

        // 2. Recent sensitive sensor AppOps (Camera, Record Audio, Fine Location)
        val opsLines = runShizukuCommand(arrayOf("sh", "-c", "dumpsys appops --op CAMERA --op RECORD_AUDIO --op FINE_LOCATION | head -n 80"))
        var currentPkg: String? = null
        for (line in opsLines) {
            val pkgMatch = Regex("Package\\s+([a-zA-Z0-9._]+):").find(line)
            if (pkgMatch != null) {
                currentPkg = pkgMatch.groupValues[1]
                continue
            }
            val pkg = currentPkg ?: continue
            if (pkg.startsWith("com.android.") || pkg == context.packageName) continue
            if (line.contains("CAMERA") || line.contains("RECORD_AUDIO") || line.contains("FINE_LOCATION")) {
                if (line.contains("allow") && (line.contains("Access:") || line.contains("time="))) {
                    val sensor = when {
                        line.contains("CAMERA") -> "Camera"
                        line.contains("RECORD_AUDIO") -> "Microphone"
                        else -> "Fine Location"
                    }
                    signals += BehaviourSignal(
                        packageName = pkg,
                        appName = pkg.substringAfterLast('.'),
                        signalType = "SHIZUKU_SENSOR_OP",
                        summary = "$sensor access recorded for $pkg",
                        evidence = "Suspicious only if unexpected (evidence, not proof): AppOps recorded $sensor activity — ${line.trim().take(120)}",
                        severity = ReasonSeverity.INFO,
                        detectedAtMs = now,
                        source = "SHIZUKU",
                    )
                    if (signals.size >= 15) break
                }
            }
        }

        signals
    }

    private fun runShizukuCommand(cmd: Array<String>): List<String> {
        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            )
            method.isAccessible = true
            val proc = method.invoke(null, cmd, null, null) as Process
            val lines = mutableListOf<String>()
            BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null && lines.size < 120) {
                    lines += line!!
                }
            }
            proc.destroy()
            lines
        }.getOrDefault(emptyList())
    }
}
