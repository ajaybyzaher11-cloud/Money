package com.example.data.repository

import com.example.core.AppConfig
import com.example.core.TimeUtils
import com.example.data.local.BacktestCacheEntity
import com.example.data.local.CandleEntity
import com.example.data.local.FixedTimeSignalEntity
import com.example.data.local.MoneyDao
import com.example.data.local.ProviderHealthEntity
import com.example.data.local.TradePlanEntity
import com.example.data.model.BacktestBreakdownItem
import com.example.data.model.Candle
import com.example.data.model.CandlePatternType
import com.example.data.model.Direction
import com.example.data.model.FixedExpiry
import com.example.data.model.FixedTimeBacktestStats
import com.example.data.model.FixedTimeSignal
import com.example.data.model.ForexBacktestStats
import com.example.data.model.MarketPair
import com.example.data.model.MarketSession
import com.example.data.model.PlanStatus
import com.example.data.model.PlanType
import com.example.data.model.ProviderHealth
import com.example.data.model.ScoreBreakdown
import com.example.data.model.SetupTier
import com.example.data.model.Timeframe
import com.example.data.model.TradePlan
import com.example.data.model.TrendBias
import com.example.data.remote.CandleSanitizer
import com.example.data.remote.DataAdapter
import com.example.domain.AnalysisEngine
import com.example.domain.BacktestEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class SyncOutcome(
    val succeededCount: Int,
    val failedCount: Int,
    val isOffline: Boolean,
    val marketClosed: Boolean
)

