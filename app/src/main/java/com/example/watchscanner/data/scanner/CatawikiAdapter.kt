package com.example.watchscanner.data.scanner

import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.normalizer.RawWatchListing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import java.time.Instant

class CatawikiAdapter(private val client: OkHttpClient) : SiteAdapter {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun scan(site: MonitoredSiteEntity, query: String): SiteScanResult {
        val encoded = HttpFetchHelper.encodeQuery(query)
        val base = site.baseUrl.trimEnd('/')

        // Try public Catawiki buyer search API endpoint (if accessible without Cloudflare block)
        val apiUrl = "$base/buyer/api/v3/search?q=$encoded&per_page=24"
        val apiRes = HttpFetchHelper.fetch(
            client = client,
            url = apiUrl,
            accept = "application/json"
        )
        if (apiRes.isSuccess) {
            val res = apiRes.getOrThrow()
            val issue = HttpFetchHelper.detectAntiBotOrHttpIssue(res)
            if (issue == null && res.body.trim().startsWith("{")) {
                val parsed = parseCatawikiJson(site, res.body)
                if (parsed.isNotEmpty()) {
                    return SiteScanResult(
                        status = ScanStatus.OK,
                        listings = parsed,
                        httpCode = res.code,
                        message = "Catawiki API: ${parsed.size} loturi active"
                    )
                }
            } else if (issue == ScanStatus.BLOCKED_ANTI_BOT) {
                return SiteScanResult(
                    status = ScanStatus.BLOCKED_ANTI_BOT,
                    httpCode = res.code,
                    message = "Catawiki protejat de Cloudflare/Anti-Bot (HTTP ${res.code}). Fără ocolire automată — deschide în browser sau adaugă feed alternativ."
                )
            }
        }

        // Public HTML search attempt (strictly respecting anti-bot responses)
        val htmlUrl = "$base/en/s?q=$encoded"
        val htmlRes = HttpFetchHelper.fetch(client, htmlUrl).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare rețea Catawiki: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        HttpFetchHelper.detectAntiBotOrHttpIssue(htmlRes)?.let { issue ->
            return SiteScanResult(
                status = issue,
                httpCode = htmlRes.code,
                message = if (issue == ScanStatus.BLOCKED_ANTI_BOT) {
                    "Catawiki blochează accesul automat (Cloudflare/CAPTCHA). Respectăm restricția platformei fără bypass."
                } else {
                    "Catawiki HTTP ${htmlRes.code}"
                },
                isRetryable = issue == ScanStatus.NETWORK_ERROR
            )
        }

        val items = parseCatawikiHtml(site, htmlRes.body)
        return SiteScanResult(
            status = ScanStatus.OK,
            listings = items,
            httpCode = htmlRes.code,
            message = "Catawiki: ${items.size} loturi preluate"
        )
    }

    internal fun parseCatawikiJson(site: MonitoredSiteEntity, body: String): List<RawWatchListing> {
        return runCatching {
            val root = json.parseToJsonElement(body).asObj() ?: return emptyList()
            val lots = root["lots"].asArr() ?: root["results"].asArr() ?: return emptyList()
            lots.mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                val id = obj["id"].asStr() ?: return@mapNotNull null
                val title = obj["title"].asStr() ?: return@mapNotNull null
                val url = obj["url"].asStr()
                    ?.let { HttpFetchHelper.absoluteUrl(site.baseUrl, it) }
                    ?: HttpFetchHelper.absoluteUrl(site.baseUrl, "/en/l/$id")
                val bidEur = obj["current_bid_amount"].asObj()?.get("EUR").asDoubleSafe()
                    ?: obj["currentBid"].asDoubleSafe()
                val img = obj["original_image_url"].asStr() ?: obj["thumb_image_url"].asStr().orEmpty()
                val endIso = obj["bidding_end_time"].asStr()
                val endMillis = endIso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                val bids = obj["bid_count"].asIntSafe() ?: 0

                RawWatchListing(
                    sourceId = site.id,
                    sourceName = site.name,
                    externalId = id,
                    title = title,
                    explicitPrice = bidEur,
                    explicitCurrency = "EUR",
                    saleType = SaleType.AUCTION,
                    country = "EU",
                    url = url,
                    imageUrl = img,
                    auctionEndTimeMillis = endMillis,
                    bidsCount = bids
                )
            }
        }.getOrDefault(emptyList()).take(40)
    }

    internal fun parseCatawikiHtml(site: MonitoredSiteEntity, html: String): List<RawWatchListing> {
        val doc = Jsoup.parse(html, site.baseUrl)
        val cards = doc.select("article[data-testid*=lot], a[href*=/l/]")
        return cards.mapNotNull { card ->
            val linkEl = if (card.tagName() == "a") card else card.selectFirst("a[href*=/l/]") ?: return@mapNotNull null
            val href = HttpFetchHelper.absoluteUrl(site.baseUrl, linkEl.attr("href"))
            val title = card.selectFirst("h2, h3, [class*=title]")?.text()?.trim() ?: linkEl.attr("title").trim()
            val priceText = card.selectFirst("[class*=bid], [class*=price]")?.text()?.trim().orEmpty()
            val img = card.selectFirst("img")?.attr("abs:src").orEmpty()
            if (title.isBlank() || href.isBlank()) return@mapNotNull null
            val extId = Regex("""/l/(\d+)""").find(href)?.groupValues?.get(1) ?: href.hashCode().toString()
            RawWatchListing(
                sourceId = site.id,
                sourceName = site.name,
                externalId = extId,
                title = title,
                priceText = priceText,
                saleType = SaleType.AUCTION,
                country = "EU",
                url = href,
                imageUrl = img
            )
        }.distinctBy { it.externalId }.take(40)
    }
}
