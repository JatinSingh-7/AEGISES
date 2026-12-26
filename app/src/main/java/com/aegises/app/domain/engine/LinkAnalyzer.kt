package com.aegises.app.domain.engine

import com.aegises.app.domain.model.LinkAnalysis
import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.domain.model.ThreatReason
import com.aegises.app.domain.model.TlsCertificateInfo
import com.aegises.app.domain.model.VerdictLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.IDN
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import kotlin.math.min

/**
 * Offline + opt-in online Link Checker (0..100 risk score).
 *
 * Offline checks (zero network):
 * - Punycode (`xn--`) and mixed-script/Cyrillic/homoglyph IDN detection
 * - Typosquatting & brand-subdomain lookalikes against Indian banks, UPI apps, and government portals
 * - Raw IPv4/IPv6 URLs, URL shorteners, high-abuse TLDs, suspicious APK direct download URLs
 * - Plain HTTP (no TLS) warning — while NEVER marking a URL safe solely because it uses HTTPS
 *
 * Opt-in online checks (only when user explicitly enables network checks):
 * - Follows HTTP redirects manually (max 5 hops) with strict SSRF protection blocking loopback,
 *   RFC1918 private networks, link-local / cloud metadata (169.254.x.x), CGNAT (100.64.0.0/10),
 *   multicast, and IPv6 ULA/link-local addresses BEFORE opening any socket.
 * - Extracts TLS X.509 certificate CN, issuer, validity dates, expiry, and self-signed heuristic.
 */
class LinkAnalyzer {

    companion object {
        private val URL_EXTRACT_REGEX = Regex(
            "(?:https?://[^\\s<>\"'\\])]+|www\\.[^\\s<>\"'\\])]+|\\b(?:[a-z0-9-]+\\.)+(?:in|com|org|net|gov\\.in|co\\.in|nic\\.in|example|test|xyz|top|tk|ml|ga|cf|gq|click|site|online|shop|vip|ly|cc|co|io|info|biz|me|app|apk)(?:/[^\\s<>\"'\\])]*)?)",
            RegexOption.IGNORE_CASE,
        )

        private val SHORTENER_DOMAINS = setOf(
            "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "buff.ly",
            "rb.gy", "cutt.ly", "shorturl.at", "tiny.cc", "rebrand.ly", "s.id",
            "linktr.ee", "t.ly", "v.gd", "short.io", "wa.me", "clck.ru",
        )

        private val SUSPICIOUS_TLDS = setOf(
            "tk", "ml", "ga", "cf", "gq", "xyz", "top", "click", "vip", "work",
            "loan", "zip", "mov", "buzz", "monster", "icu", "cam", "cyou", "cfd",
            "sbs", "rest", "bar", "shop", "online", "site", "club",
        )

        private val PROTECTED_INDIAN_BRANDS: Map<String, Set<String>> = mapOf(
            "sbi" to setOf("sbi.co.in", "onlinesbi.sbi", "onlinesbi.com", "sbicard.com", "yonosbi.com"),
            "hdfc" to setOf("hdfcbank.com", "hdfc.com", "hdfcsec.com"),
            "icici" to setOf("icicibank.com", "icicidirect.com"),
            "axis" to setOf("axisbank.com"),
            "kotak" to setOf("kotak.com", "kotakbank.com"),
            "pnb" to setOf("pnbindia.in", "netpnb.com"),
            "bob" to setOf("bankofbaroda.in"),
            "canara" to setOf("canarabank.com"),
            "rbi" to setOf("rbi.org.in"),
            "npci" to setOf("npci.org.in"),
            "bhim" to setOf("bhimupi.org.in"),
            "phonepe" to setOf("phonepe.com"),
            "paytm" to setOf("paytm.com", "paytmbank.com"),
            "uidai" to setOf("uidai.gov.in", "myaadhaar.uidai.gov.in"),
            "aadhaar" to setOf("uidai.gov.in"),
            "incometax" to setOf("incometax.gov.in", "incometaxindia.gov.in"),
            "epfo" to setOf("epfindia.gov.in"),
            "parivahan" to setOf("parivahan.gov.in", "echallan.parivahan.gov.in"),
            "irctc" to setOf("irctc.co.in"),
            "cybercrime" to setOf("cybercrime.gov.in"),
            "digilocker" to setOf("digilocker.gov.in"),
            "indiapost" to setOf("indiapost.gov.in", "ippbonline.com"),
            "airtel" to setOf("airtel.in"),
            "jio" to setOf("jio.com"),
            "amazon" to setOf("amazon.in", "amazon.com"),
            "flipkart" to setOf("flipkart.com"),
        )

        private val ALL_OFFICIAL_DOMAINS: Set<String> = PROTECTED_INDIAN_BRANDS.values.flatten().toSet()

        private val IPV4_LITERAL_REGEX = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")
        private val MAX_REDIRECTS = 5
        private const val CONNECT_TIMEOUT_MS = 5000
        private const val READ_TIMEOUT_MS = 5000
    }

