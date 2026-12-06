package com.example.watchscanner.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "scanner_settings")

@Serializable
data class ScannerSettings(
    val backgroundScanEnabled: Boolean = true,
    val scanIntervalMinutes: Int = 60,
    val wifiOnlyScan: Boolean = false,
    val requireBatteryNotLow: Boolean = true,
    val useForegroundServiceForManual: Boolean = true,
    val endingSoonThresholdMinutes: Int = 90,
    val minNotificationScore: Int = 65,
    val telegramEnabled: Boolean = false,
    val telegramBotToken: String = "",
    val telegramChatId: String = "",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val maxPagesPerSite: Int = 1,
    val autoPruneDays: Int = 30
)

class ScannerPreferences(private val context: Context) {

    private object Keys {
        val BACKGROUND_SCAN_ENABLED = booleanPreferencesKey("background_scan_enabled")
        val SCAN_INTERVAL_MINUTES = intPreferencesKey("scan_interval_minutes")
        val WIFI_ONLY_SCAN = booleanPreferencesKey("wifi_only_scan")
        val REQUIRE_BATTERY_NOT_LOW = booleanPreferencesKey("require_battery_not_low")
        val USE_FGS_MANUAL = booleanPreferencesKey("use_fgs_manual")
        val ENDING_SOON_MINUTES = intPreferencesKey("ending_soon_minutes")
        val MIN_NOTIFY_SCORE = intPreferencesKey("min_notify_score")
        val TELEGRAM_ENABLED = booleanPreferencesKey("telegram_enabled")
        val TELEGRAM_BOT_TOKEN = stringPreferencesKey("telegram_bot_token")
        val TELEGRAM_CHAT_ID = stringPreferencesKey("telegram_chat_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MAX_PAGES_PER_SITE = intPreferencesKey("max_pages_per_site")
        val AUTO_PRUNE_DAYS = intPreferencesKey("auto_prune_days")
        val GSHOCK_TEMPLATE_SEEDED = booleanPreferencesKey("gshock_template_seeded_v1")
    }

    val settingsFlow: Flow<ScannerSettings> = context.dataStore.data.map { prefs ->
        ScannerSettings(
            backgroundScanEnabled = prefs[Keys.BACKGROUND_SCAN_ENABLED] ?: true,
            scanIntervalMinutes = prefs[Keys.SCAN_INTERVAL_MINUTES] ?: 60,
            wifiOnlyScan = prefs[Keys.WIFI_ONLY_SCAN] ?: false,
            requireBatteryNotLow = prefs[Keys.REQUIRE_BATTERY_NOT_LOW] ?: true,
            useForegroundServiceForManual = prefs[Keys.USE_FGS_MANUAL] ?: true,
            endingSoonThresholdMinutes = prefs[Keys.ENDING_SOON_MINUTES] ?: 90,
            minNotificationScore = prefs[Keys.MIN_NOTIFY_SCORE] ?: 65,
            telegramEnabled = prefs[Keys.TELEGRAM_ENABLED] ?: false,
            telegramBotToken = prefs[Keys.TELEGRAM_BOT_TOKEN] ?: "",
            telegramChatId = prefs[Keys.TELEGRAM_CHAT_ID] ?: "",
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            maxPagesPerSite = prefs[Keys.MAX_PAGES_PER_SITE] ?: 1,
            autoPruneDays = prefs[Keys.AUTO_PRUNE_DAYS] ?: 30
        )
    }

    suspend fun getCurrentSettings(): ScannerSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (ScannerSettings) -> ScannerSettings) {
        context.dataStore.edit { prefs ->
            val current = ScannerSettings(
                backgroundScanEnabled = prefs[Keys.BACKGROUND_SCAN_ENABLED] ?: true,
                scanIntervalMinutes = prefs[Keys.SCAN_INTERVAL_MINUTES] ?: 60,
                wifiOnlyScan = prefs[Keys.WIFI_ONLY_SCAN] ?: false,
                requireBatteryNotLow = prefs[Keys.REQUIRE_BATTERY_NOT_LOW] ?: true,
                useForegroundServiceForManual = prefs[Keys.USE_FGS_MANUAL] ?: true,
                endingSoonThresholdMinutes = prefs[Keys.ENDING_SOON_MINUTES] ?: 90,
                minNotificationScore = prefs[Keys.MIN_NOTIFY_SCORE] ?: 65,
                telegramEnabled = prefs[Keys.TELEGRAM_ENABLED] ?: false,
                telegramBotToken = prefs[Keys.TELEGRAM_BOT_TOKEN] ?: "",
                telegramChatId = prefs[Keys.TELEGRAM_CHAT_ID] ?: "",
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
                }.getOrDefault(ThemeMode.DARK),
                maxPagesPerSite = prefs[Keys.MAX_PAGES_PER_SITE] ?: 1,
                autoPruneDays = prefs[Keys.AUTO_PRUNE_DAYS] ?: 30
            )
            val updated = transform(current)
            prefs[Keys.BACKGROUND_SCAN_ENABLED] = updated.backgroundScanEnabled
            prefs[Keys.SCAN_INTERVAL_MINUTES] = updated.scanIntervalMinutes.coerceAtLeast(15)
            prefs[Keys.WIFI_ONLY_SCAN] = updated.wifiOnlyScan
            prefs[Keys.REQUIRE_BATTERY_NOT_LOW] = updated.requireBatteryNotLow
            prefs[Keys.USE_FGS_MANUAL] = updated.useForegroundServiceForManual
            prefs[Keys.ENDING_SOON_MINUTES] = updated.endingSoonThresholdMinutes.coerceIn(15, 1440)
            prefs[Keys.MIN_NOTIFY_SCORE] = updated.minNotificationScore.coerceIn(0, 100)
            prefs[Keys.TELEGRAM_ENABLED] = updated.telegramEnabled
            prefs[Keys.TELEGRAM_BOT_TOKEN] = updated.telegramBotToken.trim()
            prefs[Keys.TELEGRAM_CHAT_ID] = updated.telegramChatId.trim()
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.MAX_PAGES_PER_SITE] = updated.maxPagesPerSite.coerceIn(1, 3)
            prefs[Keys.AUTO_PRUNE_DAYS] = updated.autoPruneDays.coerceIn(7, 365)
        }
    }

    suspend fun ensureGShockTemplateSeededOnce(action: suspend () -> Unit) {
        val prefs = context.dataStore.data.first()
        if (prefs[Keys.GSHOCK_TEMPLATE_SEEDED] == true) return
        action()
        context.dataStore.edit { mutablePrefs ->
            mutablePrefs[Keys.GSHOCK_TEMPLATE_SEEDED] = true
        }
    }
}
