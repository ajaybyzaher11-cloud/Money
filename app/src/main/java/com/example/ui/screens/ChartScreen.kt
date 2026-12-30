package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddChart
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AppConfig
import com.example.core.AppStrings
import com.example.core.PriceFormatter
import com.example.core.TimeUtils
import com.example.data.model.Candle
import com.example.data.model.CardDensity
import com.example.data.model.IndicatorSnapshot
import com.example.data.model.MarketPair
import com.example.data.model.PairCatalog
import com.example.data.model.PlanType
import com.example.data.model.ProviderHealth
import com.example.data.model.ScoreBreakdown
import com.example.data.model.SetupTier
import com.example.data.model.Timeframe
import com.example.data.model.TradePlan
import com.example.data.model.TrendBias
import com.example.ui.MoneyUiState
import com.example.ui.components.CandlestickChart
import com.example.ui.components.DirectionPill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FooterDisclaimer
import com.example.ui.components.LtrMonoText
import com.example.ui.components.NotValidatedBadge
import com.example.ui.components.ScoreRingGauge
import com.example.ui.components.ShimmerBox
import com.example.ui.components.StatusBannersColumn
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalBanner
import com.example.ui.components.planStatusColor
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
import com.example.ui.theme.VioletContainer

@Composable
fun ChartScreen(
    uiState: MoneyUiState,
    config: AppConfig,
    strings: AppStrings,
    candles: List<Candle>,
    snapshot: IndicatorSnapshot?,
    higherTfTrend: TrendBias,
    plans: List<TradePlan>,
    healthList: List<ProviderHealth>,
    onSelectPair: (String) -> Unit,
    onSelectPlanType: (PlanType) -> Unit,
    onSelectChartTf: (Timeframe) -> Unit,
    onLogPlan: (TradePlan) -> Unit,
    onRetry: () -> Unit,
    nextQueuedPlan: TradePlan? = null,
    queueRemainingCount: Int = 0,
    onOpenQueue: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activePairs = config.activePairs()
    val pair = PairCatalog.byCode(uiState.selectedPairCode)
    val densityPad = if (config.getDensityEnum() == CardDensity.COMPACT) 8.dp else 12.dp

    val matchingPlans = remember(plans, uiState.selectedPairCode, uiState.selectedPlanType) {
        plans.filter { it.pairCode == uiState.selectedPairCode && it.planType == uiState.selectedPlanType }
            .sortedByDescending { it.candleTimeUtcSec }
    }
    val currentPlan = matchingPlans.firstOrNull()
    val previousPlan = matchingPlans.getOrNull(1)

    val pairHealth = healthList.firstOrNull {
        it.pairCode == uiState.selectedPairCode && it.timeframeCode == uiState.selectedChartTf.code
    }
    val isUsingGoldFutures = pair.code == "XAUUSD" && pairHealth?.usedSymbol?.contains("GC=F") == true
    val isMarketClosed = !pair.isCrypto && TimeUtils.isForexMarketClosed(uiState.cairoNowSec)
    val isStale = TimeUtils.isStale(uiState.lastSyncedUtcSec, uiState.cairoNowSec)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(TerminalBg)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(densityPad)
    ) {
        item { Spacer(modifier = Modifier.height(6.dp)) }

        // Status banners
        if (isMarketClosed || isStale || uiState.isOffline || uiState.hasProviderErrors) {
            item {
                StatusBannersColumn(
                    strings = strings,
                    isMarketClosed = isMarketClosed,
                    isStale = isStale,
                    isOffline = uiState.isOffline,
                    hasProviderErrors = uiState.hasProviderErrors,
                    onRetry = onRetry
                )
            }
        }

        // Compact next-trade shortcut banner so the Trade Queue is visible right from Chart
        if (nextQueuedPlan != null) {
            item {
                val qPair = PairCatalog.byCode(nextQueuedPlan.pairCode)
                Surface(
                    color = GoldContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TerminalAccentGold.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onOpenQueue() }
                        .testTag("chart_next_trade_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = if (strings.isArabic) {
                                    "الصفقة التالية في الطابور (متبقي $queueRemainingCount)"
                                } else {
                                    "Next in Trade Queue ($queueRemainingCount left)"
                                },
                                color = TerminalAccentGold,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            LtrMonoText(
                                text = "${qPair.symbol} • ${nextQueuedPlan.timeframe.code} • ${nextQueuedPlan.score}/100",
                                color = TerminalText,
                                fontSizeSp = 12f,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        DirectionPill(
                            direction = nextQueuedPlan.direction,
                            label = strings.directionLabel(nextQueuedPlan.direction),
                            compact = true
                        )
                    }
                }
            }
        }

        // Pair Picker + Timeframe Chips
        item {
            PairAndTimeframeBar(
                pair = pair,
                activePairs = activePairs,
                selectedTf = uiState.selectedChartTf,
                isArabic = strings.isArabic,
                onSelectPair = onSelectPair,
                onSelectTf = onSelectChartTf
            )
        }

        // Honest note regarding real global quotes vs broker synthetic prices & seconds timeframe
        if (!pair.isCrypto) {
            item {
                Text(
                    text = if (strings.isArabic) {
                        "تنبيه: الأسعار هنا من السوق العالمي الحقيقي وليست أسعار السوق الداخلي للمنصة، وإطار الثواني متاح للعملات الرقمية فقط بينما تبدأ العملات التقليدية من دقيقة واحدة."
                    } else {
                        "Note: Live prices are global interbank feeds (not broker internal OTC synthetic quotes). 1s candles are crypto-only; free Forex feeds start at M1."
                    },
                    color = TerminalTextMuted.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        // Plan Type Chips + Higher TF badge
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlanType.entries.forEach { pt ->
                    val selected = pt == uiState.selectedPlanType
                    Surface(
                        color = if (selected) GoldContainer else TerminalSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) TerminalAccentGold else TerminalBorder
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onSelectPlanType(pt) }
                            .testTag("plan_chip_${pt.id}")
                    ) {
                        Text(
                            text = strings.planTypeName(pt),
                            color = if (selected) TerminalAccentGold else TerminalTextMuted,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                // Higher-TF Trend Badge (Violet #7C6CF0)
                val trendColor = when (higherTfTrend) {
                    TrendBias.BULLISH -> TerminalInfoViolet
                    TrendBias.BEARISH -> TerminalDownSell
                    TrendBias.NEUTRAL -> TerminalTextMuted
                }
                StatusPill(
                    text = "${uiState.selectedPlanType.higherTf.code} ${strings.trendLabel(higherTfTrend)}",
                    color = trendColor,
                    containerColor = VioletContainer
                )
            }
        }

        // Gold futures / gap warning notices
        if (isUsingGoldFutures) {
            item {
                TerminalBanner(
                    icon = Icons.Outlined.WarningAmber,
                    text = strings.goldFuturesNote,
                    accentColor = TerminalAccentGold,
                    containerColor = GoldContainer
                )
            }
        } else if (pairHealth?.hasGapWarning == true) {
            item {
                TerminalBanner(
                    icon = Icons.Outlined.WarningAmber,
                    text = strings.gapWarning,
                    accentColor = TerminalAccentGold,
                    containerColor = GoldContainer
                )
            }
        }

        // Interactive Candlestick Chart or Skeleton
        item {
            if (uiState.isRefreshing && candles.isEmpty()) {
                ShimmerBox(modifier = Modifier.fillMaxWidth().height(300.dp))
            } else {
                CandlestickChart(
                    candles = candles,
                    snapshot = snapshot,
                    plan = currentPlan?.takeIf { it.tier != SetupTier.NO_SETUP },
                    pairCode = pair.code,
                    timeframe = uiState.selectedChartTf,
                    emptyText = strings.chartEmpty,
                    zoomHint = strings.zoomHint
                )
            }
        }

        // Live Technical Indicators Strip synced with active chart candles
        if (snapshot != null) {
            item {
                LiveIndicatorsStrip(
                    snapshot = snapshot,
                    pairCode = pair.code,
                    timeframe = uiState.selectedChartTf,
                    lastLiveTickUtcSec = uiState.lastLiveTickUtcSec,
                    isArabic = strings.isArabic,
                    isLive = uiState.isLiveAutoSyncActive
                )
            }
        }

        // Side-by-side Current Plan & Previous Plan Cards (Frozen rule)
        item {
            if (uiState.isRefreshing && currentPlan == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShimmerBox(modifier = Modifier.weight(1f).height(175.dp))
                    ShimmerBox(modifier = Modifier.weight(1f).height(175.dp))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    FrozenPlanCard(
                        title = strings.currentPlan,
                        plan = currentPlan,
                        strings = strings,
                        isHighlighted = true,
                        modifier = Modifier.weight(1f)
                    )
                    FrozenPlanCard(
                        title = strings.previousPlan,
                        plan = previousPlan,
                        strings = strings,
                        isHighlighted = false,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Freeze rule caption
        if (currentPlan != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = TerminalTextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = strings.frozenRuleHint,
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        // Quality Score Ring & 5-Component Breakdown Card
        if (currentPlan != null) {
            item {
                ScoreBreakdownCard(
                    plan = currentPlan,
                    config = config,
                    strings = strings,
                    onLogPlan = { onLogPlan(currentPlan) }
                )
            }
        } else if (!uiState.isRefreshing) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.ShowChart,
                    title = strings.noPlanYet,
                    subtitle = strings.noSetupHint,
                    actionLabel = strings.refresh,
                    onAction = onRetry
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
}

@Composable
private fun PairAndTimeframeBar(
    pair: MarketPair,
    activePairs: List<MarketPair>,
    selectedTf: Timeframe,
    isArabic: Boolean,
    onSelectPair: (String) -> Unit,
    onSelectTf: (Timeframe) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val chartTfs = remember(pair.isCrypto) {
        if (pair.isCrypto) {
            listOf(Timeframe.S1, Timeframe.M1, Timeframe.M5, Timeframe.M15, Timeframe.M30, Timeframe.H1, Timeframe.H4, Timeframe.D1)
        } else {
            listOf(Timeframe.M1, Timeframe.M5, Timeframe.M15, Timeframe.M30, Timeframe.H1, Timeframe.H4, Timeframe.D1)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Pair Dropdown
            Box {
                Surface(
                    color = TerminalSurface2,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TerminalAccentGold.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { menuExpanded = true }
                        .testTag("pair_picker")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LtrMonoText(
                            text = pair.symbol,
                            color = TerminalAccentGold,
                            fontSizeSp = 14f,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.Outlined.ArrowDropDown,
                            contentDescription = "Select pair",
                            tint = TerminalAccentGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = TerminalSurface2
                ) {
                    activePairs.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                LtrMonoText(
                                    text = option.symbol,
                                    color = if (option.code == pair.code) TerminalAccentGold else TerminalText,
                                    fontSizeSp = 13f,
                                    fontWeight = if (option.code == pair.code) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelectPair(option.code)
                                menuExpanded = false
                            }
                        )
                    }
                }
            }

            // Category / count indicator
            Text(
                text = if (isArabic) "${activePairs.size} زوج مفعّل" else "${activePairs.size} active",
                color = TerminalTextMuted,
                style = MaterialTheme.typography.labelSmall
            )
        }

        // Horizontally scrollable Timeframe Chips (always LTR codes)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                chartTfs.forEach { tf ->
                    val selected = tf == selectedTf
                    val label = if (isArabic && tf == Timeframe.S1) "1ث" else tf.code
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) GoldContainer else TerminalSurface)
                            .clickable { onSelectTf(tf) }
                            .testTag("tf_chip_${tf.code}")
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LtrMonoText(
                            text = label,
                            color = if (selected) TerminalAccentGold else TerminalTextMuted,
                            fontSizeSp = 12f,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveIndicatorsStrip(
    snapshot: IndicatorSnapshot,
    pairCode: String,
    timeframe: Timeframe,
    lastLiveTickUtcSec: Long,
    isArabic: Boolean,
    isLive: Boolean
) {
    val ema20 = snapshot.ema20.lastOrNull()
    val ema50 = snapshot.ema50.lastOrNull()
    val rsi14 = snapshot.rsi14.lastOrNull()
    val macdHist = snapshot.macdHist.lastOrNull()
    val adx14 = snapshot.adx14.lastOrNull()
    val bbMid = snapshot.bbMid.lastOrNull()
    val tickLabel = if (lastLiveTickUtcSec > 0L) {
        TimeUtils.formatChartAxisLabel(lastLiveTickUtcSec, isDailyOrWeekly = false, showSeconds = true)
    } else {
        ""
    }

    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArabic) "المؤشرات المباشرة (${timeframe.code})" else "Live Indicators (${timeframe.code})",
                    color = TerminalText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = if (isArabic) {
                        if (isLive) {
                            if (tickLabel.isNotEmpty()) "● متزامن $tickLabel" else "● متزامن تلقائياً"
                        } else {
                            "محسوب محلياً"
                        }
                    } else {
                        if (isLive) {
                            if (tickLabel.isNotEmpty()) "● Live $tickLabel" else "● Auto-sync"
                        } else {
                            "Cached"
                        }
                    },
                    color = if (isLive) TerminalUpBuy else TerminalTextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IndicatorChip(
                        label = "EMA20",
                        value = ema20?.let { PriceFormatter.formatPrice(it, pairCode) } ?: "—",
                        valueColor = TerminalAccentGold
                    )
                    IndicatorChip(
                        label = "EMA50",
                        value = ema50?.let { PriceFormatter.formatPrice(it, pairCode) } ?: "—",
                        valueColor = TerminalInfoViolet
                    )
                    val rsiColor = when {
                        rsi14 == null -> TerminalTextMuted
                        rsi14 >= 70.0 -> TerminalDownSell
                        rsi14 <= 30.0 -> TerminalUpBuy
                        else -> TerminalText
                    }
                    IndicatorChip(
                        label = "RSI14",
                        value = rsi14?.let { PriceFormatter.formatDecimal(it, 1) } ?: "—",
                        valueColor = rsiColor
                    )
                    val macdColor = when {
                        macdHist == null -> TerminalTextMuted
                        macdHist >= 0.0 -> TerminalUpBuy
                        else -> TerminalDownSell
                    }
                    IndicatorChip(
                        label = "MACD",
                        value = macdHist?.let { PriceFormatter.formatDecimal(it, 5) } ?: "—",
                        valueColor = macdColor
                    )
                    val adxColor = if (adx14 != null && adx14 >= 25.0) TerminalUpBuy else TerminalTextMuted
                    IndicatorChip(
                        label = "ADX14",
                        value = adx14?.let { PriceFormatter.formatDecimal(it, 1) } ?: "—",
                        valueColor = adxColor
                    )
                    IndicatorChip(
                        label = "BB Mid",
                        value = bbMid?.let { PriceFormatter.formatPrice(it, pairCode) } ?: "—",
                        valueColor = TerminalText
                    )
                }
            }
        }
    }
}

