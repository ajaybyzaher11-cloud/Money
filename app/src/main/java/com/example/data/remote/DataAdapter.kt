package com.example.data.remote

import com.example.data.model.Candle
import com.example.data.model.FetchResult
import com.example.data.model.MarketPair
import com.example.data.model.Timeframe
import kotlin.math.abs

/**
 * Swappable keyless data provider interface.
 * Adding a new provider never requires modifying analysis or UI code.
 */
interface DataAdapter {
    val name: String
    fun supports(pair: MarketPair, timeframe: Timeframe): Boolean
    suspend fun getCandles(pair: MarketPair, timeframe: Timeframe, limit: Int = 500): FetchResult
}

/**
 * Shared candle validation and resampling helpers (zero/NaN drop, sort, dedupe, gap flag).
 */
object CandleSanitizer {
    fun sanitize(raw: List<Candle>, timeframe: Timeframe): Pair<List<Candle>, Boolean> {
        val cleaned = raw
            .filter { c ->
                c.timeUtcSec > 0L &&
                    c.open.isFinite() && c.high.isFinite() && c.low.isFinite() && c.close.isFinite() &&
                    c.open > 0.0 && c.high > 0.0 && c.low > 0.0 && c.close > 0.0 &&
                    c.high >= c.low &&
                    c.high >= c.open && c.high >= c.close &&
                    c.low <= c.open && c.low <= c.close
            }
            .associateBy { it.timeUtcSec }
            .values
            .sortedBy { it.timeUtcSec }

        var hasGap = false
        val maxExpectedGap = timeframe.intervalSeconds * 3L
        // Allow normal weekend gaps on intraday forex (~50 hours) without false alarms
        for (i in 1 until cleaned.size) {
            val delta = cleaned[i].timeUtcSec - cleaned[i - 1].timeUtcSec
            val isWeekendJump = timeframe.intervalSeconds <= 14400L && delta in 160000L..216000L
            if (delta > maxExpectedGap && !isWeekendJump && timeframe.intervalSeconds < 86400L) {
                hasGap = true
                break
            } else if (timeframe == Timeframe.D1 && delta > 86400L * 5L) {
                hasGap = true
                break
            }
        }
        return cleaned to hasGap
    }

    /**
     * Resamples base candles (e.g., H1 -> H4, or D1 -> W1) without any look-ahead.
     */
    fun resample(
        source: List<Candle>,
        bucketFn: (Long) -> Long
    ): List<Candle> {
        if (source.isEmpty()) return emptyList()
        return source
            .sortedBy { it.timeUtcSec }
            .groupBy { bucketFn(it.timeUtcSec) }
            .entries
            .sortedBy { it.key }
            .mapNotNull { (bucketTime, group) ->
                if (group.isEmpty()) return@mapNotNull null
                Candle(
                    timeUtcSec = bucketTime,
                    open = group.first().open,
                    high = group.maxOf { it.high },
                    low = group.minOf { it.low },
                    close = group.last().close,
                    volume = group.sumOf { if (it.volume.isFinite() && it.volume >= 0) it.volume else 0.0 }
                )
            }
    }

    fun isAlmostEqual(a: Double, b: Double, tol: Double = 1e-9): Boolean = abs(a - b) <= tol
}
