package com.aegises.app.ui.settings

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aegises.app.core.designsystem.AppThemeMode
import com.aegises.app.core.util.ConnectivityObserver
import com.aegises.app.core.util.LocaleHelper
import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.local.TrustedSenderEntity
import com.aegises.app.data.local.UserSettings
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.service.advanced.AegisesLocalVpnService
import com.aegises.app.service.advanced.ShizukuBridge
import com.aegises.app.service.advanced.ShizukuStatus
import com.aegises.app.service.sms.SmsManagerHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val repository: AegisesRepository,
    val smsHelper: SmsManagerHelper,
    val shizukuBridge: ShizukuBridge,
    connectivityObserver: ConnectivityObserver,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val trustedSenders: StateFlow<List<TrustedSenderEntity>> = repository.observeTrustedSenders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shizukuStatus: StateFlow<ShizukuStatus> = shizukuBridge.statusFlow
    val vpnRunning: StateFlow<Boolean> = AegisesLocalVpnService.isRunningFlow
    val isOnline: StateFlow<Boolean> = connectivityObserver.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsDataStore.setThemeMode(mode) }
    }

    fun setLanguage(lang: String) {
        viewModelScope.launch {
            settingsDataStore.setLanguage(lang)
            LocaleHelper.applyLanguage(lang)
        }
    }

    fun setLiveLinkCheck(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLiveLinkCheckEnabled(enabled) }
    }

    fun setRuleUpdates(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setRuleUpdatesEnabled(enabled)
            if (enabled) settingsDataStore.setLastRuleSyncMs(System.currentTimeMillis())
        }
    }

    fun setSmsAutoScan(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setSmsAutoScanEnabled(enabled) }
    }

    fun setMonitoredApp(packageName: String, enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setMonitoredApp(packageName, enabled) }
    }

    fun setAdvancedMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAdvancedModeEnabled(enabled)
            if (!enabled) {
                stopLocalVpn()
            }
        }
    }

    fun startLocalVpn() {
        val intent = Intent(context, AegisesLocalVpnService::class.java).apply {
            action = AegisesLocalVpnService.ACTION_START
        }
        context.startForegroundService(intent)
        viewModelScope.launch { settingsDataStore.setLocalVpnEnabled(true) }
    }

    fun stopLocalVpn() {
        val intent = Intent(context, AegisesLocalVpnService::class.java).apply {
            action = AegisesLocalVpnService.ACTION_STOP
        }
        context.startService(intent)
        viewModelScope.launch { settingsDataStore.setLocalVpnEnabled(false) }
    }

    fun removeTrustedSender(normalized: String) {
        viewModelScope.launch { repository.removeTrustedSender(normalized) }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            stopLocalVpn()
            repository.deleteAllUserData()
            _statusBanner.value = "All AEGISES history, trusted senders, app snapshots, and settings were deleted."
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
