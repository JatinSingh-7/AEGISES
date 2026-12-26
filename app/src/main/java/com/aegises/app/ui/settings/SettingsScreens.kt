package com.aegises.app.ui.settings

import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aegises.app.core.designsystem.AegisesSpacing
import com.aegises.app.core.designsystem.AppThemeMode
import com.aegises.app.core.designsystem.OfflineStatusBanner
import com.aegises.app.core.designsystem.SectionHeader
import com.aegises.app.core.designsystem.SemanticBadge
import com.aegises.app.core.designsystem.SemanticTone
import com.aegises.app.core.security.NetworkDisclosurePolicy
import com.aegises.app.core.util.LocaleHelper
import com.aegises.app.service.advanced.ShizukuStatus
import com.aegises.app.service.notification.AegisesNotificationListener

private val MONITORED_APP_CATALOG = listOf(
    "com.whatsapp" to "WhatsApp",
    "com.whatsapp.w4b" to "WhatsApp Business",
    "org.telegram.messenger" to "Telegram",
    "com.google.android.apps.messaging" to "Google Messages",
    "com.samsung.android.messaging" to "Samsung Messages",
    "com.google.android.gm" to "Gmail",
    "com.phonepe.app" to "PhonePe",
    "com.google.android.apps.nbu.paisa.user" to "Google Pay",
    "com.truecaller" to "Truecaller",
)

