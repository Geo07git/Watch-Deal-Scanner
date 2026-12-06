package com.example.watchscanner.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.data.scanner.ScanProgressState
import com.example.watchscanner.domain.filter.DealFilterCriteria
import com.example.watchscanner.domain.model.DealSortOption
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.WatchCondition
import com.example.watchscanner.ui.components.EmptyStateBanner
import com.example.watchscanner.ui.components.LiveScanBanner
import com.example.watchscanner.ui.components.WatchDealCard

@Composable
fun DealsScreen(
    deals: List<WatchListingEntity>,
    filter: DealFilterCriteria,
    sites: List<MonitoredSiteEntity>,
    scanProgress: ScanProgressState,
    onUpdateFilter: ((DealFilterCriteria) -> DealFilterCriteria) -> Unit,
    onResetFilter: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onToggleFavorite: (WatchListingEntity) -> Unit,
    onOpenSites: () -> Unit,
    onTriggerScan: () -> Unit = {},
    onStopScan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showFilterDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Search & Filter Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = filter.searchQuery,
                onValueChange = { q -> onUpdateFilter { it.copy(searchQuery = q) } },
                modifier = Modifier
                    .weight(1f)
                    .testTag("deals_search_input"),
                placeholder = { Text("Marcă, model, referință...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (filter.searchQuery.isNotBlank()) {
                        IconButton(onClick = { onUpdateFilter { it.copy(searchQuery = "") } }) {
                            Icon(Icons.Default.Clear, contentDescription = "Șterge căutarea")
                        }
                    }
                },
                singleLine = true
            )

            IconButton(
                onClick = { showFilterDialog = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("deals_open_filters_button")
            ) {
                Icon(
                    imageVector = Icons.Default.FilterList,
                    contentDescription = "Filtre avansate",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Box {
                IconButton(
                    onClick = { showSortMenu = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("deals_sort_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sortare"
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    DealSortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.labelRo) },
                            onClick = {
                                onUpdateFilter { it.copy(sortOption = option) }
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
        }

        // Quick Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = filter.minOpportunityScore >= 70,
                onClick = {
                    onUpdateFilter {
                        it.copy(minOpportunityScore = if (it.minOpportunityScore >= 70) 0 else 70)
                    }
                },
                label = { Text("Scor ≥70") }
            )
            FilterChip(
                selected = filter.endingSoonOnly,
                onClick = { onUpdateFilter { it.copy(endingSoonOnly = !it.endingSoonOnly) } },
                label = { Text("Pe final") }
            )
            FilterChip(
                selected = SaleType.AUCTION in filter.saleTypes,
                onClick = {
                    onUpdateFilter {
                        val next = if (SaleType.AUCTION in it.saleTypes) {
                            it.saleTypes - SaleType.AUCTION
                        } else {
                            it.saleTypes + SaleType.AUCTION
                        }
                        it.copy(saleTypes = next)
                    }
                },
                label = { Text("Licitații") }
            )
            FilterChip(
                selected = WatchCondition.VINTAGE in filter.conditions || WatchCondition.DEFECTIVE in filter.conditions,
                onClick = {
                    onUpdateFilter {
                        val hasSpecial = WatchCondition.VINTAGE in it.conditions || WatchCondition.DEFECTIVE in it.conditions
                        it.copy(
                            conditions = if (hasSpecial) emptySet()
                            else setOf(WatchCondition.VINTAGE, WatchCondition.DEFECTIVE)
                        )
                    }
                },
                label = { Text("Vintage / Defecte") }
            )
            FilterChip(
                selected = !filter.hideDuplicates,
                onClick = { onUpdateFilter { it.copy(hideDuplicates = !it.hideDuplicates) } },
                label = { Text(if (filter.hideDuplicates) "Ascunde duplicate" else "Include duplicate") }
            )
            if (filter.minOpportunityScore in 1..69) {
                FilterChip(
                    selected = true,
                    onClick = { onUpdateFilter { it.copy(minOpportunityScore = 0) } },
                    label = { Text("Scor ≥${filter.minOpportunityScore} ✕") }
                )
            }
            if (filter != DealFilterCriteria()) {
                FilterChip(
                    selected = false,
                    onClick = onResetFilter,
                    label = { Text("Resetează") }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${deals.size} rezultate • ${filter.sortOption.labelRo}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val activeTag = listOfNotNull(
                filter.brand.takeIf { it.isNotBlank() }?.let { "Marcă: $it" },
                filter.model.takeIf { it.isNotBlank() }?.let { "Model: $it" },
                filter.reference.takeIf { it.isNotBlank() }?.let { "Ref: $it" },
                filter.minOpportunityScore.takeIf { it > 0 }?.let { "Scor ≥$it" }
            ).joinToString(" • ")
            if (activeTag.isNotBlank()) {
                Text(
                    text = activeTag,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        LiveScanBanner(
            scanProgress = scanProgress,
            onOpenSitesStatus = onOpenSites,
            onStopScan = onStopScan,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("deals_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (deals.isEmpty()) {
                val hasActiveFilters = filter != DealFilterCriteria()
                val okSites = sites.count { it.isEnabled && it.lastStatus == com.example.watchscanner.domain.model.ScanStatus.OK }
                val blockedSites = sites.count { it.isEnabled && it.lastStatus == com.example.watchscanner.domain.model.ScanStatus.BLOCKED_ANTI_BOT }
                val errorSites = sites.count { it.isEnabled && it.lastStatus == com.example.watchscanner.domain.model.ScanStatus.NETWORK_ERROR }
                val statusHint = if (sites.any { it.lastScanAt != null }) {
                    " Stare site-uri: $okSites OK, $blockedSites blocate anti-bot, $errorSites erori/timeout."
                } else {
                    ""
                }
                item(key = "deals_empty") {
                    EmptyStateBanner(
                        icon = Icons.Default.Watch,
                        title = if (scanProgress.isScanning) {
                            "Scanare în curs..."
                        } else if (hasActiveFilters) {
                            "Nicio ofertă nu corespunde filtrelor"
                        } else {
                            "Nicio ofertă indexată încă"
                        },
                        subtitle = if (scanProgress.isScanning) {
                            "Căutăm în timp real pe sursele active (${scanProgress.completedSites}/${scanProgress.totalSites}). Ofertele potrivite apar automat aici."
                        } else if (hasActiveFilters) {
                            "Ajustează sau resetează filtrele curente ori verifică starea site-urilor.$statusHint"
                        } else {
                            "Pornește o scanare pentru a căuta anunțuri reale pe platformele configurate.$statusHint"
                        },
                        actionLabel = when {
                            scanProgress.isScanning -> null
                            hasActiveFilters -> "Resetează Filtrele"
                            else -> "Scanează Acum"
                        },
                        onAction = when {
                            scanProgress.isScanning -> null
                            hasActiveFilters -> onResetFilter
                            else -> onTriggerScan
                        }
                    )
                }
            } else {
                items(deals, key = { it.id }) { deal ->
                    WatchDealCard(
                        listing = deal,
                        onClick = { onOpenDetail(deal.id) },
                        onToggleFavorite = { onToggleFavorite(deal) }
                    )
                }
            }
        }
    }

    if (showFilterDialog) {
        AdvancedFilterDialog(
            initial = filter,
            sites = sites,
            onApply = { updated ->
                onUpdateFilter { updated }
                showFilterDialog = false
            },
            onDismiss = { showFilterDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedFilterDialog(
    initial: DealFilterCriteria,
    sites: List<MonitoredSiteEntity>,
    onApply: (DealFilterCriteria) -> Unit,
    onDismiss: () -> Unit
) {
    var brand by remember { mutableStateOf(initial.brand) }
    var model by remember { mutableStateOf(initial.model) }
    var reference by remember { mutableStateOf(initial.reference) }
    var minEur by remember { mutableStateOf(initial.minPriceEur?.toString().orEmpty()) }
    var maxEur by remember { mutableStateOf(initial.maxPriceEur?.toString().orEmpty()) }
    var country by remember { mutableStateOf(initial.country) }
    var currency by remember { mutableStateOf(initial.currency) }
    var selectedSourceId by remember { mutableStateOf(initial.sourceId) }
    var conditions by remember { mutableStateOf(initial.conditions) }
    var saleTypes by remember { mutableStateOf(initial.saleTypes) }
    var minScore by remember { mutableStateOf(initial.minOpportunityScore.toString()) }
    var hideDups by remember { mutableStateOf(initial.hideDuplicates) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filtre Configurabile") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("Marcă (ex: Omega, Seiko)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model (ex: Speedmaster, Black Bay)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("Referință (ex: SPB143, 16710)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minEur,
                        onValueChange = { minEur = it },
                        label = { Text("Min EUR") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxEur,
                        onValueChange = { maxEur = it },
                        label = { Text("Max EUR") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = country,
                        onValueChange = { country = it },
                        label = { Text("Țară (ex: JP, CH, CZ)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = currency,
                        onValueChange = { currency = it },
                        label = { Text("Monedă (ex: CHF, JPY)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = minScore,
                    onValueChange = { minScore = it },
                    label = { Text("Opportunity Score minim (0-100)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Stare ceas:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WatchCondition.entries.forEach { cond ->
                        FilterChip(
                            selected = cond in conditions,
                            onClick = {
                                conditions = if (cond in conditions) conditions - cond else conditions + cond
                            },
                            label = { Text(cond.labelRo) }
                        )
                    }
                }

                Text("Tip vânzare:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SaleType.entries.forEach { st ->
                        FilterChip(
                            selected = st in saleTypes,
                            onClick = {
                                saleTypes = if (st in saleTypes) saleTypes - st else saleTypes + st
                            },
                            label = { Text(st.labelRo) }
                        )
                    }
                }

                Text("Sursă:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedSourceId.isBlank(),
                        onClick = { selectedSourceId = "" },
                        label = { Text("Toate") }
                    )
                    sites.forEach { site ->
                        FilterChip(
                            selected = selectedSourceId == site.id,
                            onClick = {
                                selectedSourceId = if (selectedSourceId == site.id) "" else site.id
                            },
                            label = { Text(site.name) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ascunde anunțuri duplicate", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = hideDups, onCheckedChange = { hideDups = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(
                        initial.copy(
                            brand = brand.trim(),
                            model = model.trim(),
                            reference = reference.trim(),
                            minPriceEur = minEur.toDoubleOrNull(),
                            maxPriceEur = maxEur.toDoubleOrNull(),
                            country = country.trim(),
                            currency = currency.trim(),
                            sourceId = selectedSourceId,
                            conditions = conditions,
                            saleTypes = saleTypes,
                            minOpportunityScore = minScore.toIntOrNull()?.coerceIn(0, 100) ?: 0,
                            hideDuplicates = hideDups
                        )
                    )
                },
                modifier = Modifier.testTag("apply_filters_confirm")
            ) {
                Text("Aplică")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onApply(DealFilterCriteria()) }) {
                    Text("Reset")
                }
                Spacer(Modifier.width(4.dp))
                OutlinedButton(onClick = onDismiss) {
                    Text("Anulează")
                }
            }
        }
    )
}
