package com.aegises.app.ui.messages

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aegises.app.core.util.ConnectivityObserver
import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.HybridDetectionEngine
import com.aegises.app.domain.engine.LinkAnalyzer
import com.aegises.app.domain.model.LinkAnalysis
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.SmsMessageItem
import com.aegises.app.domain.model.SmsThreadSummary
import com.aegises.app.service.ocr.ScreenshotOcrEngine
import com.aegises.app.service.sms.IncomingSmsProcessor
import com.aegises.app.service.sms.SmsManagerHelper
import com.aegises.app.service.sms.SmsProtectionStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MessagesUiState(
    val isLoadingThreads: Boolean = false,
    val threads: List<SmsThreadSummary> = emptyList(),
    val isDefaultSmsApp: Boolean = false,
    val hasSmsPermission: Boolean = false,
    val protectionStatus: SmsProtectionStatus? = null,
    val activeThreadMessages: List<SmsMessageItem> = emptyList(),
    val isSendingSms: Boolean = false,
    val smsStatusMessage: String? = null,
    val isScanning: Boolean = false,
    val ocrText: String = "",
    val isRunningOcr: Boolean = false,
    val ocrError: String? = null,
    val linkResult: LinkAnalysis? = null,
    val isCheckingLink: Boolean = false,
    val selectedScanResult: MessageScanResult? = null,
    val error: String? = null,
)

