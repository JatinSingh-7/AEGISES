package com.aegises.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aegises.app.core.designsystem.AppThemeMode
import com.aegises.app.core.util.LocaleHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aegisesDataStore: DataStore<Preferences> by preferencesDataStore(name = "aegises_settings")

data class UserSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val language: String = LocaleHelper.LANG_ENGLISH,
    val liveLinkCheckEnabled: Boolean = false,
    val ruleUpdatesEnabled: Boolean = false,
    val lastRuleSyncMs: Long = 0L,
    val advancedModeEnabled: Boolean = false,
    val localVpnEnabled: Boolean = false,
    val monitoredNotificationPackages: Set<String> = DEFAULT_MONITORED_APPS,
    val smsAutoScanEnabled: Boolean = true,
    val onboardingDismissed: Boolean = false,
) {
    companion object {
        val DEFAULT_MONITORED_APPS = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.google.android.gm",
            "com.truecaller",
            "com.phonepe.app",
            "com.google.android.apps.nbu.paisa.user",
        )
    }
}

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val LIVE_LINK_CHECK = booleanPreferencesKey("live_link_check")
        val RULE_UPDATES = booleanPreferencesKey("rule_updates")
        val LAST_RULE_SYNC = longPreferencesKey("last_rule_sync")
        val ADVANCED_MODE = booleanPreferencesKey("advanced_mode")
        val LOCAL_VPN = booleanPreferencesKey("local_vpn")
        val MONITORED_APPS = stringSetPreferencesKey("monitored_notification_apps")
        val SMS_AUTO_SCAN = booleanPreferencesKey("sms_auto_scan")
        val ONBOARDING_DISMISSED = booleanPreferencesKey("onboarding_dismissed")
    }

    val settingsFlow: Flow<UserSettings> = context.aegisesDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let {
            runCatching { AppThemeMode.valueOf(it) }.getOrNull()
        } ?: AppThemeMode.DARK
        UserSettings(
            themeMode = theme,
            language = prefs[Keys.LANGUAGE] ?: LocaleHelper.LANG_ENGLISH,
            liveLinkCheckEnabled = prefs[Keys.LIVE_LINK_CHECK] ?: false,
            ruleUpdatesEnabled = prefs[Keys.RULE_UPDATES] ?: false,
            lastRuleSyncMs = prefs[Keys.LAST_RULE_SYNC] ?: 0L,
            advancedModeEnabled = prefs[Keys.ADVANCED_MODE] ?: false,
            localVpnEnabled = prefs[Keys.LOCAL_VPN] ?: false,
            monitoredNotificationPackages = prefs[Keys.MONITORED_APPS] ?: UserSettings.DEFAULT_MONITORED_APPS,
            smsAutoScanEnabled = prefs[Keys.SMS_AUTO_SCAN] ?: true,
            onboardingDismissed = prefs[Keys.ONBOARDING_DISMISSED] ?: false,
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.aegisesDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(languageTag: String) {
        context.aegisesDataStore.edit { it[Keys.LANGUAGE] = languageTag }
    }

    suspend fun setLiveLinkCheckEnabled(enabled: Boolean) {
        context.aegisesDataStore.edit { it[Keys.LIVE_LINK_CHECK] = enabled }
    }

    suspend fun setRuleUpdatesEnabled(enabled: Boolean) {
        context.aegisesDataStore.edit { it[Keys.RULE_UPDATES] = enabled }
    }

    suspend fun setLastRuleSyncMs(ts: Long) {
        context.aegisesDataStore.edit { it[Keys.LAST_RULE_SYNC] = ts }
    }

    suspend fun setAdvancedModeEnabled(enabled: Boolean) {
        context.aegisesDataStore.edit { it[Keys.ADVANCED_MODE] = enabled }
    }

    suspend fun setLocalVpnEnabled(enabled: Boolean) {
        context.aegisesDataStore.edit { it[Keys.LOCAL_VPN] = enabled }
    }

    suspend fun setMonitoredApp(packageName: String, enabled: Boolean) {
        context.aegisesDataStore.edit { prefs ->
            val current = prefs[Keys.MONITORED_APPS] ?: UserSettings.DEFAULT_MONITORED_APPS
            prefs[Keys.MONITORED_APPS] = if (enabled) current + packageName else current - packageName
        }
    }

    suspend fun setSmsAutoScanEnabled(enabled: Boolean) {
        context.aegisesDataStore.edit { it[Keys.SMS_AUTO_SCAN] = enabled }
    }

    suspend fun clearAll() {
        context.aegisesDataStore.edit { it.clear() }
    }
}
