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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import com.mohar.app.ui.components.MoharIcons
import com.mohar.app.ui.components.MoharMotion
import com.mohar.app.ui.components.rememberMoharHaptics
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.mohar.app.data.db.AccountEntity
import com.mohar.app.data.db.AccountType
import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.SapatiEntity
import com.mohar.app.data.db.SapatiType
import com.mohar.app.ui.MoharUiState
import com.mohar.app.ui.components.LedgerCard
import com.mohar.app.ui.components.TabularAmountText
import com.mohar.app.ui.theme.MoharTheme
import com.mohar.app.ui.theme.tabular
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.BsDateConverter
import kotlin.math.abs

@Composable
fun AccountsScreen(
    uiState: MoharUiState,
    onViewAccountLedger: (accountId: String) -> Unit,
    onSaveAccount: (id: String?, name: String, type: AccountType, bankName: String, last4: String, openingPaisa: Long) -> Unit,
    onReconcileAccount: (accountId: String, accountName: String, actualBalancePaisa: Long) -> Unit,
    onOpenStatementImport: () -> Unit,
    onSaveSapati: (person: String, type: SapatiType, amountPaisa: Long, accountId: String, note: String) -> Unit,
    onRecordRepayment: (sapatiId: String, amountPaisa: Long, accountId: String, note: String) -> Unit,
    onDeleteSapati: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberMoharHaptics()
    var reconcileTarget by remember { mutableStateOf<com.mohar.app.data.repository.AccountWithBalance?>(null) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var showAddAccountDialog by remember { mutableStateOf(false) }

    var showAddSapatiDialog by remember { mutableStateOf(false) }
    var repayTarget by remember { mutableStateOf<SapatiEntity?>(null) }
    var sapatiFilter by remember { mutableStateOf<SapatiType?>(null) }

    val cashAccountItem = uiState.accountsWithBalance.firstOrNull { it.account.type == AccountType.CASH }
    val cashBalancePaisa = cashAccountItem?.balancePaisa ?: 0L

    val filteredSapati = remember(uiState.sapatiRecords, sapatiFilter) {
        if (sapatiFilter == null) uiState.sapatiRecords
        else uiState.sapatiRecords.filter { it.type == sapatiFilter }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 196.dp + navBarBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "खाता र सापटी",
                        style = MaterialTheme.typography.labelMedium,
                        color = MoharTheme.colors.brass
                    )
                    Text(
                        text = "Accounts & Sapati",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        showAddAccountDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Account")
                }
            }
        }

        // 1-Tap Reconcile Cash Banner
        item {
            LedgerCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MoharTheme.colors.cardSurface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Physical Cash Wallet",
                            style = MaterialTheme.typography.labelLarge,
                            color = MoharTheme.colors.textSecondary
                        )
                        TabularAmountText(
                            paisa = cashBalancePaisa,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Button(
                        onClick = {
                            haptics.tap()
                            cashAccountItem?.let { reconcileTarget = it }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(MoharIcons.SyncAlt, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reconcile Cash")
                    }
                }
            }
        }

        // Account Cards
        items(uiState.accountsWithBalance, key = { it.account.id }) { item ->
            val acc = item.account
            val icon = when (acc.type) {
                AccountType.CASH -> MoharIcons.Payments
                AccountType.WALLET -> MoharIcons.AccountBalanceWallet
                AccountType.BANK -> MoharIcons.AccountBalance
            }
            val meta = buildString {
                append(
                    when (acc.type) {
                        AccountType.CASH -> "Physical Wallet"
                        AccountType.WALLET -> "Digital Wallet"
                        AccountType.BANK -> acc.bankName.ifBlank { "Bank Account" }
                    }
                )
                if (acc.last4Digits.isNotBlank()) append(" · •••• ${acc.last4Digits}")
            }

            LedgerCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onViewAccountLedger(acc.id) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MoharTheme.colors.elevatedSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = acc.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        TabularAmountText(
                            paisa = item.balancePaisa,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (item.balancePaisa < 0L) MoharTheme.colors.expense else MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    haptics.tap()
                                    reconcileTarget = item
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("Reconcile", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(
                                onClick = {
                                    haptics.tap()
                                    editingAccount = acc
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit account",
                                    tint = MoharTheme.colors.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sapati Ledger Section
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sapati / Udharo Ledger",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        showAddSapatiDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sapati")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = sapatiFilter == null,
                    onClick = {
                        haptics.tap()
                        sapatiFilter = null
                    },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = sapatiFilter == SapatiType.LENT,
                    onClick = {
                        haptics.tap()
                        sapatiFilter = SapatiType.LENT
                    },
                    label = { Text("Lent (${CurrencyFormatter.formatCompactPaisa(uiState.sapatiSummary.totalLentOutstandingPaisa, showPrefix = false)})") }
                )
                FilterChip(
                    selected = sapatiFilter == SapatiType.BORROWED,
                    onClick = {
                        haptics.tap()
                        sapatiFilter = SapatiType.BORROWED
                    },
                    label = { Text("Borrowed (${CurrencyFormatter.formatCompactPaisa(uiState.sapatiSummary.totalBorrowedOutstandingPaisa, showPrefix = false)})") }
                )
            }
        }

        if (filteredSapati.isEmpty()) {
            item {
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No Sapati entries yet",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Track money lent to or borrowed from friends without distorting monthly expenses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )
                    }
                }
            }
        } else {
            items(filteredSapati, key = { it.id }) { record ->
                SapatiRowCard(
                    record = record,
                    calendarMode = uiState.activePeriod.calendarMode,
                    onRepay = { repayTarget = record },
                    onDelete = { onDeleteSapati(record.id) }
                )
            }
        }
    }

    reconcileTarget?.let { target ->
        ReconcileAccountDialog(
            accountName = target.account.name,
            isCash = target.account.type == AccountType.CASH,
            currentBookPaisa = target.balancePaisa,
            onDismiss = { reconcileTarget = null },
            onOpenStatementImport = {
                reconcileTarget = null
                onOpenStatementImport()
            },
            onConfirm = { actual ->
                onReconcileAccount(target.account.id, target.account.name, actual)
                reconcileTarget = null
            }
        )
    }

    if (showAddAccountDialog || editingAccount != null) {
        AccountEditorDialog(
            existing = editingAccount,
            onDismiss = {
                showAddAccountDialog = false
                editingAccount = null
            },
            onSave = { id, name, type, bankName, last4, openingPaisa ->
                onSaveAccount(id, name, type, bankName, last4, openingPaisa)
                showAddAccountDialog = false
                editingAccount = null
            }
        )
    }

    if (showAddSapatiDialog) {
        AddSapatiDialog(
            accounts = uiState.accountsWithBalance.map { it.account },
            onDismiss = { showAddSapatiDialog = false },
            onSave = { person, type, amount, accId, note ->
                onSaveSapati(person, type, amount, accId, note)
                showAddSapatiDialog = false
            }
        )
    }

    repayTarget?.let { target ->
        RepaySapatiDialog(
            record = target,
            accounts = uiState.accountsWithBalance.map { it.account },
            onDismiss = { repayTarget = null },
            onConfirm = { amount, accId, note ->
                onRecordRepayment(target.id, amount, accId, note)
                repayTarget = null
            }
        )
    }
}

