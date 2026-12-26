package com.aegises.app.ui.assistant

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.LocalPhone
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aegises.app.R
import com.aegises.app.core.designsystem.AegisesSpacing
import com.aegises.app.core.designsystem.SectionHeader
import com.aegises.app.core.designsystem.SemanticBadge
import com.aegises.app.core.designsystem.SemanticTone
import com.aegises.app.domain.engine.OfflineAssistantEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineAssistantScreen(
    onBack: () -> Unit,
    onOpenEmergency: () -> Unit,
) {
    val engine = remember { OfflineAssistantEngine() }
    var query by rememberSaveable { mutableStateOf("") }
    var answer by remember { mutableStateOf(engine.getTopicById("upi_fraud")) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.assistant_title)) },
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
                SemanticBadge(
                    label = stringResource(R.string.assistant_badge),
                    tone = SemanticTone.INFO,
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.assistant_query_label)) },
                        placeholder = { Text(stringResource(R.string.assistant_query_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { answer = engine.answer(query) },
                        modifier = Modifier.defaultMinSize(minHeight = 56.dp),
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.assistant_search_cd))
                    }
                }
            }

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
                        Text(answer.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = answer.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        answer.steps.forEachIndexed { idx, step ->
                            Text(
                                text = "${idx + 1}. $step",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onOpenEmergency,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.LocalPhone, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.assistant_emergency_btn))
                }
            }

            item { SectionHeader(title = stringResource(R.string.assistant_topics_header)) }
            items(OfflineAssistantEngine.TOPICS, key = { it.id }) { topic ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { answer = engine.getTopicById(topic.id) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .padding(horizontal = AegisesSpacing.md, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(topic.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmergencyHelpScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.emergency_title)) },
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
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(AegisesSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                    ) {
                        Text(
                            text = stringResource(R.string.emergency_golden_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = stringResource(R.string.emergency_golden_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Button(
                            onClick = {
                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:1930"))
                                runCatching { context.startActivity(dial) }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.LocalPhone, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.emergency_call_1930))
                        }
                        OutlinedButton(
                            onClick = {
                                val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://cybercrime.gov.in"))
                                runCatching { context.startActivity(web) }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.emergency_open_portal))
                        }
                    }
                }
            }

            item {
                EmergencyChecklistCard(
                    title = stringResource(R.string.emergency_paid_title),
                    steps = listOf(
                        stringResource(R.string.emergency_paid_step_1),
                        stringResource(R.string.emergency_paid_step_2),
                        stringResource(R.string.emergency_paid_step_3),
                        stringResource(R.string.emergency_paid_step_4),
                    ),
                )
            }

            item {
                EmergencyChecklistCard(
                    title = stringResource(R.string.emergency_clicked_title),
                    steps = listOf(
                        stringResource(R.string.emergency_clicked_step_1),
                        stringResource(R.string.emergency_clicked_step_2),
                        stringResource(R.string.emergency_clicked_step_3),
                        stringResource(R.string.emergency_clicked_step_4),
                    ),
                )
            }
        }
    }
}

@Composable
private fun EmergencyChecklistCard(title: String, steps: List<String>) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(AegisesSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            steps.forEachIndexed { idx, s ->
                Text("${idx + 1}. $s", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
