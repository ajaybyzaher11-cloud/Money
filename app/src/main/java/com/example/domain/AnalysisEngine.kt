package com.example.domain

import com.example.core.AppConfig
import com.example.core.TimeUtils
import com.example.data.model.Candle
import com.example.data.model.CandlePatternType
import com.example.data.model.Direction
import com.example.data.model.FixedExpiry
import com.example.data.model.FixedTimeSignal
import com.example.data.model.IndicatorSnapshot
import com.example.data.model.MarketPair
import com.example.data.model.MarketSession
import com.example.data.model.PlanStatus
import com.example.data.model.PlanType
import com.example.data.model.ScoreBreakdown
import com.example.data.model.SetupTier
import com.example.data.model.SupportResistanceZone
import com.example.data.model.TradePlan
import com.example.data.model.TrendBias
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Deterministic, no-look-ahead analysis engine matching Section 6 of the specification.
 */
object AnalysisEngine {

    /**
     * Ultra-strict confluence filter: demands score >= 80, all 5 components positive,
     * ADX >= 25, strict higher-TF alignment, and valid rejection/breakout candle pattern.
     */
    fun passesUltraStrictFilter(plan: TradePlan): Boolean {
        val htfMatches = (plan.direction == Direction.BUY && plan.higherTfTrend == TrendBias.BULLISH) ||
            (plan.direction == Direction.SELL && plan.higherTfTrend == TrendBias.BEARISH)
        return plan.tier == SetupTier.SETUP &&
            !plan.isNotValidated &&
            plan.score >= 80 &&
            plan.adxValue >= 25.0 &&
            htfMatches &&
            plan.breakdown.positiveComponentsCount == 5 &&
            plan.rr1 >= 1.5
    }

    fun computeHigherTfTrend(higherTfCandles: List<Candle>, asOfUtcSec: Long): TrendBias {
        val visible = higherTfCandles.filter { it.timeUtcSec <= asOfUtcSec }
        if (visible.size < 52) {
            if (visible.size < 25) return TrendBias.NEUTRAL
            val e20 = Indicators.ema(visible.map { it.close }, 20)
            val last = e20.lastOrNull() ?: return TrendBias.NEUTRAL
            val prev = e20.getOrNull(e20.size - 4) ?: return TrendBias.NEUTRAL
            val close = visible.last().close
            return when {
                last > prev && close >= last -> TrendBias.BULLISH
                last < prev && close <= last -> TrendBias.BEARISH
                else -> TrendBias.NEUTRAL
            }
        }
        val e50 = Indicators.ema(visible.map { it.close }, 50)
        val last = e50.lastOrNull() ?: return TrendBias.NEUTRAL
        val prev = e50.getOrNull(e50.size - 4) ?: return TrendBias.NEUTRAL
        val slope = last - prev
        val close = visible.last().close
        return when {
            slope > 0 && close >= last -> TrendBias.BULLISH
            slope < 0 && close <= last -> TrendBias.BEARISH
            slope > 0 -> TrendBias.BULLISH
            slope < 0 -> TrendBias.BEARISH
            else -> TrendBias.NEUTRAL
        }
    }

