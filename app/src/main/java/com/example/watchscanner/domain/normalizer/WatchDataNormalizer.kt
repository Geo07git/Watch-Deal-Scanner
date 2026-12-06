package com.example.watchscanner.domain.normalizer

import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.WatchCondition
import java.util.Locale
import java.util.regex.Pattern

data class RawWatchListing(
    val sourceId: String,
    val sourceName: String,
    val externalId: String,
    val title: String,
    val priceText: String = "",
    val explicitPrice: Double? = null,
    val explicitCurrency: String? = null,
    val conditionHint: String = "",
    val saleType: SaleType = SaleType.FIXED_PRICE,
    val country: String = "",
    val sellerName: String = "",
    val url: String,
    val imageUrl: String = "",
    val auctionEndTimeMillis: Long? = null,
    val relativeTimeText: String = "",
    val bidsCount: Int = 0
)

data class ParsedPrice(
    val amount: Double,
    val currencyCode: String
)

object WatchDataNormalizer {

    private val brandAliases: List<Pair<String, List<String>>> = listOf(
        "Rolex" to listOf("rolex"),
        "Omega" to listOf("omega"),
        "Patek Philippe" to listOf("patek philippe", "patek"),
        "Audemars Piguet" to listOf("audemars piguet", "audemars"),
        "Vacheron Constantin" to listOf("vacheron constantin", "vacheron"),
        "Tudor" to listOf("tudor"),
        "Grand Seiko" to listOf("grand seiko", "グランドセイコー"),
        "Seiko" to listOf("seiko", "セイコー"),
        "TAG Heuer" to listOf("tag heuer", "tag-heuer", "heuer"),
        "Breitling" to listOf("breitling"),
        "IWC" to listOf("iwc", "schaffhausen"),
        "Jaeger-LeCoultre" to listOf("jaeger-lecoultre", "jaeger lecoultre", "jlc"),
        "Cartier" to listOf("cartier"),
        "Panerai" to listOf("panerai"),
        "Longines" to listOf("longines"),
        "Tissot" to listOf("tissot"),
        "Hamilton" to listOf("hamilton"),
        "Oris" to listOf("oris"),
        "Sinn" to listOf("sinn"),
        "NOMOS" to listOf("nomos"),
        "Zenith" to listOf("zenith"),
        "Hublot" to listOf("hublot"),
        "Blancpain" to listOf("blancpain"),
        "Breguet" to listOf("breguet"),
        "Girard-Perregaux" to listOf("girard-perregaux", "girard perregaux"),
        "Maurice Lacroix" to listOf("maurice lacroix"),
        "Rado" to listOf("rado"),
        "Certina" to listOf("certina"),
        "Mido" to listOf("mido"),
        "Citizen" to listOf("citizen", "シチズン"),
        "Orient" to listOf("orient", "オリエント"),
        "Casio" to listOf("casio", "g-shock", "gshock", "edifice", "カシオ"),
        "Bulova" to listOf("bulova"),
        "Frederique Constant" to listOf("frederique constant"),
        "Universal Genève" to listOf("universal geneve", "universal genève"),
        "Junghans" to listOf("junghans"),
        "Glashütte Original" to listOf("glashutte original", "glashütte original"),
        "Chopard" to listOf("chopard"),
        "Piaget" to listOf("piaget"),
        "Bulgari" to listOf("bulgari", "bvlgari"),
        "Bell & Ross" to listOf("bell & ross", "bell and ross"),
        "Montblanc" to listOf("montblanc"),
        "A. Lange & Söhne" to listOf("lange & sohne", "lange & söhne"),
        "Baume & Mercier" to listOf("baume & mercier", "baume et mercier"),
        "Timex" to listOf("timex"),
        "Swatch" to listOf("swatch"),
        "Poljot" to listOf("poljot", "strela", "okean"),
        "Vostok" to listOf("vostok", "komandirskie", "amphibia"),
        "Prim" to listOf("prim")
    )

