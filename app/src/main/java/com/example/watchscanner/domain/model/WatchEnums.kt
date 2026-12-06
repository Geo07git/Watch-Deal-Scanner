package com.example.watchscanner.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class WatchCondition(val labelRo: String) {
    NEW("Nou"),
    USED("Second-hand"),
    VINTAGE("Vintage"),
    DEFECTIVE("Defect / Piese"),
    UNKNOWN("Necunoscut")
}

@Serializable
enum class SaleType(val labelRo: String) {
    FIXED_PRICE("Preț fix"),
    AUCTION("Licitație"),
    BOTH("Licitație + Cumpără acum")
}

@Serializable
enum class SiteAdapterType(val displayName: String) {
    EBAY("eBay"),
    CHRONO24("Chrono24"),
    CATAWIKI("Catawiki"),
    WATCHFINDER("Watchfinder"),
    AUKRO("Aukro"),
    YAHOO_JAPAN("Yahoo! Auctions JP"),
    RICARDO("Ricardo"),
    CUSTOM_RSS("RSS / Atom Personalizat"),
    CUSTOM_HTML("HTML Selector Personalizat"),
    CUSTOM_JSON("JSON API Personalizat")
}

@Serializable
enum class ScanStatus(val labelRo: String) {
    IDLE("În așteptare"),
    SCANNING("Scanează..."),
    OK("Activ / OK"),
    PARTIAL("Parțial"),
    BLOCKED_ANTI_BOT("Blocat Anti-Bot / CAPTCHA"),
    AUTH_REQUIRED("Necesită Token / API Key"),
    RATE_LIMITED("Limită de rată (Cooldown)"),
    NETWORK_ERROR("Eroare rețea"),
    PARSE_ERROR("Eroare parsare structură")
}

@Serializable
enum class NotificationType(val labelRo: String) {
    NEW_DEAL("Ofertă nouă"),
    PRICE_DROP("Scădere preț"),
    ENDING_SOON("Licitație pe final"),
    SCANNER_ALERT("Alertă scaner")
}

@Serializable
enum class DealSortOption(val labelRo: String) {
    OPPORTUNITY_DESC("Opportunity Score ↓"),
    PRICE_EUR_ASC("Preț EUR ↑"),
    PRICE_EUR_DESC("Preț EUR ↓"),
    NEWEST_DESC("Cele mai noi"),
    ENDING_SOON_ASC("Licitații pe final ↑")
}
