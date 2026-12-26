package com.aegises.app.ui.smslab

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aegises.app.R
import com.aegises.app.core.designsystem.AegisesSpacing
import com.aegises.app.core.designsystem.SectionHeader
import com.aegises.app.core.designsystem.SemanticBadge
import com.aegises.app.core.designsystem.SemanticTone
import com.aegises.app.ui.home.verdictLabel
import com.aegises.app.ui.home.verdictToTone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsLabScreen(
    viewModel: SmsLabViewModel,
    onBack: () -> Unit,
    onOpenScanResult: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val simulatedRecords by viewModel.simulatedRecords.collectAsStateWithLifecycle()
    var customSender by rememberSaveable { mutableStateOf("+919000019999") }
    var customBody by rememberSaveable { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sms_lab_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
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
            // Summary & Controls card
            item(key = "summary") {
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Outlined.Science, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = stringResource(R.string.sms_lab_debug_badge),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            SemanticBadge(
                                label = stringResource(R.string.badge_simulated),
                                tone = SemanticTone.INFO,
                            )
                        }

                        Text(
                            text = stringResource(R.string.sms_lab_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        // Pass / Fail summary row
                        val ranCount = state.resultsBySampleId.size
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SemanticBadge(
                                label = stringResource(R.string.sms_lab_pass_count, state.passedCount),
                                tone = SemanticTone.VERIFIED,
                            )
                            SemanticBadge(
                                label = stringResource(R.string.sms_lab_fail_count, state.failedCount),
                                tone = if (state.failedCount > 0) SemanticTone.CRITICAL else SemanticTone.INFO,
                            )
                            Text(
                                text = stringResource(R.string.sms_lab_saved_count, simulatedRecords.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (state.isRunning) {
                            LinearProgressIndicator(
                                progress = {
                                    if (state.totalSamples > 0) state.runProgress.toFloat() / state.totalSamples.toFloat() else 0f
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                        ) {
                            Button(
                                onClick = { viewModel.sendAllSamples() },
                                enabled = !state.isRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.sms_lab_send_all, state.totalSamples))
                            }
                            OutlinedButton(
                                onClick = { viewModel.clearSimulatedData() },
                                enabled = !state.isRunning && (simulatedRecords.isNotEmpty() || ranCount > 0),
                                modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                            ) {
                                Icon(Icons.Outlined.DeleteSweep, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.sms_lab_clear_simulated))
                            }
                        }
                    }
                }
            }

            // Custom simulated SMS sender
            item(key = "custom") {
                SectionHeader(title = stringResource(R.string.sms_lab_custom_section))
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(AegisesSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                    ) {
                        OutlinedTextField(
                            value = customSender,
                            onValueChange = { customSender = it },
                            label = { Text(stringResource(R.string.sms_lab_custom_sender)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = customBody,
                            onValueChange = { customBody = it },
                            label = { Text(stringResource(R.string.sms_lab_custom_message)) },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = { viewModel.sendCustom(customSender, customBody) },
                            enabled = customBody.isNotBlank() && !state.isRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.sms_lab_send_custom))
                        }

                        state.lastCustomResult?.let { res ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenScanResult(res.id) },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(AegisesSpacing.md),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.sms_lab_actual_label, verdictLabel(res.verdict), res.score),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    SemanticBadge(
                                        label = stringResource(R.string.badge_simulated),
                                        tone = verdictToTone(res.verdict),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "samples_header") {
                SectionHeader(title = stringResource(R.string.sms_lab_samples_section, SmsLabSamples.ALL.size))
            }

            items(SmsLabSamples.ALL, key = { it.id }) { sample ->
                val run = state.resultsBySampleId[sample.id]
                SmsLabSampleRow(
                    sample = sample,
                    run = run,
                    isRunning = state.isRunning,
                    onSendOne = { viewModel.sendOneSample(sample) },
                    onOpenResult = { scanId -> onOpenScanResult(scanId) },
                )
            }
        }
    }
}

@Composable
private fun SmsLabSampleRow(
    sample: SmsLabSample,
    run: SmsLabRunEntry?,
    isRunning: Boolean,
    onSendOne: () -> Unit,
    onOpenResult: (Long) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .let { mod -> if (run != null) mod.clickable { onOpenResult(run.scanId) } else mod },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(AegisesSpacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${sample.id} • ${sample.sender}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${sample.category} • ${sample.language}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = onSendOne,
                    enabled = !isRunning,
                    modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Text(stringResource(R.string.sms_lab_send_one))
                }
            }

            Text(
                text = sample.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            // Side-by-side Expected vs Actual verdict
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sms_lab_expected_header),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SemanticBadge(
                        label = verdictLabel(sample.expectedVerdict),
                        tone = verdictToTone(sample.expectedVerdict),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sms_lab_actual_header),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (run != null) {
                        SemanticBadge(
                            label = "${verdictLabel(run.actual)} (${run.score})",
                            tone = verdictToTone(run.actual),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.sms_lab_not_run),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
                if (run != null) {
                    SemanticBadge(
                        label = stringResource(if (run.passed) R.string.sms_lab_pass else R.string.sms_lab_fail),
                        tone = if (run.passed) SemanticTone.VERIFIED else SemanticTone.CRITICAL,
                    )
                }
            }
        }
    }
}
