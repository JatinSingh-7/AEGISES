package com.aegises.app.domain.engine

/**
 * Deterministic, 100% offline rule-based Indian fraud safety assistant.
 * Explicitly labeled in the UI as a rule-based offline guide (not an AI/LLM).
 */
class OfflineAssistantEngine {

    data class AssistantAnswer(
        val topicId: String,
        val title: String,
        val summary: String,
        val steps: List<String>,
        val matchedKeywords: List<String>,
        val isRuleBasedNotice: String = "Rule-based offline safety guide (not AI)",
    )

    data class TopicEntry(
        val id: String,
        val title: String,
        val keywords: Set<String>,
        val summary: String,
        val steps: List<String>,
    )

    companion object {
        val TOPICS: List<TopicEntry> = listOf(
            TopicEntry(
                id = "upi_fraud",
                title = "UPI Collect Request, QR Code, or Wrong Payment",
                keywords = setOf("upi", "pin", "qr", "phonepe", "gpay", "paytm", "refund", "cashback", "collect", "mistake", "paise", "पिन", "यूपीआई", "क्यूआर"),
                summary = "You NEVER enter a UPI PIN or scan a QR code to receive money or a refund.",
                steps = listOf(
                    "Decline any collect request claiming to send you cashback, OLX payment, or a refund.",
                    "If someone says they sent money by mistake, open your bank or UPI app directly and verify your actual balance first — never trust an SMS screenshot.",
                    "If money was already debited, call 1930 immediately and report on cybercrime.gov.in with your UTR/transaction ID.",
                ),
            ),
            TopicEntry(
                id = "kyc_bank",
                title = "Fake Bank KYC, PAN, or Account Block SMS",
                keywords = setOf("kyc", "pan", "aadhaar", "aadhar", "sbi", "hdfc", "icici", "yono", "block", "suspend", "khata", "केवाईसी", "पैन", "खाता", "बैंक"),
                summary = "Indian banks do not ask you to update KYC via shortened links, personal mobile numbers, or APK files.",
                steps = listOf(
                    "Check the sender ID: genuine bank alerts use registered TRAI headers ending in -S or -T (e.g., AD-SBIINB-S), never a 10-digit personal mobile number.",
                    "Do not tap links in the SMS. Open your official bank app or visit the nearest branch to check if KYC is actually due.",
                    "Never share OTP, card CVV, or netbanking passwords with anyone calling about KYC.",
                ),
            ),
            TopicEntry(
                id = "digital_arrest",
                title = "Fake Police, CBI, Customs, or 'Digital Arrest' Calls",
                keywords = setOf("arrest", "police", "cbi", "ed", "customs", "fedex", "parcel", "drugs", "court", "warrant", "trai", "sim", "पुलिस", "सीबीआई", "गिरफ्तारी"),
                summary = "There is no such thing as a 'digital arrest' in India. Police, CBI, ED, and TRAI never hold people on video calls or demand 'verification transfers'.",
                steps = listOf(
                    "Disconnect the call or video call immediately. Do not transfer money to any 'RBI safe account' or 'verification account'.",
                    "Block the caller and report the number on Chakshu (sancharsaathi.gov.in) and cybercrime.gov.in.",
                    "Talk to a family member right away — scammers rely on keeping you isolated and panicking.",
                ),
            ),
            TopicEntry(
                id = "apk_malware",
                title = "Unknown APK File (RTO e-Challan, Wedding Card, KYC App)",
                keywords = setOf("apk", "install", "anydesk", "teamviewer", "quicksupport", "echallan", "challan", "rto", "wedding", "malware", "virus", "एपीके", "चालान"),
                summary = "APK files sent on WhatsApp or SMS (fake e-Challan, wedding invite, PM-Kisan, bank KYC) are commonly banking trojans that steal SMS OTPs.",
                steps = listOf(
                    "Do not install APK files received via chat or SMS. Scan any suspicious APK first in AEGISES -> Apps -> Scan APK file.",
                    "If you already installed one: turn on Airplane Mode right away, uninstall the app from Android Settings -> Apps, and check Settings -> Accessibility & Device Admin apps.",
                    "From another clean device, change your banking/UPI passwords and call 1930 if any unauthorized debit occurred.",
                ),
            ),
            TopicEntry(
                id = "already_paid_clicked",
                title = "I Already Clicked a Link or Paid a Scammer",
                keywords = setOf("clicked", "paid", "lost", "scammed", "stolen", "1930", "help", "emergency", "money", "debited", "धोखा", "पैसे कट", "मदद"),
                summary = "Act fast — the first 1 to 2 hours ('Golden Hour') give the highest chance of freezing stolen funds.",
                steps = listOf(
                    "Call India's National Cybercrime Helpline 1930 immediately with the transaction UTR number, time, amount, and scammer's UPI ID/account.",
                    "File a written complaint on https://cybercrime.gov.in and keep the acknowledgement number.",
                    "Call your bank's official fraud helpline (printed on the back of your card) to block compromised cards or netbanking.",
                    "If you entered passwords on a phishing site, change those passwords immediately and enable 2-step verification.",
                ),
            ),
            TopicEntry(
                id = "electricity_job_lottery",
                title = "Electricity Cut, Fake Part-Time Job, or Lottery/KBC",
                keywords = setOf("electricity", "bijli", "job", "task", "youtube", "telegram", "lottery", "kbc", "prize", "loan", "बिजली", "नौकरी", "लॉटरी", "लोन"),
                summary = "Electricity boards never cut power tonight over a personal mobile SMS, and genuine employers never charge money for daily likes or tasks.",
                steps = listOf(
                    "Verify electricity bills only on your official state utility portal or UPI biller section.",
                    "Leave WhatsApp/Telegram 'task' or 'VIP trading' groups immediately; never deposit money to unlock bigger payouts.",
                    "Never pay 'processing fees', 'GST', or 'customs fees' to claim a lottery or prize.",
                ),
            ),
            TopicEntry(
                id = "trai_headers",
                title = "Understanding Indian SMS Headers (-P, -S, -T, -G)",
                keywords = setOf("header", "sender", "trai", "suffix", "dlt", "-p", "-s", "-t", "-g", "sms"),
                summary = "TRAI requires registered Indian commercial SMS headers to use a 2-letter operator/circle prefix and a category suffix.",
                steps = listOf(
                    "-P = Promotional (marketing offers — banks never send urgent KYC/OTP alerts from -P).",
                    "-S = Service (account updates, customer service from businesses you use).",
                    "-T = Transactional (banking OTPs and transaction alerts).",
                    "-G = Government (messages from government departments).",
                    "Remember: even a genuine-looking header never guarantees safety — always check the message content and links.",
                ),
            ),
        )
    }

