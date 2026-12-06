package com.example.watchscanner.data.currency

import com.example.watchscanner.data.local.WatchScannerDatabase
import com.example.watchscanner.data.local.dao.ExchangeRateDao
import com.example.watchscanner.data.local.entity.ExchangeRateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import kotlin.math.roundToInt

@Serializable
private data class FrankfurterResponse(
    val base: String = "EUR",
    val rates: Map<String, Double> = emptyMap()
)

class CurrencyConverter(
    private val exchangeRateDao: ExchangeRateDao,
    private val httpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cacheTtlMillis = 12 * 60 * 60 * 1000L // 12 hours

    suspend fun refreshRatesIfNeeded(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val existing = exchangeRateDao.getAllOnce()
        val newestUpdate = existing.filter { !it.isFallback }.maxOfOrNull { it.updatedAt } ?: 0L
        val now = System.currentTimeMillis()
        if (!force && existing.isNotEmpty() && (now - newestUpdate) < cacheTtlMillis) {
            return@withContext true
        }

        val request = Request.Builder()
            .url("https://api.frankfurter.app/latest?from=EUR")
            .header("Accept", "application/json")
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching false
                val body = response.body?.string() ?: return@runCatching false
                val parsed = json.decodeFromString<FrankfurterResponse>(body)
                if (parsed.rates.isEmpty()) return@runCatching false

                val entities = buildList {
                    add(ExchangeRateEntity("EUR", 1.0, now, isFallback = false))
                    parsed.rates.forEach { (code, rate) ->
                        if (rate > 0.0) {
                            add(ExchangeRateEntity(code.uppercase(Locale.ROOT), rate, now, isFallback = false))
                        }
                    }
                }
                exchangeRateDao.upsertAll(entities)
                true
            }
        }.getOrDefault(false)
    }

    suspend fun convertToEur(amount: Double, currencyCode: String): Double {
        val code = currencyCode.uppercase(Locale.ROOT).ifBlank { "EUR" }
        if (code == "EUR") return round2(amount)

        val stored = exchangeRateDao.getRate(code)
            ?: WatchScannerDatabase.defaultBaselineRates().firstOrNull { it.currencyCode == code }

        val rate = stored?.rateToEur?.takeIf { it > 0.0 } ?: 1.0
        return round2(amount / rate)
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0
}