class MarketRepository(
    private val dao: MoneyDao,
    private val adapters: List<DataAdapter>
) {
    val plans: Flow<List<TradePlan>> = dao.observeAllPlans().map { list ->
        list.map { it.toDomain() }
    }

    val fixedSignals: Flow<List<FixedTimeSignal>> = dao.observeFixedSignals().map { list ->
        list.map { it.toDomain() }
    }

    val health: Flow<List<ProviderHealth>> = dao.observeHealth().map { list ->
        list.map { it.toDomain() }
    }

    val lastSuccessfulSync: Flow<Long?> = dao.observeLastSuccessfulSync()

    fun observeCandles(pairCode: String, tf: Timeframe): Flow<List<Candle>> =
        dao.observeCandles(pairCode, tf.code).map { list ->
            list.map { Candle(it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume) }
        }

    fun observeBacktestCache(): Flow<Pair<Map<String, ForexBacktestStats>, Map<String, FixedTimeBacktestStats>>> =
        dao.observeAllBacktestCache().map { entities ->
            val forex = mutableMapOf<String, ForexBacktestStats>()
            val fixed = mutableMapOf<String, FixedTimeBacktestStats>()
            for (e in entities) {
                try {
                    if (e.key.startsWith("forex_")) {
                        val modeKey = e.key.removePrefix("forex_")
                        forex[modeKey] = decodeForexStats(e.jsonPayload)
                    } else if (e.key.startsWith("fixed_")) {
                        val exKey = e.key.removePrefix("fixed_")
                        fixed[exKey] = decodeFixedStats(e.jsonPayload)
                    }
                } catch (_: Exception) {
                    // Ignore corrupted cache entry
                }
            }
            forex to fixed
        }

    /**
     * Fetches keyless candles via prioritized DataAdapters, accumulates history in Room,
     * resamples H4 & W1, logs provider health, updates plan freeze/lifecycle, and builds Fixed Time signals.
     */
    suspend fun syncAll(config: AppConfig, isNetworkAvailable: Boolean): SyncOutcome =
        withContext(Dispatchers.IO) {
            val now = TimeUtils.nowUtcSec()
            val marketClosed = TimeUtils.isForexMarketClosed(now)
            val pairs = config.activePairs()
            if (pairs.isEmpty()) return@withContext SyncOutcome(0, 0, !isNetworkAvailable, marketClosed)

            if (!isNetworkAvailable) {
                // Offline: still evaluate existing cached history for display
                return@withContext SyncOutcome(0, pairs.size, true, marketClosed)
            }

            var okCount = 0
            var failCount = 0
            var consecutiveHardFailures = 0
            val healthBatch = mutableListOf<ProviderHealthEntity>()
            val baseTfs = listOf(Timeframe.M5, Timeframe.M15, Timeframe.H1, Timeframe.D1)

            outer@ for (pair in pairs) {
                for (tf in baseTfs) {
                    val fetch = fetchWithFallback(pair, tf, limit = if (tf == Timeframe.M5) 500 else 600)
                    val isOk = fetch.candles.isNotEmpty()
                    if (isOk) {
                        okCount++
                        consecutiveHardFailures = 0
                        dao.upsertCandles(
                            fetch.candles.map {
                                CandleEntity(pair.code, tf.code, it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume)
                            }
                        )
                        // Resample derived timeframes strictly from accumulated base candles
                        if (tf == Timeframe.H1) {
                            val h1All = dao.getCandles(pair.code, Timeframe.H1.code)
                                .map { Candle(it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume) }
                            val h4 = CandleSanitizer.resample(h1All) { TimeUtils.bucketStartUtc(it, 14400L) }
                            dao.upsertCandles(
                                h4.map {
                                    CandleEntity(pair.code, Timeframe.H4.code, it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume)
                                }
                            )
                        } else if (tf == Timeframe.D1) {
                            val d1All = dao.getCandles(pair.code, Timeframe.D1.code)
                                .map { Candle(it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume) }
                            val w1 = CandleSanitizer.resample(d1All) { TimeUtils.weekBucketStartUtc(it) }
                            dao.upsertCandles(
                                w1.map {
                                    CandleEntity(pair.code, Timeframe.W1.code, it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume)
                                }
                            )
                        }
                    } else {
                        failCount++
                        consecutiveHardFailures++
                    }

                    val totalStored = dao.countCandles(pair.code, tf.code)
                    healthBatch.add(
                        ProviderHealthEntity(
                            pairCode = pair.code,
                            timeframeCode = tf.code,
                            providerName = fetch.providerUsed,
                            isOk = isOk,
                            usedSymbol = fetch.symbolUsed,
                            candleCount = totalStored,
                            hasGapWarning = fetch.hasGapWarning,
                            lastSuccessUtcSec = if (isOk) now else 0L,
                            lastAttemptUtcSec = now,
                            errorMessage = fetch.errorMessage
                        )
                    )
                    if (okCount == 0 && consecutiveHardFailures >= 2) {
                        break@outer
                    }
                    // Gentle spacing to respect keyless provider rate limits
                    delay(120L)
                }
            }
            if (healthBatch.isNotEmpty()) {
                dao.upsertHealth(healthBatch)
            }

            if (okCount == 0 && dao.countCandles(pairs.first().code, Timeframe.M15.code) == 0) {
                return@withContext SyncOutcome(
                    succeededCount = 0,
                    failedCount = failCount,
                    isOffline = false,
                    marketClosed = marketClosed
                )
            }

            // Do not generate new Forex plans while market is closed (unless crypto pair is active)
            val forexStats = runAndPersistBacktest(config)
            val notValidatedModes = forexStats.first
                .filter { (_, stats) -> stats.isNotValidated }
                .keys
            val notValidatedFixed = forexStats.second
                .filter { (_, stats) -> stats.isNotValidated }
                .keys

            val plansToPersist = mutableListOf<TradePlanEntity>()
            val fixedToPersist = mutableListOf<FixedTimeSignalEntity>()

            for (pair in pairs) {
                val skipNew = marketClosed && !pair.isCrypto
                for (planType in PlanType.entries) {
                    val tradeCandles = loadCandles(pair.code, planType.tradeTf)
                    val higherCandles = loadCandles(pair.code, planType.higherTf)
                    if (tradeCandles.isEmpty()) continue

                    // Update live statuses of existing stored plans (including Previous plan!)
                    val latestTwo = dao.getLatestTwoPlans(pair.code, planType.id)
                    for (existingEntity in latestTwo) {
                        val existing = existingEntity.toDomain()
                        val updatedStatus = AnalysisEngine.evaluatePlanStatus(
                            existing, tradeCandles, config.expiryCandlesN
                        )
                        if (updatedStatus != existing.status) {
                            plansToPersist.add(existingEntity.copy(statusId = updatedStatus.id))
                        }
                    }

                    if (skipNew) continue

                    // Freeze rule: ignore unaligned partial live ticks (e.g. 07:44 on M15) when creating frozen plans
                    val alignedCandles = if (planType.tradeTf.intervalSeconds in 60L..3600L) {
                        tradeCandles.filter { it.timeUtcSec % planType.tradeTf.intervalSeconds == 0L }
                            .ifEmpty { tradeCandles }
                    } else {
                        tradeCandles
                    }
                    val latestClosedCandle = alignedCandles.lastOrNull() ?: continue
                    val alreadyPublished = latestTwo.any { it.candleTimeUtcSec == latestClosedCandle.timeUtcSec }
                    if (alreadyPublished) continue

                    val generated = AnalysisEngine.buildForexPlan(
                        pair = pair,
                        planType = planType,
                        tradeCandles = alignedCandles,
                        higherTfCandles = higherCandles,
                        config = config,
                        isNotValidated = planType.id in notValidatedModes
                    )
                    if (generated != null) {
                        dao.markPlansNotCurrent(pair.code, planType.id)
                        plansToPersist.add(generated.copy(isCurrent = true).toEntity())
                    }
                }

                // Fixed Time signals (skip while market closed for forex)
                if (!skipNew) {
                    for (expiry in FixedExpiry.entries) {
                        val analysisCandles = loadCandles(pair.code, expiry.analysisTf)
                        val higherCandles = loadCandles(pair.code, expiry.higherTf)
                        val signal = AnalysisEngine.buildFixedTimeSignal(
                            pair = pair,
                            expiry = expiry,
                            analysisCandles = analysisCandles,
                            higherTfCandles = higherCandles,
                            config = config,
                            isNotValidated = expiry.id in notValidatedFixed
                        )
                        if (signal != null) {
                            fixedToPersist.add(signal.toEntity())
                        }
                    }
                }
            }

            if (plansToPersist.isNotEmpty()) {
                dao.upsertPlans(plansToPersist)
            }
            dao.pruneExpiredSignals(now - 3600L)
            if (fixedToPersist.isNotEmpty()) {
                dao.upsertFixedSignals(fixedToPersist)
            }

            SyncOutcome(
                succeededCount = okCount,
                failedCount = failCount,
                isOffline = false,
                marketClosed = marketClosed
            )
        }

    /**
     * Lightweight single-pair/timeframe live refresh used by the continuous auto-update loop.
     */
    suspend fun syncSinglePairTimeframe(
        pair: MarketPair,
        tf: Timeframe,
        expiryCandlesN: Int = 8
    ): Boolean = withContext(Dispatchers.IO) {
        val effectiveTf = when (tf) {
            Timeframe.H4 -> Timeframe.H1
            Timeframe.W1 -> Timeframe.D1
            else -> tf
        }
        val fetch = fetchWithFallback(pair, effectiveTf, limit = if (effectiveTf == Timeframe.S1) 180 else 400)
        if (fetch.candles.isEmpty()) return@withContext false

        dao.upsertCandles(
            fetch.candles.map {
                CandleEntity(pair.code, effectiveTf.code, it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume)
            }
        )
        if (effectiveTf == Timeframe.H1) {
            val h1All = loadCandles(pair.code, Timeframe.H1)
            val h4 = CandleSanitizer.resample(h1All) { TimeUtils.bucketStartUtc(it, 14400L) }
            dao.upsertCandles(
                h4.map { CandleEntity(pair.code, Timeframe.H4.code, it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume) }
            )
        } else if (effectiveTf == Timeframe.D1) {
            val d1All = loadCandles(pair.code, Timeframe.D1)
            val w1 = CandleSanitizer.resample(d1All) { TimeUtils.weekBucketStartUtc(it) }
            dao.upsertCandles(
                w1.map { CandleEntity(pair.code, Timeframe.W1.code, it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume) }
            )
        }

        // Keep live plan statuses fresh so completed trades automatically advance in the Trade Queue
        val matchingPlanTypes = PlanType.entries.filter { it.tradeTf == effectiveTf || it.tradeTf == tf }
        if (matchingPlanTypes.isNotEmpty()) {
            val statusUpdates = mutableListOf<TradePlanEntity>()
            for (pt in matchingPlanTypes) {
                val candlesForPt = loadCandles(pair.code, pt.tradeTf)
                if (candlesForPt.isEmpty()) continue
                val latestTwo = dao.getLatestTwoPlans(pair.code, pt.id)
                for (existingEntity in latestTwo) {
                    val existing = existingEntity.toDomain()
                    val updatedStatus = AnalysisEngine.evaluatePlanStatus(existing, candlesForPt, expiryCandlesN)
                    if (updatedStatus != existing.status) {
                        statusUpdates.add(existingEntity.copy(statusId = updatedStatus.id))
                    }
                }
            }
            if (statusUpdates.isNotEmpty()) {
                dao.upsertPlans(statusUpdates)
            }
        }

        val now = TimeUtils.nowUtcSec()
        val stored = dao.countCandles(pair.code, effectiveTf.code)
        dao.upsertHealth(
            listOf(
                ProviderHealthEntity(
                    pairCode = pair.code,
                    timeframeCode = effectiveTf.code,
                    providerName = fetch.providerUsed,
                    isOk = true,
                    usedSymbol = fetch.symbolUsed,
                    candleCount = stored,
                    hasGapWarning = fetch.hasGapWarning,
                    lastSuccessUtcSec = now,
                    lastAttemptUtcSec = now,
                    errorMessage = null
                )
            )
        )
        true
    }

    suspend fun runAndPersistBacktest(
        config: AppConfig
    ): Pair<Map<String, ForexBacktestStats>, Map<String, FixedTimeBacktestStats>> =
        withContext(Dispatchers.Default) {
            val pairs = config.activePairs()
            val cache = mutableMapOf<Pair<String, String>, List<Candle>>()
            for (pair in pairs) {
                for (tf in Timeframe.entries) {
                    cache[pair.code to tf.code] = loadCandles(pair.code, tf)
                }
            }
            val forexStats = BacktestEngine.runForexBacktest(pairs, cache, config)
            val fixedStats = BacktestEngine.runFixedTimeBacktest(pairs, cache, config)
            val now = TimeUtils.nowUtcSec()
            for ((key, stats) in forexStats) {
                dao.upsertBacktestCache(
                    BacktestCacheEntity("forex_$key", encodeForexStats(stats), now)
                )
            }
            for ((key, stats) in fixedStats) {
                dao.upsertBacktestCache(
                    BacktestCacheEntity("fixed_$key", encodeFixedStats(stats), now)
                )
            }
            forexStats to fixedStats
        }

    private suspend fun loadCandles(pairCode: String, tf: Timeframe): List<Candle> =
        dao.getCandles(pairCode, tf.code)
            .map { Candle(it.timeUtcSec, it.open, it.high, it.low, it.close, it.volume) }

    private suspend fun fetchWithFallback(
        pair: MarketPair,
        tf: Timeframe,
        limit: Int
    ) = run {
        var lastResult = com.example.data.model.FetchResult(
            candles = emptyList(),
            providerUsed = "None",
            symbolUsed = pair.code,
            hasGapWarning = false,
            errorMessage = "No compatible adapter"
        )
        for (adapter in adapters) {
            if (!adapter.supports(pair, tf)) continue
            val res = adapter.getCandles(pair, tf, limit)
            lastResult = res
            if (res.candles.isNotEmpty()) return@run res
        }
        lastResult
    }

    // --- Mappers ---
    private fun TradePlanEntity.toDomain() = TradePlan(
        id = id,
        pairCode = pairCode,
        planType = PlanType.entries.firstOrNull { it.id == planTypeId } ?: PlanType.SCALP,
        timeframe = Timeframe.entries.firstOrNull { it.code == timeframeCode } ?: Timeframe.M15,
        direction = if (directionId == Direction.SELL.id) Direction.SELL else Direction.BUY,
        score = score,
        tier = SetupTier.entries.firstOrNull { it.name == tierName } ?: SetupTier.NO_SETUP,
        status = PlanStatus.entries.firstOrNull { it.id == statusId } ?: PlanStatus.PENDING,
        entry = entry,
        stop = stop,
        target1 = target1,
        target2 = target2,
        rr1 = rr1,
        rr2 = rr2,
        isWaitForPullback = isWaitForPullback,
        candleTimeUtcSec = candleTimeUtcSec,
        createdAtUtcSec = createdAtUtcSec,
        higherTfTrend = TrendBias.entries.firstOrNull { it.name == higherTfTrendName } ?: TrendBias.NEUTRAL,
        candlePattern = CandlePatternType.entries.firstOrNull { it.name == candlePatternName } ?: CandlePatternType.NONE,
        breakdown = ScoreBreakdown(
            trend = compTrend,
            momentum = compMomentum,
            structure = compStructure,
            strength = compStrength,
            session = compSession,
            trendPositive = trendPos,
            momentumPositive = momentumPos,
            structurePositive = structurePos,
            strengthPositive = strengthPos,
            sessionPositive = sessionPos
        ),
        isCurrent = isCurrent,
        adxValue = adxValue,
        atrValue = atrValue,
        rsiValue = rsiValue,
        session = MarketSession.entries.firstOrNull { it.id == sessionId } ?: MarketSession.LONDON
    )

    private fun TradePlan.toEntity() = TradePlanEntity(
        id = id,
        pairCode = pairCode,
        planTypeId = planType.id,
        timeframeCode = timeframe.code,
        directionId = direction.id,
        score = score,
        tierName = tier.name,
        statusId = status.id,
        entry = entry,
        stop = stop,
        target1 = target1,
        target2 = target2,
        rr1 = rr1,
        rr2 = rr2,
        isWaitForPullback = isWaitForPullback,
        candleTimeUtcSec = candleTimeUtcSec,
        createdAtUtcSec = createdAtUtcSec,
        higherTfTrendName = higherTfTrend.name,
        candlePatternName = candlePattern.name,
        compTrend = breakdown.trend,
        compMomentum = breakdown.momentum,
        compStructure = breakdown.structure,
        compStrength = breakdown.strength,
        compSession = breakdown.session,
        trendPos = breakdown.trendPositive,
        momentumPos = breakdown.momentumPositive,
        structurePos = breakdown.structurePositive,
        strengthPos = breakdown.strengthPositive,
        sessionPos = breakdown.sessionPositive,
        isCurrent = isCurrent,
        adxValue = adxValue,
        atrValue = atrValue,
        rsiValue = rsiValue,
        sessionId = session.id
    )

    private fun FixedTimeSignalEntity.toDomain() = FixedTimeSignal(
        id = id,
        pairCode = pairCode,
        expiry = FixedExpiry.entries.firstOrNull { it.id == expiryId } ?: FixedExpiry.M15,
        direction = if (directionId == Direction.SELL.id) Direction.SELL else Direction.BUY,
        score = score,
        validUntilUtcSec = validUntilUtcSec,
        candleTimeUtcSec = candleTimeUtcSec,
        createdAtUtcSec = createdAtUtcSec,
        entryRefPrice = entryRefPrice,
        adxValue = adxValue,
        higherTfTrend = TrendBias.entries.firstOrNull { it.name == higherTfTrendName } ?: TrendBias.NEUTRAL,
        breakdown = ScoreBreakdown(
            trend = compTrend,
            momentum = compMomentum,
            structure = compStructure,
            strength = compStrength,
            session = compSession,
            trendPositive = compTrend >= 15,
            momentumPositive = compMomentum >= 10,
            structurePositive = compStructure >= 12,
            strengthPositive = compStrength >= 8,
            sessionPositive = compSession >= 5
        )
    )

    private fun FixedTimeSignal.toEntity() = FixedTimeSignalEntity(
        id = id,
        pairCode = pairCode,
        expiryId = expiry.id,
        directionId = direction.id,
        score = score,
        validUntilUtcSec = validUntilUtcSec,
        candleTimeUtcSec = candleTimeUtcSec,
        createdAtUtcSec = createdAtUtcSec,
        entryRefPrice = entryRefPrice,
        adxValue = adxValue,
        higherTfTrendName = higherTfTrend.name,
        compTrend = breakdown.trend,
        compMomentum = breakdown.momentum,
        compStructure = breakdown.structure,
        compStrength = breakdown.strength,
        compSession = breakdown.session
    )

    private fun ProviderHealthEntity.toDomain() = ProviderHealth(
        providerName = providerName,
        pairCode = pairCode,
        timeframeCode = timeframeCode,
        isOk = isOk,
        usedSymbol = usedSymbol,
        candleCount = candleCount,
        hasGapWarning = hasGapWarning,
        lastSuccessUtcSec = lastSuccessUtcSec,
        lastAttemptUtcSec = lastAttemptUtcSec,
        errorMessage = errorMessage
    )

    // --- JSON serialization for Backtest Cache ---
    private fun encodeBreakdown(items: List<BacktestBreakdownItem>): JSONArray = JSONArray().apply {
        for (i in items) {
            put(
                JSONObject().apply {
                    put("key", i.key)
                    put("trades", i.trades)
                    put("winRatePct", i.winRatePct)
                    put("expectancyR", i.expectancyR)
                    put("avgR", i.avgR)
                }
            )
        }
    }

    private fun decodeBreakdown(arr: JSONArray?): List<BacktestBreakdownItem> {
        if (arr == null) return emptyList()
        return List(arr.length()) { idx ->
            val o = arr.getJSONObject(idx)
            BacktestBreakdownItem(
                key = o.optString("key"),
                trades = o.optInt("trades"),
                winRatePct = o.optDouble("winRatePct"),
                expectancyR = o.optDouble("expectancyR"),
                avgR = o.optDouble("avgR")
            )
        }
    }

    private fun encodeForexStats(s: ForexBacktestStats): String = JSONObject().apply {
        put("modeKey", s.modeKey)
        put("totalTrades", s.totalTrades)
        put("tp1HitPct", s.tp1HitPct)
        put("tp2HitPct", s.tp2HitPct)
        put("stoppedPct", s.stoppedPct)
        put("expiredPct", s.expiredPct)
        put("avgR", s.avgR)
        put("expectancyR", s.expectancyR)
        put("maxDrawdownR", s.maxDrawdownR)
        put("longestLosingStreak", s.longestLosingStreak)
        put("equityCurveR", JSONArray(s.equityCurveR))
        put("byPair", encodeBreakdown(s.byPair))
        put("byPlanType", encodeBreakdown(s.byPlanType))
        put("byScoreBucket", encodeBreakdown(s.byScoreBucket))
        put("bySession", encodeBreakdown(s.bySession))
        put("computedAtUtcSec", s.computedAtUtcSec)
    }.toString()

    private fun decodeForexStats(raw: String): ForexBacktestStats {
        val o = JSONObject(raw)
        val curveArr = o.optJSONArray("equityCurveR")
        val curve = if (curveArr != null) List(curveArr.length()) { curveArr.optDouble(it, 0.0) } else emptyList()
        return ForexBacktestStats(
            modeKey = o.optString("modeKey"),
            totalTrades = o.optInt("totalTrades"),
            tp1HitPct = o.optDouble("tp1HitPct"),
            tp2HitPct = o.optDouble("tp2HitPct"),
            stoppedPct = o.optDouble("stoppedPct"),
            expiredPct = o.optDouble("expiredPct"),
            avgR = o.optDouble("avgR"),
            expectancyR = o.optDouble("expectancyR"),
            maxDrawdownR = o.optDouble("maxDrawdownR"),
            longestLosingStreak = o.optInt("longestLosingStreak"),
            equityCurveR = curve,
            byPair = decodeBreakdown(o.optJSONArray("byPair")),
            byPlanType = decodeBreakdown(o.optJSONArray("byPlanType")),
            byScoreBucket = decodeBreakdown(o.optJSONArray("byScoreBucket")),
            bySession = decodeBreakdown(o.optJSONArray("bySession")),
            computedAtUtcSec = o.optLong("computedAtUtcSec")
        )
    }

    private fun encodeFixedStats(s: FixedTimeBacktestStats): String = JSONObject().apply {
        put("expiryKey", s.expiryKey)
        put("totalTrades", s.totalTrades)
        put("wins", s.wins)
        put("losses", s.losses)
        put("ties", s.ties)
        put("winRatePct", s.winRatePct)
        put("expectancyAtPayout", s.expectancyAtPayout)
        put("byPair", encodeBreakdown(s.byPair))
        put("byScoreBucket", encodeBreakdown(s.byScoreBucket))
        put("computedAtUtcSec", s.computedAtUtcSec)
    }.toString()

    private fun decodeFixedStats(raw: String): FixedTimeBacktestStats {
        val o = JSONObject(raw)
        return FixedTimeBacktestStats(
            expiryKey = o.optString("expiryKey"),
            totalTrades = o.optInt("totalTrades"),
            wins = o.optInt("wins"),
            losses = o.optInt("losses"),
            ties = o.optInt("ties"),
            winRatePct = o.optDouble("winRatePct"),
            expectancyAtPayout = o.optDouble("expectancyAtPayout"),
            byPair = decodeBreakdown(o.optJSONArray("byPair")),
            byScoreBucket = decodeBreakdown(o.optJSONArray("byScoreBucket")),
            computedAtUtcSec = o.optLong("computedAtUtcSec")
        )
    }
}
