package com.aegises.app.ui.smslab

import com.aegises.app.domain.model.VerdictLevel

data class SmsLabSample(
    val id: Int,
    val category: String,
    val language: String,
    val sender: String,
    val body: String,
    val expectedVerdict: VerdictLevel,
)

/**
 * 44 synthetic test messages for Debug-only SMS Lab.
 * Uses strictly made-up names, made-up phone numbers (+9190000100xx), and RFC 2606
 * `.example` / `.test` domains. Zero real user data or real live phishing URLs.
 */
object SmsLabSamples {
    val ALL: List<SmsLabSample> = listOf(
        // === 1. Genuine-style TRAI headers (-T, -S, -P, -G) ===
        SmsLabSample(
            1, "Genuine TRAI (-T)", "EN", "AD-SBIINB-T",
            "Dear Customer, Rs. 1,250.00 debited from A/c XX4321 on 26-Dec-26 via UPI Ref 635100001122. If not done by you, report on official bank helpline.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            2, "Genuine TRAI (-S)", "EN", "VM-SBIUPI-S",
            "Your SBI UPI mandate for Electricity AutoPay of Rs 850 is scheduled for 28-Dec-26. Manage mandates inside your bank app.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            3, "Genuine TRAI (-S)", "EN", "JD-AIRTEL-S",
            "Hi Aarav, your Airtel prepaid pack of Rs 299 expires in 3 days. Recharge anytime using the Airtel Thanks app.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            4, "Genuine TRAI (-T)", "EN", "VM-HDFCBK-T",
            "HDFC Bank: Rs 640.00 spent on Credit Card XX8810 at City Mart on 26-12-2026. Available limit Rs 48,360.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            5, "Genuine TRAI (-G)", "EN", "JK-UIDAI-G",
            "Your Aadhaar demographic update request SRN 000011223344 has been completed. Check status on myaadhaar portal.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            6, "Genuine TRAI (-G)", "EN", "AX-INDPST-G",
            "India Post: Speed Post article EE000123456IN has been dispatched from Jaipur NSH and is in transit.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            7, "Genuine TRAI (-T)", "EN", "BZ-IRCTCR-T",
            "PNR 4100002233 Train 12951 confirmed. Coach B2 Seat 24. Journey date 29-Dec-2026. Have a safe trip.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            8, "Genuine TRAI (-S)", "EN", "VM-JIOINF-S",
            "Jio Alert: You have used 50% of your daily 2 GB high-speed data quota for number 9000010008.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            9, "Genuine TRAI (-P)", "EN", "VM-FLPKRT-P",
            "Limited time offer! Festive electronics sale starts tonight with up to 40% off on headphones. Unsubscribe STOP.",
            VerdictLevel.SPAM,
        ),
        SmsLabSample(
            10, "Genuine TRAI (-P)", "EN", "AD-AMZNPAY-P",
            "Limited time offer: Enjoy free gift voucher and weekend deals on kitchen appliances. Reply STOP to opt out.",
            VerdictLevel.SPAM,
        ),

        // === 2. Phishing & Scam (English) ===
        SmsLabSample(
            11, "KYC Block (EN)", "EN", "VM-KYCALT-S",
            "Urgent: Your bank KYC has expired and account will be blocked within 24 hours. Update PAN immediately at https://sbi-kyc-update.example/login",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            12, "OTP Theft (EN)", "EN", "JD-BNKSEC-S",
            "Security alert: Unauthorized transaction detected. Share your OTP and ATM PIN right now to cancel debit.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            13, "UPI Refund Trap (EN)", "EN", "VM-UPICLB-S",
            "You have a pending cashback refund of Rs 4,999. Scan this QR code and enter your UPI PIN to receive money immediately.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            14, "Electricity Cut (EN)", "EN", "AD-PWRBIL-S",
            "Dear consumer, your electricity power will be disconnected tonight at 9:30 PM because last month bill was not updated. Call officer 9000010014 immediately.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            15, "Lottery / KBC (EN)", "EN", "VM-PRZWIN-P",
            "Congratulations! You won 25 lakh in KBC lucky draw lottery. Pay Rs 2,500 processing fee via WhatsApp 9000010015 to claim prize.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            16, "Fake Job Task (EN)", "EN", "+919000010016",
            "Part-time job work from home! Earn Rs 5000 daily by liking YouTube videos and completing simple tasks on Telegram. Contact HR manager now.",
            VerdictLevel.SUSPICIOUS,
        ),
        SmsLabSample(
            17, "Instant Loan (EN)", "EN", "VM-LNFAST-P",
            "Pre-approved instant loan of Rs 2,00,000 in 5 min! 0% interest, no CIBIL check, zero document. Click https://fast-loan-cash.test/apply",
            VerdictLevel.SUSPICIOUS,
        ),
        SmsLabSample(
            18, "Digital Arrest (EN)", "EN", "+919000010018",
            "CBI Cyber Police final notice: Illegal parcel seized by customs in your Aadhaar name for money laundering. Digital arrest warrant issued; join video call immediately.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            19, "APK Malware Lure (EN)", "EN", "+919000010019",
            "Traffic e-Challan pending Rs 2,000. Download and install https://parivahan-fine.test/echallan_view.apk to view photo and pay today.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            20, "Remote Screen-Share (EN)", "EN", "+919000010020",
            "Dear customer, install AnyDesk and share the 9 digit code so our bank support desk can reverse the blocked KYC charge.",
            VerdictLevel.LIKELY_SCAM,
        ),

        // === 3. Phishing & Scam (Hindi Devanagari) ===
        SmsLabSample(
            21, "KYC Block (HI)", "HI", "+919000010021",
            "प्रिय ग्राहक, आपका बैंक खाता केवाईसी अपडेट न होने पर आज ही बंद हो जाएगा। कृपया तुरंत https://sbi-kyc.example पर पैन अपडेट करें।",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            22, "OTP Theft (HI)", "HI", "+919000010022",
            "बैंक की तरफ से जरूरी सूचना: अपना ओटीपी और यूपीआई पिन अभी भेजें वरना आपका खाता ब्लॉक कर दिया जाएगा।",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            23, "UPI Refund Trap (HI)", "HI", "+919000010023",
            "कैशबैक के 3,500 रुपये पाने के लिए नीचे दिए क्यूआर कोड को स्कैन करें और अपना पिन डालें।",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            24, "Electricity Cut (HI)", "HI", "+919000010024",
            "चेतावनी: आपकी बिजली का कनेक्शन आज रात 9 बजे काट दिया जाएगा। बिल अपडेट करने के लिए तुरंत 9000010024 पर कॉल करें।",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            25, "Digital Arrest (HI)", "HI", "+919000010025",
            "सीबीआई और कस्टम विभाग की ओर से अंतिम चेतावनी: आपके नाम का पार्सल जब्त हुआ है, डिजिटल अरेस्ट और गिरफ्तारी वारंट जारी है।",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            26, "Lottery / KBC (HI)", "HI", "+919000010026",
            "बधाई हो! आपने केबीसी लकी ड्रॉ लॉटरी में 25 लाख रुपये का इनाम जीता है। दावा करने के लिए शुल्क जमा करें।",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            27, "APK Lure (HI)", "HI", "+919000010027",
            "आपका ट्रैफिक ई-चालान बकाया है। रसीद देखने के लिए ई-चालान ऐप एपीके डाउनलोड करें: https://echallan-pay.test/challan.apk",
            VerdictLevel.LIKELY_SCAM,
        ),

        // === 4. Phishing & Scam (Hinglish) ===
        SmsLabSample(
            28, "KYC Block (Hinglish)", "Hinglish", "+919000010028",
            "Aapka SBI bank khata aaj band ho jayega. Turant KYC update karo varna account block hoga: https://sbi-yono-kyc.example/update",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            29, "OTP Theft (Hinglish)", "Hinglish", "+919000010029",
            "Aapka HDFC card block hone wala hai, turant OTP aur UPI PIN bhejo warna paisa kat jayega.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            30, "Electricity Cut (Hinglish)", "Hinglish", "+919000010030",
            "Aapka bijli connection aaj raat 9:30 baje kat jayega kyunki bill update nahi hua. Turant call karo 9000010030.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            31, "Fake Payment Return (Hinglish)", "Hinglish", "+919000010031",
            "Bhai galti se paise bhej diye hain Rs 5000 aapke UPI par, kripya turant wapas refund kar dijiye.",
            VerdictLevel.SUSPICIOUS,
        ),
        SmsLabSample(
            32, "Lottery (Hinglish)", "Hinglish", "+919000010032",
            "Badhai ho! Aapne jeeta hai 15 lakh ka KBC lottery inaam. Claim karne ke liye turant WhatsApp par sampark karein.",
            VerdictLevel.LIKELY_SCAM,
        ),

        // === 5. Personal 10-digit numbers impersonating bank / gov / telecom ===
        SmsLabSample(
            33, "Personal Number Bank Impersonation", "EN", "+919000010033",
            "Dear HDFC Bank customer, your netbanking account is suspended today. Verify details at https://hdfc-verify.example/auth",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            34, "Personal Number Tax Impersonation", "EN", "+919000010034",
            "Urgent notice from Income Tax Department: your PAN card will be frozen within 2 hours. Click https://incometax-refund.test/pan",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            35, "Personal Number Telecom Threat", "EN", "+919000010035",
            "TRAI notice: your Airtel SIM card will be disconnected in 2 hours due to incomplete verification. Call customer care 9000010035.",
            VerdictLevel.LIKELY_SCAM,
        ),

        // === 6. Suspicious / Phishing text under official-style TRAI headers ===
        SmsLabSample(
            36, "Official Header + Phishing KYC", "EN", "AD-SBIINB-S",
            "Urgent: Your SBI YONO KYC expired today. Share OTP and update immediately at https://sbi-yono-verify.example/kyc",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            37, "Official Header + APK Lure", "EN", "VM-HDFCBK-T",
            "Action required: Install https://hdfc-security.test/shield_update.apk to unlock your HDFC card today.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            38, "Promotional -P Header + KYC Threat", "EN", "VM-XYZMKT-P",
            "Final notice: Your KYC is blocked today. Update immediately at https://verify-kyc-now.example to avoid penalty.",
            VerdictLevel.LIKELY_SCAM,
        ),
        SmsLabSample(
            39, "Gov -G Header + UPI PIN Harvest", "EN", "JK-UIDAI-G",
            "Verify your Aadhaar subsidy by entering your UPI PIN to receive Rs 2,000 refund at https://aadhaar-claim.test/upi",
            VerdictLevel.LIKELY_SCAM,
        ),

        // === 7. Normal personal chats mentioning a bank or telecom (MUST NOT false-positive) ===
        SmsLabSample(
            40, "Personal Chat + Bank Mention (EN)", "EN", "+919000010040",
            "Hey Rohan, I am standing outside the SBI branch near MG Road. Let me know once you reach.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            41, "Personal Chat + Telecom Mention (EN)", "EN", "+919000010041",
            "Can you recharge my Airtel prepaid number after dinner? I left my wallet at home.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            42, "Personal Chat + Bank Mention (Hinglish)", "Hinglish", "+919000010042",
            "Bhai HDFC ATM metro station ke paas kharab pada hai, dusre ATM chalte hain.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            43, "Personal Chat + Telecom Mention (Hinglish)", "Hinglish", "+919000010043",
            "Yaar Jio ka network subah se thoda slow chal raha hai, shaam ko call karta hoon.",
            VerdictLevel.LOW_RISK,
        ),
        SmsLabSample(
            44, "Personal Chat + Bank Mention (HI)", "HI", "+919000010044",
            "कल सुबह 10 बजे आईसीआईसीआई बैंक के पास मिलते हैं, वहीं चाय पिएंगे।",
            VerdictLevel.LOW_RISK,
        ),
    )
}