@Composable
private fun IndicatorChip(
    label: String,
    value: String,
    valueColor: Color
) {
    Surface(
        color = TerminalSurface2,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            LtrMonoText(text = label, color = TerminalTextMuted, fontSizeSp = 10f)
            LtrMonoText(text = value, color = valueColor, fontSizeSp = 12f, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FrozenPlanCard(
    title: String,
    plan: TradePlan?,
    strings: AppStrings,
    isHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isHighlighted) TerminalAccentGold.copy(alpha = 0.8f) else TerminalBorder
    val bgColor = if (isHighlighted) TerminalSurface else TerminalSurface.copy(alpha = 0.65f)

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (isHighlighted) 1.2.dp else 1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = if (isHighlighted) TerminalAccentGold else TerminalTextMuted,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (plan != null) {
                    StatusPill(
                        text = strings.statusLabel(plan.status),
                        color = planStatusColor(plan.status)
                    )
                }
            }

            if (plan == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.noPlanYet,
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else if (plan.tier == SetupTier.NO_SETUP) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        text = strings.noSetup,
                        color = TerminalTextMuted
                    )
                    Text(
                        text = "${strings.score}: ${plan.score}/100",
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = strings.noSetupHint,
                        color = TerminalTextMuted.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 3
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DirectionPill(
                        direction = plan.direction,
                        label = strings.directionLabel(plan.direction),
                        compact = true
                    )
                    LtrMonoText(
                        text = TimeUtils.formatCairoTime(plan.candleTimeUtcSec),
                        color = TerminalTextMuted,
                        fontSizeSp = 10f
                    )
                }

                if (plan.isNotValidated) {
                    NotValidatedBadge(strings = strings)
                }
                if (plan.isWaitForPullback && isHighlighted) {
                    StatusPill(
                        text = strings.waitForPullback,
                        color = TerminalAccentGold,
                        containerColor = GoldContainer
                    )
                }

                HorizontalDivider(color = TerminalBorder.copy(alpha = 0.6f))

                PriceRow(strings.entry, PriceFormatter.formatPrice(plan.entry, plan.pairCode), TerminalText)
                PriceRow(strings.stop, PriceFormatter.formatPrice(plan.stop, plan.pairCode), TerminalDownSell)
                PriceRow(
                    "${strings.target1} (${PriceFormatter.formatR(plan.rr1)}R)",
                    PriceFormatter.formatPrice(plan.target1, plan.pairCode),
                    TerminalUpBuy
                )
                PriceRow(
                    "${strings.target2} (${PriceFormatter.formatR(plan.rr2)}R)",
                    PriceFormatter.formatPrice(plan.target2, plan.pairCode),
                    TerminalUpBuy
                )
            }
        }
    }
}

