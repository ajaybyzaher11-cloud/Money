package com.example.domain

import com.example.data.model.Candle
import com.example.data.model.CandlePatternType
import com.example.data.model.IndicatorSnapshot
import com.example.data.model.SupportResistanceZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin technical indicators computed on closed candles only (zero volume dependence).
 */
object Indicators {

    fun ema(values: List<Double>, period: Int): List<Double?> {
        val result = MutableList<Double?>(values.size) { null }
        if (period <= 0 || values.size < period) return result
        var sum = 0.0
        for (i in 0 until period) sum += values[i]
        var prev = sum / period
        result[period - 1] = prev
        val k = 2.0 / (period + 1.0)
        for (i in period until values.size) {
            prev = values[i] * k + prev * (1.0 - k)
            result[i] = prev
        }
        return result
    }

    private fun emaNullable(values: List<Double?>, period: Int): List<Double?> {
        val result = MutableList<Double?>(values.size) { null }
        val firstValid = values.indexOfFirst { it != null }
        if (firstValid < 0 || values.size - firstValid < period) return result
        var sum = 0.0
        for (i in firstValid until firstValid + period) {
            sum += values[i] ?: return result
        }
        var prev = sum / period
        result[firstValid + period - 1] = prev
        val k = 2.0 / (period + 1.0)
        for (i in firstValid + period until values.size) {
            val v = values[i]
            if (v != null) {
                prev = v * k + prev * (1.0 - k)
                result[i] = prev
            } else {
                result[i] = prev
            }
        }
        return result
    }

    fun rsi(closes: List<Double>, period: Int = 14): List<Double?> {
        val result = MutableList<Double?>(closes.size) { null }
        if (closes.size <= period) return result
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val change = closes[i] - closes[i - 1]
            if (change > 0) gainSum += change else lossSum -= change
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        result[period] = computeRsi(avgGain, avgLoss)
        for (i in period + 1 until closes.size) {
            val change = closes[i] - closes[i - 1]
            val gain = if (change > 0) change else 0.0
            val loss = if (change < 0) -change else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            result[i] = computeRsi(avgGain, avgLoss)
        }
        return result
    }

