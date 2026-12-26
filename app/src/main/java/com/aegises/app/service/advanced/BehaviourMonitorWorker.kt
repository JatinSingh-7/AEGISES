package com.aegises.app.service.advanced

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.AppScannerEngine
import com.aegises.app.domain.model.BehaviourSignal
import com.aegises.app.domain.model.ReasonSeverity
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Collects Basic-mode behaviour signals (data usage spikes via NetworkStatsManager, background
 * foreground/usage anomalies via UsageStatsManager) + runs periodic permission-change snapshots.
 *
 * Always labels anomalies as "Suspicious — evidence, not proof".
 */
class BehaviourCollector(
    private val context: Context,
    private val repository: AegisesRepository,
    private val appScanner: AppScannerEngine,
    private val shizukuBridge: ShizukuBridge,
) {
    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun runFullBehaviourCheck(includeShizuku: Boolean): List<BehaviourSignal> = withContext(Dispatchers.IO) {
        val collected = mutableListOf<BehaviourSignal>()
        val now = System.currentTimeMillis()
        val windowStart = now - 24L * 60L * 60L * 1000L

        // 1. Permission snapshot & history diff
        val audits = appScanner.scanAllInstalledApps(includeSystemApps = false)
        repository.saveAppAuditsAndTrackChanges(audits)

        // 2. Basic-mode UsageStats & NetworkStats (only if user granted Usage Access)
        if (hasUsageStatsPermission()) {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            val stats = runCatching {
                usm?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, windowStart, now).orEmpty()
            }.getOrDefault(emptyList())

            val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            val uidByPkg = audits.associate { report ->
                val uid = runCatching { context.packageManager.getApplicationInfo(report.packageName, 0).uid }.getOrDefault(-1)
                report.packageName to uid
            }
            val appNameByPkg = audits.associate { it.packageName to it.appName }

            // Check high data consumption in last 24h for sideloaded or unusual apps
            if (nsm != null) {
                for ((pkg, uid) in uidByPkg) {
                    if (uid < 10000 || pkg == context.packageName) continue
                    val wifiBytes = queryUidBytes(nsm, ConnectivityManager.TYPE_WIFI, uid, windowStart, now)
                    val mobileBytes = queryUidBytes(nsm, ConnectivityManager.TYPE_MOBILE, uid, windowStart, now)
                    val totalMb = (wifiBytes + mobileBytes) / (1024 * 1024)
                    val isSideloaded = audits.firstOrNull { it.packageName == pkg }?.isSideloaded == true
                    if ((isSideloaded && totalMb >= 50) || totalMb >= 500) {
                        collected += BehaviourSignal(
                            packageName = pkg,
                            appName = appNameByPkg[pkg] ?: pkg,
                            signalType = "DATA_SPIKE",
                            summary = "High 24h network transfer (${totalMb} MB)",
                            evidence = "Suspicious evidence (not proof): ${appNameByPkg[pkg] ?: pkg} transferred ${totalMb} MB over Wi-Fi/mobile in 24h" +
                                if (isSideloaded) " and is sideloaded." else ".",
                            severity = if (isSideloaded) ReasonSeverity.WARNING else ReasonSeverity.INFO,
                            detectedAtMs = now,
                            source = "BASIC_STATS",
                        )
                    }
                }
            }

            // Check heavy activity on sideloaded apps
            for (u in stats) {
                val audit = audits.firstOrNull { it.packageName == u.packageName } ?: continue
                val mins = u.totalTimeInForeground / 60_000L
                if (audit.isSideloaded && mins >= 60) {
                    collected += BehaviourSignal(
                        packageName = u.packageName,
                        appName = audit.appName,
                        signalType = "BACKGROUND_ACTIVITY",
                        summary = "Sideloaded app active for ${mins}m in last 24h",
                        evidence = "Suspicious evidence (not proof): sideloaded app '${audit.appName}' logged $mins minutes of activity in 24h.",
                        severity = ReasonSeverity.INFO,
                        detectedAtMs = now,
                        source = "BASIC_STATS",
                    )
                }
            }
        }

        // 3. Optional Shizuku checks (gracefully skipped if Shizuku stopped)
        if (includeShizuku) {
            collected += shizukuBridge.collectAdvancedBehaviourSignals()
        }

        repository.recordBehaviourSignals(collected)
        collected
    }

    private fun queryUidBytes(
        nsm: NetworkStatsManager,
        networkType: Int,
        uid: Int,
        startMs: Long,
        endMs: Long,
    ): Long {
        return runCatching {
            val bucket = NetworkStats.Bucket()
            var total = 0L
            nsm.queryDetailsForUid(networkType, null, startMs, endMs, uid).use { ns ->
                while (ns.hasNextBucket()) {
                    ns.getNextBucket(bucket)
                    total += bucket.rxBytes + bucket.txBytes
                }
            }
            total
        }.getOrDefault(0L)
    }
}

@HiltWorker
class BehaviourMonitorWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val collector: BehaviourCollector,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            collector.runFullBehaviourCheck(includeShizuku = false)
            Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val WORK_NAME = "aegises_periodic_behaviour_monitor"

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<BehaviourMonitorWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }
    }
}
