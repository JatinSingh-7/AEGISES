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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
        AegisesLoadingState(label = "Checking on-device protection status...", modifier = modifier)
        return
    }

    val statusTone = when (state.statusLevel) {
        SecurityStatusLevel.PROTECTED -> SemanticTone.VERIFIED
        SecurityStatusLevel.ATTENTION -> SemanticTone.WARNING
        SecurityStatusLevel.CRITICAL -> SemanticTone.CRITICAL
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
                SecurityStatusLevel.PROTECTED -> "Protected"
                SecurityStatusLevel.ATTENTION -> "Attention"
                SecurityStatusLevel.CRITICAL -> "Action needed"
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$statusLabel: ${state.statusHeadline}. ${state.statusSubtitle}"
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
                                text = state.statusHeadline,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = state.statusSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = AegisesSpacing.xs),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    // Single primary recommended next action
                    Text(
                        text = "Next recommended step",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = state.nextAction.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = state.nextAction.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(AegisesSpacing.xs))
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigate(state.nextAction.route)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Text(state.nextAction.buttonLabel)
                    }
                }
            }
        }

        // 2. Quick-check list (list-led, no repetitive card grid)
        item(key = "quick_tools_header") {
            SectionHeader(title = "Check something now")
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
                        title = "Paste message or SMS",
                        subtitle = "Check English, Hindi, or Hinglish text and sender IDs",
                        onClick = { onNavigate("manual_scan") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    QuickActionListRow(
                        icon = Icons.Outlined.DocumentScanner,
                        title = "Scan screenshot (OCR)",
                        subtitle = "Extract editable Latin & Devanagari text on-device",
                        onClick = { onNavigate("screenshot_ocr") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    QuickActionListRow(
                        icon = Icons.Outlined.Link,
                        title = "Inspect a link",
                        subtitle = "Check Punycode, lookalikes, shorteners & redirects",
                        onClick = { onNavigate("link_checker") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    QuickActionListRow(
                        icon = Icons.AutoMirrored.Outlined.HelpOutline,
                        title = "Offline safety guide",
                        subtitle = "Rule-based answers for UPI, KYC, and fraud questions",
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
                            text = "Already clicked or paid? Call 1930",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Step-by-step recovery & cybercrime.gov.in",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "Open emergency help",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 4. Fraud Intelligence cross-linked clusters (only when real linked findings exist)
        if (state.fraudClusters.isNotEmpty()) {
            item(key = "clusters_header") {
                SectionHeader(title = "Linked fraud patterns (${state.fraudClusters.size})")
            }
            items(state.fraudClusters.take(3), key = { it.clusterKey }) { cluster ->
                FraudClusterRow(cluster = cluster)
            }
        }

        // 5. Recent real alerts
        item(key = "recent_header") {
            SectionHeader(
                title = "Recent activity",
                trailing = {
                    if (state.recentAlerts.isNotEmpty()) {
                        TextButton(
                            onClick = { onNavigate("history") },
                            modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text("All history")
                        }
                    }
                },
            )
        }

        if (state.recentAlerts.isEmpty()) {
            item(key = "recent_empty") {
                AegisesEmptyState(
                    title = "No scans recorded yet",
                    description = "Paste a suspicious message, scan a screenshot, or inspect a link to see real on-device alerts here.",
                    icon = Icons.Outlined.Shield,
                    actionLabel = "Paste a message",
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
                    text = alert.sender ?: alert.source.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                SemanticBadge(label = "${alert.verdict.displayName} • ${alert.score}", tone = tone)
            }
            Text(
                text = alert.contentPreview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${alert.source.displayName} • $timeLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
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
                    statusHeadline = "On-device protection active",
                    statusSubtitle = "Default SMS shield active • Notification shield on",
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
                    statusHeadline = "1 high-risk scam alert",
                    statusSubtitle = "Review the flagged KYC message below.",
                    recentAlerts = listOf(
                        MessageScanResult(
                            id = 1,
                            source = ScanSource.SMS_INCOMING,
                            sender = "+919876543210",
                            contentPreview = "Dear SBI customer your YONO KYC expired today, update at sbi-kyc-update.xyz",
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
