package com.mohar.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohar.app.data.db.AccountEntity
import com.mohar.app.data.db.CategoryEntity
import com.mohar.app.data.db.CategoryType
import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionType
import com.mohar.app.ui.BalanceDriftAlert
import com.mohar.app.ui.MoharUiState
import com.mohar.app.ui.components.BahiKhataHeroCard
import com.mohar.app.ui.components.LedgerCard
import com.mohar.app.ui.components.LedgerDoubleRule
import com.mohar.app.ui.components.MoharHaptics
import com.mohar.app.ui.components.MoharIcons
import com.mohar.app.ui.components.MoharMotion
import com.mohar.app.ui.components.MonthPeriodSelector
import com.mohar.app.ui.components.TabularAmountText
import com.mohar.app.ui.components.categoryIconFor
import com.mohar.app.ui.components.rememberMoharHaptics
import com.mohar.app.ui.theme.MoharTheme
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.BsDateConverter
import com.mohar.app.util.bsdate.CalendarMode
import java.util.Locale
import kotlin.math.abs

@Composable
fun HomeScreen(
    uiState: MoharUiState,
    selectedAccountFilterId: String?,
    onSelectAccountFilter: (String?) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onToggleCalendarMode: () -> Unit,
    onApprovePending: (tx: TransactionEntity, categoryId: String?) -> Unit,
    onApproveAllPending: () -> Unit,
    onDismissPending: (String) -> Unit,
    onEditTransaction: (String) -> Unit,
    onOpenStatementImport: () -> Unit,
    onAlignBalanceDrift: (BalanceDriftAlert) -> Unit,
    onDismissBalanceDrift: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberMoharHaptics()

    val accountMap = remember(uiState.accountsWithBalance) {
        uiState.accountsWithBalance.associate { it.account.id to it.account }
    }
    val categoryMap = remember(uiState.categories) {
        uiState.categories.associateBy { it.id }
    }
    val calendarMode = uiState.activePeriod.calendarMode

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredTransactions = remember(
        uiState.monthTransactions,
        selectedAccountFilterId,
        searchQuery,
        accountMap,
        categoryMap
    ) {
        val q = searchQuery.trim().lowercase(Locale.ENGLISH)
        uiState.monthTransactions.filter { tx ->
            val accountMatch = selectedAccountFilterId == null ||
                tx.accountId == selectedAccountFilterId ||
                tx.toAccountId == selectedAccountFilterId
            if (!accountMatch) return@filter false
            if (q.isEmpty()) return@filter true
            val catName = tx.categoryId?.let { categoryMap[it]?.name }.orEmpty()
            val accName = accountMap[tx.accountId]?.name.orEmpty()
            val toAccName = tx.toAccountId?.let { accountMap[it]?.name }.orEmpty()
            tx.counterparty.lowercase(Locale.ENGLISH).contains(q) ||
                tx.note.lowercase(Locale.ENGLISH).contains(q) ||
                tx.tags.lowercase(Locale.ENGLISH).contains(q) ||
                catName.lowercase(Locale.ENGLISH).contains(q) ||
                accName.lowercase(Locale.ENGLISH).contains(q) ||
                toAccName.lowercase(Locale.ENGLISH).contains(q)
        }
    }

    val groupedByDay = remember(filteredTransactions, calendarMode) {
        filteredTransactions
            .groupBy { BsDateConverter.formatAdIso(it.timestamp) }
            .entries
            .sortedByDescending { it.key }
            .map { (_, list) ->
                val header = BsDateConverter.formatDayHeader(list.first().timestamp, calendarMode)
                header to list
            }
    }

    val heroAccounts = remember(uiState.accountsWithBalance) {
        uiState.accountsWithBalance
            .sortedByDescending { it.balancePaisa != 0L }
            .take(3)
    }

    val todayNepali = remember {
        BsDateConverter.epochMillisToBsDate(System.currentTimeMillis()).toNepaliDisplayString()
    }

    var expandReviewQueue by remember { mutableStateOf(true) }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 180.dp + navBarBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Understated Nepali Ledger Header with Search Toggle
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "खाता",
                        style = MaterialTheme.typography.labelMedium,
                        color = MoharTheme.colors.brass
                    )
                    Text(
                        text = "Ledger",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = todayNepali,
                        style = MaterialTheme.typography.labelLarge,
                        color = MoharTheme.colors.textSecondary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            haptics.tap()
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search ledger",
                            tint = if (showSearch || searchQuery.isNotBlank()) MoharTheme.colors.brass else MoharTheme.colors.textSecondary
                        )
                    }
                }
            }
        }

        // Collapsible Search Bar
        item {
            AnimatedVisibility(
                visible = showSearch,
                enter = MoharMotion.expandEnter,
                exit = MoharMotion.expandExit
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search remarks, merchant, category (e.g. khaja, rent, pathao)...") },
                    leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                haptics.tap()
                                searchQuery = ""
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Signature Nepali Bahi-Khata Hero Card
        item {
            val colors = MoharTheme.colors
            BahiKhataHeroCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Net Balance",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.heroTextMuted
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    TabularAmountText(
                        paisa = uiState.netBalancePaisa,
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.heroText
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    LedgerDoubleRule(color = colors.heroBorder.copy(alpha = 0.55f))
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        heroAccounts.forEach { acc ->
                            val isSelected = selectedAccountFilterId == acc.account.id
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        haptics.tap()
                                        onSelectAccountFilter(if (isSelected) null else acc.account.id)
                                    }
                                    .padding(vertical = 2.dp)
                            ) {
                                Text(
                                    text = acc.account.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) colors.heroBorder else colors.heroTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TabularAmountText(
                                    paisa = acc.balancePaisa,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.heroText,
                                    showDecimals = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // BS / AD Month Selector + Income vs Expense Summary
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MonthPeriodSelector(
                    period = uiState.activePeriod,
                    onPrevious = onPreviousPeriod,
                    onNext = onNextPeriod,
                    onToggleCalendarMode = onToggleCalendarMode
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SummaryMetricCard(
                        title = "Income",
                        nepaliLabel = "आम्दानी",
                        paisa = uiState.monthIncomePaisa,
                        isIncome = true,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        title = "Expense",
                        nepaliLabel = "खर्च",
                        paisa = uiState.monthExpensePaisa,
                        isIncome = false,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Live Bank Avail Bal Drift Alert
        if (uiState.balanceDriftAlerts.isNotEmpty()) {
            item {
                val alert = uiState.balanceDriftAlerts.first()
                LedgerCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MoharTheme.colors.expenseContainer,
                    borderColor = MoharTheme.colors.expense.copy(alpha = 0.45f)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${alert.accountName} off by ${CurrencyFormatter.formatPaisa(abs(alert.driftPaisa))}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MoharTheme.colors.expense
                            )
                            IconButton(
                                onClick = {
                                    haptics.reject()
                                    onDismissBalanceDrift(alert.accountId)
                                },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(
                            text = "Latest SMS reported ${CurrencyFormatter.formatPaisa(alert.reportedBalancePaisa)} vs ledger ${CurrencyFormatter.formatPaisa(alert.bookBalancePaisa)}. A bank SMS may have been missed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    onOpenStatementImport()
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Import Statement", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = {
                                    haptics.confirm()
                                    onAlignBalanceDrift(alert)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Sync Balance", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Pending Auto-Captured Review Banner (with 1-tap inline category chips!)
        if (uiState.pendingTransactions.isNotEmpty()) {
            item {
                PendingReviewBanner(
                    pending = uiState.pendingTransactions,
                    expanded = expandReviewQueue,
                    accountMap = accountMap,
                    categories = uiState.categories,
                    categoryMap = categoryMap,
                    calendarMode = calendarMode,
                    haptics = haptics,
                    onToggleExpand = {
                        haptics.tap()
                        expandReviewQueue = !expandReviewQueue
                    },
                    onApprove = onApprovePending,
                    onApproveAll = onApproveAllPending,
                    onEdit = onEditTransaction,
                    onDismiss = onDismissPending
                )
            }
        }

        // Account Filter Strip + Entries Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedAccountFilterId != null) {
                            "${accountMap[selectedAccountFilterId]?.name ?: "Account"} Entries"
                        } else {
                            "Entries"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${filteredTransactions.size} transactions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MoharTheme.colors.textSecondary
                    )
                }

                // Compact Account Filter Chips
                if (uiState.accountsWithBalance.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedAccountFilterId == null,
                            onClick = {
                                haptics.tap()
                                onSelectAccountFilter(null)
                            },
                            label = { Text("All") }
                        )
                        uiState.accountsWithBalance.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountFilterId == acc.account.id,
                                onClick = {
                                    haptics.tap()
                                    onSelectAccountFilter(
                                        if (selectedAccountFilterId == acc.account.id) null else acc.account.id
                                    )
                                },
                                label = { Text(acc.account.name) }
                            )
                        }
                    }
                }
            }
        }

        if (groupedByDay.isEmpty()) {
            item {
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank() || selectedAccountFilterId != null) {
                                "No matching entries"
                            } else {
                                "No entries for ${uiState.activePeriod.label()}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (searchQuery.isNotBlank() || selectedAccountFilterId != null) {
                                "Try clearing your search or account filter."
                            } else {
                                "Tap + to log cash or digital spending, or scan a bill."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )
                    }
                }
            }
        } else {
            groupedByDay.forEach { (dayHeader, dayList) ->
                item(key = "header_$dayHeader") {
                    Text(
                        text = dayHeader,
                        style = MaterialTheme.typography.labelLarge,
                        color = MoharTheme.colors.textSecondary,
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = tween(140),
                                fadeOutSpec = tween(100),
                                placementSpec = spring(dampingRatio = 0.85f, stiffness = 750f)
                            )
                            .padding(top = 4.dp, bottom = 2.dp)
                    )
                }
                item(key = "group_$dayHeader") {
                    LedgerCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(150),
                                fadeOutSpec = tween(100),
                                placementSpec = spring(dampingRatio = 0.85f, stiffness = 750f)
                            )
                    ) {
                        Column {
                            dayList.forEachIndexed { idx, tx ->
                                TransactionRowItem(
                                    tx = tx,
                                    accountMap = accountMap,
                                    categoryMap = categoryMap,
                                    haptics = haptics,
                                    onClick = { onEditTransaction(tx.id) }
                                )
                                if (idx < dayList.lastIndex) {
                                    HorizontalDivider(
                                        color = MoharTheme.colors.divider,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricCard(
    title: String,
    nepaliLabel: String,
    paisa: Long,
    isIncome: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (isIncome) MoharTheme.colors.income else MoharTheme.colors.expense
    val badgeBg = if (isIncome) MoharTheme.colors.incomeContainer else MoharTheme.colors.expenseContainer

    LedgerCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isIncome) MoharIcons.ArrowDownward else MoharIcons.ArrowUpward,
                            contentDescription = title,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MoharTheme.colors.textSecondary
                    )
                }
                Text(
                    text = nepaliLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MoharTheme.colors.brass
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            TabularAmountText(
                paisa = paisa,
                style = MaterialTheme.typography.titleLarge,
                color = accent
            )
        }
    }
}

@Composable
private fun PendingReviewBanner(
    pending: List<TransactionEntity>,
    expanded: Boolean,
    accountMap: Map<String, AccountEntity>,
    categories: List<CategoryEntity>,
    categoryMap: Map<String, CategoryEntity>,
    calendarMode: CalendarMode,
    haptics: MoharHaptics,
    onToggleExpand: () -> Unit,
    onApprove: (TransactionEntity, String?) -> Unit,
    onApproveAll: () -> Unit,
    onEdit: (String) -> Unit,
    onDismiss: (String) -> Unit
) {
    val expenseCats = remember(categories) { categories.filter { it.type == CategoryType.EXPENSE } }
    val incomeCats = remember(categories) { categories.filter { it.type == CategoryType.INCOME } }
    val selectedCategoryOverrides = remember { mutableStateMapOf<String, String>() }

    LedgerCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MoharTheme.colors.transferContainer,
        borderColor = MoharTheme.colors.brass.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MoharIcons.Inbox,
                        contentDescription = null,
                        tint = MoharTheme.colors.brass,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "${pending.size} Captured to Review",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Pick a category chip & approve in 1 tap",
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )
                    }
                }
                if (pending.size > 1) {
                    TextButton(
                        onClick = {
                            haptics.confirm()
                            onApproveAll()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(MoharIcons.DoneAll, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Approve All", style = MaterialTheme.typography.labelMedium)
                    }
                }
                val chevronRotation by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = tween(180, easing = MoharMotion.SnappyDecel),
                    label = "reviewChevron"
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Toggle review list",
                    tint = MoharTheme.colors.textSecondary,
                    modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = MoharMotion.expandEnter,
                exit = MoharMotion.expandExit
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pending.take(5).forEach { tx ->
                        val activeCatId = selectedCategoryOverrides[tx.id] ?: tx.categoryId
                        val accName = accountMap[tx.accountId]?.name ?: "Account"
                        val toName = tx.toAccountId?.let { accountMap[it]?.name }
                        val catName = activeCatId?.let { categoryMap[it]?.name }
                            ?: if (tx.type == TransactionType.TRANSFER) "Self Transfer" else "Other"
                        val subtitle = buildString {
                            append(accName)
                            if (toName != null) append(" → $toName")
                            append(" · ")
                            append(catName)
                            append(" · ")
                            append(BsDateConverter.formatDate(tx.timestamp, calendarMode))
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MoharTheme.colors.elevatedSurface
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tx.counterparty.ifBlank { tx.paymentMethod.ifBlank { "Transaction" } },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MoharTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (tx.note.isNotBlank()) {
                                            Text(
                                                text = "Remarks: ${tx.note}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MoharTheme.colors.brass,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TabularAmountText(
                                        paisa = tx.amountPaisa,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = when (tx.type) {
                                            TransactionType.EXPENSE -> MoharTheme.colors.expense
                                            TransactionType.INCOME -> MoharTheme.colors.income
                                            TransactionType.TRANSFER -> MoharTheme.colors.transfer
                                        }
                                    )
                                }

                                // 1-Tap Inline Category Quick-Picker Strip
                                if (tx.type != TransactionType.TRANSFER) {
                                    val quickCats = if (tx.type == TransactionType.INCOME) incomeCats else expenseCats
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp)
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        quickCats.forEach { cat ->
                                            val isPicked = activeCatId == cat.id
                                            FilterChip(
                                                selected = isPicked,
                                                onClick = {
                                                    haptics.tap()
                                                    selectedCategoryOverrides[tx.id] = cat.id
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = categoryIconFor(cat.iconKey),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                },
                                                label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            haptics.confirm()
                                            onApprove(tx, activeCatId)
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(vertical = 6.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MoharTheme.colors.income
                                        )
                                    ) {
                                        Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Approve", style = MaterialTheme.typography.labelLarge)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tap()
                                            onEdit(tx.id)
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Edit", style = MaterialTheme.typography.labelLarge)
                                    }
                                    IconButton(
                                        onClick = {
                                            haptics.reject()
                                            onDismiss(tx.id)
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Dismiss",
                                            tint = MoharTheme.colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (pending.size > 5) {
                        Text(
                            text = "+ ${pending.size - 5} more waiting in review queue",
                            style = MaterialTheme.typography.labelSmall,
                            color = MoharTheme.colors.textSecondary,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionRowItem(
    tx: TransactionEntity,
    accountMap: Map<String, AccountEntity>,
    categoryMap: Map<String, CategoryEntity>,
    haptics: MoharHaptics,
    onClick: () -> Unit
) {
    val category = tx.categoryId?.let { categoryMap[it] }
    val fromAcc = accountMap[tx.accountId]?.name ?: "Account"
    val toAcc = tx.toAccountId?.let { accountMap[it]?.name }

    val amountColor = when (tx.type) {
        TransactionType.EXPENSE -> MoharTheme.colors.expense
        TransactionType.INCOME -> MoharTheme.colors.income
        TransactionType.TRANSFER -> MoharTheme.colors.transfer
    }
    val badgeBg = when (tx.type) {
        TransactionType.EXPENSE -> MoharTheme.colors.expenseContainer
        TransactionType.INCOME -> MoharTheme.colors.incomeContainer
        TransactionType.TRANSFER -> MoharTheme.colors.transferContainer
    }
    val icon = when (tx.type) {
        TransactionType.TRANSFER -> MoharIcons.CompareArrows
        else -> categoryIconFor(category?.iconKey ?: "category")
    }

    val title = tx.counterparty.ifBlank {
        when (tx.type) {
            TransactionType.TRANSFER -> if (toAcc != null) "$fromAcc → $toAcc" else "Transfer"
            else -> category?.name ?: "Transaction"
        }
    }

    val subtitle = buildString {
        if (tx.type == TransactionType.TRANSFER) {
            append(if (toAcc != null) "$fromAcc → $toAcc" else fromAcc)
        } else {
            append(category?.name ?: "Other")
            append(" · ")
            append(fromAcc)
        }
        append(" · ")
        append(BsDateConverter.formatTime12(tx.timestamp))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = amountColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MoharTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (tx.note.isNotBlank()) {
                Text(
                    text = tx.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MoharTheme.colors.brass,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        val signedPaisa = when (tx.type) {
            TransactionType.EXPENSE -> -tx.amountPaisa
            TransactionType.INCOME -> tx.amountPaisa
            TransactionType.TRANSFER -> tx.amountPaisa
        }
        TabularAmountText(
            paisa = signedPaisa,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = amountColor,
            showSign = tx.type == TransactionType.INCOME
        )
    }
}
