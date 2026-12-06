package com.example.watchscanner.data.scanner

import com.example.watchscanner.data.currency.CurrencyConverter
import com.example.watchscanner.data.local.WatchScannerDatabase
import com.example.watchscanner.data.local.entity.AppNotificationEntity
import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.local.entity.PriceHistoryEntity
import com.example.watchscanner.data.local.entity.ScanLogEntity
import com.example.watchscanner.data.local.entity.SearchProfileEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.data.preferences.ScannerPreferences
import com.example.watchscanner.domain.dedup.DuplicateDetector
import com.example.watchscanner.domain.filter.DealFilterCriteria
import com.example.watchscanner.domain.model.NotificationType
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.model.SiteAdapterType
import com.example.watchscanner.domain.normalizer.RawWatchListing
import com.example.watchscanner.domain.normalizer.WatchDataNormalizer
import com.example.watchscanner.domain.scoring.OpportunityScorer
import com.example.watchscanner.notification.NotificationHelper
import com.example.watchscanner.notification.TelegramNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

data class ScanProgressState(
    val isScanning: Boolean = false,
    val currentSiteName: String = "",
    val completedSites: Int = 0,
    val totalSites: Int = 0,
    val lastRunSummary: String = ""
)

class ScanEngine(
    private val database: WatchScannerDatabase,
    private val httpClient: OkHttpClient,
    private val currencyConverter: CurrencyConverter,
    private val preferences: ScannerPreferences,
    private val notificationHelper: NotificationHelper,
    private val telegramNotifier: TelegramNotifier
) {
    private val _progress = MutableStateFlow(ScanProgressState())
    val progress: StateFlow<ScanProgressState> = _progress.asStateFlow()
    private val scanRunning = AtomicBoolean(false)
    @Volatile
    private var activeJob: Job? = null

    fun markScanPending(statusLabel: String = "Pornire scanare...") {
        if (!scanRunning.get()) {
            _progress.value = ScanProgressState(
                isScanning = true,
                currentSiteName = statusLabel,
                completedSites = 0,
                totalSites = _progress.value.totalSites.coerceAtLeast(1),
                lastRunSummary = _progress.value.lastRunSummary
            )
        }
    }

    fun cancelScan() {
        activeJob?.cancel()
        activeJob = null
        scanRunning.set(false)
        _progress.value = ScanProgressState(
            isScanning = false,
            currentSiteName = "",
            completedSites = 0,
            totalSites = 0,
            lastRunSummary = "Scanare oprită de utilizator."
        )
    }

    private val ebayAdapter = EbayAdapter(httpClient)
    private val watchfinderAdapter = WatchfinderAdapter(httpClient)
    private val aukroAdapter = AukroAdapter(httpClient)
    private val yahooJapanAdapter = YahooJapanAdapter(httpClient)
    private val ricardoAdapter = RicardoAdapter(httpClient)
    private val catawikiAdapter = CatawikiAdapter(httpClient)
    private val chrono24Adapter = Chrono24Adapter(httpClient)
    private val customSiteAdapter = CustomSiteAdapter(httpClient)

    private fun adapterFor(type: SiteAdapterType): SiteAdapter = when (type) {
        SiteAdapterType.EBAY -> ebayAdapter
        SiteAdapterType.WATCHFINDER -> watchfinderAdapter
        SiteAdapterType.AUKRO -> aukroAdapter
        SiteAdapterType.YAHOO_JAPAN -> yahooJapanAdapter
        SiteAdapterType.RICARDO -> ricardoAdapter
        SiteAdapterType.CATAWIKI -> catawikiAdapter
        SiteAdapterType.CHRONO24 -> chrono24Adapter
        SiteAdapterType.CUSTOM_RSS,
        SiteAdapterType.CUSTOM_HTML,
        SiteAdapterType.CUSTOM_JSON -> customSiteAdapter
    }

    suspend fun runFullScan(
        onlySiteId: String? = null,
        ignoreCooldown: Boolean = false
    ): ScanProgressState = withContext(Dispatchers.IO) {
        if (!scanRunning.compareAndSet(false, true)) return@withContext _progress.value
        activeJob = coroutineContext[Job]

        try {
            val runId = UUID.randomUUID().toString().take(8)
            val settings = preferences.getCurrentSettings()
            val sites = if (onlySiteId != null) {
                listOfNotNull(database.monitoredSiteDao().getById(onlySiteId))
            } else {
                database.monitoredSiteDao().getEnabledOnce()
            }

            if (sites.isEmpty()) {
                val emptyState = ScanProgressState(
                    isScanning = false,
                    lastRunSummary = "Niciun site activ configurat pentru scanare."
                )
                _progress.value = emptyState
                return@withContext emptyState
            }

            _progress.value = ScanProgressState(
                isScanning = true,
                currentSiteName = "Actualizare curs EUR...",
                completedSites = 0,
                totalSites = sites.size
            )

            withTimeoutOrNull(7_000L) {
                currencyConverter.refreshRatesIfNeeded(force = false)
            }

            val activeProfiles = database.searchProfileDao().getActiveOnce()
                .sortedByDescending { it.id }
            val queries = activeProfiles.mapNotNull { it.query.trim().takeIf(String::isNotBlank) }
                .distinct()
                .ifEmpty { listOf("automatic watch") }
                .take(3) // Keep mobile data, battery, and total cycle time bounded

            val totalNew = AtomicInteger(0)
            val totalDrops = AtomicInteger(0)
            val totalScanned = AtomicInteger(0)
            val completed = AtomicInteger(0)

            // Isolate each site scan with strict per-site (25s) and cycle (50s) timeouts
            withTimeoutOrNull(50_000L) {
                supervisorScope {
                    val jobs = sites.map { site ->
                        async {
                            val siteStart = System.currentTimeMillis()
                            val outcome = withTimeoutOrNull(25_000L) {
                                scanSingleSite(
                                    site = site,
                                    queries = queries,
                                    activeProfiles = activeProfiles,
                                    runId = runId,
                                    minNotifyScore = settings.minNotificationScore,
                                    endingSoonMinutes = settings.endingSoonThresholdMinutes,
                                    ignoreCooldown = ignoreCooldown || onlySiteId != null
                                )
                            } ?: run {
                                val msg = "Timeout conexiune (25s)"
                                database.monitoredSiteDao().update(
                                    site.copy(
                                        lastScanAt = System.currentTimeMillis(),
                                        lastStatus = ScanStatus.NETWORK_ERROR,
                                        lastMessage = msg,
                                        consecutiveFailures = site.consecutiveFailures + 1
                                    )
                                )
                                database.scanLogDao().insert(
                                    ScanLogEntity(
                                        runId = runId,
                                        siteId = site.id,
                                        siteName = site.name,
                                        startedAt = siteStart,
                                        finishedAt = System.currentTimeMillis(),
                                        status = ScanStatus.NETWORK_ERROR,
                                        itemsScanned = 0,
                                        newItemsFound = 0,
                                        duplicatesSkipped = 0,
                                        priceDropsFound = 0,
                                        errorMessage = msg,
                                        durationMs = System.currentTimeMillis() - siteStart
                                    )
                                )
                                SiteOutcome()
                            }
                            val done = completed.incrementAndGet()
                            totalNew.addAndGet(outcome.newItems)
                            totalDrops.addAndGet(outcome.priceDrops)
                            totalScanned.addAndGet(outcome.scannedItems)
                            _progress.value = _progress.value.copy(
                                currentSiteName = site.name,
                                completedSites = done
                            )
                        }
                    }
                    jobs.awaitAll()
                }
            }

            // Check ending-soon auction alerts across existing DB
            withTimeoutOrNull(6_000L) {
                checkEndingSoonAuctions(
                    settings.endingSoonThresholdMinutes,
                    settings.telegramEnabled,
                    settings.telegramBotToken,
                    settings.telegramChatId
                )
            }

            // Prune stale non-favorite items to keep local SQLite lean
            val cutoffMillis = System.currentTimeMillis() - settings.autoPruneDays * 86_400_000L
            database.watchListingDao().pruneOldNonFavorites(cutoffMillis)
            database.scanLogDao().pruneOldLogs(cutoffMillis)

            val summary = "Scanare finalizată: ${totalScanned.get()} analizate, ${totalNew.get()} noi, ${totalDrops.get()} scăderi preț"
            val finalState = ScanProgressState(
                isScanning = false,
                currentSiteName = "",
                completedSites = sites.size,
                totalSites = sites.size,
                lastRunSummary = summary
            )
            _progress.value = finalState
            finalState
        } catch (ce: CancellationException) {
            _progress.value = ScanProgressState(
                isScanning = false,
                lastRunSummary = "Scanare oprită."
            )
            throw ce
        } catch (t: Throwable) {
            _progress.value = ScanProgressState(
                isScanning = false,
                lastRunSummary = "Eroare scanare: ${t.message ?: "necunoscută"}"
            )
            throw t
        } finally {
            activeJob = null
            scanRunning.set(false)
        }
    }

    private data class SiteOutcome(
        val scannedItems: Int = 0,
        val newItems: Int = 0,
        val priceDrops: Int = 0
    )

    private suspend fun scanSingleSite(
        site: MonitoredSiteEntity,
        queries: List<String>,
        activeProfiles: List<SearchProfileEntity>,
        runId: String,
        minNotifyScore: Int,
        endingSoonMinutes: Int,
        ignoreCooldown: Boolean
    ): SiteOutcome {
        val startedAt = System.currentTimeMillis()
        if (!ignoreCooldown && site.cooldownUntilMillis > startedAt) {
            val waitMin = ((site.cooldownUntilMillis - startedAt) / 60_000L).coerceAtLeast(1)
            val skippedMsg = "Cooldown activ (${waitMin}m rămase) după erori anterioare"
            database.monitoredSiteDao().update(
                site.copy(lastStatus = ScanStatus.RATE_LIMITED, lastMessage = skippedMsg)
            )
            database.scanLogDao().insert(
                ScanLogEntity(
                    runId = runId,
                    siteId = site.id,
                    siteName = site.name,
                    startedAt = startedAt,
                    finishedAt = System.currentTimeMillis(),
                    status = ScanStatus.RATE_LIMITED,
                    itemsScanned = 0,
                    newItemsFound = 0,
                    duplicatesSkipped = 0,
                    priceDropsFound = 0,
                    errorMessage = skippedMsg,
                    durationMs = 0L
                )
            )
            return SiteOutcome()
        }

        database.monitoredSiteDao().update(site.copy(lastStatus = ScanStatus.SCANNING, lastMessage = "Scanează..."))

        val adapter = adapterFor(site.adapterType)
        val collectedRaw = mutableListOf<RawWatchListing>()
        var lastResult = SiteScanResult(ScanStatus.OK)

        for ((index, q) in queries.withIndex()) {
            if (index > 0) delay(site.rateLimitMs.coerceIn(500L, 5000L))
            lastResult = executeWithControlledRetry(site, q, adapter)
            if (lastResult.status == ScanStatus.BLOCKED_ANTI_BOT ||
                lastResult.status == ScanStatus.AUTH_REQUIRED ||
                lastResult.status == ScanStatus.RATE_LIMITED
            ) {
                break
            }
            collectedRaw.addAll(lastResult.listings)
        }

        val uniqueRaw = collectedRaw.distinctBy { it.externalId }
        var newCount = 0
        var dupCount = 0
        var dropCount = 0
        val now = System.currentTimeMillis()
        val settings = preferences.getCurrentSettings()

        for (raw in uniqueRaw) {
            val parsedPrice = when {
                raw.explicitPrice != null && raw.explicitPrice > 0.0 -> {
                    raw.explicitPrice to (raw.explicitCurrency?.uppercase() ?: site.currencyDefault)
                }
                else -> {
                    val p = WatchDataNormalizer.parsePrice(raw.priceText, raw.explicitCurrency ?: site.currencyDefault)
                    if (p != null) p.amount to p.currencyCode else 0.0 to (raw.explicitCurrency ?: site.currencyDefault)
                }
            }
            if (parsedPrice.first <= 0.0) continue

            val priceEur = currencyConverter.convertToEur(parsedPrice.first, parsedPrice.second)
            val brand = WatchDataNormalizer.extractBrand(raw.title)
            val model = WatchDataNormalizer.extractModel(raw.title, brand)
            val reference = WatchDataNormalizer.extractReference(raw.title)
            val condition = WatchDataNormalizer.detectCondition(raw.title, raw.conditionHint)

            val listingId = "${site.id}::${raw.externalId}"
            val existing = database.watchListingDao().getById(listingId)

            val prevPriceEur = existing?.priceEur
            val priceChangePct = if (prevPriceEur != null && prevPriceEur > 0.0 && priceEur != prevPriceEur) {
                (((priceEur - prevPriceEur) / prevPriceEur) * 1000.0).roundToInt() / 10.0
            } else {
                existing?.priceChangePercent ?: 0.0
            }

            if (existing == null) {
                newCount++
            } else if (priceEur < existing.priceEur * 0.96) {
                dropCount++
            }

            var candidate = WatchListingEntity(
                id = listingId,
                sourceId = site.id,
                sourceName = site.name,
                externalId = raw.externalId,
                title = raw.title.trim(),
                normalizedBrand = brand,
                modelName = model,
                referenceNumber = reference,
                originalPrice = parsedPrice.first,
                originalCurrency = parsedPrice.second,
                priceEur = priceEur,
                condition = condition,
                saleType = raw.saleType,
                country = raw.country.ifBlank { site.countryDefault },
                sellerName = raw.sellerName,
                url = raw.url,
                imageUrl = raw.imageUrl,
                auctionEndTimeMillis = raw.auctionEndTimeMillis,
                bidsCount = raw.bidsCount,
                isFavorite = existing?.isFavorite ?: false,
                isViewed = existing?.isViewed ?: false,
                viewedAt = existing?.viewedAt,
                firstSeenAt = existing?.firstSeenAt ?: now,
                lastSeenAt = now,
                previousPriceEur = if (existing != null && existing.priceEur != priceEur) existing.priceEur else existing?.previousPriceEur,
                priceChangePercent = priceChangePct
            )

            // Duplicate check
            val tentativeKey = DuplicateDetector.computeDedupGroupKey(brand, model, reference, priceEur)
            val peersInGroup = database.watchListingDao().getByDedupGroup(tentativeKey, listingId)
            val dupAnalysis = DuplicateDetector.analyze(candidate, peersInGroup)
            if (dupAnalysis.isDuplicate) dupCount++

            // Score calculation
            val brandPeers = database.watchListingDao().getByBrandOnce(brand)
            val scoreResult = OpportunityScorer.evaluate(candidate, brandPeers, now)

            candidate = candidate.copy(
                dedupGroupKey = dupAnalysis.dedupGroupKey,
                isDuplicate = dupAnalysis.isDuplicate,
                duplicateOfId = dupAnalysis.duplicateOfId,
                opportunityScore = scoreResult.score,
                scoreReasons = scoreResult.reasons.joinToString("\n")
            )

            database.watchListingDao().upsert(candidate)

            // Record price history if new or price changed
            val lastHistory = database.priceHistoryDao().getLatestForListing(listingId)
            if (lastHistory == null || lastHistory.priceEur != priceEur) {
                database.priceHistoryDao().insert(
                    PriceHistoryEntity(
                        listingId = listingId,
                        priceOriginal = parsedPrice.first,
                        currency = parsedPrice.second,
                        priceEur = priceEur,
                        recordedAt = now
                    )
                )
            }

            // Trigger local + optional Telegram alerts on new high-score deals or price drops
            if (!candidate.isDuplicate) {
                val matchingProfile = activeProfiles.firstOrNull { profile ->
                    DealFilterCriteria.fromProfile(profile).matches(candidate, now)
                }
                val isNewHighDeal = existing == null && candidate.opportunityScore >= minNotifyScore && matchingProfile != null
                val isSignificantDrop = existing != null && priceEur <= existing.priceEur * 0.90

                if (isNewHighDeal || isSignificantDrop) {
                    val notifType = if (isSignificantDrop) NotificationType.PRICE_DROP else NotificationType.NEW_DEAL
                    val notifTitle = if (isSignificantDrop) {
                        "Scădere preț ${candidate.normalizedBrand}: ${candidate.priceEur.roundToInt()} €"
                    } else {
                        "Oportunitate Scor ${candidate.opportunityScore}: ${candidate.normalizedBrand}"
                    }
                    val notifMsg = "${candidate.title} (${candidate.originalPrice} ${candidate.originalCurrency} ≈ ${candidate.priceEur} €) • ${site.name}"

                    var sentTg = false
                    if (settings.telegramEnabled && (matchingProfile?.notifyTelegram != false)) {
                        sentTg = telegramNotifier.sendMessage(
                            botToken = settings.telegramBotToken,
                            chatId = settings.telegramChatId,
                            text = "⌚ *$notifTitle*\n$notifMsg\n${candidate.url}"
                        )
                    }
                    database.appNotificationDao().insert(
                        AppNotificationEntity(
                            listingId = candidate.id,
                            profileId = matchingProfile?.id,
                            title = notifTitle,
                            message = notifMsg,
                            type = notifType,
                            opportunityScore = candidate.opportunityScore,
                            createdAt = now,
                            sentToTelegram = sentTg
                        )
                    )
                    if (matchingProfile?.notifyLocal != false) {
                        notificationHelper.notifyDeal(candidate, notifTitle, notifMsg, notifType)
                    }
                }
            }
        }

        val finishedAt = System.currentTimeMillis()
        val finalStatus = if (uniqueRaw.isNotEmpty()) ScanStatus.OK else lastResult.status
        val isErrorStatus = finalStatus in setOf(
            ScanStatus.BLOCKED_ANTI_BOT,
            ScanStatus.RATE_LIMITED,
            ScanStatus.NETWORK_ERROR,
            ScanStatus.PARSE_ERROR
        )
        val failures = if (isErrorStatus) site.consecutiveFailures + 1 else 0
        val cooldownMillis = when {
            finalStatus == ScanStatus.RATE_LIMITED -> finishedAt + 15 * 60_000L
            finalStatus == ScanStatus.BLOCKED_ANTI_BOT -> finishedAt + 30 * 60_000L
            failures >= 3 -> finishedAt + 10 * 60_000L
            else -> 0L
        }

        database.monitoredSiteDao().update(
            site.copy(
                lastScanAt = finishedAt,
                lastStatus = finalStatus,
                lastMessage = lastResult.message.ifBlank { finalStatus.labelRo },
                lastItemsFound = uniqueRaw.size,
                consecutiveFailures = failures,
                cooldownUntilMillis = cooldownMillis
            )
        )

        database.scanLogDao().insert(
            ScanLogEntity(
                runId = runId,
                siteId = site.id,
                siteName = site.name,
                startedAt = startedAt,
                finishedAt = finishedAt,
                status = finalStatus,
                itemsScanned = uniqueRaw.size,
                newItemsFound = newCount,
                duplicatesSkipped = dupCount,
                priceDropsFound = dropCount,
                errorMessage = if (finalStatus == ScanStatus.OK) "" else lastResult.message,
                durationMs = finishedAt - startedAt
            )
        )

        return SiteOutcome(
            scannedItems = uniqueRaw.size,
            newItems = newCount,
            priceDrops = dropCount
        )
    }

    private suspend fun executeWithControlledRetry(
        site: MonitoredSiteEntity,
        query: String,
        adapter: SiteAdapter
    ): SiteScanResult {
        val maxAttempts = (site.maxRetries + 1).coerceIn(1, 2)
        var attempt = 0
        var backoffMs = 500L
        var result = SiteScanResult(ScanStatus.NETWORK_ERROR, message = "Neinițializat")

        while (attempt < maxAttempts) {
            result = adapter.scan(site, query)
            if (result.status == ScanStatus.OK || !result.isRetryable) {
                return result
            }
            attempt++
            if (attempt < maxAttempts) {
                delay(backoffMs)
                backoffMs *= 2
            }
        }
        return result
    }

    private suspend fun checkEndingSoonAuctions(
        thresholdMinutes: Int,
        telegramEnabled: Boolean,
        telegramToken: String,
        telegramChatId: String
    ) {
        val now = System.currentTimeMillis()
        val until = now + thresholdMinutes * 60_000L
        val all = database.watchListingDao().getAllOnce()
        val urgent = all.filter {
            !it.isDuplicate &&
                it.saleType != SaleType.FIXED_PRICE &&
                it.auctionEndTimeMillis != null &&
                it.auctionEndTimeMillis in (now + 60_000L)..until &&
                (it.isFavorite || it.opportunityScore >= 60)
        }.take(3)

        for (deal in urgent) {
            val minsLeft = ((deal.auctionEndTimeMillis!! - now) / 60_000L).coerceAtLeast(1)
            val title = "Licitație se încheie în ${minsLeft}m: ${deal.normalizedBrand}"
            val msg = "${deal.title} • ${deal.originalPrice} ${deal.originalCurrency} (${deal.priceEur} €) • ${deal.sourceName}"
            notificationHelper.notifyDeal(deal, title, msg, NotificationType.ENDING_SOON)
            if (telegramEnabled) {
                telegramNotifier.sendMessage(telegramToken, telegramChatId, "⏳ *$title*\n$msg\n${deal.url}")
            }
        }
    }
}
