package com.example.data.model

enum class Timeframe(
    val code: String,
    val intervalSeconds: Long,
    val yahooInterval: String,
    val yahooRange: String,
    val binanceInterval: String
) {
    M5("M5", 300L, "5m", "30d", "5m"),
    M15("M15", 900L, "15m", "60d", "15m"),
    H1("H1", 3600L, "60m", "1y", "1h"),
    H4("H4", 14400L, "60m", "1y", "4h"), // Resampled from H1 for Yahoo
    D1("D1", 86400L, "1d", "2y", "1d"),
    W1("W1", 604800L, "1d", "2y", "1w")  // Resampled from D1 for Yahoo
}

enum class PlanType(
    val id: String,
    val tradeTf: Timeframe,
    val higherTf: Timeframe
) {
    SCALP("scalp", Timeframe.M15, Timeframe.H1),
    INTRADAY("intraday", Timeframe.H1, Timeframe.H4),
    SWING("swing", Timeframe.D1, Timeframe.W1)
}

enum class FixedExpiry(
    val id: String,
    val label: String,
    val minutes: Int,
    val analysisTf: Timeframe,
    val higherTf: Timeframe,
    val secondaryHigherTf: Timeframe?
) {
    M15("15m", "15m", 15, Timeframe.M5, Timeframe.M15, Timeframe.H1),
    M30("30m", "30m", 30, Timeframe.M5, Timeframe.M15, Timeframe.H1),
    H1("1h", "1h", 60, Timeframe.M15, Timeframe.H1, Timeframe.H4)
}

enum class Direction(val id: String) {
    BUY("buy"),
    SELL("sell")
}

enum class PlanStatus(val id: String) {
    PENDING("pending"),
    ENTERED("entered"),
    TP1_HIT("tp1_hit"),
    TP2_HIT("tp2_hit"),
    STOPPED("stopped"),
    EXPIRED("expired")
}

enum class SetupTier {
    SETUP,    // >= 70
    WATCH,    // 55..69
    NO_SETUP  // < 55
}

enum class TrendBias {
    BULLISH,
    BEARISH,
    NEUTRAL
}

enum class CandlePatternType {
    NONE,
    BULLISH_ENGULFING,
    BEARISH_ENGULFING,
    BULLISH_PIN_BAR,
    BEARISH_PIN_BAR,
    INSIDE_BAR
}

enum class JournalResult(val id: String) {
    PENDING("pending"),
    WIN("win"),
    LOSS("loss"),
    BREAK_EVEN("break_even")
}

enum class TradeMode(val id: String) {
    FOREX("forex"),
    FIXED_TIME("fixed_time")
}

enum class AppLanguage(val code: String) {
    AR("ar"),
    EN("en")
}

enum class CardDensity(val id: String) {
    COMFORTABLE("comfortable"),
    COMPACT("compact")
}

enum class MarketSession(val id: String) {
    LONDON("london"),
    NEW_YORK("new_york"),
    OVERLAP("overlap"),
    ASIA("asia"),
    ROLLOVER("rollover")
}

data class MarketPair(
    val symbol: String,        // Display e.g. "EUR/USD"
    val code: String,          // Key e.g. "EURUSD"
    val yahooTicker: String,   // e.g. "EURUSD=X"
    val yahooFallbackTicker: String? = null, // e.g. "GC=F" for Gold
    val stooqSymbol: String,   // e.g. "eurusd"
    val binanceSymbol: String? = null, // e.g. "BTCUSDT"
    val pipSize: Double,       // e.g. 0.0001, 0.01 for JPY, 0.1 for XAU
    val decimals: Int,         // e.g. 5, 3 for JPY, 2 for Gold/Crypto
    val defaultSpreadPrice: Double, // Assumed spread in price units
    val isAsiaActive: Boolean = false,
    val isCrypto: Boolean = false
)

