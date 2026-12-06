package com.example.watchscanner.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.watchscanner.data.local.entity.AppNotificationEntity
import com.example.watchscanner.data.local.entity.ExchangeRateEntity
import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.local.entity.PriceHistoryEntity
import com.example.watchscanner.data.local.entity.ScanLogEntity
import com.example.watchscanner.data.local.entity.SearchProfileEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import kotlinx.coroutines.flow.Flow

data class BrandSummary(
    val normalizedBrand: String,
    val count: Int,
    val avgPriceEur: Double,
    val minPriceEur: Double,
    val maxOpportunityScore: Int
)

@Dao
interface WatchListingDao {
    @Query("SELECT * FROM watch_listings ORDER BY lastSeenAt DESC")
    fun observeAll(): Flow<List<WatchListingEntity>>

    @Query("SELECT * FROM watch_listings WHERE isFavorite = 1 ORDER BY lastSeenAt DESC")
    fun observeFavorites(): Flow<List<WatchListingEntity>>

    @Query("SELECT * FROM watch_listings WHERE isViewed = 1 ORDER BY viewedAt DESC")
    fun observeViewedHistory(): Flow<List<WatchListingEntity>>

    @Query(
        """
        SELECT * FROM watch_listings 
        WHERE auctionEndTimeMillis IS NOT NULL 
          AND auctionEndTimeMillis > :nowMillis 
          AND auctionEndTimeMillis <= :untilMillis 
        ORDER BY auctionEndTimeMillis ASC
        """
    )
    fun observeEndingSoon(nowMillis: Long, untilMillis: Long): Flow<List<WatchListingEntity>>

    @Query(
        """
        SELECT normalizedBrand, 
               COUNT(*) AS count, 
               AVG(priceEur) AS avgPriceEur, 
               MIN(priceEur) AS minPriceEur, 
               MAX(opportunityScore) AS maxOpportunityScore
        FROM watch_listings
        WHERE isDuplicate = 0
        GROUP BY normalizedBrand
        ORDER BY count DESC, maxOpportunityScore DESC
        """
    )
    fun observeBrandSummaries(): Flow<List<BrandSummary>>

