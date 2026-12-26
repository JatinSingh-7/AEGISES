package com.aegises.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aegises.app.core.designsystem.AegisesTheme
import com.aegises.app.data.local.SettingsDataStore
import com.aegises.app.data.local.UserSettings
import com.aegises.app.service.notification.NotificationHelper
import com.aegises.app.service.sms.ComposeSmsActivity
import com.aegises.app.ui.navigation.AegisesAppShell
import com.aegises.app.ui.navigation.LaunchDeepLink
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var settingsDataStore: SettingsDataStore

    private var pendingDeepLink by mutableStateOf<LaunchDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDeepLink = parseLaunchIntent(intent)

        setContent {
            val settings by settingsDataStore.settingsFlow.collectAsStateWithLifecycle(initialValue = UserSettings())
            AegisesTheme(themeMode = settings.themeMode) {
                AegisesAppShell(
                    deepLink = pendingDeepLink,
                    onDeepLinkConsumed = { pendingDeepLink = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink = parseLaunchIntent(intent)
    }

    private fun parseLaunchIntent(intent: Intent?): LaunchDeepLink? {
        if (intent == null) return null
        val scanId = intent.getLongExtra(NotificationHelper.EXTRA_OPEN_SCAN_ID, -1L)
        if (scanId > 0L) {
            return LaunchDeepLink(openScanId = scanId)
        }
        val composeRecipient = intent.getStringExtra(ComposeSmsActivity.EXTRA_SMS_RECIPIENT)
        val composeBody = intent.getStringExtra(ComposeSmsActivity.EXTRA_SMS_BODY)
        if (!composeRecipient.isNullOrBlank() || !composeBody.isNullOrBlank()) {
            return LaunchDeepLink(composeRecipient = composeRecipient, composeBody = composeBody)
        }
        if (intent.action == Intent.ACTION_SEND) {
            val type = intent.type.orEmpty()
            if (type.startsWith("text/")) {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!shared.isNullOrBlank()) {
                    return LaunchDeepLink(sharedText = shared)
                }
            } else if (type.startsWith("image/")) {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    return LaunchDeepLink(sharedImageUri = uri)
                }
            }
        }
        return null
    }
}
