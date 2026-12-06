package com.example.watchscanner.domain.dedup

import com.example.watchscanner.data.local.entity.WatchListingEntity
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class DuplicateAnalysis(
    val dedupGroupKey: String,
    val isDuplicate: Boolean,
    val duplicateOfId: String?
)

object DuplicateDetector {

    private val stopWords = setOf(
        "watch", "wristwatch", "mens", "men", "ladies", "automatic", "quartz", "mechanical",
        "ceas", "hodinky", "uhr", "montre", "orologio", "腕時計", "for", "with", "box", "papers",
        "free", "shipping", "rare", "genuine", "authentic", "original", "swiss", "made"
    )

    fun computeDedupGroupKey(
        brand: String,
        model: String,
        reference: String,
        priceEur: Double
    ): String {
        val normBrand = brand.lowercase(Locale.ROOT).replace(Regex("""[^a-z0-9]"""), "")
        val normRef = reference.lowercase(Locale.ROOT).replace(Regex("""[^a-z0-9]"""), "")
        val normModel = model.lowercase(Locale.ROOT)
            .split(Regex("""\s+"""))
            .filter { it.length > 2 && it !in stopWords }
            .take(2)
            .joinToString("")
            .replace(Regex("""[^a-z0-9]"""), "")
        // Bucket price by 10% bands (nearest 50 EUR for watches)
        val priceBucket = ((priceEur / 50.0).roundToInt() * 50)
        val identityPart = if (normRef.length >= 4) normRef else normModel.ifBlank { "unknown" }
        return "${normBrand}_${identityPart}_${priceBucket}"
    }

    fun analyze(
        candidate: WatchListingEntity,
        existingInGroup: List<WatchListingEntity>
    ): DuplicateAnalysis {
        val key = computeDedupGroupKey(
            brand = candidate.normalizedBrand,
            model = candidate.modelName,
            reference = candidate.referenceNumber,
            priceEur = candidate.priceEur
        )

        val candidateTokens = tokenizeTitle(candidate.title)
        val match = existingInGroup.firstOrNull { other ->
            if (other.id == candidate.id) return@firstOrNull false
            val sameUrl = other.url.equals(candidate.url, ignoreCase = true)
            if (sameUrl) return@firstOrNull true

            val otherTokens = tokenizeTitle(other.title)
            val similarity = jaccardSimilarity(candidateTokens, otherTokens)
            val priceClose = if (other.priceEur > 0) {
                abs(other.priceEur - candidate.priceEur) / other.priceEur <= 0.12
            } else false

            (similarity >= 0.72 && priceClose) ||
                (candidate.referenceNumber.isNotBlank() &&
                    candidate.referenceNumber.equals(other.referenceNumber, ignoreCase = true) &&
                    candidate.sourceId == other.sourceId &&
                    priceClose &&
                    similarity >= 0.55)
        }

        return DuplicateAnalysis(
            dedupGroupKey = key,
            isDuplicate = match != null,
            duplicateOfId = match?.duplicateOfId ?: match?.id
        )
    }

    fun tokenizeTitle(title: String): Set<String> {
        return title.lowercase(Locale.ROOT)
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 2 && it !in stopWords }
            .toSet()
    }

    fun jaccardSimilarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val intersection = a.intersect(b).size.toDouble()
        val union = a.union(b).size.toDouble()
        return if (union == 0.0) 0.0 else intersection / union
    }
}
