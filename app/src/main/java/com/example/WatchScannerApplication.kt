package com.example

import android.app.Application
import androidx.work.Configuration
import com.example.watchscanner.data.backup.DatabaseBackupManager
import com.example.watchscanner.data.currency.CurrencyConverter
import com.example.watchscanner.data.local.WatchScannerDatabase
import com.example.watchscanner.data.preferences.ScannerPreferences
import com.example.watchscanner.data.repository.WatchRepository
import com.example.watchscanner.data.scanner.ScanEngine
import com.example.watchscanner.notification.NotificationHelper
import com.example.watchscanner.notification.TelegramNotifier
import com.example.watchscanner.worker.ScanScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(private val application: Application) {

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .connectionPool(ConnectionPool(5, 3, TimeUnit.MINUTES))
            .build()
    }

    val database: WatchScannerDatabase by lazy {
        WatchScannerDatabase.getInstance(application)
    }

    val preferences: ScannerPreferences by lazy {
        ScannerPreferences(application)
    }

    val notificationHelper: NotificationHelper by lazy {
        NotificationHelper(application).apply { createChannels() }
    }

    val telegramNotifier: TelegramNotifier by lazy {
        TelegramNotifier(httpClient)
    }

    val currencyConverter: CurrencyConverter by lazy {
        CurrencyConverter(database.exchangeRateDao(), httpClient)
    }

    val scanEngine: ScanEngine by lazy {
        ScanEngine(
            database = database,
            httpClient = httpClient,
            currencyConverter = currencyConverter,
            preferences = preferences,
            notificationHelper = notificationHelper,
            telegramNotifier = telegramNotifier
        )
    }

    val repository: WatchRepository by lazy {
        WatchRepository(database)
    }

    val backupManager: DatabaseBackupManager by lazy {
        DatabaseBackupManager(application, database, preferences)
    }
}

class WatchScannerApplication : Application(), Configuration.Provider {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.createChannels()
        appScope.launch {
            WatchScannerDatabase.seedDefaults(container.database)
            container.preferences.ensureGShockTemplateSeededOnce {
                WatchScannerDatabase.ensureGShockTemplateProfile(container.database)
            }
            val settings = container.preferences.settingsFlow.first()
            runCatching { ScanScheduler.syncSchedule(this@WatchScannerApplication, settings) }
        }
    }
}
