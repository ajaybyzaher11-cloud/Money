package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.AppConfig
import com.example.core.AppStrings
import com.example.core.PriceFormatter
import com.example.core.TimeUtils
import com.example.data.model.CardDensity
import com.example.data.model.PairCatalog
import com.example.data.model.ProviderHealth
import com.example.data.model.TradeMode
import com.example.ui.JournalSummaryStats
import com.example.ui.MoneyUiState
import com.example.ui.components.FooterDisclaimer
import com.example.ui.components.LtrMonoText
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
fun ToolsScreen(
    uiState: MoneyUiState,
    config: AppConfig,
    strings: AppStrings,
    journalStats: JournalSummaryStats,
    healthList: List<ProviderHealth>,
    onUpdateConfig: ((AppConfig) -> AppConfig) -> Unit,
    onToggleLanguage: () -> Unit,
    onSetDensity: (CardDensity) -> Unit,
    onTogglePair: (String) -> Unit,
    onToggleCrypto: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var calcMode by remember { mutableStateOf(TradeMode.FOREX) }
    var balanceInput by remember(config.accountBalance) { mutableStateOf(PriceFormatter.formatDecimal(config.accountBalance, 0)) }
    var riskInput by remember(config.riskPercent) { mutableStateOf(PriceFormatter.formatDecimal(config.riskPercent, 1)) }
    var stopDistInput by remember(uiState.selectedPairCode, uiState.prefillStopDistanceForCalc) {
        val defaultDist = uiState.prefillStopDistanceForCalc
            ?: (PairCatalog.byCode(uiState.selectedPairCode).pipSize * 20.0)
        mutableStateOf(PriceFormatter.formatPrice(defaultDist, uiState.selectedPairCode))
    }
    var payoutInput by remember(config.fixedTimePayoutPercent) {
        mutableStateOf(PriceFormatter.formatDecimal(config.fixedTimePayoutPercent, 0))
    }
    var dailyLossInput by remember(config.dailyLossLimitPercent) {
        mutableStateOf(PriceFormatter.formatDecimal(config.dailyLossLimitPercent, 1))
    }

    LaunchedEffect(uiState.prefillStopDistanceForCalc) {
        uiState.prefillStopDistanceForCalc?.let {
            stopDistInput = PriceFormatter.formatPrice(it, uiState.selectedPairCode)
        }
    }

    val balanceVal = balanceInput.toDoubleOrNull()?.coerceAtLeast(1.0) ?: config.accountBalance
    val riskPctVal = riskInput.toDoubleOrNull()?.coerceIn(0.1, 20.0) ?: config.riskPercent
    val stopDistVal = stopDistInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val amountAtRisk = balanceVal * (riskPctVal / 100.0)
    val dailyLossLimitAmt = config.accountBalance * (config.dailyLossLimitPercent / 100.0)
    val dailyLossHit = journalStats.todayPnlAmount <= -dailyLossLimitAmt
    val activePair = PairCatalog.byCode(uiState.selectedPairCode)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(TerminalBg)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Spacer(modifier = Modifier.height(6.dp)) }

        item {
            Text(
                text = strings.toolsTitle,
                color = TerminalText,
                style = MaterialTheme.typography.headlineSmall
            )
        }

        // Daily loss limit red banner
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

        // Risk Calculator Card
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Calculate,
                                contentDescription = null,
                                tint = TerminalAccentGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.riskCalculator,
                                color = TerminalText,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            MiniTogglePill(
                                label = strings.forexMode,
                                selected = calcMode == TradeMode.FOREX,
                                onClick = { calcMode = TradeMode.FOREX }
                            )
                            MiniTogglePill(
                                label = strings.fixedTimeMode,
                                selected = calcMode == TradeMode.FIXED_TIME,
                                onClick = { calcMode = TradeMode.FIXED_TIME }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = balanceInput,
                            onValueChange = {
                                balanceInput = it
                                it.toDoubleOrNull()?.takeIf { v -> v >= 1.0 }?.let { v ->
                                    onUpdateConfig { cfg -> cfg.copy(accountBalance = v) }
                                }
                            },
                            label = { Text(strings.balanceLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("calc_balance_input")
                        )
                        OutlinedTextField(
                            value = riskInput,
                            onValueChange = {
                                riskInput = it
                                it.toDoubleOrNull()?.takeIf { v -> v in 0.1..20.0 }?.let { v ->
                                    onUpdateConfig { cfg -> cfg.copy(riskPercent = v) }
                                }
                            },
                            label = { Text(strings.riskPctLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("calc_risk_input")
                        )
                    }

                    if (riskPctVal > 2.0) {
                        TerminalBanner(
                            icon = Icons.Outlined.WarningAmber,
                            text = strings.highRiskWarn,
                            accentColor = TerminalAccentGold,
                            containerColor = GoldContainer
                        )
                    }

                    if (calcMode == TradeMode.FOREX) {
                        OutlinedTextField(
                            value = stopDistInput,
                            onValueChange = { stopDistInput = it },
                            label = { Text("${strings.stopDistanceLabel} (${activePair.symbol})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Surface(
                            color = TerminalSurface2,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TerminalAccentGold.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(strings.amountAtRisk, color = TerminalTextMuted, style = MaterialTheme.typography.bodySmall)
                                    LtrMonoText(
                                        text = PriceFormatter.formatMoney(amountAtRisk),
                                        color = TerminalAccentGold,
                                        fontSizeSp = 15f,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(strings.stopPricePips, color = TerminalTextMuted, style = MaterialTheme.typography.bodySmall)
                                    LtrMonoText(
                                        text = "${PriceFormatter.formatPrice(stopDistVal, activePair.code)} (${PriceFormatter.formatPips(stopDistVal, activePair.code)} pips)",
                                        color = TerminalText,
                                        fontSizeSp = 12f
                                    )
                                }
                                HorizontalDivider(color = TerminalBorder.copy(alpha = 0.6f))
                                Text(
                                    text = strings.genericSizeTitle,
                                    color = TerminalText,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = strings.genericSizeDesc,
                                    color = TerminalTextMuted,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    } else {
                        Surface(
                            color = VioletContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TerminalInfoViolet.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = strings.fixedStakeSuggestion,
                                    color = TerminalInfoViolet,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = strings.fixedStakeDesc(
                                        PriceFormatter.formatMoney(balanceVal * 0.01),
                                        PriceFormatter.formatMoney(balanceVal * 0.02)
                                    ),
                                    color = TerminalText,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }

        // Settings Card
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, tint = TerminalTextMuted, modifier = Modifier.size(18.dp))
                        Text(strings.settingsTitle, color = TerminalText, style = MaterialTheme.typography.titleMedium)
                    }

                    // Language toggle row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.languageLabel, color = TerminalText, style = MaterialTheme.typography.bodyMedium)
                        MiniTogglePill(
                            label = if (strings.isArabic) "العربية (RTL) ⇄ EN" else "English (LTR) ⇄ ع",
                            selected = true,
                            onClick = onToggleLanguage
                        )
                    }

                    // Density toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.cardDensity, color = TerminalText, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniTogglePill(
                                label = strings.comfortable,
                                selected = config.getDensityEnum() == CardDensity.COMFORTABLE,
                                onClick = { onSetDensity(CardDensity.COMFORTABLE) }
                            )
                            MiniTogglePill(
                                label = strings.compact,
                                selected = config.getDensityEnum() == CardDensity.COMPACT,
                                onClick = { onSetDensity(CardDensity.COMPACT) }
                            )
                        }
                    }

                    // Payout & Daily Loss Limit inputs
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = payoutInput,
                            onValueChange = {
                                payoutInput = it
                                it.toDoubleOrNull()?.takeIf { v -> v in 50.0..100.0 }?.let { v ->
                                    onUpdateConfig { cfg -> cfg.copy(fixedTimePayoutPercent = v) }
                                }
                            },
                            label = { Text("${strings.payoutLabel} (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dailyLossInput,
                            onValueChange = {
                                dailyLossInput = it
                                it.toDoubleOrNull()?.takeIf { v -> v in 0.5..50.0 }?.let { v ->
                                    onUpdateConfig { cfg -> cfg.copy(dailyLossLimitPercent = v) }
                                }
                            },
                            label = { Text(strings.dailyLossLimitLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = TerminalBorder.copy(alpha = 0.6f))

                    // Crypto via Binance switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.enableCryptoLabel, color = TerminalText, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = config.enableCryptoViaBinance,
                            onCheckedChange = onToggleCrypto,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TerminalBg,
                                checkedTrackColor = TerminalAccentGold
                            )
                        )
                    }

                    // Active Pairs list
                    Text(strings.activePairsLabel, color = TerminalTextMuted, style = MaterialTheme.typography.labelMedium)
                    val catalogToShow = if (config.enableCryptoViaBinance) PairCatalog.ALL else PairCatalog.DEFAULT_FOREX
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        catalogToShow.forEach { p ->
                            val checked = p.code in config.enabledPairs
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { onTogglePair(p.code) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { onTogglePair(p.code) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = TerminalAccentGold,
                                            checkmarkColor = TerminalBg
                                        )
                                    )
                                    LtrMonoText(p.symbol, TerminalText, 13f, FontWeight.Medium)
                                }
                                LtrMonoText(
                                    text = "spr ${PriceFormatter.formatPrice(config.spreadFor(p.code), p.code)}",
                                    color = TerminalTextMuted,
                                    fontSizeSp = 11f
                                )
                            }
                        }
                    }
                }
            }
        }

        // Data Health Card (health.json equivalent)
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
                        text = strings.dataHealthTitle,
                        color = TerminalText,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (healthList.isEmpty()) {
                        Text(strings.noHealthYet, color = TerminalTextMuted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val grouped = healthList.groupBy { it.pairCode }
                        grouped.forEach { (pairCode, rows) ->
                            val okRows = rows.count { it.isOk }
                            val totalCandles = rows.sumOf { it.candleCount }
                            val sample = rows.first()
                            val isOk = okRows > 0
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
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isOk) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                            contentDescription = null,
                                            tint = if (isOk) TerminalUpBuy else TerminalDownSell,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column {
                                            LtrMonoText(
                                                text = "${PairCatalog.byCode(pairCode).symbol} • ${sample.usedSymbol}",
                                                color = TerminalText,
                                                fontSizeSp = 12f,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${sample.providerName} • $totalCandles ${strings.candlesLabel}",
                                                color = TerminalTextMuted,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        StatusPill(
                                            text = if (isOk) strings.connected else strings.failed,
                                            color = if (isOk) TerminalUpBuy else TerminalDownSell,
                                            containerColor = if (isOk) UpBuyContainer else DownSellContainer
                                        )
                                        LtrMonoText(
                                            text = TimeUtils.formatCairoTime(sample.lastSuccessUtcSec.takeIf { it > 0 } ?: sample.lastAttemptUtcSec),
                                            color = TerminalTextMuted,
                                            fontSizeSp = 10f
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Legal Disclaimer & About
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = TerminalTextMuted, modifier = Modifier.size(18.dp))
                        Text(strings.disclaimerAbout, color = TerminalText, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(strings.fixedTimeRiskWarning, color = TerminalTextMuted, style = MaterialTheme.typography.bodySmall)
                    Text(strings.personalUseWarning, color = TerminalTextMuted, style = MaterialTheme.typography.bodySmall)
                    Text(strings.demoFirstRule, color = TerminalAccentGold, style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(color = TerminalBorder.copy(alpha = 0.6f))
                    Text(strings.appVersionLabel, color = TerminalTextMuted, style = MaterialTheme.typography.labelSmall)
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
private fun MiniTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) GoldContainer else TerminalSurface2,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (selected) TerminalAccentGold else TerminalBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) TerminalAccentGold else TerminalTextMuted,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}
