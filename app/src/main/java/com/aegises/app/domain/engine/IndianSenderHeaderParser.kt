package com.aegises.app.domain.engine

import com.aegises.app.domain.model.SenderHeaderAnalysis
import com.aegises.app.domain.model.TraiSuffix

/**
 * Parses Indian TRAI DLT SMS sender headers (e.g., VM-HDFCBK-S, AD-SBIINB-T, JK-GOVIND-G, VM-AIRTEL-P)
 * and matches against a maintained registry of known Indian banks, UPI apps, telecoms, and government entities.
 *
 * Security invariant:
 * - Warns strongly when a personal 10-digit mobile number claims to be a bank, UPI provider, or government body.
 * - A genuine matched TRAI header NEVER skips content, link, or ML checks (scammers compromise/abuse headers too).
 */
class IndianSenderHeaderParser {

    data class KnownOrg(
        val headerCodes: Set<String>,
        val displayName: String,
        val category: String,
        val impersonationKeywords: Set<String>,
    )

    companion object {
        // TRAI DLT 2-letter prefix: Operator (A=Airtel, B=BSNL, D=Aircel, I/V=Vi, J=Jio, M=MTNL, Q=Quadrant, T=Tata)
        // + Telecom circle code (A..Z)
        private val OPERATOR_MAP = mapOf(
            'A' to "Airtel",
            'B' to "BSNL",
            'I' to "Vi (Idea)",
            'J' to "Jio",
            'M' to "MTNL",
            'Q' to "Quadrant",
            'T' to "Tata Teleservices",
            'V' to "Vi (Vodafone)",
            'C' to "Reliance/Other",
            'E' to "Reliance/Other",
        )

        private val CIRCLE_MAP = mapOf(
            'A' to "Andhra Pradesh", 'B' to "Assam", 'D' to "Delhi", 'G' to "Gujarat",
            'H' to "Haryana", 'I' to "Himachal Pradesh", 'J' to "Jammu & Kashmir",
            'K' to "Kolkata", 'L' to "Kerala", 'M' to "Mumbai", 'N' to "North East",
            'O' to "Odisha", 'P' to "Punjab", 'R' to "Rajasthan", 'S' to "Bihar & Jharkhand",
            'T' to "Tamil Nadu", 'U' to "UP East", 'V' to "Karnataka", 'W' to "UP West",
            'X' to "Maharashtra & Goa", 'Y' to "Madhya Pradesh", 'Z' to "West Bengal",
            'E' to "National/Enterprise", 'K' to "Kolkata",
        )

        // TRAI 2025/2026 mandatory suffix format: XX-YYYYYY-P / -S / -T / -G (or legacy XX-YYYYYY)
        private val TRAI_HEADER_REGEX = Regex("^([A-Z])([A-Z])-([A-Z0-9]{3,11})(?:-([PSTG]))?$", RegexOption.IGNORE_CASE)
        private val PERSONAL_INDIAN_MOBILE_REGEX = Regex("^(?:\\+?91[\\s-]?)?[6-9]\\d{9}$")
        private val NUMERIC_SHORTCODE_REGEX = Regex("^\\d{4,6}$")

        val KNOWN_ORGS: List<KnownOrg> = listOf(
            // Major Indian Banks
            KnownOrg(setOf("SBIINB", "SBIPSG", "SBICRD", "CBSSBI", "SBIUPI", "SBYONO", "SBMSMS"), "State Bank of India (SBI)", "Bank", setOf("sbi", "state bank", "yono")),
            KnownOrg(setOf("HDFCBK", "HDFCCC", "HDFCBN", "HDFCPL"), "HDFC Bank", "Bank", setOf("hdfc", "hdfc bank")),
            KnownOrg(setOf("ICICIB", "ICICIC", "ICICIL", "ICICIH"), "ICICI Bank", "Bank", setOf("icici", "icici bank", "imobile")),
            KnownOrg(setOf("AXISBK", "AXISCC", "AXISMF"), "Axis Bank", "Bank", setOf("axis bank", "axisbk")),
            KnownOrg(setOf("KOTAKB", "KOTAKC", "KOTAKM"), "Kotak Mahindra Bank", "Bank", setOf("kotak", "kotak bank", "kotak 811")),
            KnownOrg(setOf("PNBSMS", "PNBBNK", "PNBCRD"), "Punjab National Bank (PNB)", "Bank", setOf("pnb", "punjab national bank")),
            KnownOrg(setOf("BOBSMS", "BOBTXN", "BOBCRD"), "Bank of Baroda", "Bank", setOf("bank of baroda", "bob world")),
            KnownOrg(setOf("CANBNK", "CANARA"), "Canara Bank", "Bank", setOf("canara bank")),
            KnownOrg(setOf("UNIONB", "UBISMS"), "Union Bank of India", "Bank", setOf("union bank")),
            KnownOrg(setOf("INDBNK", "INDUSB", "INDUSL"), "IndusInd Bank", "Bank", setOf("indusind")),
            KnownOrg(setOf("YESBNK", "YESCRD"), "YES Bank", "Bank", setOf("yes bank")),
            KnownOrg(setOf("IDFCFB", "IDFCBK"), "IDFC FIRST Bank", "Bank", setOf("idfc", "idfc first")),
            KnownOrg(setOf("FEDBNK", "FEDERL"), "Federal Bank", "Bank", setOf("federal bank")),
            KnownOrg(setOf("RBLBNK", "RBLCRD"), "RBL Bank", "Bank", setOf("rbl bank")),
            KnownOrg(setOf("BOIIND", "BOISMS"), "Bank of India", "Bank", setOf("bank of india")),
            KnownOrg(setOf("IOBCHN", "IOBSMS"), "Indian Overseas Bank", "Bank", setOf("indian overseas bank")),
            KnownOrg(setOf("IDBIBK", "IDBISB"), "IDBI Bank", "Bank", setOf("idbi bank")),
            KnownOrg(setOf("RBISAY", "RBIIND"), "Reserve Bank of India (RBI)", "Government/Regulator", setOf("rbi", "reserve bank")),

            // UPI & Payment Platforms
            KnownOrg(setOf("PHONPE", "PHONEP", "PPLUPI"), "PhonePe", "UPI/Payments", setOf("phonepe", "phone pe")),
            KnownOrg(setOf("GPAYIN", "GOOGLP", "GOOGLE"), "Google Pay / Google", "UPI/Payments", setOf("google pay", "gpay")),
            KnownOrg(setOf("PYTM", "PAYTMB", "PAYTM", "PTMPAY"), "Paytm", "UPI/Payments", setOf("paytm")),
            KnownOrg(setOf("BHIMUP", "NPCIIN", "NPCIBH"), "NPCI / BHIM UPI", "UPI/Payments", setOf("npci", "bhim upi")),
            KnownOrg(setOf("CREDCL", "CREDIN"), "CRED", "UPI/Payments", setOf("cred")),
            KnownOrg(setOf("AMZNPAY", "AMAZON", "AZPAY"), "Amazon / Amazon Pay", "Commerce/Payments", setOf("amazon", "amazon pay")),

            // Government & Statutory Bodies
            KnownOrg(setOf("UIDAI", "AADHAR", "ADHAAR"), "UIDAI (Aadhaar)", "Government", setOf("uidai", "aadhaar", "aadhar", "आधार")),
            KnownOrg(setOf("INCOMT", "ITDIND", "CPCITD", "ITDEFL"), "Income Tax Department", "Government", setOf("income tax", "pan card", "pan verify", "आयकर", "पैन")),
            KnownOrg(setOf("EPFOHO", "EPFOIN"), "EPFO", "Government", setOf("epfo", "pf account")),
            KnownOrg(setOf("IRCTCR", "IRCTCI"), "IRCTC", "Government", setOf("irctc")),
            KnownOrg(setOf("TRAIIN", "TRAIDN", "DNDTR"), "TRAI", "Government/Regulator", setOf("trai", "telecom regulatory")),
            KnownOrg(setOf("INDPST", "IPPB", "IPPBSB"), "India Post / IPPB", "Government", setOf("india post", "ippb", "speed post")),
            KnownOrg(setOf("PARIVH", "VAAHAN", "ECHLN", "MORTH"), "Parivahan / e-Challan", "Government", setOf("echallan", "e-challan", "parivahan", "traffic challan")),
            KnownOrg(setOf("DIGILK", "UMANGG", "GOVIND", "MYGOVI", "NICGOV"), "Government of India / DigiLocker", "Government", setOf("digilocker", "pm kisan", "pm-kisan", "gov.in", "sarkari", "सरकारी")),
            KnownOrg(setOf("CYBERC", "I4CMHA", "MHAIND"), "I4C / Cybercrime Portal", "Government", setOf("cybercrime", "cyber police", "cbi", "enforcement directorate", "customs", "fedex police")),

            // Telecom & Utilities
            KnownOrg(setOf("JIOINF", "JIOPAY", "JIOMNY", "MYJIO"), "Reliance Jio", "Telecom", setOf("jio", "reliance jio")),
            KnownOrg(setOf("AIRTEL", "AIRTLB", "AIRBNK"), "Airtel", "Telecom", setOf("airtel")),
            KnownOrg(setOf("VICARE", "VODAFN", "IDEAIN"), "Vi (Vodafone Idea)", "Telecom", setOf("vi sim", "vodafone", "idea sim")),
            KnownOrg(setOf("BSNLCO", "BSNLND"), "BSNL", "Telecom", setOf("bsnl")),
            KnownOrg(setOf("BESCOM", "MSEDCL", "TATAPW", "BSESDL", "ADANEL", "TNEB", "CESC"), "Electricity Utility", "Utility", setOf("electricity", "bijli", "बिजली", "bescom", "msedcl", "bses", "tata power")),

            // Delivery & E-commerce
            KnownOrg(setOf("FLPKRT", "FKART"), "Flipkart", "Commerce", setOf("flipkart")),
            KnownOrg(setOf("BLUDRT", "DELHVR", "DTDCIN", "ECOMEX", "XPRESB"), "Courier / Logistics", "Delivery", setOf("bluedart", "delhivery", "dtdc", "fedex", "dhl")),
        )

        private val HEADER_LOOKUP: Map<String, KnownOrg> = buildMap {
            for (org in KNOWN_ORGS) {
                for (code in org.headerCodes) {
                    put(code.uppercase(), org)
                }
            }
        }
    }

