package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AppStrings
import com.example.core.TimeUtils
import com.example.data.model.Direction
import com.example.data.model.PlanStatus
import com.example.ui.theme.DownSellContainer
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.NeutralContainer
import com.example.ui.theme.TerminalAccentGold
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
import com.example.ui.theme.monoTextStyle

@Composable
fun LtrMonoText(
    text: String,
    color: Color = TerminalText,
    fontSizeSp: Float = 13f,
    fontWeight: FontWeight = FontWeight.Medium,
    maxLines: Int = 1,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = text,
            color = color,
            style = monoTextStyle(fontSizeSp, fontWeight),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
    }
}

@Composable
fun TopTerminalBar(
    strings: AppStrings,
    cairoNowSec: Long,
    isRefreshing: Boolean,
    isLiveAutoSync: Boolean = false,
    hasUpdateAvailable: Boolean = false,
    onUpdateClick: () -> Unit = {},
    onToggleLanguage: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Brand Mark + subtle live indicator dot
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_money_foreground_1798539121205),
                    contentDescription = strings.appName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = strings.appName,
                        color = TerminalAccentGold,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    )
                    if (isLiveAutoSync) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(TerminalUpBuy)
                            )
                            Text(
                                text = if (strings.isArabic) "مباشر" else "LIVE",
                                color = TerminalUpBuy,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Cairo clock chip + update badge + actions
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (hasUpdateAvailable) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(GoldContainer)
                            .clickable { onUpdateClick() }
                            .testTag("header_update_badge")
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (strings.isArabic) "تحديث" else "Update",
                            color = TerminalAccentGold,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                Surface(
                    color = TerminalSurface2,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TerminalBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = TerminalTextMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        LtrMonoText(
                            text = "${TimeUtils.formatCairoTime(cairoNowSec)} Cairo",
                            color = TerminalText,
                            fontSizeSp = 11f,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Refresh button (48dp touch target)
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier.testTag("refresh_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = TerminalAccentGold,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = strings.refresh,
                            tint = TerminalText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Language Toggle (48dp touch target)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(TerminalSurface2)
                        .clickable { onToggleLanguage() }
                        .testTag("language_toggle")
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.langToggle,
                        color = TerminalAccentGold,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun TerminalBanner(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    accentColor: Color,
    containerColor: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                color = TerminalText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            if (actionLabel != null && onAction != null) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.18f))
                        .clickable { onAction() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = actionLabel,
                        color = accentColor,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
fun StatusBannersColumn(
    strings: AppStrings,
    isMarketClosed: Boolean,
    isStale: Boolean,
    isOffline: Boolean,
    hasProviderErrors: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isMarketClosed) {
            TerminalBanner(
                icon = Icons.Outlined.Schedule,
                text = "${strings.marketClosed}: ${strings.marketClosedHint}",
                accentColor = TerminalAccentGold,
                containerColor = GoldContainer
            )
        }
        if (isOffline) {
            TerminalBanner(
                icon = Icons.Outlined.CloudOff,
                text = strings.offlineBanner,
                accentColor = TerminalDownSell,
                containerColor = DownSellContainer,
                actionLabel = strings.retry,
                onAction = onRetry
            )
        } else if (hasProviderErrors) {
            TerminalBanner(
                icon = Icons.Outlined.ErrorOutline,
                text = strings.providerFailedBanner,
                accentColor = TerminalDownSell,
                containerColor = DownSellContainer,
                actionLabel = strings.retry,
                onAction = onRetry
            )
        }
        if (isStale && !isMarketClosed) {
            TerminalBanner(
                icon = Icons.Outlined.WarningAmber,
                text = strings.staleData,
                accentColor = TerminalDownSell,
                containerColor = DownSellContainer,
                actionLabel = strings.retry,
                onAction = onRetry
            )
        }
    }
}

@Composable
fun DirectionPill(
    direction: Direction,
    label: String,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isBuy = direction == Direction.BUY
    val fg = if (isBuy) TerminalUpBuy else TerminalDownSell
    val bg = if (isBuy) UpBuyContainer else DownSellContainer
    val arrow = if (isBuy) "▲" else "▼"
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = arrow,
                color = fg,
                fontSize = if (compact) 9.sp else 10.sp
            )
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 11.sp else 12.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    containerColor: Color = color.copy(alpha = 0.16f),
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

fun planStatusColor(status: PlanStatus): Color = when (status) {
    PlanStatus.TP1_HIT, PlanStatus.TP2_HIT -> TerminalUpBuy
    PlanStatus.STOPPED -> TerminalDownSell
    PlanStatus.ENTERED -> TerminalAccentGold
    PlanStatus.PENDING -> TerminalInfoViolet
    PlanStatus.EXPIRED -> TerminalTextMuted
}

@Composable
fun ScoreRingGauge(
    score: Int,
    size: Dp = 52.dp,
    strokeWidth: Dp = 4.5.dp,
    dimmed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val safeScore = score.coerceIn(0, 100)
    val ringColor = when {
        dimmed -> TerminalTextMuted.copy(alpha = 0.6f)
        safeScore >= 70 -> TerminalUpBuy
        safeScore >= 55 -> TerminalAccentGold
        else -> TerminalTextMuted
    }
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = TerminalBorder,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = (safeScore / 100f) * 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        LtrMonoText(
            text = "$safeScore",
            color = if (dimmed) TerminalTextMuted else TerminalText,
            fontSizeSp = if (size >= 50.dp) 15f else 12f,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun FooterDisclaimer(
    strings: AppStrings,
    lastUpdatedUtcSec: Long,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val timeText = if (lastUpdatedUtcSec > 0L) {
            strings.lastUpdated(TimeUtils.formatCairoTime(lastUpdatedUtcSec))
        } else {
            strings.refreshing
        }
        Text(
            text = "${strings.educationalFooter} • $timeText",
            color = TerminalTextMuted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2
        )
        Text(
            text = strings.quoteDifferenceNotice,
            color = TerminalTextMuted.copy(alpha = 0.72f),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            maxLines = 2
        )
    }
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    val brush = Brush.linearGradient(
        colors = listOf(TerminalSurface, TerminalSurface2, TerminalSurface),
        start = Offset(translate, 0f),
        end = Offset(translate + 300f, 120f)
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

@Composable
fun EmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(NeutralContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = TerminalTextMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = title,
                color = TerminalText,
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = subtitle,
                color = TerminalTextMuted,
                style = MaterialTheme.typography.bodySmall
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    color = GoldContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TerminalAccentGold.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onAction() }
                ) {
                    Text(
                        text = actionLabel,
                        color = TerminalAccentGold,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun NotValidatedBadge(strings: AppStrings, modifier: Modifier = Modifier) {
    StatusPill(
        text = strings.notValidated,
        color = TerminalDownSell,
        containerColor = DownSellContainer,
        modifier = modifier
    )
}

@Composable
fun LowSampleBadge(strings: AppStrings, count: Int, modifier: Modifier = Modifier) {
    StatusPill(
        text = "${strings.lowSample} ($count<100)",
        color = TerminalInfoViolet,
        containerColor = VioletContainer,
        modifier = modifier
    )
}
