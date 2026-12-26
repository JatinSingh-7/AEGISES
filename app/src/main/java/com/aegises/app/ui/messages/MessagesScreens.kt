package com.aegises.app.ui.messages

import android.Manifest
import android.net.Uri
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.aegises.app.core.security.NetworkDisclosurePolicy
import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.domain.model.ScanSource
import com.aegises.app.domain.model.SmsThreadSummary
import com.aegises.app.ui.home.verdictToTone
import java.text.DateFormat
import java.util.Date

@Composable
fun MessagesTabScreen(
    viewModel: MessagesViewModel,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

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
                    Icon(Icons.Outlined.AddComment, contentDescription = "Compose new SMS")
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
                SectionHeader(title = "Manual scanners")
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
                        Text("Paste", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onNavigate("screenshot_ocr") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("OCR", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onNavigate("link_checker") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Link", maxLines = 1)
                    }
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
                                text = "Default SMS protection",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            SemanticBadge(
                                label = if (state.isDefaultSmsApp) "Active" else "Optional",
                                tone = if (state.isDefaultSmsApp) SemanticTone.VERIFIED else SemanticTone.INFO,
                            )
                        }
                        Text(
                            text = if (state.isDefaultSmsApp) {
                                "AEGISES is your default SMS app. Incoming SMS and MMS are stored directly in Android's messaging database and scanned on-device."
                            } else {
                                "Set AEGISES as your default SMS app for a full protected inbox (send, receive, MMS, and live TRAI header checks), or keep using manual scan."
                            },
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
                                Text("Set as Default SMS app")
                            }
                        }
                    }
                }
            }

            item { SectionHeader(title = "SMS inbox") }

            if (!state.hasSmsPermission) {
                item {
                    AegisesPermissionDeniedCard(
                        title = "SMS permission not granted",
                        rationale = "Allow SMS access to read your inbox and automatically flag fake KYC, UPI, and bank messages on-device. You can still paste messages or scan screenshots without this permission.",
                        actionLabel = "Allow SMS access",
                        onAction = {
                            smsPermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.READ_SMS,
                                    Manifest.permission.RECEIVE_SMS,
                                    Manifest.permission.SEND_SMS,
                                ),
                            )
                        },
                        secondaryLabel = "Paste manually",
                        onSecondary = { onNavigate("manual_scan") },
                    )
                }
            } else if (state.isLoadingThreads) {
                item { AegisesLoadingState("Loading SMS conversations on-device...") }
            } else if (state.threads.isEmpty()) {
                item {
                    AegisesEmptyState(
                        title = "No SMS conversations found",
                        description = "Incoming and sent messages on this device will appear here.",
                        icon = Icons.Outlined.Sms,
                        actionLabel = "Compose SMS",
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
                    SemanticBadge(label = v.displayName, tone = verdictToTone(v))
                }
            }
            Text(
                text = thread.snippet,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${thread.messageCount} message(s) • $timeText" +
                    if (thread.unreadCount > 0) " • ${thread.unreadCount} unread" else "",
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
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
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
                                        Text("Check scam risk")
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
                    placeholder = { Text("Reply via SMS") },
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
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send SMS")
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
                title = { Text("New SMS message") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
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
                label = { Text("Recipient phone number") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Message") },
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
                Text(if (state.isSendingSms) "Sending..." else "Send SMS")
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
                title = { Text("Scan message or SMS") },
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
            if (!isOnline) {
                item { OfflineStatusBanner() }
            }
            item {
                Text(
                    text = "Analyzes English, Hindi, and Hinglish text completely on your phone. Nothing is uploaded.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                OutlinedTextField(
                    value = sender,
                    onValueChange = { sender = it },
                    label = { Text("Sender ID or phone number (optional)") },
                    placeholder = { Text("e.g. VM-HDFCBK-S or +919876543210") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Paste message text") },
                    placeholder = { Text("Paste SMS, WhatsApp, or email text here...") },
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
                    Text(if (state.isScanning) "Analyzing on-device..." else "Check for scam signals")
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
                title = { Text("Screenshot OCR scan") },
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
                Text(
                    text = "Uses on-device ML Kit OCR (Latin + Devanagari). Images never leave your phone. Review and edit the extracted text before scanning.",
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
                    Text("Pick screenshot from gallery")
                }
            }
            if (state.isRunningOcr) {
                item { AegisesLoadingState("Reading Latin & Devanagari text on-device...") }
            }
            state.ocrError?.let { err ->
                item {
                    AegisesErrorState(
                        message = err,
                        actionLabel = "Pick another image",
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
                    label = { Text("Extracted text (editable)") },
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
                    Text(if (state.isScanning) "Scanning..." else "Scan extracted text")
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
                title = { Text("Link checker") },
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
            if (!isOnline) {
                item { OfflineStatusBanner() }
            }
            item {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Enter URL or domain") },
                    placeholder = { Text("e.g. https://sbi-kyc-update.xyz or bit.ly/...") },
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
                                text = NetworkDisclosurePolicy.LIVE_LINK_CHECK_TITLE,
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
                            text = NetworkDisclosurePolicy.LIVE_LINK_CHECK_DISCLOSURE,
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
                    Text(if (state.isCheckingLink) "Inspecting link..." else "Check link")
                }
            }
            if (state.isCheckingLink) {
                item { AegisesLoadingState("Checking lookalikes, Punycode, and redirects...") }
            }
            state.linkResult?.let { res ->
                item {
                    RiskScoreCard(
                        score = res.riskScore,
                        verdictLabel = res.verdict.displayName,
                        tone = verdictToTone(res.verdict),
                        summary = "Host: ${res.host}" + if (res.onlineChecked) " • Live redirect/TLS check completed" else " • Offline check only",
                    )
                }
                if (res.redirectChain.size > 1) {
                    item {
                        SectionHeader(title = "Redirect chain (${res.redirectChain.size - 1} hop(s))")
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
                        SectionHeader(title = "HTTPS certificate details")
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(AegisesSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Subject CN: ${cert.subjectCommonName ?: "Unknown"}", style = MaterialTheme.typography.bodySmall)
                                Text("Issuer CN: ${cert.issuerCommonName ?: "Unknown"}", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = if (cert.isExpired) "Status: Expired or not yet valid" else "Status: Valid window (HTTPS alone does not prove safety)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (cert.isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item { SectionHeader(title = "Reasons") }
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
                title = { Text("Threat analysis") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val result = state.selectedScanResult
        if (result == null) {
            AegisesLoadingState("Loading scan details...", modifier = Modifier.padding(padding))
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(AegisesSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(AegisesSpacing.md),
        ) {
            // 1. One clear score visual
            item {
                RiskScoreCard(
                    score = result.score,
                    verdictLabel = result.verdict.displayName,
                    tone = verdictToTone(result.verdict),
                    summary = buildString {
                        append("Source: ${result.source.displayName}")
                        result.sender?.let { append(" • Sender: $it") }
                        if (result.strongEvidenceOverride) append(" • Strong evidence override")
                    },
                )
            }

            // 2. Reasons list
            item { SectionHeader(title = "Why AEGISES rated this ${result.verdict.displayName.lowercase()}") }
            items(result.reasons) { r ->
                EvidenceItemRow(
                    title = r.title,
                    detail = r.detail,
                    tone = reasonToTone(r.severity),
                )
            }

            // Message snippet preview
            item {
                SectionHeader(title = "Scanned preview")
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
                item { SectionHeader(title = "What to do next") }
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
                SectionHeader(title = "Actions & local feedback")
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
                            Text(if (result.userFeedback == "SCAM") "Marked scam" else "Mark as scam")
                        }
                        OutlinedButton(
                            onClick = { viewModel.submitFeedback(result.id, "SAFE") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AegisesSpacing.minTouchTarget),
                        ) {
                            Text(if (result.userFeedback == "SAFE") "Marked safe" else "Mark safe")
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
                            Text("Trust sender '${result.sender}' locally")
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
                        Text("Emergency Help & 1930 Helpline")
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