    fun parse(rawSender: String?, messageBody: String = ""): SenderHeaderAnalysis {
        val sender = rawSender?.trim().orEmpty()
        if (sender.isEmpty()) {
            return SenderHeaderAnalysis(rawSender = "", isTraiHeader = false)
        }

        val cleaned = sender.replace(" ", "")
        val traiMatch = TRAI_HEADER_REGEX.matchEntire(cleaned)
        if (traiMatch != null) {
            val opChar = traiMatch.groupValues[1].uppercase()[0]
            val circleChar = traiMatch.groupValues[2].uppercase()[0]
            val entity = traiMatch.groupValues[3].uppercase()
            val suffixStr = traiMatch.groupValues[4].uppercase()
            val suffix = when (suffixStr) {
                "P" -> TraiSuffix.PROMOTIONAL
                "S" -> TraiSuffix.SERVICE
                "T" -> TraiSuffix.TRANSACTIONAL
                "G" -> TraiSuffix.GOVERNMENT
                else -> TraiSuffix.NONE
            }
            val matched = HEADER_LOOKUP[entity]

            // Check mismatch: e.g. promotional (-P) header claiming urgent KYC block or government notice
            val lowerBody = messageBody.lowercase()
            val mismatchWarning = when {
                suffix == TraiSuffix.PROMOTIONAL &&
                    (lowerBody.contains("kyc") || lowerBody.contains("blocked") || lowerBody.contains("otp") || lowerBody.contains("arrest") || lowerBody.contains("challan")) ->
                    "Promotional sender (-P) sent an urgent account/KYC/legal alert — genuine banks and government bodies do not send critical security notices from -P promotional headers."
                matched == null && suffix == TraiSuffix.GOVERNMENT ->
                    "Header uses -G suffix but entity '$entity' is not in AEGISES's verified government registry. Verify independently before acting."
                else -> null
            }

            return SenderHeaderAnalysis(
                rawSender = sender,
                isTraiHeader = true,
                operatorCode = OPERATOR_MAP[opChar] ?: opChar.toString(),
                circleCode = CIRCLE_MAP[circleChar] ?: circleChar.toString(),
                headerEntity = entity,
                suffix = suffix,
                matchedOrganisation = matched?.displayName,
                organisationCategory = matched?.category,
                isPersonalMobileNumber = false,
                impersonationWarning = mismatchWarning,
            )
        }

        val isPersonal = PERSONAL_INDIAN_MOBILE_REGEX.matches(cleaned)
        val impersonationWarning = if (isPersonal || (!NUMERIC_SHORTCODE_REGEX.matches(cleaned) && sender.any { it.isDigit() })) {
            detectImpersonationWithRisk(messageBody)?.let { claimed ->
                "Personal mobile number ($sender) claims to be ${claimed.displayName} (${claimed.category}) and includes a risky request or threat. Official Indian banks, UPI apps, and government agencies use registered TRAI headers (ending in -S, -T, or -G), not personal mobile numbers."
            }
        } else {
            null
        }

        return SenderHeaderAnalysis(
            rawSender = sender,
            isTraiHeader = false,
            isPersonalMobileNumber = isPersonal,
            impersonationWarning = impersonationWarning,
        )
    }

