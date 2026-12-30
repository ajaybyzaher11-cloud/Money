package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.PriceFormatter
import com.example.core.TimeUtils
import com.example.data.model.Candle
import com.example.data.model.IndicatorSnapshot
import com.example.data.model.Timeframe
import com.example.data.model.TradePlan
import com.example.ui.theme.GridLineColor
import com.example.ui.theme.TerminalAccentGold
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalDownSell
import com.example.ui.theme.TerminalInfoViolet
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalText
import com.example.ui.theme.TerminalTextMuted
import com.example.ui.theme.TerminalUpBuy
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Interactive dark-terminal Candlestick Chart rendered via Compose Canvas.
 * Always locked to LTR for price/time axes regardless of app Arabic/English language.
 * Draws: Candlesticks, EMA20/EMA50 overlays, S/R zones, Entry/Stop/T1/T2 lines, crosshair.
 */
@Composable
fun CandlestickChart(
    candles: List<Candle>,
    snapshot: IndicatorSnapshot?,
    plan: TradePlan?,
    pairCode: String,
    timeframe: Timeframe,
    emptyText: String,
    zoomHint: String,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            color = TerminalBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, TerminalBorder),
            modifier = modifier.fillMaxWidth()
        ) {
            if (candles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emptyText,
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                return@Surface
            }

            val minAllowed = min(20, candles.size).coerceAtLeast(1)
            val maxAllowed = min(180, candles.size).coerceAtLeast(minAllowed)
            var visibleCount by remember(pairCode, timeframe) {
                mutableIntStateOf(min(70, candles.size).coerceIn(minAllowed, maxAllowed))
            }
            var panOffset by remember(pairCode, timeframe) { mutableFloatStateOf(0f) } // candles from right edge
            var selectedIdx by remember(pairCode, timeframe) { mutableStateOf<Int?>(null) }

            val clampedVisible = visibleCount.coerceIn(minAllowed, maxAllowed)
            val maxPan = (candles.size - clampedVisible).coerceAtLeast(0).toFloat()
            val safePan = panOffset.coerceIn(0f, maxPan)
            val endIndex = (candles.size - safePan.roundToInt()).coerceIn(clampedVisible, candles.size)
            val startIndex = (endIndex - clampedVisible).coerceAtLeast(0)
            val slice = candles.subList(startIndex, endIndex)

            val activeCandle = selectedIdx?.let { candles.getOrNull(it) } ?: candles.lastOrNull()

            Column(modifier = Modifier.fillMaxWidth()) {
                // Legend + OHLC bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TerminalSurface)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeCandle != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LtrMonoText(
                                text = "O ${PriceFormatter.formatPrice(activeCandle.open, pairCode)}",
                                color = TerminalTextMuted,
                                fontSizeSp = 10f
                            )
                            LtrMonoText(
                                text = "H ${PriceFormatter.formatPrice(activeCandle.high, pairCode)}",
                                color = TerminalUpBuy,
                                fontSizeSp = 10f
                            )
                            LtrMonoText(
                                text = "L ${PriceFormatter.formatPrice(activeCandle.low, pairCode)}",
                                color = TerminalDownSell,
                                fontSizeSp = 10f
                            )
                            LtrMonoText(
                                text = "C ${PriceFormatter.formatPrice(activeCandle.close, pairCode)}",
                                color = TerminalText,
                                fontSizeSp = 10f,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("EMA20", color = TerminalAccentGold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text("EMA50", color = TerminalInfoViolet, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(265.dp)
                        .pointerInput(candles.size, pairCode, timeframe) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                if (zoom != 1f) {
                                    val newCount = (visibleCount / zoom).roundToInt()
                                        .coerceIn(minAllowed, maxAllowed)
                                    visibleCount = newCount
                                }
                                if (pan.x != 0f && size.width > 0) {
                                    val candlePx = (size.width * 0.80f) / clampedVisible.toFloat().coerceAtLeast(1f)
                                    val deltaCandles = pan.x / candlePx.coerceAtLeast(1f)
                                    panOffset = (panOffset + deltaCandles).coerceIn(0f, maxPan)
                                }
                            }
                        }
                        .pointerInput(startIndex, endIndex, pairCode, timeframe) {
                            detectTapGestures { offset ->
                                val plotW = size.width - 68.dp.toPx()
                                if (plotW > 0f && slice.isNotEmpty()) {
                                    val rel = (offset.x / plotW).coerceIn(0f, 0.999f)
                                    val local = (rel * slice.size).toInt().coerceIn(0, slice.lastIndex)
                                    val globalIdx = startIndex + local
                                    selectedIdx = if (selectedIdx == globalIdx) null else globalIdx
                                }
                            }
                        }
                ) {
                    val axisPaint = remember {
                        Paint().apply {
                            color = TerminalTextMuted.toArgb()
                            textSize = 26f
                            isAntiAlias = true
                            typeface = Typeface.MONOSPACE
                        }
                    }
                    val tagPaint = remember {
                        Paint().apply {
                            textSize = 23f
                            isAntiAlias = true
                            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        }
                    }

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rightAxisWidth = 64.dp.toPx()
                        val bottomAxisHeight = 20.dp.toPx()
                        val topPad = 10.dp.toPx()
                        val leftPad = 4.dp.toPx()

                        val plotWidth = (size.width - rightAxisWidth - leftPad).coerceAtLeast(1f)
                        val plotHeight = (size.height - bottomAxisHeight - topPad).coerceAtLeast(1f)

                        var minPrice = slice.minOf { it.low }
                        var maxPrice = slice.maxOf { it.high }

                        // Include active plan horizontal levels gently if reasonably close
                        if (plan != null) {
                            val span = (maxPrice - minPrice).coerceAtLeast(1e-6)
                            val planLevels = listOf(plan.entry, plan.stop, plan.target1, plan.target2)
                            for (lvl in planLevels) {
                                if (lvl in (minPrice - span * 0.65)..(maxPrice + span * 0.65)) {
                                    minPrice = min(minPrice, lvl)
                                    maxPrice = max(maxPrice, lvl)
                                }
                            }
                        }
                        val pricePadding = (maxPrice - minPrice).coerceAtLeast(1e-6) * 0.08
                        minPrice -= pricePadding
                        maxPrice += pricePadding
                        val priceRange = (maxPrice - minPrice).coerceAtLeast(1e-6)

                        fun yForPrice(p: Double): Float {
                            val norm = ((p - minPrice) / priceRange).toFloat()
                            return topPad + plotHeight * (1f - norm)
                        }

                        // Grid lines + right price axis
                        val gridSteps = 5
                        for (i in 0..gridSteps) {
                            val frac = i.toFloat() / gridSteps
                            val y = topPad + plotHeight * frac
                            val price = maxPrice - priceRange * frac
                            drawLine(
                                color = GridLineColor,
                                start = Offset(leftPad, y),
                                end = Offset(leftPad + plotWidth, y),
                                strokeWidth = 1f
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                PriceFormatter.formatPrice(price, pairCode),
                                leftPad + plotWidth + 5.dp.toPx(),
                                y + 8f,
                                axisPaint
                            )
                        }

                        // Support / Resistance shaded zones
                        snapshot?.let { snap ->
                            for (s in snap.supportZones) {
                                if (s.upperBound < minPrice || s.lowerBound > maxPrice) continue
                                val yTop = yForPrice(s.upperBound).coerceIn(topPad, topPad + plotHeight)
                                val yBot = yForPrice(s.lowerBound).coerceIn(topPad, topPad + plotHeight)
                                drawRect(
                                    color = TerminalUpBuy.copy(alpha = 0.08f),
                                    topLeft = Offset(leftPad, yTop),
                                    size = Size(plotWidth, max(3f, yBot - yTop))
                                )
                            }
                            for (r in snap.resistanceZones) {
                                if (r.upperBound < minPrice || r.lowerBound > maxPrice) continue
                                val yTop = yForPrice(r.upperBound).coerceIn(topPad, topPad + plotHeight)
                                val yBot = yForPrice(r.lowerBound).coerceIn(topPad, topPad + plotHeight)
                                drawRect(
                                    color = TerminalDownSell.copy(alpha = 0.08f),
                                    topLeft = Offset(leftPad, yTop),
                                    size = Size(plotWidth, max(3f, yBot - yTop))
                                )
                            }
                        }

                        // Candlesticks
                        val slotW = plotWidth / slice.size.coerceAtLeast(1)
                        val bodyW = (slotW * 0.62f).coerceIn(2f, 12.dp.toPx())

                        for (i in slice.indices) {
                            val c = slice[i]
                            val cx = leftPad + (i + 0.5f) * slotW
                            val isBull = c.close >= c.open
                            val color = if (isBull) TerminalUpBuy else TerminalDownSell

                            val yHigh = yForPrice(c.high)
                            val yLow = yForPrice(c.low)
                            val yOpen = yForPrice(c.open)
                            val yClose = yForPrice(c.close)

                            drawLine(
                                color = color,
                                start = Offset(cx, yHigh),
                                end = Offset(cx, yLow),
                                strokeWidth = 1.4.dp.toPx()
                            )
                            val bodyTop = min(yOpen, yClose)
                            val bodyH = max(1.5.dp.toPx(), kotlin.math.abs(yClose - yOpen))
                            drawRect(
                                color = color,
                                topLeft = Offset(cx - bodyW / 2f, bodyTop),
                                size = Size(bodyW, bodyH)
                            )
                        }

                        // EMA 20 & EMA 50 overlays
                        fun drawEmaSeries(series: List<Double?>, color: Color) {
                            val path = Path()
                            var started = false
                            for (i in slice.indices) {
                                val v = series.getOrNull(startIndex + i) ?: continue
                                val x = leftPad + (i + 0.5f) * slotW
                                val y = yForPrice(v)
                                if (!started) {
                                    path.moveTo(x, y)
                                    started = true
                                } else {
                                    path.lineTo(x, y)
                                }
                            }
                            if (started) {
                                drawPath(path = path, color = color, style = Stroke(width = 1.4.dp.toPx()))
                            }
                        }
                        snapshot?.let {
                            drawEmaSeries(it.ema20, TerminalAccentGold.copy(alpha = 0.9f))
                            drawEmaSeries(it.ema50, TerminalInfoViolet.copy(alpha = 0.85f))
                        }

                        // Entry / Stop / T1 / T2 horizontal plan lines
                        if (plan != null) {
                            val dashed = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            fun drawLevel(price: Double, label: String, color: Color, isDashed: Boolean) {
                                if (price !in minPrice..maxPrice) return
                                val y = yForPrice(price)
                                drawLine(
                                    color = color,
                                    start = Offset(leftPad, y),
                                    end = Offset(leftPad + plotWidth, y),
                                    strokeWidth = 1.4.dp.toPx(),
                                    pathEffect = if (isDashed) dashed else null
                                )
                                tagPaint.color = color.toArgb()
                                val textWidth = tagPaint.measureText(label)
                                drawRect(
                                    color = TerminalBg.copy(alpha = 0.88f),
                                    topLeft = Offset(leftPad + 4f, y - 22f),
                                    size = Size(textWidth + 10f, 24f)
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    label,
                                    leftPad + 9f,
                                    y - 5f,
                                    tagPaint
                                )
                            }

                            drawLevel(
                                plan.target2,
                                "T2 ${PriceFormatter.formatPrice(plan.target2, pairCode)}",
                                TerminalUpBuy,
                                true
                            )
                            drawLevel(
                                plan.target1,
                                "T1 ${PriceFormatter.formatPrice(plan.target1, pairCode)}",
                                TerminalUpBuy,
                                true
                            )
                            drawLevel(
                                plan.entry,
                                "EN ${PriceFormatter.formatPrice(plan.entry, pairCode)}",
                                TerminalText,
                                false
                            )
                            drawLevel(
                                plan.stop,
                                "SL ${PriceFormatter.formatPrice(plan.stop, pairCode)}",
                                TerminalDownSell,
                                true
                            )
                        }

                        // Live current price dashed line & right-axis pill badge
                        candles.lastOrNull()?.let { latest ->
                            if (latest.close in minPrice..maxPrice) {
                                val ly = yForPrice(latest.close)
                                val liveColor = if (latest.close >= latest.open) TerminalUpBuy else TerminalDownSell
                                val liveDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                drawLine(
                                    color = liveColor.copy(alpha = 0.85f),
                                    start = Offset(leftPad, ly),
                                    end = Offset(leftPad + plotWidth, ly),
                                    strokeWidth = 1.2.dp.toPx(),
                                    pathEffect = liveDash
                                )
                                val liveText = PriceFormatter.formatPrice(latest.close, pairCode)
                                val badgeW = (rightAxisWidth - 4.dp.toPx()).coerceAtLeast(tagPaint.measureText(liveText) + 10f)
                                val badgeH = 18.dp.toPx()
                                val badgeTop = (ly - badgeH / 2f).coerceIn(topPad, topPad + plotHeight - badgeH)
                                drawRoundRect(
                                    color = liveColor,
                                    topLeft = Offset(leftPad + plotWidth + 2.dp.toPx(), badgeTop),
                                    size = Size(badgeW, badgeH),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                                val prevColor = tagPaint.color
                                tagPaint.color = TerminalBg.toArgb()
                                drawContext.canvas.nativeCanvas.drawText(
                                    liveText,
                                    leftPad + plotWidth + 6.dp.toPx(),
                                    badgeTop + badgeH - 5.dp.toPx(),
                                    tagPaint
                                )
                                tagPaint.color = prevColor
                            }
                        }

                        // Crosshair selection line
                        selectedIdx?.let { global ->
                            if (global in startIndex until endIndex) {
                                val local = global - startIndex
                                val x = leftPad + (local + 0.5f) * slotW
                                val y = yForPrice(candles[global].close)
                                val crossDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                drawLine(
                                    color = TerminalTextMuted.copy(alpha = 0.7f),
                                    start = Offset(x, topPad),
                                    end = Offset(x, topPad + plotHeight),
                                    strokeWidth = 1f,
                                    pathEffect = crossDash
                                )
                                drawLine(
                                    color = TerminalTextMuted.copy(alpha = 0.7f),
                                    start = Offset(leftPad, y),
                                    end = Offset(leftPad + plotWidth, y),
                                    strokeWidth = 1f,
                                    pathEffect = crossDash
                                )
                            }
                        }

                        // Bottom time axis labels (Cairo time, LTR)
                        val isDaily = timeframe == Timeframe.D1 || timeframe == Timeframe.W1
                        val isSeconds = timeframe == Timeframe.S1
                        val labelIndexes = listOf(0, slice.size / 3, (slice.size * 2) / 3, slice.lastIndex).distinct()
                        for (idx in labelIndexes) {
                            val c = slice[idx]
                            val x = leftPad + idx * slotW
                            val label = TimeUtils.formatChartAxisLabel(c.timeUtcSec, isDaily, isSeconds)
                            drawContext.canvas.nativeCanvas.drawText(
                                label,
                                x.coerceIn(leftPad, leftPad + plotWidth - 46.dp.toPx()),
                                size.height - 5.dp.toPx(),
                                axisPaint
                            )
                        }
                    }
                }

                // Subtle gesture hint
                Text(
                    text = zoomHint,
                    color = TerminalTextMuted.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TerminalSurface)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
