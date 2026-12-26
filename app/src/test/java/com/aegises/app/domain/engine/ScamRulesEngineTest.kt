package com.aegises.app.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScamRulesEngineTest {

    private val engine = ScamRulesEngine()

    @Test
    fun detectsEnglishOtpAndKycScams() {
        val otp = engine.evaluate("Urgent! Please share your OTP and UPI PIN immediately to avoid account block.")
        assertTrue(otp.hasStrongScamEvidence)
        assertTrue(otp.detectedCategories.contains("OTP_HARVEST"))
        assertTrue(otp.totalScore >= 50)

        val kyc = engine.evaluate("Your SBI YONO KYC has expired. Account will be suspended within 24 hours. Update PAN now.")
        assertTrue(kyc.hasStrongScamEvidence)
        assertTrue(kyc.detectedCategories.contains("BANK_KYC"))
    }

    @Test
    fun detectsHindiDevanagariScamPatterns() {
        val hindiKyc = engine.evaluate("आपका बैंक खाता केवाईसी अपडेट न होने पर आज ही बंद हो जाएगा। कृपया अपना ओटीपी भेजें।")
        assertTrue(hindiKyc.isDevanagari)
        assertTrue(hindiKyc.hasStrongScamEvidence)
        assertTrue(hindiKyc.detectedCategories.contains("BANK_KYC"))
        assertTrue(hindiKyc.detectedCategories.contains("OTP_HARVEST"))

        val hindiElectricity = engine.evaluate("आपकी बिजली आज रात काट दिया जाएगा, बिल अपडेट करने के लिए तुरंत कॉल करें।")
        assertTrue(hindiElectricity.isDevanagari)
        assertTrue(hindiElectricity.hasStrongScamEvidence)
    }

    @Test
    fun detectsHinglishScamPatterns() {
        val hinglish = engine.evaluate("Aapka bank khata band ho jayega, turant KYC update karo varna block hoga.")
        assertTrue(hinglish.isHinglish)
        assertTrue(hinglish.hasStrongScamEvidence)
        assertTrue(hinglish.detectedCategories.contains("BANK_KYC"))

        val fakeRefund = engine.evaluate("Galti se paise bhej diye hain, kripya wapas refund kar dijiye.")
        assertTrue(fakeRefund.detectedCategories.contains("FAKE_PAYMENT"))
    }

    @Test
    fun detectsUpiQrDigitalArrestApkLotteryJobLoanInvestment() {
        assertTrue(engine.evaluate("Scan this QR code and enter UPI PIN to receive cashback refund.").detectedCategories.contains("UPI_FRAUD"))
        assertTrue(engine.evaluate("CBI digital arrest warrant issued in narcotics parcel seized by customs.").hasStrongScamEvidence)
        assertTrue(engine.evaluate("Download eChallan_update.apk or install AnyDesk to resolve fine.").hasStrongScamEvidence)
        assertTrue(engine.evaluate("Congratulations! You won 25 lakh in KBC lottery lucky draw, pay processing fee.").hasStrongScamEvidence)
        assertTrue(engine.evaluate("Part-time job work from home earn Rs 5000 daily by liking YouTube videos on Telegram.").detectedCategories.contains("JOB_SCAM"))
        assertTrue(engine.evaluate("Instant loan approved in 5 min no CIBIL zero document click now.").detectedCategories.contains("LOAN_SCAM"))
        assertTrue(engine.evaluate("Join our VIP trading group for guaranteed profit and double your money.").detectedCategories.contains("INVESTMENT_SCAM"))
    }

    @Test
    fun keepsBenignMessagesAtZeroScore() {
        val benignEn = engine.evaluate("Your order #4821 has been delivered at the reception desk. Thank you for shopping.")
        assertEquals(0, benignEn.totalScore)
        assertFalse(benignEn.hasStrongScamEvidence)

        val benignHi = engine.evaluate("नमस्ते, कल सुबह 10 बजे मीटिंग है। कृपया समय पर आ जाएं।")
        assertEquals(0, benignHi.totalScore)
        assertFalse(benignHi.hasStrongScamEvidence)
    }
}
