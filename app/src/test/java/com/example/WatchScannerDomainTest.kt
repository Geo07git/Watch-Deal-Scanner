package com.example

import com.example.watchscanner.data.local.entity.SearchProfileEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.domain.dedup.DuplicateDetector
import com.example.watchscanner.domain.filter.DealFilterCriteria
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.WatchCondition
import com.example.watchscanner.domain.normalizer.WatchDataNormalizer
import com.example.watchscanner.domain.scoring.OpportunityScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchScannerDomainTest {

    @Test
    fun `normalizer extracts brand model reference and condition across languages`() {
        val title1 = "Omega Speedmaster Professional Ref. 311.30.42.30.01.005 Full Set Box Papers"
        assertEquals("Omega", WatchDataNormalizer.extractBrand(title1))
        assertEquals("Speedmaster", WatchDataNormalizer.extractModel(title1, "Omega"))
        assertEquals("311.30.42.30.01.005", WatchDataNormalizer.extractReference(title1))

        val title2 = "Seiko Prospex SPB143J1 Vintage Diver ジャンク 不動"
        assertEquals("Seiko", WatchDataNormalizer.extractBrand(title2))
        assertEquals("Prospex", WatchDataNormalizer.extractModel(title2, "Seiko"))
        assertEquals("SPB143J1", WatchDataNormalizer.extractReference(title2))
        assertEquals(WatchCondition.DEFECTIVE, WatchDataNormalizer.detectCondition(title2))

        val title3 = "Prim Sport II 1978 starožitné hodinky"
        assertEquals("Prim", WatchDataNormalizer.extractBrand(title3))
        assertEquals(WatchCondition.VINTAGE, WatchDataNormalizer.detectCondition(title3))
    }

    @Test
    fun `price parser handles european us chf czk and jpy formats`() {
        val eur = WatchDataNormalizer.parsePrice("€1.450,50")
        assertNotNull(eur)
        assertEquals(1450.50, eur!!.amount, 0.01)
        assertEquals("EUR", eur.currencyCode)

        val usd = WatchDataNormalizer.parsePrice("$2,350.00")
        assertEquals(2350.0, usd!!.amount, 0.01)
        assertEquals("USD", usd.currencyCode)

        val chf = WatchDataNormalizer.parsePrice("CHF 1'850.-")
        assertEquals(1850.0, chf!!.amount, 0.01)
        assertEquals("CHF", chf.currencyCode)

        val czk = WatchDataNormalizer.parsePrice("15 800 Kč")
        assertEquals(15800.0, czk!!.amount, 0.01)
        assertEquals("CZK", czk.currencyCode)

        val jpy = WatchDataNormalizer.parsePrice("¥142,000")
        assertEquals(142000.0, jpy!!.amount, 0.01)
        assertEquals("JPY", jpy.currencyCode)
    }

    @Test
    fun `duplicate detector catches near-identical listings across sites`() {
        val original = WatchListingEntity(
            id = "ebay::111",
            sourceId = "ebay",
            sourceName = "eBay",
            externalId = "111",
            title = "Tudor Black Bay 58 79030N Full Set",
            normalizedBrand = "Tudor",
            modelName = "Black Bay",
            referenceNumber = "79030N",
            originalPrice = 2600.0,
            originalCurrency = "EUR",
            priceEur = 2600.0,
            condition = WatchCondition.USED,
            saleType = SaleType.FIXED_PRICE,
            country = "DE",
            url = "https://ebay.com/itm/111"
        )
        val crossListed = original.copy(
            id = "ricardo::999",
            sourceId = "ricardo",
            sourceName = "Ricardo",
            externalId = "999",
            title = "Tudor Black Bay 58 Ref 79030N Full Set Box",
            priceEur = 2650.0,
            url = "https://ricardo.ch/de/a/999"
        )

        val analysis = DuplicateDetector.analyze(crossListed, listOf(original))
        assertTrue(analysis.isDuplicate)
        assertEquals("ebay::111", analysis.duplicateOfId)
    }

    @Test
    fun `opportunity scorer rewards below-median price drop and urgent low-bid auction`() {
        val now = 1_700_000_000_000L
        val peers = listOf(1000.0, 1100.0, 1200.0).mapIndexed { i, p ->
            WatchListingEntity(
                id = "s::$i",
                sourceId = "s",
                sourceName = "S",
                externalId = "$i",
                title = "Seiko Prospex SPB143",
                normalizedBrand = "Seiko",
                modelName = "Prospex",
                referenceNumber = "SPB143",
                originalPrice = p,
                originalCurrency = "EUR",
                priceEur = p,
                condition = WatchCondition.USED,
                saleType = SaleType.FIXED_PRICE,
                country = "DE",
                url = "https://example.com/$i"
            )
        }

        val bargain = WatchListingEntity(
            id = "yahoo::555",
            sourceId = "yahoo_jp",
            sourceName = "Yahoo JP",
            externalId = "555",
            title = "Seiko Prospex SPB143 Full Set Box Papers",
            normalizedBrand = "Seiko",
            modelName = "Prospex",
            referenceNumber = "SPB143",
            originalPrice = 700.0,
            originalCurrency = "EUR",
            priceEur = 700.0,
            condition = WatchCondition.USED,
            saleType = SaleType.AUCTION,
            country = "JP",
            url = "https://auctions.yahoo.co.jp/jp/auction/555",
            auctionEndTimeMillis = now + 45 * 60_000L,
            bidsCount = 1,
            priceChangePercent = -10.0
        )

        val result = OpportunityScorer.evaluate(bargain, peers, now)
        assertTrue("Expected high opportunity score >= 80, got ${result.score}", result.score >= 80)
        assertTrue(result.reasons.isNotEmpty())
    }

    @Test
    fun `filter criteria filters brand price range condition and duplicates`() {
        val item = WatchListingEntity(
            id = "aukro::1",
            sourceId = "aukro",
            sourceName = "Aukro",
            externalId = "1",
            title = "Longines Conquest Heritage Vintage",
            normalizedBrand = "Longines",
            modelName = "Conquest",
            referenceNumber = "L1.611",
            originalPrice = 15000.0,
            originalCurrency = "CZK",
            priceEur = 595.0,
            condition = WatchCondition.VINTAGE,
            saleType = SaleType.AUCTION,
            country = "CZ",
            url = "https://aukro.cz/1",
            opportunityScore = 72
        )

        val matching = DealFilterCriteria(
            brand = "Longines",
            minPriceEur = 400.0,
            maxPriceEur = 800.0,
            conditions = setOf(WatchCondition.VINTAGE),
            saleTypes = setOf(SaleType.AUCTION),
            minOpportunityScore = 60
        )
        assertTrue(matching.matches(item))

        val tooExpensive = matching.copy(minPriceEur = 900.0)
        assertFalse(tooExpensive.matches(item))
    }

    @Test
    fun `g-shock profile and brand filter match normalized Casio G-Shock listing`() {
        val gShock = WatchListingEntity(
            id = "yahoo_jp::gs1",
            sourceId = "yahoo_jp",
            sourceName = "Yahoo! Auctions JP",
            externalId = "gs1",
            title = "CASIO G-SHOCK DW-5600E Tough Solar",
            normalizedBrand = WatchDataNormalizer.extractBrand("CASIO G-SHOCK DW-5600E Tough Solar"),
            modelName = WatchDataNormalizer.extractModel("CASIO G-SHOCK DW-5600E Tough Solar", "Casio"),
            referenceNumber = "",
            originalPrice = 12000.0,
            originalCurrency = "JPY",
            priceEur = 74.0,
            condition = WatchCondition.USED,
            saleType = SaleType.AUCTION,
            country = "JP",
            url = "https://auctions.yahoo.co.jp/jp/auction/gs1",
            opportunityScore = 68
        )

        assertEquals("Casio", gShock.normalizedBrand)
        assertEquals("G-Shock", gShock.modelName)

        // User enters "G-Shock" in brand filter field
        val brandAsModelFilter = DealFilterCriteria(brand = "G-Shock")
        assertTrue(brandAsModelFilter.matches(gShock))

        // User creates profile with query="g-shock" and no explicit brand/model filter
        val profile = SearchProfileEntity(
            id = 4L,
            name = "G-Shock",
            query = "g-shock",
            minOpportunityScore = 50
        )
        val fromProfile = DealFilterCriteria.fromProfile(profile)
        assertTrue(fromProfile.matches(gShock))

        // Hyphenated alphanumeric G-Shock references are extracted properly, ignoring "G-SHOCK" itself
        assertEquals("DW-5600E", WatchDataNormalizer.extractReference("CASIO G-SHOCK DW-5600E Tough Solar"))
        assertEquals("GA-2100-1A1ER", WatchDataNormalizer.extractReference("Casio G-Shock GA-2100-1A1ER Black"))
        assertEquals("", WatchDataNormalizer.extractReference("Casio G-Shock Tough Solar Watch"))
    }
}
