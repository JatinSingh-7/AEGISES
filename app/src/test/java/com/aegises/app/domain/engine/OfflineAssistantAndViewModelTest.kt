package com.aegises.app.domain.engine

import com.aegises.app.core.util.ConnectivityObserver
import com.aegises.app.data.local.AegisesDatabase
import com.aegises.app.data.local.ScanRecordEntity
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.ui.history.HistoryFilter
import com.aegises.app.ui.history.HistoryViewModel
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineAssistantAndViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun offlineAssistantMatchesUpiHindiAndDigitalArrestAndLabelsRuleBased() {
        val assistant = OfflineAssistantEngine()

        val upi = assistant.answer("Someone asked me to enter UPI PIN to get cashback refund")
        assertEquals("upi_fraud", upi.topicId)
        assertTrue(upi.isRuleBasedNotice.contains("Rule-based"))

        val hindi = assistant.answer("पुलिस ने डिजिटल अरेस्ट का कॉल किया")
        assertEquals("digital_arrest", hindi.topicId)

        val fallback = assistant.answer("completely unrelated random question xyz")
        assertEquals("general_safety", fallback.topicId)
    }

    @Test
    fun historyViewModelFiltersScansCorrectlyAndHandlesOfflineState() = runTest {
        val scans = listOf(
            com.aegises.app.domain.model.MessageScanResult(
                id = 1,
                source = ScanSource.SMS_INCOMING,
                sender = "+919876543210",
                contentPreview = "SBI KYC blocked",
                score = 90,
                verdict = VerdictLevel.LIKELY_SCAM,
                reasons = emptyList(),
            ),
            com.aegises.app.domain.model.MessageScanResult(
                id = 2,
                source = ScanSource.MANUAL_TEXT,
                sender = "Friend",
                contentPreview = "See you at 5pm",
                score = 0,
                verdict = VerdictLevel.LOW_RISK,
                reasons = emptyList(),
            ),
        )
        val repo = mockk<AegisesRepository>(relaxed = true)
        every { repo.observeAllScans() } returns MutableStateFlow(scans)
        val connectivity = mockk<ConnectivityObserver>()
        every { connectivity.isOnlineFlow } returns flowOf(false)

        val vm = HistoryViewModel(repo, FraudIntelligenceEngine(), connectivity)
        advanceUntilIdle()

        assertEquals(false, vm.isOnline.first { !it })

        vm.setFilter(HistoryFilter.LIKELY_SCAM)
        advanceUntilIdle()
        val filteredState = vm.uiState.first { it.filter == HistoryFilter.LIKELY_SCAM && it.totalCount == 2 }
        assertEquals(1, filteredState.items.size)
        assertEquals(VerdictLevel.LIKELY_SCAM, filteredState.items.first().verdict)
    }
}
