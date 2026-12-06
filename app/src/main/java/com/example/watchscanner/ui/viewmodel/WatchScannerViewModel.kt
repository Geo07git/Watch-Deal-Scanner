package com.example.watchscanner.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.WatchScannerApplication
import com.example.watchscanner.data.local.dao.BrandSummary
import com.example.watchscanner.data.local.entity.AppNotificationEntity
import com.example.watchscanner.data.local.entity.ExchangeRateEntity
import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.local.entity.PriceHistoryEntity
import com.example.watchscanner.data.local.entity.ScanLogEntity
import com.example.watchscanner.data.local.entity.SearchProfileEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.data.preferences.ScannerSettings
import com.example.watchscanner.data.scanner.ScanProgressState
import com.example.watchscanner.domain.filter.DealFilterCriteria
import com.example.watchscanner.service.WatchScanForegroundService
import com.example.watchscanner.worker.ScanScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WatchScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as WatchScannerApplication).container
    private val repository = container.repository
    private val preferences = container.preferences
    private val scanEngine = container.scanEngine
    private val backupManager = container.backupManager

    val settings: StateFlow<ScannerSettings> = preferences.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ScannerSettings()
    )

    val scanProgress: StateFlow<ScanProgressState> = scanEngine.progress

    val allListings: StateFlow<List<WatchListingEntity>> = repository.allListings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _filterCriteria = MutableStateFlow(DealFilterCriteria())
    val filterCriteria: StateFlow<DealFilterCriteria> = _filterCriteria.asStateFlow()

    val filteredDeals: StateFlow<List<WatchListingEntity>> = combine(
        allListings,
        _filterCriteria
    ) { listings, criteria ->
        criteria.applyAndSort(listings)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val favorites: StateFlow<List<WatchListingEntity>> = repository.favorites.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val viewedHistory: StateFlow<List<WatchListingEntity>> = repository.viewedHistory.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    @Suppress("OPT_IN_USAGE")
    val endingSoonAuctions: StateFlow<List<WatchListingEntity>> = settings.flatMapLatest { s ->
        repository.observeEndingSoon(s.endingSoonThresholdMinutes)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val brandSummaries: StateFlow<List<BrandSummary>> = repository.brandSummaries.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val monitoredSites: StateFlow<List<MonitoredSiteEntity>> = repository.monitoredSites.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val searchProfiles: StateFlow<List<SearchProfileEntity>> = repository.searchProfiles.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val scanLogs: StateFlow<List<ScanLogEntity>> = repository.scanLogs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val notifications: StateFlow<List<AppNotificationEntity>> = repository.notifications.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val unreadNotificationsCount: StateFlow<Int> = repository.unreadNotificationsCount.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0
    )

    val exchangeRates: StateFlow<List<ExchangeRateEntity>> = repository.exchangeRates.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val recentPriceHistory: StateFlow<List<PriceHistoryEntity>> = repository.recentPriceHistory.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    fun clearStatusBanner() {
        _statusBannerMessage.value = null
    }

    fun observeListing(id: String): Flow<WatchListingEntity?> = repository.observeListing(id)

    fun observePriceHistory(id: String): Flow<List<PriceHistoryEntity>> =
        repository.observePriceHistory(id)

    fun triggerManualScan(
        onlySiteId: String? = null,
        ignoreCooldown: Boolean = false,
        initialLabel: String = "Pornire scanare...",
        forceRestart: Boolean = false
    ) {
        if (forceRestart) {
            scanEngine.cancelScan()
        }
        scanEngine.markScanPending(initialLabel)
        val ctx = getApplication<Application>()
        if (settings.value.useForegroundServiceForManual) {
            val startedFgs = runCatching {
                WatchScanForegroundService.startScan(ctx, onlySiteId, ignoreCooldown, forceRestart)
            }.isSuccess
            if (!startedFgs) {
                viewModelScope.launch {
                    scanEngine.runFullScan(onlySiteId = onlySiteId, ignoreCooldown = ignoreCooldown)
                }
            }
        } else {
            viewModelScope.launch {
                scanEngine.runFullScan(onlySiteId = onlySiteId, ignoreCooldown = ignoreCooldown)
            }
        }
    }

    fun stopScan() {
        scanEngine.cancelScan()
        WatchScanForegroundService.stopScan(getApplication())
        _statusBannerMessage.value = "Scanarea a fost oprită."
    }

    fun updateFilter(transform: (DealFilterCriteria) -> DealFilterCriteria) {
        _filterCriteria.value = transform(_filterCriteria.value)
    }

    fun resetFilter() {
        _filterCriteria.value = DealFilterCriteria()
    }

    fun applyBrandFilter(brand: String) {
        _filterCriteria.value = DealFilterCriteria(brand = brand)
    }

    fun applyProfileFilter(profile: SearchProfileEntity) {
        _filterCriteria.value = DealFilterCriteria.fromProfile(profile)
    }

    fun toggleFavorite(listing: WatchListingEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(listing)
        }
    }

    fun markViewed(listingId: String) {
        viewModelScope.launch {
            repository.markViewed(listingId)
        }
    }

    fun upsertSite(site: MonitoredSiteEntity) {
        viewModelScope.launch {
            repository.upsertSite(site)
        }
    }

    fun deleteSite(site: MonitoredSiteEntity) {
        viewModelScope.launch {
            repository.deleteSite(site)
        }
    }

    fun resetSiteCooldown(site: MonitoredSiteEntity) {
        viewModelScope.launch {
            repository.resetSiteCooldown(site)
            _statusBannerMessage.value = "Cooldown resetat pentru ${site.name}"
        }
    }

    fun upsertProfile(profile: SearchProfileEntity) {
        viewModelScope.launch {
            repository.upsertProfile(profile)
        }
    }

    fun activateOnlyAndScanProfile(profile: SearchProfileEntity) {
        val queryLabel = profile.query.trim().ifBlank { profile.name }
        _filterCriteria.value = DealFilterCriteria.fromProfile(profile).copy(minOpportunityScore = 0)
        scanEngine.cancelScan()
        scanEngine.markScanPending("Profil: «$queryLabel»")
        _statusBannerMessage.value = "Scanare pornită exclusiv pentru: «$queryLabel»"
        viewModelScope.launch {
            repository.activateOnlyProfile(profile.id)
            triggerManualScan(
                ignoreCooldown = true,
                initialLabel = "Profil: «$queryLabel»",
                forceRestart = true
            )
        }
    }

    fun deleteProfile(profile: SearchProfileEntity) {
        viewModelScope.launch {
            repository.deleteProfile(profile)
        }
    }

    fun markNotificationRead(id: Long) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
        }
    }

    fun updateSettings(transform: (ScannerSettings) -> ScannerSettings) {
        viewModelScope.launch {
            preferences.updateSettings(transform)
            val updated = preferences.getCurrentSettings()
            ScanScheduler.syncSchedule(getApplication(), updated)
        }
    }

    fun refreshExchangeRates() {
        viewModelScope.launch {
            val ok = container.currencyConverter.refreshRatesIfNeeded(force = true)
            _statusBannerMessage.value = if (ok) {
                "Cursurile valutare EUR au fost actualizate (ECB/Frankfurter)."
            } else {
                "Nu s-au putut actualiza cursurile online. Se folosesc valorile salvate local."
            }
        }
    }

    fun testTelegram() {
        viewModelScope.launch {
            val s = settings.value
            val ok = container.telegramNotifier.sendMessage(
                s.telegramBotToken,
                s.telegramChatId,
                "✅ *Watch Deal Scanner v1.0* — Conexiune Telegram activă direct de pe dispozitiv!"
            )
            _statusBannerMessage.value = if (ok) {
                "Mesaj de test trimis cu succes pe Telegram."
            } else {
                "Eroare la trimiterea pe Telegram. Verifică Bot Token și Chat ID."
            }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val result = backupManager.exportToUri(uri)
            _statusBannerMessage.value = result.fold(
                onSuccess = { sum ->
                    "Backup exportat: ${sum.listingsCount} oferte, ${sum.sitesCount} site-uri, ${sum.profilesCount} profiluri."
                },
                onFailure = { err ->
                    "Eroare export backup: ${err.message}"
                }
            )
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            val result = backupManager.restoreFromUri(uri, replaceExisting = true)
            _statusBannerMessage.value = result.fold(
                onSuccess = { sum ->
                    "Backup restaurat: ${sum.listingsCount} oferte, ${sum.sitesCount} site-uri, ${sum.profilesCount} profiluri."
                },
                onFailure = { err ->
                    "Eroare restaurare backup: ${err.message}"
                }
            )
        }
    }
}