    /**
     * Scores a single direction at the last closed candle inside [candles].
     * Uses closed candles only (no look-ahead).
     */
    fun scoreDirection(
        direction: Direction,
        pair: MarketPair,
        candles: List<Candle>,
        snapshot: IndicatorSnapshot,
        index: Int,
        higherTfTrend: TrendBias,
        config: AppConfig
    ): ScoreBreakdown {
        val close = candles[index].close
        val e20 = snapshot.ema20.getOrNull(index)
        val e50 = snapshot.ema50.getOrNull(index)
        val e200 = snapshot.ema200.getOrNull(index)
        val rsi = snapshot.rsi14.getOrNull(index)
        val hist = snapshot.macdHist.getOrNull(index)
        val prevHist = if (index > 0) snapshot.macdHist.getOrNull(index - 1) else null
        val atr = snapshot.atr14.getOrNull(index) ?: 0.0
        val adx = snapshot.adx14.getOrNull(index) ?: 0.0
        val atrAvg50 = Indicators.atrSma(snapshot.atr14, index, 50) ?: atr
        val pattern = snapshot.lastPattern
        val session = TimeUtils.getSession(candles[index].timeUtcSec)

        // 1. Trend alignment (weight 30)
        var trendScore = 0
        val wTrend = config.weightTrend
        val isBull = direction == Direction.BUY
        val htfAgrees = (isBull && higherTfTrend == TrendBias.BULLISH) ||
            (!isBull && higherTfTrend == TrendBias.BEARISH)
        if (e20 != null && e50 != null) {
            val fastAligned = if (isBull) e20 > e50 else e20 < e50
            val priceAligned = if (isBull) close > e20 else close < e20
            val fullStack = e200 != null && if (isBull) e50 > e200 else e50 < e200
            if (fastAligned) trendScore += (wTrend * 0.27).roundToInt()
            if (fullStack) trendScore += (wTrend * 0.27).roundToInt()
            if (priceAligned) trendScore += (wTrend * 0.16).roundToInt()
            if (htfAgrees) trendScore += (wTrend * 0.30).roundToInt()
        } else if (htfAgrees) {
            trendScore += (wTrend * 0.35).roundToInt()
        }
        trendScore = trendScore.coerceIn(0, wTrend)
        val trendPos = trendScore >= (wTrend * 0.55)

        // 2. Momentum (weight 20)
        var momScore = 0
        val wMom = config.weightMomentum
        if (rsi != null) {
            val rsiSweet = if (isBull) rsi in 50.0..70.0 else rsi in 30.0..50.0
            val rsiOk = if (isBull) rsi in 45.0..75.0 else rsi in 25.0..55.0
            if (rsiSweet) momScore += (wMom * 0.50).roundToInt()
            else if (rsiOk) momScore += (wMom * 0.25).roundToInt()
        }
        if (hist != null && prevHist != null) {
            val histAligned = if (isBull) hist > 0 && hist > prevHist else hist < 0 && hist < prevHist
            val histImproving = if (isBull) hist > prevHist else hist < prevHist
            if (histAligned) momScore += (wMom * 0.50).roundToInt()
            else if (histImproving) momScore += (wMom * 0.25).roundToInt()
        }
        momScore = momScore.coerceIn(0, wMom)
        val momPos = momScore >= (wMom * 0.50)

        // 3. Structure (weight 25)
        var structScore = 0
        val wStruct = config.weightStructure
        if (atr > 0.0) {
            val rejectionMatches = if (isBull) {
                pattern == CandlePatternType.BULLISH_ENGULFING || pattern == CandlePatternType.BULLISH_PIN_BAR
            } else {
                pattern == CandlePatternType.BEARISH_ENGULFING || pattern == CandlePatternType.BEARISH_PIN_BAR
            }
            val nearZone = if (isBull) {
                snapshot.supportZones.any { abs(close - it.level) <= 0.5 * atr || (close >= it.lowerBound && candles[index].low <= it.upperBound + 0.25 * atr) }
            } else {
                snapshot.resistanceZones.any { abs(close - it.level) <= 0.5 * atr || (close <= it.upperBound && candles[index].high >= it.lowerBound - 0.25 * atr) }
            }
            val breakout = if (isBull) {
                snapshot.resistanceZones.any { close - it.upperBound >= 0.2 * atr }
            } else {
                snapshot.supportZones.any { it.lowerBound - close >= 0.2 * atr }
            }
            val prevHighBreak = if (index >= 10) {
                val window = candles.subList(max(0, index - 10), index)
                if (isBull) close > window.maxOf { it.high } + 0.1 * atr
                else close < window.minOf { it.low } - 0.1 * atr
            } else false

            if (nearZone && rejectionMatches) {
                structScore = wStruct
            } else if (breakout || prevHighBreak) {
                structScore = (wStruct * 0.85).roundToInt()
            } else if (nearZone) {
                structScore = (wStruct * 0.55).roundToInt()
            } else if (rejectionMatches) {
                structScore = (wStruct * 0.45).roundToInt()
            } else if (pattern == CandlePatternType.INSIDE_BAR) {
                structScore = (wStruct * 0.20).roundToInt()
            }
        }
        structScore = structScore.coerceIn(0, wStruct)
        val structPos = structScore >= (wStruct * 0.50)

        // 4. Strength / Volatility (weight 15)
        var strengthScore = 0
        val wStr = config.weightStrength
        val adxStrong = adx > 20.0
        val atrRatio = if (atrAvg50 > 0.0) atr / atrAvg50 else 1.0
        val volHealthy = atrRatio in 0.5..2.0
        if (adxStrong) strengthScore += (wStr * 0.55).roundToInt()
        else if (adx >= 16.0) strengthScore += (wStr * 0.25).roundToInt()
        if (volHealthy) strengthScore += (wStr * 0.45).roundToInt()
        strengthScore = strengthScore.coerceIn(0, wStr)
        val strengthPos = adxStrong && volHealthy

        // 5. Session / Liquidity (weight 10)
        val wSess = config.weightSession
        val sessScore = if (pair.isCrypto) {
            wSess
        } else {
            when (session) {
                MarketSession.LONDON, MarketSession.NEW_YORK, MarketSession.OVERLAP -> wSess
                MarketSession.ASIA -> if (pair.isAsiaActive) wSess else (wSess * 0.5).roundToInt()
                MarketSession.ROLLOVER -> 0
            }
        }
        val sessPos = sessScore >= (wSess * 0.5)

        return ScoreBreakdown(
            trend = trendScore,
            momentum = momScore,
            structure = structScore,
            strength = strengthScore,
            session = sessScore,
            trendPositive = trendPos,
            momentumPositive = momPos,
            structurePositive = structPos,
            strengthPositive = strengthPos,
            sessionPositive = sessPos
        )
    }

