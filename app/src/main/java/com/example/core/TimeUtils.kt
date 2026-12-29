package com.example.core

import com.example.data.model.MarketSession
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * API 24-compatible time helper using UTC internally and Africa/Cairo for all UI display.
 */
object TimeUtils {
    private val UTC_TZ: TimeZone = TimeZone.getTimeZone("UTC")
    private val CAIRO_TZ: TimeZone = TimeZone.getTimeZone("Africa/Cairo")

    fun nowUtcSec(): Long = System.currentTimeMillis() / 1000L

    fun formatCairoTime(epochSec: Long): String {
        if (epochSec <= 0L) return "--:--"
        val sdf = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = CAIRO_TZ }
        return sdf.format(Date(epochSec * 1000L))
    }

    fun formatCairoDateTime(epochSec: Long): String {
        if (epochSec <= 0L) return "--"
        val sdf = SimpleDateFormat("dd MMM HH:mm", Locale.US).apply { timeZone = CAIRO_TZ }
        return sdf.format(Date(epochSec * 1000L))
    }

    fun formatCairoShortDate(epochSec: Long): String {
        if (epochSec <= 0L) return "--"
        val sdf = SimpleDateFormat("MM/dd", Locale.US).apply { timeZone = CAIRO_TZ }
        return sdf.format(Date(epochSec * 1000L))
    }

    fun formatChartAxisLabel(
        epochSec: Long,
        isDailyOrWeekly: Boolean,
        showSeconds: Boolean = false
    ): String {
        val pattern = when {
            isDailyOrWeekly -> "dd/MM"
            showSeconds -> "HH:mm:ss"
            else -> "HH:mm"
        }
        val sdf = SimpleDateFormat(pattern, Locale.US).apply { timeZone = CAIRO_TZ }
        return sdf.format(Date(epochSec * 1000L))
    }

    fun startOfTodayCairoUtcSec(nowSec: Long = nowUtcSec()): Long {
        val cal = Calendar.getInstance(CAIRO_TZ).apply {
            timeInMillis = nowSec * 1000L
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / 1000L
    }

    /**
     * Forex market is closed Friday ~21:00 UTC to Sunday ~22:00 UTC.
     */
    fun isForexMarketClosed(utcSec: Long = nowUtcSec()): Boolean {
        val cal = Calendar.getInstance(UTC_TZ).apply { timeInMillis = utcSec * 1000L }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return when (dow) {
            Calendar.FRIDAY -> hour >= 21
            Calendar.SATURDAY -> true
            Calendar.SUNDAY -> hour < 22
            else -> false
        }
    }

    /**
     * First 30 minutes of Forex week (Sun 22:00-22:30 UTC) or last 30 minutes (Fri 20:30-21:00 UTC).
     */
    fun isFirstOrLast30MinOfWeek(utcSec: Long): Boolean {
        val cal = Calendar.getInstance(UTC_TZ).apply { timeInMillis = utcSec * 1000L }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return (dow == Calendar.SUNDAY && hour == 22 && minute < 30) ||
            (dow == Calendar.FRIDAY && hour == 20 && minute >= 30)
    }

    /**
     * Daily rollover hour: 21:00 - 22:00 UTC.
     */
    fun isRolloverHour(utcSec: Long): Boolean {
        val cal = Calendar.getInstance(UTC_TZ).apply { timeInMillis = utcSec * 1000L }
        return cal.get(Calendar.HOUR_OF_DAY) == 21
    }

    /**
     * Session classification in UTC.
     */
    fun getSession(utcSec: Long): MarketSession {
        val cal = Calendar.getInstance(UTC_TZ).apply { timeInMillis = utcSec * 1000L }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            21 -> MarketSession.ROLLOVER
            in 12..15 -> MarketSession.OVERLAP
            in 7..11 -> MarketSession.LONDON
            in 16..20 -> MarketSession.NEW_YORK
            else -> MarketSession.ASIA
        }
    }

    fun isStale(lastUpdatedUtcSec: Long, nowSec: Long = nowUtcSec()): Boolean {
        if (lastUpdatedUtcSec <= 0L) return false
        if (isForexMarketClosed(nowSec)) return false
        return (nowSec - lastUpdatedUtcSec) > 1800L // > 30 minutes
    }

    fun bucketStartUtc(epochSec: Long, bucketSeconds: Long): Long {
        if (bucketSeconds <= 0L) return epochSec
        return (epochSec / bucketSeconds) * bucketSeconds
    }

    fun weekBucketStartUtc(epochSec: Long): Long {
        val cal = Calendar.getInstance(UTC_TZ).apply {
            timeInMillis = epochSec * 1000L
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / 1000L
    }
}
