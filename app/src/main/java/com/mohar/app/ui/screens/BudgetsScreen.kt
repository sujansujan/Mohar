package com.mohar.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import com.mohar.app.ui.components.MoharIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohar.app.ui.BudgetProgressItem
import com.mohar.app.ui.MoharUiState
import com.mohar.app.ui.components.LedgerCard
import com.mohar.app.ui.components.MoharMotion
import com.mohar.app.ui.components.MonthPeriodSelector
import com.mohar.app.ui.components.SpendingDonutChart
import com.mohar.app.ui.components.TabularAmountText
import com.mohar.app.ui.components.categoryIconFor
import com.mohar.app.ui.components.rememberMoharHaptics
import com.mohar.app.ui.theme.MoharTheme
import com.mohar.app.ui.theme.tabular
import com.mohar.app.util.CurrencyFormatter

@Composable
fun BudgetsScreen(
    uiState: MoharUiState,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onToggleCalendarMode: () -> Unit,
    onSaveBudget: (categoryId: String?, limitPaisa: Long, applyAllMonths: Boolean) -> Unit,
    onDeleteBudget: (budgetId: String) -> Unit,
    onOpenSapatiTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingTarget by remember { mutableStateOf<BudgetProgressItem?>(null) }
    var editingOverall by remember { mutableStateOf(false) }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 172.dp + navBarBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "बजेट",
                    style = MaterialTheme.typography.labelMedium,
                    color = MoharTheme.colors.brass
                )
                Text(
                    text = "Budgets",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
        }

        item {
            MonthPeriodSelector(
                period = uiState.activePeriod,
                onPrevious = onPreviousPeriod,
                onNext = onNextPeriod,
                onToggleCalendarMode = onToggleCalendarMode
            )
        }

        // Overall Monthly Budget Card
        item {
            val overall = uiState.overallBudget
            LedgerCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { editingOverall = true }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Overall Monthly Budget",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = uiState.activePeriod.label(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MoharTheme.colors.textSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit overall budget",
                            tint = MoharTheme.colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (overall == null || overall.limitPaisa <= 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Spent so far",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MoharTheme.colors.textSecondary
                                )
                                TabularAmountText(
                                    paisa = uiState.monthExpensePaisa,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MoharTheme.colors.expense
                                )
                            }
                            Text(
                                text = "Tap to set monthly cap",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        BudgetProgressBarBlock(item = overall)
                    }
                }
            }
        }

        // Spending Breakdown Donut Chart (Pure Compose Canvas)
        item {
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Spending Breakdown",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    SpendingDonutChart(
                        items = uiState.categoryBreakdown,
                        totalExpensePaisa = uiState.monthExpensePaisa
                    )
                }
            }
        }

        // Sapati Summary Card
        item {
            LedgerCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpenSapatiTab
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = MoharIcons.Handshake,
                                contentDescription = null,
                                tint = MoharTheme.colors.transfer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Sapati / Udharo Summary",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Manage →",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "You're Owed (Lent)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MoharTheme.colors.textSecondary
                            )
                            TabularAmountText(
                                paisa = uiState.sapatiSummary.totalLentOutstandingPaisa,
                                style = MaterialTheme.typography.titleMedium,
                                color = MoharTheme.colors.income
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "You Owe (Borrowed)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MoharTheme.colors.textSecondary
                            )
                            TabularAmountText(
                                paisa = uiState.sapatiSummary.totalBorrowedOutstandingPaisa,
                                style = MaterialTheme.typography.titleMedium,
                                color = MoharTheme.colors.expense
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tracked separately so Sapati never distorts your Income or Expense totals.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MoharTheme.colors.textSecondary
                    )
                }
            }
        }

        // Category Budgets List Header
        item {
            Text(
                text = "Category Budgets",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(uiState.categoryBudgets, key = { it.category?.id ?: "overall" }) { item ->
            val cat = item.category ?: return@items
            LedgerCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { editingTarget = item }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MoharTheme.colors.elevatedSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = categoryIconFor(cat.iconKey),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = cat.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (item.limitPaisa <= 0L) {
                            TabularAmountText(
                                paisa = item.spentPaisa,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MoharTheme.colors.textSecondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Set cap",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (item.limitPaisa > 0L) {
                        Spacer(modifier = Modifier.height(10.dp))
                        BudgetProgressBarBlock(item = item)
                    }
                }
            }
        }
    }

    if (editingOverall) {
        EditBudgetDialog(
            title = "Overall Monthly Budget",
            currentLimitPaisa = uiState.overallBudget?.limitPaisa ?: 0L,
            existingBudgetId = uiState.overallBudget?.budgetId,
            onDismiss = { editingOverall = false },
            onSave = { paisa, applyAll ->
                onSaveBudget(null, paisa, applyAll)
                editingOverall = false
            },
            onDelete = { id ->
                onDeleteBudget(id)
                editingOverall = false
            }
        )
    }

    editingTarget?.let { target ->
        EditBudgetDialog(
            title = "${target.category?.name ?: "Category"} Budget",
            currentLimitPaisa = target.limitPaisa,
            existingBudgetId = target.budgetId,
            onDismiss = { editingTarget = null },
            onSave = { paisa, applyAll ->
                onSaveBudget(target.category?.id, paisa, applyAll)
                editingTarget = null
            },
            onDelete = { id ->
                onDeleteBudget(id)
                editingTarget = null
            }
        )
    }
}

@Composable
private fun BudgetProgressBarBlock(item: BudgetProgressItem) {
    val barColor = when {
        item.percentInt >= 100 -> MoharTheme.colors.expense
        item.percentInt >= 80 -> MoharTheme.colors.transfer
        else -> MoharTheme.colors.income
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TabularAmountText(
                    paisa = item.spentPaisa,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = barColor
                )
                Text(
                    text = " / ${CurrencyFormatter.formatPaisa(item.limitPaisa, showDecimals = false)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MoharTheme.colors.textSecondary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.percentInt >= 80) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Budget warning",
                        tint = barColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = "${item.percentInt}%",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = barColor
                )
            }
        }
        val animatedProgress by animateFloatAsState(
            targetValue = item.ratio.coerceIn(0f, 1f),
            animationSpec = tween(240, easing = MoharMotion.SnappyDecel),
            label = "budgetProgress"
        )
        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = MoharTheme.colors.divider,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
private fun EditBudgetDialog(
    title: String,
    currentLimitPaisa: Long,
    existingBudgetId: String?,
    onDismiss: () -> Unit,
    onSave: (Long, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    val haptics = rememberMoharHaptics()
    var text by remember {
        mutableStateOf(
            if (currentLimitPaisa > 0L) (currentLimitPaisa / 100L).toString() else ""
        )
    }
    var applyAll by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Monthly Limit (NPR)") },
                    prefix = { Text("Rs. ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = applyAll,
                        onCheckedChange = {
                            haptics.tap()
                            applyAll = it
                        }
                    )
                    Text(
                        text = "Apply as default every month",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val paisa = CurrencyFormatter.parseRupeesStringToPaisa(text) ?: 0L
                    if (paisa > 0L) {
                        haptics.confirm()
                        onSave(paisa, applyAll)
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (existingBudgetId != null) {
                    TextButton(
                        onClick = {
                            haptics.reject()
                            onDelete(existingBudgetId)
                        }
                    ) {
                        Text("Remove", color = MoharTheme.colors.expense)
                    }
                }
                TextButton(
                    onClick = {
                        haptics.tap()
                        onDismiss()
                    }
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
