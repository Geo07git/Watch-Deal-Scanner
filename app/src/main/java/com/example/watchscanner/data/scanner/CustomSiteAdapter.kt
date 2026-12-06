package com.example.watchscanner.data.scanner

import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.model.SiteAdapterType
import com.example.watchscanner.domain.normalizer.RawWatchListing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.jsoup.parser.Parser

class CustomSiteAdapter(private val client: OkHttpClient) : SiteAdapter {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun scan(site: MonitoredSiteEntity, query: String): SiteScanResult {
        val encoded = HttpFetchHelper.encodeQuery(query)
        val targetUrl = if (site.customSearchUrlTemplate.contains("{query}")) {
            site.customSearchUrlTemplate.replace("{query}", encoded)
        } else if (site.customSearchUrlTemplate.isNotBlank()) {
            site.customSearchUrlTemplate
        } else {
            site.baseUrl
        }

        val headers = if (site.apiKeyOrToken.isNotBlank()) {
            mapOf("Authorization" to "Bearer ${site.apiKeyOrToken.trim()}")
        } else {
            emptyMap()
        }

        val res = HttpFetchHelper.fetch(client, targetUrl, extraHeaders = headers).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare rețea ${site.name}: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        HttpFetchHelper.detectAntiBotOrHttpIssue(res)?.let { issue ->
            return SiteScanResult(
                status = issue,
                httpCode = res.code,
                message = "${site.name}: HTTP ${res.code} (${issue.labelRo})",
                isRetryable = issue == ScanStatus.NETWORK_ERROR
            )
        }

        return when (site.adapterType) {
            SiteAdapterType.CUSTOM_RSS -> {
                val items = parseRssOrAtom(site, res.body)
                SiteScanResult(
                    status = ScanStatus.OK,
                    listings = items,
                    httpCode = res.code,
                    message = "RSS ${site.name}: ${items.size} elemente"
                )
            }
            SiteAdapterType.CUSTOM_JSON -> {
                val items = parseCustomJson(site, res.body)
                SiteScanResult(
                    status = ScanStatus.OK,
                    listings = items,
                    httpCode = res.code,
                    message = "JSON ${site.name}: ${items.size} elemente"
                )
            }
            else -> {
                val items = parseCustomHtml(site, res.body)
                SiteScanResult(
                    status = ScanStatus.OK,
                    listings = items,
                    httpCode = res.code,
                    message = "HTML ${site.name}: ${items.size} elemente"
                )
            }
        }
    }

    internal fun parseRssOrAtom(site: MonitoredSiteEntity, xml: String): List<RawWatchListing> {
        val doc = Jsoup.parse(xml, site.baseUrl, Parser.xmlParser())
        val entries = doc.select("item, entry")
        return entries.mapNotNull { entry ->
            val title = entry.selectFirst("title")?.text()?.trim().orEmpty()
            val link = entry.selectFirst("link")?.let { el ->
                el.attr("href").ifBlank { el.text() }
            }?.trim().orEmpty()
            if (title.isBlank() || link.isBlank()) return@mapNotNull null
            val summary = entry.selectFirst("description, summary, content")?.text().orEmpty()
            val cleanText = Jsoup.parse(summary).text()
            val priceText = Regex("""(?:EUR|USD|GBP|CHF|CZK|JPY|€|\$|£)\s*[\d.,']+|\d[\d.,']*\s*(?:EUR|USD|GBP|CHF|Kč|€|\$|£)""")
                .find("$title $cleanText")?.value.orEmpty()
            val extId = entry.selectFirst("guid, id")?.text()?.trim().orEmpty().ifBlank { link.hashCode().toString() }
            val img = Jsoup.parse(summary).selectFirst("img")?.attr("src").orEmpty()

            RawWatchListing(
                sourceId = site.id,
                sourceName = site.name,
                externalId = extId,
                title = title,
                priceText = priceText,
                explicitCurrency = site.currencyDefault,
                conditionHint = cleanText,
                saleType = SaleType.FIXED_PRICE,
                country = site.countryDefault,
                url = HttpFetchHelper.absoluteUrl(site.baseUrl, link),
                imageUrl = img
            )
        }.take(40)
    }

