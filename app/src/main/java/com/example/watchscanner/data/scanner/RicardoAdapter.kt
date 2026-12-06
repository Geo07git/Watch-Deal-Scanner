package com.example.watchscanner.data.scanner

import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.normalizer.RawWatchListing
import com.example.watchscanner.domain.normalizer.WatchDataNormalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import java.time.Instant

class RicardoAdapter(private val client: OkHttpClient) : SiteAdapter {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun scan(site: MonitoredSiteEntity, query: String): SiteScanResult {
        val encoded = HttpFetchHelper.encodeQuery(query)
        val url = "${site.baseUrl.trimEnd('/')}/de/s/$encoded/"
        val res = HttpFetchHelper.fetch(client, url).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare rețea Ricardo.ch: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        HttpFetchHelper.detectAntiBotOrHttpIssue(res)?.let { issue ->
            return SiteScanResult(
                status = issue,
                httpCode = res.code,
                message = "Ricardo.ch HTTP ${res.code} (${issue.labelRo})",
                isRetryable = issue == ScanStatus.NETWORK_ERROR
            )
        }

        val items = parseHtml(site, res.body)
        return SiteScanResult(
            status = ScanStatus.OK,
            listings = items,
            httpCode = res.code,
            message = "Ricardo.ch: ${items.size} anunțuri (CHF)"
        )
    }

    internal fun parseHtml(site: MonitoredSiteEntity, html: String): List<RawWatchListing> {
        val doc = Jsoup.parse(html, site.baseUrl)
        val results = mutableListOf<RawWatchListing>()

        // 1. Check __NEXT_DATA__ if present
        doc.selectFirst("script#__NEXT_DATA__")?.data()?.let { nextData ->
            runCatching {
                val root = json.parseToJsonElement(nextData).jsonObject
                findRicardoArticlesInJson(site, root, results)
            }
        }
        if (results.isNotEmpty()) return results.distinctBy { it.externalId }.take(40)

        // 2. HTML cards fallback
        val cards = doc.select("a[href*=/de/a/], article[data-testid*=listing], div[data-testid*=article]")
        cards.forEach { card ->
            val linkEl = if (card.tagName() == "a") card else card.selectFirst("a[href*=/de/a/]") ?: return@forEach
            val href = HttpFetchHelper.absoluteUrl(site.baseUrl, linkEl.attr("href"))
            val title = card.selectFirst("h2, h3, [data-testid*=title]")?.text()?.trim()
                ?: linkEl.attr("title").trim()
            val priceText = card.selectFirst("[data-testid*=price], span:matches((?i)CHF|\\d+\\s*[.,]\\d{2})")?.text()?.trim().orEmpty()
            val timeText = card.selectFirst("[data-testid*=end], time")?.text()?.trim().orEmpty()
            val img = card.selectFirst("img")?.let {
                HttpFetchHelper.absoluteUrl(site.baseUrl, it.attr("src").ifBlank { it.attr("data-src") })
            }.orEmpty()
            if (title.isNotBlank() && href.isNotBlank()) {
                val extId = Regex("""-(\d{8,12})/?$""").find(href)?.groupValues?.get(1) ?: href.hashCode().toString()
                val isAuction = card.text().contains("Gebot", ignoreCase = true) || timeText.isNotBlank()
                results.add(
                    RawWatchListing(
                        sourceId = site.id,
                        sourceName = site.name,
                        externalId = extId,
                        title = title,
                        priceText = priceText.ifBlank { "CHF 0" },
                        explicitCurrency = "CHF",
                        conditionHint = card.text(),
                        saleType = if (isAuction) SaleType.AUCTION else SaleType.FIXED_PRICE,
                        country = "CH",
                        url = href,
                        imageUrl = img,
                        auctionEndTimeMillis = WatchDataNormalizer.parseRelativeTimeToEndMillis(timeText),
                        relativeTimeText = timeText
                    )
                )
            }
        }
        return results.distinctBy { it.externalId }.take(40)
    }

    private fun findRicardoArticlesInJson(site: MonitoredSiteEntity, node: JsonObject, out: MutableList<RawWatchListing>) {
        node.values.forEach { value ->
            when (value) {
                is JsonArray -> {
                    value.forEach { elem ->
                        if (elem is JsonObject) {
                            val id = elem["id"].asStr()
                            val title = elem["title"].asStr()
                            if (id != null && title != null && (elem.containsKey("bidPrice") || elem.containsKey("buyNowPrice"))) {
                                val bidPrice = elem["bidPrice"].asDoubleSafe()
                                val buyNowPrice = elem["buyNowPrice"].asDoubleSafe()
                                val price = bidPrice ?: buyNowPrice
                                val saleType = when {
                                    bidPrice != null && buyNowPrice != null -> SaleType.BOTH
                                    bidPrice != null -> SaleType.AUCTION
                                    else -> SaleType.FIXED_PRICE
                                }
                                val endDate = elem["endDate"].asStr()
                                val endMillis = endDate?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                                val bids = elem["bidsCount"].asIntSafe() ?: 0
                                val img = elem["image"].asStr().orEmpty()
                                out.add(
                                    RawWatchListing(
                                        sourceId = site.id,
                                        sourceName = site.name,
                                        externalId = id,
                                        title = title,
                                        explicitPrice = price,
                                        explicitCurrency = "CHF",
                                        saleType = saleType,
                                        country = "CH",
                                        url = HttpFetchHelper.absoluteUrl(site.baseUrl, "/de/a/$id/"),
                                        imageUrl = img,
                                        auctionEndTimeMillis = endMillis,
                                        bidsCount = bids
                                    )
                                )
                            } else {
                                findRicardoArticlesInJson(site, elem, out)
                            }
                        }
                    }
                }
                is JsonObject -> findRicardoArticlesInJson(site, value, out)
                else -> Unit
            }
        }
    }
}
