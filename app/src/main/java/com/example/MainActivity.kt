package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.theme.WatchDealScannerTheme
import com.example.watchscanner.notification.NotificationHelper
import com.example.watchscanner.ui.screens.DashboardScreen
import com.example.watchscanner.ui.screens.DealDetailScreen
import com.example.watchscanner.ui.screens.DealsScreen
import com.example.watchscanner.ui.screens.FavoritesScreen
import com.example.watchscanner.ui.screens.GuideScreen
import com.example.watchscanner.ui.screens.HistoryScreen
import com.example.watchscanner.ui.screens.HubMenuScreen
import com.example.watchscanner.ui.screens.NotificationsScreen
import com.example.watchscanner.ui.screens.ProfilesAndBrandsScreen
import com.example.watchscanner.ui.screens.SettingsScreen
import com.example.watchscanner.ui.screens.SitesAndScannerScreen
import com.example.watchscanner.ui.viewmodel.WatchScannerViewModel
import kotlinx.serialization.Serializable

@Serializable object RouteDashboard
@Serializable object RouteDeals
@Serializable object RouteProfiles
@Serializable object RouteSites
@Serializable object RouteHub
@Serializable data class RouteDealDetail(val listingId: String)
@Serializable object RouteFavorites
@Serializable object RouteHistory
@Serializable object RouteNotifications
@Serializable object RouteSettings
@Serializable object RouteGuide

