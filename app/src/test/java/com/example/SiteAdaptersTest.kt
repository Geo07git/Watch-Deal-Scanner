package com.example

import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.scanner.AukroAdapter
import com.example.watchscanner.data.scanner.Chrono24Adapter
import com.example.watchscanner.data.scanner.CustomSiteAdapter
import com.example.watchscanner.data.scanner.EbayAdapter
import com.example.watchscanner.data.scanner.RicardoAdapter
import com.example.watchscanner.data.scanner.WatchfinderAdapter
import com.example.watchscanner.data.scanner.YahooJapanAdapter
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.model.SiteAdapterType
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SiteAdaptersTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OkHttpClient()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `ebay adapter parses public rss xml feed`() = runTest {
        val rssXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>Omega Seamaster Diver 300M 210.30.42.20.01.001</title>
                  <link>https://www.ebay.com/itm/1234567890</link>
                  <guid>1234567890</guid>
                  <description><![CDATA[<strong>$3,450.00</strong> 2 bids Time Left: 1h 30m]]></description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(rssXml))
        val site = MonitoredSiteEntity(
            id = "ebay",
            name = "eBay",
            baseUrl = server.url("/").toString().trimEnd('/'),
            adapterType = SiteAdapterType.EBAY,
            currencyDefault = "USD",
            countryDefault = "US"
        )

        val result = EbayAdapter(client).scan(site, "omega seamaster")
        assertEquals(ScanStatus.OK, result.status)
        assertEquals(1, result.listings.size)
        assertEquals("1234567890", result.listings.first().externalId)
        assertEquals(SaleType.AUCTION, result.listings.first().saleType)
        assertEquals(2, result.listings.first().bidsCount)
    }

    @Test
    fun `chrono24 adapter detects cloudflare 403 and returns zero invented results`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("Server", "cloudflare")
                .addHeader("cf-mitigated", "challenge")
                .setBody("<html><title>Attention Required! | Cloudflare</title></html>")
        )
        val site = MonitoredSiteEntity(
            id = "chrono24",
            name = "Chrono24",
            baseUrl = server.url("/").toString().trimEnd('/'),
            adapterType = SiteAdapterType.CHRONO24
        )

        val result = Chrono24Adapter(client).scan(site, "rolex")
        assertEquals(ScanStatus.BLOCKED_ANTI_BOT, result.status)
        assertTrue(result.listings.isEmpty())
    }

    @Test
    fun `aukro adapter parses public json search response`() = runTest {
        val aukroJson = """
            {
              "content": [
                {
                  "itemId": "70554433",
                  "itemName": "Prim Diplomat Gold Vintage",
                  "seoUrl": "prim-diplomat-gold-vintage",
                  "priceWithShipping": { "amount": 12500.0, "currency": "CZK" },
                  "biddingActive": true,
                  "buyNowActive": false,
                  "bidsCount": 4,
                  "stateName": "Použité"
                }
              ]
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(aukroJson))

        val site = MonitoredSiteEntity(
            id = "aukro",
            name = "Aukro",
            baseUrl = server.url("/").toString().trimEnd('/'),
            adapterType = SiteAdapterType.AUKRO,
            currencyDefault = "CZK",
            countryDefault = "CZ"
        )
        val result = AukroAdapter(client).scan(site, "prim")
        assertEquals(ScanStatus.OK, result.status)
        assertEquals(1, result.listings.size)
        assertEquals(12500.0, result.listings.first().explicitPrice ?: 0.0, 0.01)
        assertEquals("CZK", result.listings.first().explicitCurrency)
        assertEquals(SaleType.AUCTION, result.listings.first().saleType)
    }

    @Test
    fun `yahoo japan adapter parses auction cards with jpy and bids`() {
        val html = """
            <ul>
              <li class="Product">
                <a class="Product__titleLink" href="https://page.auctions.yahoo.co.jp/jp/auction/x112233">Grand Seiko SBGA211 Snowflake</a>
                <span class="Product__priceValue">485,000円</span>
                <span class="Product__bid">3</span>
                <span class="Product__time">2時間</span>
              </li>
            </ul>
        """.trimIndent()
        val site = MonitoredSiteEntity(
            id = "yahoo_jp",
            name = "Yahoo! Auctions JP",
            baseUrl = "https://auctions.yahoo.co.jp",
            adapterType = SiteAdapterType.YAHOO_JAPAN,
            currencyDefault = "JPY",
            countryDefault = "JP"
        )

        val items = YahooJapanAdapter(client).parseSearchHtml(site, html)
        assertEquals(1, items.size)
        assertEquals("x112233", items.first().externalId)
        assertEquals(3, items.first().bidsCount)
        assertEquals(SaleType.AUCTION, items.first().saleType)
    }

    @Test
    fun `watchfinder and ricardo parsers extract structured listings`() {
        val wfHtml = """
            <script type="application/ld+json">
            {
              "@type": "ItemList",
              "itemListElement": [
                {
                  "@type": "ListItem",
                  "item": {
                    "@type": "Product",
                    "name": "Tudor Black Bay 58 79030N",
                    "sku": "WF-79030N",
                    "url": "/Tudor/Black-Bay/79030N",
                    "offers": { "price": "2450", "priceCurrency": "GBP" }
                  }
                }
              ]
            }
            </script>
        """.trimIndent()
        val wfSite = MonitoredSiteEntity("watchfinder", "Watchfinder", "https://www.watchfinder.com", SiteAdapterType.WATCHFINDER)
        val wfItems = WatchfinderAdapter(client).parseHtml(wfSite, wfHtml)
        assertEquals(1, wfItems.size)
        assertEquals(2450.0, wfItems.first().explicitPrice ?: 0.0, 0.01)
        assertEquals("GBP", wfItems.first().explicitCurrency)

        val ricardoHtml = """
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "articles": [
                  { "id": "1265001122", "title": "Tissot PRX Powermatic 80", "buyNowPrice": 490.0, "bidsCount": 0 }
                ]
              }
            }
            </script>
        """.trimIndent()
        val ricSite = MonitoredSiteEntity("ricardo", "Ricardo", "https://www.ricardo.ch", SiteAdapterType.RICARDO)
        val ricItems = RicardoAdapter(client).parseHtml(ricSite, ricardoHtml)
        assertEquals(1, ricItems.size)
        assertEquals("CHF", ricItems.first().explicitCurrency)
        assertEquals(490.0, ricItems.first().explicitPrice ?: 0.0, 0.01)
    }

    @Test
    fun `custom html site adapter parses user-defined css selectors`() = runTest {
        val html = """
            <div class="watch-card">
              <h3 class="watch-title">Oris Big Crown Pointer Date</h3>
              <span class="watch-price">1150 EUR</span>
              <a class="watch-link" href="/watch/oris-1">View</a>
            </div>
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(html))

        val site = MonitoredSiteEntity(
            id = "custom_1",
            name = "Bazar Ceasuri",
            baseUrl = server.url("/").toString().trimEnd('/'),
            adapterType = SiteAdapterType.CUSTOM_HTML,
            isBuiltIn = false,
            customSearchUrlTemplate = "${server.url("/search?q={query}")}",
            customItemSelector = ".watch-card",
            customTitleSelector = ".watch-title",
            customPriceSelector = ".watch-price",
            customLinkSelector = ".watch-link"
        )

        val result = CustomSiteAdapter(client).scan(site, "oris")
        assertEquals(ScanStatus.OK, result.status)
        assertEquals(1, result.listings.size)
        assertEquals("Oris Big Crown Pointer Date", result.listings.first().title)
    }

    @Test
    fun `aukro adapter handles JsonNull fields without dropping results`() = runTest {
        val jsonWithNulls = """
            {
              "content": [
                {
                  "itemId": "998877",
                  "itemName": "Casio G-Shock GA-2100",
                  "seoUrl": null,
                  "priceWithShipping": null,
                  "price": 1950.0,
                  "biddingActive": false,
                  "buyNowActive": true,
                  "bidsCount": 0,
                  "endingTime": null,
                  "titleImageUrl": null,
                  "stateName": null
                }
              ]
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(jsonWithNulls))

        val site = MonitoredSiteEntity(
            id = "aukro",
            name = "Aukro",
            baseUrl = server.url("/").toString().trimEnd('/'),
            adapterType = SiteAdapterType.AUKRO,
            currencyDefault = "CZK",
            countryDefault = "CZ"
        )
        val result = AukroAdapter(client).scan(site, "g-shock")
        assertEquals(ScanStatus.OK, result.status)
        assertEquals(1, result.listings.size)
        assertEquals("Casio G-Shock GA-2100", result.listings.first().title)
        assertEquals(1950.0, result.listings.first().explicitPrice ?: 0.0, 0.01)
    }

    @Test
    fun `yahoo japan adapter falls back to auction anchor containers when Product class is absent`() {
        val mobileHtml = """
            <ul>
              <li class="AuctionItem">
                <a href="https://page.auctions.yahoo.co.jp/jp/auction/g998811">CASIO G-SHOCK DW-5600BB</a>
                <span class="PriceLabel">9,800円</span>
              </li>
            </ul>
        """.trimIndent()
        val site = MonitoredSiteEntity(
            id = "yahoo_jp",
            name = "Yahoo! Auctions JP",
            baseUrl = "https://auctions.yahoo.co.jp",
            adapterType = SiteAdapterType.YAHOO_JAPAN,
            currencyDefault = "JPY",
            countryDefault = "JP"
        )
        val items = YahooJapanAdapter(client).parseSearchHtml(site, mobileHtml)
        assertEquals(1, items.size)
        assertEquals("g998811", items.first().externalId)
        assertTrue(items.first().title.contains("G-SHOCK"))
    }
}
