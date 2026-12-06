package com.example.watchscanner.data.scanner

import com.example.watchscanner.data.local.entity.MonitoredSiteEntity
import com.example.watchscanner.domain.model.ScanStatus
import com.example.watchscanner.domain.normalizer.RawWatchListing
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder

data class SiteScanResult(
    val status: ScanStatus,
    val listings: List<RawWatchListing> = emptyList(),
    val message: String = "",
    val httpCode: Int? = null,
    val isRetryable: Boolean = false
)

interface SiteAdapter {
    suspend fun scan(site: MonitoredSiteEntity, query: String): SiteScanResult
}

object HttpFetchHelper {
    private const val MAX_BODY_BYTES = 2 * 1024 * 1024L // 2 MB cap to save RAM and mobile data
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    data class HttpResponseData(
        val code: Int,
        val body: String,
        val contentType: String,
        val headers: Map<String, String>
    )

    fun encodeQuery(query: String): String =
        URLEncoder.encode(query.ifBlank { "watch" }, "UTF-8")

    fun fetch(
        client: OkHttpClient,
        url: String,
        extraHeaders: Map<String, String> = emptyMap(),
        accept: String = "text/html,application/xhtml+xml,application/xml;q=0.9,application/json;q=0.8,*/*;q=0.7"
    ): Result<HttpResponseData> {
        return runCatching {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", accept)
                .header("Accept-Language", "en-US,en;q=0.9,ro;q=0.8")
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }

            client.newCall(builder.build()).execute().use { response ->
                val source = response.body?.source()
                val bodyText = if (source != null) {
                    source.request(MAX_BODY_BYTES)
                    val buffer = source.buffer.clone()
                    if (buffer.size > MAX_BODY_BYTES) {
                        buffer.readUtf8(MAX_BODY_BYTES)
                    } else {
                        buffer.readUtf8()
                    }
                } else {
                    ""
                }

                val headerMap = mutableMapOf<String, String>()
                response.headers.forEach { pair ->
                    headerMap[pair.first.lowercase()] = pair.second
                }
                HttpResponseData(
                    code = response.code,
                    body = bodyText,
                    contentType = response.header("Content-Type").orEmpty(),
                    headers = headerMap
                )
            }
        }
    }

    fun detectAntiBotOrHttpIssue(res: HttpResponseData): ScanStatus? {
        val lower = res.body.lowercase()
        val server = res.headers["server"].orEmpty().lowercase()
        val cfMitigated = res.headers["cf-mitigated"].orEmpty().lowercase()

        if (res.code == 401) return ScanStatus.AUTH_REQUIRED
        if (res.code == 429) return ScanStatus.RATE_LIMITED
        if (cfMitigated == "challenge" ||
            lower.contains("cf-browser-verification") ||
            lower.contains("attention required! | cloudflare") ||
            lower.contains("verify you are human") ||
            lower.contains("pardon our interruption") ||
            lower.contains("checking your browser") ||
            lower.contains("just a moment...") ||
            lower.contains("enable javascript and cookies") ||
            lower.contains("access to this page has been denied") ||
            lower.contains("are you a robot") ||
            lower.contains("px-captcha") ||
            lower.contains("perimeterx") ||
            lower.contains("incapsula") ||
            lower.contains("g-recaptcha") ||
            lower.contains("hcaptcha") ||
            lower.contains("datadome") ||
            lower.contains("captcha-delivery") ||
            (res.code == 403 && (server.contains("cloudflare") || lower.contains("cloudflare") || lower.contains("captcha") || lower.contains("access denied")))
        ) {
            return ScanStatus.BLOCKED_ANTI_BOT
        }
        if (res.code == 403) return ScanStatus.BLOCKED_ANTI_BOT
        if (res.code >= 500) return ScanStatus.NETWORK_ERROR
        if (res.code !in 200..299) return ScanStatus.NETWORK_ERROR
        return null
    }

    fun isTransientException(t: Throwable): Boolean = t is IOException

    fun absoluteUrl(baseUrl: String, href: String): String {
        val trimmed = href.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (trimmed.startsWith("//")) return "https:$trimmed"
        val cleanBase = baseUrl.trimEnd('/')
        return if (trimmed.startsWith("/")) "$cleanBase$trimmed" else "$cleanBase/$trimmed"
    }
}

internal fun kotlinx.serialization.json.JsonElement?.asObj(): kotlinx.serialization.json.JsonObject? =
    this as? kotlinx.serialization.json.JsonObject

internal fun kotlinx.serialization.json.JsonElement?.asArr(): kotlinx.serialization.json.JsonArray? =
    this as? kotlinx.serialization.json.JsonArray

internal fun kotlinx.serialization.json.JsonElement?.asStr(): String? =
    (this as? kotlinx.serialization.json.JsonPrimitive)
        ?.takeUnless { it is kotlinx.serialization.json.JsonNull }
        ?.content

internal fun kotlinx.serialization.json.JsonElement?.asDoubleSafe(): Double? =
    asStr()?.toDoubleOrNull()

internal fun kotlinx.serialization.json.JsonElement?.asIntSafe(): Int? =
    asStr()?.toIntOrNull()

internal fun kotlinx.serialization.json.JsonElement?.asBoolSafe(): Boolean? =
    asStr()?.toBooleanStrictOrNull()

