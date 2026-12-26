package com.aegises.app.service.advanced

/**
 * Pure-byte parsers for DNS query packets (UDP/53) and TLS ClientHello SNI headers (TCP/443).
 * Inspects domain metadata ONLY — zero TLS decryption, zero MITM certificates.
 */
object DnsAndSniParser {

    private val MINING_POOL_DOMAINS = setOf(
        "minexmr.com", "nanopool.org", "supportxmr.com", "hashvault.pro",
        "f2pool.com", "moneroocean.stream", "coinhive.com", "authedmine.com",
        "cryptonight.net", "pool.minergate.com", "xmrpool.eu", "2miners.com",
        "herominers.com", "c3pool.com", "webminepool.com",
    )

    private val SUSPICIOUS_TLDS = setOf("tk", "ml", "ga", "cf", "gq", "xyz", "top", "click", "zip", "cfd")

    /**
     * Extracts QNAME from a raw DNS wire-format message (starting at DNS header byte 0).
     */
    fun extractDnsQueryDomain(dnsPayload: ByteArray, offset: Int = 0, length: Int = dnsPayload.size - offset): String? {
        if (length < 13 || offset < 0 || offset + length > dnsPayload.size) return null
        val qdCount = ((dnsPayload[offset + 4].toInt() and 0xFF) shl 8) or (dnsPayload[offset + 5].toInt() and 0xFF)
        if (qdCount < 1) return null

        var pos = offset + 12
        val end = offset + length
        val labels = mutableListOf<String>()
        var guard = 0
        while (pos < end && guard < 64) {
            guard++
            val labelLen = dnsPayload[pos].toInt() and 0xFF
            if (labelLen == 0) break
            // Compression pointer not expected in question section; abort safely
            if ((labelLen and 0xC0) != 0) return null
            pos++
            if (pos + labelLen > end) return null
            val label = String(dnsPayload, pos, labelLen, Charsets.US_ASCII)
            labels += label
            pos += labelLen
        }
        val domain = labels.joinToString(".").lowercase()
        return if (domain.contains('.') && domain.length in 3..253) domain else null
    }

    /**
     * Extracts Server Name Indication (SNI) hostname from an unencrypted TLS ClientHello payload.
     */
    fun extractTlsClientHelloSni(payload: ByteArray, offset: Int = 0, length: Int = payload.size - offset): String? {
        if (length < 43 || offset < 0 || offset + length > payload.size) return null
        // TLS Record: ContentType=0x16 (Handshake)
        if ((payload[offset].toInt() and 0xFF) != 0x16) return null
        val end = offset + length
        // Handshake type at offset + 5 must be ClientHello (0x01)
        if ((payload[offset + 5].toInt() and 0xFF) != 0x01) return null

        var pos = offset + 5 + 4 + 2 + 32 // Handshake hdr(4) + client version(2) + random(32)
        if (pos >= end) return null

        // Session ID
        val sessionIdLen = payload[pos].toInt() and 0xFF
        pos += 1 + sessionIdLen
        if (pos + 2 > end) return null

        // Cipher Suites
        val cipherLen = ((payload[pos].toInt() and 0xFF) shl 8) or (payload[pos + 1].toInt() and 0xFF)
        pos += 2 + cipherLen
        if (pos + 1 > end) return null

        // Compression methods
        val compLen = payload[pos].toInt() and 0xFF
        pos += 1 + compLen
        if (pos + 2 > end) return null

        // Extensions total length
        val extTotalLen = ((payload[pos].toInt() and 0xFF) shl 8) or (payload[pos + 1].toInt() and 0xFF)
        pos += 2
        val extEnd = minOf(pos + extTotalLen, end)

        while (pos + 4 <= extEnd) {
            val extType = ((payload[pos].toInt() and 0xFF) shl 8) or (payload[pos + 1].toInt() and 0xFF)
            val extLen = ((payload[pos + 2].toInt() and 0xFF) shl 8) or (payload[pos + 3].toInt() and 0xFF)
            pos += 4
            if (pos + extLen > extEnd) break

            if (extType == 0x0000 && extLen >= 5) { // server_name extension
                val nameType = payload[pos + 2].toInt() and 0xFF
                val nameLen = ((payload[pos + 3].toInt() and 0xFF) shl 8) or (payload[pos + 4].toInt() and 0xFF)
                if (nameType == 0 && pos + 5 + nameLen <= extEnd) {
                    val host = String(payload, pos + 5, nameLen, Charsets.US_ASCII).lowercase()
                    return if (host.contains('.') && host.length in 3..253) host else null
                }
            }
            pos += extLen
        }
        return null
    }

    /**
     * Classifies a contacted domain as suspicious (evidence, never proof) for mining pools,
     * Punycode, or high-abuse TLDs.
     */
    fun evaluateDomain(domain: String): Pair<Boolean, String?> {
        val d = domain.trim().lowercase()
        if (MINING_POOL_DOMAINS.any { d == it || d.endsWith(".$it") } ||
            d.contains("xmrig") || d.contains("stratum") || d.contains("minexmr") || d.contains("coinhive")
        ) {
            return true to "Suspicious evidence (not proof): domain matches known crypto-mining pool pattern."
        }
        if (d.contains("xn--")) {
            return true to "Suspicious evidence (not proof): contacted Punycode (IDN) domain."
        }
        val tld = d.substringAfterLast('.', "")
        if (tld in SUSPICIOUS_TLDS) {
            return true to "Suspicious evidence (not proof): contacted high-abuse '.$tld' domain."
        }
        return false to null
    }
}
