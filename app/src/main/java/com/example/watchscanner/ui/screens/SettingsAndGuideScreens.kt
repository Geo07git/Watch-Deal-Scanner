package com.example.watchscanner.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ThemeMode
import com.example.watchscanner.data.local.entity.ExchangeRateEntity
import com.example.watchscanner.data.preferences.ScannerSettings
import com.example.watchscanner.notification.NotificationHelper

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: ScannerSettings,
    exchangeRates: List<ExchangeRateEntity>,
    onBack: () -> Unit,
    onUpdateSettings: ((ScannerSettings) -> ScannerSettings) -> Unit,
    onTestTelegram: () -> Unit,
    onRefreshRates: () -> Unit,
    onExportBackup: (android.net.Uri) -> Unit,
    onRestoreBackup: (android.net.Uri) -> Unit
) {
    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(NotificationHelper(context).hasNotificationPermission())
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onRestoreBackup(uri)
    }

    var botToken by remember(settings.telegramBotToken) { mutableStateOf(settings.telegramBotToken) }
    var chatId by remember(settings.telegramChatId) { mutableStateOf(settings.telegramChatId) }
    var minScoreText by remember(settings.minNotificationScore) { mutableStateOf(settings.minNotificationScore.toString()) }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Setări & Backup") },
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
                .testTag("settings_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Notifications Permission Card
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Notificări Locale Android", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (hasNotifPermission) "Permisiunea de notificări este acordată." else "Permisiunea POST_NOTIFICATIONS nu este acordată încă.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Acordă Permisiune Notificări")
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = minScoreText,
                                onValueChange = { txt ->
                                    minScoreText = txt
                                    txt.toIntOrNull()?.let { score ->
                                        onUpdateSettings { it.copy(minNotificationScore = score) }
                                    }
                                },
                                label = { Text("Scor minim alertă (0-100)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // WorkManager & Foreground Service Scheduling
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Scanare Fundal (WorkManager & FGS)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        SettingSwitchRow(
                            title = "Scanare periodică în fundal",
                            checked = settings.backgroundScanEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(backgroundScanEnabled = v) } }
                        )
                        Text("Interval WorkManager (minim Android 15m):", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15, 30, 60, 180, 360).forEach { mins ->
                                FilterChip(
                                    selected = settings.scanIntervalMinutes == mins,
                                    onClick = { onUpdateSettings { it.copy(scanIntervalMinutes = mins) } },
                                    label = { Text(if (mins < 60) "${mins}m" else "${mins / 60}h") }
                                )
                            }
                        }
                        SettingSwitchRow(
                            title = "Doar pe Wi-Fi (economie trafic)",
                            checked = settings.wifiOnlyScan,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(wifiOnlyScan = v) } }
                        )
                        SettingSwitchRow(
                            title = "Solicită baterie suficientă",
                            checked = settings.requireBatteryNotLow,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(requireBatteryNotLow = v) } }
                        )
                        SettingSwitchRow(
                            title = "Foreground Service (scanare cu ecran închis)",
                            checked = settings.useForegroundServiceForManual,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(useForegroundServiceForManual = v) } }
                        )
                    }
                }
            }

            // Theme
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Aspect Interfață", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                    label = { Text(mode.name) }
                                )
                            }
                        }
                    }
                }
            }

            // Optional Telegram
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Notificări Telegram (Opțional, direct de pe telefon)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        SettingSwitchRow(
                            title = "Activează trimiterea pe Telegram",
                            checked = settings.telegramEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(telegramEnabled = v) } }
                        )
                        OutlinedTextField(
                            value = botToken,
                            onValueChange = {
                                botToken = it
                                onUpdateSettings { s -> s.copy(telegramBotToken = it) }
                            },
                            label = { Text("Telegram Bot Token") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = chatId,
                            onValueChange = {
                                chatId = it
                                onUpdateSettings { s -> s.copy(telegramChatId = it) }
                            },
                            label = { Text("Telegram Chat ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = onTestTelegram,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Trimite Mesaj Test Telegram")
                        }
                    }
                }
            }

            // Backup & Restore JSON (Zero-permission SAF)
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Export & Restaurare Bază de Date (JSON)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Salvează local toate ofertele, istoricul de preț, profilurile, site-urile personalizate și setările folosind Android Storage Access Framework.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { exportLauncher.launch("watch_deal_scanner_backup.json") },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("export_backup_button")
                            ) {
                                Icon(Icons.Default.Upload, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Exportă")
                            }
                            OutlinedButton(
                                onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("restore_backup_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Restaurează")
                            }
                        }
                    }
                }
            }

            // Exchange Rates
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Curs Valutar EUR (${exchangeRates.size} monede)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            IconButton(onClick = onRefreshRates, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Default.Refresh, contentDescription = "Actualizează curs EUR")
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            exchangeRates.take(10).forEach { rate ->
                                Text(
                                    text = "1€ = ${rate.rateToEur} ${rate.currencyCode}",
                                    style = MaterialTheme.typography.labelMedium,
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

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideScreen(onBack: () -> Unit) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Ghid & Limitări Android") },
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
                .testTag("guide_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GuideSectionCard(
                    title = "1. Arhitectură 100% Autonomă pe Dispozitiv",
                    body = "Watch Deal Scanner rulează integral pe telefonul tău Android. Baza de date (SQLite/Room), parsarea anunțurilor, conversia în EUR, detecția duplicatelor, calculul Opportunity Score și alertele se execută local, fără VPS, server extern sau servicii AI plătite."
                )
            }
            item {
                GuideSectionCard(
                    title = "2. Permisiuni și Configurare",
                    body = "• INTERNET & ACCESS_NETWORK_STATE: necesare pentru interogarea surselor și a cursurilor ECB/Frankfurter.\n• FOREGROUND_SERVICE_DATA_SYNC & WAKE_LOCK: mențin scanarea activă când ecranul este închis.\n• POST_NOTIFICATIONS (Android 13+): solicitată opțional pentru alertele locale.\n• Backup-ul folosește Storage Access Framework fără permisiuni largi de stocare."
                )
            }
            item {
                GuideSectionCard(
                    title = "3. Limitările Reale ale Scanării în Fundal pe Android",
                    body = "• WorkManager impune un interval minim de 15 minute pentru sarcini periodice.\n• Android Doze Mode și App Standby amână execuțiile când telefonul stă nemișcat cu ecranul stins.\n• Producătorii (Xiaomi MIUI, Samsung OneUI, Huawei, Oppo) pot opri procesele în fundal dacă nu setezi bateria aplicației pe «Neîngrădită / Unrestricted».\n• Scanarea manuală pornește un Foreground Service cu notificare persistentă și WakeLock limitat la 10 minute pentru a finaliza ciclul cu ecranul închis."
                )
            }
            item {
                GuideSectionCard(
                    title = "4. Politici Platforme, Anti-Bot și Alternative Autonome",
                    body = "• Aplicația respectă restricțiile platformelor și NU ocolește CAPTCHA sau protecții Cloudflare/DataDome.\n• Chrono24 și Catawiki aplică frecvent protecții anti-bot pe cererile automate directe; când sunt blocate, starea lor apare ca «Blocat Anti-Bot» fără a inventa anunțuri și fără a opri celelalte site-uri.\n• Pentru eBay, poți folosi atât fluxul RSS/HTML public, cât și un token oficial eBay Browse OAuth.\n• Pentru orice altă sursă compatibilă, folosește «+ Adaugă Site Personalizat» în format RSS/Atom, JSON API sau HTML CSS Selectors."
                )
            }
            item {
                GuideSectionCard(
                    title = "5. Fără Cumpărare Automată",
                    body = "Aplicația este exclusiv un instrument de monitorizare și analiză. Deschiderea anunțurilor se face manual în browserul dispozitivului."
                )
            }
        }
    }
}

@Composable
private fun GuideSectionCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