object PairCatalog {
    val DEFAULT_FOREX = listOf(
        MarketPair(
            symbol = "EUR/USD", code = "EURUSD",
            yahooTicker = "EURUSD=X", stooqSymbol = "eurusd",
            pipSize = 0.0001, decimals = 5, defaultSpreadPrice = 0.00015
        ),
        MarketPair(
            symbol = "GBP/USD", code = "GBPUSD",
            yahooTicker = "GBPUSD=X", stooqSymbol = "gbpusd",
            pipSize = 0.0001, decimals = 5, defaultSpreadPrice = 0.00020
        ),
        MarketPair(
            symbol = "USD/JPY", code = "USDJPY",
            yahooTicker = "USDJPY=X", stooqSymbol = "usdjpy",
            pipSize = 0.01, decimals = 3, defaultSpreadPrice = 0.018,
            isAsiaActive = true
        ),
        MarketPair(
            symbol = "AUD/USD", code = "AUDUSD",
            yahooTicker = "AUDUSD=X", stooqSymbol = "audusd",
            pipSize = 0.0001, decimals = 5, defaultSpreadPrice = 0.00018,
            isAsiaActive = true
        ),
        MarketPair(
            symbol = "USD/CAD", code = "USDCAD",
            yahooTicker = "USDCAD=X", stooqSymbol = "usdcad",
            pipSize = 0.0001, decimals = 5, defaultSpreadPrice = 0.00022
        ),
        MarketPair(
            symbol = "USD/CHF", code = "USDCHF",
            yahooTicker = "USDCHF=X", stooqSymbol = "usdchf",
            pipSize = 0.0001, decimals = 5, defaultSpreadPrice = 0.00020
        ),
        MarketPair(
            symbol = "XAU/USD", code = "XAUUSD",
            yahooTicker = "XAUUSD=X", yahooFallbackTicker = "GC=F",
            stooqSymbol = "xauusd",
            pipSize = 0.1, decimals = 2, defaultSpreadPrice = 0.35
        )
    )

    val OPTIONAL_CRYPTO = listOf(
        MarketPair(
            symbol = "BTC/USDT", code = "BTCUSDT",
            yahooTicker = "BTC-USD", stooqSymbol = "btcusd",
            binanceSymbol = "BTCUSDT",
            pipSize = 1.0, decimals = 2, defaultSpreadPrice = 8.0,
            isAsiaActive = true, isCrypto = true
        ),
        MarketPair(
            symbol = "ETH/USDT", code = "ETHUSDT",
            yahooTicker = "ETH-USD", stooqSymbol = "ethusd",
            binanceSymbol = "ETHUSDT",
            pipSize = 0.1, decimals = 2, defaultSpreadPrice = 0.8,
            isAsiaActive = true, isCrypto = true
        )
    )

    val ALL = DEFAULT_FOREX + OPTIONAL_CRYPTO

    fun byCode(code: String): MarketPair = ALL.firstOrNull { it.code == code } ?: DEFAULT_FOREX.first()
}

data class Candle(
    val timeUtcSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 0.0
)

data class SupportResistanceZone(
    val level: Double,
    val lowerBound: Double,
    val upperBound: Double,
    val touches: Int,
    val isResistance: Boolean
)

data class ScoreBreakdown(
    val trend: Int,          // max 30
    val momentum: Int,       // max 20
    val structure: Int,      // max 25
    val strength: Int,       // max 15
    val session: Int,        // max 10
    val trendPositive: Boolean,
    val momentumPositive: Boolean,
    val structurePositive: Boolean,
    val strengthPositive: Boolean,
    val sessionPositive: Boolean
) {
    val total: Int get() = (trend + momentum + structure + strength + session).coerceIn(0, 100)
    val positiveComponentsCount: Int
        get() = listOf(
            trendPositive, momentumPositive, structurePositive, strengthPositive, sessionPositive
        ).count { it }
}

data class TradePlan(
    val id: String,
    val pairCode: String,
    val planType: PlanType,
    val timeframe: Timeframe,
    val direction: Direction,
    val score: Int,
    val tier: SetupTier,
    val status: PlanStatus,
    val entry: Double,
    val stop: Double,
    val target1: Double,
    val target2: Double,
    val rr1: Double,
    val rr2: Double,
    val isWaitForPullback: Boolean,
    val candleTimeUtcSec: Long,
    val createdAtUtcSec: Long,
    val higherTfTrend: TrendBias,
    val candlePattern: CandlePatternType,
    val breakdown: ScoreBreakdown,
    val isCurrent: Boolean,
    val adxValue: Double,
    val atrValue: Double,
    val rsiValue: Double,
    val session: MarketSession,
    val isNotValidated: Boolean = false
)

