package com.aegises.app.ui.history

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aegises.app.core.designsystem.AegisesEmptyState
import com.aegises.app.core.designsystem.AegisesLoadingState
import com.aegises.app.core.designsystem.AegisesSpacing
import com.aegises.app.core.designsystem.OfflineStatusBanner
import com.aegises.app.core.designsystem.SectionHeader
import com.aegises.app.ui.home.AlertListRow

@Composable
fun HistoryTabScreen(
    viewModel: HistoryViewModel,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear scan history?") },
            text = { Text("This permanently deletes all saved scan records from AEGISES's encrypted database on this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearDialog = false
                    },
                ) { Text("Clear all", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            },
        )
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

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
            ) {
                OutlinedButton(
                    onClick = { onNavigate("weekly_report") },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.Assessment, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Weekly report")
                }
                if (state.totalCount > 0) {
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear all history")
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
            ) {
                HistoryFilter.entries.forEach { f ->
                    FilterChip(
                        selected = state.filter == f,
                        onClick = { viewModel.setFilter(f) },
                        label = { Text(f.label) },
                        modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    )
                }
            }
        }

        if (state.items.isEmpty()) {
            item {
                AegisesEmptyState(
                    title = if (state.totalCount == 0) "No scan history yet" else "No matching records",
                    description = if (state.totalCount == 0) {
                        "Every message, screenshot, link, SMS, or notification scan is stored privately in an encrypted on-device database."
                    } else {
                        "No scans matched the '${state.filter.label}' filter."
                    },
                    icon = Icons.Outlined.History,
                    actionLabel = if (state.totalCount == 0) "Scan a message" else "Show all",
                    onAction = {
                        if (state.totalCount == 0) onNavigate("manual_scan")
                        else viewModel.setFilter(HistoryFilter.ALL)
                    },
                )
            }
        } else {
            items(state.items, key = { it.id }) { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AlertListRow(
                        alert = item,
                        onClick = { onNavigate("scan_result/${item.id}") },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { viewModel.deleteScan(item.id) },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete scan record",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyReportScreen(
    viewModel: HistoryViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadWeeklyReport() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Weekly protection report") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val report = state.weeklyReport
        if (report == null) {
            AegisesLoadingState("Summarizing the last 7 days...", modifier = Modifier.padding(padding))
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
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(AegisesSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Last 7 days (real local data only)", style = MaterialTheme.typography.titleMedium)
                        Text("Total scans: ${report.totalScans}", style = MaterialTheme.typography.bodyLarge)
                        Text("Likely scam: ${report.likelyScamCount}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        Text("Suspicious: ${report.suspiciousCount}", style = MaterialTheme.typography.bodyMedium)
                        Text("Spam: ${report.spamCount}", style = MaterialTheme.typography.bodyMedium)
                        Text("Low risk: ${report.lowRiskCount}", style = MaterialTheme.typography.bodyMedium)
                        Text("Linked fraud patterns (no double counting): ${report.fraudClustersCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (report.topReasons.isNotEmpty()) {
                item { SectionHeader(title = "Most frequent warning triggers") }
                items(report.topReasons) { (reasonTitle, count) ->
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
                        ) {
                            Text(reasonTitle, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Text("${count}x", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