@Composable
private fun SapatiRowCard(
    record: SapatiEntity,
    calendarMode: com.mohar.app.util.bsdate.CalendarMode,
    onRepay: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = if (record.type == SapatiType.LENT) MoharTheme.colors.income else MoharTheme.colors.expense
    val tagBg = if (record.type == SapatiType.LENT) MoharTheme.colors.incomeContainer else MoharTheme.colors.expenseContainer
    val ratio = if (record.totalAmountPaisa > 0L) {
        (record.paidAmountPaisa.toFloat() / record.totalAmountPaisa.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    LedgerCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = record.personName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(shape = RoundedCornerShape(6.dp), color = tagBg) {
                            Text(
                                text = if (record.type == SapatiType.LENT) "Lent" else "Borrowed",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(BsDateConverter.formatDate(record.timestamp, calendarMode))
                            if (record.note.isNotBlank()) append(" · ${record.note}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MoharTheme.colors.textSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (record.isSettled) "Settled" else "Remaining",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (record.isSettled) MoharTheme.colors.income else MoharTheme.colors.textSecondary
                    )
                    TabularAmountText(
                        paisa = if (record.isSettled) record.totalAmountPaisa else record.remainingPaisa,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (record.isSettled) MoharTheme.colors.income else accent
                    )
                }
            }

            val animatedRatio by animateFloatAsState(
                targetValue = ratio.coerceIn(0f, 1f),
                animationSpec = tween(240, easing = MoharMotion.SnappyDecel),
                label = "sapatiProgress"
            )
            LinearProgressIndicator(
                progress = { animatedRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accent,
                trackColor = MoharTheme.colors.divider,
                strokeCap = StrokeCap.Round
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Paid ${CurrencyFormatter.formatPaisa(record.paidAmountPaisa, showDecimals = false)} of ${CurrencyFormatter.formatPaisa(record.totalAmountPaisa, showDecimals = false)}",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MoharTheme.colors.textSecondary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!record.isSettled) {
                        TextButton(onClick = onRepay) {
                            Text("Record Repayment")
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Settled",
                            tint = MoharTheme.colors.income,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = MoharTheme.colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReconcileAccountDialog(
    accountName: String,
    isCash: Boolean,
    currentBookPaisa: Long,
    onDismiss: () -> Unit,
    onOpenStatementImport: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var actualInput by remember { mutableStateOf((currentBookPaisa / 100L).toString()) }
    val parsedActual = CurrencyFormatter.parseRupeesStringToPaisa(actualInput)
    val diff = if (parsedActual != null) parsedActual - currentBookPaisa else 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reconcile $accountName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Current ledger balance: ${CurrencyFormatter.formatPaisa(currentBookPaisa)}",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MoharTheme.colors.textSecondary
                )
                OutlinedTextField(
                    value = actualInput,
                    onValueChange = { actualInput = it.filter { c -> c.isDigit() || c == '.' || c == '-' } },
                    label = { Text(if (isCash) "Actual cash in wallet (NPR)" else "Actual balance in $accountName app (NPR)") },
                    prefix = { Text("Rs. ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (parsedActual != null && diff != 0L) {
                    val desc = if (diff < 0L) {
                        if (isCash) {
                            "Will log ${CurrencyFormatter.formatPaisa(abs(diff))} as Uncategorized Cash expense."
                        } else {
                            "Missing ${CurrencyFormatter.formatPaisa(abs(diff))} (likely missed bank SMS). Will log adjustment expense."
                        }
                    } else {
                        "Will log ${CurrencyFormatter.formatPaisa(diff)} as adjustment income."
                    }
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (diff < 0L) MoharTheme.colors.expense else MoharTheme.colors.income
                    )
                }
                if (!isCash) {
                    TextButton(
                        onClick = onOpenStatementImport,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Import bank CSV/PDF statement to recover exact missing SMS →")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { parsedActual?.let(onConfirm) },
                enabled = parsedActual != null
            ) {
                Text("Adjust Balance")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AccountEditorDialog(
    existing: AccountEntity?,
    onDismiss: () -> Unit,
    onSave: (String?, String, AccountType, String, String, Long) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var type by remember { mutableStateOf(existing?.type ?: AccountType.BANK) }
    var bankName by remember { mutableStateOf(existing?.bankName ?: "") }
    var last4 by remember { mutableStateOf(existing?.last4Digits ?: "") }
    var openingStr by remember {
        mutableStateOf(
            if (existing != null && existing.openingBalancePaisa != 0L) {
                CurrencyFormatter.paisaToPlainDecimal(existing.openingBalancePaisa)
            } else ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Account" else "Edit Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccountType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account Name") },
                    placeholder = { Text("e.g., Nabil Savings") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (type == AccountType.BANK) {
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text("Bank Name") },
                        placeholder = { Text("e.g., Nabil Bank, Global IME") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = last4,
                        onValueChange = { last4 = it.filter(Char::isDigit).take(4) },
                        label = { Text("Last 4 Digits (for SMS matching)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = openingStr,
                    onValueChange = { openingStr = it.filter { c -> c.isDigit() || c == '.' || c == '-' } },
                    label = { Text("Opening Balance (NPR)") },
                    prefix = { Text("Rs. ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val opening = CurrencyFormatter.parseRupeesStringToPaisa(openingStr) ?: 0L
                    if (name.isNotBlank()) {
                        onSave(existing?.id, name, type, bankName, last4, opening)
                    }
                },
                enabled = name.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddSapatiDialog(
    accounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onSave: (String, SapatiType, Long, String, String) -> Unit
) {
    var person by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(SapatiType.LENT) }
    var amountStr by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id ?: DefaultSeedData.ACCOUNT_CASH_ID) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Sapati Entry") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == SapatiType.LENT,
                        onClick = { type = SapatiType.LENT },
                        label = { Text("I Lent (Owed to me)") }
                    )
                    FilterChip(
                        selected = type == SapatiType.BORROWED,
                        onClick = { type = SapatiType.BORROWED },
                        label = { Text("I Borrowed") }
                    )
                }
                OutlinedTextField(
                    value = person,
                    onValueChange = { person = it },
                    label = { Text("Person Name") },
                    placeholder = { Text("e.g., Bikash, Sita") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount (NPR)") },
                    prefix = { Text("Rs. ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val paisa = CurrencyFormatter.parseRupeesStringToPaisa(amountStr) ?: 0L
            TextButton(
                onClick = { onSave(person, type, paisa, selectedAccountId, note) },
                enabled = person.isNotBlank() && paisa > 0L
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RepaySapatiDialog(
    record: SapatiEntity,
    accounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (Long, String, String) -> Unit
) {
    var amountStr by remember {
        mutableStateOf(CurrencyFormatter.paisaToPlainDecimal(record.remainingPaisa))
    }
    var note by remember { mutableStateOf("") }
    val accId = accounts.firstOrNull { it.id == record.accountId }?.id
        ?: accounts.firstOrNull()?.id
        ?: DefaultSeedData.ACCOUNT_CASH_ID

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repayment · ${record.personName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Remaining: ${CurrencyFormatter.formatPaisa(record.remainingPaisa)}",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MoharTheme.colors.textSecondary
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Repayment Amount (NPR)") },
                    prefix = { Text("Rs. ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val paisa = CurrencyFormatter.parseRupeesStringToPaisa(amountStr) ?: 0L
            TextButton(
                onClick = { onConfirm(paisa, accId, note) },
                enabled = paisa > 0L
            ) {
                Text("Record")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
