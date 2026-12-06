package com.example.watchscanner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberUrgent
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldOpportunity
import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.local.entity.ScanLogEntity
import com.example.watchscanner.data.scanner.ScanProgressState
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.model.SiteAdapterType
import com.example.watchscanner.ui.components.EmptyStateBanner
import com.example.watchscanner.ui.components.LiveScanBanner
import com.example.watchscanner.ui.components.formatTimestamp
import java.util.UUID

@Composable
fun SitesAndScannerScreen(
    sites: List<MonitoredSiteEntity>,
    scanLogs: List<ScanLogEntity>,
    scanProgress: ScanProgressState,
    onToggleSite: (MonitoredSiteEntity) -> Unit,
    onScanSingleSite: (String) -> Unit,
    onUpsertSite: (MonitoredSiteEntity) -> Unit,
    onDeleteSite: (MonitoredSiteEntity) -> Unit,
    onResetCooldown: (MonitoredSiteEntity) -> Unit,
    onStopScan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingSite by remember { mutableStateOf<MonitoredSiteEntity?>(null) }
    var showSiteDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingSite = null
                        showSiteDialog = true
                    },
                    modifier = Modifier.testTag("add_custom_site_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Adaugă site personalizat")
                }
            }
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
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text("Site-uri (${sites.size})")
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Stare & Loguri (${scanLogs.size})")
                }
            }

            LiveScanBanner(
                scanProgress = scanProgress,
                onStopScan = onStopScan,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("sites_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sites, key = { it.id }) { site ->
                        SiteCard(
                            site = site,
                            isScanningAny = scanProgress.isScanning,
                            onToggle = { onToggleSite(site) },
                            onScanNow = { onScanSingleSite(site.id) },
                            onEdit = {
                                editingSite = site
                                showSiteDialog = true
                            },
                            onDelete = { onDeleteSite(site) },
                            onResetCooldown = { onResetCooldown(site) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("scan_logs_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (scanLogs.isEmpty()) {
                        item(key = "scan_logs_empty") {
                            EmptyStateBanner(
                                icon = Icons.Default.Sensors,
                                title = "Niciun jurnal de scanare încă",
                                subtitle = "După pornirea scanerului, fiecare execuție per site va fi înregistrată aici cu durata, elementele noi, duplicatele și eventualele blocaje anti-bot."
                            )
                        }
                    } else {
                        items(scanLogs, key = { it.id }) { log ->
                            ScanLogCard(log = log)
                        }
                    }
                }
            }
        }
    }

    if (showSiteDialog) {
        SiteEditorDialog(
            initial = editingSite,
            onSave = { saved ->
                onUpsertSite(saved)
                showSiteDialog = false
            },
            onDismiss = { showSiteDialog = false }
        )
    }
}

