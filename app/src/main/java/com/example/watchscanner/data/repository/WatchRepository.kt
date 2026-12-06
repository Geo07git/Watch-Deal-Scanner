package com.example.watchscanner.data.repository

import com.example.watchscanner.data.local.WatchScannerDatabase
import com.example.watchscanner.data.local.dao.BrandSummary
import com.example.watchscanner.data.local.entity.AppNotificationEntity
import com.example.watchscanner.data.local.entity.ExchangeRateEntity
import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.local.entity.PriceHistoryEntity
import com.example.watchscanner.data.local.entity.ScanLogEntity
import com.example.watchscanner.data.local.entity.SearchProfileEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import kotlinx.coroutines.flow.Flow

class WatchRepository(private val db: WatchScannerDatabase) {

    val allListings: Flow<List<WatchListingEntity>> = db.watchListingDao().observeAll()
    val favorites: Flow<List<WatchListingEntity>> = db.watchListingDao().observeFavorites()
    val viewedHistory: Flow<List<WatchListingEntity>> = db.watchListingDao().observeViewedHistory()
    val brandSummaries: Flow<List<BrandSummary>> = db.watchListingDao().observeBrandSummaries()
    val monitoredSites: Flow<List<MonitoredSiteEntity>> = db.monitoredSiteDao().observeAll()
    val searchProfiles: Flow<List<SearchProfileEntity>> = db.searchProfileDao().observeAll()
    val scanLogs: Flow<List<ScanLogEntity>> = db.scanLogDao().observeRecentLogs()
    val notifications: Flow<List<AppNotificationEntity>> = db.appNotificationDao().observeAll()
    val unreadNotificationsCount: Flow<Int> = db.appNotificationDao().observeUnreadCount()
    val exchangeRates: Flow<List<ExchangeRateEntity>> = db.exchangeRateDao().observeAll()
    val recentPriceHistory: Flow<List<PriceHistoryEntity>> = db.priceHistoryDao().observeRecentPriceHistory()

    fun observeListing(id: String): Flow<WatchListingEntity?> = db.watchListingDao().observeById(id)

    fun observePriceHistory(listingId: String): Flow<List<PriceHistoryEntity>> =
        db.priceHistoryDao().observeForListing(listingId)

    fun observeEndingSoon(withinMinutes: Int): Flow<List<WatchListingEntity>> {
        val now = System.currentTimeMillis()
        val until = now + withinMinutes * 60_000L
        return db.watchListingDao().observeEndingSoon(now, until)
    }

    suspend fun toggleFavorite(listing: WatchListingEntity) {
        db.watchListingDao().setFavorite(listing.id, !listing.isFavorite)
    }

    suspend fun markViewed(listingId: String) {
        db.watchListingDao().markViewed(listingId)
    }

    suspend fun upsertSite(site: MonitoredSiteEntity) {
        db.monitoredSiteDao().upsert(site)
    }

    suspend fun deleteSite(site: MonitoredSiteEntity) {
        if (!site.isBuiltIn) {
            db.monitoredSiteDao().delete(site)
        }
    }

    suspend fun resetSiteCooldown(site: MonitoredSiteEntity) {
        db.monitoredSiteDao().update(site.copy(cooldownUntilMillis = 0L, consecutiveFailures = 0))
    }

    suspend fun upsertProfile(profile: SearchProfileEntity): Long = db.searchProfileDao().upsert(profile)

    suspend fun activateOnlyProfile(profileId: Long) {
        db.searchProfileDao().activateOnly(profileId)
    }

    suspend fun deleteProfile(profile: SearchProfileEntity) {
        db.searchProfileDao().delete(profile)
    }

    suspend fun markNotificationRead(id: Long) {
        db.appNotificationDao().markRead(id)
    }

    suspend fun markAllNotificationsRead() {
        db.appNotificationDao().markAllRead()
    }
}
