package com.mohar.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohar.app.ui.CategorySpendItem
import com.mohar.app.ui.theme.MoharTheme
import com.mohar.app.ui.theme.tabular
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.ActiveMonthPeriod
import com.mohar.app.util.bsdate.CalendarMode

/**
 * Authentic Palpali Dhaka geometric diamond weave strip drawn natively in Compose Canvas.
 * Gives both Light (Lokta Paper) and Dark (Patan Copper & Sal Wood) an unmistakable Nepali craft detail.
 */
@Composable
fun DhakaPatternStrip(
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    primaryColor: Color = MoharTheme.colors.brass,
    secondaryColor: Color = MoharTheme.colors.expense,
    accentColor: Color = MoharTheme.colors.dhakaIndigo
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val h = size.height
        val unit = h * 1.6f
        val count = (size.width / unit).toInt() + 2
        val halfU = unit / 2f
        val halfH = h / 2f

        // Subtle base thread
        drawRect(color = primaryColor.copy(alpha = 0.16f))

        for (i in 0 until count) {
            val startX = i * unit
            val midX = startX + halfU
            val endX = startX + unit

            // Outer Dhaka diamond
            val outer = Path().apply {
                moveTo(midX, 0f)
                lineTo(endX, halfH)
                lineTo(midX, h)
                lineTo(startX, halfH)
                close()
            }
            val tileColor = when (i % 3) {
                0 -> primaryColor.copy(alpha = 0.88f)
                1 -> secondaryColor.copy(alpha = 0.72f)
                else -> accentColor.copy(alpha = 0.72f)
            }
            drawPath(outer, color = tileColor)

            // Inner woven center facet
            val insetX = unit * 0.27f
            val insetY = h * 0.27f
            val inner = Path().apply {
                moveTo(midX, insetY)
                lineTo(endX - insetX, halfH)
                lineTo(midX, h - insetY)
                lineTo(startX + insetX, halfH)
                close()
            }
            drawPath(inner, color = primaryColor.copy(alpha = 0.35f))
        }
    }
}

/**
 * Traditional Nepali Bahi-Khata double hairline brass divider.
 */
@Composable
fun LedgerDoubleRule(
    modifier: Modifier = Modifier,
    color: Color = MoharTheme.colors.brass.copy(alpha = 0.42f)
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(color)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(color.copy(alpha = 0.5f))
        )
    }
}

/**
 * Signature Nepali Bahi-Khata (बही खाता) hero card with crimson/oxblood cloth gradient,
 * Patan brass border, and woven Palpali Dhaka top trim.
 */
@Composable
fun BahiKhataHeroCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = MoharTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = modifier.clip(shape),
        shape = shape,
        border = BorderStroke(1.2.dp, colors.heroBorder.copy(alpha = 0.75f)),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.background(
                Brush.linearGradient(
                    colors = listOf(colors.heroStart, colors.heroEnd)
                )
            )
        ) {
            DhakaPatternStrip(
                height = 7.dp,
                primaryColor = colors.heroBorder,
                secondaryColor = colors.heroText.copy(alpha = 0.55f),
                accentColor = colors.dhakaIndigo
            )
            content()
        }
    }
}

@Composable
fun LedgerCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MoharTheme.colors.cardSurface,
    borderColor: Color = MoharTheme.colors.divider,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val haptics = rememberMoharHaptics()
    val shape = RoundedCornerShape(16.dp)
    val border = BorderStroke(1.dp, borderColor)
    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        Card(
            onClick = {
                haptics.tap()
                onClick()
            },
            modifier = modifier.tactilePressScale(interactionSource, pressedScale = 0.985f),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            interactionSource = interactionSource
        ) {
            content()
        }
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            content()
        }
    }
}

@Composable
fun TabularAmountText(
    paisa: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    showPrefix: Boolean = true,
    showSign: Boolean = false,
    showDecimals: Boolean = true
) {
    Text(
        text = CurrencyFormatter.formatPaisa(
            paisa = paisa,
            showPrefix = showPrefix,
            showSign = showSign,
            showDecimals = showDecimals
        ),
        modifier = modifier,
        style = style.tabular(),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun CalendarModePill(
    mode: CalendarMode,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberMoharHaptics()
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable {
                haptics.tap()
                onToggle()
            },
        shape = RoundedCornerShape(20.dp),
        color = MoharTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MoharTheme.colors.divider)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarChipSegment("BS", selected = mode == CalendarMode.BS)
            CalendarChipSegment("AD", selected = mode == CalendarMode.AD)
        }
    }
}

@Composable
private fun CalendarChipSegment(label: String, selected: Boolean) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MoharTheme.colors.textSecondary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

