package com.example

import com.example.core.AppConfig
import com.example.core.TimeUtils
import com.example.data.model.Candle
import com.example.data.model.Direction
import com.example.data.model.PairCatalog
import com.example.data.model.PlanStatus
import com.example.data.model.PlanType
import com.example.data.model.Timeframe
import com.example.data.remote.CandleSanitizer
import com.example.domain.AnalysisEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AnalysisEngineTest {

    private fun syntheticTrendingCandles(count: Int, startPrice: Double = 1.0800): List<Candle> {
        val baseTime = 1767000000L // Deterministic UTC base
        var price = startPrice
        return List(count) { i ->
            val step = if (i % 5 == 0) -0.0002 else 0.00035
            val open = price
            val close = price + step
            val high = maxOf(open, close) + 0.0003
            val low = minOf(open, close) - 0.0002
            price = close
            Candle(baseTime + i * 900L, open, high, low, close, 0.0)
        }
    }

    @Test
    fun `no look-ahead - plan at candle N ignores future candles`() {
        val pair = PairCatalog.byCode("EURUSD")
        val cfg = AppConfig()
        val series = syntheticTrendingCandles(120)
        val higher = syntheticTrendingCandles(80)

        val planA = AnalysisEngine.buildForexPlan(
            pair = pair,
            planType = PlanType.SCALP,
            tradeCandles = series.subList(0, 80),
            higherTfCandles = higher,
            config = cfg
        )
        // Mutate future candles drastically after index 79
        val mutatedSeries = series.mapIndexed { idx, c ->
            if (idx >= 80) c.copy(open = 2.0, high = 2.5, low = 1.9, close = 2.4) else c
        }
        val planB = AnalysisEngine.buildForexPlan(
            pair = pair,
            planType = PlanType.SCALP,
            tradeCandles = mutatedSeries.subList(0, 80),
            higherTfCandles = higher,
            config = cfg
        )

        assertNotNull(planA)
        assertNotNull(planB)
        assertEquals(planA!!.score, planB!!.score)
        assertEquals(planA.entry, planB.entry, 1e-9)
        assertEquals(planA.stop, planB.stop, 1e-9)
        assertEquals(planA.target1, planB.target1, 1e-9)
        assertEquals(planA.direction, planB.direction)
    }

    @Test
    fun `conservative same-candle rule counts stop and target touch as stopped`() {
        val pair = PairCatalog.byCode("EURUSD")
        val cfg = AppConfig()
        val series = syntheticTrendingCandles(90)
        val plan = AnalysisEngine.buildForexPlan(
            pair = pair,
            planType = PlanType.SCALP,
            tradeCandles = series,
            higherTfCandles = series,
            config = cfg
        )!!.copy(
            direction = Direction.BUY,
            isWaitForPullback = false,
            entry = 1.0850,
            stop = 1.0820,
            target1 = 1.0900,
            target2 = 1.0930
        )

        val wildCandle = Candle(
            timeUtcSec = plan.candleTimeUtcSec + 900L,
            open = 1.0850,
            high = 1.0950, // Hits TP1 and TP2
            low = 1.0800,  // Also hits Stop
            close = 1.0910
        )

        val status = AnalysisEngine.evaluatePlanStatus(plan, listOf(wildCandle))
        val (simStatus, simR) = AnalysisEngine.simulateForexOutcomeR(plan, listOf(wildCandle), 0.00015)

        assertEquals(PlanStatus.STOPPED, status)
        assertEquals(PlanStatus.STOPPED, simStatus)
        assertTrue("Expected negative R <= -1.0 when stopped", simR <= -1.0)
    }

    @Test
    fun `fixed time break-even rate at 85 percent payout is around 54_05 percent`() {
        val cfg = AppConfig(fixedTimePayoutPercent = 85.0)
        assertEquals(54.054, cfg.breakEvenWinRatePct(), 0.05)
    }

    @Test
    fun `candle sanitizer removes invalid rows and duplicates`() {
        val raw = listOf(
            Candle(1000L, 1.10, 1.12, 1.09, 1.11),
            Candle(1000L, 1.10, 1.13, 1.09, 1.12), // Duplicate timestamp
            Candle(1900L, 0.0, 1.12, 1.09, 1.11),  // Zero open
            Candle(2800L, Double.NaN, 1.12, 1.09, 1.11), // NaN
            Candle(3700L, 1.11, 1.10, 1.12, 1.11), // High < Low
            Candle(900L, 1.09, 1.11, 1.08, 1.10)   // Out of order
        )
        val (clean, _) = CandleSanitizer.sanitize(raw, Timeframe.M15)
        assertEquals(2, clean.size)
        assertEquals(900L, clean[0].timeUtcSec)
        assertEquals(1000L, clean[1].timeUtcSec)
    }

    @Test
    fun `forex market hours detect friday close and midweek open`() {
        val utc = TimeZone.getTimeZone("UTC")
        val fridayClosed = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 25, 22, 0, 0) // Friday 22:00 UTC
        }.timeInMillis / 1000L
        val wednesdayOpen = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 23, 14, 0, 0) // Wednesday 14:00 UTC
        }.timeInMillis / 1000L

        assertTrue(TimeUtils.isForexMarketClosed(fridayClosed))
        assertFalse(TimeUtils.isForexMarketClosed(wednesdayOpen))
    }

    @Test
    fun `ultra strict filter rejects plans missing confluence or validated status`() {
        val pair = PairCatalog.byCode("EURUSD")
        val cfg = AppConfig()
        val series = syntheticTrendingCandles(100)
        val base = AnalysisEngine.buildForexPlan(pair, PlanType.SCALP, series, series, cfg)!!
        val perfectBreakdown = base.breakdown.copy(
            trend = 28,
            momentum = 18,
            structure = 22,
            strength = 12,
            session = 8,
            trendPositive = true,
            momentumPositive = true,
            structurePositive = true,
            strengthPositive = true,
            sessionPositive = true
        )
        val passing = base.copy(
            direction = Direction.BUY,
            tier = com.example.data.model.SetupTier.SETUP,
            isNotValidated = false,
            score = 88,
            adxValue = 28.0,
            higherTfTrend = com.example.data.model.TrendBias.BULLISH,
            breakdown = perfectBreakdown,
            rr1 = 1.6
        )
        assertTrue(AnalysisEngine.passesUltraStrictFilter(passing))
        assertFalse(AnalysisEngine.passesUltraStrictFilter(passing.copy(score = 79)))
        assertFalse(AnalysisEngine.passesUltraStrictFilter(passing.copy(adxValue = 24.0)))
        assertFalse(AnalysisEngine.passesUltraStrictFilter(passing.copy(isNotValidated = true)))
        assertFalse(AnalysisEngine.passesUltraStrictFilter(passing.copy(rr1 = 1.4)))
        assertFalse(AnalysisEngine.passesUltraStrictFilter(passing.copy(higherTfTrend = com.example.data.model.TrendBias.BEARISH)))
        assertFalse(AnalysisEngine.passesUltraStrictFilter(passing.copy(breakdown = perfectBreakdown.copy(sessionPositive = false))))
    }

    @Test
    fun `timeframe adapters enforce crypto only for S1 and support M1 and M30`() {
        val client = okhttp3.OkHttpClient()
        val yahoo = com.example.data.remote.YahooFinanceAdapter(client)
        val binance = com.example.data.remote.BinanceAdapter(client)
        val eurusd = PairCatalog.byCode("EURUSD")
        val btc = PairCatalog.byCode("BTCUSDT")

        assertFalse(yahoo.supports(eurusd, Timeframe.S1))
        assertTrue(yahoo.supports(eurusd, Timeframe.M1))
        assertTrue(yahoo.supports(eurusd, Timeframe.M30))
        assertFalse(yahoo.supports(btc, Timeframe.S1))

        assertTrue(binance.supports(btc, Timeframe.S1))
        assertTrue(binance.supports(btc, Timeframe.M1))
        assertTrue(binance.supports(btc, Timeframe.M30))
        assertFalse(binance.supports(eurusd, Timeframe.S1))
    }

    @Test
    fun `expanded pair catalog includes crosses metals indices and crypto`() {
        assertTrue(PairCatalog.ALL.size >= 30)
        assertEquals("GBP/JPY", PairCatalog.byCode("GBPJPY").symbol)
        assertEquals("XAG/USD", PairCatalog.byCode("XAGUSD").symbol)
        assertEquals("NAS100", PairCatalog.byCode("NAS100").symbol)
        assertEquals("SOL/USDT", PairCatalog.byCode("SOLUSDT").symbol)
        assertTrue(PairCatalog.byCode("SOLUSDT").isCrypto)
    }
}

