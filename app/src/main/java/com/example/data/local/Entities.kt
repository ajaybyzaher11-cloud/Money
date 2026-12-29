package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "candles",
    primaryKeys = ["pairCode", "timeframeCode", "timeUtcSec"],
    indices = [Index(value = ["pairCode", "timeframeCode", "timeUtcSec"])]
)
data class CandleEntity(
    val pairCode: String,
    val timeframeCode: String,
    val timeUtcSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

@Entity(
    tableName = "trade_plans",
    indices = [Index(value = ["pairCode", "planTypeId", "candleTimeUtcSec"])]
)
data class TradePlanEntity(
    @PrimaryKey val id: String,
    val pairCode: String,
    val planTypeId: String,
    val timeframeCode: String,
    val directionId: String,
    val score: Int,
    val tierName: String,
    val statusId: String,
    val entry: Double,
    val stop: Double,
    val target1: Double,
    val target2: Double,
    val rr1: Double,
    val rr2: Double,
    val isWaitForPullback: Boolean,
    val candleTimeUtcSec: Long,
    val createdAtUtcSec: Long,
    val higherTfTrendName: String,
    val candlePatternName: String,
    val compTrend: Int,
    val compMomentum: Int,
    val compStructure: Int,
    val compStrength: Int,
    val compSession: Int,
    val trendPos: Boolean,
    val momentumPos: Boolean,
    val structurePos: Boolean,
    val strengthPos: Boolean,
    val sessionPos: Boolean,
    val isCurrent: Boolean,
    val adxValue: Double,
    val atrValue: Double,
    val rsiValue: Double,
    val sessionId: String
)

@Entity(tableName = "fixed_time_signals")
data class FixedTimeSignalEntity(
    @PrimaryKey val id: String,
    val pairCode: String,
    val expiryId: String,
    val directionId: String,
    val score: Int,
    val validUntilUtcSec: Long,
    val candleTimeUtcSec: Long,
    val createdAtUtcSec: Long,
    val entryRefPrice: Double,
    val adxValue: Double,
    val higherTfTrendName: String,
    val compTrend: Int,
    val compMomentum: Int,
    val compStructure: Int,
    val compStrength: Int,
    val compSession: Int
)

@Entity(tableName = "journal_entries")
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: String?,
    val pairCode: String,
    val modeId: String,
    val planTypeOrExpiry: String,
    val directionId: String,
    val entryPrice: Double,
    val stopPrice: Double?,
    val targetPrice: Double?,
    val riskAmount: Double,
    val resultId: String,
    val rResult: Double?,
    val payoutPct: Double?,
    val pnlAmount: Double,
    val openedAtUtcSec: Long,
    val closedAtUtcSec: Long?,
    val note: String
)

@Entity(
    tableName = "provider_health",
    primaryKeys = ["pairCode", "timeframeCode"]
)
data class ProviderHealthEntity(
    val pairCode: String,
    val timeframeCode: String,
    val providerName: String,
    val isOk: Boolean,
    val usedSymbol: String,
    val candleCount: Int,
    val hasGapWarning: Boolean,
    val lastSuccessUtcSec: Long,
    val lastAttemptUtcSec: Long,
    val errorMessage: String?
)

@Entity(tableName = "backtest_cache")
data class BacktestCacheEntity(
    @PrimaryKey val key: String, // "forex_all", "fixed_all", etc.
    val jsonPayload: String,
    val computedAtUtcSec: Long
)