    fun answer(query: String): AssistantAnswer {
        val cleaned = query.trim().lowercase()
        if (cleaned.isEmpty()) {
            val first = TOPICS.first()
            return AssistantAnswer(first.id, first.title, first.summary, first.steps, emptyList())
        }

        var bestTopic: TopicEntry? = null
        var bestMatches = emptyList<String>()

        for (topic in TOPICS) {
            val matches = topic.keywords.filter { kw ->
                val isShortAscii = kw.length <= 4 && kw.all { it.code < 128 && it.isLetterOrDigit() }
                if (isShortAscii) {
                    Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(cleaned)
                } else {
                    cleaned.contains(kw)
                }
            }
            if (matches.size > bestMatches.size) {
                bestMatches = matches
                bestTopic = topic
            }
        }

        return if (bestTopic != null && bestMatches.isNotEmpty()) {
            AssistantAnswer(
                topicId = bestTopic.id,
                title = bestTopic.title,
                summary = bestTopic.summary,
                steps = bestTopic.steps,
                matchedKeywords = bestMatches,
            )
        } else {
            AssistantAnswer(
                topicId = "general_safety",
                title = "General Anti-Scam Safety Checklist",
                summary = "No exact topic keyword matched your question. Follow these core safety rules or pick a topic below.",
                steps = listOf(
                    "Never share OTP, UPI PIN, CVV, or screen-sharing access with anyone.",
                    "Paste the suspicious message or link into AEGISES's scanner for an instant on-device check.",
                    "If you already lost money, call 1930 immediately or visit cybercrime.gov.in.",
                ),
                matchedKeywords = emptyList(),
            )
        }
    }

    fun getTopicById(id: String): AssistantAnswer {
        val t = TOPICS.firstOrNull { it.id == id } ?: TOPICS.first()
        return AssistantAnswer(t.id, t.title, t.summary, t.steps, emptyList())
    }
}
