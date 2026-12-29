package com.example.domain

import com.example.core.AppConfig
import com.example.core.TimeUtils
import com.example.data.model.BacktestBreakdownItem
import com.example.data.model.Candle
import com.example.data.model.Direction
import com.example.data.model.FixedExpiry
import com.example.data.model.FixedTimeBacktestStats
import com.example.data.model.ForexBacktestStats
import com.example.data.model.MarketPair
import com.example.data.model.PlanStatus
import com.example.data.model.PlanType
import com.example.data.model.SetupTier
import kotlin.math.max

/**
 * Pure Kotlin candle-by-candle backtest engine (strictly no look-ahead).
 * Replays accumulated history using the exact same rules as live analysis.
 */
object BacktestEngine {

    private data class SimForexTrade(
        val pairCode: String,
        val planType: PlanType,
        val scoreBucket: String,
        val sessionId: String,
        val status: PlanStatus,
        val rResult: Double,
        val timeUtcSec: Long
    )

    private data class SimFixedTrade(
        val pairCode: String,
        val expiry: FixedExpiry,
        val scoreBucket: String,
        val outcome: Int, // 1 = win, -1 = loss, 0 = tie
        val timeUtcSec: Long
    )

    fun runForexBacktest(
        pairs: List<MarketPair>,
        candlesByPairTf: Map<Pair<String, String>, List<Candle>>,
        config: AppConfig
    ): Map<String, ForexBacktestStats> {
        val allTrades = mutableListOf<SimForexTrade>()

        for (pair in pairs) {
            val spread = config.spreadFor(pair.code)
            for (planType in PlanType.entries) {
                val tradeCandles = candlesByPairTf[pair.code to planType.tradeTf.code].orEmpty()
                val higherCandles = candlesByPairTf[pair.code to planType.higherTf.code].orEmpty()
                if (tradeCandles.size < 80) continue

                // Pre-slice stride to keep mobile CPU responsive while preserving honest chronological replay
                val step = when (planType) {
                    PlanType.SCALP -> 4
                    PlanType.INTRADAY -> 3
                    PlanType.SWING -> 2
                }
                val startIdx = max(55, tradeCandles.size - 450)
                var nextAllowedIdx = startIdx

                for (idx in startIdx until tradeCandles.size - 10 step step) {
                    if (idx < nextAllowedIdx) continue
                    val slice = tradeCandles.subList(0, idx + 1)
                    val plan = AnalysisEngine.buildForexPlan(
                        pair = pair,
                        planType = planType,
                        tradeCandles = slice,
                        higherTfCandles = higherCandles,
                        config = config
                    ) ?: continue

                    if (plan.tier != SetupTier.SETUP) continue

                    val future = tradeCandles.subList(idx + 1, tradeCandles.size)
                    val (status, rResult) = AnalysisEngine.simulateForexOutcomeR(
                        plan = plan,
                        futureCandles = future,
                        spreadPrice = spread,
                        expiryCandlesN = config.expiryCandlesN
                    )
                    if (status == PlanStatus.EXPIRED && rResult == 0.0) continue

                    allTrades.add(
                        SimForexTrade(
                            pairCode = pair.code,
                            planType = planType,
                            scoreBucket = scoreBucket(plan.score),
                            sessionId = plan.session.id,
                            status = status,
                            rResult = rResult,
                            timeUtcSec = plan.candleTimeUtcSec
                        )
                    )
                    nextAllowedIdx = idx + max(step, config.expiryCandlesN)
                }
            }
        }

        val sorted = allTrades.sortedBy { it.timeUtcSec }
        val now = TimeUtils.nowUtcSec()
        return buildMap {
            put("all", summarizeForex("all", sorted, now))
            for (pt in PlanType.entries) {
                put(pt.id, summarizeForex(pt.id, sorted.filter { it.planType == pt }, now))
            }
        }
    }

