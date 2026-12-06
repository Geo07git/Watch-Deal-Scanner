package com.example.watchscanner.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.watchscanner.data.local.entity.AppNotificationEntity
import com.example.watchscanner.data.local.entity.PriceHistoryEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.ui.components.EmptyStateBanner
import com.example.watchscanner.ui.components.WatchDealCard
import com.example.watchscanner.ui.components.formatPrice
import com.example.watchscanner.ui.components.formatTimestamp

@Composable
fun HubMenuScreen(
    favoritesCount: Int,
    historyCount: Int,
    unreadAlertsCount: Int,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("hub_menu_list"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Centru Autonom",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Date stocate 100% local în SQLite (Room) pe dispozitiv.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            HubNavCard(
                icon = Icons.Default.Bookmark,
                title = "Favorite",
                subtitle = "$favoritesCount ceasuri salvate",
                onClick = onOpenFavorites,
                testTag = "hub_favorites_card"
            )
        }
        item {
            HubNavCard(
                icon = Icons.Default.History,
                title = "Istoric Vizualizări & Prețuri",
                subtitle = "$historyCount anunțuri vizualizate + evoluție prețuri",
                onClick = onOpenHistory,
                testTag = "hub_history_card"
            )
        }
        item {
            HubNavCard(
                icon = Icons.Default.Notifications,
                title = "Notificări Locale",
                subtitle = if (unreadAlertsCount > 0) "$unreadAlertsCount alerte necitite" else "Toate alertele au fost citite",
                badgeCount = unreadAlertsCount,
                onClick = onOpenNotifications,
                testTag = "hub_notifications_card"
            )
        }
        item {
            HubNavCard(
                icon = Icons.Default.Settings,
                title = "Setări, Telegram & Backup DB",
                subtitle = "Programare WorkManager, Foreground Service, Export/Restaurare JSON",
                onClick = onOpenSettings,
                testTag = "hub_settings_card"
            )
        }
        item {
            HubNavCard(
                icon = Icons.AutoMirrored.Filled.HelpOutline,
                title = "Ghid Utilizare & Limitări Android",
                subtitle = "Instalare, permisiuni, scanare cu ecran închis și politici site-uri",
                onClick = onOpenGuide,
                testTag = "hub_guide_card"
            )
        }
    }
}

@Composable
private fun HubNavCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    badgeCount: Int = 0
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (badgeCount > 0) {
                Badge { Text(badgeCount.toString()) }
                Spacer(Modifier.width(8.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    favorites: List<WatchListingEntity>,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onToggleFavorite: (WatchListingEntity) -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Favorite (${favorites.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("favorites_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (favorites.isEmpty()) {
                item(key = "favorites_empty") {
                    EmptyStateBanner(
                        icon = Icons.Default.Bookmark,
                        title = "Niciun ceas la favorite",
                        subtitle = "Apasă simbolul inimă pe orice ofertă pentru a o păstra și proteja de curățarea automată."
                    )
                }
            } else {
                items(favorites, key = { it.id }) { item ->
                    WatchDealCard(
                        listing = item,
                        onClick = { onOpenDetail(item.id) },
                        onToggleFavorite = { onToggleFavorite(item) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewedListings: List<WatchListingEntity>,
    recentPriceHistory: List<PriceHistoryEntity>,
    allListingsMap: Map<String, WatchListingEntity>,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onToggleFavorite: (WatchListingEntity) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Istoric") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SegmentedButton(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text("Vizualizate (${viewedListings.size})")
                }
                SegmentedButton(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Istoric Prețuri (${recentPriceHistory.size})")
                }
            }

            if (tab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("history_viewed_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (viewedListings.isEmpty()) {
                        item(key = "history_viewed_empty") {
                            EmptyStateBanner(
                                icon = Icons.Default.History,
                                title = "Nicio ofertă vizualizată încă",
                                subtitle = "Anunțurile deschise pentru analiză apar automat aici."
                            )
                        }
                    } else {
                        items(viewedListings, key = { it.id }) { item ->
                            WatchDealCard(
                                listing = item,
                                onClick = { onOpenDetail(item.id) },
                                onToggleFavorite = { onToggleFavorite(item) }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("history_prices_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (recentPriceHistory.isEmpty()) {
                        item(key = "history_prices_empty") {
                            EmptyStateBanner(
                                icon = Icons.Default.History,
                                title = "Fără înregistrări de preț",
                                subtitle = "Evoluția prețurilor se salvează la fiecare scanare."
                            )
                        }
                    } else {
                        items(recentPriceHistory, key = { it.id }) { ph ->
                            val listing = allListingsMap[ph.listingId]
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = listing != null) {
                                        listing?.let { onOpenDetail(it.id) }
                                    },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = listing?.title ?: ph.listingId,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = formatTimestamp(ph.recordedAt),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = formatPrice(ph.priceEur, "EUR"),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (ph.currency != "EUR") {
                                            Text(
                                                text = formatPrice(ph.priceOriginal, ph.currency),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notifications: List<AppNotificationEntity>,
    onBack: () -> Unit,
    onMarkRead: (Long) -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenDeal: (String) -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Notificări") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi")
                    }
                },
                actions = {
                    if (notifications.any { !it.isRead }) {
                        TextButton(onClick = onMarkAllRead) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Citește tot")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("notifications_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (notifications.isEmpty()) {
                item(key = "notifications_empty") {
                    EmptyStateBanner(
                        icon = Icons.Default.Notifications,
                        title = "Nicio alertă încă",
                        subtitle = "Vei primi notificări locale (și opțional pe Telegram) când apar oportunități cu scor ridicat, scăderi de preț sau licitații pe final."
                    )
                }
            } else {
                items(notifications, key = { it.id }) { notif ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onMarkRead(notif.id)
                                notif.listingId?.let(onOpenDeal)
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (notif.isRead) {
                                MaterialTheme.colorScheme.surfaceContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = notif.type.labelRo,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = formatTimestamp(notif.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = notif.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (notif.isRead) FontWeight.Normal else FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = notif.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
