package com.example.watchscanner.domain.filter

import com.example.watchscanner.data.local.entity.SearchProfileEntity
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.domain.model.DealSortOption
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.WatchCondition
import java.util.Locale

data class DealFilterCriteria(
    val searchQuery: String = "",
    val brand: String = "",
    val model: String = "",
    val reference: String = "",
    val minPriceEur: Double? = null,
    val maxPriceEur: Double? = null,
    val conditions: Set<WatchCondition> = emptySet(),
    val saleTypes: Set<SaleType> = emptySet(),
    val country: String = "",
    val currency: String = "",
    val sourceId: String = "",
    val minOpportunityScore: Int = 0,
    val endingSoonOnly: Boolean = false,
    val endingSoonWithinMinutes: Int = 120,
    val hideDuplicates: Boolean = true,
    val favoritesOnly: Boolean = false,
    val sortOption: DealSortOption = DealSortOption.OPPORTUNITY_DESC
) {
    fun matches(listing: WatchListingEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (hideDuplicates && listing.isDuplicate) return false
        if (favoritesOnly && !listing.isFavorite) return false
        if (listing.opportunityScore < minOpportunityScore) return false

        if (searchQuery.isNotBlank()) {
            val words = searchQuery.trim().lowercase(Locale.ROOT)
                .split(Regex("""\s+"""))
                .filter { it.isNotBlank() }
            val haystack = buildString {
                append(listing.title.lowercase(Locale.ROOT)).append(' ')
                append(listing.normalizedBrand.lowercase(Locale.ROOT)).append(' ')
                append(listing.modelName.lowercase(Locale.ROOT)).append(' ')
                append(listing.referenceNumber.lowercase(Locale.ROOT)).append(' ')
                append(listing.sourceName.lowercase(Locale.ROOT))
            }
            if (!words.all { haystack.contains(it) }) return false
        }

        if (brand.isNotBlank()) {
            val b = brand.trim()
            val matchesBrand = listing.normalizedBrand.equals(b, ignoreCase = true) ||
                listing.modelName.equals(b, ignoreCase = true) ||
                listing.title.contains(b, ignoreCase = true)
            if (!matchesBrand) return false
        }
        if (model.isNotBlank() && !listing.modelName.contains(model.trim(), ignoreCase = true) &&
            !listing.title.contains(model.trim(), ignoreCase = true)
        ) {
            return false
        }
        if (reference.isNotBlank() && !listing.referenceNumber.contains(reference.trim(), ignoreCase = true) &&
            !listing.title.contains(reference.trim(), ignoreCase = true)
        ) {
            return false
        }
        if (minPriceEur != null && listing.priceEur < minPriceEur) return false
        if (maxPriceEur != null && listing.priceEur > maxPriceEur) return false

        if (conditions.isNotEmpty() && listing.condition !in conditions) return false
        if (saleTypes.isNotEmpty() && listing.saleType !in saleTypes) return false

        if (country.isNotBlank() && !listing.country.contains(country.trim(), ignoreCase = true)) {
            return false
        }
        if (currency.isNotBlank() && !listing.originalCurrency.equals(currency.trim(), ignoreCase = true)) {
            return false
        }
        if (sourceId.isNotBlank() && listing.sourceId != sourceId) {
            return false
        }

        if (endingSoonOnly) {
            val end = listing.auctionEndTimeMillis ?: return false
            val limitMillis = nowMillis + endingSoonWithinMinutes * 60_000L
            if (end <= nowMillis || end > limitMillis) return false
        }

        return true
    }

    fun applyAndSort(
        listings: List<WatchListingEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<WatchListingEntity> {
        val filtered = listings.filter { matches(it, nowMillis) }
        return when (sortOption) {
            DealSortOption.OPPORTUNITY_DESC -> filtered.sortedWith(
                compareByDescending<WatchListingEntity> { it.opportunityScore }
                    .thenByDescending { it.lastSeenAt }
            )
            DealSortOption.PRICE_EUR_ASC -> filtered.sortedBy { it.priceEur }
            DealSortOption.PRICE_EUR_DESC -> filtered.sortedByDescending { it.priceEur }
            DealSortOption.NEWEST_DESC -> filtered.sortedByDescending { it.firstSeenAt }
            DealSortOption.ENDING_SOON_ASC -> filtered.sortedWith(
                compareBy<WatchListingEntity> { it.auctionEndTimeMillis ?: Long.MAX_VALUE }
                    .thenByDescending { it.opportunityScore }
            )
        }
    }

    companion object {
        fun fromProfile(profile: SearchProfileEntity): DealFilterCriteria {
            val conds = profile.conditionsCsv.split(",")
                .mapNotNull { token -> runCatching { WatchCondition.valueOf(token.trim()) }.getOrNull() }
                .toSet()
            val sales = profile.saleTypesCsv.split(",")
                .mapNotNull { token -> runCatching { SaleType.valueOf(token.trim()) }.getOrNull() }
                .toSet()
            val genericStarterQueries = setOf(
                "watch",
                "automatic watch",
                "vintage mechanical watch",
                "chronograph watch"
            )
            val hasExplicitWatchFilter = profile.brandFilter.isNotBlank() ||
                profile.modelFilter.isNotBlank() ||
                profile.referenceFilter.isNotBlank()
            val normalizedQuery = profile.query.trim()
            val derivedSearchQuery = if (!hasExplicitWatchFilter &&
                normalizedQuery.isNotBlank() &&
                normalizedQuery.lowercase(Locale.ROOT) !in genericStarterQueries
            ) {
                normalizedQuery
            } else {
                ""
            }
            return DealFilterCriteria(
                searchQuery = derivedSearchQuery,
                brand = profile.brandFilter,
                model = profile.modelFilter,
                reference = profile.referenceFilter,
                minPriceEur = profile.minPriceEur,
                maxPriceEur = profile.maxPriceEur,
                conditions = conds,
                saleTypes = sales,
                country = profile.countriesCsv,
                currency = profile.currenciesCsv,
                minOpportunityScore = profile.minOpportunityScore,
                endingSoonOnly = profile.onlyEndingSoonMinutes != null,
                endingSoonWithinMinutes = profile.onlyEndingSoonMinutes ?: 120
            )
        }
    }
}