    private fun summarizeForex(
        modeKey: String,
        trades: List<SimForexTrade>,
        computedAt: Long
    ): ForexBacktestStats {
        if (trades.isEmpty()) {
            return ForexBacktestStats(
                modeKey = modeKey,
                totalTrades = 0,
                tp1HitPct = 0.0,
                tp2HitPct = 0.0,
                stoppedPct = 0.0,
                expiredPct = 0.0,
                avgR = 0.0,
                expectancyR = 0.0,
                maxDrawdownR = 0.0,
                longestLosingStreak = 0,
                equityCurveR = emptyList(),
                byPair = emptyList(),
                byPlanType = emptyList(),
                byScoreBucket = emptyList(),
                bySession = emptyList(),
                computedAtUtcSec = computedAt
            )
        }

        val total = trades.size
        val tp1Count = trades.count { it.status == PlanStatus.TP1_HIT || it.status == PlanStatus.TP2_HIT }
        val tp2Count = trades.count { it.status == PlanStatus.TP2_HIT }
        val stoppedCount = trades.count { it.status == PlanStatus.STOPPED }
        val expiredCount = trades.count { it.status == PlanStatus.EXPIRED }
        val avgR = trades.map { it.rResult }.average()

        var equity = 0.0
        var peak = 0.0
        var maxDd = 0.0
        var curLoseStreak = 0
        var maxLoseStreak = 0
        val curve = mutableListOf(0.0)

        for (t in trades) {
            equity += t.rResult
            curve.add(equity)
            if (equity > peak) peak = equity
            val dd = peak - equity
            if (dd > maxDd) maxDd = dd

            if (t.rResult < 0.0) {
                curLoseStreak++
                if (curLoseStreak > maxLoseStreak) maxLoseStreak = curLoseStreak
            } else if (t.rResult > 0.0) {
                curLoseStreak = 0
            }
        }

        fun breakdown(groupFn: (SimForexTrade) -> String): List<BacktestBreakdownItem> {
            return trades.groupBy(groupFn)
                .map { (k, list) ->
                    val wr = list.count { it.rResult > 0.0 }.toDouble() / list.size * 100.0
                    val exp = list.map { it.rResult }.average()
                    BacktestBreakdownItem(key = k, trades = list.size, winRatePct = wr, expectancyR = exp, avgR = exp)
                }
                .sortedByDescending { it.trades }
        }

        return ForexBacktestStats(
            modeKey = modeKey,
            totalTrades = total,
            tp1HitPct = tp1Count.toDouble() / total * 100.0,
            tp2HitPct = tp2Count.toDouble() / total * 100.0,
            stoppedPct = stoppedCount.toDouble() / total * 100.0,
            expiredPct = expiredCount.toDouble() / total * 100.0,
            avgR = avgR,
            expectancyR = avgR,
            maxDrawdownR = maxDd,
            longestLosingStreak = maxLoseStreak,
            equityCurveR = curve,
            byPair = breakdown { it.pairCode },
            byPlanType = breakdown { it.planType.id },
            byScoreBucket = breakdown { it.scoreBucket },
            bySession = breakdown { it.sessionId },
            computedAtUtcSec = computedAt
        )
    }