@HiltViewModel
class MessagesViewModel @Inject constructor(
    private val repository: AegisesRepository,
    private val detectionEngine: HybridDetectionEngine,
    private val linkAnalyzer: LinkAnalyzer,
    private val ocrEngine: ScreenshotOcrEngine,
    val smsHelper: SmsManagerHelper,
    private val incomingSmsProcessor: IncomingSmsProcessor,
    private val settingsDataStore: SettingsDataStore,
    connectivityObserver: ConnectivityObserver,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MessagesUiState())
    val uiState: StateFlow<MessagesUiState> = _uiState.asStateFlow()

    val isOnline: StateFlow<Boolean> = connectivityObserver.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val liveLinkOptIn: StateFlow<Boolean> = settingsDataStore.settingsFlow
        .let { flow ->
            MutableStateFlow(false).also { state ->
                viewModelScope.launch { flow.collect { state.value = it.liveLinkCheckEnabled } }
            }
        }

    init {
        refreshInbox()
        viewModelScope.launch {
            incomingSmsProcessor.smsProcessedEvents.collect {
                refreshInbox()
            }
        }
    }

    fun refreshInbox() {
        viewModelScope.launch {
            val settings = settingsDataStore.settingsFlow.first()
            val status = smsHelper.evaluateProtectionStatus(settings.smsAutoScanEnabled)
            val isDefault = status.isDefaultSmsApp
            val hasPerm = status.hasReadSmsPermission
            _uiState.update {
                it.copy(
                    isLoadingThreads = hasPerm,
                    isDefaultSmsApp = isDefault,
                    hasSmsPermission = hasPerm,
                    protectionStatus = status,
                    error = null,
                )
            }
            if (!hasPerm) return@launch

            // Real scans only so simulated SMS Lab entries never contaminate real SMS inbox badges
            val recentScans = repository.observeRealScans().first()
            val verdictMap = recentScans
                .filter { !it.sender.isNullOrBlank() }
                .groupBy { it.sender!!.trim().lowercase() }
                .mapValues { (_, list) ->
                    val top = list.maxBy { it.timestampMs }
                    top.verdict to top.score
                }
            val threads = smsHelper.loadConversations(verdictMap)
            _uiState.update { it.copy(isLoadingThreads = false, threads = threads) }
        }
    }

    fun loadThread(threadId: Long) {
        viewModelScope.launch {
            val msgs = smsHelper.loadMessagesForThread(threadId)
            _uiState.update { it.copy(activeThreadMessages = msgs) }
        }
    }

    fun sendSms(recipient: String, body: String, refreshThreadId: Long? = null, onSent: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingSms = true, smsStatusMessage = null, error = null) }
            val result = smsHelper.sendSms(recipient, body)
            if (result.isSuccess) {
                _uiState.update { it.copy(isSendingSms = false, smsStatusMessage = "Message sent to $recipient") }
                refreshInbox()
                if (refreshThreadId != null) loadThread(refreshThreadId)
                onSent()
            } else {
                _uiState.update {
                    it.copy(
                        isSendingSms = false,
                        error = result.exceptionOrNull()?.message ?: "Could not send SMS.",
                    )
                }
            }
        }
    }

    fun scanManualMessage(
        text: String,
        sender: String?,
        source: ScanSource = ScanSource.MANUAL_TEXT,
        onComplete: (Long) -> Unit,
    ) {
        if (text.isBlank()) {
            _uiState.update { it.copy(error = "Enter or paste a message to scan.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, error = null) }
            try {
                val settings = settingsDataStore.settingsFlow.first()
                val trusted = repository.isSenderTrusted(sender)
                val result = detectionEngine.analyzeMessage(
                    text = text,
                    sender = sender?.ifBlank { null },
                    source = source,
                    isSenderUserTrusted = trusted,
                    allowNetworkLinkCheck = settings.liveLinkCheckEnabled && isOnline.value,
                )
                val id = repository.saveScanResult(result)
                val saved = result.copy(id = id)
                _uiState.update { it.copy(isScanning = false, selectedScanResult = saved) }
                onComplete(id)
            } catch (e: Exception) {
                _uiState.update { it.copy(isScanning = false, error = "Scan failed: ${e.message ?: "unexpected error"}") }
            }
        }
    }

    fun runScreenshotOcr(imageUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningOcr = true, ocrError = null) }
            runCatching { ocrEngine.extractText(imageUri) }
                .onSuccess { res ->
                    if (res.combinedText.isBlank()) {
                        _uiState.update {
                            it.copy(
                                isRunningOcr = false,
                                ocrText = "",
                                ocrError = "No readable Latin or Devanagari text was detected in this image. You can type or paste the text below.",
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isRunningOcr = false, ocrText = res.combinedText, ocrError = null) }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isRunningOcr = false,
                            ocrError = "Could not read image (${err.message ?: "unsupported format"}). Try another screenshot.",
                        )
                    }
                }
        }
    }

    fun updateOcrText(newText: String) {
        _uiState.update { it.copy(ocrText = newText) }
    }

    fun checkLink(rawUrl: String, enableNetworkForThisCheck: Boolean) {
        if (rawUrl.isBlank()) {
            _uiState.update { it.copy(error = "Enter a link or domain to inspect.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingLink = true, error = null) }
            runCatching {
                val analysis = linkAnalyzer.analyzeWithOptionalNetwork(
                    rawUrl = rawUrl.trim(),
                    allowNetwork = enableNetworkForThisCheck && isOnline.value,
                )
                // Also record in scan history
                val msgRes = detectionEngine.analyzeMessage(
                    text = rawUrl.trim(),
                    sender = null,
                    source = ScanSource.LINK_CHECK,
                    allowNetworkLinkCheck = enableNetworkForThisCheck && isOnline.value,
                )
                repository.saveScanResult(msgRes)
                analysis
            }.onSuccess { analysis ->
                _uiState.update { it.copy(isCheckingLink = false, linkResult = analysis) }
            }.onFailure { err ->
                _uiState.update { it.copy(isCheckingLink = false, error = "Link check failed: ${err.message}") }
            }
        }
    }

    fun loadScanResult(scanId: Long) {
        viewModelScope.launch {
            val current = _uiState.value.selectedScanResult
            if (current != null && current.id == scanId) return@launch
            val loaded = repository.getScanById(scanId)
            _uiState.update { it.copy(selectedScanResult = loaded) }
        }
    }

    fun submitFeedback(scanId: Long, feedback: String) {
        viewModelScope.launch {
            repository.setFeedback(scanId, feedback)
            _uiState.update { state ->
                val cur = state.selectedScanResult
                if (cur != null && cur.id == scanId) {
                    state.copy(selectedScanResult = cur.copy(userFeedback = feedback))
                } else state
            }
        }
    }

    fun trustSender(sender: String) {
        viewModelScope.launch {
            repository.addTrustedSender(sender)
            _uiState.update { it.copy(smsStatusMessage = "Added '$sender' to local Trusted Senders.") }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(smsStatusMessage = null, error = null) }
    }

    fun enableAutoScan() {
        viewModelScope.launch {
            settingsDataStore.setSmsAutoScanEnabled(true)
            refreshInbox()
        }
    }
}
