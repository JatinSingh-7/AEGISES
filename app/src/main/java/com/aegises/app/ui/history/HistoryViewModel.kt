package com.aegises.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aegises.app.core.util.ConnectivityObserver
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.FraudIntelligenceEngine
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.domain.model.WeeklyReportSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HistoryFilter(val label: String) {
    ALL("All"),
    LIKELY_SCAM("Likely scam"),
    SUSPICIOUS("Suspicious"),
    SPAM("Spam"),
    LOW_RISK("Low risk"),
    SIMULATED("Simulated"),
}

data class HistoryUiState(
    val filter: HistoryFilter = HistoryFilter.ALL,
    val items: List<MessageScanResult> = emptyList(),
    val totalCount: Int = 0,
    val simulatedCount: Int = 0,
    val weeklyReport: WeeklyReportSummary? = null,
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: AegisesRepository,
    private val fraudIntelligence: FraudIntelligenceEngine,
    connectivityObserver: ConnectivityObserver,
) : ViewModel() {

    private val _filter = MutableStateFlow(HistoryFilter.ALL)
    private val _weeklyReport = MutableStateFlow<WeeklyReportSummary?>(null)

    val isOnline: StateFlow<Boolean> = connectivityObserver.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.observeAllScans(),
        _filter,
        _weeklyReport,
    ) { all, filter, weekly ->
        val filtered = when (filter) {
            HistoryFilter.ALL -> all
            HistoryFilter.LIKELY_SCAM -> all.filter { it.verdict == VerdictLevel.LIKELY_SCAM }
            HistoryFilter.SUSPICIOUS -> all.filter { it.verdict == VerdictLevel.SUSPICIOUS }
            HistoryFilter.SPAM -> all.filter { it.verdict == VerdictLevel.SPAM }
            HistoryFilter.LOW_RISK -> all.filter { it.verdict == VerdictLevel.LOW_RISK }
            HistoryFilter.SIMULATED -> all.filter { it.isSimulated }
        }
        HistoryUiState(
            filter = filter,
            items = filtered,
            totalCount = all.size,
            simulatedCount = all.count { it.isSimulated },
            weeklyReport = weekly,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun setFilter(filter: HistoryFilter) {
        _filter.value = filter
    }

    fun deleteScan(id: Long) {
        viewModelScope.launch { repository.deleteScan(id) }
    }

    fun clearSimulatedHistory() {
        viewModelScope.launch { repository.clearSimulatedScans() }
    }

    fun clearAllHistory() {
        viewModelScope.launch { repository.clearScanHistory() }
    }

    fun loadWeeklyReport() {
        viewModelScope.launch {
            val scans = repository.observeRealScans().first()
            val apps = repository.observeAppAudits().first()
            val clusters = fraudIntelligence.buildClusters(scans, apps)
            _weeklyReport.value = repository.buildWeeklyReport(clusters.size)
        }
    }
}
