package com.example.watchscanner.data.scanner

import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.normalizer.RawWatchListing
import com.example.watchscanner.domain.normalizer.WatchDataNormalizer
import okhttp3.OkHttpClient
import org.jsoup.Jsoup

class YahooJapanAdapter(private val client: OkHttpClient) : SiteAdapter {

    override suspend fun scan(site: MonitoredSiteEntity, query: String): SiteScanResult {
        val encoded = HttpFetchHelper.encodeQuery(query)
        val url = "${site.baseUrl.trimEnd('/')}/search/search?p=$encoded&va=$encoded&b=1&n=30"
        val res = HttpFetchHelper.fetch(client, url).getOrElse { err ->
            return SiteScanResult(
                status = ScanStatus.NETWORK_ERROR,
                message = "Eroare rețea Yahoo! Auctions JP: ${err.message}",
                isRetryable = HttpFetchHelper.isTransientException(err)
            )
        }

        HttpFetchHelper.detectAntiBotOrHttpIssue(res)?.let { issue ->
            return SiteScanResult(
                status = issue,
                httpCode = res.code,
                message = "Yahoo! Auctions JP HTTP ${res.code}",
                isRetryable = issue == ScanStatus.NETWORK_ERROR
            )
        }

        val items = parseSearchHtml(site, res.body)
        return SiteScanResult(
            status = ScanStatus.OK,
            listings = items,
            httpCode = res.code,
            message = "Yahoo! Auctions JP: ${items.size} anunțuri (JPY)"
        )
    }

    internal fun parseSearchHtml(site: MonitoredSiteEntity, html: String): List<RawWatchListing> {
        val doc = Jsoup.parse(html, site.baseUrl)
        val primaryCards = doc.select("li.Product, div.Product")
        val cards = if (primaryCards.isNotEmpty()) {
            primaryCards
        } else {
            doc.select("li:has(a[href*=/jp/auction/]), div[class*=Item]:has(a[href*=/jp/auction/]), article:has(a[href*=/jp/auction/])")
        }
        return cards.mapNotNull { card ->
            val linkEl = card.selectFirst("a.Product__titleLink, a[href*=/jp/auction/]") ?: return@mapNotNull null
            val href = HttpFetchHelper.absoluteUrl(site.baseUrl, linkEl.attr("href"))
            val title = card.selectFirst(".Product__titleLink, .Product__title, [class*=title]")?.text()?.trim()
                ?.ifBlank { linkEl.text().trim() }
                ?: linkEl.text().trim()
            if (title.isBlank() || href.isBlank()) return@mapNotNull null

            val priceText = card.selectFirst(".Product__priceValue")?.text()?.trim()
                ?.ifBlank { null }
                ?: card.selectFirst("[class*=price], [class*=Price]")?.text()?.trim()
                ?: Regex("""[\d,]+\s*(?:円|¥)""").find(card.text())?.value
                ?: ""
            if (priceText.isBlank()) return@mapNotNull null

            val bidsText = card.selectFirst(".Product__bid, [class*=bid]")?.text()?.trim().orEmpty()
            val timeText = card.selectFirst(".Product__time, [class*=time]")?.text()?.trim().orEmpty()
            val img = card.selectFirst("img.Product__imageData, img")?.let {
                HttpFetchHelper.absoluteUrl(site.baseUrl, it.attr("src").ifBlank { it.attr("data-src") })
            }.orEmpty()
            val extId = Regex("""/auction/([a-zA-Z0-9]+)""").find(href)?.groupValues?.get(1)
                ?: card.attr("data-auction-id").ifBlank { href.hashCode().toString() }

            val bids = Regex("""(\d+)""").find(bidsText)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val hasBuyNow = card.selectFirst(".Product__price--buynow") != null
            val saleType = when {
                hasBuyNow && timeText.isNotBlank() -> SaleType.BOTH
                timeText.isNotBlank() || bids > 0 -> SaleType.AUCTION
                else -> SaleType.FIXED_PRICE
            }

            RawWatchListing(
                sourceId = site.id,
                sourceName = site.name,
                externalId = extId,
                title = title,
                priceText = if (priceText.contains("円") || priceText.contains("¥")) priceText else "$priceText JPY",
                explicitCurrency = "JPY",
                conditionHint = card.selectFirst(".Product__condition, .Product__icons")?.text().orEmpty(),
                saleType = saleType,
                country = "JP",
                url = href,
                imageUrl = img,
                auctionEndTimeMillis = WatchDataNormalizer.parseRelativeTimeToEndMillis(timeText),
                relativeTimeText = timeText,
                bidsCount = bids
            )
        }.distinctBy { it.externalId }.take(40)
    }
}
