package com.example.watchscanner.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.watchscanner.data.local.dao.AppNotificationDao
import com.example.watchscanner.data.local.dao.ExchangeRateDao
import com.example.watchscanner.data.local.dao.MonitoredSiteDao
import com.example.watchscanner.data.local.dao.PriceHistoryDao
import com.example.watchscanner.data.local.dao.ScanLogDao
import com.example.watchscanner.data.local.dao.SearchProfileDao
import com.example.watchscanner.data.local.dao.WatchListingDao
import com.example.watchscanner.data.local.entity.AppNotificationEntity
import com.example.watchscanner.data.local.entity.ExchangeRateEntity
import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.local.entity.PriceHistoryEntity
import com.example.watchscanner.data.local.entity.ScanLogEntity
import com.example.watchscanner.data.local.entity.SearchProfileEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.domain.model.NotificationType
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.model.SiteAdapterType
import com.example.watchscanner.domain.model.WatchCondition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WatchTypeConverters {
    @TypeConverter fun fromCondition(v: WatchCondition): String = v.name
    @TypeConverter fun toCondition(v: String): WatchCondition = runCatching { WatchCondition.valueOf(v) }.getOrDefault(WatchCondition.UNKNOWN)

    @TypeConverter fun fromSaleType(v: SaleType): String = v.name
    @TypeConverter fun toSaleType(v: String): SaleType = runCatching { SaleType.valueOf(v) }.getOrDefault(SaleType.FIXED_PRICE)

    @TypeConverter fun fromAdapterType(v: SiteAdapterType): String = v.name
    @TypeConverter fun toAdapterType(v: String): SiteAdapterType = runCatching { SiteAdapterType.valueOf(v) }.getOrDefault(SiteAdapterType.CUSTOM_HTML)

    @TypeConverter fun fromScanStatus(v: ScanStatus): String = v.name
    @TypeConverter fun toScanStatus(v: String): ScanStatus = runCatching { ScanStatus.valueOf(v) }.getOrDefault(ScanStatus.IDLE)

    @TypeConverter fun fromNotificationType(v: NotificationType): String = v.name
    @TypeConverter fun toNotificationType(v: String): NotificationType = runCatching { NotificationType.valueOf(v) }.getOrDefault(NotificationType.NEW_DEAL)
}

