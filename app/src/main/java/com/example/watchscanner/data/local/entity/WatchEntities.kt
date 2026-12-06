package com.example.watchscanner.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.watchscanner.domain.model.NotificationType
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.model.SiteAdapterType
import com.example.watchscanner.domain.model.WatchCondition
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "watch_listings",
    indices = [
        Index(value = ["sourceId", "externalId"], unique = true),
        Index(value = ["dedupGroupKey"]),
        Index(value = ["normalizedBrand"]),
        Index(value = ["opportunityScore"]),
        Index(value = ["priceEur"]),
        Index(value = ["auctionEndTimeMillis"])
    ]
)
data class WatchListingEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    val sourceName: String,
    val externalId: String,
    val title: String,
    val normalizedBrand: String,
    val modelName: String,
    val referenceNumber: String,
    val originalPrice: Double,
    val originalCurrency: String,
    val priceEur: Double,
    val condition: WatchCondition,
    val saleType: SaleType,
    val country: String,
    val sellerName: String = "",
    val url: String,
    val imageUrl: String = "",
    val auctionEndTimeMillis: Long? = null,
    val bidsCount: Int = 0,
    val opportunityScore: Int = 0,
    val scoreReasons: String = "",
    val dedupGroupKey: String = "",
    val isDuplicate: Boolean = false,
    val duplicateOfId: String? = null,
    val isFavorite: Boolean = false,
    val isViewed: Boolean = false,
    val viewedAt: Long? = null,
    val firstSeenAt: Long = System.currentTimeMillis(),
    val lastSeenAt: Long = System.currentTimeMillis(),
    val previousPriceEur: Double? = null,
    val priceChangePercent: Double = 0.0
)

@Serializable
@Entity(
    tableName = "price_history",
    indices = [Index(value = ["listingId", "recordedAt"])]
)
data class PriceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val listingId: String,
    val priceOriginal: Double,
    val currency: String,
    val priceEur: Double,
    val recordedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "monitored_sites")
data class MonitoredSiteEntity(
    @PrimaryKey val id: String,
    val name: String,
    val baseUrl: String,
    val adapterType: SiteAdapterType,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = true,
    val currencyDefault: String = "EUR",
    val countryDefault: String = "GLOBAL",
    val customSearchUrlTemplate: String = "",
    val customItemSelector: String = "",
    val customTitleSelector: String = "",
    val customPriceSelector: String = "",
    val customLinkSelector: String = "",
    val customImageSelector: String = "",
    val customConditionSelector: String = "",
    val apiKeyOrToken: String = "",
    val rateLimitMs: Long = 1500L,
    val maxRetries: Int = 2,
    val consecutiveFailures: Int = 0,
    val cooldownUntilMillis: Long = 0L,
    val lastScanAt: Long? = null,
    val lastStatus: ScanStatus = ScanStatus.IDLE,
    val lastMessage: String = "Pregătit pentru scanare",
    val lastItemsFound: Int = 0
)

@Serializable
@Entity(tableName = "search_profiles")
data class SearchProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val query: String,
    val brandFilter: String = "",
    val modelFilter: String = "",
    val referenceFilter: String = "",
    val minPriceEur: Double? = null,
    val maxPriceEur: Double? = null,
    val conditionsCsv: String = "",
    val saleTypesCsv: String = "",
    val countriesCsv: String = "",
    val currenciesCsv: String = "",
    val minOpportunityScore: Int = 0,
    val onlyEndingSoonMinutes: Int? = null,
    val notifyLocal: Boolean = true,
    val notifyTelegram: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "scan_logs",
    indices = [Index(value = ["startedAt"])]
)
data class ScanLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val runId: String,
    val siteId: String,
    val siteName: String,
    val startedAt: Long,
    val finishedAt: Long,
    val status: ScanStatus,
    val itemsScanned: Int,
    val newItemsFound: Int,
    val duplicatesSkipped: Int,
    val priceDropsFound: Int,
    val errorMessage: String = "",
    val durationMs: Long = 0L
)

@Serializable
@Entity(
    tableName = "app_notifications",
    indices = [Index(value = ["createdAt"])]
)
data class AppNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val listingId: String? = null,
    val profileId: Long? = null,
    val title: String,
    val message: String,
    val type: NotificationType,
    val opportunityScore: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val sentToTelegram: Boolean = false
)

@Serializable
@Entity(tableName = "exchange_rates")
data class ExchangeRateEntity(
    @PrimaryKey val currencyCode: String,
    val rateToEur: Double,
    val updatedAt: Long,
    val isFallback: Boolean = false
)