private data class TopLevelDestination(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialListingId = intent?.getStringExtra(NotificationHelper.EXTRA_LISTING_ID)
        setContent {
            WatchDealScannerApp(initialListingId = initialListingId)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchDealScannerApp(
    initialListingId: String? = null,
    viewModel: WatchScannerViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val allListings by viewModel.allListings.collectAsStateWithLifecycle()
    val filteredDeals by viewModel.filteredDeals.collectAsStateWithLifecycle()
    val filterCriteria by viewModel.filterCriteria.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val viewedHistory by viewModel.viewedHistory.collectAsStateWithLifecycle()
    val endingSoon by viewModel.endingSoonAuctions.collectAsStateWithLifecycle()
    val brandSummaries by viewModel.brandSummaries.collectAsStateWithLifecycle()
    val sites by viewModel.monitoredSites.collectAsStateWithLifecycle()
    val profiles by viewModel.searchProfiles.collectAsStateWithLifecycle()
    val scanLogs by viewModel.scanLogs.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
    val exchangeRates by viewModel.exchangeRates.collectAsStateWithLifecycle()
    val recentPriceHistory by viewModel.recentPriceHistory.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.statusBannerMessage.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper(context).hasNotificationPermission()
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    WatchDealScannerTheme(themeMode = settings.themeMode) {
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(bannerMessage) {
            bannerMessage?.let { msg ->
                snackbarHostState.showSnackbar(msg)
                viewModel.clearStatusBanner()
            }
        }

        LaunchedEffect(initialListingId) {
            if (!initialListingId.isNullOrBlank()) {
                navController.navigate(RouteDealDetail(initialListingId))
            }
        }

        val topDestinations = listOf(
            TopLevelDestination(RouteDashboard, stringResource(R.string.nav_dashboard), Icons.Filled.Radar, Icons.Outlined.Radar, "nav_dashboard"),
            TopLevelDestination(RouteDeals, stringResource(R.string.nav_deals), Icons.Filled.Watch, Icons.Outlined.Watch, "nav_deals"),
            TopLevelDestination(RouteProfiles, stringResource(R.string.nav_profiles), Icons.Filled.ManageSearch, Icons.Outlined.ManageSearch, "nav_profiles"),
            TopLevelDestination(RouteSites, stringResource(R.string.nav_sites), Icons.Filled.Language, Icons.Outlined.Language, "nav_sites"),
            TopLevelDestination(RouteHub, stringResource(R.string.nav_more), Icons.Filled.Apps, Icons.Outlined.Apps, "nav_hub")
        )

        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val isTopLevel = topDestinations.any { dest ->
            currentDestination?.hierarchy?.any { it.hasRoute(dest.route::class) } == true
        }

        val navigateTopLevel: (Any) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (isTopLevel) {
                        TopAppBar(
                            title = { Text(stringResource(R.string.app_name)) },
                            actions = {
                                IconButton(
                                    onClick = { navController.navigate(RouteNotifications) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("topbar_notifications_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadCount > 0) {
                                                Badge { Text(unreadCount.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Notifications,
                                            contentDescription = "Notificări"
                                        )
                                    }
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    if (isTopLevel && !useRail) {
                        NavigationBar {
                            topDestinations.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.hasRoute(dest.route::class)
                                } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                ) {
                    if (isTopLevel && useRail) {
                        NavigationRail {
                            topDestinations.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.hasRoute(dest.route::class)
                                } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = RouteDashboard,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        composable<RouteDashboard> {
                            DashboardScreen(
                                scanProgress = scanProgress,
                                allListings = allListings,
                                endingSoon = endingSoon,
                                sites = sites,
                                unreadAlertsCount = unreadCount,
                                onStartScan = { viewModel.triggerManualScan() },
                                onOpenDeals = { navigateTopLevel(RouteDeals) },
                                onOpenDealDetail = { id -> navController.navigate(RouteDealDetail(id)) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onOpenFavorites = { navController.navigate(RouteFavorites) },
                                onOpenHistory = { navController.navigate(RouteHistory) },
                                onOpenNotifications = { navController.navigate(RouteNotifications) },
                                onOpenSettings = { navController.navigate(RouteSettings) },
                                onOpenGuide = { navController.navigate(RouteGuide) },
                                onOpenSites = { navigateTopLevel(RouteSites) },
                                onStopScan = { viewModel.stopScan() }
                            )
                        }

                        composable<RouteDeals> {
                            DealsScreen(
                                deals = filteredDeals,
                                filter = filterCriteria,
                                sites = sites,
                                scanProgress = scanProgress,
                                onUpdateFilter = { viewModel.updateFilter(it) },
                                onResetFilter = { viewModel.resetFilter() },
                                onOpenDetail = { id -> navController.navigate(RouteDealDetail(id)) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onOpenSites = { navigateTopLevel(RouteSites) },
                                onTriggerScan = { viewModel.triggerManualScan() },
                                onStopScan = { viewModel.stopScan() }
                            )
                        }

                        composable<RouteProfiles> {
                            ProfilesAndBrandsScreen(
                                profiles = profiles,
                                brandSummaries = brandSummaries,
                                scanProgress = scanProgress,
                                onUpsertProfile = { viewModel.upsertProfile(it) },
                                onDeleteProfile = { viewModel.deleteProfile(it) },
                                onActivateOnlyAndScan = { profile ->
                                    viewModel.activateOnlyAndScanProfile(profile)
                                    navigateTopLevel(RouteDeals)
                                },
                                onRunProfileFilter = { profile ->
                                    viewModel.applyProfileFilter(profile)
                                    navigateTopLevel(RouteDeals)
                                },
                                onSelectBrand = { brand ->
                                    viewModel.applyBrandFilter(brand)
                                    navigateTopLevel(RouteDeals)
                                },
                                onOpenSites = { navigateTopLevel(RouteSites) },
                                onStopScan = { viewModel.stopScan() }
                            )
                        }

                        composable<RouteSites> {
                            SitesAndScannerScreen(
                                sites = sites,
                                scanLogs = scanLogs,
                                scanProgress = scanProgress,
                                onToggleSite = { site -> viewModel.upsertSite(site.copy(isEnabled = !site.isEnabled)) },
                                onScanSingleSite = { siteId -> viewModel.triggerManualScan(siteId) },
                                onUpsertSite = { viewModel.upsertSite(it) },
                                onDeleteSite = { viewModel.deleteSite(it) },
                                onResetCooldown = { viewModel.resetSiteCooldown(it) },
                                onStopScan = { viewModel.stopScan() }
                            )
                        }

                        composable<RouteHub> {
                            HubMenuScreen(
                                favoritesCount = favorites.size,
                                historyCount = viewedHistory.size,
                                unreadAlertsCount = unreadCount,
                                onOpenFavorites = { navController.navigate(RouteFavorites) },
                                onOpenHistory = { navController.navigate(RouteHistory) },
                                onOpenNotifications = { navController.navigate(RouteNotifications) },
                                onOpenSettings = { navController.navigate(RouteSettings) },
                                onOpenGuide = { navController.navigate(RouteGuide) }
                            )
                        }

                        composable<RouteDealDetail> { backStackEntry ->
                            val route = backStackEntry.toRoute<RouteDealDetail>()
                            val listing by viewModel.observeListing(route.listingId)
                                .collectAsStateWithLifecycle(initialValue = null)
                            val priceHistory by viewModel.observePriceHistory(route.listingId)
                                .collectAsStateWithLifecycle(initialValue = emptyList())
                            DealDetailScreen(
                                listing = listing,
                                priceHistory = priceHistory,
                                onBack = { navController.popBackStack() },
                                onMarkViewed = { viewModel.markViewed(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) }
                            )
                        }

                        composable<RouteFavorites> {
                            FavoritesScreen(
                                favorites = favorites,
                                onBack = { navController.popBackStack() },
                                onOpenDetail = { id -> navController.navigate(RouteDealDetail(id)) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) }
                            )
                        }

                        composable<RouteHistory> {
                            val listingsMap = remember(allListings) { allListings.associateBy { it.id } }
                            HistoryScreen(
                                viewedListings = viewedHistory,
                                recentPriceHistory = recentPriceHistory,
                                allListingsMap = listingsMap,
                                onBack = { navController.popBackStack() },
                                onOpenDetail = { id -> navController.navigate(RouteDealDetail(id)) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) }
                            )
                        }

                        composable<RouteNotifications> {
                            NotificationsScreen(
                                notifications = notifications,
                                onBack = { navController.popBackStack() },
                                onMarkRead = { viewModel.markNotificationRead(it) },
                                onMarkAllRead = { viewModel.markAllNotificationsRead() },
                                onOpenDeal = { id -> navController.navigate(RouteDealDetail(id)) }
                            )
                        }

                        composable<RouteSettings> {
                            SettingsScreen(
                                settings = settings,
                                exchangeRates = exchangeRates,
                                onBack = { navController.popBackStack() },
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onTestTelegram = { viewModel.testTelegram() },
                                onRefreshRates = { viewModel.refreshExchangeRates() },
                                onExportBackup = { viewModel.exportBackup(it) },
                                onRestoreBackup = { viewModel.restoreBackup(it) }
                            )
                        }

                        composable<RouteGuide> {
                            GuideScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}
