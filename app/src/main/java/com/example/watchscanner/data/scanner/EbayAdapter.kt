package com.example.watchscanner.data.scanner

import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.normalizer.RawWatchListing
import com.example.watchscanner.domain.normalizer.WatchDataNormalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.time.Instant

class EbayAdapter(private val client: OkHttpClient) : SiteAdapter {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun scan(site: MonitoredSiteEntity, query: String): SiteScanResult {
        val token = site.apiKeyOrToken.trim()
        if (token.isNotEmpty()) {
            val apiResult = scanBrowseApi(site, query, token)
            if (apiResult.status == ScanStatus.OK) return apiResult
            if (apiResult.status == ScanStatus.AUTH_REQUIRED) return apiResult
        }

        // Public RSS feed (eBay _rss=1) - lightweight & structured
        val encoded = HttpFetchHelper.encodeQuery(query)
        val base = site.baseUrl.trimEnd('/')
        val rssUrl = "$base/sch/i.html?_nkw=$encoded&_sacat=31387&_sop=10&_rss=1"
        val rssRes = HttpFetchHelper.fetch(
            client = client,
            url = rssUrl,
            accept = "application/rss+xml, application/xml, text/xml, */*"
        ).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare rețea eBay: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        HttpFetchHelper.detectAntiBotOrHttpIssue(rssRes)?.let { issue ->
            return SiteScanResult(
                status = issue,
                httpCode = rssRes.code,
                message = if (issue == ScanStatus.BLOCKED_ANTI_BOT) {
                    "eBay a solicitat verificare anti-bot. Poți introduce un eBay Browse OAuth Token în configurarea site-ului."
                } else {
                    "HTTP ${rssRes.code} de la eBay"
                },
                isRetryable = issue == ScanStatus.NETWORK_ERROR
            )
        }

        val rssItems = parseRssXml(site, rssRes.body)
        if (rssItems.isNotEmpty()) {
            return SiteScanResult(
                status = ScanStatus.OK,
                listings = rssItems,
                httpCode = rssRes.code,
                message = "RSS eBay: ${rssItems.size} anunțuri preluate"
            )
        }

        // Fallback to public HTML search page
        val htmlUrl = "$base/sch/i.html?_nkw=$encoded&_sacat=31387&_sop=10"
        val htmlRes = HttpFetchHelper.fetch(client, htmlUrl).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare rețea HTML eBay: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        HttpFetchHelper.detectAntiBotOrHttpIssue(htmlRes)?.let { issue ->
            return SiteScanResult(
                status = issue,
                httpCode = htmlRes.code,
                message = "eBay HTML blocat/limitat (HTTP ${htmlRes.code})",
                isRetryable = issue == ScanStatus.NETWORK_ERROR
            )
        }

        val htmlItems = parseSearchHtml(site, htmlRes.body)
        return SiteScanResult(
            status = ScanStatus.OK,
            listings = htmlItems,
            httpCode = htmlRes.code,
            message = "HTML eBay: ${htmlItems.size} anunțuri extrase"
        )
    }

    private fun scanBrowseApi(site: MonitoredSiteEntity, query: String, token: String): SiteScanResult {
        val encoded = HttpFetchHelper.encodeQuery(query)
        val url = "https://api.ebay.com/buy/browse/v1/item_summary/search?q=$encoded&category_ids=31387&limit=25&sort=newlyListed"
        val res = HttpFetchHelper.fetch(
            client = client,
            url = url,
            extraHeaders = mapOf("Authorization" to "Bearer $token"),
            accept = "application/json"
        ).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare eBay Browse API: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        if (res.code == 401 || res.code == 403) {
            return SiteScanResult(
                status = ScanStatus.AUTH_REQUIRED,
                httpCode = res.code,
                message = "Token eBay OAuth invalid sau expirat (HTTP ${res.code})"
            )
        }
        if (res.code !in 200..299) {
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                httpCode = res.code,
                message = "eBay API HTTP ${res.code}",
                isRetryable = res.code >= 500
            )
        }