@Composable
fun SettingsTabScreen(
    viewModel: SettingsViewModel,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val trusted by viewModel.trustedSenders.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val vpnRunning by viewModel.vpnRunning.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showDeleteAllDialog by remember { mutableStateOf(false) }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text("Delete all AEGISES data?") },
            text = { Text("This permanently deletes all scan history, app audit snapshots, permission history, contacted domains, trusted senders, and preferences stored on this phone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAllData()
                        showDeleteAllDialog = false
                    },
                ) { Text("Delete everything", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) { Text("Cancel") }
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

        banner?.let { msg ->
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AegisesSpacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.clearBanner() }) { Text("OK") }
                    }
                }
            }
        }

        // Language & Theme
        item {
            SectionHeader(title = "Appearance & language")
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(AegisesSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
                ) {
                    Text("Language", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm)) {
                        FilterChip(
                            selected = settings.language == LocaleHelper.LANG_ENGLISH,
                            onClick = { viewModel.setLanguage(LocaleHelper.LANG_ENGLISH) },
                            label = { Text("English") },
                            modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        )
                        FilterChip(
                            selected = settings.language == LocaleHelper.LANG_HINDI,
                            onClick = { viewModel.setLanguage(LocaleHelper.LANG_HINDI) },
                            label = { Text("हिन्दी (Hindi)") },
                            modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Theme", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm)) {
                        listOf(
                            AppThemeMode.DARK to "Dark",
                            AppThemeMode.LIGHT to "Light",
                            AppThemeMode.SYSTEM to "System",
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(label) },
                                modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                            )
                        }
                    }
                }
            }
        }

        // Permissions & Protection Channels
        item {
            val isDefaultSms = viewModel.smsHelper.isDefaultSmsApp()
            val notifGranted = AegisesNotificationListener.isNotificationAccessGranted(context)
            SectionHeader(title = "Permissions & protection")
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(AegisesSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Automatic SMS scanning", style = MaterialTheme.typography.titleSmall)
                            Text("Scan incoming SMS locally on-device", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.smsAutoScanEnabled, onCheckedChange = { viewModel.setSmsAutoScan(it) })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Default SMS app", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (isDefaultSms) "AEGISES is your default SMS app" else "Optional full protected inbox & MMS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.smsHelper.createRequestDefaultSmsIntent()?.let { defaultSmsLauncher.launch(it) }
                            },
                            modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text(if (isDefaultSms) "Active" else "Set default")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notification listener (WhatsApp & apps)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (notifGranted) "Granted — scanning selected apps below" else "Off — grant to inspect incoming alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                            },
                            modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text(if (notifGranted) "Manage" else "Enable")
                        }
                    }
                }
            }
        }

        // Per-app notification monitoring list
        item {
            SectionHeader(title = "Monitored notification apps")
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(horizontal = AegisesSpacing.lg, vertical = AegisesSpacing.sm)) {
                    MONITORED_APP_CATALOG.forEachIndexed { idx, (pkg, name) ->
                        val checked = pkg in settings.monitoredNotificationPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(name, style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = checked,
                                onCheckedChange = { viewModel.setMonitoredApp(pkg, it) },
                            )
                        }
                        if (idx < MONITORED_APP_CATALOG.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }

        // Privacy & Opt-In Network Controls
        item {
            SectionHeader(title = "Privacy & network controls")
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(AegisesSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
                ) {
                    Text(
                        text = "AEGISES has no backend, accounts, ads, or analytics. Storage is encrypted with SQLCipher using an Android Keystore key, and sensitive data is excluded from backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(NetworkDisclosurePolicy.LIVE_LINK_CHECK_TITLE, style = MaterialTheme.typography.titleSmall)
                            Text(NetworkDisclosurePolicy.LIVE_LINK_CHECK_DISCLOSURE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.liveLinkCheckEnabled, onCheckedChange = { viewModel.setLiveLinkCheck(it) })
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(NetworkDisclosurePolicy.RULE_UPDATE_TITLE, style = MaterialTheme.typography.titleSmall)
                            Text(NetworkDisclosurePolicy.RULE_UPDATE_DISCLOSURE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.ruleUpdatesEnabled, onCheckedChange = { viewModel.setRuleUpdates(it) })
                    }
                }
            }
        }

        // Advanced Mode entry
        item {
            SectionHeader(title = "Advanced mode (optional)")
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate("advanced_setup") },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .padding(AegisesSpacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Local VPN & Shizuku setup", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "VPN: ${if (vpnRunning) "Active" else "Off"} • Shizuku: ${shizukuStatus.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Open Advanced mode setup")
                }
            }
        }

        // Trusted senders
        if (trusted.isNotEmpty()) {
            item { SectionHeader(title = "Local trusted senders (${trusted.size})") }
            items(trusted, key = { it.normalizedSender }) { sender ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AegisesSpacing.md, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sender.displaySender, style = MaterialTheme.typography.titleSmall)
                            Text(sender.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { viewModel.removeTrustedSender(sender.normalizedSender) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove trusted sender")
                        }
                    }
                }
            }
        }

        // Delete All Data
        item {
            SectionHeader(title = "Data reset")
            Button(
                onClick = { showDeleteAllDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
            ) {
                Icon(Icons.Outlined.DeleteForever, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Delete all AEGISES data")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedModeSetupScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val vpnRunning by viewModel.vpnRunning.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.startLocalVpn()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Advanced mode setup") },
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
                            Text("Enable Advanced mode", style = MaterialTheme.typography.titleMedium)
                            Switch(
                                checked = settings.advancedModeEnabled,
                                onCheckedChange = { viewModel.setAdvancedMode(it) },
                            )
                        }
                        Text(
                            text = "Optional power-user monitoring. Basic mode continues working normally if Shizuku stops or you disable the local VPN.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Local VPN guided setup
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
                            Text("1. Local DNS Domain Monitor", style = MaterialTheme.typography.titleMedium)
                            SemanticBadge(
                                label = if (vpnRunning) "Active" else "Stopped",
                                tone = if (vpnRunning) SemanticTone.VERIFIED else SemanticTone.INFO,
                            )
                        }
                        Text(
                            text = "Uses Android's local VpnService to observe DNS domain lookups on-device and flag suspicious mining pools or Punycode domains. No traffic is decrypted and nothing leaves your phone to AEGISES.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                if (vpnRunning) {
                                    viewModel.stopLocalVpn()
                                } else {
                                    val prep = VpnService.prepare(context)
                                    if (prep != null) {
                                        vpnPermissionLauncher.launch(prep)
                                    } else {
                                        viewModel.startLocalVpn()
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text(if (vpnRunning) "Stop Local VPN" else "Start Local VPN Monitor")
                        }
                    }
                }
            }

            // Shizuku guided setup
            item {
                val tone = when (shizukuStatus) {
                    ShizukuStatus.READY -> SemanticTone.VERIFIED
                    ShizukuStatus.PERMISSION_REQUIRED -> SemanticTone.WARNING
                    ShizukuStatus.STOPPED, ShizukuStatus.NOT_INSTALLED -> SemanticTone.INFO
                }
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
                            Text("2. Shizuku (CPU & Sensor Checks)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            SemanticBadge(label = shizukuStatus.name.replace('_', ' '), tone = tone)
                        }
                        Text(
                            text = "Status: ${shizukuStatus.label}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Guided setup:\n1. Install the open-source Shizuku app and start it via Wireless Debugging (no root required).\n2. Tap 'Check / Authorize Shizuku' below to grant AEGISES read-only access.\n3. If Shizuku stops after a reboot, AEGISES falls back cleanly to Basic mode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm)) {
                            Button(
                                onClick = {
                                    val st = viewModel.shizukuBridge.refreshStatus()
                                    if (st == ShizukuStatus.PERMISSION_REQUIRED) {
                                        viewModel.shizukuBridge.requestPermission()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                            ) {
                                Text("Check / Authorize")
                            }
                        }
                    }
                }
            }
        }
    }
}
