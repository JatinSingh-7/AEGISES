package com.aegises.app.ui.messages

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.ContentPasteSearch
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalPhone
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.SmsThreadSummary
import com.aegises.app.service.sms.SmsInactiveReason
import com.aegises.app.service.sms.SmsProtectionStatus
import com.aegises.app.ui.home.scanSourceLabel
import com.aegises.app.ui.home.verdictLabel
import com.aegises.app.ui.home.verdictToTone
import java.text.DateFormat
import java.util.Date

private fun buildSmsPermissionsRequest(): Array<String> = buildList {
    add(Manifest.permission.READ_SMS)
    add(Manifest.permission.RECEIVE_SMS)
    add(Manifest.permission.SEND_SMS)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}.toTypedArray()

@Composable
fun MessagesTabScreen(
    viewModel: MessagesViewModel,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { viewModel.refreshInbox() }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { viewModel.refreshInbox() }

    LaunchedEffect(Unit) { viewModel.refreshInbox() }

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            if (state.hasSmsPermission) {
                FloatingActionButton(
                    onClick = { onNavigate("compose_sms") },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(Icons.Outlined.AddComment, contentDescription = stringResource(R.string.msg_compose_cd))
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = AegisesSpacing.pageMargin,
                end = AegisesSpacing.pageMargin,
                top = AegisesSpacing.md,
                bottom = 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
        ) {
            if (!isOnline) {
                item { OfflineStatusBanner() }
            }

            // Manual scanning tools always available even if user denies SMS permission
            item {
                SectionHeader(title = stringResource(R.string.msg_manual_scanners))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                ) {
                    OutlinedButton(
                        onClick = { onNavigate("manual_scan") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.ContentPasteSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.msg_btn_paste), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onNavigate("screenshot_ocr") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.msg_btn_ocr), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onNavigate("link_checker") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.msg_btn_link), maxLines = 1)
                    }
                }
            }

            // Live SMS Scanning Diagnostics Card (explains clearly WHY scanning/alerts are inactive)
            state.protectionStatus?.let { diag ->
                item {
                    SmsDiagnosticsCard(
                        status = diag,
                        onGrantPermissions = { smsPermLauncher.launch(buildSmsPermissionsRequest()) },
                        onEnableAutoScan = { viewModel.enableAutoScan() },
                        onOpenAppInfo = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                    )
                }
            }

            // Default SMS App offer card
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
                            Text(
                                text = stringResource(R.string.msg_default_sms_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            SemanticBadge(
                                label = stringResource(if (state.isDefaultSmsApp) R.string.common_active else R.string.common_optional),
                                tone = if (state.isDefaultSmsApp) SemanticTone.VERIFIED else SemanticTone.INFO,
                            )
                        }
                        Text(
                            text = stringResource(
                                if (state.isDefaultSmsApp) R.string.msg_default_sms_active_desc
                                else R.string.msg_default_sms_inactive_desc,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!state.isDefaultSmsApp) {
                            Button(
                                onClick = {
                                    viewModel.smsHelper.createRequestDefaultSmsIntent()?.let {
                                        defaultSmsLauncher.launch(it)
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                            ) {
                                Text(stringResource(R.string.msg_set_default_sms))
                            }
                        }
                    }
                }
            }

            item { SectionHeader(title = stringResource(R.string.msg_sms_inbox_header)) }

            if (!state.hasSmsPermission) {
                item {
                    AegisesPermissionDeniedCard(
                        title = stringResource(R.string.msg_perm_title),
                        rationale = stringResource(R.string.msg_perm_rationale),
                        actionLabel = stringResource(R.string.msg_perm_allow),
                        onAction = { smsPermLauncher.launch(buildSmsPermissionsRequest()) },
                        secondaryLabel = stringResource(R.string.msg_perm_paste_manual),
                        onSecondary = { onNavigate("manual_scan") },
                    )
                }
            } else if (state.isLoadingThreads) {
                item { AegisesLoadingState(stringResource(R.string.msg_loading_threads)) }
            } else if (state.threads.isEmpty()) {
                item {
                    AegisesEmptyState(
                        title = stringResource(R.string.msg_empty_threads_title),
                        description = stringResource(R.string.msg_empty_threads_desc),
                        icon = Icons.Outlined.Sms,
                        actionLabel = stringResource(R.string.msg_compose_action),
                        onAction = { onNavigate("compose_sms") },
                    )
                }
            } else {
                items(state.threads, key = { it.threadId }) { thread ->
                    SmsThreadRow(
                        thread = thread,
                        onClick = {
                            val encodedAddr = Uri.encode(thread.address)
                            onNavigate("conversation/${thread.threadId}/$encodedAddr")
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun SmsDiagnosticsCard(
    status: SmsProtectionStatus,
    onGrantPermissions: () -> Unit,
    onEnableAutoScan: () -> Unit,
    onOpenAppInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fullyActive = status.isScanningActive && status.hasNotificationPermission
    val tone = when {
        fullyActive -> SemanticTone.VERIFIED
        status.isScanningActive -> SemanticTone.WARNING
        else -> SemanticTone.CRITICAL
    }
    val titleRes = when {
        fullyActive -> R.string.sms_diag_title_active
        status.isScanningActive -> R.string.sms_diag_title_partial
        else -> R.string.sms_diag_title_inactive
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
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
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                SemanticBadge(
                    label = stringResource(if (fullyActive) R.string.common_active else R.string.status_attention),
                    tone = tone,
                )
            }

            if (status.inactiveReasons.isEmpty()) {
                Text(
                    text = stringResource(R.string.sms_diag_active_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                status.inactiveReasons.forEach { reason ->
                    val reasonText = when (reason) {
                        SmsInactiveReason.NO_TELEPHONY_HARDWARE -> stringResource(R.string.sms_diag_reason_no_telephony)
                        SmsInactiveReason.RECEIVE_SMS_DENIED -> stringResource(R.string.sms_diag_reason_receive_denied)
                        SmsInactiveReason.READ_SMS_DENIED -> stringResource(R.string.sms_diag_reason_read_denied)
                        SmsInactiveReason.AUTO_SCAN_DISABLED_IN_SETTINGS -> stringResource(R.string.sms_diag_reason_autoscan_off)
                        SmsInactiveReason.NOTIFICATIONS_DENIED -> stringResource(R.string.sms_diag_reason_notif_denied)
                    }
                    Text(
                        text = "• $reasonText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (SmsInactiveReason.RECEIVE_SMS_DENIED in status.inactiveReasons ||
                    SmsInactiveReason.READ_SMS_DENIED in status.inactiveReasons
                ) {
                    Text(
                        text = stringResource(R.string.sms_diag_restricted_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                ) {
                    if (SmsInactiveReason.RECEIVE_SMS_DENIED in status.inactiveReasons ||
                        SmsInactiveReason.READ_SMS_DENIED in status.inactiveReasons ||
                        SmsInactiveReason.NOTIFICATIONS_DENIED in status.inactiveReasons
                    ) {
                        Button(
                            onClick = onGrantPermissions,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text(stringResource(R.string.sms_diag_fix_permissions))
                        }
                    }
                    if (SmsInactiveReason.AUTO_SCAN_DISABLED_IN_SETTINGS in status.inactiveReasons) {
                        Button(
                            onClick = onEnableAutoScan,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text(stringResource(R.string.sms_diag_enable_autoscan))
                        }
                    }
                }
                OutlinedButton(
                    onClick = onOpenAppInfo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Text(stringResource(R.string.sms_diag_open_app_info))
                }
            }
        }
    }
}

@Composable
private fun SmsThreadRow(thread: SmsThreadSummary, onClick: () -> Unit) {
    val timeText = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(thread.timestampMs))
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
                    text = thread.address,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                thread.latestVerdict?.let { v ->
                    Spacer(Modifier.width(8.dp))
                    SemanticBadge(label = verdictLabel(v), tone = verdictToTone(v))
                }
            }
            Text(
                text = thread.snippet,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = stringResource(R.string.msg_thread_meta, thread.messageCount, timeText) +
                if (thread.unreadCount > 0) stringResource(R.string.msg_thread_unread, thread.unreadCount) else ""
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationDetailScreen(
    threadId: Long,
    address: String,
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
    onOpenScanResult: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var replyText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(threadId) { viewModel.loadThread(threadId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(address, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(AegisesSpacing.pageMargin),
                verticalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
            ) {
                items(state.activeThreadMessages, key = { it.id }) { msg ->
                    val container = if (msg.isIncoming) {
                        MaterialTheme.colorScheme.surfaceContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                    val contentColor = if (msg.isIncoming) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = container,
                    ) {
                        Column(
                            modifier = Modifier.padding(AegisesSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(msg.body, style = MaterialTheme.typography.bodyMedium, color = contentColor)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                        .format(Date(msg.timestampMs)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = contentColor.copy(alpha = 0.75f),
                                )
                                if (msg.isIncoming) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.scanManualMessage(
                                                text = msg.body,
                                                sender = msg.address,
                                                source = ScanSource.SMS_INCOMING,
                                                onComplete = onOpenScanResult,
                                            )
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                                    ) {
                                        Text(stringResource(R.string.conv_check_scam))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AegisesSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
            ) {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    placeholder = { Text(stringResource(R.string.conv_reply_placeholder)) },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                )
                IconButton(
                    onClick = {
                        val toSend = replyText
                        viewModel.sendSms(address, toSend, refreshThreadId = threadId) {
                            replyText = ""
                        }
                    },
                    enabled = replyText.isNotBlank() && !state.isSendingSms,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = stringResource(R.string.conv_send_cd))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeSmsScreen(
    initialRecipient: String = "",
    initialBody: String = "",
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var recipient by rememberSaveable { mutableStateOf(initialRecipient) }
    var body by rememberSaveable { mutableStateOf(initialBody) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compose_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(AegisesSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
        ) {
            state.error?.let { err ->
                AegisesErrorState(message = err, onRetry = { viewModel.clearStatusMessage() })
            }
            OutlinedTextField(
                value = recipient,
                onValueChange = { recipient = it },
                label = { Text(stringResource(R.string.compose_recipient_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text(stringResource(R.string.compose_message_label)) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    viewModel.sendSms(recipient, body) { onBack() }
                },
                enabled = recipient.isNotBlank() && body.isNotBlank() && !state.isSendingSms,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
            ) {
                Text(stringResource(if (state.isSendingSms) R.string.compose_sending else R.string.compose_send))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualScanScreen(
    initialText: String = "",
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
    onScanComplete: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    var sender by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf(initialText) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.manual_title)) },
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
            if (!isOnline) {
                item { OfflineStatusBanner() }
            }
            item {
                Text(
                    text = stringResource(R.string.manual_privacy_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                OutlinedTextField(
                    value = sender,
                    onValueChange = { sender = it },
                    label = { Text(stringResource(R.string.manual_sender_label)) },
                    placeholder = { Text(stringResource(R.string.manual_sender_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text(stringResource(R.string.manual_message_label)) },
                    placeholder = { Text(stringResource(R.string.manual_message_placeholder)) },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            state.error?.let { err ->
                item { AegisesErrorState(message = err, onRetry = { viewModel.clearStatusMessage() }) }
            }
            item {
                Button(
                    onClick = {
                        viewModel.scanManualMessage(
                            text = message,
                            sender = sender.ifBlank { null },
                            source = if (initialText.isNotBlank()) ScanSource.SHARED_TEXT else ScanSource.MANUAL_TEXT,
                            onComplete = onScanComplete,
                        )
                    },
                    enabled = message.isNotBlank() && !state.isScanning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Text(stringResource(if (state.isScanning) R.string.manual_analyzing else R.string.manual_submit))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenshotOcrScreen(
    initialImageUri: Uri? = null,
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
    onScanComplete: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.runScreenshotOcr(uri)
    }

    LaunchedEffect(initialImageUri) {
        if (initialImageUri != null) viewModel.runScreenshotOcr(initialImageUri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ocr_title)) },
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
                    text = stringResource(R.string.ocr_privacy_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ocr_pick_button))
                }
            }
            if (state.isRunningOcr) {
                item { AegisesLoadingState(stringResource(R.string.ocr_loading)) }
            }
            state.ocrError?.let { err ->
                item {
                    AegisesErrorState(
                        message = err,
                        actionLabel = stringResource(R.string.ocr_pick_another),
                        onRetry = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = state.ocrText,
                    onValueChange = { viewModel.updateOcrText(it) },
                    label = { Text(stringResource(R.string.ocr_text_label)) },
                    minLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(
                    onClick = {
                        viewModel.scanManualMessage(
                            text = state.ocrText,
                            sender = null,
                            source = ScanSource.SCREENSHOT_OCR,
                            onComplete = onScanComplete,
                        )
                    },
                    enabled = state.ocrText.isNotBlank() && !state.isScanning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Text(stringResource(if (state.isScanning) R.string.ocr_scanning else R.string.ocr_scan_button))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkCheckerScreen(
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val globalOptIn by viewModel.liveLinkOptIn.collectAsStateWithLifecycle()
    var urlInput by rememberSaveable { mutableStateOf("") }
    var useLiveNetwork by rememberSaveable(globalOptIn) { mutableStateOf(globalOptIn) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.link_title)) },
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
            if (!isOnline) {
                item { OfflineStatusBanner() }
            }
            item {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(stringResource(R.string.link_input_label)) },
                    placeholder = { Text(stringResource(R.string.link_input_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Surface(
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
                            Text(
                                text = stringResource(R.string.net_live_link_title),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = useLiveNetwork && isOnline,
                                onCheckedChange = { useLiveNetwork = it },
                                enabled = isOnline,
                            )
                        }
                        Text(
                            text = stringResource(R.string.net_live_link_disclosure),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                Button(
                    onClick = { viewModel.checkLink(urlInput, enableNetworkForThisCheck = useLiveNetwork) },
                    enabled = urlInput.isNotBlank() && !state.isCheckingLink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                ) {
                    Text(stringResource(if (state.isCheckingLink) R.string.link_checking else R.string.link_check_button))
                }
            }
            if (state.isCheckingLink) {
                item { AegisesLoadingState(stringResource(R.string.link_loading)) }
            }
            state.linkResult?.let { res ->
                item {
                    RiskScoreCard(
                        score = res.riskScore,
                        verdictLabel = verdictLabel(res.verdict),
                        tone = verdictToTone(res.verdict),
                        summary = stringResource(
                            if (res.onlineChecked) R.string.link_summary_online else R.string.link_summary_offline,
                            res.host,
                        ),
                    )
                }
                if (res.redirectChain.size > 1) {
                    item {
                        SectionHeader(title = stringResource(R.string.link_redirects_header, res.redirectChain.size - 1))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(AegisesSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                res.redirectChain.forEachIndexed { idx, hop ->
                                    Text("${idx + 1}. $hop", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                res.tlsCertificate?.let { cert ->
                    item {
                        SectionHeader(title = stringResource(R.string.link_tls_header))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(AegisesSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val unknown = stringResource(R.string.common_unknown)
                                Text(stringResource(R.string.link_tls_subject, cert.subjectCommonName ?: unknown), style = MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.link_tls_issuer, cert.issuerCommonName ?: unknown), style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = stringResource(if (cert.isExpired) R.string.link_tls_expired else R.string.link_tls_valid),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (cert.isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item { SectionHeader(title = stringResource(R.string.link_reasons_header)) }
                items(res.reasons) { r ->
                    EvidenceItemRow(
                        title = r.title,
                        detail = r.detail,
                        tone = reasonToTone(r.severity),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreatResultScreen(
    scanId: Long,
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
    onOpenEmergency: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(scanId) { viewModel.loadScanResult(scanId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.result_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        val result = state.selectedScanResult
        if (result == null) {
            AegisesLoadingState(stringResource(R.string.result_loading), modifier = Modifier.padding(padding))
            return@Scaffold
        }

        val verdictText = verdictLabel(result.verdict)
        val sourceText = scanSourceLabel(result.source)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(AegisesSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
        ) {
            // 1. One clear score visual
            item {
                val summary = buildString {
                    append(stringResource(R.string.result_source, sourceText))
                    result.sender?.let { append(stringResource(R.string.result_sender, it)) }
                    if (result.strongEvidenceOverride) append(stringResource(R.string.result_strong_override))
                    if (result.isSimulated) append(stringResource(R.string.result_simulated_note))
                }
                RiskScoreCard(
                    score = result.score,
                    verdictLabel = verdictText,
                    tone = verdictToTone(result.verdict),
                    summary = summary,
                )
            }

            if (result.isSimulated) {
                item {
                    SemanticBadge(
                        label = stringResource(R.string.badge_simulated),
                        tone = SemanticTone.INFO,
                    )
                }
            }

            // 2. Reasons list
            item { SectionHeader(title = stringResource(R.string.result_why_header, verdictText)) }
            items(result.reasons) { r ->
                EvidenceItemRow(
                    title = r.title,
                    detail = r.detail,
                    tone = reasonToTone(r.severity),
                )
            }

            // Message snippet preview
            item {
                SectionHeader(title = stringResource(R.string.result_preview_header))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = result.contentPreview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(AegisesSpacing.md),
                    )
                }
            }

            // 3. Recommended next actions
            if (result.recommendedActions.isNotEmpty()) {
                item { SectionHeader(title = stringResource(R.string.result_next_header)) }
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
                            result.recommendedActions.forEachIndexed { idx, step ->
                                Text(
                                    text = "${idx + 1}. $step",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            // 4. Local Feedback & Emergency Help actions
            item {
                SectionHeader(title = stringResource(R.string.result_actions_header))
                Column(verticalArrangement = Arrangement.spacedBy(AegisesSpacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AegisesSpacing.sm),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.submitFeedback(result.id, "SCAM") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text(stringResource(if (result.userFeedback == "SCAM") R.string.action_marked_scam else R.string.action_mark_scam))
                        }
                        OutlinedButton(
                            onClick = { viewModel.submitFeedback(result.id, "SAFE") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text(stringResource(if (result.userFeedback == "SAFE") R.string.action_marked_safe else R.string.action_mark_safe))
                        }
                    }

                    if (!result.sender.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { viewModel.trustSender(result.sender) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.MarkEmailRead, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.result_trust_sender, result.sender))
                        }
                    }

                    Button(
                        onClick = onOpenEmergency,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.LocalPhone, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.result_emergency_btn))
                    }
                }
            }
        }
    }
}

fun reasonToTone(severity: ReasonSeverity): SemanticTone = when (severity) {
    ReasonSeverity.INFO -> SemanticTone.INFO
    ReasonSeverity.WARNING -> SemanticTone.WARNING
    ReasonSeverity.CRITICAL -> SemanticTone.CRITICAL
}