    internal fun parseCustomHtml(site: MonitoredSiteEntity, html: String): List<RawWatchListing> {
        val doc = Jsoup.parse(html, site.baseUrl)
        val itemSel = site.customItemSelector.ifBlank { "article, .product, .item, li.listing" }
        val titleSel = site.customTitleSelector.ifBlank { "h2, h3, .title, a" }
        val priceSel = site.customPriceSelector.ifBlank { ".price, [class*=price]" }
        val linkSel = site.customLinkSelector.ifBlank { "a[href]" }
        val imgSel = site.customImageSelector.ifBlank { "img" }
        val condSel = site.customConditionSelector

        return doc.select(itemSel).mapNotNull { card ->
            val title = card.selectFirst(titleSel)?.text()?.trim().orEmpty()
            val linkEl = card.selectFirst(linkSel)
            val href = linkEl?.let { HttpFetchHelper.absoluteUrl(site.baseUrl, it.attr("href")) }.orEmpty()
            if (title.isBlank() || href.isBlank()) return@mapNotNull null

            val priceText = card.selectFirst(priceSel)?.text()?.trim().orEmpty()
            val img = card.selectFirst(imgSel)?.let {
                HttpFetchHelper.absoluteUrl(site.baseUrl, it.attr("src").ifBlank { it.attr("data-src") })
            }.orEmpty()
            val cond = if (condSel.isNotBlank()) card.selectFirst(condSel)?.text().orEmpty() else ""

            RawWatchListing(
                sourceId = site.id,
                sourceName = site.name,
                externalId = href.hashCode().toString(),
                title = title,
                priceText = priceText,
                explicitCurrency = site.currencyDefault,
                conditionHint = cond,
                saleType = SaleType.FIXED_PRICE,
                country = site.countryDefault,
                url = href,
                imageUrl = img
            )
        }.take(40)
    }

    internal fun parseCustomJson(site: MonitoredSiteEntity, rawJson: String): List<RawWatchListing> {
        return runCatching {
            val elem = json.parseToJsonElement(rawJson)
            val array: JsonArray = when (elem) {
                is JsonArray -> elem
                is JsonObject -> {
                    val path = site.customItemSelector.trim()
                    if (path.isNotBlank() && elem[path] is JsonArray) {
                        elem[path] as JsonArray
                    } else {
                        elem.values.firstOrNull { it is JsonArray } as? JsonArray ?: JsonArray(emptyList())
                    }
                }
                else -> JsonArray(emptyList())
            }
            val titleKey = site.customTitleSelector.ifBlank { "title" }
            val priceKey = site.customPriceSelector.ifBlank { "price" }
            val linkKey = site.customLinkSelector.ifBlank { "url" }
            val imgKey = site.customImageSelector.ifBlank { "image" }

            array.mapNotNull { node ->
                val obj = node as? JsonObject ?: return@mapNotNull null
                val title = obj[titleKey]?.jsonPrimitive?.content ?: obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val url = obj[linkKey]?.jsonPrimitive?.content ?: obj["link"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val priceStr = obj[priceKey]?.jsonPrimitive?.content.orEmpty()
                val id = obj["id"]?.jsonPrimitive?.content ?: url.hashCode().toString()
                val img = obj[imgKey]?.jsonPrimitive?.content.orEmpty()

                RawWatchListing(
                    sourceId = site.id,
                    sourceName = site.name,
                    externalId = id,
                    title = title,
                    priceText = priceStr,
                    explicitPrice = priceStr.toDoubleOrNull(),
                    explicitCurrency = site.currencyDefault,
                    saleType = SaleType.FIXED_PRICE,
                    country = site.countryDefault,
                    url = HttpFetchHelper.absoluteUrl(site.baseUrl, url),
                    imageUrl = img
                )
            }
        }.getOrDefault(emptyList()).take(40)
    }
}
