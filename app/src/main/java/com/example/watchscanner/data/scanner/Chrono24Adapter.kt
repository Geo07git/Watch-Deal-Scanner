package com.example.watchscanner.data.scanner

import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.normalizer.RawWatchListing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.jsoup.Jsoup

class Chrono24Adapter(private val client: OkHttpClient) : SiteAdapter {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun scan(site: MonitoredSiteEntity, query: String): SiteScanResult {
        val encoded = HttpFetchHelper.encodeQuery(query)
        val url = "${site.baseUrl.trimEnd('/')}/search/index.htm?query=$encoded&dosearch=true"
        val res = HttpFetchHelper.fetch(client, url).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare rețea Chrono24: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        HttpFetchHelper.detectAntiBotOrHttpIssue(res)?.let { issue ->
            return SiteScanResult(
                status = issue,
                httpCode = res.code,
                message = if (issue == ScanStatus.BLOCKED_ANTI_BOT) {
                    "Chrono24 a activat protecția Cloudflare/Anti-Bot (HTTP ${res.code}). Aplicația nu ocolește CAPTCHA; folosește deschiderea directă în browser sau un feed RSS/partener."
                } else {
                    "Chrono24 HTTP ${res.code}"
                },
                isRetryable = issue == ScanStatus.NETWORK_ERROR
            )
        }

        val items = parseHtml(site, res.body)
        return SiteScanResult(
            status = ScanStatus.OK,
            listings = items,
            httpCode = res.code,
            message = "Chrono24: ${items.size} anunțuri preluate"
        )
    }

    internal fun parseHtml(site: MonitoredSiteEntity, html: String): List<RawWatchListing> {
        val doc = Jsoup.parse(html, site.baseUrl)
        val out = mutableListOf<RawWatchListing>()

        // JSON-LD ItemList
        doc.select("script[type=application/ld+json]").forEach { script ->
            runCatching {
                val elem = json.parseToJsonElement(script.data().trim())
                if (elem is JsonObject) {
                    val itemList = elem["itemListElement"].asArr()
                        ?: elem["@graph"].asArr()
                    itemList?.forEach { node ->
                        val nodeObj = node.asObj() ?: return@forEach
                        val item = nodeObj["item"].asObj() ?: nodeObj
                        val name = item["name"].asStr() ?: return@forEach
                        val itemUrl = item["url"].asStr() ?: return@forEach
                        val offers = item["offers"].asObj() ?: item["offers"].asArr()?.firstOrNull().asObj()
                        val price = offers?.get("price").asDoubleSafe()
                        val currency = offers?.get("priceCurrency").asStr() ?: site.currencyDefault
                        val img = item["image"].asStr().orEmpty()
                        out.add(
                            RawWatchListing(
                                sourceId = site.id,
                                sourceName = site.name,
                                externalId = itemUrl.substringAfterLast("--").removeSuffix(".htm").ifBlank { itemUrl.hashCode().toString() },
                                title = name,
                                explicitPrice = price,
                                explicitCurrency = currency,
                                saleType = SaleType.FIXED_PRICE,
                                country = site.countryDefault,
                                url = HttpFetchHelper.absoluteUrl(site.baseUrl, itemUrl),
                                imageUrl = img
                            )
                        )
                    }
                }
            }
        }
        if (out.isNotEmpty()) return out.distinctBy { it.externalId }.take(40)

        // HTML fallback
        val cards = doc.select(".article-item-container, a.rcard, div[data-article-id]")
        cards.forEach { card ->
            val linkEl = if (card.tagName() == "a") card else card.selectFirst("a[href]") ?: return@forEach
            val href = HttpFetchHelper.absoluteUrl(site.baseUrl, linkEl.attr("href"))
            val title = card.selectFirst(".text-bold, .article-title, h2, h3")?.text()?.trim()
                ?: linkEl.attr("title").trim()
            val priceText = card.selectFirst(".article-price, [class*=price]")?.text()?.trim().orEmpty()
            val img = card.selectFirst("img")?.let {
                HttpFetchHelper.absoluteUrl(site.baseUrl, it.attr("src").ifBlank { it.attr("data-original") })
            }.orEmpty()
            if (title.isNotBlank() && href.isNotBlank()) {
                val extId = card.attr("data-article-id").ifBlank { href.hashCode().toString() }
                out.add(
                    RawWatchListing(
                        sourceId = site.id,
                        sourceName = site.name,
                        externalId = extId,
                        title = title,
                        priceText = priceText,
                        saleType = SaleType.FIXED_PRICE,
                        country = site.countryDefault,
                        url = href,
                        imageUrl = img
                    )
                )
            }
        }
        return out.distinctBy { it.externalId }.take(40)
    }
}