@Composable
private fun SiteCard(
    site: MonitoredSiteEntity,
    isScanningAny: Boolean,
    onToggle: () -> Unit,
    onScanNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onResetCooldown: () -> Unit
) {
    val statusColor = when (site.lastStatus) {
        ScanStatus.OK -> EmeraldOpportunity
        ScanStatus.SCANNING -> MaterialTheme.colorScheme.primary
        ScanStatus.BLOCKED_ANTI_BOT, ScanStatus.NETWORK_ERROR, ScanStatus.PARSE_ERROR -> CrimsonAlert
        ScanStatus.RATE_LIMITED, ScanStatus.AUTH_REQUIRED -> AmberUrgent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val inCooldown = site.cooldownUntilMillis > System.currentTimeMillis()

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = site.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = statusColor.copy(alpha = 0.16f),
                            shape = MaterialTheme.shapes.extraSmall
                        ) {
                            Text(
                                text = site.lastStatus.labelRo,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${site.baseUrl} • ${site.currencyDefault} (${site.countryDefault})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(checked = site.isEnabled, onCheckedChange = { onToggle() })
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = site.lastMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Ultima scanare: ${formatTimestamp(site.lastScanAt)} • Găsite: ${site.lastItemsFound}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onScanNow,
                        enabled = !isScanningAny && site.isEnabled,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Testează")
                    }

                    if (inCooldown) {
                        TextButton(onClick = onResetCooldown) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Cooldown")
                        }
                    }
                }

                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Edit, contentDescription = "Configurează site")
                    }
                    if (!site.isBuiltIn) {
                        IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Default.Delete, contentDescription = "Șterge site")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanLogCard(log: ScanLogEntity) {
    val accent = when (log.status) {
        ScanStatus.OK -> EmeraldOpportunity
        ScanStatus.BLOCKED_ANTI_BOT, ScanStatus.NETWORK_ERROR -> CrimsonAlert
        else -> AmberUrgent
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${log.siteName} (#${log.runId})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = log.status.labelRo,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${formatTimestamp(log.startedAt)} • ${log.durationMs}ms • Scanate: ${log.itemsScanned} • Noi: ${log.newItemsFound} • Dup: ${log.duplicatesSkipped} • Scăderi: ${log.priceDropsFound}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (log.errorMessage.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = log.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = CrimsonAlert
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SiteEditorDialog(
    initial: MonitoredSiteEntity?,
    onSave: (MonitoredSiteEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val isBuiltIn = initial?.isBuiltIn ?: false
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: "https://") }
    var adapterType by remember { mutableStateOf(initial?.adapterType ?: SiteAdapterType.CUSTOM_RSS) }
    var currency by remember { mutableStateOf(initial?.currencyDefault ?: "EUR") }
    var country by remember { mutableStateOf(initial?.countryDefault ?: "EU") }
    var searchTemplate by remember { mutableStateOf(initial?.customSearchUrlTemplate.orEmpty()) }
    var itemSelector by remember { mutableStateOf(initial?.customItemSelector.orEmpty()) }
    var titleSelector by remember { mutableStateOf(initial?.customTitleSelector.orEmpty()) }
    var priceSelector by remember { mutableStateOf(initial?.customPriceSelector.orEmpty()) }
    var linkSelector by remember { mutableStateOf(initial?.customLinkSelector.orEmpty()) }
    var apiToken by remember { mutableStateOf(initial?.apiKeyOrToken.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Adaugă Site Personalizat" else "Configurare ${initial.name}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nume sursă") },
                    enabled = !isBuiltIn,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL (ex: https://exemplu.ro)") },
                    enabled = !isBuiltIn,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isBuiltIn) {
                    Text("Tip adaptor autonom:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            SiteAdapterType.CUSTOM_RSS,
                            SiteAdapterType.CUSTOM_HTML,
                            SiteAdapterType.CUSTOM_JSON
                        ).forEach { type ->
                            FilterChip(
                                selected = adapterType == type,
                                onClick = { adapterType = type },
                                label = { Text(type.displayName) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchTemplate,
                        onValueChange = { searchTemplate = it },
                        label = { Text("URL căutare/feed (folosește {query})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (adapterType != SiteAdapterType.CUSTOM_RSS) {
                        OutlinedTextField(
                            value = itemSelector,
                            onValueChange = { itemSelector = it },
                            label = {
                                Text(if (adapterType == SiteAdapterType.CUSTOM_JSON) "Cheie JSON listă" else "Selector CSS card")
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = titleSelector,
                            onValueChange = { titleSelector = it },
                            label = { Text("Selector / Cheie Titlu") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = priceSelector,
                            onValueChange = { priceSelector = it },
                            label = { Text("Selector / Cheie Preț") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = linkSelector,
                            onValueChange = { linkSelector = it },
                            label = { Text("Selector / Cheie Link") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currency,
                        onValueChange = { currency = it },
                        label = { Text("Monedă") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = country,
                        onValueChange = { country = it },
                        label = { Text("Țară") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = apiToken,
                    onValueChange = { apiToken = it },
                    label = {
                        Text(
                            if (initial?.adapterType == SiteAdapterType.EBAY) {
                                "eBay Browse OAuth Bearer Token (opțional)"
                            } else {
                                "Bearer Token / API Key (opțional)"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val entity = (initial ?: MonitoredSiteEntity(
                        id = "custom_${UUID.randomUUID().toString().take(8)}",
                        name = name.ifBlank { "Site Personalizat" },
                        baseUrl = baseUrl.trim(),
                        adapterType = adapterType,
                        isEnabled = true,
                        isBuiltIn = false
                    )).copy(
                        name = if (isBuiltIn) initial!!.name else name.trim().ifBlank { "Site Personalizat" },
                        baseUrl = if (isBuiltIn) initial!!.baseUrl else baseUrl.trim(),
                        adapterType = if (isBuiltIn) initial!!.adapterType else adapterType,
                        currencyDefault = currency.trim().uppercase().ifBlank { "EUR" },
                        countryDefault = country.trim().uppercase().ifBlank { "GLOBAL" },
                        customSearchUrlTemplate = searchTemplate.trim(),
                        customItemSelector = itemSelector.trim(),
                        customTitleSelector = titleSelector.trim(),
                        customPriceSelector = priceSelector.trim(),
                        customLinkSelector = linkSelector.trim(),
                        apiKeyOrToken = apiToken.trim()
                    )
                    onSave(entity)
                },
                modifier = Modifier.testTag("save_site_button")
            ) {
                Text("Salvează")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Anulează") }
        }
    )
}