        val parsed = runCatching {
            val root = json.parseToJsonElement(res.body).asObj() ?: return@runCatching emptyList()
            val summaries = root["itemSummaries"].asArr() ?: return@runCatching emptyList()
            summaries.mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                val id = obj["itemId"].asStr() ?: return@mapNotNull null
                val title = obj["title"].asStr() ?: return@mapNotNull null
                val itemUrl = obj["itemWebUrl"].asStr() ?: return@mapNotNull null
                val priceObj = obj["price"].asObj() ?: obj["currentBidPrice"].asObj()
                val priceVal = priceObj?.get("value").asDoubleSafe()
                val currency = priceObj?.get("currency").asStr() ?: site.currencyDefault
                val imageUrl = obj["image"].asObj()?.get("imageUrl").asStr().orEmpty()
                val condition = obj["condition"].asStr().orEmpty()
                val buyingOptions = obj["buyingOptions"].asArr()?.mapNotNull { it.asStr() }.orEmpty()
                val saleType = when {
                    buyingOptions.contains("AUCTION") && buyingOptions.contains("FIXED_PRICE") -> SaleType.BOTH
                    buyingOptions.contains("AUCTION") -> SaleType.AUCTION
                    else -> SaleType.FIXED_PRICE
                }
                val endDateIso = obj["itemEndDate"].asStr()
                val endMillis = endDateIso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                val bidCount = obj["bidCount"].asIntSafe() ?: 0
                val country = obj["itemLocation"].asObj()?.get("country").asStr() ?: site.countryDefault

                RawWatchListing(
                    sourceId = site.id,
                    sourceName = site.name,
                    externalId = id,
                    title = title,
                    explicitPrice = priceVal,
                    explicitCurrency = currency,
                    conditionHint = condition,
                    saleType = saleType,
                    country = country,
                    url = itemUrl,
                    imageUrl = imageUrl,
                    auctionEndTimeMillis = endMillis,
                    bidsCount = bidCount
                )
            }
        }.getOrElse {
            return SiteScanResult(
                status = ScanStatus.PARSE_ERROR,
                message = "Eroare parsare JSON eBay API: ${it.message}"
            )
        }

        return SiteScanResult(
            status = ScanStatus.OK,
            listings = parsed,
            httpCode = res.code,
            message = "eBay Browse API: ${parsed.size} anunțuri"
        )
    }

    internal fun parseRssXml(site: MonitoredSiteEntity, xmlBody: String): List<RawWatchListing> {
        if (!xmlBody.contains("<rss", ignoreCase = true) && !xmlBody.contains("<item>", ignoreCase = true)) {
            return emptyList()
        }
        val doc = Jsoup.parse(xmlBody, "", Parser.xmlParser())
        val items = doc.select("item")
        return items.mapNotNull { item ->
            val title = item.selectFirst("title")?.text()?.trim().orEmpty()
            val link = item.selectFirst("link")?.text()?.trim().orEmpty()
            if (title.isBlank() || link.isBlank()) return@mapNotNull null

            val descHtml = item.selectFirst("description")?.text().orEmpty()
            val descDoc = Jsoup.parse(descHtml)
            val priceText = descDoc.selectFirst("strong, b")?.text()
                ?: Regex("""(?:USD|EUR|GBP|CHF|\$|€|£)\s*[\d,.]+""").find(descDoc.text())?.value
                ?: ""
            val imgUrl = descDoc.selectFirst("img")?.attr("src").orEmpty()
            val guid = item.selectFirst("guid")?.text()?.trim().orEmpty()
            val extId = Regex("""/itm/(\d+)""").find(link)?.groupValues?.get(1)
                ?: guid.ifBlank { link.hashCode().toString() }

            val descLower = descDoc.text().lowercase()
            val saleType = if (descLower.contains("bid")) SaleType.AUCTION else SaleType.FIXED_PRICE
            val bids = Regex("""(\d+)\s+bid""").find(descLower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val timeLeftText = Regex("""Time Left:\s*([^\n<]+)""", RegexOption.IGNORE_CASE)
                .find(descDoc.text())?.groupValues?.get(1).orEmpty()

            RawWatchListing(
                sourceId = site.id,
                sourceName = site.name,
                externalId = extId,
                title = title,
                priceText = priceText,
                conditionHint = descDoc.text(),
                saleType = saleType,
                country = site.countryDefault,
                url = link,
                imageUrl = imgUrl,
                auctionEndTimeMillis = WatchDataNormalizer.parseRelativeTimeToEndMillis(timeLeftText),
                relativeTimeText = timeLeftText,
                bidsCount = bids
            )
        }.take(40)
    }

    internal fun parseSearchHtml(site: MonitoredSiteEntity, htmlBody: String): List<RawWatchListing> {
        val doc = Jsoup.parse(htmlBody, site.baseUrl)
        val cards = doc.select("li.s-item, li.s-card, div.s-card")
        return cards.mapNotNull { card ->
            val title = card.selectFirst(".s-item__title span, .s-item__title, .s-card__title, [role=heading]")?.text()
                ?.replace("New Listing", "")?.trim().orEmpty()
            if (title.isBlank() || title.equals("Shop on eBay", ignoreCase = true)) return@mapNotNull null
            val linkEl = card.selectFirst("a.s-item__link, a.s-card__link, a[href*=/itm/]") ?: return@mapNotNull null
            val link = HttpFetchHelper.absoluteUrl(site.baseUrl, linkEl.attr("href"))
            if (link.isBlank()) return@mapNotNull null

            val priceText = card.selectFirst(".s-item__price, .s-card__price, [class*=price]")?.text().orEmpty()
            val img = card.selectFirst("img")?.let {
                HttpFetchHelper.absoluteUrl(site.baseUrl, it.attr("src").ifBlank { it.attr("data-src") })
            }.orEmpty()
            val cond = card.selectFirst(".SECONDARY_INFO")?.text().orEmpty()
            val bidsText = card.selectFirst(".s-item__bids, .s-item__bidCount")?.text().orEmpty()
            val timeLeft = card.selectFirst(".s-item__time-left")?.text().orEmpty()
            val location = card.selectFirst(".s-item__location")?.text()?.removePrefix("from ")?.trim().orEmpty()
            val extId = Regex("""/itm/(\d+)""").find(link)?.groupValues?.get(1)
                ?: link.substringBefore("?").hashCode().toString()

            val saleType = if (bidsText.contains("bid", ignoreCase = true) || timeLeft.isNotBlank()) {
                SaleType.AUCTION
            } else {
                SaleType.FIXED_PRICE
            }
            val bids = Regex("""(\d+)""").find(bidsText)?.groupValues?.get(1)?.toIntOrNull() ?: 0

            RawWatchListing(
                sourceId = site.id,
                sourceName = site.name,
                externalId = extId,
                title = title,
                priceText = priceText,
                conditionHint = cond,
                saleType = saleType,
                country = location.ifBlank { site.countryDefault },
                url = link.substringBefore("?"),
                imageUrl = img,
                auctionEndTimeMillis = WatchDataNormalizer.parseRelativeTimeToEndMillis(timeLeft),
                relativeTimeText = timeLeft,
                bidsCount = bids
            )
        }.take(40)
    }
}
