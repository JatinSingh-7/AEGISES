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
import androidx.compose.ui.unit.dp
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
                title = { Text("Offline safety guide") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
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
                    label = answer.isRuleBasedNotice,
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
                        label = { Text("Ask about a scam (English / Hindi / Hinglish)") },
                        placeholder = { Text("e.g. UPI refund PIN, fake KYC, digital arrest...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { answer = engine.answer(query) },
                        modifier = Modifier.defaultMinSize(minHeight = 56.dp),
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = "Search safety guide")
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
                    Text("Need urgent help? Open Emergency 1930")
                }
            }

            item { SectionHeader(title = "Common Indian scam topics") }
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
                title = { Text("Emergency fraud help (India)") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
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
                            text = "Act within the Golden Hour",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = "Reporting financial cyber fraud quickly to 1930 helps banks freeze transferred funds before they are withdrawn.",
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
                            Text("Call 1930 National Cybercrime Helpline")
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
                            Text("Report on cybercrime.gov.in")
                        }
                    }
                }
            }

            item {
                EmergencyChecklistCard(
                    title = "If you already paid or shared OTP / UPI PIN",
                    steps = listOf(
                        "Call 1930 immediately with the transaction UTR / Reference ID, exact amount, time, and recipient UPI ID or bank account.",
                        "File a complaint on cybercrime.gov.in and save the acknowledgement number.",
                        "Call your bank's official fraud desk (number on the back of your card) to block cards, UPI, or netbanking.",
                        "Take screenshots of the scam message, caller number, and payment receipt before deleting anything.",
                    ),
                )
            }

            item {
                EmergencyChecklistCard(
                    title = "If you clicked a suspicious link or installed an APK",
                    steps = listOf(
                        "Switch on Airplane Mode immediately if you installed an unknown APK or screen-sharing app.",
                        "Uninstall the unknown app in Android Settings -> Apps, and check Settings -> Accessibility & Device Admin apps for unauthorized entries.",
                        "From a separate clean device, change passwords for your email, bank, and UPI apps.",
                        "Do not call any 'customer care' numbers found inside the suspicious message.",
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
