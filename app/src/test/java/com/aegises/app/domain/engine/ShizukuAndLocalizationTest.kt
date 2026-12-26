package com.aegises.app.domain.engine

import com.aegises.app.service.advanced.ShizukuBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ShizukuAndLocalizationTest {

    @Test
    fun shizukuBridgeParsesCpuSpikesAndSensorAccessAndSkipsSystemPackages() {
        val cpuSample = """
            Load: 2.1 / 1.8 / 1.5
            CPU usage from 10000ms to 0ms ago:
              74.2% 1234/com.suspicious.miner: 60% user + 14.2% kernel
              88.0% 500/com.android.systemui: 50% user + 38% kernel
              12.5% 4321/com.example.normalapp: 10% user + 2.5% kernel
        """.trimIndent()

        val appOpsSample = """
            Package com.spy.tracker:
              CAMERA: allow; time=+2m10s ago
              RECORD_AUDIO: allow; time=+5m ago
            Package com.android.systemui:
              FINE_LOCATION: allow; time=+1m ago
        """.trimIndent()

        val signals = ShizukuBridge.parseAdvancedOutputs(cpuSample, appOpsSample)
        assertTrue("Expected CPU spike signal for com.suspicious.miner", signals.any { it.packageName == "com.suspicious.miner" && it.signalType == "SHIZUKU_CPU" })
        assertFalse("System package should not be flagged for CPU", signals.any { it.packageName == "com.android.systemui" })
        assertFalse("Normal low CPU app should not be flagged", signals.any { it.packageName == "com.example.normalapp" })
        assertTrue("Expected camera access signal for com.spy.tracker", signals.any { it.packageName == "com.spy.tracker" && it.summary.contains("Camera") })
        assertTrue("Expected mic access signal for com.spy.tracker", signals.any { it.packageName == "com.spy.tracker" && it.summary.contains("Microphone") })
        assertFalse("System Android package should not be flagged for AppOps", signals.any { it.packageName == "com.android.systemui" })
    }

    @Test
    fun shizukuBridgeUsesUserServiceWithoutNewProcessReflection() {
        val candidates = listOf(
            File("src/main/java/com/aegises/app/service/advanced/ShizukuBridge.kt"),
            File("app/src/main/java/com/aegises/app/service/advanced/ShizukuBridge.kt"),
        )
        val rawSrc = candidates.first { it.exists() }.readText()
        // Strip block and line comments so KDoc notes do not trigger code-inspection assertions
        val codeOnly = rawSrc
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .replace(Regex("//.*"), "")
        assertFalse("ShizukuBridge must not call reflection getDeclaredMethod(\"newProcess\")", codeOnly.contains("getDeclaredMethod"))
        assertFalse("ShizukuBridge must not reference newProcess", codeOnly.contains("newProcess"))
        assertTrue("ShizukuBridge must use Shizuku.UserServiceArgs", codeOnly.contains("UserServiceArgs"))
        assertTrue("ShizukuBridge must use IAegisesShizukuService", codeOnly.contains("IAegisesShizukuService"))
    }

    @Test
    fun englishAndHindiStringResourcesHaveExactKeyParityAndMatchingFormatArgs() {
        val enFile = listOf(
            File("src/main/res/values/strings.xml"),
            File("app/src/main/res/values/strings.xml"),
        ).first { it.exists() }
        val hiFile = listOf(
            File("src/main/res/values-hi/strings.xml"),
            File("app/src/main/res/values-hi/strings.xml"),
        ).first { it.exists() }

        val enStrings = parseStringsXml(enFile)
        val hiStrings = parseStringsXml(hiFile)

        val missingInHindi = enStrings.keys - hiStrings.keys
        val extraInHindi = hiStrings.keys - enStrings.keys
        assertTrue("Missing Hindi string keys: $missingInHindi", missingInHindi.isEmpty())
        assertTrue("Extra Hindi string keys not in English: $extraInHindi", extraInHindi.isEmpty())

        val fmtRegex = Regex("%\\d+\\$[sd]")
        for ((key, enVal) in enStrings) {
            val hiVal = hiStrings[key].orEmpty()
            assertTrue("Hindi string for '$key' must not be blank", hiVal.isNotBlank())
            val enArgs = fmtRegex.findAll(enVal).map { it.value }.toSet()
            val hiArgs = fmtRegex.findAll(hiVal).map { it.value }.toSet()
            assertEquals("Format placeholders mismatch for key '$key'", enArgs, hiArgs)
        }
    }

    private fun parseStringsXml(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = LinkedHashMap<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            map[el.getAttribute("name")] = el.textContent
        }
        return map
    }
}
