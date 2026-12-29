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
    onToggleAutoRefresh: (Boolean) -> Unit,
    onToggleUltraStrict: (Boolean) -> Unit,
    onEnableAllPairs: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadInstall: () -> Unit,
    onOpenReleasePage: () -> Unit,
    modifier: Modifier = Modifier
) {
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

    val stopDistVal = stopDistInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val amountAtRisk = config.accountBalance * (config.riskPercent / 100.0)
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

        // GitHub Release In-App Updater Card
        item {
            AppUpdaterCard(
                uiState = uiState,
                config = config,
                isArabic = strings.isArabic,
                onUpdateConfig = onUpdateConfig,
                onCheckUpdate = onCheckUpdate,
                onDownloadInstall = onDownloadInstall,
                onOpenReleasePage = onOpenReleasePage
            )
        }

        // Trade Amount Profit/Loss & Safe Recovery Calculator Card
        item {
            SafeTradeRecoveryCalculatorCard(
                config = config,
                strings = strings,
                onUpdateConfig = onUpdateConfig
            )
        }

        // Compact Forex Stop Distance Reference Card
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
                            text = if (strings.isArabic) "مرجع مسافة الوقف" else "Stop Distance Helper",
                            color = TerminalText,
                            style = MaterialTheme.typography.titleSmall
                        )
                        LtrMonoText(
                            text = "${activePair.symbol} • ${PriceFormatter.formatPips(stopDistVal, activePair.code)} pips",
                            color = TerminalAccentGold,
                            fontSizeSp = 12f,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedTextField(
                        value = stopDistInput,
                        onValueChange = { stopDistInput = it },
                        label = { Text("${strings.stopDistanceLabel} (${activePair.symbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (strings.isArabic) {
                            "قيمة المخاطرة حسب إعدادك الحالي: ${PriceFormatter.formatMoney(amountAtRisk)}"
                        } else {
                            "Current risk setting: ${PriceFormatter.formatMoney(amountAtRisk)}"
                        },
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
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

                    // Auto-refresh live chart switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (strings.isArabic) "التحديث التلقائي المباشر للرسم البياني" else "Live auto-refresh charts",
                                color = TerminalText,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (strings.isArabic) "يُحدّث تلقائياً أثناء الاتصال بالإنترنت" else "Polls continuously while online",
                                color = TerminalTextMuted,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Switch(
                            checked = config.autoRefreshEnabled,
                            onCheckedChange = onToggleAutoRefresh,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TerminalBg,
                                checkedTrackColor = TerminalAccentGold
                            )
                        )
                    }

                    // Ultra-strict confluence filter switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (strings.isArabic) "تصفية الصفقات الفائقة (توافق صارم)" else "Ultra-strict trade filter",
                                color = TerminalText,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (strings.isArabic) "يعرض فقط الإشارات ذات الشروط الخمسة المكتملة" else "Score ≥80, ADX ≥25, all 5 components aligned",
                                color = TerminalTextMuted,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Switch(
                            checked = config.ultraStrictFilter,
                            onCheckedChange = onToggleUltraStrict,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TerminalBg,
                                checkedTrackColor = TerminalAccentGold
                            )
                        )
                    }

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

                    HorizontalDivider(color = TerminalBorder.copy(alpha = 0.6f))

                    // Active Pairs header + Enable All button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.activePairsLabel} (${config.enabledPairs.size}/${PairCatalog.ALL.size})",
                            color = TerminalTextMuted,
                            style = MaterialTheme.typography.labelMedium
                        )
                        MiniTogglePill(
                            label = if (strings.isArabic) "تفعيل الكل" else "Enable all",
                            selected = config.enabledPairs.size == PairCatalog.ALL.size,
                            onClick = onEnableAllPairs
                        )
                    }

                    val sections = buildList {
                        add((if (strings.isArabic) "العملات الرئيسية" else "Major Forex") to PairCatalog.DEFAULT_FOREX.filter { it.category == "forex" })
                        add((if (strings.isArabic) "التقاطعات" else "Crosses") to PairCatalog.CROSS_FOREX_AND_METALS.filter { it.category == "forex" })
                        add((if (strings.isArabic) "المعادن والسلع والمؤشرات" else "Metals, Energy & Indices") to (PairCatalog.DEFAULT_FOREX + PairCatalog.CROSS_FOREX_AND_METALS).filter { it.category == "metals" || it.category == "indices" })
                        if (config.enableCryptoViaBinance) {
                            add((if (strings.isArabic) "العملات الرقمية (تدعم الثواني)" else "Crypto (1s supported)") to PairCatalog.OPTIONAL_CRYPTO)
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sections.forEach { (sectionTitle, pairsInSection) ->
                            Text(
                                text = sectionTitle,
                                color = TerminalAccentGold,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                            pairsInSection.forEach { p ->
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
                    Text(
                        text = if (strings.isArabic) {
                            "ربط الحساب: لا توفر منصة التداول واجهة برمجية رسمية عامة لربط الحسابات أو تنفيذ الصفقات آلياً من تطبيقات خارجية، لذلك يعمل هذا التطبيق كأداة تحليل ودعم قرار مستقلة وآمنة دون طلب أي كلمات مرور."
                        } else {
                            "Account linking: Olymptrade provides no official public API or OAuth for third-party Android apps. Money remains a safe standalone analysis tool and never asks for credentials."
                        },
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(strings.demoFirstRule, color = TerminalAccentGold, style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(color = TerminalBorder.copy(alpha = 0.6f))
                    Text(
                        text = "${strings.appVersionLabel} (v${com.example.BuildConfig.VERSION_NAME})",
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.labelSmall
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