data class FixedTimeSignal(
    val id: String,
    val pairCode: String,
    val expiry: FixedExpiry,
    val direction: Direction,
    val score: Int,
    val validUntilUtcSec: Long,
    val candleTimeUtcSec: Long,
    val createdAtUtcSec: Long,
    val entryRefPrice: Double,
    val adxValue: Double,
    val higherTfTrend: TrendBias,
    val breakdown: ScoreBreakdown,
    val isNotValidated: Boolean = false
)

data class IndicatorSnapshot(
    val ema20: List<Double?>,
    val ema50: List<Double?>,
    val ema200: List<Double?>,
    val rsi14: List<Double?>,
    val macdLine: List<Double?>,
    val macdSignal: List<Double?>,
    val macdHist: List<Double?>,
    val atr14: List<Double?>,
    val adx14: List<Double?>,
    val bbUpper: List<Double?>,
    val bbMid: List<Double?>,
    val bbLower: List<Double?>,
    val supportZones: List<SupportResistanceZone>,
    val resistanceZones: List<SupportResistanceZone>,
    val lastPattern: CandlePatternType
)

data class BacktestBreakdownItem(
    val key: String,
    val trades: Int,
    val winRatePct: Double,
    val expectancyR: Double,
    val avgR: Double
) {
    val isLowSample: Boolean get() = trades < 100
    val isNotValidated: Boolean get() = trades >= 100 && expectancyR <= 0.0
}

data class ForexBacktestStats(
    val modeKey: String, // e.g., "scalp", "intraday", "swing", "all"
    val totalTrades: Int,
    val tp1HitPct: Double,
    val tp2HitPct: Double,
    val stoppedPct: Double,
    val expiredPct: Double,
    val avgR: Double,
    val expectancyR: Double,
    val maxDrawdownR: Double,
    val longestLosingStreak: Int,
    val equityCurveR: List<Double>,
    val byPair: List<BacktestBreakdownItem>,
    val byPlanType: List<BacktestBreakdownItem>,
    val byScoreBucket: List<BacktestBreakdownItem>,
    val bySession: List<BacktestBreakdownItem>,
    val computedAtUtcSec: Long
) {
    val isLowSample: Boolean get() = totalTrades < 100
    val isNotValidated: Boolean get() = totalTrades >= 100 && expectancyR <= 0.0
}

data class FixedTimeBacktestStats(
    val expiryKey: String, // "15m", "30m", "1h", "all"
    val totalTrades: Int,
    val wins: Int,
    val losses: Int,
    val ties: Int,
    val winRatePct: Double,
    val expectancyAtPayout: Double, // per 1 unit risked
    val byPair: List<BacktestBreakdownItem>,
    val byScoreBucket: List<BacktestBreakdownItem>,
    val computedAtUtcSec: Long
) {
    val isLowSample: Boolean get() = totalTrades < 100
    val isNotValidated: Boolean get() = totalTrades >= 100 && expectancyAtPayout <= 0.0
}

data class JournalEntry(
    val id: Long = 0,
    val planId: String? = null,
    val pairCode: String,
    val mode: TradeMode,
    val planTypeOrExpiry: String,
    val direction: Direction,
    val entryPrice: Double,
    val stopPrice: Double?,
    val targetPrice: Double?,
    val riskAmount: Double,
    val result: JournalResult,
    val rResult: Double?,
    val payoutPct: Double?,
    val pnlAmount: Double,
    val openedAtUtcSec: Long,
    val closedAtUtcSec: Long?,
    val note: String = ""
)

data class ProviderHealth(
    val providerName: String,
    val pairCode: String,
    val timeframeCode: String,
    val isOk: Boolean,
    val usedSymbol: String,
    val candleCount: Int,
    val hasGapWarning: Boolean,
    val lastSuccessUtcSec: Long,
    val lastAttemptUtcSec: Long,
    val errorMessage: String? = null
)

data class FetchResult(
    val candles: List<Candle>,
    val providerUsed: String,
    val symbolUsed: String,
    val hasGapWarning: Boolean,
    val errorMessage: String? = null
)