@Database(
    entities = [
        WatchListingEntity::class,
        PriceHistoryEntity::class,
        MonitoredSiteEntity::class,
        SearchProfileEntity::class,
        ScanLogEntity::class,
        AppNotificationEntity::class,
        ExchangeRateEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(WatchTypeConverters::class)
abstract class WatchScannerDatabase : RoomDatabase() {
    abstract fun watchListingDao(): WatchListingDao
    abstract fun priceHistoryDao(): PriceHistoryDao
    abstract fun monitoredSiteDao(): MonitoredSiteDao
    abstract fun searchProfileDao(): SearchProfileDao
    abstract fun scanLogDao(): ScanLogDao
    abstract fun appNotificationDao(): AppNotificationDao
    abstract fun exchangeRateDao(): ExchangeRateDao

    companion object {
        @Volatile
        private var INSTANCE: WatchScannerDatabase? = null

        fun getInstance(context: Context): WatchScannerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): WatchScannerDatabase {
            return Room.databaseBuilder(
                appContext,
                WatchScannerDatabase::class.java,
                "watch_deal_scanner.db"
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaults(getInstance(appContext))
                        }
                    }
                })
                .build()
        }

        suspend fun seedDefaults(db: WatchScannerDatabase) {
            if (db.monitoredSiteDao().getAllOnce().isEmpty()) {
                db.monitoredSiteDao().upsertAll(defaultSites())
            }
            if (db.searchProfileDao().getAllOnce().isEmpty()) {
                db.searchProfileDao().insertAll(defaultProfiles())
            }
            if (db.exchangeRateDao().getAllOnce().isEmpty()) {
                db.exchangeRateDao().upsertAll(defaultBaselineRates())
            }
        }

        suspend fun ensureGShockTemplateProfile(db: WatchScannerDatabase) {
            val allProfiles = db.searchProfileDao().getAllOnce()
            val existingBroken = allProfiles.firstOrNull { p ->
                p.name.equals("G-Shock", ignoreCase = true) &&
                    (p.query.equals("automatic watch", ignoreCase = true) || p.query.isBlank())
            }
            if (existingBroken != null) {
                db.searchProfileDao().upsert(
                    existingBroken.copy(
                        query = "g-shock",
                        minOpportunityScore = 0,
                        isActive = true
                    )
                )
                return
            }
            val alreadyPresent = allProfiles.any { p ->
                p.name.equals("G-Shock", ignoreCase = true) ||
                    p.query.equals("g-shock", ignoreCase = true)
            }
            if (!alreadyPresent) {
                db.searchProfileDao().upsert(defaultGShockProfile())
            }
        }

        fun defaultGShockProfile(): SearchProfileEntity = SearchProfileEntity(
            name = "G-Shock",
            query = "g-shock",
            brandFilter = "",
            modelFilter = "",
            referenceFilter = "",
            minOpportunityScore = 0,
            notifyLocal = true,
            notifyTelegram = false,
            isActive = true
        )

        fun defaultSites(): List<MonitoredSiteEntity> = listOf(
            MonitoredSiteEntity(
                id = "ebay",
                name = "eBay Global",
                baseUrl = "https://www.ebay.com",
                adapterType = SiteAdapterType.EBAY,
                isEnabled = true,
                isBuiltIn = true,
                currencyDefault = "USD",
                countryDefault = "US/GLOBAL",
                rateLimitMs = 1200L,
                lastMessage = "Folosește RSS public eBay sau eBay Browse OAuth Token (opțional)"
            ),
            MonitoredSiteEntity(
                id = "watchfinder",
                name = "Watchfinder",
                baseUrl = "https://www.watchfinder.com",
                adapterType = SiteAdapterType.WATCHFINDER,
                isEnabled = true,
                isBuiltIn = true,
                currencyDefault = "GBP",
                countryDefault = "UK/GLOBAL",
                rateLimitMs = 1800L,
                lastMessage = "Parser HTML / JSON-LD pregătit"
            ),
            MonitoredSiteEntity(
                id = "aukro",
                name = "Aukro.cz",
                baseUrl = "https://aukro.cz",
                adapterType = SiteAdapterType.AUKRO,
                isEnabled = true,
                isBuiltIn = true,
                currencyDefault = "CZK",
                countryDefault = "CZ",
                rateLimitMs = 1500L,
                lastMessage = "API public / HTML Aukro pregătit (CZK)"
            ),
            MonitoredSiteEntity(
                id = "yahoo_jp",
                name = "Yahoo! Auctions JP",
                baseUrl = "https://auctions.yahoo.co.jp",
                adapterType = SiteAdapterType.YAHOO_JAPAN,
                isEnabled = true,
                isBuiltIn = true,
                currencyDefault = "JPY",
                countryDefault = "JP",
                rateLimitMs = 1800L,
                lastMessage = "Parser licitații Japonia (JPY) pregătit"
            ),
            MonitoredSiteEntity(
                id = "ricardo",
                name = "Ricardo.ch",
                baseUrl = "https://www.ricardo.ch",
                adapterType = SiteAdapterType.RICARDO,
                isEnabled = true,
                isBuiltIn = true,
                currencyDefault = "CHF",
                countryDefault = "CH",
                rateLimitMs = 1800L,
                lastMessage = "Parser Elveția (CHF) pregătit"
            ),
            MonitoredSiteEntity(
                id = "catawiki",
                name = "Catawiki",
                baseUrl = "https://www.catawiki.com",
                adapterType = SiteAdapterType.CATAWIKI,
                isEnabled = true,
                isBuiltIn = true,
                currencyDefault = "EUR",
                countryDefault = "NL/EU",
                rateLimitMs = 2200L,
                lastMessage = "Licitații curatoriate EU (respectă protecția anti-bot)"
            ),
            MonitoredSiteEntity(
                id = "chrono24",
                name = "Chrono24",
                baseUrl = "https://www.chrono24.com",
                adapterType = SiteAdapterType.CHRONO24,
                isEnabled = true,
                isBuiltIn = true,
                currencyDefault = "EUR",
                countryDefault = "DE/GLOBAL",
                rateLimitMs = 2500L,
                lastMessage = "Respectă Cloudflare/anti-bot; fără ocolire CAPTCHA"
            )
        )

        fun defaultProfiles(): List<SearchProfileEntity> = listOf(
            defaultGShockProfile(),
            SearchProfileEntity(
                name = "Monitorizare Globală (Seiko / Omega / Tudor)",
                query = "automatic watch",
                brandFilter = "",
                minOpportunityScore = 55,
                notifyLocal = true,
                isActive = true
            ),
            SearchProfileEntity(
                name = "Vintage & Proiecte Defecte",
                query = "vintage mechanical watch",
                conditionsCsv = "${WatchCondition.VINTAGE.name},${WatchCondition.DEFECTIVE.name}",
                minOpportunityScore = 50,
                notifyLocal = true,
                isActive = true
            ),
            SearchProfileEntity(
                name = "Licitații pe final (< 2h)",
                query = "chronograph watch",
                saleTypesCsv = "${SaleType.AUCTION.name},${SaleType.BOTH.name}",
                onlyEndingSoonMinutes = 120,
                minOpportunityScore = 45,
                notifyLocal = true,
                isActive = true
            )
        )

        fun defaultBaselineRates(): List<ExchangeRateEntity> {
            val now = System.currentTimeMillis()
            // Rate = units of currency per 1 EUR (valueEur = originalPrice / rateToEur)
            return listOf(
                ExchangeRateEntity("EUR", 1.0, now, isFallback = true),
                ExchangeRateEntity("USD", 1.08, now, isFallback = true),
                ExchangeRateEntity("GBP", 0.85, now, isFallback = true),
                ExchangeRateEntity("CHF", 0.94, now, isFallback = true),
                ExchangeRateEntity("CZK", 25.2, now, isFallback = true),
                ExchangeRateEntity("JPY", 163.0, now, isFallback = true),
                ExchangeRateEntity("PLN", 4.30, now, isFallback = true),
                ExchangeRateEntity("SEK", 11.4, now, isFallback = true),
                ExchangeRateEntity("CAD", 1.50, now, isFallback = true),
                ExchangeRateEntity("AUD", 1.65, now, isFallback = true),
                ExchangeRateEntity("HKD", 8.42, now, isFallback = true),
                ExchangeRateEntity("SGD", 1.45, now, isFallback = true)
            )
        }
    }
}
