package com.aegises.app.service.advanced

import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.system.exitProcess

/**
 * Official Shizuku UserService implementation (runs inside the privileged Shizuku process
 * via AIDL IPC — zero hidden-API reflection).
 *
 * Strictly executes bounded, read-only system inspections (`dumpsys cpuinfo` and `dumpsys appops`).
 */
class AegisesShizukuUserService : IAegisesShizukuService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun readCpuInfoSummary(): String {
        return runBoundedReadOnlyCommand(arrayOf("sh", "-c", "dumpsys cpuinfo | head -n 40"))
    }

    override fun readSensitiveAppOpsSummary(): String {
        return runBoundedReadOnlyCommand(
            arrayOf("sh", "-c", "dumpsys appops --op CAMERA --op RECORD_AUDIO --op FINE_LOCATION | head -n 80"),
        )
    }

    private fun runBoundedReadOnlyCommand(cmd: Array<String>): String {
        return try {
            val proc = ProcessBuilder(*cmd)
                .redirectErrorStream(true)
                .start()
            val out = StringBuilder()
            BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                var lines = 0
                var line: String?
                while (reader.readLine().also { line = it } != null && lines < 120) {
                    out.append(line).append('\n')
                    lines++
                }
            }
            proc.destroy()
            out.toString()
        } catch (e: Exception) {
            Log.w("AegisesShizukuSvc", "Bounded read-only inspection failed: ${e.message}")
            ""
        }
    }
}