    private fun computeRsi(avgGain: Double, avgLoss: Double): Double {
        if (avgLoss == 0.0) return if (avgGain == 0.0) 50.0 else 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    data class MacdResult(
        val line: List<Double?>,
        val signal: List<Double?>,
        val hist: List<Double?>
    )

    fun macd(
        closes: List<Double>,
        fast: Int = 12,
        slow: Int = 26,
        signalPeriod: Int = 9
    ): MacdResult {
        val emaFast = ema(closes, fast)
        val emaSlow = ema(closes, slow)
        val line = List(closes.size) { i ->
            val f = emaFast[i]
            val s = emaSlow[i]
            if (f != null && s != null) f - s else null
        }
        val signal = emaNullable(line, signalPeriod)
        val hist = List(closes.size) { i ->
            val l = line[i]
            val sg = signal[i]
            if (l != null && sg != null) l - sg else null
        }
        return MacdResult(line, signal, hist)
    }

    fun atr(candles: List<Candle>, period: Int = 14): List<Double?> {
        val result = MutableList<Double?>(candles.size) { null }
        if (candles.size <= period) return result
        val tr = DoubleArray(candles.size)
        tr[0] = candles[0].high - candles[0].low
        for (i in 1 until candles.size) {
            val h = candles[i].high
            val l = candles[i].low
            val pc = candles[i - 1].close
            tr[i] = max(h - l, max(abs(h - pc), abs(l - pc)))
        }
        var sum = 0.0
        for (i in 1..period) sum += tr[i]
        var prev = sum / period
        result[period] = prev
        for (i in period + 1 until candles.size) {
            prev = (prev * (period - 1) + tr[i]) / period
            result[i] = prev
        }
        return result
    }

    fun adx(candles: List<Candle>, period: Int = 14): List<Double?> {
        val result = MutableList<Double?>(candles.size) { null }
        if (candles.size <= period * 2) return result
        val tr = DoubleArray(candles.size)
        val plusDm = DoubleArray(candles.size)
        val minusDm = DoubleArray(candles.size)

        for (i in 1 until candles.size) {
            val upMove = candles[i].high - candles[i - 1].high
            val downMove = candles[i - 1].low - candles[i].low
            plusDm[i] = if (upMove > downMove && upMove > 0) upMove else 0.0
            minusDm[i] = if (downMove > upMove && downMove > 0) downMove else 0.0
            val h = candles[i].high
            val l = candles[i].low
            val pc = candles[i - 1].close
            tr[i] = max(h - l, max(abs(h - pc), abs(l - pc)))
        }

        var smoothTr = 0.0
        var smoothPlus = 0.0
        var smoothMinus = 0.0
        for (i in 1..period) {
            smoothTr += tr[i]
            smoothPlus += plusDm[i]
            smoothMinus += minusDm[i]
        }

        val dx = MutableList<Double?>(candles.size) { null }
        dx[period] = computeDx(smoothTr, smoothPlus, smoothMinus)
        for (i in period + 1 until candles.size) {
            smoothTr = smoothTr - (smoothTr / period) + tr[i]
            smoothPlus = smoothPlus - (smoothPlus / period) + plusDm[i]
            smoothMinus = smoothMinus - (smoothMinus / period) + minusDm[i]
            dx[i] = computeDx(smoothTr, smoothPlus, smoothMinus)
        }

        var dxSum = 0.0
        for (i in period until period * 2) {
            dxSum += dx[i] ?: 0.0
        }
        var prevAdx = dxSum / period
        result[period * 2 - 1] = prevAdx
        for (i in period * 2 until candles.size) {
            val curDx = dx[i] ?: prevAdx
            prevAdx = (prevAdx * (period - 1) + curDx) / period
            result[i] = prevAdx
        }
        return result
    }

    private fun computeDx(tr: Double, plusDm: Double, minusDm: Double): Double {
        if (tr <= 0.0) return 0.0
        val plusDi = 100.0 * plusDm / tr
        val minusDi = 100.0 * minusDm / tr
        val denom = plusDi + minusDi
        if (denom <= 0.0) return 0.0
        return 100.0 * abs(plusDi - minusDi) / denom
    }

    data class BollingerResult(
        val upper: List<Double?>,
        val mid: List<Double?>,
        val lower: List<Double?>
    )

    fun bollinger(closes: List<Double>, period: Int = 20, stdMult: Double = 2.0): BollingerResult {
        val upper = MutableList<Double?>(closes.size) { null }
        val mid = MutableList<Double?>(closes.size) { null }
        val lower = MutableList<Double?>(closes.size) { null }
        if (closes.size < period) return BollingerResult(upper, mid, lower)
        for (i in period - 1 until closes.size) {
            var sum = 0.0
            for (j in i - period + 1..i) sum += closes[j]
            val mean = sum / period
            var variance = 0.0
            for (j in i - period + 1..i) {
                val d = closes[j] - mean
                variance += d * d
            }
            val std = sqrt(variance / period)
            mid[i] = mean
            upper[i] = mean + stdMult * std
            lower[i] = mean - stdMult * std
        }
        return BollingerResult(upper, mid, lower)
    }

    fun atrSma(atrSeries: List<Double?>, index: Int, lookback: Int = 50): Double? {
        if (index < 0 || index >= atrSeries.size) return null
        val start = max(0, index - lookback + 1)
        var sum = 0.0
        var count = 0
        for (i in start..index) {
            val v = atrSeries[i]
            if (v != null && v > 0.0) {
                sum += v
                count++
            }
        }
        return if (count >= 10) sum / count else null
    }

    /**
     * 5-candle fractal swing highs & lows clustered within 0.25 * ATR into S/R zones.
     * Keeps 3 nearest resistance zones above and 3 nearest support zones below current close.
     */
    fun computeSupportResistance(
        candles: List<Candle>,
        atrValue: Double,
        currentClose: Double
    ): Pair<List<SupportResistanceZone>, List<SupportResistanceZone>> {
        if (candles.size < 10 || atrValue <= 0.0) return emptyList<SupportResistanceZone>() to emptyList()
        val rawLevels = mutableListOf<Double>()
        val scanStart = max(2, candles.size - 180)
        for (i in scanStart until candles.size - 2) {
            val h = candles[i].high
            val l = candles[i].low
            val isSwingHigh = h > candles[i - 1].high && h > candles[i - 2].high &&
                h >= candles[i + 1].high && h >= candles[i + 2].high
            val isSwingLow = l < candles[i - 1].low && l < candles[i - 2].low &&
                l <= candles[i + 1].low && l <= candles[i + 2].low
            if (isSwingHigh) rawLevels.add(h)
            if (isSwingLow) rawLevels.add(l)
        }
        if (rawLevels.isEmpty()) return emptyList<SupportResistanceZone>() to emptyList()

        val sorted = rawLevels.sorted()
        val clusterTol = 0.25 * atrValue
        val clusters = mutableListOf<MutableList<Double>>()
        for (lvl in sorted) {
            val lastCluster = clusters.lastOrNull()
            if (lastCluster != null && abs(lvl - lastCluster.average()) <= clusterTol) {
                lastCluster.add(lvl)
            } else {
                clusters.add(mutableListOf(lvl))
            }
        }

        val supports = mutableListOf<SupportResistanceZone>()
        val resistances = mutableListOf<SupportResistanceZone>()
        for (c in clusters) {
            val avg = c.average()
            val lo = c.minOrNull() ?: avg
            val hi = c.maxOrNull() ?: avg
            if (avg <= currentClose) {
                supports.add(SupportResistanceZone(avg, lo, hi, c.size, isResistance = false))
            } else {
                resistances.add(SupportResistanceZone(avg, lo, hi, c.size, isResistance = true))
            }
        }
        val nearestSupports = supports.sortedByDescending { it.level }.take(3)
        val nearestResistances = resistances.sortedBy { it.level }.take(3)
        return nearestSupports to nearestResistances
    }

    fun nearestSwingLow(candles: List<Candle>, lookback: Int = 20): Double {
        val start = max(0, candles.size - lookback)
        for (i in candles.size - 3 downTo max(2, start)) {
            val l = candles[i].low
            if (l <= candles[i - 1].low && l <= candles[i - 2].low &&
                l <= candles[i + 1].low && l <= candles[i + 2].low
            ) {
                return l
            }
        }
        return candles.subList(start, candles.size).minOf { it.low }
    }

    fun nearestSwingHigh(candles: List<Candle>, lookback: Int = 20): Double {
        val start = max(0, candles.size - lookback)
        for (i in candles.size - 3 downTo max(2, start)) {
            val h = candles[i].high
            if (h >= candles[i - 1].high && h >= candles[i - 2].high &&
                h >= candles[i + 1].high && h >= candles[i + 2].high
            ) {
                return h
            }
        }
        return candles.subList(start, candles.size).maxOf { it.high }
    }

    fun detectCandlePattern(candles: List<Candle>): CandlePatternType {
        if (candles.size < 2) return CandlePatternType.NONE
        val cur = candles.last()
        val prev = candles[candles.size - 2]
        val body = abs(cur.close - cur.open)
        val range = (cur.high - cur.low).coerceAtLeast(1e-9)
        val upperWick = cur.high - max(cur.open, cur.close)
        val lowerWick = min(cur.open, cur.close) - cur.low
        val prevBody = abs(prev.close - prev.open)

        // Engulfing
        if (prev.close < prev.open && cur.close > cur.open &&
            cur.close >= prev.open && cur.open <= prev.close && body > prevBody * 0.9
        ) return CandlePatternType.BULLISH_ENGULFING

        if (prev.close > prev.open && cur.close < cur.open &&
            cur.close <= prev.open && cur.open >= prev.close && body > prevBody * 0.9
        ) return CandlePatternType.BEARISH_ENGULFING

        // Pin bar / Hammer / Shooting star
        if (lowerWick >= body * 2.0 && upperWick <= range * 0.25 && body / range <= 0.35) {
            return CandlePatternType.BULLISH_PIN_BAR
        }
        if (upperWick >= body * 2.0 && lowerWick <= range * 0.25 && body / range <= 0.35) {
            return CandlePatternType.BEARISH_PIN_BAR
        }

        // Inside bar
        if (cur.high <= prev.high && cur.low >= prev.low) {
            return CandlePatternType.INSIDE_BAR
        }
        return CandlePatternType.NONE
    }

    fun snapshot(candles: List<Candle>): IndicatorSnapshot {
        val closes = candles.map { it.close }
        val e20 = ema(closes, 20)
        val e50 = ema(closes, 50)
        val e200 = ema(closes, 200)
        val r14 = rsi(closes, 14)
        val m = macd(closes, 12, 26, 9)
        val a14 = atr(candles, 14)
        val adx14 = adx(candles, 14)
        val bb = bollinger(closes, 20, 2.0)
        val lastAtr = a14.lastOrNull() ?: 0.0
        val lastClose = closes.lastOrNull() ?: 0.0
        val (supports, resistances) = computeSupportResistance(candles, lastAtr, lastClose)
        val pattern = detectCandlePattern(candles)
        return IndicatorSnapshot(
            ema20 = e20,
            ema50 = e50,
            ema200 = e200,
            rsi14 = r14,
            macdLine = m.line,
            macdSignal = m.signal,
            macdHist = m.hist,
            atr14 = a14,
            adx14 = adx14,
            bbUpper = bb.upper,
            bbMid = bb.mid,
            bbLower = bb.lower,
            supportZones = supports,
            resistanceZones = resistances,
            lastPattern = pattern
        )
    }
}