    fun runFixedTimeBacktest(
        pairs: List<MarketPair>,
        candlesByPairTf: Map<Pair<String, String>, List<Candle>>,
        config: AppConfig
    ): Map<String, FixedTimeBacktestStats> {
        val payoutDecimal = (config.fixedTimePayoutPercent / 100.0).coerceAtLeast(0.01)
        val allTrades = mutableListOf<SimFixedTrade>()

        for (pair in pairs) {
            for (expiry in FixedExpiry.entries) {
                val analysisCandles = candlesByPairTf[pair.code to expiry.analysisTf.code].orEmpty()
                val higherCandles = candlesByPairTf[pair.code to expiry.higherTf.code].orEmpty()
                val barsToExpiry = (expiry.minutes * 60L / expiry.analysisTf.intervalSeconds).toInt().coerceAtLeast(1)
                if (analysisCandles.size < 90 + barsToExpiry) continue

                val startIdx = max(65, analysisCandles.size - 400)
                val step = max(2, barsToExpiry)
                for (idx in startIdx until analysisCandles.size - barsToExpiry step step) {
                    val slice = analysisCandles.subList(0, idx + 1)
                    val signal = AnalysisEngine.buildFixedTimeSignal(
                        pair = pair,
                        expiry = expiry,
                        analysisCandles = slice,
                        higherTfCandles = higherCandles,
                        config = config
                    ) ?: continue

                    val entryPrice = analysisCandles[idx].close
                    val expiryPrice = analysisCandles[idx + barsToExpiry].close
                    val outcome = when {
                        expiryPrice == entryPrice -> 0
                        signal.direction == Direction.BUY && expiryPrice > entryPrice -> 1
                        signal.direction == Direction.SELL && expiryPrice < entryPrice -> 1
                        else -> -1
                    }
                    allTrades.add(
                        SimFixedTrade(
                            pairCode = pair.code,
                            expiry = expiry,
                            scoreBucket = scoreBucket(signal.score),
                            outcome = outcome,
                            timeUtcSec = signal.candleTimeUtcSec
                        )
                    )
                }
            }
        }

        val now = TimeUtils.nowUtcSec()
        return buildMap {
            put("all", summarizeFixed("all", allTrades, payoutDecimal, now))
            for (ex in FixedExpiry.entries) {
                put(ex.id, summarizeFixed(ex.id, allTrades.filter { it.expiry == ex }, payoutDecimal, now))
            }
        }
    }

    private fun summarizeFixed(
        expiryKey: String,
        trades: List<SimFixedTrade>,
        payoutDecimal: Double,
        computedAt: Long
    ): FixedTimeBacktestStats {
        if (trades.isEmpty()) {
            return FixedTimeBacktestStats(
                expiryKey = expiryKey,
                totalTrades = 0,
                wins = 0,
                losses = 0,
                ties = 0,
                winRatePct = 0.0,
                expectancyAtPayout = 0.0,
                byPair = emptyList(),
                byScoreBucket = emptyList(),
                computedAtUtcSec = computedAt
            )
        }
        val wins = trades.count { it.outcome == 1 }
        val losses = trades.count { it.outcome == -1 }
        val ties = trades.count { it.outcome == 0 }
        val decisive = (wins + losses).coerceAtLeast(1)
        val wr = wins.toDouble() / decisive * 100.0
        val winProb = wins.toDouble() / decisive
        val expectancy = winProb * payoutDecimal - (1.0 - winProb)

        fun breakdown(groupFn: (SimFixedTrade) -> String): List<BacktestBreakdownItem> {
            return trades.groupBy(groupFn)
                .map { (k, list) ->
                    val w = list.count { it.outcome == 1 }
                    val l = list.count { it.outcome == -1 }
                    val d = (w + l).coerceAtLeast(1)
                    val p = w.toDouble() / d
                    val exp = p * payoutDecimal - (1.0 - p)
                    BacktestBreakdownItem(key = k, trades = list.size, winRatePct = p * 100.0, expectancyR = exp, avgR = exp)
                }
                .sortedByDescending { it.trades }
        }

        return FixedTimeBacktestStats(
            expiryKey = expiryKey,
            totalTrades = trades.size,
            wins = wins,
            losses = losses,
            ties = ties,
            winRatePct = wr,
            expectancyAtPayout = expectancy,
            byPair = breakdown { it.pairCode },
            byScoreBucket = breakdown { it.scoreBucket },
            computedAtUtcSec = computedAt
        )
    }

    private fun scoreBucket(score: Int): String = when {
        score >= 85 -> "85-100"
        score >= 75 -> "75-84"
        score >= 70 -> "70-74"
        else -> "55-69"
    }
}
