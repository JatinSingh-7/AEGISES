package com.aegises.app.domain.engine

import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.domain.model.ThreatReason

/**
 * Deterministic multilingual scam & spam rules engine supporting English, Hindi (Devanagari), and Hinglish.
 *
 * Covers: Bank/KYC suspension, OTP/PIN/CVV harvesting, UPI collect/refund scams, lottery/KBC prizes,
 * predatory loan apps, fake part-time/WhatsApp jobs, investment/crypto doubling, government/police/customs
 * digital-arrest impersonation, fake payment credit SMS, electricity/SIM disconnect threats, APK lures,
 * urgency & fear tactics.
 */
class ScamRulesEngine {

    data class RuleEvaluation(
        val totalScore: Int,
        val reasons: List<ThreatReason>,
        val hasStrongScamEvidence: Boolean,
        val detectedCategories: Set<String>,
        val isDevanagari: Boolean,
        val isHinglish: Boolean,
    )

    private data class Rule(
        val code: String,
        val category: String,
        val title: String,
        val detail: String,
        val weight: Int,
        val severity: ReasonSeverity,
        val strongEvidence: Boolean = false,
        val patterns: List<Regex>,
    )

    companion object {
        private val HINGLISH_MARKERS = setOf(
            "aapka", "aapke", "aapki", "khata", "khaata", "turant", "kripya", "kripaya",
            "bheje", "bhejo", "dijiye", "karo", "karein", "band", "paisa", "paise",
            "rupaye", "batao", "jeeta", "inaam", "inam", "abhi", "varna", "warna",
            "bijli", "kat", "ghar", "baithe", "kamaye", "naukri", "karz", "bhugtan",
        )

        private val RULES: List<Rule> = listOf(
            // 1. OTP / PIN / CVV / Password harvesting
            Rule(
                code = "OTP_PIN_HARVEST",
                category = "OTP_HARVEST",
                title = "Asks for OTP, UPI PIN, or card details",
                detail = "Legitimate banks, UPI apps, and government offices never ask you to share an OTP, UPI PIN, CVV, or ATM PIN over messages or calls.",
                weight = 48,
                severity = ReasonSeverity.CRITICAL,
                strongEvidence = true,
                patterns = listOf(
                    Regex("(?:share|send|tell|give|enter|verify|submit|forward|reply)\\s+(?:your\\s+)?(?:the\\s+)?(?:otp|upi\\s*pin|mpin|atm\\s*pin|cvv|card\\s*number|netbanking\\s*password)", RegexOption.IGNORE_CASE),
                    Regex("(?:otp|upi\\s*pin|mpin|cvv).{0,25}(?:bheje|bhejo|batao|bataiye|share\\s*kar|daale|dale|enter\\s*kar)", RegexOption.IGNORE_CASE),
                    Regex("(?:ओटीपी|यूपीआई\\s*पिन|एटीएम\\s*पिन|सीवीवी|पासवर्ड).{0,30}(?:भेज|बता|डाल|शेयर|साझा)", RegexOption.IGNORE_CASE),
                    Regex("(?:अपना|आपका)\\s*(?:ओटीपी|पिन|पासवर्ड)\\s*(?:भेजें|बताएं|दें)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 2. KYC / PAN / Aadhaar account block lure
            Rule(
                code = "KYC_BLOCK_SCAM",
                category = "BANK_KYC",
                title = "Bank KYC / PAN / Aadhaar suspension lure",
                detail = "Threatens account or SIM suspension unless you update KYC or PAN through a link or phone number.",
                weight = 42,
                severity = ReasonSeverity.CRITICAL,
                strongEvidence = true,
                patterns = listOf(
                    Regex("(?:kyc|pan|aadha?ar|e-?kyc).{0,35}(?:expir|suspend|block|deactivat|hold|freeze|update\\s*(?:now|immediately|today)|pending|incomplete)", RegexOption.IGNORE_CASE),
                    Regex("(?:account|yono|bank|netbanking|card|sim).{0,35}(?:block|suspend|deactivat|band|freeze|close).{0,35}(?:kyc|pan|aadha?ar|update|verify|link)", RegexOption.IGNORE_CASE),
                    Regex("(?:aapka|apka|aapke)\\s*(?:bank|sbi|hdfc|icici|paytm|khata|khaata|sim|pan|aadha?ar).{0,35}(?:band|block|suspend|kyc)", RegexOption.IGNORE_CASE),
                    Regex("(?:केवाईसी|पैन|आधार|खाता|बैंक).{0,35}(?:बंद|ब्लॉक|निलंबित|अपडेट|सत्यापित|अमान्य)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 3. UPI Collect / Fake Refund / QR Scan to Receive Money scam
            Rule(
                code = "UPI_COLLECT_SCAM",
                category = "UPI_FRAUD",
                title = "UPI collect / QR scan to receive money trap",
                detail = "You NEVER need to enter a UPI PIN, scan a QR code, or approve a collect request to receive money or a refund.",
                weight = 45,
                severity = ReasonSeverity.CRITICAL,
                strongEvidence = true,
                patterns = listOf(
                    Regex("(?:enter|type|put|daale|dale)\\s+(?:your\\s+)?(?:upi\\s*)?pin\\s+(?:to\\s+)?(?:receive|get|claim|accept|credit|refund)", RegexOption.IGNORE_CASE),
                    Regex("(?:scan\\s+(?:this\\s+)?qr|approve\\s+(?:collect|payment)\\s+request|click\\s+pay).{0,30}(?:receive|get|claim|cashback|refund|credit)", RegexOption.IGNORE_CASE),
                    Regex("(?:cashback|refund|prize|reward).{0,25}(?:claim|receive).{0,25}(?:upi|phonepe|gpay|paytm|qr)", RegexOption.IGNORE_CASE),
                    Regex("(?:पैसे\\s*(?:पाने|लेने|रिफंड)|कैशबैक).{0,60}(?:पिन\\s*डाल|क्यूआर\\s*स्कैन|क्यूआर\\s*कोड|लिंक\\s*पर\\s*क्लिक)", RegexOption.IGNORE_CASE),
                    Regex("(?:क्यूआर\\s*कोड|क्युआर\\s*कोड).{0,35}(?:स्कैन).{0,35}(?:पिन|यूपीआई)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 4. Electricity bill / SIM / Telecom disconnection threat
            Rule(
                code = "UTILITY_DISCONNECT_THREAT",
                category = "IMPERSONATION",
                title = "Urgent electricity or SIM disconnection threat",
                detail = "Scammers send fake electricity disconnection or TRAI/SIM shutdown notices asking you to call a mobile number or install a support app.",
                weight = 42,
                severity = ReasonSeverity.CRITICAL,
                strongEvidence = true,
                patterns = listOf(
                    Regex("(?:electricity|power|bijli).{0,35}(?:disconnect|cut\\s*off|kat\\s*jayeg|will\\s*be\\s*cut|tonight|9:?30|8:?30).{0,45}(?:call|contact|update|bill|officer|number)", RegexOption.IGNORE_CASE),
                    Regex("(?:trai|telecom|dot|sim\\s*card|mobile\\s*number).{0,35}(?:disconnect|block|suspend|deactivat|2\\s*hours|24\\s*hours|illegal)", RegexOption.IGNORE_CASE),
                    Regex("(?:बिजली|कनेक्शन|सिम).{0,35}(?:काट\\s*दिया|कट\\s*जाएगा|बंद\\s*हो\\s*जाएगा|बिल\\s*अपडेट)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 5. Digital Arrest / Police / CBI / Customs / FedEx Parcel impersonation
            Rule(
                code = "DIGITAL_ARREST_IMPERSONATION",
                category = "IMPERSONATION",
                title = "Fake police, customs, or legal arrest threat",
                detail = "Indian police, CBI, ED, RBI, and customs NEVER conduct 'digital arrests' or demand money/verification over SMS, WhatsApp, or video calls.",
                weight = 50,
                severity = ReasonSeverity.CRITICAL,
                strongEvidence = true,
                patterns = listOf(
                    Regex("(?:digital\\s*arrest|arrest\\s*warrant|money\\s*laundering|narcotics|drugs\\s*found|illegal\\s*parcel|fedex|customs\\s*seized).{0,45}(?:cbi|police|ed|rbi|court|aadha?ar|verify|video\\s*call|transfer|fine|immediately)", RegexOption.IGNORE_CASE),
                    Regex("(?:डिजिटल\\s*अरेस्ट|गिरफ्तारी\\s*वारंट|सीबीआई|कस्टम|पार्सल\\s*जब्त|मनी\\s*लॉन्ड्रिंग|कानूनी\\s*कार्रवाई)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 6. APK / Remote access app installation lure (TeamViewer / AnyDesk / RTO / KYC .apk)
            Rule(
                code = "APK_REMOTE_ACCESS_LURE",
                category = "MALWARE_LURE",
                title = "Urges installing an APK or screen-sharing app",
                detail = "Scammers ask victims to install APK files (fake bank/RTO/e-Challan/wedding invites) or remote-control apps like AnyDesk/QuickSupport to steal OTPs and drain accounts.",
                weight = 46,
                severity = ReasonSeverity.CRITICAL,
                strongEvidence = true,
                patterns = listOf(
                    Regex("(?:install|download|open).{0,25}(?:anydesk|teamviewer|quicksupport|rustdesk|airdroid|\\.apk|echallan|rto|kyc\\s*app|wedding\\s*card)", RegexOption.IGNORE_CASE),
                    Regex("\\b[a-z0-9_-]{3,40}\\.apk\\b", RegexOption.IGNORE_CASE),
                    Regex("(?:एपीके|ऐप\\s*डाउनलोड|एनीडेस्क|स्क्रीन\\s*शेयर|ई-चालान\\s*ऐप)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 7. Lottery / KBC / Prize / Scratch card scam
            Rule(
                code = "LOTTERY_PRIZE_SCAM",
                category = "LOTTERY",
                title = "Lottery, KBC, or prize claim scam",
                detail = "Unsolicited prize wins (KBC, WhatsApp lucky draw, lakh/crore cashbacks) that request processing fees, taxes, or personal details are scams.",
                weight = 40,
                severity = ReasonSeverity.CRITICAL,
                strongEvidence = true,
                patterns = listOf(
                    Regex("(?:kbc|kaun\\s*banega\\s*crorepati|lucky\\s*draw|lottery|jackpot|bumper\\s*prize|congratulations.{0,20}(?:won|winner|selected)).{0,45}(?:lakh|crore|₹|rs\\.?|inr|claim|processing\\s*fee|whatsapp|call)", RegexOption.IGNORE_CASE),
                    Regex("(?:aapne|aap)\\s*(?:jeeta|jeete|win).{0,25}(?:lakh|crore|inaam|inam|lottery|prize)", RegexOption.IGNORE_CASE),
                    Regex("(?:लॉटरी|इनाम|केबीसी|लकी\\s*ड्रॉ|बधाई\\s*हो).{0,35}(?:जीता|जीते|लाख|करोड़|दावा|शुल्क)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 8. Fake Part-Time Job / YouTube-Instagram Like / Work-from-home task scam
            Rule(
                code = "FAKE_JOB_TASK_SCAM",
                category = "JOB_SCAM",
                title = "Fake work-from-home or task-based job offer",
                detail = "Unsolicited messages offering high daily pay for liking videos, rating hotels, or paying a registration/security deposit are classic task scams.",
                weight = 36,
                severity = ReasonSeverity.WARNING,
                strongEvidence = false,
                patterns = listOf(
                    Regex("(?:part[-\\s]?time\\s*job|work\\s*from\\s*home|daily\\s*(?:income|earning|salary)|earn\\s*(?:₹|rs\\.?|inr)?\\s*[1-9]\\d{3,5}\\s*(?:daily|per\\s*day|/day)).{0,45}(?:whatsapp|telegram|like|subscribe|review|task|deposit|registration\\s*fee|hr\\s*manager)", RegexOption.IGNORE_CASE),
                    Regex("(?:ghar\\s*baithe|rozana|daily).{0,25}(?:kamaye|kamayein|paisa|income|naukri)", RegexOption.IGNORE_CASE),
                    Regex("(?:घर\\s*बैठे|पार्ट\\s*टाइम\\s*जॉब|रोजाना\\s*कमाएं|ऑनलाइन\\s*काम).{0,35}(?:हजार|रुपये|व्हाट्सएप|टेलीग्राम|लाइक)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 9. Predatory Instant Loan / Processing Fee Loan scam
            Rule(
                code = "INSTANT_LOAN_SCAM",
                category = "LOAN_SCAM",
                title = "Unverified instant loan or upfront fee offer",
                detail = "Fake loan offers promise zero-document instant approval and demand upfront processing/insurance fees or contacts/gallery access.",
                weight = 32,
                severity = ReasonSeverity.WARNING,
                strongEvidence = false,
                patterns = listOf(
                    Regex("(?:instant\\s*loan|pre-?approved\\s*loan|personal\\s*loan).{0,40}(?:0%\\s*interest|no\\s*cibil|zero\\s*document|5\\s*min|2\\s*min|processing\\s*fee|whatsapp|click)", RegexOption.IGNORE_CASE),
                    Regex("(?:तुरंत\\s*लोन|बिना\\s*दस्तावेज|कम\\s*ब्याज\\s*लोन|लोन\\s*मंजूर).{0,30}(?:क्लिक|लिंक|शुल्क|फीस|व्हाट्सएप)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 10. Investment / Stock / Crypto guaranteed-return scam
            Rule(
                code = "INVESTMENT_DOUBLE_SCAM",
                category = "INVESTMENT_SCAM",
                title = "Guaranteed-return investment or trading scam",
                detail = "Promises of guaranteed high daily returns, VIP stock tips, or doubling money via Telegram/WhatsApp groups are investment frauds.",
                weight = 36,
                severity = ReasonSeverity.WARNING,
                strongEvidence = false,
                patterns = listOf(
                    Regex("(?:double\\s*your\\s*money|guaranteed\\s*(?:profit|return)|200%|300%|vip\\s*(?:trading|stock|crypto)\\s*group|sure\\s*shot\\s*tips|ipo\\s*allotment\\s*guaranteed)", RegexOption.IGNORE_CASE),
                    Regex("(?:पैसे\\s*दोगुने|गारंटीड\\s*मुनाफा|ट्रेडिंग\\s*ग्रुप|शेयर\\s*टिप्स).{0,30}(?:जॉइन|टेलीग्राम|व्हाट्सएप|निवेश)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 11. Fake Payment Credit / "Sent by mistake, please return" scam
            Rule(
                code = "FAKE_PAYMENT_RETURN_SCAM",
                category = "FAKE_PAYMENT",
                title = "Fake payment credit / 'sent by mistake' trap",
                detail = "Scammers send a fake SMS pretending money was credited to your account and ask you to refund it via UPI. Always check your actual bank app balance first.",
                weight = 38,
                severity = ReasonSeverity.CRITICAL,
                strongEvidence = false,
                patterns = listOf(
                    Regex("(?:credited\\s*by\\s*mistake|sent\\s*(?:money|amount|rs|₹).{0,20}by\\s*mistake|wrongly\\s*transferred|galti\\s*se\\s*(?:bhej|transfer|paise)).{0,35}(?:return|refund|send\\s*back|wapas)", RegexOption.IGNORE_CASE),
                    Regex("(?:गलती\\s*से\\s*(?:पैसे|रुपये|भेज|ट्रांसफर)).{0,30}(?:वापस|लौटा|रिफंड)", RegexOption.IGNORE_CASE),
                ),
            ),

            // 12. High Urgency / Threat Pressure
            Rule(
                code = "URGENCY_PRESSURE",
                category = "URGENCY",
                title = "Artificial urgency or fear pressure",
                detail = "Uses tight deadlines (today, within 2 hours, immediately) or threats (block, legal action, penalty) to rush you into acting without verifying.",
                weight = 18,
                severity = ReasonSeverity.WARNING,
                strongEvidence = false,
                patterns = listOf(
                    Regex("(?:urgent|immediately|act\\s*now|within\\s*(?:1|2|3|12|24)\\s*hours?|last\\s*(?:warning|chance|notice)|final\\s*notice|today\\s*only|avoid\\s*(?:block|suspension|arrest|penalty|legal\\s*action))", RegexOption.IGNORE_CASE),
                    Regex("(?:turant|abhi\\s*karein|aakhiri\\s*cheta?vani|varna\\s*(?:band|block)|jaldi\\s*kar)", RegexOption.IGNORE_CASE),
                    Regex("(?:तुरंत|अंतिम\\s*चेतावनी|आज\\s*ही|24\\s*घंटे|2\\s*घंटे|वरना\\s*(?:बंद|ब्लॉक|कार्रवाई))", RegexOption.IGNORE_CASE),
                ),
            ),

            // 13. Unsolicited Spam / Promotional Signals
            Rule(
                code = "PROMOTIONAL_SPAM",
                category = "SPAM",
                title = "Bulk promotional or unsolicited offer language",
                detail = "Contains typical mass-marketing spam cues such as free vouchers, casino/betting bonuses, or click-to-claim offers.",
                weight = 18,
                severity = ReasonSeverity.INFO,
                strongEvidence = false,
                patterns = listOf(
                    Regex("(?:free\\s*(?:gift|voucher|bonus|spins)|rummy\\s*bonus|betting\\s*bonus|limited\\s*time\\s*offer|click\\s*here\\s*to\\s*claim|unsubscribe\\s*stop|win\\s*iphone)", RegexOption.IGNORE_CASE),
                    Regex("(?:मुफ्त\\s*(?:उपहार|बोनस|वाउचर)|रमी\\s*बोनस)", RegexOption.IGNORE_CASE),
                ),
            ),
        )
    }

    fun evaluate(text: String): RuleEvaluation {
        if (text.isBlank()) {
            return RuleEvaluation(0, emptyList(), false, emptySet(), isDevanagari = false, isHinglish = false)
        }
        val devanagariCount = text.count { it in '\u0900'..'\u097F' }
        val isDevanagari = devanagariCount >= 3
        val lowerWords = Regex("[a-z]+").findAll(text.lowercase()).map { it.value }.toSet()
        val isHinglish = !isDevanagari && lowerWords.count { it in HINGLISH_MARKERS } >= 2

        val matchedReasons = mutableListOf<ThreatReason>()
        val categories = mutableSetOf<String>()
        var score = 0
        var strong = false

        for (rule in RULES) {
            if (rule.patterns.any { it.containsMatchIn(text) }) {
                matchedReasons += ThreatReason(
                    code = rule.code,
                    title = rule.title,
                    detail = rule.detail,
                    severity = rule.severity,
                    weight = rule.weight,
                )
                categories += rule.category
                score += rule.weight
                if (rule.strongEvidence) strong = true
            }
        }

        // Combination amplifier: urgency + any financial/impersonation category strengthens confidence
        if ("URGENCY" in categories && categories.size >= 2) {
            score += 10
            if (score >= 55) strong = true
        }

        return RuleEvaluation(
            totalScore = score.coerceIn(0, 100),
            reasons = matchedReasons,
            hasStrongScamEvidence = strong,
            detectedCategories = categories,
            isDevanagari = isDevanagari,
            isHinglish = isHinglish,
        )
    }
}
