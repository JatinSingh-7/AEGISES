package com.aegises.app.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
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
import androidx.compose.material.icons.outlined.Science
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aegises.app.BuildConfig
import com.aegises.app.R
import com.aegises.app.core.designsystem.AegisesSpacing
import com.aegises.app.core.designsystem.AppThemeMode
import com.aegises.app.core.designsystem.OfflineStatusBanner
import com.aegises.app.core.designsystem.SectionHeader
import com.aegises.app.core.designsystem.SemanticBadge
import com.aegises.app.core.designsystem.SemanticTone
import com.aegises.app.core.util.LocaleHelper
import com.aegises.app.service.advanced.ShizukuStatus
import com.aegises.app.service.notification.AegisesNotificationListener
import com.aegises.app.ui.apps.shizukuBadgeLabel
import com.aegises.app.ui.apps.shizukuStatusLabel
import com.aegises.app.ui.messages.SmsDiagnosticsCard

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
    val showDeletedBanner by viewModel.showDeletedBanner.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var permTick by remember { mutableIntStateOf(0) }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { permTick++ }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permTick++ }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text(stringResource(R.string.settings_delete_dialog_title)) },
            text = { Text(stringResource(R.string.settings_delete_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAllData()
                        showDeleteAllDialog = false
                    },
                ) { Text(stringResource(R.string.settings_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) { Text(stringResource(R.string.common_cancel)) }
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

        if (showDeletedBanner) {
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
                        Text(
                            text = stringResource(R.string.settings_deleted_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { viewModel.clearBanner() }) { Text(stringResource(R.string.common_ok)) }
                    }
                }
            }
        }

        // Language & Theme
        item {
            SectionHeader(title = stringResource(R.string.settings_appearance_header))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(AegisesSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
                ) {
                    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm)) {
                        FilterChip(
                            selected = settings.language == LocaleHelper.LANG_ENGLISH,
                            onClick = { viewModel.setLanguage(LocaleHelper.LANG_ENGLISH) },
                            label = { Text(stringResource(R.string.settings_lang_en)) },
                            modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        )
                        FilterChip(
                            selected = settings.language == LocaleHelper.LANG_HINDI,
                            onClick = { viewModel.setLanguage(LocaleHelper.LANG_HINDI) },
                            label = { Text(stringResource(R.string.settings_lang_hi)) },
                            modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm)) {
                        listOf(
                            AppThemeMode.DARK to stringResource(R.string.settings_theme_dark),
                            AppThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                            AppThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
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

        // Debug-only SMS Lab entry
        if (BuildConfig.DEBUG) {
            item {
                SectionHeader(title = stringResource(R.string.settings_debug_tools_header))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate("sms_lab") },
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
                        Icon(Icons.Outlined.Science, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_sms_lab_title), style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = stringResource(R.string.settings_sms_lab_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Outlined.ChevronRight, contentDescription = stringResource(R.string.sms_lab_title))
                    }
                }
            }
        }

        // Permissions & Protection Channels + Live SMS Diagnostics
        item {
            val smsDiag = remember(permTick, settings.smsAutoScanEnabled) {
                viewModel.smsHelper.evaluateProtectionStatus(settings.smsAutoScanEnabled)
            }
            val isDefaultSms = smsDiag.isDefaultSmsApp
            val notifGranted = AegisesNotificationListener.isNotificationAccessGranted(context)
            SectionHeader(title = stringResource(R.string.settings_perms_header))

            Column(verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md)) {
                SmsDiagnosticsCard(
                    status = smsDiag,
                    onGrantPermissions = {
                        val perms = buildList {
                            add(Manifest.permission.READ_SMS)
                            add(Manifest.permission.RECEIVE_SMS)
                            add(Manifest.permission.SEND_SMS)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }.toTypedArray()
                        smsPermLauncher.launch(perms)
                    },
                    onEnableAutoScan = { viewModel.setSmsAutoScan(true) },
                    onOpenAppInfo = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                )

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
                                Text(stringResource(R.string.settings_auto_sms_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    stringResource(R.string.settings_auto_sms_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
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
                                Text(stringResource(R.string.settings_default_sms_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    stringResource(if (isDefaultSms) R.string.settings_default_sms_on else R.string.settings_default_sms_off),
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
                                Text(stringResource(if (isDefaultSms) R.string.common_active else R.string.settings_set_default))
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_notif_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    stringResource(if (notifGranted) R.string.settings_notif_on else R.string.settings_notif_off),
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
                                Text(stringResource(if (notifGranted) R.string.settings_manage else R.string.settings_enable))
                            }
                        }
                    }
                }
            }
        }

        // Per-app notification monitoring list
        item {
            SectionHeader(title = stringResource(R.string.settings_monitored_apps_header))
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
            SectionHeader(title = stringResource(R.string.settings_privacy_header))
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
                        text = stringResource(R.string.settings_privacy_statement),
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
                            Text(stringResource(R.string.net_live_link_title), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.net_live_link_disclosure), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            Text(stringResource(R.string.net_rule_update_title), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.net_rule_update_disclosure), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.ruleUpdatesEnabled, onCheckedChange = { viewModel.setRuleUpdates(it) })
                    }
                }
            }
        }

        // Advanced Mode entry
        item {
            SectionHeader(title = stringResource(R.string.settings_advanced_header))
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
                        Text(stringResource(R.string.settings_advanced_row_title), style = MaterialTheme.typography.titleSmall)
                        val vpnText = stringResource(if (vpnRunning) R.string.common_active else R.string.common_off)
                        Text(
                            text = stringResource(R.string.behav_status_line, vpnText, shizukuStatusLabel(shizukuStatus)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Outlined.ChevronRight, contentDescription = stringResource(R.string.settings_advanced_row_cd))
                }
            }
        }

        // Trusted senders
        if (trusted.isNotEmpty()) {
            item { SectionHeader(title = stringResource(R.string.settings_trusted_header, trusted.size)) }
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
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.settings_remove_trusted_cd))
                        }
                    }
                }
            }
        }

        // Delete All Data
        item {
            SectionHeader(title = stringResource(R.string.settings_data_reset_header))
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
                Text(stringResource(R.string.settings_delete_all))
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
                title = { Text(stringResource(R.string.adv_title)) },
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.adv_enable_title), style = MaterialTheme.typography.titleMedium)
                            Switch(
                                checked = settings.advancedModeEnabled,
                                onCheckedChange = { viewModel.setAdvancedMode(it) },
                            )
                        }
                        Text(
                            text = stringResource(R.string.adv_enable_desc),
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
                            Text(stringResource(R.string.adv_vpn_title), style = MaterialTheme.typography.titleMedium)
                            SemanticBadge(
                                label = stringResource(if (vpnRunning) R.string.common_active else R.string.common_stopped),
                                tone = if (vpnRunning) SemanticTone.VERIFIED else SemanticTone.INFO,
                            )
                        }
                        Text(
                            text = stringResource(R.string.adv_vpn_desc),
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
                            Text(stringResource(if (vpnRunning) R.string.adv_vpn_stop else R.string.adv_vpn_start))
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
                            Text(stringResource(R.string.adv_shizuku_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            SemanticBadge(label = shizukuBadgeLabel(shizukuStatus), tone = tone)
                        }
                        Text(
                            text = stringResource(R.string.adv_shizuku_status_prefix, shizukuStatusLabel(shizukuStatus)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.adv_shizuku_guide),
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
                                Text(stringResource(R.string.adv_shizuku_check_btn))
                            }
                        }
                    }
                }
            }
        }
    }
}
