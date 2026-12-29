package com.example.data.remote

import com.example.data.model.Candle
import com.example.data.model.FetchResult
import com.example.data.model.MarketPair
import com.example.data.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Priority 2 keyless fallback provider: Stooq CSV (daily candles).
 */
class StooqCsvAdapter(
    private val client: OkHttpClient
) : DataAdapter {

    override val name: String = "Stooq CSV"

    override fun supports(pair: MarketPair, timeframe: Timeframe): Boolean {
        return !pair.isCrypto && timeframe == Timeframe.D1
    }

    override suspend fun getCandles(
        pair: MarketPair,
        timeframe: Timeframe,
        limit: Int
    ): FetchResult = withContext(Dispatchers.IO) {
        val url = "https://stooq.com/q/d/l/?s=${pair.stooqSymbol}&i=d"
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext FetchResult(
                        candles = emptyList(),
                        providerUsed = name,
                        symbolUsed = pair.stooqSymbol,
                        hasGapWarning = false,
                        errorMessage = "HTTP ${response.code}"
                    )
                }
                val csv = response.body?.string().orEmpty()
                val raw = parseCsv(csv)
                val (sanitized, hasGap) = CandleSanitizer.sanitize(raw, timeframe)
                val sliced = if (sanitized.size > limit) sanitized.takeLast(limit) else sanitized
                FetchResult(
                    candles = sliced,
                    providerUsed = name,
                    symbolUsed = pair.stooqSymbol,
                    hasGapWarning = hasGap,
                    errorMessage = if (sliced.isEmpty()) "No valid CSV rows" else null
                )
            }
        } catch (e: Exception) {
            FetchResult(
                candles = emptyList(),
                providerUsed = name,
                symbolUsed = pair.stooqSymbol,
                hasGapWarning = false,
                errorMessage = "${e.javaClass.simpleName}: ${e.message ?: "network error"}"
            )
        }
    }

    private fun parseCsv(csv: String): List<Candle> {
        if (csv.isBlank()) return emptyList()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val lines = csv.lineSequence().drop(1) // Skip header: Date,Open,High,Low,Close,Volume
        val out = mutableListOf<Candle>()
        for (line in lines) {
            val parts = line.trim().split(',')
            if (parts.size < 5) continue
            val date = try {
                sdf.parse(parts[0])
            } catch (_: Exception) {
                null
            } ?: continue
            val o = parts[1].toDoubleOrNull() ?: continue
            val h = parts[2].toDoubleOrNull() ?: continue
            val l = parts[3].toDoubleOrNull() ?: continue
            val c = parts[4].toDoubleOrNull() ?: continue
            val v = parts.getOrNull(5)?.toDoubleOrNull() ?: 0.0
            out.add(Candle(date.time / 1000L, o, h, l, c, v))
        }
        return out
    }
}
