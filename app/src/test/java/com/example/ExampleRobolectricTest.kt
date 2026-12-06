package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.watchscanner.data.backup.DatabaseBackupManager
import com.example.watchscanner.data.local.WatchScannerDatabase
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.data.preferences.ScannerPreferences
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.WatchCondition
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Watch Deal Scanner", appName)
    }

    @Test
    fun `room database seeds defaults and backup roundtrip restores listings`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, WatchScannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        WatchScannerDatabase.seedDefaults(db)
        val sites = db.monitoredSiteDao().getAllOnce()
        assertEquals(7, sites.size)

        val listing = WatchListingEntity(
            id = "ebay::test_999",
            sourceId = "ebay",
            sourceName = "eBay Global",
            externalId = "test_999",
            title = "Citizen Promaster NY0040",
            normalizedBrand = "Citizen",
            modelName = "Promaster",
            referenceNumber = "NY0040",
            originalPrice = 220.0,
            originalCurrency = "EUR",
            priceEur = 220.0,
            condition = WatchCondition.USED,
            saleType = SaleType.FIXED_PRICE,
            country = "DE",
            url = "https://www.ebay.com/itm/test_999",
            opportunityScore = 78
        )
        db.watchListingDao().upsert(listing)

        val prefs = ScannerPreferences(context)
        val backupManager = DatabaseBackupManager(context, db, prefs)
        val exportedJson = backupManager.exportToJsonString()
        assertTrue(exportedJson.contains("NY0040"))

        db.watchListingDao().deleteAll()
        assertEquals(0, db.watchListingDao().getAllOnce().size)

        val restoreResult = backupManager.restoreFromJsonString(exportedJson, replaceExisting = true)
        assertTrue(restoreResult.isSuccess)
        val restored = db.watchListingDao().getAllOnce()
        assertEquals(1, restored.size)
        assertEquals("Citizen", restored.first().normalizedBrand)

        db.close()
    }

    @Test
    fun `compose navigation renders dashboard deals sites and hub`() {
        composeRule.setContent {
            WatchDealScannerApp()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_scan_now_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_deals").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("deals_search_input").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_sites").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_custom_site_fab").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_favorites_card").assertIsDisplayed()
    }

    @Test
    fun `all major screens support vertical scrolling`() {
        composeRule.setContent {
            WatchDealScannerApp()
        }
        composeRule.waitForIdle()

        // Dashboard scrolls down to bottom opportunities / empty state
        composeRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasText("Top Oportunități Detectate"))
        composeRule.onNodeWithText("Top Oportunități Detectate").assertIsDisplayed()

        // Sites screen scrolls down to later built-in sites (e.g. Ricardo.ch)
        composeRule.onNodeWithTag("nav_sites").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Site-uri (7)")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("sites_list")
            .performScrollToNode(hasText("Ricardo.ch"))
        composeRule.onNodeWithText("Ricardo.ch").assertIsDisplayed()

        // Hub scrolls down to Settings and Guide, and Settings scrolls to Export Backup
        composeRule.onNodeWithTag("nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_menu_list")
            .performScrollToNode(hasText("Setări, Telegram & Backup DB"))
        composeRule.onNodeWithTag("hub_settings_card").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasText("Exportă"))
        composeRule.onNodeWithTag("export_backup_button").assertIsDisplayed()

        // Touch swipe gesture works on LazyColumn
        composeRule.onNodeWithTag("settings_list").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
    }

    @Test
    fun `clicking exclusive profile scan immediately shows live scanning state on deals screen`() {
        composeRule.setContent {
            WatchDealScannerApp()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_profiles").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Scanează doar acesta")).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onAllNodes(hasText("Scanează doar acesta"))[0].performClick()
        composeRule.waitForIdle()

        // Immediately after navigation to Oferte, DealsScreen shows live scan banner instead of empty-filter message
        composeRule.onNodeWithTag("deals_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("live_scan_banner").assertIsDisplayed()

        // Tapping Stop cancels the active scan cleanly
        composeRule.onNodeWithTag("stop_scan_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stop_scan_button").assertDoesNotExist()
    }

    @Test
    fun `seeded default profiles include G-Shock template and repair legacy broken query`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, WatchScannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        WatchScannerDatabase.seedDefaults(db)
        val initialProfiles = db.searchProfileDao().getAllOnce()
        val gShock = initialProfiles.firstOrNull { it.name == "G-Shock" }
        assertTrue(gShock != null)
        assertEquals("g-shock", gShock!!.query)
        assertEquals(0, gShock.minOpportunityScore)

        // Simulate a legacy broken G-Shock profile from earlier build and verify repair
        db.searchProfileDao().upsert(
            gShock.copy(query = "automatic watch", minOpportunityScore = 55)
        )
        WatchScannerDatabase.ensureGShockTemplateProfile(db)
        val repaired = db.searchProfileDao().getAllOnce().first { it.name == "G-Shock" }
        assertEquals("g-shock", repaired.query)
        assertEquals(0, repaired.minOpportunityScore)

        db.close()
    }
}
