package com.example.data.market

import com.example.domain.model.OhlcvCandle
import com.example.domain.model.StockQuoteResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Fetches legitimate public NSE/BSE quotes and historical OHLCV candles from Yahoo Finance over HTTPS.
 * Includes tight network timeouts, a bounded 60-second response cache, and single transient retry
 * so mobile network hiccups never freeze the UI or leave an infinite spinner.
 */
class MarketRepository {

    private val api: YahooFinanceApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) PROTON-Edu/2.0")
                    .build()
                chain.proceed(req)
            }
            .build()

        Retrofit.Builder()
            .baseUrl("https://query1.finance.yahoo.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(YahooFinanceApi::class.java)
    }

    private val quoteCache = object : LinkedHashMap<String, CachedQuote>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedQuote>?): Boolean {
            return size > MAX_CACHE_SIZE
        }
    }

    suspend fun fetchStockQuote(
        rawSymbol: String,
        range: String = "3mo",
        interval: String = "1d",
        forceRefresh: Boolean = false
    ): Result<StockQuoteResult> = withContext(Dispatchers.IO) {
        val symbol = normalizeIndianSymbol(rawSymbol)
        val cacheKey = "$symbol|$range|$interval"

        if (!forceRefresh) {
            val cached = synchronized(quoteCache) {
                val entry = quoteCache[cacheKey]
                if (entry != null && (System.currentTimeMillis() - entry.cachedAtMs) <= CACHE_TTL_MS) {
                    entry.quote
                } else {
                    null
                }
            }
            if (cached != null) {
                return@withContext Result.success(cached)
            }
        }

        var lastError: Exception? = null
        for (attempt in 0..1) {
            try {
                val quoteResult = withTimeout(COROUTINE_TIMEOUT_MS) {
                    val response = api.getChart(symbol = symbol, range = range, interval = interval)
                    val err = response.chart?.error
                    if (err != null) {
                        throw IllegalStateException(err.description ?: err.code ?: "Market provider error")
                    }
                    val result = response.chart?.result?.firstOrNull()
                        ?: throw IllegalStateException("No market data returned for $symbol")
                    val meta = result.meta
                        ?: throw IllegalStateException("Missing quote metadata for $symbol")

                    val timestamps = result.timestamp.orEmpty()
                    val quote = result.indicators?.quote?.firstOrNull()
                    val candles = buildList {
                        for (i in timestamps.indices) {
                            val o = quote?.open?.getOrNull(i)
                            val h = quote?.high?.getOrNull(i)
                            val l = quote?.low?.getOrNull(i)
                            val c = quote?.close?.getOrNull(i)
                            val v = quote?.volume?.getOrNull(i) ?: 0L
                            if (o != null && h != null && l != null && c != null) {
                                add(OhlcvCandle(timestamps[i], o, h, l, c, v))
                            }
                        }
                    }

                    val latestClose = meta.regularMarketPrice ?: candles.lastOrNull()?.close
                        ?: throw IllegalStateException("No valid price available for $symbol")
                    val prevClose = meta.chartPreviousClose ?: candles.dropLast(1).lastOrNull()?.close ?: latestClose
                    val changePct = if (prevClose != 0.0) ((latestClose - prevClose) / prevClose) * 100.0 else 0.0

                    val exchangeLabel = when {
                        symbol.endsWith(".BO") -> "BSE"
                        symbol.endsWith(".NS") || symbol == "^NSEI" -> "NSE"
                        symbol == "^BSESN" -> "BSE"
                        else -> meta.exchangeName ?: "NSE/BSE"
                    }

                    StockQuoteResult(
                        symbol = symbol,
                        exchange = exchangeLabel,
                        companyName = meta.shortName ?: meta.longName ?: symbol,
                        price = latestClose,
                        previousClose = prevClose,
                        changePercent = changePct,
                        currency = meta.currency ?: "INR",
                        providerName = "Yahoo Finance (Public Delayed Feed)",
                        isDelayed = true,
                        delayNote = "DELAYED ~15m • EDUCATIONAL USE ONLY",
                        lastUpdatedEpochMs = (meta.regularMarketTime ?: (System.currentTimeMillis() / 1000)) * 1000L,
                        candles = candles,
                        indicators = TechnicalIndicators.analyze(candles)
                    )
                }

                synchronized(quoteCache) {
                    quoteCache[cacheKey] = CachedQuote(quoteResult, System.currentTimeMillis())
                }
                return@withContext Result.success(quoteResult)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt == 0) {
                    delay(250)
                }
            }
        }

        Result.failure(
            IllegalStateException(
                "Market data unavailable for $symbol (${lastError?.localizedMessage ?: "Request timed out"}). Check internet and tap Retry."
            )
        )
    }

    private data class CachedQuote(
        val quote: StockQuoteResult,
        val cachedAtMs: Long
    )

    companion object {
        private const val MAX_CACHE_SIZE = 16
        private const val CACHE_TTL_MS = 60_000L
        private const val COROUTINE_TIMEOUT_MS = 10_000L
        private val SAFE_SYMBOL_REGEX = Regex("^\\^?[A-Z0-9][A-Z0-9._-]{0,20}$")

        fun isValidSafeSymbol(symbol: String): Boolean {
            if (symbol.contains("..") || symbol.contains("/") || symbol.contains("\\")) return false
            return SAFE_SYMBOL_REGEX.matches(symbol)
        }

        fun normalizeIndianSymbol(input: String): String {
            val clean = input.trim().uppercase()
                .replace(Regex("[^A-Z0-9^._-]"), "")
            if (clean == "NIFTY" || clean == "NIFTY50") return "^NSEI"
            if (clean == "SENSEX") return "^BSESN"
            val candidate = if (clean.startsWith("^") || clean.endsWith(".NS") || clean.endsWith(".BO")) {
                clean
            } else {
                "$clean.NS"
            }
            return if (isValidSafeSymbol(candidate)) candidate else "^NSEI"
        }

        val defaultIndianSymbols = listOf(
            Triple("^NSEI", "NIFTY 50 Index", "NSE"),
            Triple("^BSESN", "SENSEX Index", "BSE"),
            Triple("RELIANCE.NS", "Reliance Industries", "NSE"),
            Triple("TCS.NS", "Tata Consultancy Services", "NSE"),
            Triple("HDFCBANK.NS", "HDFC Bank", "NSE"),
            Triple("INFY.NS", "Infosys", "NSE"),
            Triple("SBIN.NS", "State Bank of India", "NSE"),
            Triple("RELIANCE.BO", "Reliance Industries (BSE)", "BSE")
        )
    }
}