    /**
     * A personal number merely mentioning a bank or telecom (e.g. "Meet me near SBI ATM" or
     * "Recharge my Airtel number") must NOT be flagged by that alone.
     * Require BOTH:
     * 1. A claim to be / speak officially for that organisation, AND
     * 2. A risky request or threat (OTP, PIN, KYC, payment/refund/QR, link, APK, or block/disconnect threat).
     */
    private fun detectImpersonationWithRisk(body: String): KnownOrg? {
        if (body.isBlank()) return null
        val lower = body.lowercase()

        val hasClaimToBeOrg = ORG_CLAIM_PATTERNS.any { it.containsMatchIn(lower) }
        val hasRiskyRequestOrThreat = RISKY_REQUEST_PATTERNS.any { it.containsMatchIn(lower) }
        if (!hasClaimToBeOrg || !hasRiskyRequestOrThreat) return null

        for (org in KNOWN_ORGS) {
            if (org.category in setOf("Bank", "Government", "Government/Regulator", "UPI/Payments", "Utility", "Telecom")) {
                if (org.impersonationKeywords.any { kw ->
                        if (kw.length <= 3) Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(lower)
                        else lower.contains(kw)
                    }
                ) {
                    return org
                }
            }
        }
        return null
    }

    private val ORG_CLAIM_PATTERNS: List<Regex> = listOf(
        Regex("\\b(?:dear\\s+(?:customer|user|member|sir|madam|account\\s*holder|sbi|hdfc|icici|axis|pnb|kotak|jio|airtel|paytm|phonepe)|valued\\s+customer)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:your\\s+(?:sbi|hdfc|icici|axis|pnb|kotak|bank|yono|pan|aadha?ar|sim|jio|airtel|vi|bsnl|paytm|phonepe|electricity|power)\\s+(?:account|a/c|kyc|card|sim|number|connection|wallet|upi))\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:from\\s+(?:sbi|hdfc|icici|axis|pnb|rbi|uidai|trai|airtel|jio|bsnl|paytm|phonepe|income\\s*tax|electricity|cyber\\s*police|customs|cbi))\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:customer\\s*(?:care|support|desk)|helpdesk|support\\s*team|verification\\s*team|official\\s*notice|urgent\\s*notice|department\\s*notice|bank\\s*manager|electricity\\s*officer|telecom\\s*department|trai\\s*notice|rbi\\s*alert)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:sbi|hdfc|icici|axis|pnb|kotak|rbi|uidai|trai|airtel|jio|bsnl|paytm|phonepe|income\\s*tax|electricity|cyber\\s*police|customs|cbi)\\s+(?:notice|alert|warning|department|pan\\s*card\\s*(?:suspend|block|expir)|sim\\s*(?:card\\s*)?(?:suspend|block|disconnect)|account\\s*(?:suspend|block|expir))", RegexOption.IGNORE_CASE),
        Regex("\\b(?:aapka|apka|aapke|aapki)\\s+(?:sbi|hdfc|icici|axis|pnb|bank|khata|khaata|sim|jio|airtel|pan|aadha?ar|bijli|electricity|paytm|phonepe)\\b", RegexOption.IGNORE_CASE),
        Regex("(?:bank|sbi|hdfc|airtel|jio|trai|rbi|police)\\s+(?:ki\\s+taraf\\s+se|team|helpline|officer|se\\s+bol)", RegexOption.IGNORE_CASE),
        Regex("(?:प्रिय\\s*ग्राहक|आपका\\s*(?:बैंक|खाता|एसबीआई|एचडीएफसी|पैन|आधार|सिम|बिजली)|बैंक\\s*की\\s*तरफ\\s*से|कस्टमर\\s*केयर|आधिकारिक\\s*सूचना|विभाग\\s*की\\s*ओर\\s*से)", RegexOption.IGNORE_CASE),
    )

