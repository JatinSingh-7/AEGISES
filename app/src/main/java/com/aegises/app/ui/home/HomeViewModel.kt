package com.aegises.app.ui.home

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
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class SecurityStatusLevel { PROTECTED, ATTENTION, CRITICAL }

data class RecommendedAction(
    val title: String,
    val description: String,
    val buttonLabel: String,
    val route: String,
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val isOnline: Boolean = true,
    val statusLevel: SecurityStatusLevel = SecurityStatusLevel.PROTECTED,
    val statusHeadline: String = "On-device protection active",
    val statusSubtitle: String = "All scans stay on your phone. No accounts or uploads.",
    val nextAction: RecommendedAction = RecommendedAction(
        title = "Scan a suspicious message or link",
        description = "Paste an SMS, WhatsApp text, or screenshot to check for Indian KYC, UPI, or phishing scams.",
        buttonLabel = "Paste message",
        route = "manual_scan",
    ),
    val recentAlerts: List<MessageScanResult> = emptyList(),
    val fraudClusters: List<FraudCluster> = emptyList(),
    val isDefaultSmsApp: Boolean = false,
    val hasSmsPermission: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val riskyAppsCount: Int = 0,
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
        repository.observeAllScans(),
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
        val hasSms = smsHelper.hasReadSmsPermission()
        val hasNotif = AegisesNotificationListener.isNotificationAccessGranted(context)

        val suspiciousDomains = domains.filter { it.isSuspicious }.map { it.domain }
        val clusters = fraudIntelligence.buildClusters(scans, apps, suspiciousDomains)
        val recentAlerts = scans.filter { it.verdict.severityRank >= VerdictLevel.SPAM.severityRank }.take(5)
            .ifEmpty { scans.take(5) }
        val activeScams = scans.filter {
            it.verdict == VerdictLevel.LIKELY_SCAM && it.userFeedback != "SAFE"
        }
        val riskyApps = apps.filter { it.verdict.severityRank >= VerdictLevel.SUSPICIOUS.severityRank }

        val (level, headline, subtitle) = when {
            activeScams.isNotEmpty() -> Triple(
                SecurityStatusLevel.CRITICAL,
                "${activeScams.size} high-risk scam alert${if (activeScams.size > 1) "s" else ""}",
                "Review the flagged message or link below. Never share OTPs or UPI PINs.",
            )
            riskyApps.isNotEmpty() -> Triple(
                SecurityStatusLevel.ATTENTION,
                if (riskyApps.size == 1) "1 app needs review" else "${riskyApps.size} apps need review",
                "Inspect sideloaded or unusual permissions in the Apps tab.",
            )
            !hasSms && !hasNotif -> Triple(
                SecurityStatusLevel.ATTENTION,
                "Manual scanning ready",
                "Grant SMS or Notification access for automatic scam alerts, or paste messages anytime.",
            )
            else -> Triple(
                SecurityStatusLevel.PROTECTED,
                "On-device protection active",
                buildString {
                    append(if (isDefaultSms) "Default SMS shield active" else if (hasSms) "SMS shield active" else "Manual scan ready")
                    if (hasNotif) append(" • Notification shield on")
                    if (settings.advancedModeEnabled) append(" • Advanced mode")
                },
            )
        }

        val nextAction = when {
            activeScams.isNotEmpty() -> RecommendedAction(
                title = "Review latest likely scam",
                description = activeScams.first().reasons.firstOrNull()?.title ?: "High-risk scam indicators matched.",
                buttonLabel = "View details",
                route = "scan_result/${activeScams.first().id}",
            )
            riskyApps.isNotEmpty() -> RecommendedAction(
                title = "Review ${riskyApps.first().appName}",
                description = riskyApps.first().reasons.firstOrNull()?.title ?: "Unusual app signals found.",
                buttonLabel = "Inspect apps",
                route = "apps",
            )
            apps.isEmpty() -> RecommendedAction(
                title = "Run your first installed-app audit",
                description = "Check all installed apps for sideloading, debug signing, native libraries, and unusual permissions.",
                buttonLabel = "Scan apps",
                route = "apps",
            )
            !hasSms && !hasNotif -> RecommendedAction(
                title = "Enable automatic SMS or WhatsApp alerts",
                description = "Optional: grant SMS or Notification access so AEGISES warns you as scam messages arrive.",
                buttonLabel = "Review permissions",
                route = "settings",
            )
            else -> RecommendedAction(
                title = "Check a message, screenshot, or link",
                description = "Paste suspicious text or upload a screenshot for instant English, Hindi, and Hinglish analysis.",
                buttonLabel = "Paste message",
                route = "manual_scan",
            )
        }

        HomeUiState(
            isLoading = false,
            isOnline = online,
            statusLevel = level,
            statusHeadline = headline,
            statusSubtitle = subtitle,
            nextAction = nextAction,
            recentAlerts = recentAlerts,
            fraudClusters = clusters,
            isDefaultSmsApp = isDefaultSms,
            hasSmsPermission = hasSms,
            hasNotificationAccess = hasNotif,
            riskyAppsCount = riskyApps.size,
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
