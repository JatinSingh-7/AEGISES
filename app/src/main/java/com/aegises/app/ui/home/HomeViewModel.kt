package com.aegises.app.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aegises.app.core.util.ConnectivityObserver
import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.local.UserSettings
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.engine.FraudIntelligenceEngine
import com.aegises.app.domain.model.AppAuditReport
import com.aegises.app.domain.model.FraudCluster
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.service.notification.AegisesNotificationListener
import com.aegises.app.service.sms.SmsManagerHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class SecurityStatusLevel { PROTECTED, ATTENTION, CRITICAL }

enum class HomeStatusMode {
    ACTIVE_SCAMS,
    RISKY_APPS,
    MANUAL_ONLY,
    PROTECTED,
}

enum class HomeActionType {
    REVIEW_SCAM,
    REVIEW_APP,
    FIRST_APP_AUDIT,
    ENABLE_AUTO_ALERTS,
    CHECK_NOW,
}

data class HomeUiState(
    val isLoading: Boolean = true,
    val isOnline: Boolean = true,
    val statusLevel: SecurityStatusLevel = SecurityStatusLevel.PROTECTED,
    val statusMode: HomeStatusMode = HomeStatusMode.PROTECTED,
    val activeScamsCount: Int = 0,
    val riskyAppsCount: Int = 0,
    val actionType: HomeActionType = HomeActionType.CHECK_NOW,
    val actionRoute: String = "manual_scan",
    val actionDetailText: String? = null,
    val actionAppName: String? = null,
    val recentAlerts: List<MessageScanResult> = emptyList(),
    val fraudClusters: List<FraudCluster> = emptyList(),
    val isDefaultSmsApp: Boolean = false,
    val hasSmsPermission: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val advancedModeEnabled: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    repository: AegisesRepository,
    settingsDataStore: SettingsDataStore,
    connectivityObserver: ConnectivityObserver,
    private val smsHelper: SmsManagerHelper,
    private val fraudIntelligence: FraudIntelligenceEngine,
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeRealScans(),
        repository.observeAppAudits(),
        repository.observeContactedDomains(),
        connectivityObserver.isOnlineFlow,
        settingsDataStore.settingsFlow,
        refreshTick,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val scans = arr[0] as List<MessageScanResult>
        @Suppress("UNCHECKED_CAST")
        val apps = arr[1] as List<AppAuditReport>
        @Suppress("UNCHECKED_CAST")
        val domains = arr[2] as List<com.aegises.app.data.local.ContactedDomainEntity>
        val online = arr[3] as Boolean
        val settings = arr[4] as UserSettings

        val isDefaultSms = smsHelper.isDefaultSmsApp()
        val hasSms = smsHelper.hasReceiveSmsPermission()
        val hasNotif = AegisesNotificationListener.isNotificationAccessGranted(context)

        val suspiciousDomains = domains.filter { it.isSuspicious }.map { it.domain }
        val clusters = fraudIntelligence.buildClusters(scans, apps, suspiciousDomains)
        val recentAlerts = scans.filter { it.verdict.severityRank >= VerdictLevel.SPAM.severityRank }.take(5)
            .ifEmpty { scans.take(5) }
        val activeScams = scans.filter {
            it.verdict == VerdictLevel.LIKELY_SCAM && it.userFeedback != "SAFE"
        }
        val riskyApps = apps.filter { it.verdict.severityRank >= VerdictLevel.SUSPICIOUS.severityRank }

        val (level, mode) = when {
            activeScams.isNotEmpty() -> SecurityStatusLevel.CRITICAL to HomeStatusMode.ACTIVE_SCAMS
            riskyApps.isNotEmpty() -> SecurityStatusLevel.ATTENTION to HomeStatusMode.RISKY_APPS
            !hasSms && !hasNotif -> SecurityStatusLevel.ATTENTION to HomeStatusMode.MANUAL_ONLY
            else -> SecurityStatusLevel.PROTECTED to HomeStatusMode.PROTECTED
        }

        val actionType: HomeActionType
        val actionRoute: String
        var actionDetail: String? = null
        var actionAppName: String? = null

        when {
            activeScams.isNotEmpty() -> {
                actionType = HomeActionType.REVIEW_SCAM
                actionRoute = "scan_result/${activeScams.first().id}"
                actionDetail = activeScams.first().reasons.firstOrNull()?.title
            }
            riskyApps.isNotEmpty() -> {
                actionType = HomeActionType.REVIEW_APP
                actionRoute = "apps"
                actionAppName = riskyApps.first().appName
                actionDetail = riskyApps.first().reasons.firstOrNull()?.title
            }
            apps.isEmpty() -> {
                actionType = HomeActionType.FIRST_APP_AUDIT
                actionRoute = "apps"
            }
            !hasSms && !hasNotif -> {
                actionType = HomeActionType.ENABLE_AUTO_ALERTS
                actionRoute = "settings"
            }
            else -> {
                actionType = HomeActionType.CHECK_NOW
                actionRoute = "manual_scan"
            }
        }

        HomeUiState(
            isLoading = false,
            isOnline = online,
            statusLevel = level,
            statusMode = mode,
            activeScamsCount = activeScams.size,
            riskyAppsCount = riskyApps.size,
            actionType = actionType,
            actionRoute = actionRoute,
            actionDetailText = actionDetail,
            actionAppName = actionAppName,
            recentAlerts = recentAlerts,
            fraudClusters = clusters,
            isDefaultSmsApp = isDefaultSms,
            hasSmsPermission = hasSms,
            hasNotificationAccess = hasNotif,
            advancedModeEnabled = settings.advancedModeEnabled,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun refreshPermissionStatus() {
        refreshTick.value += 1
    }
}
