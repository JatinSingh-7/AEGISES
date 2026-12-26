package com.aegises.app.ui.apps

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aegises.app.R
import com.aegises.app.core.designsystem.AegisesEmptyState
import com.aegises.app.core.designsystem.AegisesErrorState
import com.aegises.app.core.designsystem.AegisesLoadingState
import com.aegises.app.core.designsystem.AegisesPermissionDeniedCard
import com.aegises.app.core.designsystem.AegisesSpacing
import com.aegises.app.core.designsystem.EvidenceItemRow
import com.aegises.app.core.designsystem.OfflineStatusBanner
import com.aegises.app.core.designsystem.RiskScoreCard
import com.aegises.app.core.designsystem.SectionHeader
import com.aegises.app.core.designsystem.SemanticBadge
import com.aegises.app.core.designsystem.SemanticTone
import com.aegises.app.domain.model.AppAuditReport
import com.aegises.app.domain.model.VerdictLevel
import com.aegises.app.service.advanced.ShizukuStatus
import com.aegises.app.ui.home.verdictLabel
import com.aegises.app.ui.home.verdictToTone
import com.aegises.app.ui.messages.reasonToTone
import java.text.DateFormat
import java.util.Date

@Composable
fun shizukuStatusLabel(status: ShizukuStatus): String = when (status) {
    ShizukuStatus.NOT_INSTALLED -> stringResource(R.string.shizuku_status_not_installed)
    ShizukuStatus.STOPPED -> stringResource(R.string.shizuku_status_stopped)
    ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.shizuku_status_permission)
    ShizukuStatus.READY -> stringResource(R.string.shizuku_status_ready)
}

@Composable
fun shizukuBadgeLabel(status: ShizukuStatus): String = when (status) {
    ShizukuStatus.NOT_INSTALLED -> stringResource(R.string.shizuku_badge_not_installed)
    ShizukuStatus.STOPPED -> stringResource(R.string.shizuku_badge_stopped)
    ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.shizuku_badge_permission)
    ShizukuStatus.READY -> stringResource(R.string.shizuku_badge_ready)
}

@Composable
private fun appFilterLabel(filter: AppFilter): String = when (filter) {
    AppFilter.ALL -> stringResource(R.string.filter_app_all)
    AppFilter.HIGH_RISK -> stringResource(R.string.filter_app_high_risk)
    AppFilter.SIDELOADED -> stringResource(R.string.filter_app_sideloaded)
    AppFilter.UNUSUAL_PERMS -> stringResource(R.string.filter_app_unusual_perms)
}

@Composable
fun AppsTabScreen(
    viewModel: AppsViewModel,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

    val filteredApps = when (state.selectedFilter) {
        AppFilter.ALL -> state.apps
        AppFilter.HIGH_RISK -> state.apps.filter { it.verdict.severityRank >= VerdictLevel.SUSPICIOUS.severityRank }
        AppFilter.SIDELOADED -> state.apps.filter { it.isSideloaded }
        AppFilter.UNUSUAL_PERMS -> state.apps.filter { it.unusualPermissionsVsBaseline.isNotEmpty() }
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
        if (!isOnline) {
            item { OfflineStatusBanner() }
        }

        // Top summary + tool shortcuts
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(AegisesSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.apps_audited_count, state.apps.size),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.apps_baseline_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { viewModel.scanInstalledApps() },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.apps_rescan_cd))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                    ) {
                        Button(
                            onClick = { onNavigate("apk_scanner") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.apps_btn_scan_apk), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onNavigate("behaviour_monitor") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.MonitorHeart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.apps_btn_behaviour), maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = { onNavigate("permission_history") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.apps_btn_perm_history))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.apps_include_system), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.includeSystemApps,
                            onCheckedChange = { viewModel.scanInstalledApps(includeSystem = it) },
                        )
                    }
                }
            }
        }

        // Filter chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
            ) {
                AppFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.selectedFilter == filter,
                        onClick = { viewModel.setFilter(filter) },
                        label = { Text(appFilterLabel(filter)) },
                        modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    )
                }
            }
        }

        state.error?.let { err ->
            item { AegisesErrorState(message = err, onRetry = { viewModel.scanInstalledApps() }) }
        }

        if (state.isScanning) {
            item { AegisesLoadingState(stringResource(R.string.apps_scanning)) }
        } else if (filteredApps.isEmpty()) {
            item {
                AegisesEmptyState(
                    title = stringResource(R.string.apps_empty_title),
                    description = stringResource(R.string.apps_empty_desc),
                    icon = Icons.Outlined.Android,
                    actionLabel = stringResource(R.string.apps_show_all),
                    onAction = { viewModel.setFilter(AppFilter.ALL) },
                )
            }
        } else {
            items(filteredApps, key = { it.packageName }) { app ->
                AppAuditRow(
                    app = app,
                    onClick = { onNavigate("app_detail/${Uri.encode(app.packageName)}") },
                )
            }
        }
    }
}

