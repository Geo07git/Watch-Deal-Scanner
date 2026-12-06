package com.example.watchscanner.domain.scoring

import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.domain.model.SaleType
import com.example.watchscanner.domain.model.WatchCondition
import java.util.Locale
import kotlin.math.roundToInt

data class ScoreResult(
    val score: Int,
    val reasons: List<String>
)

object OpportunityScorer {

    fun evaluate(
        listing: WatchListingEntity,
        peerListingsForBrand: List<WatchListingEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): ScoreResult {
        var score = 35
        val reasons = mutableListOf<String>()

        // 1. Brand & Reference identification clarity
        if (listing.normalizedBrand != "Alte mărci") {
            score += 8
            reasons.add("+8 Marcă recunoscută (${listing.normalizedBrand})")
        }
        if (listing.referenceNumber.isNotBlank()) {
            score += 10
            reasons.add("+10 Referință identificată (${listing.referenceNumber})")
        }

        // 2. Price vs local historical median for same brand/model/reference
        val comparable = peerListingsForBrand.filter { peer ->
            peer.id != listing.id && peer.priceEur > 0.0 && (
                (listing.referenceNumber.isNotBlank() && peer.referenceNumber.equals(listing.referenceNumber, ignoreCase = true)) ||
                    peer.modelName.equals(listing.modelName, ignoreCase = true)
                )
        }
        val pool = if (comparable.size >= 2) comparable else peerListingsForBrand.filter { it.id != listing.id && it.priceEur > 0.0 }
        if (pool.size >= 2) {
            val sortedPrices = pool.map { it.priceEur }.sorted()
            val median = sortedPrices[sortedPrices.size / 2]
            if (median > 0.0 && listing.priceEur > 0.0) {
                val discountRatio = (median - listing.priceEur) / median
                when {
                    discountRatio >= 0.30 -> {
                        score += 25
                        reasons.add("+25 Preț cu ${(discountRatio * 100).roundToInt()}% sub mediana locală (${median.roundToInt()} €)")
                    }
                    discountRatio >= 0.15 -> {
                        score += 16
                        reasons.add("+16 Preț cu ${(discountRatio * 100).roundToInt()}% sub mediana locală (${median.roundToInt()} €)")
                    }
                    discountRatio >= 0.05 -> {
                        score += 8
                        reasons.add("+8 Ușor sub mediana locală (${median.roundToInt()} €)")
                    }
                    discountRatio <= -0.35 -> {
                        score -= 12
                        reasons.add("-12 Peste mediana locală (${median.roundToInt()} €)")
                    }
                }
            }
        }

        // 3. Price drop from previous scan
        if (listing.priceChangePercent <= -5.0) {
            val dropBonus = ((-listing.priceChangePercent).toInt() / 2).coerceIn(5, 18)
            score += dropBonus
            reasons.add("+$dropBonus Scădere recentă de preț (${String.format(Locale.US, "%.1f", listing.priceChangePercent)}%)")
        }

        // 4. Auction ending soon with low competition
        if (listing.saleType != SaleType.FIXED_PRICE && listing.auctionEndTimeMillis != null) {
            val remainingMin = (listing.auctionEndTimeMillis - nowMillis) / 60_000L
            if (remainingMin in 1..180) {
                if (listing.bidsCount <= 3) {
                    score += 16
                    reasons.add("+16 Licitație aproape de final (${remainingMin}m) cu competiție redusă (${listing.bidsCount} oferte)")
                } else {
                    score += 8
                    reasons.add("+8 Licitație aproape de final (${remainingMin}m)")
                }
            }
        }

        // 5. Completeness / Collector keywords
        val lowerTitle = listing.title.lowercase(Locale.ROOT)
        if (lowerTitle.contains("full set") || (lowerTitle.contains("box") && lowerTitle.contains("paper"))) {
            score += 10
            reasons.add("+10 Full Set / Cutie & Acte menționate")
        } else if (lowerTitle.contains("serviced") || lowerTitle.contains("service")) {
            score += 6
            reasons.add("+6 Mențiune de service efectuat")
        }

        // 6. Vintage / Defective watchmaker opportunity
        when (listing.condition) {
            WatchCondition.VINTAGE -> {
                score += 6
                reasons.add("+6 Piesă vintage de colecție")
            }
            WatchCondition.DEFECTIVE -> {
                score += 7
                reasons.add("+7 Oportunitate reparație / piese")
            }
            WatchCondition.NEW -> {
                score += 4
                reasons.add("+4 Stare nouă / nepurtată")
            }
            else -> Unit
        }

        val clamped = score.coerceIn(0, 100)
        return ScoreResult(score = clamped, reasons = reasons)
    }
}
