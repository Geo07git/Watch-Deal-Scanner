package com.example.watchscanner.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AmberUrgent
import com.example.ui.theme.EmeraldOpportunity
import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.data.scanner.ScanProgressState
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.ui.components.EmptyStateBanner
import com.example.watchscanner.ui.components.WatchDealCard
import com.example.watchscanner.ui.components.formatTimeRemaining

@Composable
fun DashboardScreen(
    scanProgress: ScanProgressState,
    allListings: List<WatchListingEntity>,
    endingSoon: List<WatchListingEntity>,
    sites: List<MonitoredSiteEntity>,
    unreadAlertsCount: Int,
    onStartScan: () -> Unit,
    onOpenDeals: () -> Unit,
    onOpenDealDetail: (String) -> Unit,
    onToggleFavorite: (WatchListingEntity) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSites: () -> Unit,
    onStopScan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val nonDupListings = allListings.filter { !it.isDuplicate }
    val highOppCount = nonDupListings.count { it.opportunityScore >= 75 }
    val activeSitesCount = sites.count { it.isEnabled }
    val okSitesCount = sites.count { it.lastStatus == ScanStatus.OK }
    val topOpportunities = nonDupListings
        .sortedByDescending { it.opportunityScore }
        .take(5)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Command Banner
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_horology_banner_1796550563700),
                        contentDescription = "Horological Scanner Radar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .clip(MaterialTheme.shapes.extraLarge)
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xD90B0F14),
                                        Color(0xEC0B0F14)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = if (scanProgress.isScanning) {
                                    EmeraldOpportunity.copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                },
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (scanProgress.isScanning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = EmeraldOpportunity
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Radar,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (scanProgress.isScanning) {
                                            "SCANARE LIVE • ${scanProgress.completedSites}/${scanProgress.totalSites}"
                                        } else {
                                            "AUTONOM ON-DEVICE • v1.0"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (scanProgress.isScanning) EmeraldOpportunity else MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Text(
                                text = "$activeSitesCount surse active",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1)
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = "Watch Deal Scanner",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (scanProgress.isScanning) {
                                "Analizează: ${scanProgress.currentSiteName}"
                            } else if (scanProgress.lastRunSummary.isNotBlank()) {
                                scanProgress.lastRunSummary
                            } else {
                                "Monitorizare locală SQLite + WorkManager + Foreground Service, fără server extern."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFCBD5E1)
                        )

                        if (scanProgress.isScanning) {
                            Spacer(Modifier.height(10.dp))
                            if (scanProgress.totalSites > 0 && scanProgress.completedSites > 0) {
                                LinearProgressIndicator(
                                    progress = { scanProgress.completedSites.toFloat() / scanProgress.totalSites.toFloat() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = if (scanProgress.isScanning) onStopScan else onStartScan,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_scan_now_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (scanProgress.isScanning) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    contentColor = if (scanProgress.isScanning) {
                                        MaterialTheme.colorScheme.onError
                                    } else {
                                        MaterialTheme.colorScheme.onPrimary
                                    }
                                )
                            ) {
                                Icon(
                                    imageVector = if (scanProgress.isScanning) Icons.Default.Sync else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (scanProgress.isScanning) "Oprește Scanarea" else "Scanează Acum")
                            }

                            OutlinedButton(
                                onClick = onOpenSites,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_sites_status_button"),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Text("Stare ($okSitesCount/$activeSitesCount)")
                            }
                        }
                    }
                }
            }
        }

        // KPI Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MetricTile(
                        label = "Oferte Unice",
                        value = nonDupListings.size.toString(),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDeals
                    )
                    MetricTile(
                        label = "Oportunități ≥75",
                        value = highOppCount.toString(),
                        accent = EmeraldOpportunity,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDeals
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MetricTile(
                        label = "Licitații pe final",
                        value = endingSoon.size.toString(),
                        accent = AmberUrgent,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDeals
                    )
                    MetricTile(
                        label = "Alerte necitite",
                        value = unreadAlertsCount.toString(),
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenNotifications
                    )
                }
            }
        }

        // Quick Hub Shortcuts
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickShortcutChip(Icons.Default.Bookmark, "Favorite", Modifier.weight(1f), onOpenFavorites)
                QuickShortcutChip(Icons.Default.History, "Istoric", Modifier.weight(1f), onOpenHistory)
                QuickShortcutChip(Icons.Default.Notifications, "Alerte", Modifier.weight(1f), onOpenNotifications)
                QuickShortcutChip(Icons.Default.Settings, "Backup/Set", Modifier.weight(1f), onOpenSettings)
                QuickShortcutChip(Icons.AutoMirrored.Filled.HelpOutline, "Ghid", Modifier.weight(1f), onOpenGuide)
            }
        }

        // Ending soon auctions radar
        if (endingSoon.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Licitații Aproape de Final",
                    actionLabel = "Vezi toate",
                    onAction = onOpenDeals
                )
            }
            items(endingSoon.take(3), key = { "ending_${it.id}" }) { deal ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDealDetail(deal.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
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
                                text = deal.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1
                            )
                            Text(
                                text = "${deal.sourceName} • ${deal.bidsCount} oferte • ${deal.priceEur} €",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = AmberUrgent.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = AmberUrgent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = formatTimeRemaining(deal.auctionEndTimeMillis) ?: "-",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberUrgent
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Opportunities
        item {
            SectionHeader(
                title = "Top Oportunități Detectate",
                actionLabel = "Toate ofertele",
                onAction = onOpenDeals
            )
        }

        if (topOpportunities.isEmpty()) {
            item {
                EmptyStateBanner(
                    icon = Icons.Default.Radar,
                    title = "Nicio ofertă scanată încă",
                    subtitle = "Apasă «Scanează Acum» pentru a interoga în timp real sursele configurate direct de pe telefon. Aplicația nu generează anunțuri inventate.",
                    actionLabel = if (scanProgress.isScanning) null else "Pornește Prima Scanare",
                    onAction = onStartScan
                )
            }
        } else {
            items(topOpportunities, key = { it.id }) { deal ->
                WatchDealCard(
                    listing = deal,
                    onClick = { onOpenDealDetail(deal.id) },
                    onToggleFavorite = { onToggleFavorite(deal) }
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun QuickShortcutChip(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        TextButton(onClick = onAction) {
            Text(actionLabel)
        }
    }
}