    fun extractUrls(text: String): List<String> {
        return URL_EXTRACT_REGEX.findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ')', ']', '!', '?') }
            .filter { it.contains('.') && !it.startsWith("@") }
            .distinct()
            .take(10)
            .toList()
    }

    fun analyzeOffline(rawUrl: String): LinkAnalysis {
        val trimmed = rawUrl.trim()
        val normalized = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }

        val uri = runCatching { URI(normalized) }.getOrNull()
        val rawHost = uri?.host?.lowercase()
            ?: trimmed.substringAfter("://").substringBefore("/").substringBefore("?").substringBefore(":").lowercase()
        val asciiHost = runCatching { IDN.toASCII(rawHost) }.getOrDefault(rawHost).lowercase()
        val unicodeHost = runCatching { IDN.toUnicode(asciiHost) }.getOrDefault(rawHost)

        val reasons = mutableListOf<ThreatReason>()
        var score = 0

        val isHttps = normalized.startsWith("https://", ignoreCase = true) && trimmed.startsWith("https://", ignoreCase = true)
        val explicitlyHttp = trimmed.startsWith("http://", ignoreCase = true)
        val isPunycode = asciiHost.contains("xn--") || hasSuspiciousNonAsciiConfusable(rawHost) || hasSuspiciousNonAsciiConfusable(unicodeHost)
        val isIpAddress = IPV4_LITERAL_REGEX.matches(asciiHost) || asciiHost.startsWith("[") || asciiHost.contains(":")
        val isShortener = SHORTENER_DOMAINS.any { asciiHost == it || asciiHost.endsWith(".$it") }
        val tld = asciiHost.substringAfterLast('.', "")
        val hasSuspiciousTld = tld in SUSPICIOUS_TLDS
        val lowerPath = (uri?.path ?: "").lowercase()
        val isApkDownloadLink = lowerPath.endsWith(".apk") || normalized.lowercase().contains(".apk?")

        if (isPunycode) {
            score += 45
            reasons += ThreatReason(
                code = "LINK_PUNYCODE",
                title = "Lookalike internationalized (Punycode) domain",
                detail = "Host '$asciiHost' uses Punycode or non-Latin lookalike characters that can imitate trusted bank or government domains.",
                severity = ReasonSeverity.CRITICAL,
                weight = 45,
            )
        }

        if (isIpAddress) {
            score += 40
            reasons += ThreatReason(
                code = "LINK_IP_ADDRESS",
                title = "Direct IP address link",
                detail = "Legitimate Indian banks, UPI apps, and government portals use registered domains rather than raw IP addresses ($asciiHost).",
                severity = ReasonSeverity.CRITICAL,
                weight = 40,
            )
        }

        val lookalikeTarget = detectLookalikeBrand(asciiHost, lowerPath)
        val isLookalike = lookalikeTarget != null
        if (lookalikeTarget != null) {
            score += 48
            reasons += ThreatReason(
                code = "LINK_LOOKALIKE",
                title = "Possible impersonation of $lookalikeTarget",
                detail = "Domain '$asciiHost' resembles or embeds '$lookalikeTarget' but is NOT an official domain for that organisation.",
                severity = ReasonSeverity.CRITICAL,
                weight = 48,
            )
        }

        if (isApkDownloadLink) {
            score += 45
            reasons += ThreatReason(
                code = "LINK_APK_DOWNLOAD",
                title = "Direct Android APK download link",
                detail = "Downloading APK files from SMS or chat links is a primary way banking trojans and OTP-stealing malware spread.",
                severity = ReasonSeverity.CRITICAL,
                weight = 45,
            )
        }

        if (isShortener) {
            score += 24
            reasons += ThreatReason(
                code = "LINK_SHORTENER",
                title = "Shortened link hides real destination",
                detail = "Shortener '$asciiHost' conceals where this link actually leads. Scammers routinely hide phishing pages behind short links.",
                severity = ReasonSeverity.WARNING,
                weight = 24,
            )
        }

        if (hasSuspiciousTld) {
            score += 22
            reasons += ThreatReason(
                code = "LINK_SUSPICIOUS_TLD",
                title = "High-abuse domain extension (.$tld)",
                detail = "The '.$tld' top-level domain is frequently used for disposable phishing campaigns.",
                severity = ReasonSeverity.WARNING,
                weight = 22,
            )
        }

        if (explicitlyHttp) {
            score += 18
            reasons += ThreatReason(
                code = "LINK_INSECURE_HTTP",
                title = "Unencrypted HTTP connection",
                detail = "This link uses plain HTTP without HTTPS encryption. Never enter credentials or personal details on HTTP pages.",
                severity = ReasonSeverity.WARNING,
                weight = 18,
            )
        } else if (isHttps) {
            // Explicitly NEVER mark safe because of HTTPS; add transparent note
            reasons += ThreatReason(
                code = "LINK_HTTPS_NOTE",
                title = "Uses HTTPS (does not prove safety)",
                detail = "HTTPS only encrypts traffic in transit — phishing websites also obtain free HTTPS certificates.",
                severity = ReasonSeverity.INFO,
                weight = 0,
            )
        }

        if (uri?.userInfo != null) {
            score += 35
            reasons += ThreatReason(
                code = "LINK_AT_CREDENTIAL_TRICK",
                title = "Deceptive '@' address trick in URL",
                detail = "URLs containing '@' before the host are used to trick readers into thinking the link belongs to a trusted domain.",
                severity = ReasonSeverity.CRITICAL,
                weight = 35,
            )
        }

        if (asciiHost.count { it == '.' } >= 4) {
            score += 15
            reasons += ThreatReason(
                code = "LINK_DEEP_SUBDOMAINS",
                title = "Excessive nested subdomains",
                detail = "Host '$asciiHost' uses unusually deep subdomains, a common pattern in phishing URLs.",
                severity = ReasonSeverity.WARNING,
                weight = 15,
            )
        }

        val clamped = score.coerceIn(0, 100)
        return LinkAnalysis(
            rawUrl = rawUrl,
            normalizedUrl = normalized,
            host = asciiHost,
            riskScore = clamped,
            verdict = scoreToVerdict(clamped),
            isHttps = isHttps,
            isPunycode = isPunycode,
            isLookalike = isLookalike,
            lookalikeTarget = lookalikeTarget,
            isIpAddress = isIpAddress,
            isShortener = isShortener,
            hasSuspiciousTld = hasSuspiciousTld,
            isApkDownloadLink = isApkDownloadLink,
            reasons = reasons,
        )
    }

    /**
     * Opt-in online inspection: follows redirects safely (blocking private/local SSRF targets)
     * and inspects the remote HTTPS certificate. Never called unless the user explicitly enables it.
     */
    suspend fun analyzeWithOptionalNetwork(
        rawUrl: String,
        allowNetwork: Boolean,
    ): LinkAnalysis {
        val base = analyzeOffline(rawUrl)
        if (!allowNetwork) return base

        return withContext(Dispatchers.IO) {
            val reasons = base.reasons.toMutableList()
            var score = base.riskScore
            val chain = mutableListOf<String>()
            var ssrfBlocked: String? = null
            var tlsInfo: TlsCertificateInfo? = null

            var currentUrl = base.normalizedUrl
            for (hop in 0..MAX_REDIRECTS) {
                chain += currentUrl
                val parsed = runCatching { URL(currentUrl) }.getOrNull() ?: break
                val scheme = parsed.protocol.lowercase()
                if (scheme != "http" && scheme != "https") {
                    score += 30
                    reasons += ThreatReason(
                        code = "LINK_NON_HTTP_REDIRECT",
                        title = "Redirected to non-web scheme ($scheme:)",
                        detail = "Link attempted to redirect to '$scheme:' which can trigger unintended app actions.",
                        severity = ReasonSeverity.CRITICAL,
                        weight = 30,
                    )
                    break
                }

                // SSRF guard: resolve host & block private/local/loopback/metadata IPs BEFORE connecting
                val blockedReason = checkSsrfBlocked(parsed.host)
                if (blockedReason != null) {
                    ssrfBlocked = "${parsed.host} ($blockedReason)"
                    score += 45
                    reasons += ThreatReason(
                        code = "LINK_SSRF_BLOCKED",
                        title = "Blocked redirect to local or private network address",
                        detail = "AEGISES refused to connect to '${parsed.host}' ($blockedReason) to protect your phone and local Wi-Fi network.",
                        severity = ReasonSeverity.CRITICAL,
                        weight = 45,
                    )
                    break
                }

                var conn: HttpURLConnection? = null
                try {
                    conn = (parsed.openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        requestMethod = "HEAD"
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        setRequestProperty("User-Agent", "AEGISES-LinkInspector/1.0")
                    }
                    conn.connect()

                    if (conn is HttpsURLConnection) {
                        val certs = runCatching { conn.serverCertificates }.getOrNull()
                        val leaf = certs?.firstOrNull() as? X509Certificate
                        if (leaf != null) {
                            val now = System.currentTimeMillis()
                            val subjectCn = extractCommonName(leaf.subjectX500Principal?.name)
                            val issuerCn = extractCommonName(leaf.issuerX500Principal?.name)
                            val expired = now > leaf.notAfter.time || now < leaf.notBefore.time
                            val selfSigned = subjectCn != null && subjectCn == issuerCn
                            tlsInfo = TlsCertificateInfo(
                                subjectCommonName = subjectCn,
                                issuerCommonName = issuerCn,
                                validFromEpochMs = leaf.notBefore.time,
                                validUntilEpochMs = leaf.notAfter.time,
                                isExpired = expired,
                                isSelfSignedLikely = selfSigned,
                            )
                            if (expired) {
                                score += 30
                                reasons += ThreatReason(
                                    code = "LINK_CERT_EXPIRED",
                                    title = "Expired or not-yet-valid HTTPS certificate",
                                    detail = "The website's TLS certificate is outside its validity window.",
                                    severity = ReasonSeverity.CRITICAL,
                                    weight = 30,
                                )
                            }
                            if (selfSigned) {
                                score += 25
                                reasons += ThreatReason(
                                    code = "LINK_CERT_SELF_SIGNED",
                                    title = "Self-signed TLS certificate",
                                    detail = "Certificate subject and issuer match ($subjectCn), indicating an untrusted self-signed cert.",
                                    severity = ReasonSeverity.CRITICAL,
                                    weight = 25,
                                )
                            }
                        }
                    }

                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location") ?: break
                        val nextUrl = runCatching { URL(parsed, loc).toString() }.getOrNull() ?: break
                        if (nextUrl in chain) break
                        currentUrl = nextUrl
                    } else {
                        break
                    }
                } catch (e: Exception) {
                    reasons += ThreatReason(
                        code = "LINK_NETWORK_UNREACHABLE",
                        title = "Live inspection could not reach host",
                        detail = "Offline checks still apply. Network check stopped safely (${e.javaClass.simpleName}).",
                        severity = ReasonSeverity.INFO,
                        weight = 0,
                    )
                    break
                } finally {
                    conn?.disconnect()
                }
            }

            if (chain.size > 1) {
                val finalOffline = analyzeOffline(chain.last())
                if (finalOffline.riskScore > base.riskScore) {
                    score = maxOf(score, finalOffline.riskScore)
                    for (r in finalOffline.reasons) {
                        if (reasons.none { it.code == r.code }) {
                            reasons += r.copy(title = "Final destination: ${r.title}")
                        }
                    }
                }
                if (chain.size >= 3) {
                    score += 12
                    reasons += ThreatReason(
                        code = "LINK_MULTI_REDIRECT",
                        title = "Multiple redirects (${chain.size - 1} hops)",
                        detail = "Link bounced through ${chain.size - 1} redirects before reaching '${finalOffline.host}'.",
                        severity = ReasonSeverity.WARNING,
                        weight = 12,
                    )
                }
            }

            val finalScore = score.coerceIn(0, 100)
            base.copy(
                riskScore = finalScore,
                verdict = scoreToVerdict(finalScore),
                redirectChain = chain,
                ssrfBlockedTarget = ssrfBlocked,
                tlsCertificate = tlsInfo,
                onlineChecked = true,
                reasons = reasons,
            )
        }
    }

    /**
     * Checks whether a host resolves to (or literally is) a private, loopback, link-local,
     * CGNAT, multicast, or unspecified IP address. Exposed for direct unit testing.
     */
    fun checkSsrfBlocked(host: String): String? {
        val clean = host.trim().lowercase().trim('[', ']')
        if (clean.isEmpty() || clean == "localhost" || clean.endsWith(".localhost") || clean.endsWith(".local") || clean.endsWith(".internal")) {
            return "local hostname"
        }
        val addresses = runCatching { InetAddress.getAllByName(clean) }.getOrNull() ?: return null
        for (addr in addresses) {
            val reason = classifyDisallowedAddress(addr)
            if (reason != null) return reason
        }
        return null
    }

    fun classifyDisallowedAddress(addr: InetAddress): String? {
        if (addr.isAnyLocalAddress) return "unspecified address"
        if (addr.isLoopbackAddress) return "loopback address"
        if (addr.isLinkLocalAddress) return "link-local / metadata address"
        if (addr.isSiteLocalAddress) return "private RFC1918 network"
        if (addr.isMulticastAddress) return "multicast address"
        if (addr is Inet4Address) {
            val b = addr.address
            val o1 = b[0].toInt() and 0xFF
            val o2 = b[1].toInt() and 0xFF
            if (o1 == 0) return "this-network 0.0.0.0/8"
            if (o1 == 100 && o2 in 64..127) return "CGNAT 100.64.0.0/10"
            if (o1 == 169 && o2 == 254) return "link-local / cloud metadata 169.254.0.0/16"
            if (o1 == 192 && o2 == 0 && (b[2].toInt() and 0xFF) == 0) return "IETF protocol assignment"
            if (o1 >= 240) return "reserved IPv4 space"
        }
        if (addr is Inet6Address) {
            val b = addr.address
            val firstByte = b[0].toInt() and 0xFF
            // fc00::/7 Unique Local Address (ULA)
            if ((firstByte and 0xFE) == 0xFC) return "IPv6 unique local private address"
            // IPv4-mapped IPv6 ::ffff:a.b.c.d
            val isV4Mapped = (0..9).all { b[it].toInt() == 0 } &&
                (b[10].toInt() and 0xFF) == 0xFF &&
                (b[11].toInt() and 0xFF) == 0xFF
            if (isV4Mapped) {
                val mappedV4 = InetAddress.getByAddress(b.copyOfRange(12, 16))
                return classifyDisallowedAddress(mappedV4)
            }
        }
        return null
    }

    private fun detectLookalikeBrand(asciiHost: String, path: String): String? {
        if (asciiHost.isBlank()) return null
        // Official domains pass brand check
        if (ALL_OFFICIAL_DOMAINS.any { asciiHost == it || asciiHost.endsWith(".$it") }) {
            return null
        }

        val labels = asciiHost.split('.')
        val registrableCore = if (labels.size >= 2) labels[labels.size - 2] else asciiHost
        val normalizedHost = asciiHost
            .replace('0', 'o')
            .replace('1', 'l')
            .replace("rn", "m")

        for ((brand, officialSet) in PROTECTED_INDIAN_BRANDS) {
            // Direct brand token embedded in a non-official domain (e.g. sbi-kyc-update.xyz, hdfcbank-login.in)
            if (brand.length >= 3 && (asciiHost.contains(brand) || normalizedHost.contains(brand))) {
                val isShortAmbiguous = brand in setOf("sbi", "pnb", "bob", "rbi", "jio")
                val matchesToken = if (isShortAmbiguous) {
                    Regex("(^|[.-])$brand([.-]|kyc|bank|pay|login|update|verify|card|yono|online|app|care)").containsMatchIn(normalizedHost)
                } else {
                    true
                }
                if (matchesToken) {
                    return officialSet.first()
                }
            }
            // Levenshtein typosquatting against registrable label (e.g. hdfcbnk, icicibnk, paytm -> paytrn)
            for (official in officialSet) {
                val officialCore = official.substringBefore('.')
                if (officialCore.length >= 5 && registrableCore.length >= 4) {
                    val dist = levenshtein(registrableCore, officialCore)
                    if (dist in 1..2 && registrableCore != officialCore) {
                        return official
                    }
                }
            }
        }

        // Phishing path targeting bank KYC on unrelated domain
        if (Regex("/(sbi|hdfc|icici|kyc|aadhaar|pan-?update|echallan|yono)", RegexOption.IGNORE_CASE).containsMatchIn(path)) {
            return "Indian banking / government portal"
        }

        return null
    }

    private fun hasSuspiciousNonAsciiConfusable(host: String): Boolean {
        return host.any { ch ->
            ch.code > 127 && (ch in '\u0400'..'\u04FF' || ch in '\u0370'..'\u03FF')
        }
    }

    private fun extractCommonName(dn: String?): String? {
        if (dn.isNullOrBlank()) return null
        return Regex("CN=([^,]+)").find(dn)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        val dp = IntArray(n + 1) { it }
        for (i in 1..m) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..n) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[n]
    }

    private fun scoreToVerdict(score: Int): VerdictLevel = when {
        score >= 65 -> VerdictLevel.LIKELY_SCAM
        score >= 35 -> VerdictLevel.SUSPICIOUS
        score >= 20 -> VerdictLevel.SPAM
        else -> VerdictLevel.LOW_RISK
    }
}
