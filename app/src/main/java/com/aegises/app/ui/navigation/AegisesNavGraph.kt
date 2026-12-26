package com.aegises.app.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aegises.app.BuildConfig
import com.aegises.app.R
import com.aegises.app.ui.apps.ApkScannerScreen
import com.aegises.app.ui.apps.AppDetailScreen
import com.aegises.app.ui.apps.AppsTabScreen
import com.aegises.app.ui.apps.AppsViewModel
import com.aegises.app.ui.apps.BehaviourMonitorScreen
import com.aegises.app.ui.apps.PermissionHistoryScreen
import com.aegises.app.ui.assistant.EmergencyHelpScreen
import com.aegises.app.ui.assistant.OfflineAssistantScreen
import com.aegises.app.ui.history.HistoryTabScreen
import com.aegises.app.ui.history.HistoryViewModel
import com.aegises.app.ui.history.WeeklyReportScreen
import com.aegises.app.ui.home.HomeScreen
import com.aegises.app.ui.home.HomeViewModel
import com.aegises.app.ui.messages.ComposeSmsScreen
import com.aegises.app.ui.messages.ConversationDetailScreen
import com.aegises.app.ui.messages.LinkCheckerScreen
import com.aegises.app.ui.messages.ManualScanScreen
import com.aegises.app.ui.messages.MessagesTabScreen
import com.aegises.app.ui.messages.MessagesViewModel
import com.aegises.app.ui.messages.ScreenshotOcrScreen
import com.aegises.app.ui.messages.ThreatResultScreen
import com.aegises.app.ui.settings.AdvancedModeSetupScreen
import com.aegises.app.ui.settings.SettingsTabScreen
import com.aegises.app.ui.settings.SettingsViewModel
import com.aegises.app.ui.smslab.SmsLabScreen
import com.aegises.app.ui.smslab.SmsLabViewModel

data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination("home", R.string.nav_home, Icons.Outlined.Home),
    TopLevelDestination("messages", R.string.nav_messages, Icons.Outlined.Sms),
    TopLevelDestination("apps", R.string.nav_apps, Icons.Outlined.Apps),
    TopLevelDestination("history", R.string.nav_history, Icons.Outlined.History),
    TopLevelDestination("settings", R.string.nav_settings, Icons.Outlined.Settings),
)

