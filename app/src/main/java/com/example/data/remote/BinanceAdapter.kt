package com.example.data.remote

import com.example.data.model.Candle
import com.example.data.model.FetchResult
import com.example.data.model.MarketPair
import com.example.data.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

/**
 * Priority 3 optional keyless provider: Binance public market-data klines (crypto pairs only).
 */
class BinanceAdapter(
    private val client: OkHttpClient
) : DataAdapter {

    override val name: String = "Binance Public"

    override fun supports(pair: MarketPair, timeframe: Timeframe): Boolean {
        return pair.isCrypto && pair.binanceSymbol != null
    }

    override suspend fun getCandles(
        pair: MarketPair,
        timeframe: Timeframe,
        limit: Int
    ): FetchResult = withContext(Dispatchers.IO) {
        val symbol = pair.binanceSymbol ?: return@withContext FetchResult(
            candles = emptyList(),
            providerUsed = name,
            symbolUsed = pair.code,
            hasGapWarning = false,
            errorMessage = "Unsupported crypto symbol"
        )
        val safeLimit = limit.coerceIn(50, 1000)
        val url = "https://api.binance.com/api/v3/klines" +
            "?symbol=$symbol&interval=${timeframe.binanceInterval}&limit=$safeLimit"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext FetchResult(
                        candles = emptyList(),
                        providerUsed = name,
                        symbolUsed = symbol,
                        hasGapWarning = false,
                        errorMessage = "HTTP ${response.code}"
                    )
                }
                val body = response.body?.string().orEmpty()
                val arr = JSONArray(body)
                val out = ArrayList<Candle>(arr.length())
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONArray(i) ?: continue
                    if (row.length() < 6) continue
                    val t = row.optLong(0, 0L) / 1000L
                    val o = row.optString(1).toDoubleOrNull() ?: continue
                    val h = row.optString(2).toDoubleOrNull() ?: continue
                    val l = row.optString(3).toDoubleOrNull() ?: continue
                    val c = row.optString(4).toDoubleOrNull() ?: continue
                    val v = row.optString(5).toDoubleOrNull() ?: 0.0
                    out.add(Candle(t, o, h, l, c, v))
                }
                val (sanitized, hasGap) = CandleSanitizer.sanitize(out, timeframe)
                FetchResult(
                    candles = sanitized,
                    providerUsed = name,
                    symbolUsed = symbol,
                    hasGapWarning = hasGap,
                    errorMessage = if (sanitized.isEmpty()) "Empty klines" else null
                )
            }
        } catch (e: Exception) {
            FetchResult(
                candles = emptyList(),
                providerUsed = name,
                symbolUsed = symbol,
                hasGapWarning = false,
                errorMessage = "${e.javaClass.simpleName}: ${e.message ?: "network error"}"
            )
        }
    }
}
