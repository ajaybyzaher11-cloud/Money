package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.AppConfig
import com.example.core.AppStrings
import com.example.core.PriceFormatter
import com.example.ui.MoneyUiState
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
import kotlin.math.ceil
import kotlin.math.floor

@Composable
internal fun AppUpdaterCard(
    uiState: MoneyUiState,
    config: AppConfig,
    isArabic: Boolean,
    onUpdateConfig: ((AppConfig) -> AppConfig) -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadInstall: () -> Unit,
    onOpenReleasePage: () -> Unit
) {
    var repoInput by remember(config.githubRepo) { mutableStateOf(config.githubRepo) }
    var tokenInput by remember(config.githubToken) { mutableStateOf(config.githubToken) }
    var showTokenField by remember { mutableStateOf(config.githubToken.isNotBlank()) }

    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (uiState.updateInfo?.isUpdateAvailable == true) TerminalAccentGold else TerminalBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_updater_card")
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
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = TerminalAccentGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isArabic) "تحديث التطبيق" else "App Updates",
                        color = TerminalText,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                StatusPill(
                    text = "v${BuildConfig.VERSION_NAME} (#${BuildConfig.VERSION_CODE})",
                    color = TerminalInfoViolet,
                    containerColor = VioletContainer
                )
            }

            Text(
                text = if (isArabic) {
                    "عند نشر أي تعديل جديد على المستودع، اضغط زر التحقق لتحميل النسخة الأحدث وتثبيتها مباشرة على الهاتف."
                } else {
                    "When a new release is published to your GitHub repository, check here to download and install the latest build."
                },
                color = TerminalTextMuted,
                style = MaterialTheme.typography.bodySmall
            )

            OutlinedTextField(
                value = repoInput,
                onValueChange = {
                    repoInput = it
                    onUpdateConfig { cfg -> cfg.copy(githubRepo = it.trim()) }
                },
                label = {
                    Text(if (isArabic) "مسار المستودع (المالك/المشروع)" else "GitHub Repo (owner/repo)")
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("updater_repo_input")
            )

            if (showTokenField) {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = {
                        tokenInput = it
                        onUpdateConfig { cfg -> cfg.copy(githubToken = it.trim()) }
                    },
                    label = {
                        Text(if (isArabic) "رمز الوصول للمستودع الخاص (اختياري)" else "Private repo token (optional)")
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("updater_token_input")
                )
            } else {
                OutlinedButton(
                    onClick = { showTokenField = true },
                    border = BorderStroke(1.dp, TerminalBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = if (isArabic) "إضافة رمز وصول للمستودع الخاص" else "Add token for private repo",
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            if (uiState.updateInfo != null) {
                val info = uiState.updateInfo
                Surface(
                    color = if (info.isUpdateAvailable) UpBuyContainer else TerminalSurface2,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (info.isUpdateAvailable) TerminalUpBuy.copy(alpha = 0.5f) else TerminalBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (info.isUpdateAvailable) {
                                if (isArabic) {
                                    "يتوفر إصدار أحدث: ${info.latestVersionName}"
                                } else {
                                    "New update available: v${info.latestVersionName}"
                                }
                            } else {
                                if (isArabic) {
                                    "أنت تستخدم أحدث إصدار حالياً (${info.latestVersionName})."
                                } else {
                                    "You are on the latest version (v${info.latestVersionName})."
                                }
                            },
                            color = if (info.isUpdateAvailable) TerminalUpBuy else TerminalText,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            if (!uiState.updateError.isNullOrBlank()) {
                TerminalBanner(
                    icon = Icons.Outlined.WarningAmber,
                    text = uiState.updateError,
                    accentColor = TerminalDownSell,
                    containerColor = DownSellContainer
                )
            }

            if (uiState.isDownloadingUpdate) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { (uiState.downloadProgress / 100f).coerceIn(0f, 1f) },
                        color = TerminalAccentGold,
                        trackColor = TerminalSurface2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (isArabic) {
                            "جارٍ التحميل... ${uiState.downloadProgress}%"
                        } else {
                            "Downloading... ${uiState.downloadProgress}%"
                        },
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCheckUpdate,
                    enabled = !uiState.isCheckingUpdate && !uiState.isDownloadingUpdate,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TerminalAccentGold,
                        contentColor = TerminalBg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("check_update_button")
                ) {
                    if (uiState.isCheckingUpdate) {
                        CircularProgressIndicator(
                            color = TerminalBg,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isArabic) "تحقق من التحديثات" else "Check updates",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }

                if (uiState.updateInfo?.isUpdateAvailable == true) {
                    Button(
                        onClick = onDownloadInstall,
                        enabled = !uiState.isDownloadingUpdate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TerminalUpBuy,
                            contentColor = TerminalBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_update_button")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "تحميل وتثبيت" else "Install",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenReleasePage,
                border = BorderStroke(1.dp, TerminalBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_release_page_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.OpenInBrowser,
                    contentDescription = null,
                    tint = TerminalTextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isArabic) "فتح صفحة الإصدارات في المتصفح" else "Open releases page",
                    color = TerminalText,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
internal fun SafeTradeRecoveryCalculatorCard(
    config: AppConfig,
    strings: AppStrings,
    onUpdateConfig: ((AppConfig) -> AppConfig) -> Unit
) {
    val isArabic = strings.isArabic
    var balanceInput by remember(config.accountBalance) {
        mutableStateOf(PriceFormatter.formatDecimal(config.accountBalance, 0))
    }
    var tradeAmountInput by remember {
        mutableStateOf(
            PriceFormatter.formatDecimal(
                (config.accountBalance * (config.riskPercent / 100.0)).coerceAtLeast(1.0),
                2
            )
        )
    }
    var payoutInput by remember(config.fixedTimePayoutPercent) {
        mutableStateOf(PriceFormatter.formatDecimal(config.fixedTimePayoutPercent, 0))
    }
    var dailyLimitPctInput by remember(config.dailyLossLimitPercent) {
        mutableStateOf(PriceFormatter.formatDecimal(config.dailyLossLimitPercent, 1))
    }

    val capital = balanceInput.toDoubleOrNull()?.coerceAtLeast(1.0) ?: config.accountBalance
    val tradeAmt = tradeAmountInput.toDoubleOrNull()?.coerceAtLeast(0.01) ?: 10.0
    val expectedProfitPct = payoutInput.toDoubleOrNull()?.coerceIn(1.0, 500.0) ?: config.fixedTimePayoutPercent
    val dailyLimitPct = dailyLimitPctInput.toDoubleOrNull()?.coerceIn(0.5, 50.0) ?: config.dailyLossLimitPercent

    val potentialProfit = tradeAmt * (expectedProfitPct / 100.0)
    val potentialLoss = tradeAmt
    val riskPctOfCapital = (potentialLoss / capital) * 100.0
    val profitPctOfCapital = (potentialProfit / capital) * 100.0
    val remainingAfterLoss = (capital - potentialLoss).coerceAtLeast(0.0)
    val dailyLimitAmt = capital * (dailyLimitPct / 100.0)
    val maxLossesBeforeDailyStop = if (potentialLoss > 0.0) {
        floor(dailyLimitAmt / potentialLoss).toInt().coerceAtLeast(0)
    } else {
        0
    }

    // Safe recovery (NO Martingale doubling): keep same safe stake until recovered + net growth
    val safeStake = (capital * 0.015).coerceAtLeast(1.0).coerceAtMost(tradeAmt)
    val safeProfitPerWin = safeStake * (expectedProfitPct / 100.0)
    val winsToRecoverExact = if (potentialProfit > 0.0) {
        ceil(potentialLoss / potentialProfit).toInt()
    } else {
        0
    }
    val winsForNetGrowth = winsToRecoverExact + 1
    val netProfitAfterRecovery = (winsForNetGrowth * potentialProfit) - potentialLoss
    val safeWinsToRecover = if (safeProfitPerWin > 0.0) {
        ceil(potentialLoss / safeProfitPerWin).toInt()
    } else {
        0
    }

    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profit_loss_recovery_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Calculate,
                    contentDescription = null,
                    tint = TerminalAccentGold,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isArabic) "حاسبة الربح والخسارة والتعويض الآمن" else "Profit / Loss & Safe Recovery",
                    color = TerminalText,
                    style = MaterialTheme.typography.titleMedium
                )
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
                    label = { Text(if (isArabic) "رأس المال الكلي" else "Total capital ($)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calc_balance_input")
                )
                OutlinedTextField(
                    value = tradeAmountInput,
                    onValueChange = { tradeAmountInput = it },
                    label = { Text(if (isArabic) "مبلغ الصفقة" else "Trade amount ($)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calc_trade_amount_input")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = payoutInput,
                    onValueChange = {
                        payoutInput = it
                        it.toDoubleOrNull()?.takeIf { v -> v in 10.0..500.0 }?.let { v ->
                            onUpdateConfig { cfg -> cfg.copy(fixedTimePayoutPercent = v.coerceAtMost(100.0)) }
                        }
                    },
                    label = { Text(if (isArabic) "نسبة الربح المتوقعة (%)" else "Expected profit (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calc_payout_input")
                )
                OutlinedTextField(
                    value = dailyLimitPctInput,
                    onValueChange = {
                        dailyLimitPctInput = it
                        it.toDoubleOrNull()?.takeIf { v -> v in 0.5..50.0 }?.let { v ->
                            onUpdateConfig { cfg -> cfg.copy(dailyLossLimitPercent = v) }
                        }
                    },
                    label = { Text(if (isArabic) "حد الخسارة اليومي (%)" else "Daily limit (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calc_daily_limit_input")
                )
            }

            // Risk warning banners
            if (riskPctOfCapital > 5.0) {
                TerminalBanner(
                    icon = Icons.Outlined.WarningAmber,
                    text = if (isArabic) {
                        "خطر مرتفع جداً: مبلغ الصفقة يمثل أكثر من 5% من رأس المال وقد يؤدي لتآكل الرصيد بسرعة."
                    } else {
                        "High danger: Trade amount exceeds 5% of total capital."
                    },
                    accentColor = TerminalDownSell,
                    containerColor = DownSellContainer
                )
            } else if (riskPctOfCapital > 2.0) {
                TerminalBanner(
                    icon = Icons.Outlined.WarningAmber,
                    text = if (isArabic) {
                        "تحذير: المخاطرة فوق 2% من رأس المال. الأفضل الالتزام بين 1% و2% فقط."
                    } else {
                        "Warning: Risk is above 2% of capital. Staying within 1–2% is safer."
                    },
                    accentColor = TerminalAccentGold,
                    containerColor = GoldContainer
                )
            }

            // Profit / Loss / Remaining summary box
            Surface(
                color = TerminalSurface2,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CalcRow(
                        label = if (isArabic) "الربح المحتمل في الصفقة" else "Potential profit",
                        value = "+${PriceFormatter.formatMoney(potentialProfit)} (+${PriceFormatter.formatDecimal(profitPctOfCapital, 2)}%)",
                        valueColor = TerminalUpBuy
                    )
                    CalcRow(
                        label = if (isArabic) "الخسارة المحتملة في الصفقة" else "Potential loss",
                        value = "-${PriceFormatter.formatMoney(potentialLoss)} (-${PriceFormatter.formatDecimal(riskPctOfCapital, 2)}%)",
                        valueColor = TerminalDownSell
                    )
                    CalcRow(
                        label = if (isArabic) "رأس المال المتبقي بعد الخسارة" else "Capital after loss",
                        value = PriceFormatter.formatMoney(remainingAfterLoss),
                        valueColor = TerminalText
                    )
                    CalcRow(
                        label = if (isArabic) "أقصى خسائر متتالية قبل التوقف اليومي" else "Max losses before daily stop",
                        value = "$maxLossesBeforeDailyStop",
                        valueColor = if (maxLossesBeforeDailyStop <= 1) TerminalDownSell else TerminalAccentGold
                    )
                }
            }

            // Safe Recovery Plan Box (Strictly NO Martingale!)
            Surface(
                color = VioletContainer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, TerminalInfoViolet.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = TerminalInfoViolet,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isArabic) "خطة التعويض الآمن والزيادة التدريجية" else "Safe Recovery Plan (No Martingale)",
                            color = TerminalInfoViolet,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Text(
                        text = if (isArabic) {
                            "لا تضاعف مبلغ الصفقة بعد الخسارة لأن المضاعفة تستهلك رأس المال بالكامل سريعاً."
                        } else {
                            "Never double your stake after a loss — Martingale rapidly wipes out capital."
                        },
                        color = TerminalText,
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider(color = TerminalBorder.copy(alpha = 0.5f))
                    Text(
                        text = if (isArabic) {
                            "• بنفس مبلغ الصفقة الحالي: تحتاج $winsToRecoverExact صفقة رابحة لتعويض الخسارة، و$winsForNetGrowth صفقات رابحة لتحقيق صافي ربح يقارب ${PriceFormatter.formatMoney(netProfitAfterRecovery)}."
                        } else {
                            "• At the same amount: $winsToRecoverExact win(s) recover the loss; $winsForNetGrowth win(s) yield +${PriceFormatter.formatMoney(netProfitAfterRecovery)} net profit."
                        },
                        color = TerminalText,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = if (isArabic) {
                            "• بالمخاطرة الآمنة الثابتة (1.5% = ${PriceFormatter.formatMoney(safeStake)}): تُعوّض الخسارة عبر $safeWinsToRecover صفقة رابحة بدون ضغط نفسي أو تصفير للحساب."
                        } else {
                            "• At safer fixed 1.5% (${PriceFormatter.formatMoney(safeStake)}): recovers loss in $safeWinsToRecover winning trade(s) safely."
                        },
                        color = TerminalTextMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun CalcRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = TerminalTextMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        LtrMonoText(
            text = value,
            color = valueColor,
            fontSizeSp = 13f,
            fontWeight = FontWeight.Bold
        )
    }
}