    private val modelKeywords: List<String> = listOf(
        "Submariner", "Datejust", "Daytona", "GMT-Master", "Explorer", "Oyster Perpetual",
        "Day-Date", "Yacht-Master", "Milgauss", "Air-King", "Sea-Dweller",
        "Speedmaster", "Seamaster", "Aqua Terra", "Constellation", "De Ville", "Railmaster",
        "Black Bay", "Pelagos", "Royal", "Ranger",
        "Royal Oak", "Nautilus", "Aquanaut", "Calatrava",
        "Tank", "Santos", "Ballon Bleu", "Panthere",
        "Carrera", "Monaco", "Aquaracer", "Autavia",
        "Navitimer", "Chronomat", "Superocean", "Avenger",
        "Portugieser", "Pilot", "Ingenieur", "Portofino",
        "Reverso", "Master Control", "Polaris",
        "Luminor", "Radiomir", "Submersible",
        "El Primero", "Defy",
        "Prospex", "Presage", "Alpinist", "Astron", "SKX", "Turtle", "Samurai", "Willard",
        "Snowflake", "Spring Drive", "Heritage",
        "PRX", "Le Locle", "Seastar", "Visodate",
        "Khaki Field", "Khaki Navy", "Ventura", "Intra-Matic",
        "Aquis", "Big Crown", "Divers Sixty-Five",
        "HydroConquest", "Conquest", "Spirit", "DolceVita",
        "Bambino", "Kamasu", "Mako",
        "G-Shock", "CasiOak", "Oceanus",
        "Max Bill", "Tangente", "Metro"
    )

    // Reference patterns: Omega 311.30.42.30.01.005, Rolex 116610LN, Seiko SPB143J1, IWC IW371605, etc.
    private val refPatterns: List<Pattern> = listOf(
        Pattern.compile("""\b(?:ref\.?|reference|mod\.?)\s*[:#]?\s*([A-Z0-9][A-Z0-9.\-/]{3,19})\b""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""\b(\d{3}\.\d{2}\.\d{2}\.\d{2}\.\d{2}\.\d{3})\b"""),
        Pattern.compile("""\b([A-Z]{1,4}-[A-Z0-9]{2,6}(?:-[A-Z0-9]{1,5})?)\b""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""\b(\d{4,6}[A-Z]{1,4})\b"""),
        Pattern.compile("""\b([A-Z]{2,4}\d{3,5}[A-Z0-9\-]{0,5})\b"""),
        Pattern.compile("""\b(\d{4}-\d{4})\b"""),
        Pattern.compile("""\b([1-9]\d{4,5})\b""")
    )

    fun extractBrand(title: String): String {
        val lower = title.lowercase(Locale.ROOT)
        for ((canonical, aliases) in brandAliases) {
            for (alias in aliases) {
                if (alias.any { it.code > 127 }) {
                    if (lower.contains(alias)) return canonical
                } else {
                    val regex = Regex("""\b${Regex.escape(alias)}\b""")
                    if (regex.containsMatchIn(lower)) return canonical
                }
            }
        }
        return "Alte mărci"
    }

    fun extractModel(title: String, brand: String): String {
        val lower = title.lowercase(Locale.ROOT)
        for (model in modelKeywords) {
            if (lower.contains(model.lowercase(Locale.ROOT))) {
                return model
            }
        }
        // Fallback: take 2 meaningful words after brand
        val cleaned = title
            .replace(brand, "", ignoreCase = true)
            .replace(Regex("""[^\p{L}\p{N}\s\-]"""), " ")
            .trim()
        val tokens = cleaned.split(Regex("""\s+"""))
            .filter { it.length > 2 && !it.all(Char::isDigit) }
            .take(3)
        return tokens.joinToString(" ").ifBlank { "Model nespecificat" }
    }

    fun extractReference(title: String): String {
        for (pattern in refPatterns) {
            val matcher = pattern.matcher(title)
            while (matcher.find()) {
                val candidate = matcher.group(1)?.trim()?.uppercase(Locale.ROOT) ?: continue
                // Watch references must contain at least one digit (avoids "G-SHOCK", "PRE-OWNED")
                if (!candidate.any(Char::isDigit)) continue
                // Exclude obvious years 1920..2030 when standalone 4-5 digits
                val yearVal = candidate.toIntOrNull()
                if (yearVal != null && yearVal in 1920..2030) continue
                // Exclude common movement jewel/water resistance numbers
                if (candidate in setOf("100M", "200M", "300M", "50M", "30M", "10ATM", "20ATM", "21J", "17J")) continue
                if (candidate.length >= 4) return candidate
            }
        }
        return ""
    }

