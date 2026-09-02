package com.nseintraday.data.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.*
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class NseSession(private val client: OkHttpClient) {
    private val cookieJar = PersistentCookieJar()
    private val lastWarmup = AtomicLong(0)
    private val userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val nseClient: OkHttpClient = client.newBuilder()
        .cookieJar(cookieJar)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun warmup(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastWarmup.get() < 5 * 60_000) return true
        val request = Request.Builder()
            .url("https://www.nseindia.com")
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", "https://www.nseindia.com/")
            .build()
        return try {
            nseClient.newCall(request).execute().use { resp ->
                lastWarmup.set(now)
                resp.isSuccessful
            }
        } catch (e: Exception) {
            false
        }
    }

    fun get(url: String, referer: String = "https://www.nseindia.com/"): String? {
        if (!warmupSync()) return null
        Thread.sleep(1000)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", referer)
            .build()
        return try {
            nseClient.newCall(request).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    lastWarmup.set(0)
                    warmupSync()
                    return null
                }
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun warmupSync(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastWarmup.get() < 5 * 60_000) return true
        val request = Request.Builder()
            .url("https://www.nseindia.com")
            .header("User-Agent", userAgent)
            .header("Referer", "https://www.nseindia.com/")
            .build()
        return try {
            nseClient.newCall(request).execute().use {
                lastWarmup.set(now)
                it.isSuccessful
            }
        } catch (e: Exception) { false }
    }
}

class PersistentCookieJar : CookieJar {
    private val cookies = mutableListOf<Cookie>()
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        this.cookies.addAll(cookies)
    }
    override fun loadForRequest(url: HttpUrl): List<Cookie> = cookies
}

@Serializable
data class NseIndexResponse(val data: List<NseStockData> = emptyList())

@Serializable
data class NseStockData(
    val symbol: String = "",
    val identifier: String = "",
    val open: Double = 0.0,
    val dayHigh: Double = 0.0,
    val dayLow: Double = 0.0,
    val lastPrice: Double = 0.0,
    val previousClose: Double = 0.0,
    val pChange: Double = 0.0,
    val totalTradedVolume: Long = 0
)

@Serializable
data class NseMarketStatusResponse(val marketState: List<NseMarketState> = emptyList())

@Serializable
data class NseMarketState(
    val market: String = "",
    val marketStatus: String = "",
    @SerialName("marketStatusMessage") val message: String = ""
)

class NseIndiaAdapter(private val session: NseSession, private val json: Json) : MarketDataAdapter {

    override val sourceName = "NSE"

    override suspend fun getIndexConstituents(index: String): List<String> {
        val encoded = index.replace(" ", "%20")
        val body = session.get("https://www.nseindia.com/api/equity-stockIndices?index=$encoded") ?: return emptyList()
        return try {
            json.decodeFromString<NseIndexResponse>(body).data.map { it.symbol }.filter { it.isNotBlank() }
        } catch (e: Exception) { emptyList() }
    }

    override suspend fun getQuote(symbol: String): QuoteResult? {
        val body = session.get("https://www.nseindia.com/api/quote-equity?symbol=$symbol") ?: return null
        return try {
            val node = json.parseToJsonElement(body).toString()
            val priceRegex = """"lastPrice"\s*:\s*([\d.]+)""".toRegex()
            val ltp = priceRegex.find(node)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
            QuoteResult(symbol, ltp, System.currentTimeMillis(), sourceName, 0)
        } catch (e: Exception) { null }
    }

    override suspend fun getMarketStatus(): String {
        val body = session.get("https://www.nseindia.com/api/marketStatus") ?: return "Unknown"
        return try {
            val resp = json.decodeFromString<NseMarketStatusResponse>(body)
            resp.marketState.firstOrNull { it.market == "Capital Market" }?.marketStatus ?: "Unknown"
        } catch (e: Exception) { "Unknown" }
    }

    override suspend fun healthCheck(): AdapterHealth =
        AdapterHealth(sourceName, getMarketStatus() != "Unknown", null, 0)
}

@Serializable
data class YahooChartResponse(val chart: YahooChart = YahooChart())

@Serializable
data class YahooChart(val result: List<YahooResult> = emptyList())

@Serializable
data class YahooResult(
    val meta: YahooMeta = YahooMeta(),
    val timestamp: List<Long> = emptyList(),
    val indicators: YahooIndicators = YahooIndicators()
)

@Serializable
data class YahooMeta(
    val symbol: String = "",
    val regularMarketPrice: Double = 0.0,
    val regularMarketTime: Long = 0,
    val currency: String = "INR"
)

@Serializable
data class YahooIndicators(val quote: List<YahooQuote> = emptyList())

@Serializable
data class YahooQuote(
    val open: List<Double?> = emptyList(),
    val high: List<Double?> = emptyList(),
    val low: List<Double?> = emptyList(),
    val close: List<Double?> = emptyList(),
    val volume: List<Long?> = emptyList()
)

