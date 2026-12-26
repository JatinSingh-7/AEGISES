package com.aegises.app.domain.engine

import com.aegises.app.domain.model.VerdictLevel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class LinkAnalyzerTest {

    private val analyzer = LinkAnalyzer()

    @Test
    fun detectsLookalikePunycodeIpShortenerAndApkLinks() {
        val lookalike = analyzer.analyzeOffline("https://sbi-kyc-update.xyz/login")
        assertTrue(lookalike.isLookalike)
        assertTrue(lookalike.hasSuspiciousTld)
        assertTrue(lookalike.riskScore >= 65)
        assertEquals(VerdictLevel.LIKELY_SCAM, lookalike.verdict)

        val puny = analyzer.analyzeOffline("https://xn--hdfcbnk-9za.com/verify")
        assertTrue(puny.isPunycode)
        assertTrue(puny.riskScore >= 45)

        val ip = analyzer.analyzeOffline("http://45.12.33.99/yono.apk")
        assertTrue(ip.isIpAddress)
        assertTrue(ip.isApkDownloadLink)
        assertTrue(ip.riskScore >= 80)

        val shortener = analyzer.analyzeOffline("https://bit.ly/3xFakeKyc")
        assertTrue(shortener.isShortener)
        assertTrue(shortener.riskScore >= 24)
    }

    @Test
    fun httpsAloneNeverMarksPhishingSafeAndNotesLimitation() {
        val official = analyzer.analyzeOffline("https://www.sbi.co.in")
        assertFalse(official.isLookalike)
        assertTrue(official.reasons.any { it.code == "LINK_HTTPS_NOTE" && it.title.contains("does not prove safety") })
    }

    @Test
    fun ssrfGuardBlocksLoopbackPrivateMetadataCgnatAndIpv6Ula() {
        val blockedIps = listOf(
            "127.0.0.1",
            "10.0.0.1",
            "172.16.0.5",
            "192.168.1.1",
            "169.254.169.254",
            "100.64.0.1",
            "0.0.0.0",
            "::1",
            "fc00::1",
            "fe80::1",
        )
        for (ip in blockedIps) {
            val addr = InetAddress.getByName(ip)
            assertNotNull("Expected $ip to be blocked by SSRF guard", analyzer.classifyDisallowedAddress(addr))
        }
        assertNotNull(analyzer.checkSsrfBlocked("localhost"))
        assertNotNull(analyzer.checkSsrfBlocked("router.local"))
        assertNull(analyzer.classifyDisallowedAddress(InetAddress.getByName("1.1.1.1")))
    }

    private fun assertEquals(expected: Any?, actual: Any?) {
        org.junit.Assert.assertEquals(expected, actual)
    }
}
