package com.aegises.app.domain.engine

import com.aegises.app.domain.model.TraiSuffix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndianSenderHeaderParserTest {

    private val parser = IndianSenderHeaderParser()

    @Test
    fun parsesTraiServiceSuffixForKnownBank() {
        val res = parser.parse("VM-HDFCBK-S", "Your account statement is ready.")
        assertTrue(res.isTraiHeader)
        assertEquals("HDFCBK", res.headerEntity)
        assertEquals(TraiSuffix.SERVICE, res.suffix)
        assertEquals("HDFC Bank", res.matchedOrganisation)
        assertEquals("Bank", res.organisationCategory)
        assertNull(res.impersonationWarning)
    }

    @Test
    fun parsesTraiTransactionalAndGovernmentSuffixes() {
        val txn = parser.parse("AD-SBIINB-T", "Rs 500 debited via UPI.")
        assertEquals(TraiSuffix.TRANSACTIONAL, txn.suffix)
        assertEquals("State Bank of India (SBI)", txn.matchedOrganisation)

        val gov = parser.parse("JK-UIDAI-G", "Your Aadhaar update request was received.")
        assertEquals(TraiSuffix.GOVERNMENT, gov.suffix)
        assertEquals("UIDAI (Aadhaar)", gov.matchedOrganisation)
        assertNull(gov.impersonationWarning)
    }

    @Test
    fun flagsPromotionalSuffixSendingUrgentKycAlert() {
        val res = parser.parse("VM-XYZMKT-P", "Urgent KYC blocked today! Click link immediately.")
        assertEquals(TraiSuffix.PROMOTIONAL, res.suffix)
        assertNotNull(res.impersonationWarning)
        assertTrue(res.impersonationWarning!!.contains("-P"))
    }

    @Test
    fun flagsPersonalIndianMobileNumberImpersonatingBankOrGov() {
        val bankFake = parser.parse("+919876543210", "Dear SBI customer your YONO account will be blocked. Update KYC now.")
        assertFalse(bankFake.isTraiHeader)
        assertTrue(bankFake.isPersonalMobileNumber)
        assertNotNull(bankFake.impersonationWarning)
        assertTrue(bankFake.impersonationWarning!!.contains("SBI"))

        val govFake = parser.parse("9811223344", "Income Tax PAN card suspended. Verify today.")
        assertTrue(govFake.isPersonalMobileNumber)
        assertNotNull(govFake.impersonationWarning)
    }

    @Test
    fun allowsNormalPersonalNumberWithoutImpersonationClaim() {
        val benign = parser.parse("+919876543210", "Hey, are we still meeting at 6 pm for dinner?")
        assertTrue(benign.isPersonalMobileNumber)
        assertNull(benign.impersonationWarning)
    }
}