data class LaunchDeepLink(
    val sharedText: String? = null,
    val sharedImageUri: Uri? = null,
    val openScanId: Long? = null,
    val composeRecipient: String? = null,
    val composeBody: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AegisesAppShell(
    deepLink: LaunchDeepLink? = null,
    onDeepLinkConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "home"
    val isTopLevel = TOP_LEVEL_DESTINATIONS.any { it.route == currentRoute }

    val homeViewModel: HomeViewModel = hiltViewModel()
    val messagesViewModel: MessagesViewModel = hiltViewModel()
    val appsViewModel: AppsViewModel = hiltViewModel()
    val historyViewModel: HistoryViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()

    LaunchedEffect(deepLink) {
        if (deepLink == null) return@LaunchedEffect
        when {
            deepLink.openScanId != null && deepLink.openScanId > 0L -> {
                navController.navigate("scan_result/${deepLink.openScanId}")
            }
            !deepLink.sharedText.isNullOrBlank() -> {
                navController.navigate("manual_scan?text=${Uri.encode(deepLink.sharedText)}")
            }
            deepLink.sharedImageUri != null -> {
                navController.navigate("screenshot_ocr?uri=${Uri.encode(deepLink.sharedImageUri.toString())}")
            }
            !deepLink.composeRecipient.isNullOrBlank() || !deepLink.composeBody.isNullOrBlank() -> {
                val r = Uri.encode(deepLink.composeRecipient.orEmpty())
                val b = Uri.encode(deepLink.composeBody.orEmpty())
                navController.navigate("compose_sms?recipient=$r&body=$b")
            }
        }
        onDeepLinkConsumed()
    }

    fun navigateTo(route: String) {
        val isTab = TOP_LEVEL_DESTINATIONS.any { it.route == route }
        if (isTab) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(route)
        }
    }

    Scaffold(
        topBar = {
            if (isTopLevel) {
                val title = when (currentRoute) {
                    "home" -> stringResource(R.string.app_name)
                    "messages" -> stringResource(R.string.nav_messages)
                    "apps" -> stringResource(R.string.nav_apps)
                    "history" -> stringResource(R.string.nav_history)
                    "settings" -> stringResource(R.string.nav_settings)
                    else -> stringResource(R.string.app_name)
                }
                TopAppBar(
                    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            }
        },
        bottomBar = {
            if (isTopLevel) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    TOP_LEVEL_DESTINATIONS.forEach { dest ->
                        val selected = currentRoute == dest.route
                        val label = stringResource(dest.labelRes)
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTo(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(if (isTopLevel) innerPadding else androidx.compose.foundation.layout.PaddingValues()),
        ) {
            composable("home") {
                HomeScreen(viewModel = homeViewModel, onNavigate = ::navigateTo)
            }
            composable("messages") {
                MessagesTabScreen(viewModel = messagesViewModel, onNavigate = ::navigateTo)
            }
            composable("apps") {
                AppsTabScreen(viewModel = appsViewModel, onNavigate = ::navigateTo)
            }
            composable("history") {
                HistoryTabScreen(viewModel = historyViewModel, onNavigate = ::navigateTo)
            }
            composable("settings") {
                SettingsTabScreen(viewModel = settingsViewModel, onNavigate = ::navigateTo)
            }

            composable(
                route = "manual_scan?text={text}",
                arguments = listOf(navArgument("text") { type = NavType.StringType; defaultValue = "" }),
            ) { entry ->
                val initial = entry.arguments?.getString("text").orEmpty()
                ManualScanScreen(
                    initialText = initial,
                    viewModel = messagesViewModel,
                    onBack = { navController.popBackStack() },
                    onScanComplete = { scanId -> navController.navigate("scan_result/$scanId") },
                )
            }

            composable("manual_scan") {
                ManualScanScreen(
                    initialText = "",
                    viewModel = messagesViewModel,
                    onBack = { navController.popBackStack() },
                    onScanComplete = { scanId -> navController.navigate("scan_result/$scanId") },
                )
            }

            composable(
                route = "screenshot_ocr?uri={uri}",
                arguments = listOf(navArgument("uri") { type = NavType.StringType; defaultValue = "" }),
            ) { entry ->
                val uriStr = entry.arguments?.getString("uri").orEmpty()
                val parsedUri = uriStr.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                ScreenshotOcrScreen(
                    initialImageUri = parsedUri,
                    viewModel = messagesViewModel,
                    onBack = { navController.popBackStack() },
                    onScanComplete = { scanId -> navController.navigate("scan_result/$scanId") },
                )
            }

            composable("screenshot_ocr") {
                ScreenshotOcrScreen(
                    initialImageUri = null,
                    viewModel = messagesViewModel,
                    onBack = { navController.popBackStack() },
                    onScanComplete = { scanId -> navController.navigate("scan_result/$scanId") },
                )
            }

            composable("link_checker") {
                LinkCheckerScreen(
                    viewModel = messagesViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = "scan_result/{scanId}",
                arguments = listOf(navArgument("scanId") { type = NavType.LongType }),
            ) { entry ->
                val scanId = entry.arguments?.getLong("scanId") ?: 0L
                ThreatResultScreen(
                    scanId = scanId,
                    viewModel = messagesViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenEmergency = { navController.navigate("emergency_help") },
                )
            }

            composable(
                route = "conversation/{threadId}/{address}",
                arguments = listOf(
                    navArgument("threadId") { type = NavType.LongType },
                    navArgument("address") { type = NavType.StringType },
                ),
            ) { entry ->
                val threadId = entry.arguments?.getLong("threadId") ?: 0L
                val address = Uri.decode(entry.arguments?.getString("address").orEmpty())
                ConversationDetailScreen(
                    threadId = threadId,
                    address = address,
                    viewModel = messagesViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenScanResult = { id -> navController.navigate("scan_result/$id") },
                )
            }

            composable(
                route = "compose_sms?recipient={recipient}&body={body}",
                arguments = listOf(
                    navArgument("recipient") { type = NavType.StringType; defaultValue = "" },
                    navArgument("body") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { entry ->
                ComposeSmsScreen(
                    initialRecipient = Uri.decode(entry.arguments?.getString("recipient").orEmpty()),
                    initialBody = Uri.decode(entry.arguments?.getString("body").orEmpty()),
                    viewModel = messagesViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable("compose_sms") {
                ComposeSmsScreen(
                    viewModel = messagesViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = "app_detail/{pkg}",
                arguments = listOf(navArgument("pkg") { type = NavType.StringType }),
            ) { entry ->
                val pkg = Uri.decode(entry.arguments?.getString("pkg").orEmpty())
                AppDetailScreen(
                    packageName = pkg,
                    viewModel = appsViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable("apk_scanner") {
                ApkScannerScreen(viewModel = appsViewModel, onBack = { navController.popBackStack() })
            }

            composable("permission_history") {
                PermissionHistoryScreen(viewModel = appsViewModel, onBack = { navController.popBackStack() })
            }

            composable("behaviour_monitor") {
                BehaviourMonitorScreen(
                    viewModel = appsViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenAdvancedSetup = { navController.navigate("advanced_setup") },
                )
            }

            composable("advanced_setup") {
                AdvancedModeSetupScreen(
                    viewModel = settingsViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable("offline_assistant") {
                OfflineAssistantScreen(
                    onBack = { navController.popBackStack() },
                    onOpenEmergency = { navController.navigate("emergency_help") },
                )
            }

            composable("emergency_help") {
                EmergencyHelpScreen(onBack = { navController.popBackStack() })
            }

            composable("weekly_report") {
                WeeklyReportScreen(
                    viewModel = historyViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            if (BuildConfig.DEBUG) {
                composable("sms_lab") {
                    val smsLabViewModel: SmsLabViewModel = hiltViewModel()
                    SmsLabScreen(
                        viewModel = smsLabViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenScanResult = { scanId -> navController.navigate("scan_result/$scanId") },
                    )
                }
            }
        }
    }
}
