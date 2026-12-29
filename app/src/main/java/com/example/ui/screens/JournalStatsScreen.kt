package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.AppConfig
import com.example.core.AppStrings
import com.example.core.PriceFormatter
import com.example.core.TimeUtils
import com.example.data.model.BacktestBreakdownItem
import com.example.data.model.Direction
import com.example.data.model.FixedExpiry
import com.example.data.model.FixedTimeBacktestStats
import com.example.data.model.ForexBacktestStats
import com.example.data.model.JournalEntry
import com.example.data.model.JournalResult
import com.example.data.model.PairCatalog
import com.example.data.model.PlanType
import com.example.data.model.TradeMode
import com.example.ui.JournalSummaryStats
import com.example.ui.LiveTrackRecordStats
import com.example.ui.MoneyUiState
import com.example.ui.components.DirectionPill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FooterDisclaimer
import com.example.ui.components.LowSampleBadge
import com.example.ui.components.LtrMonoText
import com.example.ui.components.NotValidatedBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalBanner
import com.example.ui.theme.DownSellContainer
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.TerminalAccentGold
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalDownSell
import com.example.ui.theme.TerminalInfoViolet
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurface2
import com.example.ui.theme.TerminalText
import com.example.ui.theme.TerminalTextMuted
import com.example.ui.theme.TerminalUpBuy
import com.example.ui.theme.UpBuyContainer
import com.example.ui.theme.VioletContainer
import kotlin.math.abs

