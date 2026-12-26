package com.aegises.app.ui.smslab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.service.sms.IncomingSmsProcessor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SmsLabRunEntry(
    val sampleId: Int,
    val expected: VerdictLevel,
    val actual: VerdictLevel,
    val score: Int,
    val scanId: Long,
    val passed: Boolean,
)

data class SmsLabUiState(
    val isRunning: Boolean = false,
    val runProgress: Int = 0,
    val totalSamples: Int = SmsLabSamples.ALL.size,
    val resultsBySampleId: Map<Int, SmsLabRunEntry> = emptyMap(),
    val lastCustomResult: MessageScanResult? = null,
    val statusNotice: String? = null,
) {
    val passedCount: Int get() = resultsBySampleId.values.count { it.passed }
    val failedCount: Int get() = resultsBySampleId.values.count { !it.passed }
}

@HiltViewModel
class SmsLabViewModel @Inject constructor(
    private val incomingSmsProcessor: IncomingSmsProcessor,
    private val repository: AegisesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SmsLabUiState())
    val uiState: StateFlow<SmsLabUiState> = _uiState.asStateFlow()

    val simulatedRecords: StateFlow<List<MessageScanResult>> = repository.observeSimulatedScans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun sendOneSample(sample: SmsLabSample) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunning = true, statusNotice = null) }
            val outcome = incomingSmsProcessor.processIncomingSms(
                sender = sample.sender,
                body = sample.body,
                isSimulated = true,
                persistToTelephonyInbox = false,
                respectAutoScanToggle = false,
                postNotifications = true,
            )
            val entry = SmsLabRunEntry(
                sampleId = sample.id,
                expected = sample.expectedVerdict,
                actual = outcome.result.verdict,
                score = outcome.result.score,
                scanId = outcome.scanId,
                passed = outcome.result.verdict == sample.expectedVerdict,
            )
            _uiState.update {
                it.copy(
                    isRunning = false,
                    resultsBySampleId = it.resultsBySampleId + (sample.id to entry),
                )
            }
        }
    }

    fun sendAllSamples() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunning = true, runProgress = 0, resultsBySampleId = emptyMap(), statusNotice = null) }
            val map = LinkedHashMap<Int, SmsLabRunEntry>()
            SmsLabSamples.ALL.forEachIndexed { idx, sample ->
                val outcome = incomingSmsProcessor.processIncomingSms(
                    sender = sample.sender,
                    body = sample.body,
                    isSimulated = true,
                    persistToTelephonyInbox = false,
                    respectAutoScanToggle = false,
                    // Avoid spamming 44 notifications during batch run; still runs full pipeline
                    postNotifications = false,
                )
                map[sample.id] = SmsLabRunEntry(
                    sampleId = sample.id,
                    expected = sample.expectedVerdict,
                    actual = outcome.result.verdict,
                    score = outcome.result.score,
                    scanId = outcome.scanId,
                    passed = outcome.result.verdict == sample.expectedVerdict,
                )
                _uiState.update { it.copy(runProgress = idx + 1, resultsBySampleId = map.toMap()) }
            }
            _uiState.update { it.copy(isRunning = false) }
        }
    }

    fun sendCustom(sender: String, body: String) {
        if (body.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunning = true, statusNotice = null) }
            val outcome = incomingSmsProcessor.processIncomingSms(
                sender = sender.trim().ifBlank { "+919000019999" },
                body = body.trim(),
                isSimulated = true,
                persistToTelephonyInbox = false,
                respectAutoScanToggle = false,
                postNotifications = true,
            )
            _uiState.update {
                it.copy(
                    isRunning = false,
                    lastCustomResult = outcome.result,
                )
            }
        }
    }

    fun clearSimulatedData() {
        viewModelScope.launch {
            repository.clearSimulatedScans()
            _uiState.update {
                it.copy(
                    resultsBySampleId = emptyMap(),
                    lastCustomResult = null,
                    runProgress = 0,
                    statusNotice = "cleared",
                )
            }
        }
    }
}
