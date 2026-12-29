package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MoneyDarkColorScheme = darkColorScheme(
    primary = TerminalAccentGold,
    onPrimary = TerminalBg,
    primaryContainer = GoldContainer,
    onPrimaryContainer = TerminalAccentGold,
    secondary = TerminalUpBuy,
    onSecondary = TerminalBg,
    secondaryContainer = UpBuyContainer,
    onSecondaryContainer = TerminalUpBuy,
    tertiary = TerminalInfoViolet,
    onTertiary = TerminalBg,
    tertiaryContainer = VioletContainer,
    onTertiaryContainer = TerminalInfoViolet,
    error = TerminalDownSell,
    onError = TerminalBg,
    errorContainer = DownSellContainer,
    onErrorContainer = TerminalDownSell,
    background = TerminalBg,
    onBackground = TerminalText,
    surface = TerminalSurface,
    onSurface = TerminalText,
    surfaceVariant = TerminalSurface2,
    onSurfaceVariant = TerminalTextMuted,
    outline = TerminalBorder,
    outlineVariant = TerminalBorder
)

private val MoneyShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun MoneyTheme(
    isArabic: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MoneyDarkColorScheme,
        typography = buildTerminalTypography(isArabic),
        shapes = MoneyShapes,
        content = content
    )
}
