package com.aegises.app.domain.engine

import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.service.advanced.DnsAndSniParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SafeApkAndDnsParserTest {

    private val apkAnalyzer = SafeApkAnalyzer(context = null)

    private fun buildZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun blocksPathTraversalZipSlipInApk() {
        val maliciousZip = buildZipBytes(
            listOf(
                "AndroidManifest.xml" to byteArrayOf(1, 2, 3),
                "../../system/evil.so" to byteArrayOf(9, 9, 9),
            ),
        )
        val report = apkAnalyzer.analyzeStream(
            ByteArrayInputStream(maliciousZip),
            "fake_kyc.apk",
            maliciousZip.size.toLong(),
        )
        assertNotNull(report.safetyGuardTriggered)
        assertTrue(report.safetyGuardTriggered!!.contains("Path traversal"))
        assertEquals(VerdictLevel.LIKELY_SCAM, report.verdict)
    }

    @Test
    fun blocksOversizedApkBeforeReading() {
        val report = apkAnalyzer.analyzeStream(
            ByteArrayInputStream(ByteArray(0)),
            "huge.apk",
            SafeApkAnalyzer.MAX_APK_SIZE_BYTES + 1024L,
        )
        assertNotNull(report.safetyGuardTriggered)
        assertTrue(report.safetyGuardTriggered!!.contains("150 MB"))
    }

    @Test
    fun detectsMiningNativeLibraryInsideApk() {
        val miningZip = buildZipBytes(
            listOf(
                "AndroidManifest.xml" to byteArrayOf(1, 2, 3),
                "classes.dex" to byteArrayOf(4, 5, 6),
                "META-INF/CERT.RSA" to byteArrayOf(7, 8, 9),
                "lib/arm64-v8a/libxmrig_worker.so" to byteArrayOf(0, 1, 2, 3),
            ),
        )
        val report = apkAnalyzer.analyzeStream(
            ByteArrayInputStream(miningZip),
            "torch_free.apk",
            miningZip.size.toLong(),
        )
        assertNull(report.safetyGuardTriggered)
        assertTrue(report.miningIndicators.isNotEmpty())
        assertTrue(report.nativeLibraries.contains("libxmrig_worker.so"))
        assertEquals(VerdictLevel.LIKELY_SCAM, report.verdict)
    }

    @Test
    fun parsesDnsQueryDomainAndFlagsMiningPool() {
        // Minimal DNS query packet for "pool.minexmr.com"
        val header = byteArrayOf(
            0x12, 0x34, // ID
            0x01, 0x00, // Flags
            0x00, 0x01, // QDCOUNT = 1
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
        )
        val qname = byteArrayOf(
            4, 'p'.code.toByte(), 'o'.code.toByte(), 'o'.code.toByte(), 'l'.code.toByte(),
            7, 'm'.code.toByte(), 'i'.code.toByte(), 'n'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), 'm'.code.toByte(), 'r'.code.toByte(),
            3, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
            0,
            0, 1, 0, 1, // QTYPE A, QCLASS IN
        )
        val packet = header + qname
        val domain = DnsAndSniParser.extractDnsQueryDomain(packet)
        assertEquals("pool.minexmr.com", domain)

        val (suspicious, reason) = DnsAndSniParser.evaluateDomain(domain!!)
        assertTrue(suspicious)
        assertTrue(reason!!.contains("Suspicious evidence (not proof)"))
    }

    @Test
    fun parsesTlsClientHelloSni() {
        val hostBytes = "sbi-kyc-update.xyz".toByteArray(Charsets.US_ASCII)
        val sniExtData = ByteArrayOutputStream().apply {
            val listLen = 1 + 2 + hostBytes.size
            write((listLen shr 8) and 0xFF); write(listLen and 0xFF)
            write(0x00) // host_name
            write((hostBytes.size shr 8) and 0xFF); write(hostBytes.size and 0xFF)
            write(hostBytes)
        }.toByteArray()

        val extBlock = ByteArrayOutputStream().apply {
            val totalExt = 4 + sniExtData.size
            write((totalExt shr 8) and 0xFF); write(totalExt and 0xFF)
            write(0x00); write(0x00) // SNI extension type
            write((sniExtData.size shr 8) and 0xFF); write(sniExtData.size and 0xFF)
            write(sniExtData)
        }.toByteArray()

        val clientHelloBody = ByteArrayOutputStream().apply {
            write(0x03); write(0x03) // TLS 1.2
            write(ByteArray(32)) // random
            write(0x00) // session id len
            write(0x00); write(0x02); write(0x13); write(0x01) // 1 cipher suite
            write(0x01); write(0x00) // compression
            write(extBlock)
        }.toByteArray()

        val handshake = ByteArrayOutputStream().apply {
            write(0x01) // ClientHello
            write((clientHelloBody.size shr 16) and 0xFF)
            write((clientHelloBody.size shr 8) and 0xFF)
            write(clientHelloBody.size and 0xFF)
            write(clientHelloBody)
        }.toByteArray()

        val record = ByteArrayOutputStream().apply {
            write(0x16) // Handshake
            write(0x03); write(0x01)
            write((handshake.size shr 8) and 0xFF); write(handshake.size and 0xFF)
            write(handshake)
        }.toByteArray()

        assertEquals("sbi-kyc-update.xyz", DnsAndSniParser.extractTlsClientHelloSni(record))
    }
}
