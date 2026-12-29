package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MoneyDao {
    // --- Candles (self-built history) ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCandles(candles: List<CandleEntity>)

    @Query(
        "SELECT * FROM candles WHERE pairCode = :pairCode AND timeframeCode = :timeframeCode " +
            "ORDER BY timeUtcSec ASC"
    )
    suspend fun getCandles(pairCode: String, timeframeCode: String): List<CandleEntity>

    @Query(
        "SELECT * FROM candles WHERE pairCode = :pairCode AND timeframeCode = :timeframeCode " +
            "ORDER BY timeUtcSec ASC"
    )
    fun observeCandles(pairCode: String, timeframeCode: String): Flow<List<CandleEntity>>

    @Query("SELECT COUNT(*) FROM candles WHERE pairCode = :pairCode AND timeframeCode = :timeframeCode")
    suspend fun countCandles(pairCode: String, timeframeCode: String): Int

    // --- Trade Plans ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlans(plans: List<TradePlanEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlan(plan: TradePlanEntity)

    @Query("SELECT * FROM trade_plans ORDER BY candleTimeUtcSec DESC, score DESC")
    fun observeAllPlans(): Flow<List<TradePlanEntity>>

    @Query("SELECT * FROM trade_plans ORDER BY candleTimeUtcSec DESC, score DESC")
    suspend fun getAllPlansOnce(): List<TradePlanEntity>

    @Query(
        "SELECT * FROM trade_plans WHERE pairCode = :pairCode AND planTypeId = :planTypeId " +
            "ORDER BY candleTimeUtcSec DESC LIMIT 2"
    )
    suspend fun getLatestTwoPlans(pairCode: String, planTypeId: String): List<TradePlanEntity>

    @Query(
        "UPDATE trade_plans SET isCurrent = 0 WHERE pairCode = :pairCode AND planTypeId = :planTypeId"
    )
    suspend fun markPlansNotCurrent(pairCode: String, planTypeId: String)

    // --- Fixed Time Signals ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFixedSignals(signals: List<FixedTimeSignalEntity>)

    @Query("DELETE FROM fixed_time_signals WHERE validUntilUtcSec < :cutoffUtcSec")
    suspend fun pruneExpiredSignals(cutoffUtcSec: Long)

    @Query("SELECT * FROM fixed_time_signals ORDER BY score DESC, validUntilUtcSec DESC")
    fun observeFixedSignals(): Flow<List<FixedTimeSignalEntity>>

    // --- Journal ---
    @Query("SELECT * FROM journal_entries ORDER BY openedAtUtcSec DESC, id DESC")
    fun observeJournalEntries(): Flow<List<JournalEntryEntity>>

    @Query("SELECT * FROM journal_entries ORDER BY openedAtUtcSec DESC, id DESC")
    suspend fun getJournalEntriesOnce(): List<JournalEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournalEntry(entry: JournalEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournalEntries(entries: List<JournalEntryEntity>)

    @Query("DELETE FROM journal_entries WHERE id = :id")
    suspend fun deleteJournalById(id: Long)

    // --- Provider Health ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHealth(items: List<ProviderHealthEntity>)

    @Query("SELECT * FROM provider_health ORDER BY pairCode ASC, timeframeCode ASC")
    fun observeHealth(): Flow<List<ProviderHealthEntity>>

    @Query("SELECT MAX(lastSuccessUtcSec) FROM provider_health WHERE isOk = 1")
    fun observeLastSuccessfulSync(): Flow<Long?>

    // --- Backtest Cache ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBacktestCache(item: BacktestCacheEntity)

    @Query("SELECT * FROM backtest_cache WHERE key = :key LIMIT 1")
    suspend fun getBacktestCache(key: String): BacktestCacheEntity?

    @Query("SELECT * FROM backtest_cache")
    fun observeAllBacktestCache(): Flow<List<BacktestCacheEntity>>
}