    fun detectCondition(title: String, hint: String = ""): WatchCondition {
        val combined = "$title $hint".lowercase(Locale.ROOT)

        val defectiveTokens = listOf(
            "defect", "defekt", "broken", "for parts", "parts only", "spares", "repair",
            "not working", "non working", "nefunkční", "poškozen", "na díly", "pour pièces",
            "défectueux", "bastler", "reparieren", "piese", "nu funcționează",
            "ジャンク", "不動", "訳あり", "故障"
        )
        if (defectiveTokens.any { combined.contains(it) }) return WatchCondition.DEFECTIVE

        val vintageTokens = listOf(
            "vintage", "antique", "retro", "195", "196", "197", "198",
            "starožitn", "alt", "sammler", "ancien", "época", "アンティーク", "ヴィンテージ"
        )
        if (vintageTokens.any { combined.contains(it) }) return WatchCondition.VINTAGE

        val newTokens = listOf(
            "brand new", "bnib", "unworn", "new with tags", "new in box", "sealed",
            "nové", "neu ", "neuf", "nou ", "nepurtat", "sigilat", "新品", "未使用"
        )
        if (newTokens.any { combined.contains(it) }) return WatchCondition.NEW

        val usedTokens = listOf(
            "pre-owned", "preowned", "used", "second hand", "second-hand", "worn",
            "použit", "gebraucht", "occasion", "second hand", "中古", "美品"
        )
        if (usedTokens.any { combined.contains(it) }) return WatchCondition.USED

        return WatchCondition.UNKNOWN
    }

    fun parsePrice(rawText: String, defaultCurrency: String = "EUR"): ParsedPrice? {
        if (rawText.isBlank()) return null
        val cleaned = rawText.replace('\u00A0', ' ').replace("'", "").replace("’", "").trim()

        val currency = detectCurrency(cleaned, defaultCurrency)

        // Extract first number group with optional thousand separators and decimal
        val numMatch = Regex("""(\d{1,3}(?:[.,\s]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)""")
            .find(cleaned) ?: return null
        var token = numMatch.groupValues[1].replace(" ", "")

        // Distinguish decimal vs thousands separator
        val lastDot = token.lastIndexOf('.')
        val lastComma = token.lastIndexOf(',')
        token = when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastComma > lastDot) {
                    // European: 1.250,50 -> 1250.50
                    token.replace(".", "").replace(",", ".")
                } else {
                    // US: 1,250.50 -> 1250.50
                    token.replace(",", "")
                }
            }
            lastComma >= 0 -> {
                val decimals = token.length - lastComma - 1
                if (decimals in 1..2) token.replace(",", ".") else token.replace(",", "")
            }
            lastDot >= 0 -> {
                val decimals = token.length - lastDot - 1
                if (decimals == 3 && token.length > 4) token.replace(".", "") else token
            }
            else -> token
        }

        val amount = token.toDoubleOrNull() ?: return null
        if (amount <= 0.0) return null
        return ParsedPrice(amount = amount, currencyCode = currency)
    }

    fun detectCurrency(text: String, fallback: String = "EUR"): String {
        val upper = text.uppercase(Locale.ROOT)
        return when {
            upper.contains("CHF") || upper.contains("FR.") -> "CHF"
            upper.contains("CZK") || text.contains("Kč", ignoreCase = true) -> "CZK"
            upper.contains("JPY") || text.contains("¥") || text.contains("￥") || text.contains("円") -> "JPY"
            upper.contains("GBP") || text.contains("£") -> "GBP"
            upper.contains("USD") || text.contains("US $") || text.contains("$") -> "USD"
            upper.contains("EUR") || text.contains("€") -> "EUR"
            upper.contains("PLN") || text.contains("zł", ignoreCase = true) -> "PLN"
            upper.contains("SEK") -> "SEK"
            upper.contains("CAD") -> "CAD"
            upper.contains("AUD") -> "AUD"
            else -> fallback.uppercase(Locale.ROOT).ifBlank { "EUR" }
        }
    }

    fun parseRelativeTimeToEndMillis(text: String, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (text.isBlank()) return null
        val lower = text.lowercase(Locale.ROOT)
        var totalMinutes = 0L

        Regex("""(\d+)\s*(?:d|day|days|zi|zile|den|dní|tag|tage|jour|jours|日)""").find(lower)?.let {
            totalMinutes += (it.groupValues[1].toLongOrNull() ?: 0L) * 24L * 60L
        }
        Regex("""(\d+)\s*(?:h|hr|hrs|hour|hours|oră|ore|hod|std|stunde|stunden|heure|heures|時間)""").find(lower)?.let {
            totalMinutes += (it.groupValues[1].toLongOrNull() ?: 0L) * 60L
        }
        Regex("""(\d+)\s*(?:m|min|mins|minute|minutes|minut|minuten|分)""").find(lower)?.let {
            totalMinutes += (it.groupValues[1].toLongOrNull() ?: 0L)
        }

        return if (totalMinutes > 0L) nowMillis + totalMinutes * 60_000L else null
    }
}
