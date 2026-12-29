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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddChart
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppConfig
import com.example.core.AppStrings
import com.example.core.PriceFormatter
import com.example.core.TimeUtils
import com.example.data.model.CardDensity
import com.example.data.model.Direction
import com.example.data.model.FixedTimeSignal
import com.example.data.model.PairCatalog
import com.example.data.model.PlanType
import com.example.data.model.SetupTier
import com.example.data.model.TradeMode
import com.example.data.model.TradePlan
import com.example.ui.MoneyUiState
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
fun SniperScreen(
    uiState: MoneyUiState,
    config: AppConfig,
    strings: AppStrings,
    plans: List<TradePlan>,
    fixedSignals: List<FixedTimeSignal>,
    onOpenPlan: (TradePlan) -> Unit,
    onLogFixedSignal: (FixedTimeSignal) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var modeTab by remember { mutableStateOf(TradeMode.FOREX) }
    var filterPlanType by remember { mutableStateOf<PlanType?>(null) }
    var filterDirection by remember { mutableStateOf<Direction?>(null) }
    var minScore by remember { mutableIntStateOf(55) }

    val densityPad = if (config.getDensityEnum() == CardDensity.COMPACT) 8.dp else 10.dp
    val isMarketClosed = TimeUtils.isForexMarketClosed(uiState.cairoNowSec)
    val isStale = TimeUtils.isStale(uiState.lastSyncedUtcSec, uiState.cairoNowSec)

    // Latest published plan per (pair, planType)
    val currentForexPlans = remember(plans) {
        plans
            .groupBy { it.pairCode to it.planType }
            .values
            .mapNotNull { group -> group.maxByOrNull { it.candleTimeUtcSec } }
    }

    val scalpCount = currentForexPlans.count { it.planType == PlanType.SCALP && it.tier != SetupTier.NO_SETUP }
    val intradayCount = currentForexPlans.count { it.planType == PlanType.INTRADAY && it.tier != SetupTier.NO_SETUP }
    val swingCount = currentForexPlans.count { it.planType == PlanType.SWING && it.tier != SetupTier.NO_SETUP }
    val noSetupCount = currentForexPlans.count { it.tier == SetupTier.NO_SETUP }

    // Honesty rule: sort Not Validated modes BELOW validated modes so they can never be top setup!
    val filteredForex = remember(currentForexPlans, filterPlanType, filterDirection, minScore) {
        currentForexPlans
            .filter { p ->
                (filterPlanType == null || p.planType == filterPlanType) &&
                    (filterDirection == null || p.direction == filterDirection) &&
                    p.score >= minScore
            }
            .sortedWith(
                compareBy<TradePlan> { it.isNotValidated }
                    .thenBy { if (it.tier == SetupTier.NO_SETUP) 1 else 0 }
                    .thenByDescending { it.score }
            )
    }

    val filteredFixed = remember(fixedSignals, filterDirection, minScore) {
        fixedSignals
            .filter { s ->
                (filterDirection == null || s.direction == filterDirection) &&
                    s.score >= minScore
            }
            .sortedWith(
                compareBy<FixedTimeSignal> { it.isNotValidated }
                    .thenByDescending { it.score }
            )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(TerminalBg)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(densityPad)
    ) {
        item { Spacer(modifier = Modifier.height(6.dp)) }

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

        // Sub-tabs: Forex / Fixed Time
        item {
            Surface(
                color = TerminalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ModeSubTab(
                        label = strings.forexMode,
                        selected = modeTab == TradeMode.FOREX,
                        onClick = { modeTab = TradeMode.FOREX },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sniper_tab_forex")
                    )
                    ModeSubTab(
                        label = strings.fixedTimeMode,
                        selected = modeTab == TradeMode.FIXED_TIME,
                        onClick = { modeTab = TradeMode.FIXED_TIME },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sniper_tab_fixed")
                    )
                }
            }
        }

        // Summary counters bar
        item {
            Surface(
                color = TerminalSurface2,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (modeTab == TradeMode.FOREX) {
                            strings.summaryCounter(scalpCount, intradayCount, swingCount, noSetupCount)
                        } else {
                            strings.fixedSummaryCounter(filteredFixed.size)
                        },
                        color = TerminalText,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                    )
                    Text(
                        text = strings.notValidatedSniperNote,
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        // Economic Calendar reminder for Fixed Time
        if (modeTab == TradeMode.FIXED_TIME) {
            item {
                TerminalBanner(
                    icon = Icons.Outlined.EventNote,
                    text = strings.calendarReminder,
                    accentColor = TerminalInfoViolet,
                    containerColor = VioletContainer
                )
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChipPill(
                    label = strings.filterAll,
                    selected = filterPlanType == null && filterDirection == null && minScore == 55,
                    onClick = {
                        filterPlanType = null
                        filterDirection = null
                        minScore = 55
                    }
                )
                if (modeTab == TradeMode.FOREX) {
                    PlanType.entries.forEach { pt ->
                        FilterChipPill(
                            label = strings.planTypeName(pt),
                            selected = filterPlanType == pt,
                            onClick = { filterPlanType = if (filterPlanType == pt) null else pt }
                        )
                    }
                }
                FilterChipPill(
                    label = if (modeTab == TradeMode.FOREX) "▲ ${strings.buy}" else "▲ ${strings.up}",
                    selected = filterDirection == Direction.BUY,
                    onClick = { filterDirection = if (filterDirection == Direction.BUY) null else Direction.BUY }
                )
                FilterChipPill(
                    label = if (modeTab == TradeMode.FOREX) "▼ ${strings.sell}" else "▼ ${strings.down}",
                    selected = filterDirection == Direction.SELL,
                    onClick = { filterDirection = if (filterDirection == Direction.SELL) null else Direction.SELL }
                )
                FilterChipPill(
                    label = strings.minScore70,
                    selected = minScore == 70,
                    onClick = { minScore = if (minScore == 70) 55 else 70 }
                )
                FilterChipPill(
                    label = strings.minScore75,
                    selected = minScore == 75,
                    onClick = { minScore = if (minScore == 75) 55 else 75 }
                )
            }
        }

        // List Content
        if (uiState.isRefreshing && plans.isEmpty()) {
            items(4) {
                ShimmerBox(modifier = Modifier.fillMaxWidth().height(98.dp))
            }
        } else if (modeTab == TradeMode.FOREX) {
            if (filteredForex.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Radar,
                        title = strings.noSetupsToday,
                        subtitle = strings.noSetupHint,
                        actionLabel = strings.filterAll,
                        onAction = {
                            filterPlanType = null
                            filterDirection = null
                            minScore = 55
                        }
                    )
                }
            } else {
                items(filteredForex, key = { it.id }) { plan ->
                    SniperForexCard(
                        plan = plan,
                        strings = strings,
                        onClick = { onOpenPlan(plan) }
                    )
                }
            }
        } else {
            if (filteredFixed.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Timer,
                        title = strings.noFixedSignals,
                        subtitle = strings.noFixedSignalsHint
                    )
                }
            } else {
                items(filteredFixed, key = { it.id }) { signal ->
                    SniperFixedCard(
                        signal = signal,
                        strings = strings,
                        onLog = { onLogFixedSignal(signal) }
                    )
                }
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
private fun ModeSubTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) GoldContainer else TerminalSurface)
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) TerminalAccentGold else TerminalTextMuted,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) GoldContainer else TerminalSurface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, if (selected) TerminalAccentGold else TerminalBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            color = if (selected) TerminalAccentGold else TerminalTextMuted,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun SniperForexCard(
    plan: TradePlan,
    strings: AppStrings,
    onClick: () -> Unit
) {
    val pair = PairCatalog.byCode(plan.pairCode)
    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            when {
                plan.isNotValidated -> TerminalDownSell.copy(alpha = 0.45f)
                plan.tier == SetupTier.SETUP -> TerminalUpBuy.copy(alpha = 0.4f)
                else -> TerminalBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("sniper_card_${plan.pairCode}_${plan.planType.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ScoreRingGauge(
                score = plan.score,
                size = 50.dp,
                dimmed = plan.isNotValidated || plan.tier == SetupTier.NO_SETUP
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LtrMonoText(
                            text = pair.symbol,
                            color = TerminalText,
                            fontSizeSp = 14f,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${strings.planTypeName(plan.planType)} (${plan.timeframe.code})",
                            color = TerminalTextMuted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    DirectionPill(
                        direction = plan.direction,
                        label = strings.directionLabel(plan.direction),
                        compact = true
                    )
                }

                if (plan.tier == SetupTier.NO_SETUP) {
                    Text(
                        text = strings.noSetup,
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LtrMonoText(
                            text = "EN ${PriceFormatter.formatPrice(plan.entry, plan.pairCode)} | SL ${PriceFormatter.formatPrice(plan.stop, plan.pairCode)}",
                            color = TerminalTextMuted,
                            fontSizeSp = 11f
                        )
                        LtrMonoText(
                            text = "${PriceFormatter.formatR(plan.rr1)}/${PriceFormatter.formatR(plan.rr2)}R",
                            color = TerminalUpBuy,
                            fontSizeSp = 11f,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = strings.statusLabel(plan.status),
                        color = planStatusColor(plan.status)
                    )
                    if (plan.isNotValidated) {
                        NotValidatedBadge(strings = strings)
                    }
                    if (plan.isWaitForPullback) {
                        StatusPill(
                            text = strings.waitForPullback,
                            color = TerminalAccentGold,
                            containerColor = GoldContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SniperFixedCard(
    signal: FixedTimeSignal,
    strings: AppStrings,
    onLog: () -> Unit
) {
    val pair = PairCatalog.byCode(signal.pairCode)
    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (signal.isNotValidated) TerminalDownSell.copy(alpha = 0.45f) else TerminalInfoViolet.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ScoreRingGauge(score = signal.score, size = 50.dp, dimmed = signal.isNotValidated)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LtrMonoText(
                        text = pair.symbol,
                        color = TerminalText,
                        fontSizeSp = 14f,
                        fontWeight = FontWeight.Bold
                    )
                    DirectionPill(
                        direction = signal.direction,
                        label = strings.directionLabel(signal.direction, isFixed = true),
                        compact = true
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = "${strings.expiryLabel}: ${signal.expiry.label}",
                        color = TerminalInfoViolet,
                        containerColor = VioletContainer
                    )
                    LtrMonoText(
                        text = "${strings.validUntil} ${TimeUtils.formatCairoTime(signal.validUntilUtcSec)}",
                        color = TerminalTextMuted,
                        fontSizeSp = 11f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (signal.isNotValidated) {
                        NotValidatedBadge(strings = strings)
                    } else {
                        LtrMonoText(
                            text = "ADX ${PriceFormatter.formatDecimal(signal.adxValue, 1)} • ${strings.trendLabel(signal.higherTfTrend)}",
                            color = TerminalTextMuted,
                            fontSizeSp = 11f
                        )
                    }
                    Surface(
                        color = GoldContainer,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, TerminalAccentGold.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onLog() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddChart,
                                contentDescription = null,
                                tint = TerminalAccentGold,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = strings.logTrade,
                                color = TerminalAccentGold,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}