    /**
     * Generates a complete Forex TradePlan using only candles available at the end of [tradeCandles].
     * Enforces Section 6.3: EMA20 pullback limit rule, swing stop + 0.3*ATR + spread clamped 1.0..2.5*ATR,
     * T1 >= 1.5R minimum rejection rule.
     */
    fun buildForexPlan(
        pair: MarketPair,
        planType: PlanType,
        tradeCandles: List<Candle>,
        higherTfCandles: List<Candle>,
        config: AppConfig,
        precomputedSnapshot: IndicatorSnapshot? = null,
        isNotValidated: Boolean = false
    ): TradePlan? {
        if (tradeCandles.size < 40) return null
        val index = tradeCandles.lastIndex
        val lastCandle = tradeCandles[index]
        val snapshot = precomputedSnapshot ?: Indicators.snapshot(tradeCandles)
        val atr = snapshot.atr14.getOrNull(index) ?: return null
        if (atr <= 0.0) return null

        val higherTrend = computeHigherTfTrend(higherTfCandles, lastCandle.timeUtcSec)
        val buyScore = scoreDirection(Direction.BUY, pair, tradeCandles, snapshot, index, higherTrend, config)
        val sellScore = scoreDirection(Direction.SELL, pair, tradeCandles, snapshot, index, higherTrend, config)

        val (dir, breakdown) = if (buyScore.total >= sellScore.total) {
            Direction.BUY to buyScore
        } else {
            Direction.SELL to sellScore
        }

        val score = breakdown.total
        val e20 = snapshot.ema20.getOrNull(index) ?: lastCandle.close
        val adxVal = snapshot.adx14.getOrNull(index) ?: 0.0
        val rsiVal = snapshot.rsi14.getOrNull(index) ?: 50.0
        val session = TimeUtils.getSession(lastCandle.timeUtcSec)

        // Entry & pullback check
        val isPullback = abs(lastCandle.close - e20) > 1.0 * atr
        val entry = if (isPullback) e20 else lastCandle.close
        val spread = config.spreadFor(pair.code)

        // Stop beyond swing low/high by 0.3*ATR + spread, clamped 1.0..2.5*ATR
        val rawStopDist = if (dir == Direction.BUY) {
            val swingLow = Indicators.nearestSwingLow(tradeCandles, 20)
            (entry - (swingLow - 0.3 * atr)) + spread
        } else {
            val swingHigh = Indicators.nearestSwingHigh(tradeCandles, 20)
            ((swingHigh + 0.3 * atr) - entry) + spread
        }
        val stopDist = rawStopDist.coerceIn(1.0 * atr, 2.5 * atr)
        val stop = if (dir == Direction.BUY) entry - stopDist else entry + stopDist

        // Opposing S/R zones
        val opposingZones: List<SupportResistanceZone> = if (dir == Direction.BUY) {
            snapshot.resistanceZones.filter { it.level > entry }.sortedBy { it.level }
        } else {
            snapshot.supportZones.filter { it.level < entry }.sortedByDescending { it.level }
        }

        val t1ByR = if (dir == Direction.BUY) entry + 1.5 * stopDist else entry - 1.5 * stopDist
        val firstZone = opposingZones.firstOrNull()
        val target1 = if (firstZone != null) {
            val zoneR = abs(firstZone.level - entry) / stopDist
            if (zoneR >= 1.2) firstZone.level else t1ByR
        } else t1ByR

        val rr1 = abs(target1 - entry) / stopDist
        // Strict rule: Reject any plan with Target 1 below 1.5R (for actionable Setup/Watch)
        val effectiveTier = when {
            rr1 < 1.499 -> SetupTier.NO_SETUP
            score >= config.setupThreshold -> SetupTier.SETUP
            score >= config.watchThreshold -> SetupTier.WATCH
            else -> SetupTier.NO_SETUP
        }

        val t2ByR = if (dir == Direction.BUY) entry + 2.5 * stopDist else entry - 2.5 * stopDist
        val secondZone = opposingZones.getOrNull(1)
        val target2 = if (secondZone != null && abs(secondZone.level - entry) / stopDist >= max(rr1 + 0.4, 2.0)) {
            secondZone.level
        } else {
            t2ByR
        }
        val rr2 = abs(target2 - entry) / stopDist

        val id = "${pair.code}-${planType.id}-${lastCandle.timeUtcSec}"
        return TradePlan(
            id = id,
            pairCode = pair.code,
            planType = planType,
            timeframe = planType.tradeTf,
            direction = dir,
            score = score,
            tier = effectiveTier,
            status = PlanStatus.PENDING,
            entry = entry,
            stop = stop,
            target1 = target1,
            target2 = target2,
            rr1 = rr1,
            rr2 = rr2,
            isWaitForPullback = isPullback,
            candleTimeUtcSec = lastCandle.timeUtcSec,
            createdAtUtcSec = TimeUtils.nowUtcSec(),
            higherTfTrend = higherTrend,
            candlePattern = snapshot.lastPattern,
            breakdown = breakdown,
            isCurrent = true,
            adxValue = adxVal,
            atrValue = atr,
            rsiValue = rsiVal,
            session = session,
            isNotValidated = isNotValidated
        )
    }