@Composable
fun JournalStatsScreen(
    uiState: MoneyUiState,
    config: AppConfig,
    strings: AppStrings,
    entries: List<JournalEntry>,
    journalStats: JournalSummaryStats,
    liveTrack: LiveTrackRecordStats,
    forexBacktestMap: Map<String, ForexBacktestStats>,
    fixedBacktestMap: Map<String, FixedTimeBacktestStats>,
    onAddManualTrade: (String, TradeMode, String, Direction, Double, Double?, Double?, Double, String) -> Unit,
    onSetResult: (JournalEntry, JournalResult) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onRunBacktest: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var breakdownTab by remember { mutableStateOf("pair") }

    val forexAll = forexBacktestMap["all"]
    val fixedAll = fixedBacktestMap["all"]
    val breakEvenPct = config.breakEvenWinRatePct()
    val dailyLossLimitAmt = config.accountBalance * (config.dailyLossLimitPercent / 100.0)
    val dailyLossHit = journalStats.todayPnlAmount <= -dailyLossLimitAmt

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(TerminalBg)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Spacer(modifier = Modifier.height(6.dp)) }

        // Title + Export / Import row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.journalTitle,
                    color = TerminalText,
                    style = MaterialTheme.typography.headlineSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = onImportJson,
                        modifier = Modifier.testTag("import_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Upload,
                            contentDescription = strings.importJson,
                            tint = TerminalTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onExportJson,
                        modifier = Modifier.testTag("export_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = strings.exportJson,
                            tint = TerminalAccentGold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Daily loss limit red alert banner
        if (dailyLossHit) {
            item {
                TerminalBanner(
                    icon = Icons.Outlined.WarningAmber,
                    text = "${strings.stopTradingToday} — ${
                        strings.dailyLossReachedDetail(
                            PriceFormatter.formatMoney(abs(journalStats.todayPnlAmount)),
                            PriceFormatter.formatMoney(dailyLossLimitAmt)
                        )
                    }",
                    accentColor = TerminalDownSell,
                    containerColor = DownSellContainer
                )
            }
        }

        // Quick Add Trade + Run Backtest CTA row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TerminalAccentGold,
                        contentColor = TerminalBg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_trade_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.addTrade, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }

                OutlinedButton(
                    onClick = onRunBacktest,
                    enabled = !uiState.isRunningBacktest,
                    border = BorderStroke(1.dp, TerminalInfoViolet.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("run_backtest_button")
                ) {
                    if (uiState.isRunningBacktest) {
                        CircularProgressIndicator(
                            color = TerminalInfoViolet,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            tint = TerminalInfoViolet,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (uiState.isRunningBacktest) strings.runningBacktest else strings.runBacktest,
                        color = TerminalInfoViolet,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Fixed Time Break-Even Bar
        item {
            Surface(
                color = TerminalSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.breakEvenTitle,
                            color = TerminalText,
                            style = MaterialTheme.typography.titleSmall
                        )
                        LtrMonoText(
                            text = "~${PriceFormatter.formatPct(breakEvenPct, 1)}",
                            color = TerminalAccentGold,
                            fontSizeSp = 14f,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val measuredWr = if (journalStats.fixedClosed > 0) {
                        journalStats.fixedWinRatePct
                    } else {
                        fixedAll?.winRatePct ?: 0.0
                    }
                    val measuredCount = if (journalStats.fixedClosed > 0) journalStats.fixedClosed else (fixedAll?.totalTrades ?: 0)
                    val isAbove = measuredWr >= breakEvenPct && measuredCount > 0

                    // Comparison bar
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(TerminalSurface2)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((measuredWr / 100.0).toFloat().coerceIn(0f, 1f))
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isAbove) TerminalUpBuy else TerminalDownSell.copy(alpha = 0.85f))
                            )
                            // Break-even marker line
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((breakEvenPct / 100.0).toFloat().coerceIn(0.05f, 0.95f))
                                    .height(10.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .height(10.dp)
                                        .background(TerminalAccentGold)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.payoutLabel}: ${PriceFormatter.formatPct(config.fixedTimePayoutPercent, 0)}",
                            color = TerminalTextMuted,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            LtrMonoText(
                                text = "${strings.measuredWinRate}: ${PriceFormatter.formatPct(measuredWr, 1)} (n=$measuredCount)",
                                color = if (isAbove) TerminalUpBuy else TerminalTextMuted,
                                fontSizeSp = 11f
                            )
                            if (measuredCount in 1..99) {
                                LowSampleBadge(strings, measuredCount)
                            }
                        }
                    }
                    if (fixedAll?.isNotValidated == true) {
                        NotValidatedBadge(strings)
                    }
                }
            }
        }

        // Backtest vs Your Actual Journal vs Live Track Record
        item {
            Surface(
                color = TerminalSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.backtestVsActual,
                            color = TerminalText,
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (forexAll != null) {
                            when {
                                forexAll.isNotValidated -> NotValidatedBadge(strings)
                                forexAll.isLowSample -> LowSampleBadge(strings, forexAll.totalTrades)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Backtest column
                        StatsColumnBox(
                            title = strings.backtestLabel,
                            accent = TerminalInfoViolet,
                            rows = listOf(
                                strings.tradesCount to "${forexAll?.totalTrades ?: 0}",
                                strings.tp1Hit to PriceFormatter.formatPct(forexAll?.tp1HitPct ?: 0.0),
                                strings.tp2Hit to PriceFormatter.formatPct(forexAll?.tp2HitPct ?: 0.0),
                                strings.expectancyR to PriceFormatter.formatSignedR(forexAll?.expectancyR ?: 0.0),
                                strings.maxDrawdown to PriceFormatter.formatR(forexAll?.maxDrawdownR ?: 0.0) + "R",
                                strings.maxLoseStreak to "${forexAll?.longestLosingStreak ?: 0}"
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        // Actual Journal column
                        StatsColumnBox(
                            title = strings.actualJournalLabel,
                            accent = TerminalAccentGold,
                            rows = listOf(
                                strings.tradesCount to "${journalStats.totalClosed}",
                                "Win Rate" to PriceFormatter.formatPct(journalStats.winRatePct),
                                strings.markWin to "${journalStats.wins}",
                                strings.markLoss to "${journalStats.losses}",
                                strings.avgR to PriceFormatter.formatSignedR(journalStats.avgR),
                                "Today P&L" to PriceFormatter.formatSignedMoney(journalStats.todayPnlAmount)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Live Track Record strip (separate from manual journal)
                    Surface(
                        color = TerminalSurface2,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.liveTrackRecord,
                                color = TerminalTextMuted,
                                style = MaterialTheme.typography.labelSmall
                            )
                            LtrMonoText(
                                text = "n=${liveTrack.closedCount} • W:${liveTrack.winCount} L:${liveTrack.stoppedCount} (${PriceFormatter.formatPct(liveTrack.winRatePct, 0)})",
                                color = TerminalText,
                                fontSizeSp = 11f
                            )
                        }
                    }

                    // Demo 100-trade progress
                    Text(
                        text = strings.demoRecommend(journalStats.totalClosed),
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        // Equity Curve in R (Backtest vs Actual)
        item {
            EquityCurveCard(
                title = strings.equityCurveTitle,
                emptyText = strings.noEquityYet,
                backtestCurve = forexAll?.equityCurveR.orEmpty(),
                journalCurve = journalStats.equityCurveR
            )
        }

        // Breakdown diagnostics
        if (forexAll != null && forexAll.totalTrades > 0) {
            item {
                Surface(
                    color = TerminalSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.breakdownTitle,
                            color = TerminalText,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "pair" to strings.byPair,
                                "type" to strings.byPlanType,
                                "score" to strings.byScore,
                                "session" to strings.bySession
                            ).forEach { (id, lbl) ->
                                val selected = breakdownTab == id
                                Surface(
                                    color = if (selected) VioletContainer else TerminalSurface2,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (selected) TerminalInfoViolet else TerminalBorder),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { breakdownTab = id }
                                ) {
                                    Text(
                                        text = lbl,
                                        color = if (selected) TerminalInfoViolet else TerminalTextMuted,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        val items = when (breakdownTab) {
                            "type" -> forexAll.byPlanType
                            "score" -> forexAll.byScoreBucket
                            "session" -> forexAll.bySession
                            else -> forexAll.byPair
                        }
                        items.forEach { row ->
                            BreakdownRow(row, strings)
                        }
                    }
                }
            }
        }

        // Manual Journal List Header
        item {
            Text(
                text = "${strings.manualJournal} (${entries.size})",
                color = TerminalText,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (entries.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.HistoryEdu,
                    title = strings.emptyJournal,
                    subtitle = strings.emptyJournalHint,
                    actionLabel = strings.addTrade,
                    onAction = { showAddDialog = true }
                )
            }
        } else {
            items(entries, key = { it.id }) { entry ->
                JournalEntryCard(
                    entry = entry,
                    strings = strings,
                    onSetResult = { res -> onSetResult(entry, res) },
                    onDelete = { onDeleteEntry(entry.id) }
                )
            }
        }

        item {
            FooterDisclaimer(
                strings = strings,
                lastUpdatedUtcSec = uiState.lastSyncedUtcSec
            )
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showAddDialog) {
        AddJournalTradeDialog(
            config = config,
            strings = strings,
            onDismiss = { showAddDialog = false },
            onSave = { pair, mode, label, dir, entry, stop, target, risk, note ->
                onAddManualTrade(pair, mode, label, dir, entry, stop, target, risk, note)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun StatsColumnBox(
    title: String,
    accent: Color,
    rows: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    Surface(
        color = TerminalSurface2,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = title,
                color = accent,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            HorizontalDivider(color = TerminalBorder.copy(alpha = 0.6f))
            rows.forEach { (k, v) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = k,
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    LtrMonoText(
                        text = v,
                        color = TerminalText,
                        fontSizeSp = 11f,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun EquityCurveCard(
    title: String,
    emptyText: String,
    backtestCurve: List<Double>,
    journalCurve: List<Double>
) {
    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = TerminalText, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("● Backtest", color = TerminalInfoViolet, style = MaterialTheme.typography.labelSmall)
                    Text("● Journal", color = TerminalAccentGold, style = MaterialTheme.typography.labelSmall)
                }
            }
            if (backtestCurve.size < 2 && journalCurve.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(emptyText, color = TerminalTextMuted, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(125.dp)
                    ) {
                        val allVals = (backtestCurve + journalCurve + listOf(0.0))
                        val minV = allVals.minOrNull() ?: -1.0
                        val maxV = allVals.maxOrNull() ?: 1.0
                        val span = (maxV - minV).coerceAtLeast(1.0)
                        val pad = 8.dp.toPx()
                        val w = size.width - pad * 2
                        val h = size.height - pad * 2

                        fun yOf(v: Double): Float = pad + h * (1f - ((v - minV) / span).toFloat())

                        // Zero baseline
                        val y0 = yOf(0.0)
                        drawLine(
                            color = TerminalBorder,
                            start = Offset(pad, y0),
                            end = Offset(pad + w, y0),
                            strokeWidth = 1.5f
                        )

                        fun drawCurve(points: List<Double>, color: Color) {
                            if (points.size < 2) return
                            val path = Path()
                            points.forEachIndexed { i, v ->
                                val x = pad + w * (i.toFloat() / (points.size - 1))
                                val y = yOf(v)
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, color = color, style = Stroke(width = 2.dp.toPx()))
                        }

                        drawCurve(backtestCurve, TerminalInfoViolet)
                        drawCurve(journalCurve, TerminalAccentGold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakdownRow(item: BacktestBreakdownItem, strings: AppStrings) {
    val expColor = if (item.expectancyR >= 0) TerminalUpBuy else TerminalDownSell
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LtrMonoText(text = item.key.uppercase(), color = TerminalText, fontSizeSp = 11f, fontWeight = FontWeight.Bold)
            LtrMonoText(text = "n=${item.trades}", color = TerminalTextMuted, fontSizeSp = 10f)
            if (item.isNotValidated) NotValidatedBadge(strings)
            else if (item.isLowSample) LowSampleBadge(strings, item.trades)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LtrMonoText(
                text = PriceFormatter.formatPct(item.winRatePct, 0),
                color = TerminalTextMuted,
                fontSizeSp = 11f
            )
            LtrMonoText(
                text = PriceFormatter.formatSignedR(item.expectancyR),
                color = expColor,
                fontSizeSp = 11f,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun JournalEntryCard(
    entry: JournalEntry,
    strings: AppStrings,
    onSetResult: (JournalResult) -> Unit,
    onDelete: () -> Unit
) {
    val pair = PairCatalog.byCode(entry.pairCode)
    val resultColor = when (entry.result) {
        JournalResult.WIN -> TerminalUpBuy
        JournalResult.LOSS -> TerminalDownSell
        JournalResult.BREAK_EVEN -> TerminalAccentGold
        JournalResult.PENDING -> TerminalInfoViolet
    }
    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LtrMonoText(pair.symbol, TerminalText, 13f, FontWeight.Bold)
                    DirectionPill(
                        direction = entry.direction,
                        label = strings.directionLabel(entry.direction, entry.mode == TradeMode.FIXED_TIME),
                        compact = true
                    )
                    StatusPill(strings.journalResultLabel(entry.result), resultColor)
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = strings.delete,
                        tint = TerminalTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LtrMonoText(
                    text = "EN ${PriceFormatter.formatPrice(entry.entryPrice, entry.pairCode)} • Risk ${PriceFormatter.formatMoney(entry.riskAmount)}",
                    color = TerminalTextMuted,
                    fontSizeSp = 11f
                )
                LtrMonoText(
                    text = if (entry.result == JournalResult.PENDING) {
                        TimeUtils.formatCairoDateTime(entry.openedAtUtcSec)
                    } else {
                        "${PriceFormatter.formatSignedMoney(entry.pnlAmount)} (${PriceFormatter.formatSignedR(entry.rResult ?: 0.0)})"
                    },
                    color = if (entry.result == JournalResult.PENDING) TerminalTextMuted else resultColor,
                    fontSizeSp = 11f,
                    fontWeight = FontWeight.Bold
                )
            }

            if (entry.note.isNotBlank()) {
                Text(
                    text = entry.note,
                    color = TerminalTextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // 2-tap result buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ResultQuickButton(
                    label = strings.markWin,
                    selected = entry.result == JournalResult.WIN,
                    color = TerminalUpBuy,
                    bg = UpBuyContainer,
                    onClick = { onSetResult(JournalResult.WIN) },
                    modifier = Modifier.weight(1f)
                )
                ResultQuickButton(
                    label = strings.markLoss,
                    selected = entry.result == JournalResult.LOSS,
                    color = TerminalDownSell,
                    bg = DownSellContainer,
                    onClick = { onSetResult(JournalResult.LOSS) },
                    modifier = Modifier.weight(1f)
                )
                ResultQuickButton(
                    label = strings.markBe,
                    selected = entry.result == JournalResult.BREAK_EVEN,
                    color = TerminalAccentGold,
                    bg = GoldContainer,
                    onClick = { onSetResult(JournalResult.BREAK_EVEN) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ResultQuickButton(
    label: String,
    selected: Boolean,
    color: Color,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) bg else TerminalSurface2,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (selected) color else TerminalBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) color else TerminalTextMuted,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            )
        }
    }
}

@Composable
private fun AddJournalTradeDialog(
    config: AppConfig,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onSave: (String, TradeMode, String, Direction, Double, Double?, Double?, Double, String) -> Unit
) {
    val activePairs = config.activePairs()
    var pairCode by remember { mutableStateOf(activePairs.firstOrNull()?.code ?: "EURUSD") }
    var pairMenu by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(TradeMode.FOREX) }
    var direction by remember { mutableStateOf(Direction.BUY) }
    var entryText by remember { mutableStateOf("1.0850") }
    var stopText by remember { mutableStateOf("1.0825") }
    var targetText by remember { mutableStateOf("1.0890") }
    var riskText by remember {
        mutableStateOf(PriceFormatter.formatDecimal(config.accountBalance * config.riskPercent / 100.0, 2))
    }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TerminalSurface,
        title = { Text(strings.addTrade, color = TerminalText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Pair picker
                Box {
                    OutlinedButton(
                        onClick = { pairMenu = true },
                        border = BorderStroke(1.dp, TerminalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LtrMonoText(PairCatalog.byCode(pairCode).symbol, TerminalAccentGold, 13f, FontWeight.Bold)
                    }
                    DropdownMenu(
                        expanded = pairMenu,
                        onDismissRequest = { pairMenu = false },
                        containerColor = TerminalSurface2
                    ) {
                        activePairs.forEach { p ->
                            DropdownMenuItem(
                                text = { LtrMonoText(p.symbol, TerminalText, 13f) },
                                onClick = {
                                    pairCode = p.code
                                    pairMenu = false
                                }
                            )
                        }
                    }
                }

                // Mode & Direction pills
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ResultQuickButton(
                        strings.forexMode, mode == TradeMode.FOREX, TerminalAccentGold, GoldContainer,
                        onClick = { mode = TradeMode.FOREX }, modifier = Modifier.weight(1f)
                    )
                    ResultQuickButton(
                        strings.fixedTimeMode, mode == TradeMode.FIXED_TIME, TerminalInfoViolet, VioletContainer,
                        onClick = { mode = TradeMode.FIXED_TIME }, modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ResultQuickButton(
                        strings.directionLabel(Direction.BUY, mode == TradeMode.FIXED_TIME),
                        direction == Direction.BUY, TerminalUpBuy, UpBuyContainer,
                        onClick = { direction = Direction.BUY }, modifier = Modifier.weight(1f)
                    )
                    ResultQuickButton(
                        strings.directionLabel(Direction.SELL, mode == TradeMode.FIXED_TIME),
                        direction == Direction.SELL, TerminalDownSell, DownSellContainer,
                        onClick = { direction = Direction.SELL }, modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = entryText,
                    onValueChange = { entryText = it },
                    label = { Text(strings.actualEntry) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (mode == TradeMode.FOREX) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = stopText,
                            onValueChange = { stopText = it },
                            label = { Text(strings.stop) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = targetText,
                            onValueChange = { targetText = it },
                            label = { Text(strings.target1) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = riskText,
                    onValueChange = { riskText = it },
                    label = { Text(strings.riskAmountLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(strings.note) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val en = entryText.toDoubleOrNull() ?: return@Button
                    val rk = riskText.toDoubleOrNull()?.coerceAtLeast(0.1) ?: 10.0
                    val sl = if (mode == TradeMode.FOREX) stopText.toDoubleOrNull() else null
                    val tp = if (mode == TradeMode.FOREX) targetText.toDoubleOrNull() else null
                    val label = if (mode == TradeMode.FOREX) PlanType.SCALP.id else FixedExpiry.M15.id
                    onSave(pairCode, mode, label, direction, en, sl, tp, rk, noteText)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TerminalAccentGold, contentColor = TerminalBg)
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, color = TerminalTextMuted)
            }
        }
    )
}
