package com.aegises.app.ui.home

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentPasteSearch
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalPhone
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aegises.app.R
import com.aegises.app.core.designsystem.AegisesEmptyState
import com.aegises.app.core.designsystem.AegisesLoadingState
import com.aegises.app.core.designsystem.AegisesSpacing
import com.aegises.app.core.designsystem.AegisesTheme
import com.aegises.app.core.designsystem.AppThemeMode
import com.aegises.app.core.designsystem.OfflineStatusBanner
import com.aegises.app.core.designsystem.SectionHeader
import com.aegises.app.core.designsystem.SemanticBadge
import com.aegises.app.core.designsystem.SemanticTone
import com.aegises.app.core.designsystem.toneAccent
import com.aegises.app.core.designsystem.toneColors
import com.aegises.app.domain.model.FraudCluster
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.VerdictLevel
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshPermissionStatus() }
    HomeScreenContent(state = state, onNavigate = onNavigate, modifier = modifier)
}

@Composable
fun HomeScreenContent(
    state: HomeUiState,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current

    if (state.isLoading) {
        AegisesLoadingState(label = stringResource(R.string.home_loading), modifier = modifier)
        return
    }

    val statusTone = when (state.statusLevel) {
        SecurityStatusLevel.PROTECTED -> SemanticTone.VERIFIED
        SecurityStatusLevel.ATTENTION -> SemanticTone.WARNING
        SecurityStatusLevel.CRITICAL -> SemanticTone.CRITICAL
    }

    val statusHeadline = when (state.statusMode) {
        HomeStatusMode.ACTIVE_SCAMS -> if (state.activeScamsCount == 1) {
            stringResource(R.string.home_status_scam_single)
        } else {
            stringResource(R.string.home_status_scam_plural, state.activeScamsCount)
        }
        HomeStatusMode.RISKY_APPS -> if (state.riskyAppsCount == 1) {
            stringResource(R.string.home_status_apps_single)
        } else {
            stringResource(R.string.home_status_apps_plural, state.riskyAppsCount)
        }
        HomeStatusMode.MANUAL_ONLY -> stringResource(R.string.home_status_manual_title)
        HomeStatusMode.PROTECTED -> stringResource(R.string.status_protected)
    }

    val statusSubtitle = when (state.statusMode) {
        HomeStatusMode.ACTIVE_SCAMS -> stringResource(R.string.home_status_scam_subtitle)
        HomeStatusMode.RISKY_APPS -> stringResource(R.string.home_status_apps_subtitle)
        HomeStatusMode.MANUAL_ONLY -> stringResource(R.string.home_status_manual_subtitle)
        HomeStatusMode.PROTECTED -> {
            val parts = mutableListOf<String>()
            parts += when {
                state.isDefaultSmsApp -> stringResource(R.string.home_shield_default_sms)
                state.hasSmsPermission -> stringResource(R.string.home_shield_sms)
                else -> stringResource(R.string.home_shield_manual)
            }
            if (state.hasNotificationAccess) parts += stringResource(R.string.home_shield_notif)
            if (state.advancedModeEnabled) parts += stringResource(R.string.home_shield_advanced)
            parts.joinToString(" • ")
        }
    }

    val actionTitle = when (state.actionType) {
        HomeActionType.REVIEW_SCAM -> stringResource(R.string.home_action_review_scam_title)
        HomeActionType.REVIEW_APP -> stringResource(R.string.home_action_review_app_title, state.actionAppName.orEmpty())
        HomeActionType.FIRST_APP_AUDIT -> stringResource(R.string.home_action_first_audit_title)
        HomeActionType.ENABLE_AUTO_ALERTS -> stringResource(R.string.home_action_enable_auto_title)
        HomeActionType.CHECK_NOW -> stringResource(R.string.home_action_check_now_title)
    }

    val actionDesc = when (state.actionType) {
        HomeActionType.REVIEW_SCAM -> state.actionDetailText ?: stringResource(R.string.home_action_review_scam_fallback)
        HomeActionType.REVIEW_APP -> state.actionDetailText ?: stringResource(R.string.home_action_review_app_fallback)
        HomeActionType.FIRST_APP_AUDIT -> stringResource(R.string.home_action_first_audit_desc)
        HomeActionType.ENABLE_AUTO_ALERTS -> stringResource(R.string.home_action_enable_auto_desc)
        HomeActionType.CHECK_NOW -> stringResource(R.string.home_action_check_now_desc)
    }

    val actionButton = when (state.actionType) {
        HomeActionType.REVIEW_SCAM -> stringResource(R.string.home_action_view_details)
        HomeActionType.REVIEW_APP -> stringResource(R.string.home_action_inspect_apps)
        HomeActionType.FIRST_APP_AUDIT -> stringResource(R.string.home_action_scan_apps)
        HomeActionType.ENABLE_AUTO_ALERTS -> stringResource(R.string.home_action_review_permissions)
        HomeActionType.CHECK_NOW -> stringResource(R.string.action_paste_message)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AegisesSpacing.pageMargin,
            end = AegisesSpacing.pageMargin,
            top = AegisesSpacing.md,
            bottom = AegisesSpacing.section,
        ),
        verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
    ) {
        if (!state.isOnline) {
            item(key = "offline") {
                OfflineStatusBanner()
            }
        }

        // 1. Single clear Security Status block
        item(key = "status") {
            val (badgeBg, badgeFg) = toneColors(statusTone)
            val icon = when (state.statusLevel) {
                SecurityStatusLevel.PROTECTED -> Icons.Outlined.VerifiedUser
                SecurityStatusLevel.ATTENTION -> Icons.Outlined.WarningAmber
                SecurityStatusLevel.CRITICAL -> Icons.Outlined.GppBad
            }
            val statusLabel = when (state.statusLevel) {
                SecurityStatusLevel.PROTECTED -> stringResource(R.string.home_status_label_protected)
                SecurityStatusLevel.ATTENTION -> stringResource(R.string.home_status_label_attention)
                SecurityStatusLevel.CRITICAL -> stringResource(R.string.home_status_label_critical)
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$statusLabel: $statusHeadline. $statusSubtitle"
                    },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(AegisesSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = badgeBg,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = statusHeadline,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = statusSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = AegisesSpacing.xs),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Text(
                        text = stringResource(R.string.home_next_step_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = actionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = actionDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(AegisesSpacing.xs))
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigate(state.actionRoute)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Text(actionButton)
                    }
                }
            }
        }

        // 2. Quick-check list
        item(key = "quick_tools_header") {
            SectionHeader(title = stringResource(R.string.home_quick_header))
        }

        item(key = "quick_tools_list") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column {
                    QuickActionListRow(
                        icon = Icons.Outlined.ContentPasteSearch,
                        title = stringResource(R.string.home_quick_paste_title),
                        subtitle = stringResource(R.string.home_quick_paste_subtitle),
                        onClick = { onNavigate("manual_scan") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    QuickActionListRow(
                        icon = Icons.Outlined.DocumentScanner,
                        title = stringResource(R.string.home_quick_ocr_title),
                        subtitle = stringResource(R.string.home_quick_ocr_subtitle),
                        onClick = { onNavigate("screenshot_ocr") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    QuickActionListRow(
                        icon = Icons.Outlined.Link,
                        title = stringResource(R.string.home_quick_link_title),
                        subtitle = stringResource(R.string.home_quick_link_subtitle),
                        onClick = { onNavigate("link_checker") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    QuickActionListRow(
                        icon = Icons.AutoMirrored.Outlined.HelpOutline,
                        title = stringResource(R.string.home_quick_guide_title),
                        subtitle = stringResource(R.string.home_quick_guide_subtitle),
                        onClick = { onNavigate("offline_assistant") },
                    )
                }
            }
        }

        // 3. Emergency 1930 quick strip
        item(key = "emergency_strip") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate("emergency_help") },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .padding(horizontal = AegisesSpacing.lg, vertical = AegisesSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalPhone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(AegisesSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_emergency_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.home_emergency_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = stringResource(R.string.home_emergency_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 4. Fraud Intelligence cross-linked clusters
        if (state.fraudClusters.isNotEmpty()) {
            item(key = "clusters_header") {
                SectionHeader(title = stringResource(R.string.home_clusters_header, state.fraudClusters.size))
            }
            items(state.fraudClusters.take(3), key = { it.clusterKey }) { cluster ->
                FraudClusterRow(cluster = cluster)
            }
        }

        // 5. Recent real alerts
        item(key = "recent_header") {
            SectionHeader(
                title = stringResource(R.string.home_recent_header),
                trailing = {
                    if (state.recentAlerts.isNotEmpty()) {
                        TextButton(
                            onClick = { onNavigate("history") },
                            modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text(stringResource(R.string.home_all_history))
                        }
                    }
                },
            )
        }

        if (state.recentAlerts.isEmpty()) {
            item(key = "recent_empty") {
                AegisesEmptyState(
                    title = stringResource(R.string.home_empty_title),
                    description = stringResource(R.string.home_empty_desc),
                    icon = Icons.Outlined.Shield,
                    actionLabel = stringResource(R.string.home_empty_action),
                    onAction = { onNavigate("manual_scan") },
                )
            }
        } else {
            items(state.recentAlerts, key = { it.id }) { alert ->
                AlertListRow(
                    alert = alert,
                    onClick = { onNavigate("scan_result/${alert.id}") },
                )
            }
        }
    }
}

@Composable
private fun QuickActionListRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = AegisesSpacing.lg, vertical = AegisesSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(AegisesSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FraudClusterRow(cluster: FraudCluster) {
    val tone = verdictToTone(cluster.highestVerdict)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(AegisesSpacing.md),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
        ) {
            Icon(
                imageVector = Icons.Outlined.Hub,
                contentDescription = null,
                tint = toneAccent(tone),
                modifier = Modifier.padding(top = 2.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = cluster.indicatorValue,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    SemanticBadge(label = "${cluster.highestScore}/100", tone = tone)
                }
                Text(
                    text = cluster.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun AlertListRow(
    alert: MessageScanResult,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = verdictToTone(alert.verdict)
    val timeLabel = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(alert.timestampMs))
    val sourceText = scanSourceLabel(alert.source)
    val verdictText = verdictLabel(alert.verdict)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 64.dp)
                .padding(AegisesSpacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = alert.sender ?: sourceText,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (alert.isSimulated) {
                        SemanticBadge(
                            label = stringResource(R.string.badge_simulated),
                            tone = SemanticTone.INFO,
                        )
                    }
                    SemanticBadge(label = "$verdictText • ${alert.score}", tone = tone)
                }
            }
            Text(
                text = alert.contentPreview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append("$sourceText • $timeLabel")
                    if (alert.isSimulated) append(" • ${stringResource(R.string.badge_simulated)}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
fun verdictLabel(verdict: VerdictLevel): String = when (verdict) {
    VerdictLevel.LOW_RISK -> stringResource(R.string.verdict_low_risk)
    VerdictLevel.SPAM -> stringResource(R.string.verdict_spam)
    VerdictLevel.SUSPICIOUS -> stringResource(R.string.verdict_suspicious)
    VerdictLevel.LIKELY_SCAM -> stringResource(R.string.verdict_likely_scam)
}

@Composable
fun scanSourceLabel(source: ScanSource): String = when (source) {
    ScanSource.SMS_INCOMING -> stringResource(R.string.source_sms_incoming)
    ScanSource.NOTIFICATION -> stringResource(R.string.source_notification)
    ScanSource.MANUAL_TEXT -> stringResource(R.string.source_manual_text)
    ScanSource.SHARED_TEXT -> stringResource(R.string.source_shared_text)
    ScanSource.SCREENSHOT_OCR -> stringResource(R.string.source_screenshot_ocr)
    ScanSource.LINK_CHECK -> stringResource(R.string.source_link_check)
    ScanSource.APP_SCAN -> stringResource(R.string.source_app_scan)
    ScanSource.APK_FILE -> stringResource(R.string.source_apk_file)
}

fun verdictToTone(verdict: VerdictLevel): SemanticTone = when (verdict) {
    VerdictLevel.LOW_RISK -> SemanticTone.VERIFIED
    VerdictLevel.SPAM -> SemanticTone.INFO
    VerdictLevel.SUSPICIOUS -> SemanticTone.WARNING
    VerdictLevel.LIKELY_SCAM -> SemanticTone.CRITICAL
}

@Preview(name = "Home Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomePreviewDark() {
    AegisesTheme(themeMode = AppThemeMode.DARK) {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeScreenContent(
                state = HomeUiState(
                    isLoading = false,
                    statusLevel = SecurityStatusLevel.PROTECTED,
                    statusMode = HomeStatusMode.PROTECTED,
                    isDefaultSmsApp = true,
                    hasNotificationAccess = true,
                ),
                onNavigate = {},
            )
        }
    }
}

@Preview(name = "Home Light", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun HomePreviewLight() {
    AegisesTheme(themeMode = AppThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeScreenContent(
                state = HomeUiState(
                    isLoading = false,
                    isOnline = false,
                    statusLevel = SecurityStatusLevel.CRITICAL,
                    statusMode = HomeStatusMode.ACTIVE_SCAMS,
                    activeScamsCount = 1,
                    recentAlerts = listOf(
                        MessageScanResult(
                            id = 1,
                            source = ScanSource.SMS_INCOMING,
                            sender = "+919000010001",
                            contentPreview = "Dear SBI customer your YONO KYC expired today, update at sbi-kyc-update.example",
                            score = 92,
                            verdict = VerdictLevel.LIKELY_SCAM,
                            reasons = emptyList(),
                        ),
                    ),
                ),
                onNavigate = {},
            )
        }
    }
}
