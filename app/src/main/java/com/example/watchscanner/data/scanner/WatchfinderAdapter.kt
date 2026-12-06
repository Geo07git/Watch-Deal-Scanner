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

class WatchfinderAdapter(private val client: OkHttpClient) : SiteAdapter {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun scan(site: MonitoredSiteEntity, query: String): SiteScanResult {
        val encoded = HttpFetchHelper.encodeQuery(query)
        val url = "${site.baseUrl.trimEnd('/')}/search?q=$encoded"
        val res = HttpFetchHelper.fetch(client, url).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare rețea Watchfinder: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        HttpFetchHelper.detectAntiBotOrHttpIssue(res)?.let { issue ->
            return SiteScanResult(
                status = issue,
                httpCode = res.code,
                message = if (issue == ScanStatus.BLOCKED_ANTI_BOT) {
                    "Watchfinder a returnat protecție anti-bot (HTTP ${res.code})"
                } else {
                    "Watchfinder HTTP ${res.code}"
                },
                isRetryable = issue == ScanStatus.NETWORK_ERROR
            )
        }

        val listings = parseHtml(site, res.body)
        return SiteScanResult(
            status = ScanStatus.OK,
            listings = listings,
            httpCode = res.code,
            message = "Watchfinder: ${listings.size} anunțuri preluate"
        )
    }

    internal fun parseHtml(site: MonitoredSiteEntity, html: String): List<RawWatchListing> {
        val doc = Jsoup.parse(html, site.baseUrl)
        val results = mutableListOf<RawWatchListing>()

        // 1. Parse structured JSON-LD Product / ItemList
        doc.select("script[type=application/ld+json]").forEach { script ->
            val rawJson = script.data().trim()
            if (rawJson.isBlank()) return@forEach
            runCatching {
                val element = json.parseToJsonElement(rawJson)
                when (element) {
                    is JsonArray -> element.forEach { elem ->
                        elem.asObj()?.let { extractJsonLdItem(site, it, results) }
                    }
                    is JsonObject -> {
                        val items = element["itemListElement"].asArr()
                        if (items != null) {
                            items.forEach { li ->
                                val liObj = li.asObj() ?: return@forEach
                                val itemObj = liObj["item"].asObj() ?: liObj
                                extractJsonLdItem(site, itemObj, results)
                            }
                        } else {
                            extractJsonLdItem(site, element, results)
                        }
                    }
                    else -> Unit
                }
            }
        }

        if (results.isNotEmpty()) return results.distinctBy { it.externalId }.take(40)

        // 2. Fallback HTML product cards
        val cards = doc.select(".prods_card, .product-card, article[data-product-id], div[data-testid*=product]")
        cards.forEach { card ->
            val linkEl = card.selectFirst("a[href]") ?: return@forEach
            val href = HttpFetchHelper.absoluteUrl(site.baseUrl, linkEl.attr("href"))
            val title = card.selectFirst(".prods_title, .product-title, h2, h3")?.text()?.trim()
                ?: linkEl.attr("title").trim()
            val priceText = card.selectFirst(".prods_price, .price, [data-testid*=price]")?.text()?.trim().orEmpty()
            val img = card.selectFirst("img")?.let {
                HttpFetchHelper.absoluteUrl(site.baseUrl, it.attr("src").ifBlank { it.attr("data-src") })
            }.orEmpty()
            if (title.isNotBlank() && href.isNotBlank()) {
                val extId = card.attr("data-product-id").ifBlank { href.substringAfterLast("/").ifBlank { href.hashCode().toString() } }
                results.add(
                    RawWatchListing(
                        sourceId = site.id,
                        sourceName = site.name,
                        externalId = extId,
                        title = title,
                        priceText = priceText,
                        conditionHint = "pre-owned",
                        saleType = SaleType.FIXED_PRICE,
                        country = site.countryDefault,
                        url = href,
                        imageUrl = img
                    )
                )
            }
        }
        return results.distinctBy { it.externalId }.take(40)
    }

    private fun extractJsonLdItem(site: MonitoredSiteEntity, obj: JsonObject, out: MutableList<RawWatchListing>) {
        val type = obj["@type"].asStr().orEmpty()
        if (!type.equals("Product", ignoreCase = true) && !obj.containsKey("offers")) return
        val name = obj["name"].asStr() ?: return
        val urlRaw = obj["url"].asStr() ?: return
        val offers = obj["offers"].asObj() ?: obj["offers"].asArr()?.firstOrNull().asObj()
        val price = offers?.get("price").asDoubleSafe()
        val currency = offers?.get("priceCurrency").asStr() ?: site.currencyDefault
        val img = obj["image"].asStr()
            ?: obj["image"].asArr()?.firstOrNull().asStr()
            ?: obj["image"].asObj()?.get("url").asStr()
            .orEmpty()
        val sku = obj["sku"].asStr() ?: urlRaw.hashCode().toString()
        out.add(
            RawWatchListing(
                sourceId = site.id,
                sourceName = site.name,
                externalId = sku,
                title = name,
                explicitPrice = price,
                explicitCurrency = currency,
                conditionHint = "pre-owned",
                saleType = SaleType.FIXED_PRICE,
                country = site.countryDefault,
                url = HttpFetchHelper.absoluteUrl(site.baseUrl, urlRaw),
                imageUrl = HttpFetchHelper.absoluteUrl(site.baseUrl, img)
            )
        )
    }
}