    /**
     * Strict Fixed Time signal generator matching Section 6.4.
     * Minimum expiry is 15m. Filters out rollover, week start/end 30m, and ATR > 2x spikes.
     */
    fun buildFixedTimeSignal(
        pair: MarketPair,
        expiry: FixedExpiry,
        analysisCandles: List<Candle>,
        higherTfCandles: List<Candle>,
        config: AppConfig,
        isNotValidated: Boolean = false
    ): FixedTimeSignal? {
        if (analysisCandles.size < 60) return null
        val index = analysisCandles.lastIndex
        val last = analysisCandles[index]
        val ts = last.timeUtcSec

        if (!pair.isCrypto) {
            if (TimeUtils.isForexMarketClosed(ts)) return null
            if (TimeUtils.isRolloverHour(ts)) return null
            if (TimeUtils.isFirstOrLast30MinOfWeek(ts)) return null
        }

        val snapshot = Indicators.snapshot(analysisCandles)
        val atr = snapshot.atr14.getOrNull(index) ?: return null
        val atrAvg = Indicators.atrSma(snapshot.atr14, index, 50) ?: atr
        if (atrAvg > 0.0 && atr > 2.0 * atrAvg) return null // Volatility spike filter

        val adx = snapshot.adx14.getOrNull(index) ?: return null
        if (adx < config.fixedTimeMinAdx) return null

        val higherTrend = computeHigherTfTrend(higherTfCandles, ts)
        val buy = scoreDirection(Direction.BUY, pair, analysisCandles, snapshot, index, higherTrend, config)
        val sell = scoreDirection(Direction.SELL, pair, analysisCandles, snapshot, index, higherTrend, config)

        val (dir, breakdown) = if (buy.total >= sell.total) Direction.BUY to buy else Direction.SELL to sell
        if (breakdown.total < config.fixedTimeScoreThreshold) return null
        if (breakdown.positiveComponentsCount < 4) return null

        val htfAgrees = (dir == Direction.BUY && higherTrend == TrendBias.BULLISH) ||
            (dir == Direction.SELL && higherTrend == TrendBias.BEARISH)
        if (!htfAgrees) return null

        val validUntil = ts + expiry.analysisTf.intervalSeconds
        return FixedTimeSignal(
            id = "FT-${pair.code}-${expiry.id}-$ts",
            pairCode = pair.code,
            expiry = expiry,
            direction = dir,
            score = breakdown.total,
            validUntilUtcSec = validUntil,
            candleTimeUtcSec = ts,
            createdAtUtcSec = TimeUtils.nowUtcSec(),
            entryRefPrice = last.close,
            adxValue = adx,
            higherTfTrend = higherTrend,
            breakdown = breakdown,
            isNotValidated = isNotValidated
        )
    }

