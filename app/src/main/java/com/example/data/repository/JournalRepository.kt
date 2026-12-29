package com.example.data.repository

import com.example.core.TimeUtils
import com.example.data.local.JournalEntryEntity
import com.example.data.local.MoneyDao
import com.example.data.model.Direction
import com.example.data.model.JournalEntry
import com.example.data.model.JournalResult
import com.example.data.model.TradeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

class JournalRepository(
    private val dao: MoneyDao
) {
    val entries: Flow<List<JournalEntry>> = dao.observeJournalEntries().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun addEntry(entry: JournalEntry): Long =
        dao.insertJournalEntry(entry.toEntity())

    suspend fun updateResult(
        entry: JournalEntry,
        newResult: JournalResult,
        actualEntryPrice: Double = entry.entryPrice,
        note: String = entry.note,
        payoutPct: Double = entry.payoutPct ?: 85.0
    ) {
        val now = TimeUtils.nowUtcSec()
        val rResult: Double?
        val pnl: Double
        when (newResult) {
            JournalResult.PENDING -> {
                rResult = null
                pnl = 0.0
            }
            JournalResult.BREAK_EVEN -> {
                rResult = 0.0
                pnl = 0.0
            }
            JournalResult.LOSS -> {
                rResult = -1.0
                pnl = -abs(entry.riskAmount)
            }
            JournalResult.WIN -> {
                if (entry.mode == TradeMode.FIXED_TIME) {
                    val payoutDec = (payoutPct / 100.0).coerceAtLeast(0.01)
                    rResult = payoutDec
                    pnl = abs(entry.riskAmount) * payoutDec
                } else {
                    val stopDist = entry.stopPrice?.let { abs(actualEntryPrice - it) } ?: 0.0
                    val targetDist = entry.targetPrice?.let { abs(it - actualEntryPrice) } ?: 0.0
                    val computedR = if (stopDist > 1e-9 && targetDist > 1e-9) {
                        (targetDist / stopDist).coerceIn(0.2, 20.0)
                    } else 1.5
                    rResult = computedR
                    pnl = abs(entry.riskAmount) * computedR
                }
            }
        }
        val updated = entry.copy(
            entryPrice = actualEntryPrice,
            result = newResult,
            rResult = rResult,
            payoutPct = if (entry.mode == TradeMode.FIXED_TIME) payoutPct else entry.payoutPct,
            pnlAmount = pnl,
            closedAtUtcSec = if (newResult == JournalResult.PENDING) null else now,
            note = note
        )
        dao.insertJournalEntry(updated.toEntity())
    }

    suspend fun deleteEntry(id: Long) = dao.deleteJournalById(id)

    suspend fun exportToJson(): String {
        val rows = dao.getJournalEntriesOnce()
        val root = JSONObject()
        root.put("app", "Money")
        root.put("schemaVersion", 1)
        root.put("exportedAtUtcSec", TimeUtils.nowUtcSec())
        val arr = JSONArray()
        for (e in rows) {
            arr.put(
                JSONObject().apply {
                    put("planId", e.planId ?: JSONObject.NULL)
                    put("pairCode", e.pairCode)
                    put("mode", e.modeId)
                    put("planTypeOrExpiry", e.planTypeOrExpiry)
                    put("direction", e.directionId)
                    put("entryPrice", e.entryPrice)
                    put("stopPrice", e.stopPrice ?: JSONObject.NULL)
                    put("targetPrice", e.targetPrice ?: JSONObject.NULL)
                    put("riskAmount", e.riskAmount)
                    put("result", e.resultId)
                    put("rResult", e.rResult ?: JSONObject.NULL)
                    put("payoutPct", e.payoutPct ?: JSONObject.NULL)
                    put("pnlAmount", e.pnlAmount)
                    put("openedAtUtcSec", e.openedAtUtcSec)
                    put("closedAtUtcSec", e.closedAtUtcSec ?: JSONObject.NULL)
                    put("note", e.note)
                }
            )
        }
        root.put("entries", arr)
        return root.toString(2)
    }

    suspend fun importFromJson(rawJson: String): Int {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("entries") ?: return 0
        val toInsert = mutableListOf<JournalEntryEntity>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val pairCode = obj.optString("pairCode").ifBlank { continue }
            val modeId = obj.optString("mode", TradeMode.FOREX.id)
            val directionId = obj.optString("direction", Direction.BUY.id)
            val entryPrice = obj.optDouble("entryPrice", Double.NaN)
            if (!entryPrice.isFinite() || entryPrice <= 0.0) continue
            val riskAmount = obj.optDouble("riskAmount", 10.0).coerceAtLeast(0.01)
            toInsert.add(
                JournalEntryEntity(
                    id = 0,
                    planId = if (obj.isNull("planId")) null else obj.optString("planId"),
                    pairCode = pairCode,
                    modeId = modeId,
                    planTypeOrExpiry = obj.optString("planTypeOrExpiry", "scalp"),
                    directionId = directionId,
                    entryPrice = entryPrice,
                    stopPrice = if (obj.isNull("stopPrice")) null else obj.optDouble("stopPrice"),
                    targetPrice = if (obj.isNull("targetPrice")) null else obj.optDouble("targetPrice"),
                    riskAmount = riskAmount,
                    resultId = obj.optString("result", JournalResult.PENDING.id),
                    rResult = if (obj.isNull("rResult")) null else obj.optDouble("rResult"),
                    payoutPct = if (obj.isNull("payoutPct")) null else obj.optDouble("payoutPct"),
                    pnlAmount = obj.optDouble("pnlAmount", 0.0),
                    openedAtUtcSec = obj.optLong("openedAtUtcSec", TimeUtils.nowUtcSec()),
                    closedAtUtcSec = if (obj.isNull("closedAtUtcSec")) null else obj.optLong("closedAtUtcSec"),
                    note = obj.optString("note", "")
                )
            )
        }
        if (toInsert.isNotEmpty()) {
            dao.insertJournalEntries(toInsert)
        }
        return toInsert.size
    }

    private fun JournalEntryEntity.toDomain() = JournalEntry(
        id = id,
        planId = planId,
        pairCode = pairCode,
        mode = if (modeId == TradeMode.FIXED_TIME.id) TradeMode.FIXED_TIME else TradeMode.FOREX,
        planTypeOrExpiry = planTypeOrExpiry,
        direction = if (directionId == Direction.SELL.id) Direction.SELL else Direction.BUY,
        entryPrice = entryPrice,
        stopPrice = stopPrice,
        targetPrice = targetPrice,
        riskAmount = riskAmount,
        result = JournalResult.entries.firstOrNull { it.id == resultId } ?: JournalResult.PENDING,
        rResult = rResult,
        payoutPct = payoutPct,
        pnlAmount = pnlAmount,
        openedAtUtcSec = openedAtUtcSec,
        closedAtUtcSec = closedAtUtcSec,
        note = note
    )

    private fun JournalEntry.toEntity() = JournalEntryEntity(
        id = id,
        planId = planId,
        pairCode = pairCode,
        modeId = mode.id,
        planTypeOrExpiry = planTypeOrExpiry,
        directionId = direction.id,
        entryPrice = entryPrice,
        stopPrice = stopPrice,
        targetPrice = targetPrice,
        riskAmount = riskAmount,
        resultId = result.id,
        rResult = rResult,
        payoutPct = payoutPct,
        pnlAmount = pnlAmount,
        openedAtUtcSec = openedAtUtcSec,
        closedAtUtcSec = closedAtUtcSec,
        note = note
    )
}