    @Query("SELECT * FROM watch_listings WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<WatchListingEntity?>

    @Query("SELECT * FROM watch_listings WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WatchListingEntity?

    @Query("SELECT * FROM watch_listings")
    suspend fun getAllOnce(): List<WatchListingEntity>

    @Query("SELECT * FROM watch_listings WHERE dedupGroupKey = :key AND id != :excludeId")
    suspend fun getByDedupGroup(key: String, excludeId: String): List<WatchListingEntity>

    @Query("SELECT * FROM watch_listings WHERE normalizedBrand = :brand AND isDuplicate = 0")
    suspend fun getByBrandOnce(brand: String): List<WatchListingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(listing: WatchListingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(listings: List<WatchListingEntity>)

    @Query("UPDATE watch_listings SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE watch_listings SET isViewed = 1, viewedAt = :viewedAt WHERE id = :id")
    suspend fun markViewed(id: String, viewedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM watch_listings WHERE lastSeenAt < :olderThanMillis AND isFavorite = 0")
    suspend fun pruneOldNonFavorites(olderThanMillis: Long): Int

    @Query("DELETE FROM watch_listings")
    suspend fun deleteAll()
}

@Dao
interface PriceHistoryDao {
    @Query("SELECT * FROM price_history WHERE listingId = :listingId ORDER BY recordedAt ASC")
    fun observeForListing(listingId: String): Flow<List<PriceHistoryEntity>>

    @Query("SELECT * FROM price_history WHERE listingId = :listingId ORDER BY recordedAt DESC LIMIT 1")
    suspend fun getLatestForListing(listingId: String): PriceHistoryEntity?

    @Query("SELECT * FROM price_history ORDER BY recordedAt DESC LIMIT 200")
    fun observeRecentPriceHistory(): Flow<List<PriceHistoryEntity>>

    @Query("SELECT * FROM price_history")
    suspend fun getAllOnce(): List<PriceHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: PriceHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<PriceHistoryEntity>)

    @Query("DELETE FROM price_history")
    suspend fun deleteAll()
}

@Dao
interface MonitoredSiteDao {
    @Query("SELECT * FROM monitored_sites ORDER BY isBuiltIn DESC, name ASC")
    fun observeAll(): Flow<List<MonitoredSiteEntity>>

    @Query("SELECT * FROM monitored_sites WHERE isEnabled = 1 ORDER BY isBuiltIn DESC, name ASC")
    suspend fun getEnabledOnce(): List<MonitoredSiteEntity>

    @Query("SELECT * FROM monitored_sites ORDER BY isBuiltIn DESC, name ASC")
    suspend fun getAllOnce(): List<MonitoredSiteEntity>

    @Query("SELECT * FROM monitored_sites WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MonitoredSiteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(site: MonitoredSiteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sites: List<MonitoredSiteEntity>)

    @Update
    suspend fun update(site: MonitoredSiteEntity)

    @Delete
    suspend fun delete(site: MonitoredSiteEntity)

    @Query("DELETE FROM monitored_sites")
    suspend fun deleteAll()
}

@Dao
interface SearchProfileDao {
    @Query("SELECT * FROM search_profiles ORDER BY isActive DESC, createdAt DESC")
    fun observeAll(): Flow<List<SearchProfileEntity>>

    @Query("SELECT * FROM search_profiles WHERE isActive = 1")
    suspend fun getActiveOnce(): List<SearchProfileEntity>

    @Query("SELECT * FROM search_profiles")
    suspend fun getAllOnce(): List<SearchProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: SearchProfileEntity): Long

    @Query("UPDATE search_profiles SET isActive = CASE WHEN id = :profileId THEN 1 ELSE 0 END")
    suspend fun activateOnly(profileId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(profiles: List<SearchProfileEntity>)

    @Delete
    suspend fun delete(profile: SearchProfileEntity)

    @Query("DELETE FROM search_profiles")
    suspend fun deleteAll()
}

@Dao
interface ScanLogDao {
    @Query("SELECT * FROM scan_logs ORDER BY startedAt DESC LIMIT 120")
    fun observeRecentLogs(): Flow<List<ScanLogEntity>>

    @Query("SELECT * FROM scan_logs ORDER BY startedAt DESC LIMIT 200")
    suspend fun getAllOnce(): List<ScanLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ScanLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<ScanLogEntity>)

    @Query("DELETE FROM scan_logs WHERE startedAt < :olderThanMillis")
    suspend fun pruneOldLogs(olderThanMillis: Long)

    @Query("DELETE FROM scan_logs")
    suspend fun deleteAll()
}

@Dao
interface AppNotificationDao {
    @Query("SELECT * FROM app_notifications ORDER BY createdAt DESC LIMIT 150")
    fun observeAll(): Flow<List<AppNotificationEntity>>

    @Query("SELECT COUNT(*) FROM app_notifications WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT * FROM app_notifications")
    suspend fun getAllOnce(): List<AppNotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: AppNotificationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notifications: List<AppNotificationEntity>)

    @Query("UPDATE app_notifications SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE app_notifications SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM app_notifications")
    suspend fun deleteAll()
}

@Dao
interface ExchangeRateDao {
    @Query("SELECT * FROM exchange_rates ORDER BY currencyCode ASC")
    fun observeAll(): Flow<List<ExchangeRateEntity>>

    @Query("SELECT * FROM exchange_rates")
    suspend fun getAllOnce(): List<ExchangeRateEntity>

    @Query("SELECT * FROM exchange_rates WHERE currencyCode = :code LIMIT 1")
    suspend fun getRate(code: String): ExchangeRateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rates: List<ExchangeRateEntity>)

    @Query("DELETE FROM exchange_rates")
    suspend fun deleteAll()
}
