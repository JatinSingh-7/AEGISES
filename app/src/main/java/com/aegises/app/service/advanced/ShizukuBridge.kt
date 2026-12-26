package com.aegises.app.service.advanced

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.aegises.app.BuildConfig
import com.aegises.app.domain.model.BehaviourSignal
import com.aegises.app.domain.model.ReasonSeverity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    NOT_INSTALLED,
    STOPPED,
    PERMISSION_REQUIRED,
    READY,
}

/**
 * Lifecycle-aware Shizuku API 13.1.5 bridge using an official Shizuku [AegisesShizukuUserService]
 * bound via AIDL (`Shizuku.bindUserService`) — zero reflection on hidden `newProcess`.
 *
 * Gracefully falls back to Basic mode whenever Shizuku stops or revokes permission.
 */
class ShizukuBridge(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val REQUEST_CODE_SHIZUKU = 4201
        private const val BIND_TIMEOUT_MS = 4000L

        internal fun parseAdvancedOutputs(
            cpuRaw: String,
            opsRaw: String,
            ownPackage: String = "com.aegises.app",
            nowMs: Long = System.currentTimeMillis(),
        ): List<BehaviourSignal> {
            val signals = mutableListOf<BehaviourSignal>()

            // 1. High CPU usage check
            val cpuRegex = Regex("(\\d+(?:\\.\\d+)?)%\\s+\\d+/([a-zA-Z0-9._]+):")
            for (line in cpuRaw.lineSequence()) {
                val match = cpuRegex.find(line) ?: continue
                val pct = match.groupValues[1].toFloatOrNull() ?: continue
                val pkg = match.groupValues[2]
                if (pct >= 35f && !pkg.startsWith("com.android.") && pkg != "system_server" && pkg != ownPackage) {
                    signals += BehaviourSignal(
                        packageName = pkg,
                        appName = pkg.substringAfterLast('.'),
                        signalType = "SHIZUKU_CPU",
                        summary = "Elevated CPU usage (${pct.toInt()}%) observed",
                        evidence = "Suspicious evidence (not proof): dumpsys cpuinfo reported ${pct}% CPU for $pkg.",
                        severity = if (pct >= 65f) ReasonSeverity.WARNING else ReasonSeverity.INFO,
                        detectedAtMs = nowMs,
                        source = "SHIZUKU",
                    )
                }
            }

            // 2. Recent sensitive sensor AppOps (Camera, Record Audio, Fine Location)
            var currentPkg: String? = null
            for (line in opsRaw.lineSequence()) {
                val pkgMatch = Regex("Package\\s+([a-zA-Z0-9._]+):").find(line)
                if (pkgMatch != null) {
                    currentPkg = pkgMatch.groupValues[1]
                    continue
                }
                val pkg = currentPkg ?: continue
                if (pkg.startsWith("com.android.") || pkg == ownPackage) continue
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
                            detectedAtMs = nowMs,
                            source = "SHIZUKU",
                        )
                        if (signals.size >= 15) break
                    }
                }
            }
            return signals
        }
    }

    private val _status = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    val statusFlow: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var boundService: IAegisesShizukuService? = null
    @Volatile
    private var pendingBind: CompletableDeferred<IAegisesShizukuService?>? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(context.packageName, AegisesShizukuUserService::class.java.name))
            .daemon(false)
            .processNameSuffix("shizuku_inspector")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val aidl = if (service != null && service.pingBinder()) {
                IAegisesShizukuService.Stub.asInterface(service)
            } else {
                null
            }
            boundService = aidl
            pendingBind?.complete(aidl)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            boundService = null
            pendingBind?.complete(null)
            refreshStatus()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { refreshStatus() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        boundService = null
        pendingBind?.complete(null)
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
        unbindUserService()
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
                boundService = null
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

    private suspend fun getOrBindService(): IAegisesShizukuService? {
        val current = boundService
        if (current != null && runCatching { current.asBinder().pingBinder() }.getOrDefault(false)) {
            return current
        }
        val deferred = CompletableDeferred<IAegisesShizukuService?>()
        pendingBind = deferred
        val boundAttempt = runCatching {
            Shizuku.bindUserService(userServiceArgs, userServiceConnection)
            true
        }.getOrDefault(false)
        if (!boundAttempt) {
            pendingBind = null
            return null
        }
        return withTimeoutOrNull(BIND_TIMEOUT_MS) { deferred.await() }
    }

    private fun unbindUserService() {
        boundService = null
        runCatching { Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true) }
    }

    /**
     * Collects bounded read-only CPU & sensor AppOps evidence via the AIDL Shizuku UserService
     * when READY; returns empty list gracefully if Shizuku is stopped or unavailable.
     */
    suspend fun collectAdvancedBehaviourSignals(): List<BehaviourSignal> = withContext(Dispatchers.IO) {
        if (refreshStatus() != ShizukuStatus.READY) return@withContext emptyList()
        val svc = getOrBindService() ?: return@withContext emptyList()
        val now = System.currentTimeMillis()
        val cpuRaw = runCatching { svc.readCpuInfoSummary() }.getOrDefault("")
        val opsRaw = runCatching { svc.readSensitiveAppOpsSummary() }.getOrDefault("")
        parseAdvancedOutputs(cpuRaw, opsRaw, context.packageName, now)
    }
}