class YahooFinanceAdapter(
    private val client: OkHttpClient,
    private val json: Json
) : MarketDataAdapter {

    override val sourceName = "Yahoo"

    private val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"

    override suspend fun getIndexConstituents(index: String): List<String> = emptyList()

    override suspend fun getQuote(symbol: String): QuoteResult? {
        val yahooSymbol = if (symbol.startsWith("^")) symbol else "$symbol.NS"
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/$yahooSymbol?interval=1m&range=1d"
        val request = Request.Builder().url(url).header("User-Agent", ua).build()
        return try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val chart = json.decodeFromString<YahooChartResponse>(body)
                val meta = chart.chart.result.firstOrNull()?.meta ?: return null
                val lag = (System.currentTimeMillis() / 1000 - meta.regularMarketTime).coerceAtLeast(0)
                QuoteResult(symbol, meta.regularMarketPrice, meta.regularMarketTime * 1000, sourceName, lag)
            }
        } catch (e: Exception) { null }
    }

    suspend fun getIntradayBars(symbol: String, interval: String = "5m", range: String = "60d"): List<BarDto> {
        val yahooSymbol = if (symbol == "NIFTY 50") "^NSEI" else if (symbol == "INDIA VIX") "^INDIAVIX" else "$symbol.NS"
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/$yahooSymbol?interval=$interval&range=$range&includePrePost=false"
        val request = Request.Builder().url(url).header("User-Agent", ua).build()
        return try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                parseYahooBars(symbol, body)
            }
        } catch (e: Exception) { emptyList() }
    }

    private fun parseYahooBars(symbol: String, body: String): List<BarDto> {
        val chart = json.decodeFromString<YahooChartResponse>(body)
        val result = chart.chart.result.firstOrNull() ?: return emptyList()
        val timestamps = result.timestamp
        val quote = result.indicators.quote.firstOrNull() ?: return emptyList()
        return timestamps.mapIndexedNotNull { i, ts ->
            val o = quote.open.getOrNull(i) ?: return@mapIndexedNotNull null
            val h = quote.high.getOrNull(i) ?: return@mapIndexedNotNull null
            val l = quote.low.getOrNull(i) ?: return@mapIndexedNotNull null
            val c = quote.close.getOrNull(i) ?: return@mapIndexedNotNull null
            val v = quote.volume.getOrNull(i) ?: 0L
            BarDto(symbol, ts * 1000, o, h, l, c, v)
        }
    }

    override suspend fun getMarketStatus(): String = "Unknown"

    override suspend fun healthCheck(): AdapterHealth {
        val quote = getQuote("RELIANCE")
        return AdapterHealth(sourceName, quote != null, quote?.let { null }, quote?.lagSeconds ?: -1)
    }
}

data class BarDto(
    val symbol: String,
    val timestampEpochMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

data class QuoteResult(
    val symbol: String,
    val ltp: Double,
    val timestampEpochMs: Long,
    val source: String,
    val lagSeconds: Long
)

data class AdapterHealth(
    val source: String,
    val healthy: Boolean,
    val lastError: String?,
    val lagSeconds: Long
)

interface MarketDataAdapter {
    val sourceName: String
    suspend fun getIndexConstituents(index: String): List<String>
    suspend fun getQuote(symbol: String): QuoteResult?
    suspend fun getMarketStatus(): String
    suspend fun healthCheck(): AdapterHealth
}

class GoogleFinanceAdapter(private val client: OkHttpClient) : MarketDataAdapter {
    override val sourceName = "Google"

    override suspend fun getIndexConstituents(index: String): List<String> = emptyList()

    override suspend fun getQuote(symbol: String): QuoteResult? {
        val url = "https://www.google.com/finance/quote/$symbol:NSE"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0")
            .build()
        return try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string() ?: return null
                val regex = """data-last-price="([\d.]+)"""".toRegex()
                val price = regex.find(html)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
                QuoteResult(symbol, price, System.currentTimeMillis(), sourceName, 0)
            }
        } catch (e: Exception) { null }
    }

    override suspend fun getMarketStatus(): String = "Unknown"

    override suspend fun healthCheck(): AdapterHealth {
        val q = getQuote("RELIANCE")
        return AdapterHealth(sourceName, q != null, null, 0)
    }
}

class MarketDataRepository(
    private val nse: NseIndiaAdapter,
    private val yahoo: YahooFinanceAdapter,
    private val google: GoogleFinanceAdapter
) {
    suspend fun getQuoteWithFallback(symbol: String): QuoteResult? =
        nse.getQuote(symbol) ?: yahoo.getQuote(symbol) ?: google.getQuote(symbol)

    suspend fun getConstituents(index: String): List<String> =
        nse.getIndexConstituents(index).ifEmpty {
            defaultNifty200()
        }

    suspend fun getMarketStatus(): String = nse.getMarketStatus()

    suspend fun allHealth(): List<AdapterHealth> = listOf(
        nse.healthCheck(), yahoo.healthCheck(), google.healthCheck()
    )

    private fun defaultNifty200(): List<String> = listOf(
        "RELIANCE", "TCS", "HDFCBANK", "INFY", "ICICIBANK", "HINDUNILVR", "ITC", "SBIN",
        "BHARTIARTL", "KOTAKBANK", "LT", "AXISBANK", "ASIANPAINT", "MARUTI", "TITAN",
        "BAJFINANCE", "HCLTECH", "WIPRO", "ULTRACEMCO", "NESTLEIND", "SUNPHARMA", "NTPC",
        "POWERGRID", "M&M", "TATASTEEL", "ADANIENT", "ADANIPORTS", "JSWSTEEL", "TECHM",
        "ONGC", "COALINDIA", "BAJAJFINSV", "GRASIM", "TATAMOTORS", "DIVISLAB", "HDFCLIFE",
        "SBILIFE", "CIPLA", "DRREDDY", "EICHERMOT", "HEROMOTOCO", "BRITANNIA", "APOLLOHOSP",
        "INDUSINDBK", "HINDALCO", "BPCL", "TATACONSUM", "UPL", "SHREECEM", "PIDILITIND"
    )
}
