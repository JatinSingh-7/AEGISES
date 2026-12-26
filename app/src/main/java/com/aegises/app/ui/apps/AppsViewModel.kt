package com.aegises.app.ui.apps

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aegises.app.core.util.ConnectivityObserver
import com.aegises.app.data.local.ContactedDomainEntity
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.AppScannerEngine
import com.aegises.app.domain.engine.SafeApkAnalyzer
import com.aegises.app.domain.model.ApkScanReport
import com.aegises.app.domain.model.AppAuditReport
import com.aegises.app.domain.model.BehaviourSignal
import com.aegises.app.domain.model.PermissionChangeEvent
import com.aegises.app.service.advanced.AegisesLocalVpnService
import com.aegises.app.service.advanced.BehaviourCollector
import com.aegises.app.service.advanced.ShizukuBridge
import com.aegises.app.service.advanced.ShizukuStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class AppFilter(val label: String) {
    ALL("All"),
    HIGH_RISK("Needs review"),
    SIDELOADED("Sideloaded"),
    UNUSUAL_PERMS("Unusual permissions"),
}

data class AppsUiState(
    val isScanning: Boolean = false,
    val includeSystemApps: Boolean = false,
    val selectedFilter: AppFilter = AppFilter.ALL,
    val apps: List<AppAuditReport> = emptyList(),
    val selectedApp: AppAuditReport? = null,
    val isScanningApk: Boolean = false,
    val apkReport: ApkScanReport? = null,
    val isCheckingBehaviour: Boolean = false,
    val hasUsageStatsAccess: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class AppsViewModel @Inject constructor(
    private val appScanner: AppScannerEngine,
    private val apkAnalyzer: SafeApkAnalyzer,
    private val repository: AegisesRepository,
    private val behaviourCollector: BehaviourCollector,
    val shizukuBridge: ShizukuBridge,
    connectivityObserver: ConnectivityObserver,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppsUiState())
    val uiState: StateFlow<AppsUiState> = _uiState.asStateFlow()

    val isOnline: StateFlow<Boolean> = connectivityObserver.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val permissionHistory: StateFlow<List<PermissionChangeEvent>> = repository.observePermissionChanges()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val behaviourSignals: StateFlow<List<BehaviourSignal>> = repository.observeBehaviourSignals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val contactedDomains: StateFlow<List<ContactedDomainEntity>> = repository.observeContactedDomains()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shizukuStatus: StateFlow<ShizukuStatus> = shizukuBridge.statusFlow
    val vpnRunning: StateFlow<Boolean> = AegisesLocalVpnService.isRunningFlow

    init {
        scanInstalledApps(includeSystem = false)
    }

    fun scanInstalledApps(includeSystem: Boolean = _uiState.value.includeSystemApps) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    includeSystemApps = includeSystem,
                    hasUsageStatsAccess = behaviourCollector.hasUsageStatsPermission(),
                    error = null,
                )
            }
            runCatching {
                val reports = withContext(Dispatchers.IO) {
                    appScanner.scanAllInstalledApps(includeSystemApps = includeSystem)
                }
                repository.saveAppAuditsAndTrackChanges(reports)
                reports
            }.onSuccess { reports ->
                _uiState.update { it.copy(isScanning = false, apps = reports) }
            }.onFailure { err ->
                _uiState.update { it.copy(isScanning = false, error = "App scan failed: ${err.message}") }
            }
        }
    }

    fun setFilter(filter: AppFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun loadAppDetail(packageName: String) {
        viewModelScope.launch {
            val detail = withContext(Dispatchers.IO) {
                appScanner.scanSinglePackage(packageName)
            } ?: _uiState.value.apps.firstOrNull { it.packageName == packageName }
            _uiState.update { it.copy(selectedApp = detail) }
        }
    }

    fun scanApkUri(uri: Uri, displayName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningApk = true, error = null) }
            runCatching {
                withContext(Dispatchers.IO) { apkAnalyzer.analyzeUri(uri, displayName) }
            }.onSuccess { report ->
                _uiState.update { it.copy(isScanningApk = false, apkReport = report) }
            }.onFailure { err ->
                _uiState.update { it.copy(isScanningApk = false, error = "APK scan failed safely: ${err.message}") }
            }
        }
    }

    fun runBehaviourScanNow() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingBehaviour = true,
                    hasUsageStatsAccess = behaviourCollector.hasUsageStatsPermission(),
                    error = null,
                )
            }
            shizukuBridge.refreshStatus()
            runCatching {
                behaviourCollector.runFullBehaviourCheck(includeShizuku = shizukuBridge.refreshStatus() == ShizukuStatus.READY)
            }.onFailure { err ->
                _uiState.update { it.copy(error = "Behaviour scan error: ${err.message}") }
            }
            _uiState.update { it.copy(isCheckingBehaviour = false) }
        }
    }
}
