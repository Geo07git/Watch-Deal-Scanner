package com.example.watchscanner.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Watch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.watchscanner.data.local.dao.BrandSummary
import com.example.watchscanner.data.local.entity.SearchProfileEntity
import com.example.watchscanner.data.scanner.ScanProgressState
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.WatchCondition
import com.example.watchscanner.ui.components.EmptyStateBanner
import com.example.watchscanner.ui.components.LiveScanBanner
import com.example.watchscanner.ui.components.OpportunityScoreBadge
import com.example.watchscanner.ui.components.formatPrice

@Composable
fun ProfilesAndBrandsScreen(
    profiles: List<SearchProfileEntity>,
    brandSummaries: List<BrandSummary>,
    scanProgress: ScanProgressState,
    onUpsertProfile: (SearchProfileEntity) -> Unit,
    onDeleteProfile: (SearchProfileEntity) -> Unit,
    onActivateOnlyAndScan: (SearchProfileEntity) -> Unit,
    onRunProfileFilter: (SearchProfileEntity) -> Unit,
    onSelectBrand: (String) -> Unit,
    onOpenSites: () -> Unit,
    onStopScan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingProfile by remember { mutableStateOf<SearchProfileEntity?>(null) }
    var showProfileDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingProfile = null
                        showProfileDialog = true
                    },
                    modifier = Modifier.testTag("add_profile_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Adaugă profil de căutare")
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
                    Text("Profiluri (${profiles.size})")
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Mărci (${brandSummaries.size})")
                }
            }

            LiveScanBanner(
                scanProgress = scanProgress,
                onOpenSitesStatus = onOpenSites,
                onStopScan = onStopScan,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("profiles_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (profiles.isEmpty()) {
                        item(key = "profiles_empty") {
                            EmptyStateBanner(
                                icon = Icons.Default.ManageSearch,
                                title = "Niciun profil configurat",
                                subtitle = "Adaugă un profil de căutare pentru ca scanerul să monitorizeze mărcile și referințele dorite.",
                                actionLabel = "Creează Profil",
                                onAction = { showProfileDialog = true }
                            )
                        }
                    } else {
                        items(profiles, key = { it.id }) { profile ->
                            ProfileCard(
                                profile = profile,
                                onToggleActive = { onUpsertProfile(profile.copy(isActive = !profile.isActive)) },
                                onEdit = {
                                    editingProfile = profile
                                    showProfileDialog = true
                                },
                                onDuplicateAsTemplate = {
                                    editingProfile = profile.copy(
                                        id = 0L,
                                        name = "",
                                        query = ""
                                    )
                                    showProfileDialog = true
                                },
                                onDelete = { onDeleteProfile(profile) },
                                onActivateOnlyAndScan = { onActivateOnlyAndScan(profile) },
                                onApplyFilter = { onRunProfileFilter(profile) }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("brands_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (brandSummaries.isEmpty()) {
                        item(key = "brands_empty") {
                            EmptyStateBanner(
                                icon = Icons.Default.Watch,
                                title = "Nicio marcă indexată încă",
                                subtitle = "După prima scanare, aplicația grupează automat toate mărcile cu preț minim, medie EUR și Opportunity Score."
                            )
                        }
                    } else {
                        items(brandSummaries, key = { it.normalizedBrand }) { brand ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectBrand(brand.normalizedBrand) },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = brand.normalizedBrand,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "${brand.count} anunțuri • Min: ${formatPrice(brand.minPriceEur, "EUR")} • Medie: ${formatPrice(brand.avgPriceEur, "EUR")}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OpportunityScoreBadge(score = brand.maxOpportunityScore)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProfileDialog) {
        ProfileEditorDialog(
            initial = editingProfile,
            onSave = { saved ->
                onUpsertProfile(saved)
                showProfileDialog = false
            },
            onDismiss = { showProfileDialog = false }
        )
    }
}

@Composable
private fun ProfileCard(
    profile: SearchProfileEntity,
    onToggleActive: () -> Unit,
    onEdit: () -> Unit,
    onDuplicateAsTemplate: () -> Unit,
    onDelete: () -> Unit,
    onActivateOnlyAndScan: () -> Unit,
    onApplyFilter: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onApplyFilter),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Query: «${profile.query}» • Scor minim: ${profile.minOpportunityScore}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Switch(checked = profile.isActive, onCheckedChange = { onToggleActive() })
            }

            Spacer(Modifier.height(6.dp))
            val details = buildList {
                if (profile.brandFilter.isNotBlank()) add("Marcă: ${profile.brandFilter}")
                if (profile.referenceFilter.isNotBlank()) add("Ref: ${profile.referenceFilter}")
                if (profile.maxPriceEur != null) add("Max: ${profile.maxPriceEur} €")
                if (profile.onlyEndingSoonMinutes != null) add("Final < ${profile.onlyEndingSoonMinutes}m")
                if (profile.notifyLocal) add("Alertă Android")
                if (profile.notifyTelegram) add("Alertă Telegram")
            }.joinToString(" • ")

            if (details.isNotBlank()) {
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onActivateOnlyAndScan,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Scanează doar acesta")
                }
                Row {
                    IconButton(onClick = onDuplicateAsTemplate, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Folosește ca șablon")
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Edit, contentDescription = "Editează profil")
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Delete, contentDescription = "Șterge profil")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorDialog(
    initial: SearchProfileEntity?,
    onSave: (SearchProfileEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var query by remember { mutableStateOf(initial?.query.orEmpty()) }
    var brand by remember { mutableStateOf(initial?.brandFilter.orEmpty()) }
    var model by remember { mutableStateOf(initial?.modelFilter.orEmpty()) }
    var ref by remember { mutableStateOf(initial?.referenceFilter.orEmpty()) }
    var minEur by remember { mutableStateOf(initial?.minPriceEur?.toString().orEmpty()) }
    var maxEur by remember { mutableStateOf(initial?.maxPriceEur?.toString().orEmpty()) }
    var minScore by remember { mutableStateOf((initial?.minOpportunityScore ?: 0).toString()) }
    var notifyLocal by remember { mutableStateOf(initial?.notifyLocal ?: true) }
    var notifyTelegram by remember { mutableStateOf(initial?.notifyTelegram ?: false) }

    val initConds = remember(initial) {
        initial?.conditionsCsv?.split(",")
            ?.mapNotNull { runCatching { WatchCondition.valueOf(it.trim()) }.getOrNull() }
            ?.toSet() ?: emptySet()
    }
    var conditions by remember { mutableStateOf(initConds) }

    val initSales = remember(initial) {
        initial?.saleTypesCsv?.split(",")
            ?.mapNotNull { runCatching { SaleType.valueOf(it.trim()) }.getOrNull() }
            ?.toSet() ?: emptySet()
    }
    var saleTypes by remember { mutableStateOf(initSales) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Profil Nou de Căutare" else "Editează Profil") },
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
                    label = { Text("Nume profil (ex: G-Shock)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Termen căutare pe site-uri") },
                    placeholder = { Text("ex: g-shock, seiko skx, omega") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("Filtru Marcă (opțional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Filtru Model (opțional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ref,
                    onValueChange = { ref = it },
                    label = { Text("Filtru Referință (opțional)") },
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
                OutlinedTextField(
                    value = minScore,
                    onValueChange = { minScore = it },
                    label = { Text("Opportunity Score minim (0 = toate)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Stare:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WatchCondition.entries.forEach { c ->
                        FilterChip(
                            selected = c in conditions,
                            onClick = { conditions = if (c in conditions) conditions - c else conditions + c },
                            label = { Text(c.labelRo) }
                        )
                    }
                }
                Text("Tip vânzare:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SaleType.entries.forEach { st ->
                        FilterChip(
                            selected = st in saleTypes,
                            onClick = { saleTypes = if (st in saleTypes) saleTypes - st else saleTypes + st },
                            label = { Text(st.labelRo) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notificări Android locale")
                    Switch(checked = notifyLocal, onCheckedChange = { notifyLocal = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Trimite și pe Telegram")
                    Switch(checked = notifyTelegram, onCheckedChange = { notifyTelegram = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolvedQuery = query.trim()
                        .ifBlank { name.trim() }
                        .ifBlank { brand.trim() }
                        .ifBlank { model.trim() }
                        .ifBlank { "watch" }
                    val safeName = name.trim().ifBlank { resolvedQuery }
                    onSave(
                        SearchProfileEntity(
                            id = initial?.id ?: 0L,
                            name = safeName,
                            query = resolvedQuery,
                            brandFilter = brand.trim(),
                            modelFilter = model.trim(),
                            referenceFilter = ref.trim(),
                            minPriceEur = minEur.toDoubleOrNull(),
                            maxPriceEur = maxEur.toDoubleOrNull(),
                            conditionsCsv = conditions.joinToString(",") { it.name },
                            saleTypesCsv = saleTypes.joinToString(",") { it.name },
                            minOpportunityScore = minScore.toIntOrNull()?.coerceIn(0, 100) ?: 0,
                            onlyEndingSoonMinutes = initial?.onlyEndingSoonMinutes,
                            notifyLocal = notifyLocal,
                            notifyTelegram = notifyTelegram,
                            isActive = initial?.isActive ?: true
                        )
                    )
                },
                modifier = Modifier.testTag("save_profile_button")
            ) {
                Text("Salvează")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Anulează") }
        }
    )
}
