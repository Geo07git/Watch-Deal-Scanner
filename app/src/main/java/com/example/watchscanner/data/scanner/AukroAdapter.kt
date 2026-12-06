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
import java.time.Instant

class AukroAdapter(private val client: OkHttpClient) : SiteAdapter {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun scan(site: MonitoredSiteEntity, query: String): SiteScanResult {
        val encoded = HttpFetchHelper.encodeQuery(query)
        val base = site.baseUrl.trimEnd('/')

        // Try Aukro public search JSON API first
        val apiUrl = "$base/backend/api/offers/search?text=$encoded&size=25"
        val apiRes = HttpFetchHelper.fetch(
            client = client,
            url = apiUrl,
            accept = "application/json"
        )
        if (apiRes.isSuccess) {
            val res = apiRes.getOrThrow()
            val issue = HttpFetchHelper.detectAntiBotOrHttpIssue(res)
            if (issue == null && res.body.trim().startsWith("{")) {
                val parsed = parseAukroJson(site, res.body)
                if (parsed.isNotEmpty()) {
                    return SiteScanResult(
                        status = ScanStatus.OK,
                        listings = parsed,
                        httpCode = res.code,
                        message = "Aukro API: ${parsed.size} anunțuri (CZK)"
                    )
                }
            } else if (issue == ScanStatus.BLOCKED_ANTI_BOT) {
                return SiteScanResult(
                    status = issue,
                    httpCode = res.code,
                    message = "Aukro protecție anti-bot (HTTP ${res.code})"
                )
            }
        }

        // Fallback to public HTML search
        val htmlUrl = "$base/vysledky-vyhledavani?text=$encoded"
        val htmlRes = HttpFetchHelper.fetch(client, htmlUrl).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare rețea Aukro: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        HttpFetchHelper.detectAntiBotOrHttpIssue(htmlRes)?.let { issue ->
            return SiteScanResult(
                status = issue,
                httpCode = htmlRes.code,
                message = "Aukro HTTP ${htmlRes.code}",
                isRetryable = issue == ScanStatus.NETWORK_ERROR
            )
        }

        val htmlItems = parseAukroHtml(site, htmlRes.body)
        return SiteScanResult(
            status = ScanStatus.OK,
            listings = htmlItems,
            httpCode = htmlRes.code,
            message = "Aukro HTML: ${htmlItems.size} anunțuri"
        )
    }

    internal fun parseAukroJson(site: MonitoredSiteEntity, body: String): List<RawWatchListing> {
        return runCatching {
            val root = json.parseToJsonElement(body).asObj() ?: return emptyList()
            val content = root["content"].asArr() ?: root["items"].asArr() ?: root["offers"].asArr() ?: return emptyList()
            content.mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                val id = obj["itemId"].asStr() ?: obj["id"].asStr() ?: return@mapNotNull null
                val title = obj["itemName"].asStr() ?: obj["title"].asStr() ?: obj["name"].asStr() ?: return@mapNotNull null
                val seoUrl = obj["seoUrl"].asStr()
                val itemUrl = if (!seoUrl.isNullOrBlank()) {
                    HttpFetchHelper.absoluteUrl(site.baseUrl, "/$seoUrl-$id")
                } else {
                    HttpFetchHelper.absoluteUrl(site.baseUrl, "/nabidka/$id")
                }
                val priceObj = obj["priceWithShipping"].asObj() ?: obj["price"].asObj()
                val price = priceObj?.get("amount").asDoubleSafe() ?: obj["price"].asDoubleSafe()
                val currency = priceObj?.get("currency").asStr() ?: "CZK"
                val buyNow = obj["buyNowActive"].asBoolSafe() ?: false
                val bidding = obj["biddingActive"].asBoolSafe() ?: false
                val saleType = when {
                    buyNow && bidding -> SaleType.BOTH
                    bidding -> SaleType.AUCTION
                    else -> SaleType.FIXED_PRICE
                }
                val bids = obj["bidsCount"].asIntSafe() ?: 0
                val endIso = obj["endingTime"].asStr()
                val endMillis = endIso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                val img = obj["titleImageUrl"].asStr() ?: obj["imageUrl"].asStr().orEmpty()
                val cond = obj["stateName"].asStr().orEmpty()

                RawWatchListing(
                    sourceId = site.id,
                    sourceName = site.name,
                    externalId = id,
                    title = title,
                    explicitPrice = price,
                    explicitCurrency = currency,
                    conditionHint = cond,
                    saleType = saleType,
                    country = "CZ",
                    url = itemUrl,
                    imageUrl = img,
                    auctionEndTimeMillis = endMillis,
                    bidsCount = bids
                )
            }
        }.getOrDefault(emptyList()).take(40)
    }

    internal fun parseAukroHtml(site: MonitoredSiteEntity, html: String): List<RawWatchListing> {
        val doc = Jsoup.parse(html, site.baseUrl)
        val cards = doc.select("auk-list-card, auk-offer-card-item, [data-cy=offer-card], article[data-item-id], .offer-card, div[class*=card]")
        return cards.mapNotNull { card ->
            val linkEl = card.selectFirst("a[href]") ?: return@mapNotNull null
            val href = HttpFetchHelper.absoluteUrl(site.baseUrl, linkEl.attr("href"))
            val title = card.selectFirst("h2, h3, .title, [class*=title]")?.text()?.trim()
                ?: linkEl.text().trim()
            val priceText = card.selectFirst("[class*=price], .price")?.text()?.trim().orEmpty()
            val timeText = card.selectFirst("[class*=time], [class*=ending]")?.text()?.trim().orEmpty()
            val img = card.selectFirst("img")?.let {
                HttpFetchHelper.absoluteUrl(site.baseUrl, it.attr("src").ifBlank { it.attr("data-src") })
            }.orEmpty()
            if (title.isBlank() || href.isBlank()) return@mapNotNull null
            val extId = card.attr("data-item-id").ifBlank {
                Regex("""(\d{7,12})""").find(href)?.groupValues?.get(1) ?: href.hashCode().toString()
            }
            val isAuction = card.text().contains("přihaz", ignoreCase = true) || timeText.isNotBlank()
            RawWatchListing(
                sourceId = site.id,
                sourceName = site.name,
                externalId = extId,
                title = title,
                priceText = priceText,
                saleType = if (isAuction) SaleType.AUCTION else SaleType.FIXED_PRICE,
                country = "CZ",
                url = href,
                imageUrl = img,
                auctionEndTimeMillis = WatchDataNormalizer.parseRelativeTimeToEndMillis(timeText),
                relativeTimeText = timeText
            )
        }.distinctBy { it.externalId }.take(40)
    }
}
