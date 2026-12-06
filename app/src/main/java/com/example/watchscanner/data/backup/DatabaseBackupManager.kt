package com.example.watchscanner.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.watchscanner.data.local.WatchScannerDatabase
import com.example.watchscanner.data.local.entity.AppNotificationEntity
import com.example.watchscanner.data.local.entity.ExchangeRateEntity
import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.local.entity.PriceHistoryEntity
import com.example.watchscanner.data.local.entity.ScanLogEntity
import com.example.watchscanner.data.local.entity.SearchProfileEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.data.preferences.ScannerPreferences
import com.example.watchscanner.data.preferences.ScannerSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class WatchScannerBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0",
    val settings: ScannerSettings = ScannerSettings(),
    val sites: List<MonitoredSiteEntity> = emptyList(),
    val profiles: List<SearchProfileEntity> = emptyList(),
    val listings: List<WatchListingEntity> = emptyList(),
    val priceHistory: List<PriceHistoryEntity> = emptyList(),
    val notifications: List<AppNotificationEntity> = emptyList(),
    val scanLogs: List<ScanLogEntity> = emptyList(),
    val exchangeRates: List<ExchangeRateEntity> = emptyList()
)

data class BackupRestoreSummary(
    val listingsCount: Int,
    val sitesCount: Int,
    val profilesCount: Int,
    val priceHistoryCount: Int
)

class DatabaseBackupManager(
    private val context: Context,
    private val database: WatchScannerDatabase,
    private val preferences: ScannerPreferences
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportToJsonString(): String = withContext(Dispatchers.IO) {
        val payload = WatchScannerBackupPayload(
            settings = preferences.getCurrentSettings(),
            sites = database.monitoredSiteDao().getAllOnce(),
            profiles = database.searchProfileDao().getAllOnce(),
            listings = database.watchListingDao().getAllOnce(),
            priceHistory = database.priceHistoryDao().getAllOnce(),
            notifications = database.appNotificationDao().getAllOnce(),
            scanLogs = database.scanLogDao().getAllOnce(),
            exchangeRates = database.exchangeRateDao().getAllOnce()
        )
        json.encodeToString(payload)
    }

    suspend fun exportToUri(uri: Uri): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val content = exportToJsonString()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Nu s-a putut deschide fișierul pentru scriere.")
            val decoded = json.decodeFromString<WatchScannerBackupPayload>(content)
            BackupRestoreSummary(
                listingsCount = decoded.listings.size,
                sitesCount = decoded.sites.size,
                profilesCount = decoded.profiles.size,
                priceHistoryCount = decoded.priceHistory.size
            )
        }
    }

    suspend fun restoreFromJsonString(rawJson: String, replaceExisting: Boolean): Result<BackupRestoreSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = json.decodeFromString<WatchScannerBackupPayload>(rawJson)
                database.withTransaction {
                    if (replaceExisting) {
                        database.watchListingDao().deleteAll()
                        database.priceHistoryDao().deleteAll()
                        database.monitoredSiteDao().deleteAll()
                        database.searchProfileDao().deleteAll()
                        database.appNotificationDao().deleteAll()
                        database.scanLogDao().deleteAll()
                        database.exchangeRateDao().deleteAll()
                    }
                    if (payload.sites.isNotEmpty()) database.monitoredSiteDao().upsertAll(payload.sites)
                    if (payload.profiles.isNotEmpty()) database.searchProfileDao().insertAll(payload.profiles)
                    if (payload.listings.isNotEmpty()) database.watchListingDao().upsertAll(payload.listings)
                    if (payload.priceHistory.isNotEmpty()) database.priceHistoryDao().insertAll(payload.priceHistory)
                    if (payload.notifications.isNotEmpty()) database.appNotificationDao().insertAll(payload.notifications)
                    if (payload.scanLogs.isNotEmpty()) database.scanLogDao().insertAll(payload.scanLogs)
                    if (payload.exchangeRates.isNotEmpty()) database.exchangeRateDao().upsertAll(payload.exchangeRates)
                }
                preferences.updateSettings { payload.settings }
                BackupRestoreSummary(
                    listingsCount = payload.listings.size,
                    sitesCount = payload.sites.size,
                    profilesCount = payload.profiles.size,
                    priceHistoryCount = payload.priceHistory.size
                )
            }
        }

    suspend fun restoreFromUri(uri: Uri, replaceExisting: Boolean = true): Result<BackupRestoreSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Nu s-a putut citi fișierul de backup.")
                restoreFromJsonString(raw, replaceExisting).getOrThrow()
            }
        }
}