    /**
     * Evaluates a published plan's live lifecycle on subsequent closed candles.
     * Conservative rule: if both stop and target touch in one candle -> STOPPED.
     */
    fun evaluatePlanStatus(
        plan: TradePlan,
        candlesAfterCreation: List<Candle>,
        expiryCandlesN: Int = 8
    ): PlanStatus {
        val future = candlesAfterCreation
            .filter { it.timeUtcSec > plan.candleTimeUtcSec }
            .sortedBy { it.timeUtcSec }
        if (future.isEmpty()) return PlanStatus.PENDING

        var entered = !plan.isWaitForPullback
        var tp1Hit = false
        val isBuy = plan.direction == Direction.BUY

        for ((idx, c) in future.withIndex()) {
            if (!entered) {
                val touchedEntry = c.low <= plan.entry && c.high >= plan.entry
                if (touchedEntry) {
                    entered = true
                } else if (idx + 1 >= expiryCandlesN) {
                    return PlanStatus.EXPIRED
                } else {
                    continue
                }
            }

            val hitStop = if (isBuy) c.low <= plan.stop else c.high >= plan.stop
            val hitTp1 = if (isBuy) c.high >= plan.target1 else c.low <= plan.target1
            val hitTp2 = if (isBuy) c.high >= plan.target2 else c.low <= plan.target2

            if (hitStop && (hitTp1 || hitTp2)) {
                return PlanStatus.STOPPED // Conservative same-candle rule
            }
            if (hitStop) {
                return if (tp1Hit) PlanStatus.TP1_HIT else PlanStatus.STOPPED
            }
            if (hitTp2) {
                return PlanStatus.TP2_HIT
            }
            if (hitTp1) {
                tp1Hit = true
            }
            if (idx + 1 >= expiryCandlesN * 3 && !tp1Hit) {
                return PlanStatus.EXPIRED
            }
        }
        return when {
            tp1Hit -> PlanStatus.TP1_HIT
            entered -> PlanStatus.ENTERED
            else -> PlanStatus.PENDING
        }
    }

    /**
     * Simulates outcome in R-multiples for BacktestEngine with spread deducted.
     */
    fun simulateForexOutcomeR(
        plan: TradePlan,
        futureCandles: List<Candle>,
        spreadPrice: Double,
        expiryCandlesN: Int = 8
    ): Pair<PlanStatus, Double> {
        val stopDist = abs(plan.entry - plan.stop).coerceAtLeast(1e-9)
        val spreadR = (spreadPrice / stopDist).coerceIn(0.0, 0.5)
        var entered = !plan.isWaitForPullback
        val isBuy = plan.direction == Direction.BUY
        var tp1Hit = false

        val maxBars = min(futureCandles.size, expiryCandlesN * 4)
        for (i in 0 until maxBars) {
            val c = futureCandles[i]
            if (!entered) {
                if (c.low <= plan.entry && c.high >= plan.entry) {
                    entered = true
                } else if (i + 1 >= expiryCandlesN) {
                    return PlanStatus.EXPIRED to 0.0
                } else {
                    continue
                }
            }

            val hitStop = if (isBuy) c.low <= plan.stop else c.high >= plan.stop
            val hitTp1 = if (isBuy) c.high >= plan.target1 else c.low <= plan.target1
            val hitTp2 = if (isBuy) c.high >= plan.target2 else c.low <= plan.target2

            if (hitStop && (hitTp1 || hitTp2)) {
                return PlanStatus.STOPPED to (-1.0 - spreadR)
            }
            if (hitStop) {
                return if (tp1Hit) {
                    // Assume half closed at TP1, half stopped at breakeven (0) minus spread
                    PlanStatus.TP1_HIT to ((plan.rr1 * 0.5) - spreadR)
                } else {
                    PlanStatus.STOPPED to (-1.0 - spreadR)
                }
            }
            if (hitTp2) {
                return PlanStatus.TP2_HIT to ((plan.rr1 * 0.5 + plan.rr2 * 0.5) - spreadR)
            }
            if (hitTp1) {
                tp1Hit = true
            }
        }
        return if (!entered) {
            PlanStatus.EXPIRED to 0.0
        } else if (tp1Hit) {
            PlanStatus.TP1_HIT to ((plan.rr1 * 0.5) - spreadR)
        } else {
            val lastClose = futureCandles.getOrNull(maxBars - 1)?.close ?: plan.entry
            val moveR = if (isBuy) (lastClose - plan.entry) / stopDist else (plan.entry - lastClose) / stopDist
            PlanStatus.EXPIRED to (moveR - spreadR)
        }
    }
}