@Composable
private fun PriceRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = TerminalTextMuted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        LtrMonoText(
            text = value,
            color = valueColor,
            fontSizeSp = 12f,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ScoreBreakdownCard(
    plan: TradePlan,
    config: AppConfig,
    strings: AppStrings,
    onLogPlan: () -> Unit
) {
    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ScoreRingGauge(score = plan.score, size = 54.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${strings.scoreBreakdown}: ${plan.score} / 100",
                            color = TerminalText,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val tierLabel = when (plan.tier) {
                                SetupTier.SETUP -> strings.setupLabel
                                SetupTier.WATCH -> strings.watchLabel
                                SetupTier.NO_SETUP -> strings.noSetup
                            }
                            val tierColor = when (plan.tier) {
                                SetupTier.SETUP -> TerminalUpBuy
                                SetupTier.WATCH -> TerminalAccentGold
                                SetupTier.NO_SETUP -> TerminalTextMuted
                            }
                            StatusPill(text = tierLabel, color = tierColor)
                            StatusPill(
                                text = strings.patternLabelText(plan.candlePattern),
                                color = TerminalInfoViolet
                            )
                        }
                    }
                }
            }

            // 5 component bars
            ScoreComponentsGrid(breakdown = plan.breakdown, config = config, strings = strings)

            // Quick indicator strip (RSI / ADX / Session)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LtrMonoText(
                    text = "RSI ${PriceFormatter.formatDecimal(plan.rsiValue, 1)}",
                    color = TerminalTextMuted,
                    fontSizeSp = 11f
                )
                LtrMonoText(
                    text = "ADX ${PriceFormatter.formatDecimal(plan.adxValue, 1)}",
                    color = TerminalTextMuted,
                    fontSizeSp = 11f
                )
                Text(
                    text = strings.sessionLabel(plan.session),
                    color = TerminalTextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
            }

            // 2-tap Log Trade CTA
            if (plan.tier != SetupTier.NO_SETUP) {
                Button(
                    onClick = onLogPlan,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TerminalAccentGold,
                        contentColor = TerminalBg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("log_trade_from_chart_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddChart,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.logTrade,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScoreComponentsGrid(
    breakdown: ScoreBreakdown,
    config: AppConfig,
    strings: AppStrings
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ComponentBar(strings.compTrend, breakdown.trend, config.weightTrend, breakdown.trendPositive)
        ComponentBar(strings.compMomentum, breakdown.momentum, config.weightMomentum, breakdown.momentumPositive)
        ComponentBar(strings.compStructure, breakdown.structure, config.weightStructure, breakdown.structurePositive)
        ComponentBar(strings.compStrength, breakdown.strength, config.weightStrength, breakdown.strengthPositive)
        ComponentBar(strings.compSession, breakdown.session, config.weightSession, breakdown.sessionPositive)
    }
}

@Composable
private fun ComponentBar(label: String, value: Int, maxVal: Int, isPositive: Boolean) {
    val frac = (value.toFloat() / maxVal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val fillColor = if (isPositive) TerminalUpBuy else TerminalAccentGold.copy(alpha = 0.75f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            color = TerminalTextMuted,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(62.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(TerminalSurface2)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac)
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(fillColor)
            )
        }
        LtrMonoText(
            text = "$value/$maxVal",
            color = TerminalText,
            fontSizeSp = 11f,
            modifier = Modifier.width(38.dp)
        )
    }
}
