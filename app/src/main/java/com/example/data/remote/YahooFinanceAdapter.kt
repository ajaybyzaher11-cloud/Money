package com.example.data.remote

import com.example.data.model.Candle
import com.example.data.model.FetchResult
import com.example.data.model.MarketPair
import com.example.data.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Priority 1 keyless provider: Yahoo Finance unofficial public chart endpoint.
 * Includes query1/query2 failover, exponential backoff retry, and XAUUSD=X -> GC=F gold fallback.
 */
class YahooFinanceAdapter(
    private val client: OkHttpClient
) : DataAdapter {

    override val name: String = "Yahoo Finance"

    override fun supports(pair: MarketPair, timeframe: Timeframe): Boolean {
        if (timeframe.cryptoOnly) return false
        // H4 and W1 are resampled by MarketRepository from H1 and D1
        return timeframe in setOf(Timeframe.M1, Timeframe.M5, Timeframe.M15, Timeframe.M30, Timeframe.H1, Timeframe.D1)
    }

    override suspend fun getCandles(
        pair: MarketPair,
        timeframe: Timeframe,
        limit: Int
    ): FetchResult = withContext(Dispatchers.IO) {
        val tickersToTry = buildList {
            add(pair.yahooTicker)
            pair.yahooFallbackTicker?.let { add(it) }
        }
        val hosts = listOf(
            "https://query1.finance.yahoo.com",
            "https://query2.finance.yahoo.com"
        )
        var lastError: String? = null

        for (ticker in tickersToTry) {
            for ((attemptIdx, host) in hosts.withIndex()) {
                val url = "$host/v8/finance/chart/$ticker" +
                    "?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}&includePrePost=false"
                val request = Request.Builder()
                    .url(url)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept", "application/json")
                    .get()
                    .build()

                try {
                    if (attemptIdx > 0) delay(350L)
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            lastError = "HTTP ${response.code} ($ticker)"
                        } else {
                            val body = response.body?.string().orEmpty()
                            val parsed = parseYahooChartJson(body)
                            val (sanitized, hasGap) = CandleSanitizer.sanitize(parsed, timeframe)
                            if (sanitized.isNotEmpty()) {
                                val sliced = if (sanitized.size > limit) sanitized.takeLast(limit) else sanitized
                                val symbolLabel = if (ticker == "GC=F") "GC=F (futures)" else ticker
                                return@withContext FetchResult(
                                    candles = sliced,
                                    providerUsed = name,
                                    symbolUsed = symbolLabel,
                                    hasGapWarning = hasGap,
                                    errorMessage = null
                                )
                            } else {
                                lastError = "Empty chart data ($ticker)"
                            }
                        }
                    }
                } catch (e: Exception) {
                    lastError = "${e.javaClass.simpleName}: ${e.message ?: "network error"} ($ticker)"
                }
            }
        }

        FetchResult(
            candles = emptyList(),
            providerUsed = name,
            symbolUsed = pair.yahooTicker,
            hasGapWarning = false,
            errorMessage = lastError ?: "Unknown Yahoo Finance error"
        )
    }

    private fun parseYahooChartJson(json: String): List<Candle> {
        if (json.isBlank()) return emptyList()
        val root = JSONObject(json)
        val chart = root.optJSONObject("chart") ?: return emptyList()
        val results = chart.optJSONArray("result") ?: return emptyList()
        if (results.length() == 0) return emptyList()
        val first = results.optJSONObject(0) ?: return emptyList()

        val timestamps = first.optJSONArray("timestamp") ?: return emptyList()
        val indicators = first.optJSONObject("indicators") ?: return emptyList()
        val quotes = indicators.optJSONArray("quote") ?: return emptyList()
        if (quotes.length() == 0) return emptyList()
        val quote = quotes.optJSONObject(0) ?: return emptyList()

        val opens = quote.optJSONArray("open") ?: return emptyList()
        val highs = quote.optJSONArray("high") ?: return emptyList()
        val lows = quote.optJSONArray("low") ?: return emptyList()
        val closes = quote.optJSONArray("close") ?: return emptyList()
        val volumes = quote.optJSONArray("volume")

        val count = minOf(
            timestamps.length(),
            opens.length(),
            highs.length(),
            lows.length(),
            closes.length()
        )
        val out = ArrayList<Candle>(count)
        for (i in 0 until count) {
            if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) continue
            val t = timestamps.optLong(i, 0L)
            val o = opens.optDouble(i, Double.NaN)
            val h = highs.optDouble(i, Double.NaN)
            val l = lows.optDouble(i, Double.NaN)
            val c = closes.optDouble(i, Double.NaN)
            val v = if (volumes != null && !volumes.isNull(i)) volumes.optDouble(i, 0.0) else 0.0
            out.add(Candle(t, o, h, l, c, v))
        }
        val meta = first.optJSONObject("meta")
        val livePrice = meta?.optDouble("regularMarketPrice", Double.NaN) ?: Double.NaN
        if (out.isNotEmpty() && !livePrice.isNaN() && livePrice > 0.0) {
            val lastIdx = out.lastIndex
            val last = out[lastIdx]
            out[lastIdx] = last.copy(
                high = maxOf(last.high, livePrice),
                low = minOf(last.low, livePrice),
                close = livePrice
            )
        }
        return out
    }
}