@Composable
private fun AppAuditRow(app: AppAuditReport, onClick: () -> Unit) {
    val tone = verdictToTone(app.verdict)
    Surface(
        modifier = Modifier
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
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                val appBadgeLabel = if (app.verdict == VerdictLevel.SPAM) {
                    stringResource(R.string.verdict_caution)
                } else {
                    verdictLabel(app.verdict)
                }
                SemanticBadge(label = "$appBadgeLabel • ${app.riskScore}", tone = tone)
            }
            Text(
                text = stringResource(R.string.apps_row_meta, app.installerLabel, app.targetSdk, app.inferredCategory),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            app.reasons.firstOrNull()?.let { r ->
                Text(
                    text = r.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(
    packageName: String,
    viewModel: AppsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(packageName) { viewModel.loadAppDetail(packageName) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.selectedApp?.appName ?: packageName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        val app = state.selectedApp
        if (app == null) {
            AegisesLoadingState(stringResource(R.string.app_detail_loading), modifier = Modifier.padding(padding))
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(AegisesSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
        ) {
            item {
                RiskScoreCard(
                    score = app.riskScore,
                    verdictLabel = verdictLabel(app.verdict),
                    tone = verdictToTone(app.verdict),
                    summary = stringResource(R.string.app_detail_summary, app.packageName, app.versionName, app.installerLabel),
                )
            }
            item {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", app.packageName, null)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.app_detail_open_settings))
                }
            }
            item { SectionHeader(title = stringResource(R.string.app_detail_findings)) }
            items(app.reasons) { r ->
                EvidenceItemRow(title = r.title, detail = r.detail, tone = reasonToTone(r.severity))
            }
            item {
                SectionHeader(title = stringResource(R.string.app_detail_tech_header))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(AegisesSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val noneText = stringResource(R.string.common_none)
                        val noneDetectedText = stringResource(R.string.common_none_detected)
                        Text(stringResource(R.string.app_detail_installer, app.installerLabel), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.app_detail_sdk, app.targetSdk, app.minSdk), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.app_detail_exported, app.exportedComponentsCount), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.app_detail_baseline, app.inferredCategory, app.baselineSourceLabel, app.baselineCollectionDate), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.app_detail_cert, app.signingCertSha256.take(47)), style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = stringResource(
                                R.string.app_detail_native_libs,
                                if (app.nativeLibraries.isEmpty()) noneText else app.nativeLibraries.take(8).joinToString(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = stringResource(
                                R.string.app_detail_mining,
                                if (app.miningIndicators.isEmpty()) noneDetectedText else app.miningIndicators.joinToString(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkScannerScreen(
    viewModel: AppsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "picked.apk"
            viewModel.scanApkUri(uri, name)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.apk_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(AegisesSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
        ) {
            item {
                Text(
                    text = stringResource(R.string.apk_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Button(
                    onClick = { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.FileOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.apk_pick_button))
                }
            }
            if (state.isScanningApk) {
                item { AegisesLoadingState(stringResource(R.string.apk_loading)) }
            }
            state.error?.let { err ->
                item { AegisesErrorState(message = err, onRetry = { picker.launch(arrayOf("*/*")) }) }
            }
            state.apkReport?.let { rep ->
                item {
                    RiskScoreCard(
                        score = rep.riskScore,
                        verdictLabel = verdictLabel(rep.verdict),
                        tone = verdictToTone(rep.verdict),
                        summary = stringResource(R.string.apk_summary, rep.fileName, rep.fileSizeBytes / 1024, rep.zipEntryCount),
                    )
                }
                items(rep.reasons) { r ->
                    EvidenceItemRow(title = r.title, detail = r.detail, tone = reasonToTone(r.severity))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionHistoryScreen(
    viewModel: AppsViewModel,
    onBack: () -> Unit,
) {
    val events by viewModel.permissionHistory.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.perm_hist_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(AegisesSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
        ) {
            if (events.isEmpty()) {
                item {
                    AegisesEmptyState(
                        title = stringResource(R.string.perm_hist_empty_title),
                        description = stringResource(R.string.perm_hist_empty_desc),
                        icon = Icons.Outlined.History,
                        actionLabel = stringResource(R.string.perm_hist_scan_now),
                        onAction = { viewModel.scanInstalledApps() },
                    )
                }
            } else {
                items(events, key = { it.id }) { ev ->
                    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(ev.detectedAtMs))
                    val tone = when (ev.changeType) {
                        "GRANTED", "RISK_INCREASED" -> SemanticTone.WARNING
                        else -> SemanticTone.VERIFIED
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", ev.packageName, null)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(AegisesSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(ev.appName, style = MaterialTheme.typography.titleSmall)
                                SemanticBadge(label = ev.changeType.replace('_', ' '), tone = tone)
                            }
                            Text(
                                text = stringResource(R.string.perm_hist_risk_change, ev.permission.substringAfterLast('.'), ev.previousRiskScore, ev.newRiskScore),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.perm_hist_tap_settings, time),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BehaviourMonitorScreen(
    viewModel: AppsViewModel,
    onBack: () -> Unit,
    onOpenAdvancedSetup: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signals by viewModel.behaviourSignals.collectAsStateWithLifecycle()
    val domains by viewModel.contactedDomains.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val vpnRunning by viewModel.vpnRunning.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.behav_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(AegisesSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(AegisesSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                    ) {
                        Text(
                            text = stringResource(R.string.behav_card_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.behav_card_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val vpnLabel = stringResource(if (vpnRunning) R.string.common_active else R.string.common_off)
                        Text(
                            text = stringResource(R.string.behav_status_line, vpnLabel, shizukuStatusLabel(shizukuStatus)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm)) {
                            Button(
                                onClick = { viewModel.runBehaviourScanNow() },
                                enabled = !state.isCheckingBehaviour,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                            ) {
                                Text(stringResource(if (state.isCheckingBehaviour) R.string.behav_checking else R.string.behav_run_now))
                            }
                            OutlinedButton(
                                onClick = onOpenAdvancedSetup,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                            ) {
                                Text(stringResource(R.string.behav_advanced_setup))
                            }
                        }
                    }
                }
            }

            if (!state.hasUsageStatsAccess) {
                item {
                    AegisesPermissionDeniedCard(
                        title = stringResource(R.string.behav_usage_title),
                        rationale = stringResource(R.string.behav_usage_rationale),
                        actionLabel = stringResource(R.string.behav_usage_action),
                        onAction = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                        },
                    )
                }
            }

            item { SectionHeader(title = stringResource(R.string.behav_signals_header, signals.size)) }
            if (signals.isEmpty()) {
                item {
                    AegisesEmptyState(
                        title = stringResource(R.string.behav_empty_title),
                        description = stringResource(R.string.behav_empty_desc),
                        icon = Icons.Outlined.Security,
                    )
                }
            } else {
                items(signals, key = { it.id }) { sig ->
                    EvidenceItemRow(
                        title = "${sig.appName}: ${sig.summary}",
                        detail = "${sig.evidence} [${sig.source}]",
                        tone = reasonToTone(sig.severity),
                    )
                }
            }

            if (domains.isNotEmpty()) {
                item { SectionHeader(title = stringResource(R.string.behav_domains_header, domains.size)) }
                items(domains.take(25), key = { it.domain }) { d ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AegisesSpacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(d.domain, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = stringResource(R.string.behav_domain_meta, d.protocol, d.hitCount) +
                                        (d.reason?.let { " • $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (d.isSuspicious) {
                                SemanticBadge(label = stringResource(R.string.verdict_suspicious), tone = SemanticTone.WARNING)
                            }
                        }
                    }
                }
            }
        }
    }
}