@Composable
fun MonthPeriodSelector(
    period: ActiveMonthPeriod,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleCalendarMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberMoharHaptics()
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    haptics.tap()
                    onPrevious()
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous month"
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                Text(
                    text = period.label(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                period.nepaliLabel()?.let { np ->
                    Text(
                        text = np,
                        style = MaterialTheme.typography.labelSmall,
                        color = MoharTheme.colors.brass
                    )
                }
            }
            IconButton(
                onClick = {
                    haptics.tap()
                    onNext()
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next month"
                )
            }
        }
        CalendarModePill(mode = period.calendarMode, onToggle = onToggleCalendarMode)
    }
}

fun categoryIconFor(iconKey: String): ImageVector = when (iconKey) {
    "coffee" -> MoharIcons.Coffee
    "shopping_basket" -> MoharIcons.ShoppingBasket
    "directions_car" -> MoharIcons.DirectionsCar
    "bolt" -> MoharIcons.Bolt
    "smartphone" -> MoharIcons.Smartphone
    "home" -> Icons.Default.Home
    "shopping_bag" -> MoharIcons.ShoppingBag
    "medical_services" -> MoharIcons.MedicalServices
    "movie" -> MoharIcons.Movie
    "account_balance" -> MoharIcons.AccountBalance
    "payments" -> MoharIcons.Payments
    "more_horiz" -> MoharIcons.MoreHoriz
    "work" -> MoharIcons.Work
    "redeem" -> MoharIcons.Redeem
    "savings" -> MoharIcons.Savings
    "transfer" -> MoharIcons.CompareArrows
    "wallet" -> MoharIcons.AccountBalanceWallet
    "label" -> MoharIcons.Label
    else -> MoharIcons.Category
}

@Composable
fun SpendingDonutChart(
    items: List<CategorySpendItem>,
    totalExpensePaisa: Long,
    modifier: Modifier = Modifier,
    chartSize: Dp = 156.dp
) {
    val palette = MoharTheme.colors.chartPalette
    val emptyRingColor = MoharTheme.colors.divider

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(chartSize),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(chartSize)) {
                val strokeWidth = 22.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(inset, inset)

                if (items.isEmpty() || totalExpensePaisa <= 0L) {
                    drawArc(
                        color = emptyRingColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )
                } else {
                    var startAngle = -90f
                    items.forEachIndexed { index, item ->
                        val sweep = (item.percentage * 360f).coerceAtLeast(2f)
                        val color = palette[index % palette.size]
                        drawArc(
                            color = color,
                            startAngle = startAngle,
                            sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                        startAngle += sweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.labelSmall,
                    color = MoharTheme.colors.textSecondary
                )
                Text(
                    text = CurrencyFormatter.formatCompactPaisa(totalExpensePaisa),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (items.isEmpty()) {
                Text(
                    text = "No expenses recorded in this month yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MoharTheme.colors.textSecondary
                )
            } else {
                items.take(5).forEachIndexed { index, item ->
                    val dotColor = palette[index % palette.size]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = item.category.name,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${(item.percentage * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MoharTheme.colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompactNumericKeypad(
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberMoharHaptics()
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(".", "0", "DEL")
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (key in row) {
                    val keyInteraction = remember(key) { MutableInteractionSource() }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .tactilePressScale(keyInteraction, pressedScale = 0.94f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = keyInteraction,
                                indication = LocalIndication.current
                            ) {
                                when (key) {
                                    "DEL" -> {
                                        haptics.keypad()
                                        onBackspace()
                                    }
                                    else -> {
                                        haptics.keypad()
                                        onKeyPress(key)
                                    }
                                }
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = MoharTheme.colors.cardSurface,
                        border = BorderStroke(1.dp, MoharTheme.colors.divider)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (key == "DEL") {
                                Icon(
                                    imageVector = MoharIcons.Backspace,
                                    contentDescription = "Backspace",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                Text(
                                    text = key,
                                    style = MaterialTheme.typography.titleLarge.tabular(),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("100", "500", "1000", "CLR").forEach { quick ->
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (quick == "CLR") {
                                haptics.reject()
                                onClear()
                            } else {
                                haptics.keypad()
                                onKeyPress("+$quick")
                            }
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (quick == "CLR") MoharTheme.colors.expenseContainer else MoharTheme.colors.elevatedSurface,
                    border = BorderStroke(1.dp, MoharTheme.colors.divider)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (quick == "CLR") "Clear" else "+$quick",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = if (quick == "CLR") MoharTheme.colors.expense else MoharTheme.colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}