    private val RISKY_REQUEST_PATTERNS: List<Regex> = listOf(
        Regex("\\b(?:otp|upi\\s*pin|mpin|atm\\s*pin|cvv|password|kyc|e-?kyc|pan\\s*(?:update|verify|link)|aadha?ar\\s*(?:update|verify|link))\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:https?://|www\\.|[a-z0-9-]+\\.(?:in|com|xyz|top|tk|ml|click|site|online|example|test|ly|cc)/?|\\.apk)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:block|blocked|suspend|suspended|deactivat\\w*|freeze|frozen|disconnect\\w*|cut\\s*off|arrest|warrant|penalty|fine|legal\\s*action|scan\\s*qr|approve\\s*collect|processing\\s*fee|pay\\s*now|transfer|refund\\s*claim|anydesk|teamviewer|quicksupport)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:turant|band\\s*ho|kat\\s*jayeg|bheje|bhejo|update\\s*kar|verify\\s*kar|click\\s*kar|download\\s*kar|pin\\s*daal)\\b", RegexOption.IGNORE_CASE),
        Regex("(?:ओटीपी|पिन|केवाईसी|बंद\\s*हो|ब्लॉक|निलंबित|काट\\s*दिया|कट\\s*जाएगा|लिंक\\s*पर\\s*क्लिक|गिरफ्तारी|जुर्माना|तुरंत|अपडेट\\s*करें|भेजें|एपीके)", RegexOption.IGNORE_CASE),
    )
}
